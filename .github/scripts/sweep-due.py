#!/usr/bin/env python3
"""Dispatch the cache sweep when its six-hourly interval is due (#2457).

    sweep-due.py [--check] [--dry-run] [--interval-minutes <n>] [--api-base <url>]
                 [--repo-slug <owner/repo>]

The sweep (``sweep-caches.yml``, #974 and #1805) deletes the dead cache refs and prunes ``main``'s
older generations, and it must run at least every six hours: a sweep that ran about every twelve
left twelve generations of ``main`` that a timely one would have pruned (#2457). Its only trigger
used to be a six-hourly cron, and GitHub fired that about every twelve hours, so the workflow now
asks the question on every ``Build`` completion and every 15 minutes, which GitHub fires reliably.

The rule, in ``should_sweep``: a sweep is due when ``main``'s newest successful
``workflow_dispatch`` run of the workflow is at least the interval old. The age is read from the
dispatch runs only: the schedule and ``Build``-completion runs are cheap checks, one every few
minutes, and counting them would make every sweep look fresh and none due. Only a run that finished
successfully counts: one that failed or was cancelled made no sweep, so a newer one is skipped and
the age is taken from the newest success, and a repeated failure therefore re-dispatches every
fifteen minutes until one succeeds, which is the retry #2457 wants rather than twelve hours of a
green check over a red sweep. A successful manual run on ``main`` is a dispatch run like any other,
a dry run included, so it holds the next sweep off for the interval, the known limit
``main-dispatch.py`` has for a partial dispatch of ``build.yml``; it costs at most one interval. The
listing is read once more just before the dispatch is sent, and the decision is taken from that
listing: a newest run that has not completed is a sweep already on its way and one that completed
successfully in between is young, so both hold this check back, while a newest failure or
cancellation still dispatches, because retrying it is the point.

A check run (any event but ``workflow_dispatch``, or a manual run with ``--check``) dispatches this
workflow on ``main`` with ``dry_run=false`` when the rule says due, and prints the decision instead
under ``--dry-run``. A manual run without ``--check`` is the sweep itself, so it asks nothing, and
its own ``dry_run`` input decides whether its deletion steps list or delete. A manual ``--check`` on
``main`` is refused and the run is red: it would become main's newest sweep and hold the next one
off for the interval while dispatching nothing, so a sweep on main is asked for by omitting
``--check``. On a branch ``--check`` works, which is how the due path is proved.

Prints one line saying why it did or did not dispatch. A run list that cannot be read fails the run
rather than dispatching blindly, and a refused dispatch fails it too.
"""

from __future__ import annotations

import argparse
import datetime
import json
import os
import sys
import urllib.parse
import urllib.request

# The interval the sweep has to keep: the cron asks for six hours, and a sweep that fell to twelve
# left main's second generation in the store (#2457).
INTERVAL = datetime.timedelta(hours=6)
# The workflow this check starts, and whose dispatch runs are the sweeps the age counts.
WORKFLOW = "sweep-caches.yml"
# The most runs one listing page holds. The newest dispatch is always on the first page, which is
# the only one read, whatever the workflow's run history.
PER_PAGE = 100


def api(url: str, token: str, method: str = "GET", body: dict | None = None):
    """The JSON at url, authenticated with the workflow's token, or None for 204, or raises."""
    data = None
    headers = {
        "Authorization": f"Bearer {token}",
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
    }
    if body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    request = urllib.request.Request(url, data=data, method=method, headers=headers)
    with urllib.request.urlopen(request) as response:
        if response.status == 204:
            return None
        return json.load(response)


def sweep_runs(api_base: str, slug: str, token: str) -> list[dict]:
    """One page of the workflow's dispatch runs on main, in the order GitHub returns them."""
    query = urllib.parse.urlencode(
        {"event": "workflow_dispatch", "branch": "main", "per_page": PER_PAGE}
    )
    url = f"{api_base}/repos/{slug}/actions/workflows/{WORKFLOW}/runs?{query}"
    listing = api(url, token)
    if not isinstance(listing, dict) or not isinstance(listing.get("workflow_runs"), list):
        raise ValueError("the run list has no workflow_runs")
    return listing["workflow_runs"]


def when(value: str) -> datetime.datetime:
    """A GitHub timestamp, which is UTC with a Z, as an aware datetime."""
    return datetime.datetime.fromisoformat(value.replace("Z", "+00:00"))


def newest(runs: list[dict]) -> dict | None:
    """The run created last, whatever order the listing came in."""
    return max(runs, key=lambda run: when(run["created_at"]), default=None)


def successful(runs: list[dict]) -> list[dict]:
    """The runs that finished successfully, which are the sweeps whose age counts.

    A run that failed or was cancelled made no sweep, and one still queued or in progress has not
    made one yet, so none of them can hold the next sweep off.
    """
    return [
        run
        for run in runs
        if run.get("status") == "completed" and run.get("conclusion") == "success"
    ]


def duration(seconds: float) -> str:
    """A span as the audits report it: hours and minutes, or minutes alone."""
    seconds = max(int(seconds), 0)
    hours, rest = divmod(seconds, 3600)
    minutes = rest // 60
    if hours:
        return f"{hours} h {minutes} min"
    return f"{minutes} min"


def should_sweep(
    now: datetime.datetime,
    sweeps: list[dict],
    interval: datetime.timedelta = INTERVAL,
) -> tuple[bool, str]:
    """Whether a cache sweep is due, and the sentence that says why.

    A sweep is due when main's newest successfully completed dispatch run of the sweep workflow is
    at least the interval old. A run that failed or was cancelled made no sweep, so a newer one is
    skipped and an older success still decides the age; with no success at all a sweep is due. The
    newest success is picked by its creation time, not by its position in the listing, so a
    reordered or filtered page still gives the same answer. A run exactly one interval old is due.
    """
    latest = newest(successful(sweeps))
    if latest is None:
        return True, "main has no successful sweep run yet, so the six-hourly check is due"
    age = (now - when(latest["created_at"])).total_seconds()
    if age >= interval.total_seconds():
        return True, (
            f"main's newest successful sweep is {duration(age)} old, at least the"
            f" {duration(interval.total_seconds())} interval, so the six-hourly check is due"
        )
    return False, (
        f"main's newest successful sweep is {duration(age)} old, younger than the"
        f" {duration(interval.total_seconds())} interval, so the next check waits"
    )


def dispatch(api_base: str, slug: str, token: str) -> None:
    """Ask GitHub to run the sweep on main's head, which is the sweep that deletes."""
    url = f"{api_base}/repos/{slug}/actions/workflows/{WORKFLOW}/dispatches"
    api(url, token, method="POST", body={"ref": "main", "inputs": {"dry_run": "false"}})


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=(__doc__ or "").split("\n\n")[0])
    parser.add_argument(
        "--check",
        action="store_true",
        help="ask whether a sweep is due instead of sweeping in this run",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="print the decision and dispatch nothing",
    )
    parser.add_argument(
        "--interval-minutes",
        type=int,
        default=None,
        help="the interval in minutes (default: 360, the six-hourly rule)",
    )
    parser.add_argument(
        "--api-base",
        default=os.environ.get("GITHUB_API_URL", "https://api.github.com"),
        help="the GitHub API base url (default: the GITHUB_API_URL environment, then the real api)",
    )
    parser.add_argument(
        "--repo-slug",
        default=os.environ.get("GITHUB_REPOSITORY", ""),
        help="owner/repo, from the GITHUB_REPOSITORY environment (default: the environment)",
    )
    args = parser.parse_args(argv)
    token = os.environ.get("GITHUB_TOKEN", "")
    if not args.repo_slug:
        print(
            "sweep-due: dispatched nothing: GITHUB_REPOSITORY is not set, which names the"
            " repository",
            file=sys.stderr,
        )
        return 1
    if args.interval_minutes is not None and args.interval_minutes < 0:
        parser.error("--interval-minutes cannot be negative")
    # A check on main would make this run itself main's newest sweep, holding the next sweep off for
    # the interval while it dispatched nothing, so it is refused as a red run. A sweep on main is
    # asked for by omitting --check; on a branch --check is the proof path.
    if args.check and os.environ.get("GITHUB_REF_NAME", "") == "main":
        print(
            "sweep-due: refused: a check on main would become main's newest sweep and hold the"
            " next one off for the interval while dispatching nothing; omit check to sweep on"
            " main",
            file=sys.stderr,
        )
        return 1
    # A manual run is the sweep itself unless it was asked to be a check; its own dry_run input
    # already decides whether its deletion steps list or delete.
    if not args.check and os.environ.get("GITHUB_EVENT_NAME", "") == "workflow_dispatch":
        print("sweep-due: this run is the sweep, so it asks nothing and dispatches nothing")
        return 0
    interval = (
        INTERVAL
        if args.interval_minutes is None
        else datetime.timedelta(minutes=args.interval_minutes)
    )
    try:
        sweeps = sweep_runs(args.api_base, args.repo_slug, token)
        due, reason = should_sweep(
            datetime.datetime.now(datetime.timezone.utc),
            sweeps,
            interval,
        )
    except Exception as e:  # noqa: BLE001 - an unreadable run list must not dispatch blindly
        print(
            f"sweep-due: stopped: could not read the sweep run list:"
            f" {type(e).__name__}: {e}; dispatched nothing",
            file=sys.stderr,
        )
        return 1
    print(f"sweep-due: {reason}")
    if not due:
        return 0
    if args.dry_run:
        print("sweep-due: dry run, so this check dispatched nothing")
        return 0
    # Another tick, or a manual run, can act between the read above and this dispatch, so the
    # listing is read once more and the decision is taken from it rather than from the age the first
    # read measured. A newest run that has not completed is a sweep already on its way, and one that
    # completed successfully in between is young, so both hold this check back; a newest run that
    # failed or was cancelled still dispatches, because retrying it is the point.
    try:
        sweeps_now = sweep_runs(args.api_base, args.repo_slug, token)
    except Exception as e:  # noqa: BLE001 - an unreadable run list must not dispatch blindly
        print(
            f"sweep-due: stopped: could not re-read the sweep run list: {type(e).__name__}:"
            f" {e}; dispatched nothing",
            file=sys.stderr,
        )
        return 1
    latest_now = newest(sweeps_now)
    if latest_now is not None and latest_now.get("status") != "completed":
        print(
            f"sweep-due: dispatched nothing: main's newest sweep is"
            f" {latest_now.get('status')}, so a sweep is already on its way"
        )
        return 0
    due_now, reason_now = should_sweep(
        datetime.datetime.now(datetime.timezone.utc),
        sweeps_now,
        interval,
    )
    if not due_now:
        print(f"sweep-due: dispatched nothing: {reason_now}")
        return 0
    try:
        dispatch(args.api_base, args.repo_slug, token)
    except Exception as e:  # noqa: BLE001 - a refused dispatch has not started the sweep
        print(
            f"sweep-due: stopped: the dispatch was refused: {type(e).__name__}: {e}",
            file=sys.stderr,
        )
        return 1
    print("sweep-due: dispatched the sweep on main")
    return 0


if __name__ == "__main__":
    sys.exit(main())
