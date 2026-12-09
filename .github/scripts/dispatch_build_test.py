#!/usr/bin/env python3
"""Tests dispatch-build.py: a dispatch refuses only when it would cancel the branch's own run.

`build.yml`'s concurrency group is the ref for every ref but `main`, and the run id for each main
run, so only a branch's `push` and `workflow_dispatch` runs share the group a dispatch would join: a
`pull_request` run is on `refs/pull/<n>/merge`, and nothing on `main` is in the same group as a
dispatch there. The cases below pin that, the exact `gh` argv, and the exit code of each outcome. A
fake `gh` first on PATH answers the run list, so no case reaches GitHub.
"""

import contextlib
import importlib.util
import io
import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest import mock

HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("dispatch_build", HERE / "dispatch-build.py")
dispatch_build = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(dispatch_build)

BRANCH = "jei-panel"

# A build.yml that sets a job `if` to false runs the light tier, in either spelling; one that sets
# none is the full pipeline, which a branch dispatch may only run when it says `--full` or narrows its
# inputs.
BUILD_YML_LIGHT = "jobs:\n  discover:\n    if:  false\n  coverage:\n    if: ${{ false }}\n"
BUILD_YML_FULL = "jobs:\n  discover:\n"
# The same full pipeline with a comment that mentions the text: a comment disables nothing.
BUILD_YML_COMMENT = (
    "jobs:\n  # if: false would narrow this, but a comment is not a job\n  discover:\n"
)

# A fake `gh` for main(): `run list` answers FAKE_GH_STDOUT with FAKE_GH_EXIT, every other call is
# recorded in FAKE_GH_ARGS and answers FAKE_GH_RUN_EXIT, so a case says what GitHub answered without
# reaching it.
FAKE_GH = """#!/usr/bin/env bash
printf '%s\\n' "$@" >> "$FAKE_GH_ARGS"
if [ "$1" = "run" ] && [ "$2" = "list" ]; then
  printf '%s' "$FAKE_GH_STDOUT"
  exit "${FAKE_GH_EXIT:-0}"
fi
exit "${FAKE_GH_RUN_EXIT:-0}"
"""


def run(
    status,
    event="workflow_dispatch",
    conclusion="",
    run_id=46537922101,
    sha="03727651e",
    created="2026-11-30T10:00:00Z",
):
    # The conclusion is here for the finished cases: neither it nor anything but the status and the
    # event changes the decision, so a red or cancelled run is as safe to dispatch over as a green
    # one.
    return {
        "databaseId": run_id,
        "status": status,
        "event": event,
        "conclusion": conclusion,
        "headSha": sha,
        "createdAt": created,
    }


class BlockingRunTest(unittest.TestCase):
    def test_no_runs_blocks_nothing(self):
        self.assertIsNone(dispatch_build.blocking_run(BRANCH, []))

    def test_a_finished_success_blocks_nothing(self):
        self.assertIsNone(
            dispatch_build.blocking_run(BRANCH, [run("completed", "push", "success")])
        )

    def test_a_finished_failure_blocks_nothing(self):
        self.assertIsNone(
            dispatch_build.blocking_run(BRANCH, [run("completed", "push", "failure")])
        )

    def test_a_finished_cancelled_run_blocks_nothing(self):
        self.assertIsNone(
            dispatch_build.blocking_run(BRANCH, [run("completed", "push", "cancelled")])
        )

    def test_every_unfinished_status_blocks(self):
        for status in ("queued", "in_progress", "requested", "pending", "waiting"):
            with self.subTest(status=status):
                newest = run(status, "push")
                self.assertIs(dispatch_build.blocking_run(BRANCH, [newest]), newest)

    def test_a_queued_push_run_blocks(self):
        queued = run("queued", "push")
        self.assertIs(dispatch_build.blocking_run(BRANCH, [queued]), queued)

    def test_an_in_progress_dispatch_run_blocks(self):
        running = run("in_progress", "workflow_dispatch")
        self.assertIs(dispatch_build.blocking_run(BRANCH, [running]), running)

    def test_a_pull_request_run_does_not_block(self):
        # A pull request's run is on refs/pull/<n>/merge, a concurrency group of its own.
        pull = run("in_progress", "pull_request")
        self.assertIsNone(dispatch_build.blocking_run(BRANCH, [pull]))

    def test_a_pull_request_run_does_not_hide_the_branchs_own_run(self):
        pull = run("in_progress", "pull_request", run_id=46544364914)
        pushed = run("queued", "push", run_id=46544364915, created="2026-11-30T09:00:00Z")
        self.assertIs(dispatch_build.blocking_run(BRANCH, [pull, pushed]), pushed)

    def test_main_never_blocks(self):
        # Every main run is its own group, so the four-hourly check may dispatch over one.
        for ref in ("main", "refs/heads/main"):
            with self.subTest(ref=ref):
                running = run("in_progress", "workflow_dispatch")
                self.assertIsNone(dispatch_build.blocking_run(ref, [running]))

    def test_the_newest_group_run_decides(self):
        newest = run("completed", "push", run_id=46537922101, created="2026-11-30T11:00:00Z")
        older = run("in_progress", "push", run_id=46536423505, created="2026-11-30T09:00:00Z")
        self.assertIsNone(dispatch_build.blocking_run(BRANCH, [newest, older]))

    def test_an_unfinished_newest_group_run_decides_over_an_older_one(self):
        newest = run("in_progress", "push", run_id=46537922101, created="2026-11-30T11:00:00Z")
        older = run("completed", "push", run_id=46536423505, created="2026-11-30T09:00:00Z")
        self.assertIs(dispatch_build.blocking_run(BRANCH, [newest, older]), newest)


class ArgvTest(unittest.TestCase):
    def test_the_run_list_is_pinned(self):
        self.assertEqual(
            dispatch_build.list_argv(BRANCH),
            [
                "gh",
                "run",
                "list",
                "--workflow",
                "build.yml",
                "--branch",
                BRANCH,
                "--limit",
                "20",
                "--json",
                "databaseId,status,event,headSha,createdAt",
            ],
        )

    def test_the_dispatch_is_pinned(self):
        self.assertEqual(
            dispatch_build.dispatch_argv(BRANCH, ["-f", "mods=jei", "-f", "repeats=2"]),
            [
                "gh",
                "workflow",
                "run",
                "build.yml",
                "--ref",
                BRANCH,
                "-f",
                "mods=jei",
                "-f",
                "repeats=2",
            ],
        )

    def test_the_list_asks_for_the_event_column(self):
        # The decision reads the event, so a list without that column could not make it.
        self.assertIn("event", dispatch_build.list_argv(BRANCH)[-1].split(","))


class RefusalTest(unittest.TestCase):
    def test_the_refusal_names_the_run_and_the_watch_command(self):
        message = dispatch_build.refusal(run("in_progress", "push"))
        self.assertIn("46537922101", message)
        self.assertIn(".github/scripts/watch-run.sh 46537922101", message)
        self.assertIn("in_progress", message)
        self.assertIn("push", message)
        self.assertIn("03727651e", message)
        self.assertIn("2026-11-30T10:00:00Z", message)

    def test_the_refusal_says_a_dispatch_would_cancel_it(self):
        self.assertIn("cancel", dispatch_build.refusal(run("queued")))


class WaitForRunTest(unittest.TestCase):
    """The poll that turns a dispatch into the run id its caller has to watch."""

    def answer(self, *answers):
        """A list_runs answering each entry in turn, then the last one for ever."""
        calls = []

        def list_runs(ref):
            calls.append(ref)
            return answers[min(len(calls) - 1, len(answers) - 1)]

        return list_runs, calls

    def test_the_run_that_was_not_there_before_is_the_one_named(self):
        list_runs, _ = self.answer(
            ([run("queued", run_id=1)], ""),
            ([run("queued", run_id=2), run("queued", run_id=1)], ""),
        )
        slept = []
        found, problem = dispatch_build.wait_for_run(
            BRANCH, {1}, polls=3, list_runs=list_runs, sleep=slept.append
        )
        self.assertEqual(found["databaseId"], 2)
        self.assertEqual(problem, "")
        # One pause between two polls, and none after the answer.
        self.assertEqual(slept, [dispatch_build.LAUNCH_POLL_SECONDS])

    def test_a_run_listed_on_the_first_poll_is_named_without_a_pause(self):
        list_runs, calls = self.answer(([run("queued", run_id=2)], ""))
        slept = []
        found, problem = dispatch_build.wait_for_run(
            BRANCH, set(), polls=3, list_runs=list_runs, sleep=slept.append
        )
        self.assertEqual(found["databaseId"], 2)
        self.assertEqual(problem, "")
        self.assertEqual(len(calls), 1)
        self.assertEqual(slept, [])

    def test_a_run_first_listed_on_the_last_poll_is_named(self):
        list_runs, calls = self.answer(
            ([run("queued", run_id=1)], ""),
            ([run("queued", run_id=1)], ""),
            ([run("queued", run_id=2), run("queued", run_id=1)], ""),
        )
        slept = []
        found, problem = dispatch_build.wait_for_run(
            BRANCH, {1}, polls=3, list_runs=list_runs, sleep=slept.append
        )
        self.assertEqual(found["databaseId"], 2)
        self.assertEqual(problem, "")
        self.assertEqual(len(calls), 3)
        self.assertEqual(len(slept), 2)

    def test_a_push_run_that_appears_during_the_poll_is_not_named(self):
        # A push shares the branch's concurrency group but is not the run the dispatch started, so
        # its id is not the answer to the question asked here.
        list_runs, calls = self.answer(([run("queued", "push", run_id=7)], ""))
        found, _ = dispatch_build.wait_for_run(
            BRANCH, set(), polls=3, list_runs=list_runs, sleep=lambda s: None
        )
        self.assertIsNone(found)
        self.assertEqual(len(calls), 3)

    def test_a_pull_request_run_that_appears_during_the_poll_is_not_named(self):
        # A pull request sync's run is on refs/pull/<n>/merge, another group entirely.
        list_runs, calls = self.answer(([run("queued", "pull_request", run_id=7)], ""))
        found, _ = dispatch_build.wait_for_run(
            BRANCH, set(), polls=2, list_runs=list_runs, sleep=lambda s: None
        )
        self.assertIsNone(found)
        self.assertEqual(len(calls), 2)

    def test_the_dispatchs_run_is_named_beside_runs_of_the_other_events(self):
        list_runs, _ = self.answer(
            (
                [
                    run("queued", "pull_request", run_id=8),
                    run("queued", "push", run_id=7),
                    run("queued", "workflow_dispatch", run_id=9),
                ],
                "",
            )
        )
        found, _ = dispatch_build.wait_for_run(
            BRANCH, set(), polls=1, list_runs=list_runs, sleep=lambda s: None
        )
        self.assertEqual(found["databaseId"], 9)

    def test_an_unreadable_list_is_retried_rather_than_reported(self):
        list_runs, calls = self.answer((None, "boom"), ([run("queued", run_id=9)], ""))
        found, problem = dispatch_build.wait_for_run(
            BRANCH, set(), polls=2, list_runs=list_runs, sleep=lambda s: None
        )
        self.assertEqual(found["databaseId"], 9)
        self.assertEqual(problem, "")
        self.assertEqual(len(calls), 2)

    def test_a_run_that_never_appears_is_none_after_the_last_poll(self):
        list_runs, calls = self.answer(([run("queued", run_id=1)], ""))
        slept = []
        found, problem = dispatch_build.wait_for_run(
            BRANCH, {1}, polls=3, list_runs=list_runs, sleep=slept.append
        )
        self.assertIsNone(found)
        self.assertEqual(problem, "")
        self.assertEqual(len(calls), 3)
        self.assertEqual(len(slept), 2)

    def test_the_last_problem_comes_back_with_the_missing_run(self):
        # Five minutes of 403s is not a list that merely lacks the run, and the caller is told why.
        list_runs, calls = self.answer(
            (None, "could not read the newest Build runs of 'jei-panel' (gh exited 1)"),
            (None, "could not read the newest Build runs of 'jei-panel' (HTTP 403: quota spent)"),
        )
        found, problem = dispatch_build.wait_for_run(
            BRANCH, set(), polls=2, list_runs=list_runs, sleep=lambda s: None
        )
        self.assertIsNone(found)
        self.assertIn("HTTP 403: quota spent", problem)
        self.assertEqual(len(calls), 2)


class NarrowingTest(unittest.TestCase):
    """Which `-f` inputs count as an accept dispatch, and which build.yml is the light tier."""

    def test_an_accept_dispatch_is_read_from_either_golden_input(self):
        for gh_args in (
            ["-f", "accept=true"],
            ["-f", "update-goldens=true"],
            ["-faccept=true"],
            ["--field", "accept=true"],
            ["-F", "accept=true"],
            ["-Faccept=true"],
            ["--field=accept=true"],
            ["-F", "update-goldens=true"],
            ["-F", "accept=TRUE"],
        ):
            with self.subTest(gh_args=gh_args):
                self.assertTrue(dispatch_build.accepts_goldens(gh_args))

    def test_no_input_and_the_defaults_are_not_an_accept_dispatch(self):
        for gh_args in (
            [],
            ["-f", "accept=false"],
            ["-f", "accept="],
            ["-F", "accept=false"],
            ["-F", "accept="],
            ["-f", "mods=coverage"],
            ["-f", "repeats=3"],
            ["-f", "base=main"],
        ):
            with self.subTest(gh_args=gh_args):
                self.assertFalse(dispatch_build.accepts_goldens(gh_args))

    def test_an_if_false_job_is_the_light_tier(self):
        self.assertTrue(dispatch_build.disables_jobs(BUILD_YML_LIGHT))
        self.assertFalse(dispatch_build.disables_jobs(BUILD_YML_FULL))

    def test_either_spelling_of_a_disabled_job_is_the_light_tier(self):
        for build_yml in (
            "jobs:\n  discover:\n    if: false\n",
            "jobs:\n  discover:\n    if:  false\n",
            "jobs:\n  discover:\n    if: ${{ false }}\n",
            "jobs:\n  discover:\n    if: ${{false}}\n",
            "jobs:\n  discover:\n    if: 'false'\n",
        ):
            with self.subTest(build_yml=build_yml):
                self.assertTrue(dispatch_build.disables_jobs(build_yml))

    def test_a_comment_that_mentions_if_false_is_not_the_light_tier(self):
        self.assertFalse(dispatch_build.disables_jobs(BUILD_YML_COMMENT))

    def test_a_job_that_is_not_disabled_is_the_full_pipeline(self):
        for build_yml in (
            "jobs:\n  discover:\n    if: true\n",
            "jobs:\n  discover:\n    if: ${{ true }}\n",
            "jobs:\n  discover:\n    runs-on: ubuntu-latest\n",
            "jobs: {}\n",
            "",
        ):
            with self.subTest(build_yml=build_yml):
                self.assertFalse(dispatch_build.disables_jobs(build_yml))


class MainTest(unittest.TestCase):
    """main()'s exit codes and its own `gh` calls, against a fake `gh` first on PATH."""

    def gh(
        self,
        runs,
        list_exit=0,
        dispatch_exit=0,
        stdout=None,
        started=None,
        problem="",
        ref=None,
        gh_args=None,
        build_yml=BUILD_YML_LIGHT,
        full=False,
    ):
        """Run main() with a fake gh; return its exit code and the argv that gh recorded."""
        with tempfile.TemporaryDirectory() as tmp:
            tmp = Path(tmp)
            (tmp / "gh").write_text(FAKE_GH)
            (tmp / "gh").chmod(0o755)
            args = tmp / "args"
            # os.environ's own mapping is patched, not rebound: a child inherits the real
            # environment, so a rebound dict would never reach the fake gh.
            with (
                mock.patch.dict(
                    os.environ,
                    {
                        "PATH": f"{tmp}:{os.environ['PATH']}",
                        "FAKE_GH_STDOUT": stdout if stdout is not None else json.dumps(runs),
                        "FAKE_GH_EXIT": str(list_exit),
                        "FAKE_GH_RUN_EXIT": str(dispatch_exit),
                        "FAKE_GH_ARGS": str(args),
                    },
                ),
                mock.patch.object(
                    dispatch_build, "wait_for_run", return_value=(started, problem)
                ) as self.waited,
                mock.patch.object(
                    dispatch_build,
                    "read_build_yml",
                    return_value=(
                        build_yml,
                        "" if build_yml is not None else "could not read the ref's build.yml",
                    ),
                ) as self.read,
            ):
                main_args = ["--full"] if full else []
                main_args += [
                    ref or BRANCH,
                    *(gh_args if gh_args is not None else ["-f", "mods=jei"]),
                ]
                code = dispatch_build.main(main_args)
            argv = args.read_text().splitlines() if args.exists() else []
        return code, argv

    def test_a_refusal_exits_2_and_dispatches_nothing(self):
        code, argv = self.gh([run("in_progress", "push")])
        self.assertEqual(code, 2)
        # The fake gh records "$@", which is the argv without the program name.
        self.assertEqual(argv, dispatch_build.list_argv(BRANCH)[1:])

    def test_a_pull_request_run_dispatches(self):
        code, argv = self.gh([run("in_progress", "pull_request")])
        self.assertEqual(code, 0)
        self.assertEqual(
            argv,
            dispatch_build.list_argv(BRANCH)[1:]
            + dispatch_build.dispatch_argv(BRANCH, ["-f", "mods=jei"])[1:],
        )

    def test_a_failed_gh_list_exits_1(self):
        code, argv = self.gh([], list_exit=1)
        self.assertEqual(code, 1)
        self.assertEqual(argv, dispatch_build.list_argv(BRANCH)[1:])

    def test_an_unparsable_answer_exits_1(self):
        code, argv = self.gh([], stdout="not json")
        self.assertEqual(code, 1)
        self.assertEqual(argv, dispatch_build.list_argv(BRANCH)[1:])

    def test_a_failed_dispatch_passes_its_exit_code_through(self):
        code, _ = self.gh([], dispatch_exit=7)
        self.assertEqual(code, 7)

    def test_the_run_it_started_is_named_with_its_watch_command(self):
        started = run("queued", run_id=46537922999)
        with contextlib.redirect_stdout(io.StringIO()) as out:
            code, _ = self.gh([], started=started)
        self.assertEqual(code, 0)
        self.assertIn("46537922999", out.getvalue())
        self.assertIn(".github/scripts/watch-run.sh 46537922999", out.getvalue())

    def test_the_wait_is_told_exactly_the_runs_the_list_held(self):
        # A run id the list held before the dispatch is not the dispatch's, so it must be known;
        # passing an empty set would make every listed run look like the one just started.
        listed = [
            run("completed", "push", run_id=11),
            run("in_progress", "pull_request", run_id=12),
        ]
        self.gh(listed, started=run("queued", run_id=13))
        self.assertEqual(self.waited.call_args.args[1], {11, 12})

    def test_an_unlisted_run_names_the_last_problem_reading_the_list(self):
        with contextlib.redirect_stderr(io.StringIO()) as err:
            code, _ = self.gh(
                [], started=None, problem="could not read the newest Build runs (HTTP 403)"
            )
        # The dispatch itself succeeded, so a list this wrapper could not read does not fail it.
        self.assertEqual(code, 0)
        self.assertIn("HTTP 403", err.getvalue())
        self.assertIn("do not dispatch this ref again", err.getvalue())

    def test_main_does_not_wait_for_a_run(self):
        # A main run cancels nothing, so its id names nothing and the caller may dispatch again.
        for ref in dispatch_build.MAIN_REFS:
            with self.subTest(ref=ref):
                with contextlib.redirect_stdout(io.StringIO()):
                    code, argv = self.gh([], ref=ref, started=run("queued", run_id=46537922999))
                self.assertEqual(code, 0)
                self.waited.assert_not_called()
                self.assertEqual(
                    argv,
                    dispatch_build.list_argv(ref)[1:]
                    + dispatch_build.dispatch_argv(ref, ["-f", "mods=jei"])[1:],
                )
                self.waited.reset_mock()

    def test_a_failed_main_dispatch_passes_its_exit_code_through(self):
        code, _ = self.gh([], ref="main", dispatch_exit=7)
        self.assertEqual(code, 7)
        self.waited.assert_not_called()

    def test_an_unlisted_run_is_called_in_flight_not_failed(self):
        with contextlib.redirect_stderr(io.StringIO()) as err:
            code, argv = self.gh([], started=None)
        self.assertEqual(code, 0)
        self.assertIn("in flight", err.getvalue())
        self.assertIn("do not dispatch this ref again", err.getvalue())
        # The dispatch still happened, so the argv ends with it whatever the list shows.
        self.assertEqual(
            argv[len(dispatch_build.list_argv(BRANCH)) - 1 :],
            dispatch_build.dispatch_argv(BRANCH, ["-f", "mods=jei"])[1:],
        )

    def test_a_refused_dispatch_does_not_wait_for_a_run(self):
        code, _ = self.gh([run("in_progress", "push")])
        self.assertEqual(code, 2)
        self.waited.assert_not_called()

    def test_a_usage_error_exits_1_not_2(self):
        with self.assertRaises(SystemExit) as caught:
            dispatch_build.main([])
        self.assertEqual(caught.exception.code, 1)

    def test_a_full_branch_dispatch_without_the_light_tier_is_refused(self):
        with contextlib.redirect_stderr(io.StringIO()) as err:
            code, argv = self.gh([], gh_args=[], build_yml=BUILD_YML_FULL)
        self.assertEqual(code, 2)
        self.assertIn("full pipeline", err.getvalue())
        self.assertIn("--full", err.getvalue())
        # Refused before `gh workflow run`, so the only call is the run list.
        self.assertEqual(argv, dispatch_build.list_argv(BRANCH)[1:])
        self.waited.assert_not_called()

    def test_full_before_the_ref_dispatches_a_full_branch_run(self):
        code, argv = self.gh(
            [], gh_args=[], build_yml=BUILD_YML_FULL, full=True, started=run("queued")
        )
        self.assertEqual(code, 0)
        self.assertEqual(
            argv,
            dispatch_build.list_argv(BRANCH)[1:] + dispatch_build.dispatch_argv(BRANCH, [])[1:],
        )

    def test_a_light_tier_ref_dispatches_without_narrowing(self):
        code, _ = self.gh([], gh_args=[], build_yml=BUILD_YML_LIGHT, started=run("queued"))
        self.assertEqual(code, 0)

    def test_an_accept_dispatch_dispatches_without_reading_the_build_yml(self):
        code, _ = self.gh(
            [],
            gh_args=["-f", "accept=true", "-f", "update-goldens=true"],
            build_yml=BUILD_YML_FULL,
            started=run("queued"),
        )
        self.assertEqual(code, 0)
        self.read.assert_not_called()

    def test_an_accept_dispatch_sent_with_the_F_alias_dispatches_without_reading_the_build_yml(
        self,
    ):
        code, _ = self.gh(
            [],
            gh_args=["-F", "accept=true", "-F", "update-goldens=true", "-F", "mods=buildcraft"],
            build_yml=BUILD_YML_FULL,
            started=run("queued"),
        )
        self.assertEqual(code, 0)
        self.read.assert_not_called()

    def test_a_comment_mentioning_if_false_does_not_allow_a_full_branch_dispatch(self):
        with contextlib.redirect_stderr(io.StringIO()) as err:
            code, argv = self.gh([], gh_args=[], build_yml=BUILD_YML_COMMENT)
        self.assertEqual(code, 2)
        self.assertIn("full pipeline", err.getvalue())
        self.assertEqual(argv, dispatch_build.list_argv(BRANCH)[1:])
        self.waited.assert_not_called()

    def test_main_is_never_refused_for_the_full_pipeline(self):
        for ref in dispatch_build.MAIN_REFS:
            with self.subTest(ref=ref):
                with contextlib.redirect_stdout(io.StringIO()):
                    code, _ = self.gh([], ref=ref, gh_args=[], build_yml=BUILD_YML_FULL)
                self.assertEqual(code, 0)
                self.read.assert_not_called()
                self.read.reset_mock()

    def test_an_unreadable_build_yml_allows_the_dispatch_and_says_why(self):
        with contextlib.redirect_stderr(io.StringIO()) as err:
            code, _ = self.gh([], gh_args=[], build_yml=None, started=run("queued"))
        self.assertEqual(code, 0)
        self.assertIn("allowed whatever its size", err.getvalue())


if __name__ == "__main__":
    unittest.main()
