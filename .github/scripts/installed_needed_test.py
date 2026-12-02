#!/usr/bin/env python3
"""Tests installed-needed.py: a changed golden or installed launch runs the installed jobs."""

import contextlib
import importlib.util
import io
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / "installed-needed.py"
SPEC = importlib.util.spec_from_file_location("installed_needed", SCRIPT)
installed = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(installed)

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
# One loader directory per loader the fixture names, so the head tree supplies the known set.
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
    # A port on two loaders, with a capture on each.
    "mods/twoloaders/about.json": '{"loaders": ["1.2.5-forge", "1.20.6-forge"]}',
    "mods/twoloaders/code/foo-Block.grug": "on_tick() {}\n",
    "mods/twoloaders/screenshots/one/1.2.5-forge.png": "png",
    "mods/twoloaders/screenshots/one/1.20.6-forge.png": "png",
    # A port that declares nothing, so it runs on every loader, with captures on two of them.
    "mods/everywhere/about.json": "{}",
    "mods/everywhere/code/foo-Block.grug": "on_tick() {}\n",
    "mods/everywhere/screenshots/one/1.2.5-forge.png": "png",
    "mods/everywhere/screenshots/one/b1.7.3-ornithe.png": "png",
    # A port that declares a loader it has no capture on: the capture is named for another loader.
    "mods/nowhere/about.json": '{"loaders": ["1.2.5-forge"]}',
    "mods/nowhere/code/foo-Block.grug": "on_tick() {}\n",
    "mods/nowhere/screenshots/one/b1.7.3-stationapi.png": "png",
    "core/src/Main.java": "class Main {}\n",
    "README.md": "readme\n",
}


class InstalledNeededTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.repo = repo_module.Repo(Path(self.tmp.name))
        self.base = self.repo.commit(BASE, "base")

    def answer(self, changes: dict, base=None, repo=None, loaders=False) -> str:
        """The script's stdout for a commit with these changes: true, false or the loader list."""
        head = self.repo.commit(changes) if changes is not None else "HEAD"
        argv = [
            sys.executable,
            str(SCRIPT),
            base or self.base,
            head,
            "--repo",
            str(repo or self.repo.path),
        ]
        if loaders:
            argv.append("--loaders")
        result = subprocess.run(argv, capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.reason = result.stderr
        return result.stdout.strip()

    # A capture runs the installed jobs of the mod's own loaders.

    def test_a_golden_added_runs_the_mod_s_declared_loaders(self):
        # A capture named for one of the mod's two loaders still runs both: the mod declares both,
        # and a match against any reference in the directory satisfies the other loader's test.
        self.assertEqual(
            self.answer({"mods/twoloaders/screenshots/two/1.2.5-forge.png": "png\n"}),
            "true",
        )
        self.assertIn("twoloaders changes a golden", self.reason)
        self.assertEqual(
            self.answer({"mods/twoloaders/screenshots/two/1.2.5-forge.png": "png\n"}, loaders=True),
            '["1.2.5-forge", "1.20.6-forge"]',
        )

    def test_a_golden_replaced_runs_them(self):
        self.assertEqual(
            self.answer({"mods/twoloaders/screenshots/one/1.20.6-forge.png": "other\n"}),
            "true",
        )
        self.assertEqual(
            self.answer(
                {"mods/twoloaders/screenshots/one/1.20.6-forge.png": "other\n"}, loaders=True
            ),
            '["1.2.5-forge", "1.20.6-forge"]',
        )

    def test_a_removed_golden_still_runs_its_loader(self):
        # The capture was there at the base, so its removal still changes what that loader draws.
        self.assertEqual(
            self.answer({"mods/twoloaders/screenshots/one/1.20.6-forge.png": None}, loaders=True),
            '["1.2.5-forge", "1.20.6-forge"]',
        )

    def test_a_png_directly_in_the_screenshots_directory_counts(self):
        self.assertEqual(
            self.answer({"mods/twoloaders/screenshots/two.png": "png\n"}, loaders=True),
            '["1.2.5-forge", "1.20.6-forge"]',
        )

    def test_an_asset_change_alone_runs_none(self):
        # The issue's rule is a golden: a texture that moves a frame replaces that golden in the same
        # pull request, whose own path then runs the installed jobs.
        self.assertEqual(
            self.answer({"mods/everywhere/assets/grug/textures/block/foo.png": "png\n"}), "false"
        )
        self.assertIn("no changed path is a golden", self.reason)

    def test_a_mod_that_declares_nothing_runs_every_loader(self):
        # Every declared loader compares a changed golden, so a mod that supports every loader runs
        # every installed job even though its captures are named for two of them.
        self.assertEqual(
            self.answer({"mods/everywhere/screenshots/two/1.2.5-forge.png": "png\n"}, loaders=True),
            json.dumps(ALL),
        )

    def test_a_golden_named_for_an_undeclared_loader_still_runs_the_declared_ones(self):
        # GrugScreenshots.verify passes when the capture matches any reference in the directory, so
        # the loader the mod declares compares the changed PNG even though another loader drew it.
        self.assertEqual(
            self.answer(
                {"mods/nowhere/screenshots/two/b1.7.3-stationapi.png": "png\n"}, loaders=True
            ),
            '["1.2.5-forge"]',
        )
        self.assertIn("installed jobs on 1.2.5-forge", self.reason)

    def test_a_capture_named_after_no_loader_still_runs_the_declared_loaders(self):
        # A PNG whose name is no loaders/ directory compares nothing by itself, and the mod's
        # declared loaders still compare the changed directory.
        self.assertEqual(
            self.answer({"mods/twoloaders/screenshots/two/9.9-nope.png": "png\n"}, loaders=True),
            '["1.2.5-forge", "1.20.6-forge"]',
        )

    # The installed launch runs only in an installed game, so a change to it runs every installed job.

    def test_a_change_to_the_launcher_runs_every_loader(self):
        self.assertEqual(
            self.answer({".github/scripts/launcher.sh": "# changed\n"}, loaders=True),
            json.dumps(ALL),
        )
        self.assertIn("installed launch", self.reason)
        self.assertIn(".github/scripts/launcher.sh", self.reason)

    def test_a_change_to_the_production_launch_runs_every_loader(self):
        self.assertEqual(
            self.answer({".github/scripts/launch-production.sh": "# changed\n"}, loaders=True),
            json.dumps(ALL),
        )
        self.assertIn("installed launch", self.reason)

    def test_a_change_to_a_launcher_profile_runs_every_loader(self):
        self.assertEqual(
            self.answer(
                {".github/launcher-profiles/fabric-loader-0.17.3-b1.7.3.json": "{}\n"}, loaders=True
            ),
            json.dumps(ALL),
        )
        self.assertIn("installed launch", self.reason)

    def test_another_script_change_runs_none(self):
        self.assertEqual(self.answer({".github/scripts/run-loader.sh": "# changed\n"}), "false")
        self.assertIn("no installed job", self.reason)

    # A change that cannot draw a frame runs none.

    def test_a_grug_file_only_runs_none(self):
        self.assertEqual(
            self.answer({"mods/twoloaders/code/foo-Block.grug": "on_tick() { x() }\n"}), "false"
        )
        self.assertIn("no installed job", self.reason)

    def test_core_only_runs_none(self):
        self.assertEqual(self.answer({"core/src/Main.java": "class Main { int x; }\n"}), "false")

    def test_a_doc_only_runs_none(self):
        self.assertEqual(self.answer({"README.md": "readme changed\n"}), "false")

    def test_a_png_outside_the_capture_trees_is_refused_and_named(self):
        self.assertEqual(self.answer({"mods/twoloaders/icon.png": "png\n"}), "false")
        self.assertIn("refusing mods/twoloaders/icon.png", self.reason)
        self.assertIn("outside a mod's screenshots/ tree", self.reason)

    def test_a_png_outside_the_mods_directory_is_refused(self):
        self.assertEqual(self.answer({".github/icon.png": "png\n"}), "false")
        self.assertIn("refusing .github/icon.png", self.reason)

    def test_a_capture_beside_a_grug_change_runs_them(self):
        self.assertEqual(
            self.answer(
                {
                    "mods/twoloaders/code/foo-Block.grug": "on_tick() { x() }\n",
                    "mods/everywhere/screenshots/two/1.2.5-forge.png": "png\n",
                }
            ),
            "true",
        )
        self.assertIn("everywhere", self.reason)

    # Every doubt runs every loader.

    def test_an_empty_diff_runs_every_loader(self):
        self.assertEqual(self.answer({}), "true")
        self.assertEqual(self.answer({}, loaders=True), json.dumps(ALL))

    def test_an_unreachable_base_runs_every_loader(self):
        self.assertEqual(
            self.answer({"mods/twoloaders/code/foo-Block.grug": "x\n"}, base="0" * 40), "true"
        )
        self.assertIn("every installed job runs", self.reason)

    def test_a_directory_that_names_no_loader_runs_none(self):
        # With no repository and no loaders/ directory, no loader can be named, so no job can run.
        with tempfile.TemporaryDirectory() as other:
            self.assertEqual(
                self.answer({"mods/twoloaders/code/foo-Block.grug": "x\n"}, repo=other), "false"
            )
        self.assertIn("no installed job", self.reason)

    def test_an_error_in_the_script_runs_every_loader(self):
        original = installed.changed_captures
        installed.changed_captures = lambda *args: 1 / 0
        try:
            self.repo.commit({"mods/twoloaders/screenshots/two/1.2.5-forge.png": "png\n"})
            with (
                contextlib.redirect_stdout(io.StringIO()) as out,
                contextlib.redirect_stderr(io.StringIO()) as err,
            ):
                status = installed.main([self.base, "HEAD", "--repo", str(self.repo.path)])
        finally:
            installed.changed_captures = original
        self.assertEqual(status, 0)
        self.assertEqual(out.getvalue().strip(), "true")
        self.assertIn("every installed job runs", err.getvalue())

    def test_a_mod_that_declares_a_loader_no_directory_provides_runs_every_loader(self):
        # A declaration this cannot read is trusted no further than "every loader", and the declared
        # set is every loader, so every installed job runs.
        self.assertEqual(
            self.answer(
                {
                    "mods/twoloaders/about.json": '{"loaders": ["9.9-nope"]}',
                    "mods/twoloaders/screenshots/two/1.2.5-forge.png": "png\n",
                },
                loaders=True,
            ),
            json.dumps(ALL),
        )
        self.assertIn("no loaders/ directory", self.reason)


if __name__ == "__main__":
    unittest.main()
