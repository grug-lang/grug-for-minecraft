import importlib.util
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent


def load(name: str, file: str):
    spec = importlib.util.spec_from_file_location(name, HERE / file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


selection = load("layer_selection", "layer-selection.py")
combine = load("combine_coverage", "combine-coverage.py")
MATRIX = [
    "1.2.5-forge",
    "1.20.6-forge",
    "1.7.10-forge",
    "a1.1.2_01-ornithe",
    "b1.7.3-ornithe",
    "b1.7.3-stationapi",
]
INSTALLED = [{"dir": "1.20.6-forge", "mods": "examplemod,coverage"}]


class LayerSelectionTest(unittest.TestCase):
    def test_loader_set_matches_combine_coverage(self):
        self.assertEqual(set(selection.LAYER_SERVER_LOADERS), set(combine.ORNITHE_LOADERS))

    def test_pull_request_builds_only_ornithe_layers_whose_leg_runs(self):
        self.assertEqual(
            selection.select("pull_request", MATRIX, ["a1.1.2_01-ornithe", "1.20.6-forge"]),
            ["a1.1.2_01-ornithe"],
        )

    def test_pull_request_without_a_leg_builds_nothing(self):
        self.assertEqual(selection.select("pull_request", MATRIX, []), [])

    def test_pull_request_with_every_leg_builds_both_ornithe_layers(self):
        self.assertEqual(
            selection.select("pull_request", MATRIX, MATRIX),
            ["a1.1.2_01-ornithe", "b1.7.3-ornithe"],
        )

    def test_non_ornithe_leg_builds_nothing(self):
        self.assertEqual(selection.select("pull_request", MATRIX, ["b1.7.3-stationapi"]), [])

    def test_a_pull_request_that_runs_installed_jobs_builds_every_layer(self):
        # The universal jar is checked against every loaders/ directory, so its layer per loader is
        # required even when only one loader's installed job runs (#2118).
        self.assertEqual(selection.select("pull_request", MATRIX, [], INSTALLED), MATRIX)

    def test_a_coexistence_pull_request_builds_this_loader_s_layer(self):
        # The leg assembles its own jar from core's release and this one layer, so it needs no other
        # loader's layer, and its Ornithe legs keep theirs (#2403).
        self.assertEqual(selection.select("pull_request", MATRIX, [], [], True), ["1.20.6-forge"])
        self.assertEqual(
            selection.select("pull_request", MATRIX, ["a1.1.2_01-ornithe"], [], True),
            ["1.20.6-forge", "a1.1.2_01-ornithe"],
        )

    def test_the_installed_matrix_still_builds_every_layer_beside_the_trigger(self):
        # A golden pull request runs universal, whose check needs one layer per loader, so the trigger
        # cannot narrow that matrix.
        self.assertEqual(selection.select("pull_request", MATRIX, [], INSTALLED, True), MATRIX)

    def test_the_trigger_selects_nothing_without_it(self):
        self.assertEqual(selection.select("pull_request", MATRIX, [], [], False), [])

    def test_push_and_dispatch_build_every_layer(self):
        for event in ("push", "workflow_dispatch", "schedule"):
            self.assertEqual(selection.select(event, MATRIX, [], [], True), MATRIX)


class WorkflowTest(unittest.TestCase):
    """The workflow wires the selection to the right job (a slip once moved it to core-release)."""

    @classmethod
    def setUpClass(cls):
        import yaml

        path = HERE.parent / "workflows" / "build.yml"
        cls.jobs = yaml.safe_load(path.read_text())["jobs"]

    def test_layer_job_runs_on_pull_request_by_the_layer_output(self):
        job = self.jobs["layer"]
        self.assertIn("needs.discover.outputs.layer != '[]'", job["if"])
        self.assertNotIn("pull_request", job["if"])
        self.assertIn("needs.discover.outputs.layer", job["strategy"]["matrix"]["dir"])

    def test_the_jar_jobs_require_an_installed_matrix(self):
        # A golden pull request runs the installed jobs and the jar they install (#2118). The guard
        # is the matrix itself, so an empty one skips the job on every event instead of starting a
        # matrix with no entry, which is what a non-pull-request path that yielded [] would do.
        for name in ("core-release", "universal", "production"):
            condition = self.jobs[name]["if"]
            self.assertIn("needs.discover.outputs.installed != '[]'", condition, name)
            self.assertNotIn("github.event_name != 'pull_request'", condition, name)

    def test_core_release_also_runs_for_the_coexistence_trigger(self):
        # The leg's one-layer jar needs core's release jar even when no installed job runs (#2403).
        self.assertIn(
            "needs.discover.outputs.coexistence == 'true'", self.jobs["core-release"]["if"]
        )

    def test_the_coexistence_leg_runs_on_a_pull_request(self):
        # It used to exclude every pull request, which is the gap #2403 closes.
        job = self.jobs["coexistence"]
        self.assertNotIn("github.event_name != 'pull_request'", job["if"])
        self.assertEqual(job["needs"], ["discover", "core-release", "layer", "universal"])
        self.assertIn("needs.universal.result == 'success'", job["if"])
        self.assertIn("needs.discover.outputs.coexistence == 'true'", job["if"])
        self.assertIn("needs.core-release.result == 'success'", job["if"])
        self.assertIn("needs.layer.result == 'success'", job["if"])

    def test_the_scripts_tier_still_builds_the_layer_an_installed_launch_needs(self):
        # A launch change is the scripts tier with a non-empty installed matrix (#2118), and A runs
        # the installed-beside-JEI leg from the universal jar those installed jobs already build
        # (#2403). The early exit used to zero the layer there, so universal skipped and neither the
        # installed jobs nor the leg ran, whatever the log said.
        step = next(
            step for step in self.jobs["discover"]["steps"] if step.get("id") == "dedicated"
        )
        run = step["run"]
        self.assertIn("if [ \"$INSTALLED\" = '[]' ]", run)
        self.assertIn('layer-selection.py "$EVENT" "$MATRIX" "[]" "$INSTALLED"', run)

    def test_the_layer_selection_reads_the_coexistence_output(self):
        # Without it a pull request the trigger selects has no 1.20.6-forge layer to assemble from.
        step = next(
            step for step in self.jobs["discover"]["steps"] if step.get("id") == "dedicated"
        )
        self.assertEqual(step["env"]["COEXISTENCE"], "${{ steps.selection.outputs.coexistence }}")
        self.assertIn('"$COEXISTENCE"', step["run"])

    def test_the_merge_gate_counts_the_installed_path(self):
        # A red installed job has to block the merge, so the gate waits for the jobs that assemble
        # and launch the jar, not only the development ones.
        needs = self.jobs["pr-gate"]["needs"]
        for name in ("core-release", "layer", "universal", "production", "coexistence"):
            self.assertIn(name, needs)


if __name__ == "__main__":
    unittest.main()
