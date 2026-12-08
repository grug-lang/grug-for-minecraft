#!/usr/bin/env python3
"""Dispatch build.yml on a ref only when that ref's concurrency group is free.

    dispatch-build.py <ref> [gh workflow run arguments...]

`build.yml`'s concurrency is `Build-<ref>` for every ref but `main`, and `Build-<run_id>` for each
`main` run, so a dispatch cancels the branch's own `push` and `workflow_dispatch` runs, which share
`refs/heads/<ref>`, and nothing else. A `pull_request` run's ref is `refs/pull/<n>/merge`, a group of
its own, and a `main` dispatch cancels nothing at all. Sending a dispatch while the branch's newest
push or dispatch run is still queued or in progress therefore kills that run, and neither produces a
verdict: on 2026-11-30 an accept dispatch killed a progressing accept 41 minutes in, and its
re-dispatch cost 172 runner minutes for the one accept.

So the branch's runs are read first, the newest `push` or `workflow_dispatch` run is the one a
dispatch would cancel, and while that run has not finished the dispatch is refused. A finished run
blocks nothing, whatever its conclusion: a red or cancelled run is a verdict, and dispatching again
after it is the point. A `pull_request` run never blocks a dispatch, and neither does anything for
`main`, whose four-hourly check is allowed to dispatch while main runs.

Arguments after `<ref>` are passed through to `gh workflow run build.yml`, so this is the same call
with the same `-f` inputs:

    .github/scripts/dispatch-build.py jei-panel -f mods=jei

After a dispatch it runs, the wrapper waits for that dispatch's run to appear in the run list and
names it, because the list lags a few seconds to a few minutes after `gh workflow run` returns. A
caller that dispatches again inside that window sees no run, sends a second dispatch, and cancels
the first: on 2026-12-07 three dispatches of one branch inside four minutes cancelled 229.6 runner
minutes and produced no verdict. Only a `workflow_dispatch` run new to the list can be that run: a
push or a pull request sync during the poll adds runs of its own, and naming one of those would
point the caller at another concurrency group. A dispatch on `main` does not wait, because every
main run is its own group, so a main dispatch cancels nothing and its run's id names nothing. A
branch dispatch whose run the list still does not show after five minutes is reported as in flight
and unlisted, with why the last read failed when it did, not as failed, so the branch is left alone
until the run appears and finishes.

The exit code says which outcome it was: 0 when the dispatch ran and `gh` succeeded, 2 when a run
refused it (the message names the run and how to watch it), and 1 for a usage error, an unreadable
run list or a `gh` that failed. A failed `gh workflow run` passes its own exit code through, since
that is the dispatch's failure and not this wrapper's.
"""

from __future__ import annotations

import argparse
import json
import subprocess
import sys
import time

# The statuses a run reports before it starts or while it runs. A run in one of these has not
# produced a verdict yet, so the dispatch that would cancel it waits.
BLOCKING = ("queued", "in_progress", "requested", "pending", "waiting")

# The event of the run a dispatch starts, and the only event a launch poll may name. A push during
# the poll runs on `refs/heads/<ref>` too, but it is not the run this dispatch started.
DISPATCH_EVENT = "workflow_dispatch"

# The events whose runs share a branch's concurrency group, because both run on `refs/heads/<ref>`.
# A pull request's run is on `refs/pull/<n>/merge` and a main run is in a group of its own.
GROUP_EVENTS = ("push", DISPATCH_EVENT)

# The ref a dispatch names for main: every main run is its own concurrency group, so a dispatch on
# main cancels nothing and must never be refused.
MAIN_REFS = ("main", "refs/heads/main")

# Enough of a branch's newest runs to find its newest push or dispatch run behind any number of pull
# request runs.
RUN_LIMIT = "20"
RUN_COLUMNS = "databaseId,status,event,headSha,createdAt"

# How long a dispatch waits for its own run to be listed. The list lags minutes, and a caller that
# gives up inside that window is the caller that dispatches a second time and cancels the first.
LAUNCH_POLLS = 20
LAUNCH_POLL_SECONDS = 15.0


class Parser(argparse.ArgumentParser):
    """An argument parser whose usage error is exit 1, since exit 2 means a run refused the dispatch."""

    def error(self, message: str) -> None:
        self.print_usage(sys.stderr)
        self.exit(1, f"dispatch-build: {message}\n")


def list_argv(ref: str) -> list[str]:
    """The `gh run list` call whose answer decides whether this dispatch is safe."""
    return [
        "gh",
        "run",
        "list",
        "--workflow",
        "build.yml",
        "--branch",
        ref,
        "--limit",
        RUN_LIMIT,
        "--json",
        RUN_COLUMNS,
    ]


def dispatch_argv(ref: str, gh_args: list[str]) -> list[str]:
    """The `gh workflow run` call this wrapper dispatches, with the caller's own inputs."""
    return ["gh", "workflow", "run", "build.yml", "--ref", ref, *gh_args]


def blocking_run(ref: str, runs: list[dict]) -> dict | None:
    """The run a dispatch of this ref would cancel, or None when the dispatch is safe.

    ``runs`` is `gh run list`'s answer, newest first. Only a `push` or `workflow_dispatch` run shares
    the branch's concurrency group, so the newest of those decides and the runs between them do not.
    Nothing blocks a dispatch on main, where every run is its own group.
    """
    if ref in MAIN_REFS:
        return None
    for run in runs:
        if run.get("event") not in GROUP_EVENTS:
            continue
        return run if run.get("status") in BLOCKING else None
    return None


def refusal(run: dict) -> str:
    """What to say about a run that refuses the dispatch, naming the run to watch instead."""
    return (
        f"dispatch-build: the newest Build run of this ref that shares its concurrency group is"
        f" {run.get('status')} (run {run.get('databaseId')}, event {run.get('event')}, head"
        f" {run.get('headSha')}, created {run.get('createdAt')}), so a new dispatch would cancel it"
        " and neither would produce a verdict. Watch it with"
        f" .github/scripts/watch-run.sh {run.get('databaseId')} and dispatch again once it has"
        " finished."
    )


def read_runs(ref: str) -> tuple[list[dict] | None, str]:
    """The ref's newest runs, or None and the reason the list could not be read."""
    try:
        listed = subprocess.run(list_argv(ref), capture_output=True, text=True)
    except OSError as e:
        return None, f"could not ask gh for the runs ({e})"
    if listed.returncode != 0:
        return None, (
            f"could not read the newest Build runs of '{ref}'"
            f" ({' '.join(listed.stderr.split()) or f'gh exited {listed.returncode}'})"
        )
    try:
        return json.loads(listed.stdout or "[]"), ""
    except ValueError as e:
        return None, f"gh answered the newest Build runs of '{ref}' with no run list ({e})"


def wait_for_run(
    ref: str,
    known: set,
    polls: int = LAUNCH_POLLS,
    pause: float = LAUNCH_POLL_SECONDS,
    list_runs=read_runs,
    sleep=time.sleep,
) -> tuple[dict | None, str]:
    """The run this dispatch started and the last poll's problem, or None and that problem.

    ``known`` is every run id the list held before the dispatch, so a run id outside it is one the
    dispatch or something else started since. Only a ``workflow_dispatch`` run can be the run of
    this dispatch: a push or a pull request sync during the poll is a run of its own, and its group
    is not this ref's. The race that remains is a second ``workflow_dispatch`` of the same ref from
    another caller, which shares this ref's group and would be named here, because neither run
    carries anything that says which dispatch made it; both are in that one group, so the caller
    still watches a run that says when the group is free.

    A list that cannot be read is retried rather than reported, since the dispatch already happened
    and the question is only whether its run is visible yet. The last poll's problem comes back with
    the None, so five minutes of 403s or quota failures is not reported as a list that merely lacks
    the run.
    """
    known = set(known)
    problem = ""
    for poll in range(polls):
        runs, problem = list_runs(ref)
        for candidate in runs or ():
            if candidate.get("databaseId") in known:
                continue
            if candidate.get("event") == DISPATCH_EVENT:
                return candidate, ""
        if poll + 1 < polls:
            sleep(pause)
    return None, problem


def main(argv: list[str]) -> int:
    parser = Parser(
        description=(__doc__ or "").split("\n\n")[0],
        epilog="Arguments after <ref> are passed to `gh workflow run build.yml`.",
    )
    parser.add_argument("ref", help="the branch the dispatch runs, and whose runs are checked")
    parser.add_argument(
        "gh_args",
        nargs=argparse.REMAINDER,
        help="arguments for `gh workflow run build.yml`, such as -f mods=jei",
    )
    args = parser.parse_args(argv)

    runs, problem = read_runs(args.ref)
    if runs is None:
        print(
            f"dispatch-build: {problem}, so this dispatch fails rather than risk cancelling a run",
            file=sys.stderr,
        )
        return 1

    run = blocking_run(args.ref, runs)
    if run:
        print(refusal(run), file=sys.stderr)
        return 2

    if args.ref in MAIN_REFS:
        print(
            "dispatch-build: every main run is its own concurrency group, so this dispatch cancels"
            " nothing and there is no run of its own to wait for"
        )
    else:
        newest = next((r for r in runs if r.get("event") in GROUP_EVENTS), None)
        if newest:
            print(
                f"dispatch-build: the newest push or dispatch run of '{args.ref}' is"
                f" {newest.get('status')}, which blocks nothing, so this dispatch is safe"
            )
        else:
            print(
                f"dispatch-build: '{args.ref}' has no push or dispatch run to cancel, so this"
                " dispatch is safe"
            )

    known = {r.get("databaseId") for r in runs}
    code = subprocess.run(dispatch_argv(args.ref, args.gh_args)).returncode
    if code != 0:
        return code
    if args.ref in MAIN_REFS:
        # A main run cancels nothing, so its id would tell the caller nothing: dispatch again when
        # you like, which is what the four-hourly check does.
        return code

    started, problem = wait_for_run(args.ref, known)
    if started:
        print(
            f"dispatch-build: started run {started.get('databaseId')} of '{args.ref}'; watch it with"
            f" .github/scripts/watch-run.sh {started.get('databaseId')} and dispatch this ref again"
            " only after its verdict"
        )
    else:
        message = (
            f"dispatch-build: '{args.ref}' now has a run in flight that GitHub has not listed after"
            " five minutes, so treat it as running and do not dispatch this ref again until it"
            " appears and finishes"
        )
        if problem:
            message += f"; the last attempt to read the run list failed: {problem}"
        print(message, file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
