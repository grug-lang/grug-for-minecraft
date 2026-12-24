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
    def run_wrapper(self, wrapper, daemon, *args, ci="", shell=None):
        with tempfile.TemporaryDirectory() as home:
            java = Path(home, "bin", "java")
            java.parent.mkdir()
            java.write_text(FAKE_JAVA)
            java.chmod(0o755)
            calls = Path(home, "calls")
            env = dict(os.environ, JAVA_HOME=home, CALLS=str(calls), DAEMON=daemon, CI=ci)
            path = ROOT / wrapper
            command = [shell, path.name] if shell else [str(path)]
            result = subprocess.run(
                [*command, *args], cwd=path.parent, env=env, capture_output=True, text=True
            )
            return result, calls.read_text().splitlines()

    def assert_refused(self, result, calls):
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("4242", result.stderr)
        self.assertFalse([c for c in calls if c.endswith("stop")])

    def test_every_wrapper_refuses_while_a_daemon_may_be_building(self):
        self.assertGreaterEqual(len(WRAPPERS), 5)
        for wrapper in WRAPPERS:
            for daemon in ("BUSY", "STOP_REQUESTED", "CANCELED"):
                with self.subTest(wrapper=wrapper, daemon=daemon):
                    self.assert_refused(*self.run_wrapper(wrapper, daemon, "--stop"))

    def test_single_dash_stop_is_checked(self):
        self.assert_refused(*self.run_wrapper("gradlew", "BUSY", "-stop"))

    def test_idle_and_stopped_daemons_are_stopped(self):
        for wrapper in WRAPPERS:
            for daemon in ("IDLE", "STOPPED"):
                with self.subTest(wrapper=wrapper, daemon=daemon):
                    result, calls = self.run_wrapper(wrapper, daemon, "--stop")
                    self.assertEqual(result.returncode, 0, result.stderr)
                    self.assertTrue(calls[-1].endswith("--stop"))

    def test_a_shell_named_as_the_interpreter_can_stop(self):
        for shell in ("sh", "bash"):
            with self.subTest(shell=shell):
                result, calls = self.run_wrapper("gradlew", "IDLE", "--stop", shell=shell)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertTrue(calls[-1].endswith("--stop"))

    def test_status_keeps_the_other_arguments(self):
        _, calls = self.run_wrapper("gradlew", "IDLE", "-q", "-g", "a home", "--stop")
        self.assertTrue(calls[0].endswith("-q -g a home --status"), calls[0])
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
