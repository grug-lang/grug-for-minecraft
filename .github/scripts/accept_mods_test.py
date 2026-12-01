#!/usr/bin/env python3
"""Tests accept-mods.py: an accept dispatch must name the mod it accepts.

The rule exists because an accept writes a loader's PNG only where a capture matches none of the
directory's references, so a run with no mods filter would accept every other mod's mismatches too.
The cases are the two accept shapes (named mods and no mods, including whitespace) and the plain
dispatch, which behaves as it always has.
"""

import subprocess
import sys
import unittest
from pathlib import Path

import yaml

SCRIPT = Path(__file__).resolve().parent / "accept-mods.py"
WORKFLOW = SCRIPT.parent.parent / "workflows" / "build.yml"


def run(accept: str, mods: str) -> subprocess.CompletedProcess:
    """The script's result for one dispatch's accept and mods inputs."""
    return subprocess.run(
        [sys.executable, str(SCRIPT), accept, mods], capture_output=True, text=True
    )


class AcceptModsTest(unittest.TestCase):
    def test_accept_with_a_named_mod_runs(self):
        result = run("true", "coverage")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("coverage", result.stderr)

    def test_accept_without_a_mod_fails_and_names_the_input(self):
        result = run("true", "")
        self.assertEqual(result.returncode, 1)
        self.assertIn("must name its mod in the mods input", result.stderr)
        self.assertEqual(result.stdout, "")

    def test_accept_with_only_spaces_fails_the_same_way(self):
        result = run("true", "  ")
        self.assertEqual(result.returncode, 1)
        self.assertIn("must name its mod in the mods input", result.stderr)

    def test_a_dispatch_that_is_not_an_accept_runs_without_mods(self):
        result = run("false", "")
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
