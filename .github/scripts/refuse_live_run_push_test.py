#!/usr/bin/env python3
"""Tests refuse-live-run-push.sh: a push into a live Build run of its own branch is refused.

The guard is a pre-push hook, so its decision is tested as a pure function of the run list and its
main() with the gh call patched out: nothing here needs a network or a repository.
"""

import contextlib
import importlib.machinery
import importlib.util
import io
import json
import types
import unittest
from pathlib import Path
from unittest import mock

SCRIPT = Path(__file__).resolve().parent / "refuse-live-run-push.sh"
SPEC = importlib.util.spec_from_file_location(
    "refuse_live_run_push",
    SCRIPT,
    loader=importlib.machinery.SourceFileLoader("refuse_live_run_push", str(SCRIPT)),
)
guard = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(guard)


def build(run_id, status, conclusion=""):
    return {
        "workflowName": "Build",
        "status": status,
        "conclusion": conclusion,
        "databaseId": run_id,
        "headSha": "0" * 40,
        "url": f"https://github.com/grug-lang/grug-for-minecraft/actions/runs/{run_id}",
    }


def pre_commit(run_id, status):
    return {
        "workflowName": "Pre-commit",
        "status": status,
        "conclusion": "",
        "databaseId": run_id,
        "headSha": "0" * 40,
        "url": f"https://github.com/grug-lang/grug-for-minecraft/actions/runs/{run_id}",
    }


class RefusalTest(unittest.TestCase):
    def test_no_runs_allows(self):
        self.assertEqual(guard.refusal([]), "")

    def test_queued_build_refuses_naming_the_run(self):
        message = guard.refusal([build(101, "queued")])
        self.assertIn("101", message)
        self.assertIn("queued", message)
        self.assertIn("https://github.com/grug-lang/grug-for-minecraft/actions/runs/101", message)
        self.assertIn(".github/scripts/watch-run.sh 101", message)
        self.assertIn("git push --no-verify", message)

    def test_in_progress_build_refuses(self):
        self.assertIn("in_progress", guard.refusal([build(102, "in_progress")]))

    def test_completed_build_allows(self):
        self.assertEqual(guard.refusal([build(103, "completed", "success")]), "")

    def test_failed_build_allows(self):
        self.assertEqual(guard.refusal([build(104, "completed", "failure")]), "")

    def test_queued_pre_commit_allows(self):
        self.assertEqual(guard.refusal([pre_commit(105, "queued")]), "")

    def test_only_the_live_build_refuses_among_several_runs(self):
        runs = [
            pre_commit(106, "queued"),
            build(107, "completed", "success"),
        ]
        self.assertEqual(guard.refusal(runs), "")
        runs.append(build(108, "in_progress"))
        self.assertIn("108", guard.refusal(runs))

    def test_a_live_build_behind_a_finished_one_refuses(self):
        runs = [build(109, "completed", "success"), build(110, "queued")]
        self.assertIn("110", guard.refusal(runs))


class BranchRunsTest(unittest.TestCase):
    def run_gh(self, **answer):
        return mock.patch.object(
            guard.subprocess, "run", return_value=types.SimpleNamespace(**answer)
        )

    def test_parses_the_run_list(self):
        answer = {
            "returncode": 0,
            "stdout": json.dumps([build(111, "queued")]),
            "stderr": "",
        }
        with self.run_gh(**answer):
            self.assertEqual(guard.branch_runs("branch")[0]["databaseId"], 111)

    def test_asks_only_for_build_runs(self):
        """The workflow filter has to run before the limit, or ten newer runs hide a live Build."""
        answer = {"returncode": 0, "stdout": "[]", "stderr": ""}
        with self.run_gh(**answer) as run:
            guard.branch_runs("branch")
        command = run.call_args.args[0]
        self.assertIn("--workflow", command)
        self.assertEqual(command[command.index("--workflow") + 1], "build.yml")
        self.assertLess(command.index("--workflow"), command.index("--limit"))

    def test_a_failed_gh_raises(self):
        answer = {"returncode": 1, "stdout": "", "stderr": "HTTP 403: API rate limit exceeded"}
        with self.run_gh(**answer), self.assertRaises(guard.GuardUnavailable) as caught:
            guard.branch_runs("branch")
        self.assertIn("403", str(caught.exception))

    def test_a_missing_gh_raises(self):
        with mock.patch.object(guard.subprocess, "run", side_effect=FileNotFoundError("gh")):
            with self.assertRaises(guard.GuardUnavailable):
                guard.branch_runs("branch")

    def test_non_json_raises(self):
        answer = {"returncode": 0, "stdout": "not json", "stderr": ""}
        with self.run_gh(**answer), self.assertRaises(guard.GuardUnavailable):
            guard.branch_runs("branch")


class MainTest(unittest.TestCase):
    def main_with(self, branch, runs=None, error=None):
        """Runs main() with the git and gh calls patched; returns (exit code, stderr)."""
        stderr = io.StringIO()
        with contextlib.redirect_stderr(stderr):
            with mock.patch.object(guard, "current_branch", return_value=branch):
                if error is not None:
                    gh = mock.patch.object(guard, "branch_runs", side_effect=error)
                else:
                    gh = mock.patch.object(guard, "branch_runs", return_value=runs)
                with gh:
                    code = guard.main()
        return code, stderr.getvalue()

    def test_a_live_build_exits_one_with_the_message(self):
        code, stderr = self.main_with("branch", runs=[build(112, "in_progress")])
        self.assertEqual(code, 1)
        self.assertIn("112", stderr)

    def test_no_live_build_exits_zero(self):
        code, stderr = self.main_with("branch", runs=[build(113, "completed", "success")])
        self.assertEqual(code, 0)
        self.assertEqual(stderr, "")

    def test_a_detached_head_allows_without_asking_gh(self):
        stderr = io.StringIO()
        with contextlib.redirect_stderr(stderr):
            with mock.patch.object(guard, "current_branch", return_value=""):
                with mock.patch.object(guard, "branch_runs") as runs:
                    self.assertEqual(guard.main(), 0)
        runs.assert_not_called()
        self.assertEqual(stderr.getvalue(), "")

    def test_gh_failure_allows_with_a_warning(self):
        code, stderr = self.main_with(
            "branch", error=guard.GuardUnavailable("gh run list failed: HTTP 403")
        )
        self.assertEqual(code, 0)
        self.assertIn("allowing the push", stderr)

    def test_a_real_gh_failure_warns_and_allows(self):
        with contextlib.redirect_stderr(io.StringIO()) as stderr:
            with mock.patch.object(guard, "current_branch", return_value="branch"):
                with mock.patch.object(
                    guard.subprocess,
                    "run",
                    return_value=types.SimpleNamespace(
                        returncode=1, stdout="", stderr="error connecting to api.github.com"
                    ),
                ):
                    self.assertEqual(guard.main(), 0)
        self.assertIn("allowing the push", stderr.getvalue())


class CurrentBranchTest(unittest.TestCase):
    def answer(self, returncode, stdout):
        return mock.patch.object(
            guard.subprocess,
            "run",
            return_value=types.SimpleNamespace(returncode=returncode, stdout=stdout, stderr=""),
        )

    def test_a_branch_is_its_name(self):
        with self.answer(0, "push-guard\n"):
            self.assertEqual(guard.current_branch(), "push-guard")

    def test_a_detached_head_is_empty(self):
        with self.answer(0, "HEAD\n"):
            self.assertEqual(guard.current_branch(), "")

    def test_a_failed_git_is_empty(self):
        with self.answer(128, ""):
            self.assertEqual(guard.current_branch(), "")


if __name__ == "__main__":
    unittest.main()
