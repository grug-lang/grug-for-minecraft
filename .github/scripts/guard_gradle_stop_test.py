#!/usr/bin/env python3
"""Tests guard-gradle-stop.sh through every tracked gradlew, with a shell script standing in for
Java, so no Gradle runs and no daemon can be stopped."""

import os
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WRAPPERS = subprocess.run(
    ["git", "ls-files", "gradlew", "*/gradlew"],
    cwd=ROOT,
    capture_output=True,
    text=True,
    check=True,
).stdout.split()

FAKE_JAVA = """#!/bin/sh
echo "$*" >>"$CALLS"
case "$*" in
    *--status*) printf '   PID STATUS\\t INFO\\n  4242 %s     9.8.0\\n' "$DAEMON" ;;
esac
"""


class GuardTest(unittest.TestCase):
    def run_wrapper(self, wrapper, daemon, *args, ci=""):
        with tempfile.TemporaryDirectory() as home:
            java = Path(home, "bin", "java")
            java.parent.mkdir()
            java.write_text(FAKE_JAVA)
            java.chmod(0o755)
            calls = Path(home, "calls")
            env = dict(os.environ, JAVA_HOME=home, CALLS=str(calls), DAEMON=daemon, CI=ci)
            result = subprocess.run(
                [str(ROOT / wrapper), *args], env=env, capture_output=True, text=True
            )
            return result, calls.read_text().splitlines()

    def test_every_wrapper_refuses_while_a_daemon_is_busy(self):
        self.assertGreaterEqual(len(WRAPPERS), 5)
        for wrapper in WRAPPERS:
            with self.subTest(wrapper=wrapper):
                result, calls = self.run_wrapper(wrapper, "BUSY", "--stop")
                self.assertNotEqual(result.returncode, 0)
                self.assertIn("4242", result.stderr)
                self.assertFalse([c for c in calls if c.endswith("--stop")])

    def test_idle_daemons_are_stopped(self):
        for wrapper in WRAPPERS:
            with self.subTest(wrapper=wrapper):
                result, calls = self.run_wrapper(wrapper, "IDLE", "--stop")
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertTrue(calls[-1].endswith("--stop"))

    def test_status_keeps_the_other_arguments_but_not_quiet(self):
        _, calls = self.run_wrapper("gradlew", "IDLE", "-q", "-g", "a home", "--stop")
        self.assertTrue(calls[0].endswith("-g a home --status"), calls[0])
        self.assertTrue(calls[1].endswith("-q -g a home --stop"), calls[1])

    def test_other_commands_and_ci_are_not_checked(self):
        for args, ci in ((["build"], ""), (["--stop"], "true")):
            with self.subTest(args=args, ci=ci):
                result, calls = self.run_wrapper("gradlew", "BUSY", *args, ci=ci)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertEqual(len(calls), 1)
                self.assertTrue(calls[0].endswith(args[0]))


if __name__ == "__main__":
    unittest.main()
