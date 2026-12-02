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
MATRIX = ["1.2.5-forge", "1.20.6-forge", "a1.1.2_01-ornithe", "b1.7.3-ornithe", "b1.7.3-stationapi"]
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

    def test_push_and_dispatch_build_every_layer(self):
        for event in ("push", "workflow_dispatch", "schedule"):
            self.assertEqual(selection.select(event, MATRIX, []), MATRIX)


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

    def test_the_merge_gate_counts_the_installed_path(self):
        # A red installed job has to block the merge, so the gate waits for the jobs that assemble
        # and launch the jar, not only the development ones.
        needs = self.jobs["pr-gate"]["needs"]
        for name in ("core-release", "layer", "universal", "production"):
            self.assertIn(name, needs)


if __name__ == "__main__":
    unittest.main()
