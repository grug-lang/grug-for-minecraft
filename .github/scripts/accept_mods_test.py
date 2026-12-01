#!/usr/bin/env python3
"""Tests accept-mods.py: an accept dispatch must name the mod it accepts, and only that one.

The rule exists because an accept writes a loader's PNG only where a capture matches none of the
directory's references, so a run with no mods filter would accept every other mod's mismatches too.
The coverage-only input would leave no mismatch to accept in the named mod at all, since it fills
every development job's mods with coverage. The cases are the accept shapes (named mods, no mods,
whitespace, and coverage-only) and the plain dispatch, which behaves as it always has.
"""

import subprocess
import sys
import unittest
from pathlib import Path

import yaml

SCRIPT = Path(__file__).resolve().parent / "accept-mods.py"
WORKFLOW = SCRIPT.parent.parent / "workflows" / "build.yml"


def run(accept: str, mods: str, coverage_only: str = "false") -> subprocess.CompletedProcess:
    """The script's result for one dispatch's accept, mods and coverage-only inputs."""
    return subprocess.run(
        [sys.executable, str(SCRIPT), accept, mods, coverage_only],
        capture_output=True,
        text=True,
    )


class AcceptModsTest(unittest.TestCase):
    def test_accept_with_a_named_mod_runs(self):
        result = run("true", "coverage")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("coverage", result.stderr)

    def test_accept_with_a_named_mod_without_coverage_only_runs(self):
        result = run("true", "jei", "false")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("jei", result.stderr)

    def test_accept_without_a_mod_fails_and_names_the_input(self):
        result = run("true", "")
        self.assertEqual(result.returncode, 1)
        self.assertIn("must name its mod in the mods input", result.stderr)
        self.assertEqual(result.stdout, "")

    def test_accept_with_only_spaces_fails_the_same_way(self):
        result = run("true", "  ")
        self.assertEqual(result.returncode, 1)
        self.assertIn("must name its mod in the mods input", result.stderr)

    def test_accept_without_a_mod_and_with_coverage_only_keeps_the_empty_mods_refusal(self):
        result = run("true", "", "true")
        self.assertEqual(result.returncode, 1)
        self.assertIn("must name its mod in the mods input", result.stderr)

    def test_accept_with_a_named_mod_and_coverage_only_fails_and_names_both_inputs(self):
        result = run("true", "jei", "true")
        self.assertEqual(result.returncode, 1)
        self.assertIn("accept and coverage-only inputs cannot be combined", result.stderr)
        self.assertIn("cannot narrow the suite to mods/coverage", result.stderr)
        self.assertEqual(result.stdout, "")

    def test_a_dispatch_that_is_not_an_accept_runs_without_mods(self):
        result = run("false", "")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("not an accept dispatch", result.stderr)

    def test_a_plain_dispatch_with_coverage_only_runs(self):
        result = run("false", "", "true")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("not an accept dispatch", result.stderr)

    def test_the_accept_input_promises_an_accept_never_cancels(self):
        """A red reference is expected during an accept, so no cancel step may act on one."""
        workflow = yaml.safe_load(WORKFLOW.read_text())
        inputs = workflow[True]["workflow_dispatch"]["inputs"]
        self.assertIn("never cancel", inputs["accept"]["description"])
        steps = [step for job in workflow["jobs"].values() for step in job.get("steps", [])]
        cancels = [step for step in steps if "cancel-red.py" in str(step.get("run", ""))]
        self.assertTrue(cancels)
        for step in cancels:
            self.assertIn("inputs.accept != true", str(step["if"]))


if __name__ == "__main__":
    unittest.main()
