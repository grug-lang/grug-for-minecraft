#!/usr/bin/env python3
"""Tests sweep-due.py: the cache sweep is dispatched when its six-hourly interval is due (#2457)."""

import contextlib
import datetime
import http.server
import importlib.util
import io
import json
import os
import threading
import unittest
from pathlib import Path
from urllib.parse import parse_qs, urlparse

HERE = Path(__file__).resolve().parent

SPEC = importlib.util.spec_from_file_location("sweep_due", HERE / "sweep-due.py")
sweep_due = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(sweep_due)

SLUG = "test/repo"
WORKFLOW = "sweep-caches.yml"
RUNS = f"/repos/{SLUG}/actions/workflows/{WORKFLOW}/runs"
DISPATCH = f"/repos/{SLUG}/actions/workflows/{WORKFLOW}/dispatches"


def stamp(delta):
    """A GitHub timestamp the given span from now, in the Z form the API returns."""
    moment = datetime.datetime.now(datetime.timezone.utc) - delta
    return moment.strftime("%Y-%m-%dT%H:%M:%SZ")


def run(run_id, age, status="completed", conclusion="success"):
    return {
        "id": run_id,
        "created_at": stamp(age),
        "event": "workflow_dispatch",
        "status": status,
        "conclusion": conclusion,
        "head_branch": "main",
        "html_url": f"https://example/{run_id}",
    }


class ApiHandler(http.server.BaseHTTPRequestHandler):
    """Serves the sweep's dispatch-run listing and the dispatch it may send."""

    def _reply(self, status, body=None):
        self.send_response(status)
        if body is not None:
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(json.dumps(body).encode())
        else:
            self.end_headers()

    def do_GET(self):
        parsed = urlparse(self.path)
        self.server.requests.append(("GET", parsed.path, parsed.query, None))
        if parsed.path != RUNS:
            self._reply(404)
            return
        self.server.listing_count += 1
        if self.server.fail_listing or self.server.listing_count in self.server.fail_listing_at:
            self._reply(500)
            return
        runs = self.server.routes["sweeps"]
        if self.server.sequence:
            runs = self.server.sequence.pop(0)
        self._reply(200, {"total_count": len(runs), "workflow_runs": runs})

    def do_POST(self):
        parsed = urlparse(self.path)
        length = int(self.headers.get("Content-Length") or 0)
        body = json.loads(self.rfile.read(length) or b"{}")
        self.server.requests.append(("POST", parsed.path, parsed.query, body))
        if parsed.path != DISPATCH:
            self._reply(404)
            return
        if self.server.refuse_dispatch:
            self._reply(500)
            return
        self._reply(204)

    def log_message(self, *args):
        pass


class SweepDueTest(unittest.TestCase):
    ENV = (
        "GITHUB_API_URL",
        "GITHUB_REPOSITORY",
        "GITHUB_TOKEN",
        "GITHUB_EVENT_NAME",
        "GITHUB_REF_NAME",
    )

    def setUp(self):
        self.server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), ApiHandler)
        self.server.routes = {"sweeps": []}
        self.server.fail_listing = False
        # The listings (1-based) that fail, so a test can break the second read alone.
        self.server.fail_listing_at = set()
        self.server.listing_count = 0
        self.server.refuse_dispatch = False
        self.server.requests = []
        # The listing the check reads second, so a test can show a sweep another path started
        # between the two reads.
        self.server.sequence = []
        self.thread = threading.Thread(target=self.server.serve_forever)
        self.thread.start()
        self.saved_env = {name: os.environ.get(name) for name in self.ENV}
        os.environ["GITHUB_API_URL"] = f"http://127.0.0.1:{self.server.server_address[1]}"
        os.environ["GITHUB_REPOSITORY"] = SLUG
        os.environ["GITHUB_TOKEN"] = "test-token"
        # A schedule or a Build completion is the common case, so the tests default to a check on
        # the default branch, which a manual check may not be.
        os.environ["GITHUB_EVENT_NAME"] = "push"
        os.environ["GITHUB_REF_NAME"] = "main"

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()
        for name, value in self.saved_env.items():
            if value is None:
                os.environ.pop(name, None)
            else:
                os.environ[name] = value

    def run_script(self, *args):
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = sweep_due.main(list(args))
        return code, out.getvalue(), err.getvalue()

    def dispatched(self):
        return [body for method, path, query, body in self.server.requests if method == "POST"]

    def listings(self):
        return [
            (path, parse_qs(query))
            for method, path, query, body in self.server.requests
            if method == "GET"
        ]

    # The cases the check exists for.

    def test_a_sweep_past_the_interval_dispatches(self):
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])
        self.assertIn("at least the 6 h 0 min interval", out)
        self.assertIn("dispatched the sweep on main", out)

    def test_a_recent_sweep_holds_the_next_one_off(self):
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=1))]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("younger than the 6 h 0 min interval", out)

    def test_no_sweep_ever_is_due(self):
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])
        self.assertIn("no successful sweep run yet", out)

    def test_a_manual_dry_run_on_main_counts_as_the_newest_sweep(self):
        # A manual run is a dispatch run of the sweep like any other, so it is the age the check
        # measures and it holds the next real sweep off for the interval (#2457).
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(minutes=30))]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("younger than the 6 h 0 min interval", out)

    def test_the_newest_sweep_wins_whatever_the_listing_order(self):
        self.server.routes["sweeps"] = [
            run(9, datetime.timedelta(hours=7)),
            run(10, datetime.timedelta(hours=1)),
        ]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("younger than the 6 h 0 min interval", out)

    def test_a_sweep_completed_during_the_check_is_not_doubled(self):
        # Another tick, or a manual run, can start and finish a sweep between this check's two
        # reads, and the age the first read measured is then no longer the newest one.
        old = run(10, datetime.timedelta(hours=7))
        self.server.routes["sweeps"] = [old]
        self.server.sequence = [[old], [old, run(12, datetime.timedelta(minutes=1))]]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("dispatched nothing: main's newest successful sweep is 1 min old", out)

    def test_a_running_sweep_already_holds_the_next_one_off(self):
        # The sweep was queued before this check read the list, so it is the newest run in both
        # readings; the id comparison the guard used to make matched it with itself and dispatched
        # a second sweep, which then ran after the first (#2457).
        old = run(10, datetime.timedelta(hours=7))
        running = run(11, datetime.timedelta(minutes=1), status="in_progress", conclusion=None)
        self.server.routes["sweeps"] = [old, running]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("newest sweep is in_progress, so a sweep is already on its way", out)

    def test_a_queued_sweep_already_holds_the_next_one_off(self):
        old = run(10, datetime.timedelta(hours=7))
        queued = run(11, datetime.timedelta(minutes=1), status="queued", conclusion=None)
        self.server.routes["sweeps"] = [old, queued]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("newest sweep is queued, so a sweep is already on its way", out)

    def test_a_failure_during_the_check_still_dispatches(self):
        # A newest run that completed with a failure made no sweep, so it must not stop this check:
        # the retry every fifteen minutes is what fix one is for.
        old = run(10, datetime.timedelta(hours=7))
        self.server.routes["sweeps"] = [old]
        self.server.sequence = [
            [old],
            [old, run(11, datetime.timedelta(minutes=1), conclusion="failure")],
        ]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])

    def test_a_cancellation_during_the_check_still_dispatches(self):
        # A cancelled sweep made no sweep either, so like a failure it must not hold this check
        # back: only a run that failed is retried every fifteen minutes, and a cancellation is the
        # same gap (#2457).
        old = run(10, datetime.timedelta(hours=7))
        self.server.routes["sweeps"] = [old]
        self.server.sequence = [
            [old],
            [old, run(11, datetime.timedelta(minutes=1), conclusion="cancelled")],
        ]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])
        self.assertIn("dispatched the sweep on main", out)

    def test_an_unreadable_second_listing_fails_without_dispatching(self):
        # The second read decides, so a failure there must fail the check rather than fall back to
        # the age the first read saw and dispatch blindly (#2457).
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        self.server.fail_listing_at = {2}
        code, out, err = self.run_script()
        self.assertEqual(code, 1)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("could not re-read the sweep run list", err)
        self.assertIn("dispatched nothing", err)

    # The edges around those cases.

    def test_a_sweep_exactly_one_interval_old_is_due(self):
        now = datetime.datetime.now(datetime.timezone.utc)
        latest = {"id": 10, "created_at": (now - datetime.timedelta(hours=6)).isoformat()}
        due, reason = sweep_due.should_sweep(now, [latest])
        self.assertTrue(due, reason)

    def test_the_interval_can_be_shortened_for_a_verification_run(self):
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=1))]
        code, out, err = self.run_script("--interval-minutes", "30")
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])
        self.assertIn("at least the 30 min interval", out)

    def test_a_dry_run_dispatches_nothing(self):
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        code, out, err = self.run_script("--dry-run")
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("dry run", out)

    def test_the_age_is_read_from_main_s_dispatch_runs_only(self):
        # The schedule and Build-completion runs are checks, one every few minutes, so an age that
        # counted them would never find a sweep due. Only main's dispatch runs may be read.
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        code, _, err = self.run_script()
        self.assertEqual(code, 0, err)
        listing = self.listings()
        self.assertEqual([path for path, _ in listing], [RUNS, RUNS])
        for _, query in listing:
            self.assertEqual(query["event"], ["workflow_dispatch"])
            self.assertEqual(query["branch"], ["main"])

    def test_an_unreadable_run_list_fails_without_dispatching(self):
        self.server.fail_listing = True
        code, out, err = self.run_script()
        self.assertEqual(code, 1)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("could not read the sweep run list", err)
        self.assertIn("dispatched nothing", err)

    def test_a_refused_dispatch_fails_the_run(self):
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        self.server.refuse_dispatch = True
        code, out, err = self.run_script()
        self.assertEqual(code, 1)
        self.assertIn("the dispatch was refused", err)

    def test_a_missing_repository_name_fails_the_run(self):
        del os.environ["GITHUB_REPOSITORY"]
        code, out, err = self.run_script()
        self.assertEqual(code, 1)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("GITHUB_REPOSITORY is not set", err)

    def test_a_manual_sweep_run_asks_nothing(self):
        # A manual run without --check is the sweep itself, whatever its own dry_run input says,
        # so it reaches no run list and starts no second sweep.
        os.environ["GITHUB_EVENT_NAME"] = "workflow_dispatch"
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.server.requests, [])
        self.assertIn("this run is the sweep", out)

    def test_a_manual_check_run_dispatches_when_due(self):
        # The check input lets a throwaway branch exercise the due path, because a schedule or a
        # Build completion cannot be fired on a pull request's branch.
        os.environ["GITHUB_EVENT_NAME"] = "workflow_dispatch"
        os.environ["GITHUB_REF_NAME"] = "cache-prune-2457"
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        code, out, err = self.run_script("--check")
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])
        self.assertIn("dispatched the sweep on main", out)

    def test_a_manual_check_on_main_is_refused(self):
        # That run would itself become main's newest sweep, holding the next one off for the
        # interval while dispatching nothing, so it is red rather than a green no-op.
        os.environ["GITHUB_EVENT_NAME"] = "workflow_dispatch"
        os.environ["GITHUB_REF_NAME"] = "main"
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        code, out, err = self.run_script("--check")
        self.assertEqual(code, 1)
        self.assertEqual(self.server.requests, [])
        self.assertIn("a check on main", err)
        self.assertIn("omit check to sweep on main", err)

    def test_a_schedule_check_on_main_is_not_refused(self):
        # The refusal is for a manual run only: a schedule or Build completion on main is the check
        # that has to keep working.
        os.environ["GITHUB_EVENT_NAME"] = "schedule"
        os.environ["GITHUB_REF_NAME"] = "main"
        self.server.routes["sweeps"] = [run(10, datetime.timedelta(hours=7))]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])

    # A run that made no sweep must not hold the next one off.

    def test_a_failed_newest_run_is_skipped_for_an_older_success(self):
        # One refused deletion or the 10-minute timeout reddens a sweep, and a cadence that counted
        # it would leave main twelve hours between real sweeps behind a green check (#2457).
        self.server.routes["sweeps"] = [
            run(10, datetime.timedelta(hours=7)),
            run(11, datetime.timedelta(hours=1), conclusion="failure"),
        ]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])
        self.assertIn("newest successful sweep is 7 h 0 min old", out)

    def test_a_cancelled_newest_run_is_skipped(self):
        self.server.routes["sweeps"] = [
            run(10, datetime.timedelta(hours=1), conclusion="cancelled"),
        ]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [{"ref": "main", "inputs": {"dry_run": "false"}}])
        self.assertIn("no successful sweep run yet", out)

    def test_a_recent_failed_run_does_not_hide_a_young_success(self):
        self.server.routes["sweeps"] = [
            run(10, datetime.timedelta(hours=1)),
            run(11, datetime.timedelta(minutes=10), conclusion="failure"),
        ]
        code, out, err = self.run_script()
        self.assertEqual(code, 0, err)
        self.assertEqual(self.dispatched(), [])
        self.assertIn("younger than the 6 h 0 min interval", out)


if __name__ == "__main__":
    unittest.main()
