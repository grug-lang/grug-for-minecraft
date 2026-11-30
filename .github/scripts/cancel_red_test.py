#!/usr/bin/env python3
"""Tests cancel-red.py: a proof dispatch is cancelled by its first failed non-exempt job (#1343,
#2052)."""

import importlib.util
import subprocess
import unittest
from pathlib import Path
from unittest import mock

import yaml

HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("cancel_red", HERE / "cancel-red.py")
cancel_red = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(cancel_red)


class ExemptionTest(unittest.TestCase):
    def test_the_exemption_set_is_exactly_kh1343s(self):
        # Pinned literally, so a quieter rewrite of the module's own set fails here rather than
        # making every assertion below agree with it.
        self.assertEqual(
            cancel_red.EXEMPT_JOBS,
            frozenset({"layer", "smoketest", "smoke", "windows", "windows-installed"}),
        )

    def test_exempt_jobs_do_not_cancel(self):
        for job_id in ("layer", "smoketest", "smoke", "windows", "windows-installed"):
            self.assertFalse(cancel_red.cancels(job_id), job_id)

    def test_real_failures_still_cancel(self):
        for job_id in (
            "discover",
            "native-windows",
            "core",
            "build",
            "multiplayer",
            "reference",
            "universal",
            "production",
            "coverage",
        ):
            self.assertTrue(cancel_red.cancels(job_id), job_id)


class RetryTest(unittest.TestCase):
    """The first proof dispatch of #2052 met an HTTP 502 here, so a transient answer is retried."""

    def asked(self, *errors):
        """A fake `gh api` that fails with each error in turn and then succeeds."""
        calls = []

        def run(*args, **kwargs):
            calls.append(args)
            if len(calls) <= len(errors):
                raise subprocess.CalledProcessError(1, "gh", stderr=errors[len(calls) - 1])
            return subprocess.CompletedProcess(args, 0)

        patches = (
            mock.patch.object(cancel_red.subprocess, "run", run),
            mock.patch.object(cancel_red.time, "sleep", lambda _: None),
        )
        for patch in patches:
            patch.start()
            self.addCleanup(patch.stop)
        return calls

    def test_a_server_error_is_retried(self):
        calls = self.asked("gh: Server Error (HTTP 502)")
        self.assertTrue(cancel_red.cancel("o/r", "1"))
        self.assertEqual(len(calls), 2)

    def test_every_attempt_failing_returns_false(self):
        calls = self.asked("gh: Server Error (HTTP 502)", "gh: Server Error (HTTP 502)")
        self.assertFalse(cancel_red.cancel("o/r", "1", attempts=2))
        self.assertEqual(len(calls), 2)

    def test_a_race_with_another_cancel_is_not_retried(self):
        calls = self.asked("gh: Cannot cancel a completed run (HTTP 409)")
        self.assertTrue(cancel_red.cancel("o/r", "1"))
        self.assertEqual(len(calls), 1)


class WorkflowTest(unittest.TestCase):
    """build.yml really carries the step where it should, and gates it as #2052 says."""

    @staticmethod
    def jobs():
        return yaml.safe_load((HERE.parent / "workflows" / "build.yml").read_text())["jobs"]

    @staticmethod
    def cancel_steps(job):
        return [s for s in job.get("steps", []) if "cancel-red.py" in str(s.get("run", ""))]

    def test_every_job_that_should_cancel_has_the_step(self):
        jobs = self.jobs()
        with_step = {name for name, job in jobs.items() if self.cancel_steps(job)}
        # `pr gate` runs only on a pull request, which a cancel never touches.
        expected = set(jobs) - set(cancel_red.EXEMPT_JOBS) - {"pr-gate"}
        self.assertEqual(with_step, expected)

    def test_the_step_runs_on_failure_only_for_a_dispatch_off_main(self):
        for name, job in self.jobs().items():
            for step in self.cancel_steps(job):
                condition = str(step["if"])
                self.assertIn("failure()", condition, name)
                self.assertIn("github.event_name == 'workflow_dispatch'", condition, name)
                self.assertIn("github.ref != 'refs/heads/main'", condition, name)
                self.assertIn("inputs.base != ''", condition, name)
                self.assertIn("inputs.mods != ''", condition, name)

    def test_the_step_names_its_own_job(self):
        for name, job in self.jobs().items():
            for step in self.cancel_steps(job):
                self.assertIn('--own-job "${{ github.job }}"', str(step["run"]), name)

    def test_the_step_runs_python_on_windows_too(self):
        # `native-windows` is a windows-2025 runner, whose image guarantees python.exe but not
        # python3.exe, so a hardcoded `python3` would exit 127 and never cancel there.
        for name, job in self.jobs().items():
            for step in self.cancel_steps(job):
                self.assertIn(
                    "runner.os == 'Windows' && 'python' || 'python3'", str(step["run"]), name
                )

    def test_the_step_is_the_jobs_last_and_follows_its_checkout(self):
        # Last, so the failing leg still uploads its logs and captures before the run ends; after a
        # checkout, because the script is a file of this repository.
        for name, job in self.jobs().items():
            steps = job.get("steps", [])
            cancel_at = [i for i, s in enumerate(steps) if "cancel-red.py" in str(s.get("run", ""))]
            if not cancel_at:
                continue
            self.assertEqual(cancel_at, [len(steps) - 1], name)
            checkouts = [
                i
                for i, s in enumerate(steps)
                if str(s.get("uses", "")).startswith("actions/checkout@")
            ]
            self.assertTrue(checkouts, name)
            self.assertLess(checkouts[0], cancel_at[0], name)

    def test_every_job_that_cancels_may_write_actions(self):
        # A job-level permissions block replaces the workflow's, so each of these needs both keys.
        permissions = {"contents": "read", "actions": "write"}
        for name, job in self.jobs().items():
            if self.cancel_steps(job):
                self.assertEqual(job.get("permissions"), permissions, name)


if __name__ == "__main__":
    unittest.main()
