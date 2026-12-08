#!/usr/bin/env python3
"""Tests .github/scripts/leg-selection.py: which filter a leg keeps when both are set (#3059).

The rule: a dispatch's mods selection and a leg's own GRUG_CI_TESTS meet in the runner with a
logical AND, so a test path that belongs to another mod intersects to no test and the leg rejects
``ALL 0 TESTS PASSED``. The leg keeps its own test when the selection names that test's mod, drops
its own filter when the selection names a mod that declares the loader, and runs no test at all
(the boot-only skip) when no selected mod declares the loader.

The cases the issue names: no selection, the gate's own coverage mod, a mod that declares the
loader, one that leaves it out, and a list that mixes both.
"""

import importlib.util
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / "leg-selection.py"
SPEC = importlib.util.spec_from_file_location("leg_selection", SCRIPT)
leg_selection = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(leg_selection)

LOADER = "1.7.10-forge"
LEG_TEST = "coverage/tests/level_get_time-Test.grug"
COVERAGE = "coverage"
# A mod that ships on every loader, so its declaration is the absent field.
EVERYWHERE = "buildcraft"
# A mod that explicitly leaves the 1.7.10 leg out.
LEAVES_IT_OUT = "buildguide"


class ChooseTest(unittest.TestCase):
    def choose(self, mods, declared, tests=(LEG_TEST,)):
        return leg_selection.choose(mods, list(tests), LOADER, declared)

    def test_no_selection_keeps_the_legs_own_test(self):
        decision = self.choose([], {})
        self.assertEqual(decision.outcome, leg_selection.OWN_TEST)
        self.assertIn("no mods selection", decision.reason)

    def test_coverage_runs_the_legs_own_test(self):
        decision = self.choose([COVERAGE], {COVERAGE: None})
        self.assertEqual(decision.outcome, leg_selection.OWN_TEST)
        self.assertIn(COVERAGE, decision.reason)

    def test_a_mod_that_declares_the_loader_runs_the_mods_filter(self):
        decision = self.choose([EVERYWHERE], {EVERYWHERE: None})
        self.assertEqual(decision.outcome, leg_selection.MODS_FILTER)
        self.assertIn(EVERYWHERE, decision.reason)

    def test_a_mod_that_leaves_the_loader_out_skips_the_leg(self):
        decision = self.choose([LEAVES_IT_OUT], {LEAVES_IT_OUT: {"1.20.6-forge"}})
        self.assertEqual(decision.outcome, leg_selection.SKIP)
        self.assertIn(LEAVES_IT_OUT, decision.reason)
        self.assertIn("1.20.6-forge", decision.reason)

    def test_a_mixed_list_runs_the_mods_filter_of_the_ones_that_declare_it(self):
        decision = self.choose(
            [EVERYWHERE, LEAVES_IT_OUT],
            {EVERYWHERE: None, LEAVES_IT_OUT: {"1.20.6-forge"}},
        )
        self.assertEqual(decision.outcome, leg_selection.MODS_FILTER)
        self.assertIn(EVERYWHERE, decision.reason)
        self.assertNotIn(LEAVES_IT_OUT, decision.reason)

    def test_a_mixed_list_that_names_the_legs_own_mod_keeps_its_own_test(self):
        decision = self.choose(
            [COVERAGE, LEAVES_IT_OUT],
            {COVERAGE: None, LEAVES_IT_OUT: {"1.20.6-forge"}},
        )
        self.assertEqual(decision.outcome, leg_selection.OWN_TEST)

    def test_a_leg_test_of_a_mod_outside_the_selection_runs_the_mods_filter(self):
        decision = self.choose(
            [EVERYWHERE], {EVERYWHERE: None}, tests=[COVERAGE + "/tests/camera-Test.grug"]
        )
        self.assertEqual(decision.outcome, leg_selection.MODS_FILTER)

    def test_a_leg_with_no_test_filter_runs_the_selection(self):
        decision = self.choose([EVERYWHERE], {EVERYWHERE: None}, tests=())
        self.assertEqual(decision.outcome, leg_selection.MODS_FILTER)

    def test_a_declaration_that_cannot_be_read_runs_everywhere(self):
        # The CLI passes None for an unreadable or stale declaration, which is the every-loader
        # answer, so the leg runs the mods filter rather than skipping.
        decision = self.choose([LEAVES_IT_OUT], {LEAVES_IT_OUT: None})
        self.assertEqual(decision.outcome, leg_selection.MODS_FILTER)

    def test_the_leg_test_need_not_be_the_selections_mod(self):
        decision = self.choose(
            [EVERYWHERE],
            {EVERYWHERE: {LOADER}},
            tests=[LEAVES_IT_OUT + "/tests/x-Test.grug"],
        )
        self.assertEqual(decision.outcome, leg_selection.MODS_FILTER)


class CliTest(unittest.TestCase):
    LOADER = LOADER
    OTHER = "1.20.6-forge"

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.mods = Path(self.tmp.name) / "mods"
        self.mods.mkdir()
        # The loaders a declaration can name, so a test does not depend on the repository's own.
        self.loaders = Path(self.tmp.name) / "loaders"
        for loader in (self.LOADER, self.OTHER):
            (self.loaders / loader).mkdir(parents=True)

    def add(self, name, about=None, raw=None):
        directory = self.mods / name
        directory.mkdir(exist_ok=True)
        if raw is not None:
            (directory / "about.json").write_text(raw, encoding="utf-8")
        elif about is not None:
            (directory / "about.json").write_text(json.dumps(about), encoding="utf-8")

    def run_script(self, mods="", tests=""):
        return subprocess.run(
            [
                sys.executable,
                str(SCRIPT),
                self.LOADER,
                "--mods",
                mods,
                "--tests",
                tests,
                "--mods-dir",
                str(self.mods),
                "--loaders-dir",
                str(self.loaders),
            ],
            capture_output=True,
            text=True,
            check=False,
        )

    def test_no_mods_prints_own_test(self):
        result = self.run_script(tests=LEG_TEST)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stdout, "own-test\n")
        self.assertIn("no mods selection", result.stderr)

    def test_coverage_declaring_every_loader_prints_own_test(self):
        self.add(COVERAGE, {})
        result = self.run_script(mods=COVERAGE, tests=LEG_TEST)
        self.assertEqual(result.stdout, "own-test\n")

    def test_a_mod_declaring_the_loader_prints_mods_filter(self):
        self.add(EVERYWHERE, {"loaders": [self.LOADER, self.OTHER]})
        result = self.run_script(mods=EVERYWHERE, tests=LEG_TEST)
        self.assertEqual(result.stdout, "mods-filter\n")
        self.assertIn(EVERYWHERE, result.stderr)

    def test_a_mod_leaving_the_loader_out_prints_skip(self):
        self.add(LEAVES_IT_OUT, {"loaders": [self.OTHER]})
        result = self.run_script(mods=LEAVES_IT_OUT, tests=LEG_TEST)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stdout, "skip\n")
        self.assertIn(f"declares {self.OTHER}, not {self.LOADER}", result.stderr)

    def test_a_mixed_list_prints_mods_filter(self):
        self.add(EVERYWHERE, {"loaders": [self.LOADER]})
        self.add(LEAVES_IT_OUT, {"loaders": [self.OTHER]})
        result = self.run_script(mods=f"{EVERYWHERE},{LEAVES_IT_OUT}", tests=LEG_TEST)
        self.assertEqual(result.stdout, "mods-filter\n")

    def test_an_unparsable_declaration_runs_everywhere(self):
        self.add(LEAVES_IT_OUT, raw="{not json")
        result = self.run_script(mods=LEAVES_IT_OUT, tests=LEG_TEST)
        self.assertEqual(result.stdout, "mods-filter\n")
        self.assertIn("does not parse", result.stderr)

    def test_a_missing_mod_answers_every_loader(self):
        result = self.run_script(mods=LEAVES_IT_OUT, tests=LEG_TEST)
        self.assertEqual(result.stdout, "mods-filter\n")

    def test_a_repeated_and_padded_selection_is_one_mod(self):
        self.add(COVERAGE, {})
        result = self.run_script(mods=" coverage , coverage ", tests=LEG_TEST)
        self.assertEqual(result.stdout, "own-test\n")


if __name__ == "__main__":
    unittest.main()
