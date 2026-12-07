#!/usr/bin/env python3
"""Tests coexistence-needed.py: the installed-beside-JEI leg runs for the paths its game runs."""

import contextlib
import importlib.util
import io
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / "coexistence-needed.py"
SPEC = importlib.util.spec_from_file_location("coexistence_needed", SCRIPT)
coexistence = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(coexistence)

# affected_mods_test.py already has the throwaway repository the diffs are taken in.
REPO_SPEC = importlib.util.spec_from_file_location(
    "affected_mods_test", HERE / "affected_mods_test.py"
)
repo_module = importlib.util.module_from_spec(REPO_SPEC)
REPO_SPEC.loader.exec_module(repo_module)

ALL = [
    "1.2.5-forge",
    "1.20.6-forge",
    "a1.1.2_01-ornithe",
    "b1.7.3-ornithe",
    "b1.7.3-stationapi",
]
# One loader directory per loader, so the head tree names the loaders a diff can reach.
LOADERS = {
    path: content
    for loader in ALL
    for path, content in (
        (f"loaders/{loader}/build.gradle", f"// {loader}\n"),
        (
            f"loaders/{loader}/src/Main.java",
            f"class {loader.replace('.', '_').replace('-', '_')} {{}}\n",
        ),
    )
}
BASE = {
    **LOADERS,
    "mods/twoloaders/about.json": '{"loaders": ["1.2.5-forge", "1.20.6-forge"]}',
    "mods/twoloaders/code/foo-Block.grug": "on_tick() {}\n",
    "mods/twoloaders/screenshots/one/1.20.6-forge.png": "png",
    "core/src/Main.java": "class Main {}\n",
    "core/README.md": "core notes\n",
    "mod_api.json": "{}\n",
    ".github/scripts/launcher.sh": "# launcher\n",
    ".github/scripts/launch-production.sh": "# production\n",
    ".github/scripts/run-loader.sh": "# run\n",
    ".github/launcher-profiles/forge-1.20.6.json": "{}\n",
    "README.md": "readme\n",
}


class CoexistenceNeededTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.repo = repo_module.Repo(Path(self.tmp.name))
        self.base = self.repo.commit(BASE, "base")

    def answer(self, changes: dict, base=None, repo=None) -> str:
        """The script's stdout for a commit with these changes: true or false."""
        head = self.repo.commit(changes) if changes is not None else "HEAD"
        argv = [
            sys.executable,
            str(SCRIPT),
            base or self.base,
            head,
            "--repo",
            str(repo or self.repo.path),
        ]
        result = subprocess.run(argv, capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.reason = result.stderr
        return result.stdout.strip()

    # The three change sets whose classes the installed game runs, and its launch.

    def test_a_core_change_runs_the_leg(self):
        self.assertEqual(self.answer({"core/src/Main.java": "class Main { int x; }\n"}), "true")
        self.assertIn("changes core's code", self.reason)
        self.assertIn("core/src/Main.java", self.reason)

    def test_a_mod_api_change_runs_the_leg(self):
        self.assertEqual(self.answer({"mod_api.json": '{"a": 1}\n'}), "true")
        self.assertIn("mod_api.json", self.reason)

    def test_a_change_to_this_loader_s_own_code_runs_the_leg(self):
        self.assertEqual(
            self.answer({"loaders/1.20.6-forge/src/Main.java": "class Main { int x; }\n"}), "true"
        )
        self.assertIn("1.20.6-forge's own code", self.reason)

    def test_a_change_to_the_launcher_runs_the_leg(self):
        self.assertEqual(self.answer({".github/scripts/launcher.sh": "# changed\n"}), "true")
        self.assertIn("installed launch", self.reason)
        self.assertIn(".github/scripts/launcher.sh", self.reason)

    def test_a_change_to_the_production_launch_runs_the_leg(self):
        self.assertEqual(
            self.answer({".github/scripts/launch-production.sh": "# changed\n"}), "true"
        )
        self.assertIn("installed launch", self.reason)

    def test_a_change_to_a_launcher_profile_runs_the_leg(self):
        self.assertEqual(
            self.answer({".github/launcher-profiles/forge-1.20.6.json": '{"a": 1}\n'}), "true"
        )
        self.assertIn("installed launch", self.reason)

    # A change no class this leg's game runs does not.

    def test_another_loader_s_own_code_runs_none(self):
        # The leg installs 1.20.6-forge alone, and another loader's adapter is no class of it.
        self.assertEqual(
            self.answer({"loaders/1.2.5-forge/src/Main.java": "class Main { int x; }\n"}), "false"
        )
        self.assertIn("so the leg is skipped", self.reason)

    def test_a_mod_s_grug_file_runs_none(self):
        self.assertEqual(
            self.answer({"mods/twoloaders/code/foo-Block.grug": "on_tick() { x() }\n"}), "false"
        )

    def test_a_golden_runs_none(self):
        self.assertEqual(
            self.answer({"mods/twoloaders/screenshots/one/1.20.6-forge.png": "other\n"}), "false"
        )

    def test_another_script_runs_none(self):
        self.assertEqual(self.answer({".github/scripts/run-loader.sh": "# changed\n"}), "false")

    def test_a_document_runs_none(self):
        self.assertEqual(self.answer({"README.md": "readme changed\n"}), "false")

    def test_a_document_inside_core_still_selects_by_its_path(self):
        # The docs tier of main-selection.py is what keeps a prose diff from running a job; this
        # script answers about the path, and a `.md` under core/ is still core's path.
        self.assertEqual(self.answer({"core/README.md": "changed\n"}), "true")

    def test_a_path_that_only_looks_like_a_trigger_runs_none(self):
        self.assertEqual(
            self.answer({"core-notes.md": "notes\n", "mod_api.json.bak": "{}\n"}), "false"
        )

    def test_a_loader_directory_named_like_the_trigger_but_not_this_one_runs_none(self):
        self.assertEqual(
            self.answer({"loaders/1.20.6-forgex/src/Main.java": "class Main {}\n"}), "false"
        )

    def test_a_wide_diff_names_a_few_paths_and_counts_the_rest(self):
        changes = {f"core/src/File{index}.java": f"class File{index} {{}}\n" for index in range(5)}
        self.assertEqual(self.answer(changes), "true")
        self.assertIn("and 2 more", self.reason)

    # Every doubt runs the leg.

    def test_an_empty_diff_runs_the_leg(self):
        self.assertEqual(self.answer({}), "true")
        self.assertIn("the diff is empty", self.reason)

    def test_an_unreachable_base_runs_the_leg(self):
        self.assertEqual(self.answer({"core/src/Main.java": "x\n"}, base="0" * 40), "true")
        self.assertIn("so the leg runs", self.reason)

    def test_an_error_in_the_script_runs_the_leg(self):
        original = coexistence.selects
        coexistence.selects = lambda *args: 1 / 0
        try:
            self.repo.commit({"README.md": "changed\n"})
            with (
                contextlib.redirect_stdout(io.StringIO()) as out,
                contextlib.redirect_stderr(io.StringIO()) as err,
            ):
                status = coexistence.main([self.base, "HEAD", "--repo", str(self.repo.path)])
        finally:
            coexistence.selects = original
        self.assertEqual(status, 0)
        self.assertEqual(out.getvalue().strip(), "true")
        self.assertIn("so the leg runs", err.getvalue())


class SelectsTest(unittest.TestCase):
    """The path rule itself, which main-selection.py calls with the diff it already read."""

    def test_the_three_change_sets_and_the_launch(self):
        for path in (
            "core/GrugTestRunner.java",
            "mod_api.json",
            "loaders/1.20.6-forge/GrugServerRun.java",
            ".github/scripts/launcher.sh",
            ".github/launcher-profiles/x.json",
        ):
            self.assertTrue(coexistence.selects([path])[0], path)

    def test_nothing_else(self):
        for path in (
            "mods/x/code/y-Block.grug",
            "loaders/1.2.5-forge/src/Main.java",
            "loaders/shared/ornithe/src/main/java/A.java",
            ".github/workflows/build.yml",
            ".github/scripts/run-loader.sh",
            "README.md",
        ):
            self.assertFalse(coexistence.selects([path])[0], path)


if __name__ == "__main__":
    unittest.main()
