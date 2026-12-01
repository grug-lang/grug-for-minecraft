#!/usr/bin/env python3
"""Dispatch build.yml on a ref only when that ref's own run has finished.

    dispatch-build.py <ref> [gh workflow run arguments...]

`build.yml`'s concurrency cancels an older run of the same ref on every ref but `main`, and a
dispatch is a new run of that ref. Sending one while the ref's newest `Build` run is still queued or
in progress therefore cancels that run, and neither produces a verdict: on 2026-11-30 an accept
dispatch killed a progressing accept 41 minutes in, and its re-dispatch cost 172 runner minutes for
the one accept. So the newest run of the ref is read first, and a run that has not finished refuses
the dispatch instead.

A finished run blocks nothing, whatever its conclusion: a red or cancelled run is a verdict, and the
dispatch to make after it is the point of dispatching again. The newest run decides, so an older run
that is still going behind a finished one does not refuse a dispatch either, though the concurrency
may still cancel it.

Arguments after `<ref>` are passed through to `gh workflow run build.yml`, so this is the same call
with the same `-f` inputs:

    .github/scripts/dispatch-build.py mods/jei -f mods=jei

The child's output and exit code are passed through: this wrapper adds one check and nothing else.
"""

from __future__ import annotations

import argparse
import json
import subprocess
import sys

# The statuses a run reports before it starts or while it runs. A dispatch of the same ref cancels
# one of these, so each refuses.
BLOCKING = ("queued", "in_progress", "requested", "pending", "waiting")

RUN_COLUMNS = "databaseId,status,headSha,event,createdAt"


def blocking_run(runs: list[dict]) -> dict | None:
    """The run a dispatch of this ref would cancel, or None when the dispatch is safe.

    ``runs`` is `gh run list`'s answer, newest first, so its first entry is the newest run and the
    one the concurrency would cancel.
    """
    if not runs:
        return None
    newest = runs[0]
    return newest if newest.get("status") in BLOCKING else None


def refusal(run: dict) -> str:
    """What to say about a run that refuses the dispatch, naming the run to watch instead."""
    return (
        f"dispatch-build: the newest Build run of this ref is {run.get('status')} (run"
        f" {run.get('databaseId')}, head {run.get('headSha')}, created {run.get('createdAt')}), so"
        " a new dispatch would cancel it and neither would produce a verdict. Watch it with"
        f" .github/scripts/watch-run.sh {run.get('databaseId')} and dispatch again once it has"
        " finished."
    )


def newest_run(ref: str) -> subprocess.CompletedProcess:
    """`gh run list` for this ref's newest Build run, the run a dispatch would cancel."""
    return subprocess.run(
        [
            "gh",
            "run",
            "list",
            "--workflow",
            "build.yml",
            "--branch",
            ref,
            "--limit",
            "1",
            "--json",
            RUN_COLUMNS,
        ],
        capture_output=True,
        text=True,
    )


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(
        description=(__doc__ or "").split("\n\n")[0],
        epilog="Arguments after <ref> are passed to `gh workflow run build.yml`.",
    )
    parser.add_argument("ref", help="the branch the dispatch runs, and whose newest run is checked")
    parser.add_argument(
        "gh_args",
        nargs=argparse.REMAINDER,
        help="arguments for `gh workflow run build.yml`, such as -f mods=jei",
    )
    args = parser.parse_args(argv)

    try:
        listed = newest_run(args.ref)
    except OSError as e:
        print(
            f"dispatch-build: could not ask gh for the runs ({e}), so this dispatch fails",
            file=sys.stderr,
        )
        return 1
    if listed.returncode != 0:
        print(
            f"dispatch-build: could not read the newest Build run of '{args.ref}'"
            f" ({' '.join(listed.stderr.split())}), so this dispatch fails rather than risk"
            " cancelling a run it cannot see",
            file=sys.stderr,
        )
        return 1
    try:
        runs = json.loads(listed.stdout or "[]")
    except ValueError as e:
        print(
            f"dispatch-build: gh answered the newest Build run of '{args.ref}' with something that"
            f" is no run list ({e}), so this dispatch fails",
            file=sys.stderr,
        )
        return 1

    run = blocking_run(runs)
    if run:
        print(refusal(run), file=sys.stderr)
        return 1
    if runs:
        print(
            f"dispatch-build: the newest Build run of '{args.ref}' is {runs[0].get('status')},"
            " which blocks nothing, so this dispatch is safe"
        )
    else:
        print(f"dispatch-build: '{args.ref}' has no Build run yet, so this dispatch is the first")

    dispatched = subprocess.run(
        ["gh", "workflow", "run", "build.yml", "--ref", args.ref, *args.gh_args]
    )
    return dispatched.returncode


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
