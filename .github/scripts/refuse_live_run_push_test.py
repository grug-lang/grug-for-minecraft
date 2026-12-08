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

    def test_the_branch_is_named_when_the_caller_has_one(self):
        message = guard.refusal([build(114, "queued")], "feature")
        self.assertIn("branch feature", message)
        self.assertNotIn("this branch", message)


class PushedBranchesTest(unittest.TestCase):
    SHA = "a" * 40
    ZERO = "0" * 40

    def test_a_push_names_its_remote_branch(self):
        lines = [f"refs/heads/feature {self.SHA} refs/heads/feature {self.ZERO}"]
        self.assertEqual(guard.pushed_branches(lines), ["feature"])

    def test_a_local_head_push_names_the_remote_branch(self):
        lines = [f"HEAD {self.SHA} refs/heads/feature {self.ZERO}"]
        self.assertEqual(guard.pushed_branches(lines), ["feature"])

    def test_a_delete_writes_no_branch(self):
        lines = [f"(delete) {self.ZERO} refs/heads/gone {self.SHA}"]
        self.assertEqual(guard.pushed_branches(lines), [])

    def test_a_tag_or_a_non_branch_ref_is_ignored(self):
        lines = [
            f"refs/tags/v1 {self.SHA} refs/tags/v1 {self.ZERO}",
            f"refs/heads/a {self.SHA} refs/notes/commits {self.ZERO}",
        ]
        self.assertEqual(guard.pushed_branches(lines), [])

    def test_order_is_kept_and_repeats_are_dropped(self):
        lines = [
            f"refs/heads/b {self.SHA} refs/heads/b {self.ZERO}",
            f"refs/heads/a {self.SHA} refs/heads/a {self.ZERO}",
            f"refs/heads/b {self.SHA} refs/heads/b {self.ZERO}",
        ]
        self.assertEqual(guard.pushed_branches(lines), ["b", "a"])

    def test_a_malformed_line_is_ignored(self):
        self.assertEqual(guard.pushed_branches(["refs/heads/a"]), [])


class RefspecLinesTest(unittest.TestCase):
    def test_a_pipe_is_read(self):
        stdin = io.StringIO("refs/heads/a a refs/heads/a 0\nrefs/heads/b b refs/heads/b 0\n")
        with mock.patch.object(guard.sys, "stdin", stdin):
            self.assertEqual(len(guard.refspec_lines()), 2)

    def test_a_terminal_is_not_read(self):
        stdin = mock.Mock()
        stdin.isatty.return_value = True
        with mock.patch.object(guard.sys, "stdin", stdin):
            self.assertIsNone(guard.refspec_lines())
        stdin.read.assert_not_called()

    def test_an_empty_pipe_is_a_push_that_writes_nothing(self):
        stdin = io.StringIO("")
        with mock.patch.object(guard.sys, "stdin", stdin):
            self.assertEqual(guard.refspec_lines(), [])

    def test_a_missing_stdin_reads_as_empty(self):
        with mock.patch.object(guard.sys, "stdin", None):
            self.assertEqual(guard.refspec_lines(), [])

    def test_a_closed_stdin_reads_as_empty(self):
        stdin = io.StringIO()
        stdin.close()
        with mock.patch.object(guard.sys, "stdin", stdin):
            self.assertEqual(guard.refspec_lines(), [])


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
            with mock.patch.object(guard, "refspec_lines", return_value=None):
                with mock.patch.object(guard, "current_branch", return_value=branch):
                    if error is not None:
                        gh = mock.patch.object(guard, "branch_runs", side_effect=error)
                    else:
                        gh = mock.patch.object(guard, "branch_runs", return_value=runs)
                    with gh:
                        code = guard.main()
        return code, stderr.getvalue()

    def main_with_refspecs(self, refspecs, by_branch, current="main"):
        """Runs main() with stdin refspecs patched; returns (exit code, stderr, gh mock, branch mock)."""
        stderr = io.StringIO()

        def answer(branch):
            if isinstance(by_branch[branch], Exception):
                raise by_branch[branch]
            return by_branch[branch]

        with contextlib.redirect_stderr(stderr):
            with mock.patch.object(guard, "refspec_lines", return_value=refspecs):
                with mock.patch.object(guard, "current_branch", return_value=current) as branch:
                    with mock.patch.object(guard, "branch_runs", side_effect=answer) as runs:
                        code = guard.main()
        return code, stderr.getvalue(), runs, branch

    def test_a_push_checks_the_branch_it_writes_not_the_checkout(self):
        refspecs = [f"refs/heads/feature {'a' * 40} refs/heads/feature {'0' * 40}"]
        code, stderr, runs, branch = self.main_with_refspecs(
            refspecs, {"feature": [build(115, "in_progress")]}, current="main"
        )
        self.assertEqual(code, 1)
        self.assertIn("feature", stderr)
        self.assertIn("115", stderr)
        runs.assert_called_once_with("feature")
        branch.assert_not_called()

    def test_a_delete_allows_without_asking_gh(self):
        refspecs = [f"(delete) {'0' * 40} refs/heads/gone {'a' * 40}"]
        code, stderr, runs, _branch = self.main_with_refspecs(refspecs, {})
        self.assertEqual(code, 0)
        self.assertEqual(stderr, "")
        runs.assert_not_called()

    def test_a_tag_only_push_allows_without_asking_gh(self):
        refspecs = [f"refs/tags/v1 {'a' * 40} refs/tags/v1 {'0' * 40}"]
        code, stderr, runs, _branch = self.main_with_refspecs(refspecs, {})
        self.assertEqual(code, 0)
        self.assertEqual(stderr, "")
        runs.assert_not_called()

    def test_every_pushed_branch_is_checked_in_order_until_one_refuses(self):
        refspecs = [
            f"refs/heads/clean {'a' * 40} refs/heads/clean {'0' * 40}",
            f"refs/heads/live {'a' * 40} refs/heads/live {'0' * 40}",
            f"refs/heads/later {'a' * 40} refs/heads/later {'0' * 40}",
        ]
        code, stderr, runs, _branch = self.main_with_refspecs(
            refspecs,
            {"clean": [build(116, "completed", "success")], "live": [build(117, "queued")]},
        )
        self.assertEqual(code, 1)
        self.assertIn("branch live", stderr)
        self.assertIn("117", stderr)
        self.assertEqual([call.args[0] for call in runs.call_args_list], ["clean", "live"])

    def test_a_gh_failure_on_one_branch_warns_and_still_checks_the_next(self):
        refspecs = [
            f"refs/heads/a {'a' * 40} refs/heads/a {'0' * 40}",
            f"refs/heads/b {'a' * 40} refs/heads/b {'0' * 40}",
        ]
        code, stderr, _runs, _branch = self.main_with_refspecs(
            refspecs,
            {
                "a": guard.GuardUnavailable("gh run list failed: HTTP 403"),
                "b": [build(118, "in_progress")],
            },
        )
        self.assertEqual(code, 1)
        self.assertIn("allowing the push to a", stderr)
        self.assertIn("118", stderr)

    def test_a_gh_failure_on_the_only_branch_allows_with_a_warning(self):
        refspecs = [f"refs/heads/a {'a' * 40} refs/heads/a {'0' * 40}"]
        code, stderr, _runs, _branch = self.main_with_refspecs(
            refspecs, {"a": guard.GuardUnavailable("gh run list failed: HTTP 403")}
        )
        self.assertEqual(code, 0)
        self.assertIn("allowing the push to a", stderr)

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
            with mock.patch.object(guard, "refspec_lines", return_value=None):
                with mock.patch.object(guard, "current_branch", return_value=""):
                    with mock.patch.object(guard, "branch_runs") as runs:
                        self.assertEqual(guard.main(), 0)
        runs.assert_not_called()
        self.assertEqual(stderr.getvalue(), "")

    def test_a_push_that_writes_nothing_allows_without_asking_gh(self):
        stderr = io.StringIO()
        with contextlib.redirect_stderr(stderr):
            with mock.patch.object(guard, "refspec_lines", return_value=[]):
                with mock.patch.object(guard, "current_branch", return_value="main") as branch:
                    with mock.patch.object(guard, "branch_runs") as runs:
                        self.assertEqual(guard.main(), 0)
        runs.assert_not_called()
        branch.assert_not_called()
        self.assertEqual(stderr.getvalue(), "")

    def test_gh_failure_allows_with_a_warning(self):
        code, stderr = self.main_with(
            "branch", error=guard.GuardUnavailable("gh run list failed: HTTP 403")
        )
        self.assertEqual(code, 0)
        self.assertIn("allowing the push", stderr)

    def test_a_real_gh_failure_warns_and_allows(self):
        with contextlib.redirect_stderr(io.StringIO()) as stderr:
            with mock.patch.object(guard, "refspec_lines", return_value=None):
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
