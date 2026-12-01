#!/usr/bin/env python3
"""Tests dispatch-build.py: a dispatch refuses while the ref's newest Build run is going.

The decision is a pure function over `gh run list`'s answer, so every status is a case here and no
case reaches GitHub. The refusal's words are checked too, because they are what tells a person which
run to watch instead.
"""

import importlib.util
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("dispatch_build", HERE / "dispatch-build.py")
dispatch_build = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(dispatch_build)


def run(
    status,
    conclusion="",
    run_id=46537922101,
    sha="03727651e",
    created="2026-11-30T10:00:00Z",
):
    # The conclusion is here for the finished cases: neither it nor the dispatch event changes the
    # decision, which reads only the status, so a red or cancelled run is as safe to dispatch over
    # as a green one.
    return {
        "databaseId": run_id,
        "status": status,
        "conclusion": conclusion,
        "headSha": sha,
        "event": "workflow_dispatch",
        "createdAt": created,
    }


class BlockingRunTest(unittest.TestCase):
    def test_no_runs_blocks_nothing(self):
        self.assertIsNone(dispatch_build.blocking_run([]))

    def test_a_finished_success_blocks_nothing(self):
        self.assertIsNone(dispatch_build.blocking_run([run("completed", "success")]))

    def test_a_finished_failure_blocks_nothing(self):
        self.assertIsNone(dispatch_build.blocking_run([run("completed", "failure")]))

    def test_a_finished_cancelled_run_blocks_nothing(self):
        self.assertIsNone(dispatch_build.blocking_run([run("completed", "cancelled")]))

    def test_every_unfinished_status_blocks(self):
        for status in ("queued", "in_progress", "requested", "pending", "waiting"):
            with self.subTest(status=status):
                newest = run(status)
                self.assertIs(dispatch_build.blocking_run([newest]), newest)

    def test_the_newest_run_decides(self):
        newest = run("completed", run_id=46537922101, created="2026-11-30T11:00:00Z")
        older = run("in_progress", run_id=46536423505, created="2026-11-30T09:00:00Z")
        self.assertIsNone(dispatch_build.blocking_run([newest, older]))

    def test_an_unfinished_newest_run_decides_over_an_older_one(self):
        newest = run("in_progress", run_id=46537922101, created="2026-11-30T11:00:00Z")
        older = run("completed", run_id=46536423505, created="2026-11-30T09:00:00Z")
        self.assertIs(dispatch_build.blocking_run([newest, older]), newest)


class RefusalTest(unittest.TestCase):
    def test_the_refusal_names_the_run_and_the_watch_command(self):
        message = dispatch_build.refusal(run("in_progress"))
        self.assertIn("46537922101", message)
        self.assertIn(".github/scripts/watch-run.sh 46537922101", message)
        self.assertIn("in_progress", message)
        self.assertIn("03727651e", message)
        self.assertIn("2026-11-30T10:00:00Z", message)

    def test_the_refusal_says_a_dispatch_would_cancel_it(self):
        self.assertIn("cancel", dispatch_build.refusal(run("queued")))


if __name__ == "__main__":
    unittest.main()
