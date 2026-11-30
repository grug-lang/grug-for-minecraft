#!/usr/bin/env python3
"""Refuse a push while this branch has a Build run queued or in progress.

Build's concurrency cancels an older run of the same ref, so a push into a live run of its own
branch throws that run away: on 2026-11-29 eight pushes did, for 539.0 job minutes, and the rule
that a fix is batched into the next push was prose only. This hook turns it into a refusal.

Install it once from the repository root, into the hooks directory every worktree shares, and
rerun it when this file changes, since a copy does not follow edits:

    install -m 755 .github/scripts/refuse-live-run-push.sh \
        "$(git rev-parse --git-common-dir)/hooks/pre-push"

Do not symlink it into .git/hooks instead: `.git` is a file inside a worktree, where the link
cannot be created, and the main worktree's link resolves through a checkout that goes stale. Do not
set core.hooksPath to the scripts directory either: the repository installs pre-commit's own hooks
in the shared directory, and pointing hooksPath elsewhere silently disables them.

A push is allowed when the branch is detached, when it has no Build run, when the only live runs
belong to another workflow (Pre-commit is seconds long and is not what the concurrency cancels),
and when gh cannot answer (no network, a spent quota, no gh), which warns instead: the guard must
never be the reason work stops. A refusal names the run, says how to watch it, and says that
`git push --no-verify` is for a run that hung or a supersession the pusher accepts.
"""

import json
import subprocess
import sys

BUILD_WORKFLOW = "Build"
BUILD_WORKFLOW_FILE = "build.yml"
LIVE_STATUSES = ("queued", "in_progress")


class GuardUnavailable(Exception):
    """gh could not answer, so the guard has no opinion about this push."""


def refusal(runs: list) -> str:
    """The refusal for a branch's runs, or "" when the push may go ahead.

    Pure: the runs are dicts as `gh run list --json` returns them, so a test needs no network.
    """
    for run in runs:
        if run["workflowName"] != BUILD_WORKFLOW:
            continue
        if run["status"] not in LIVE_STATUSES:
            continue
        run_id = run["databaseId"]
        return (
            f"A {BUILD_WORKFLOW} run for this branch is {run['status']}: run {run_id} "
            f"{run['url']}\n"
            f"Pushing now supersedes it. Watch it with "
            f".github/scripts/watch-run.sh {run_id}, or push with `git push --no-verify` if that "
            f"run hung or you accept the supersession."
        )
    return ""


def current_branch() -> str:
    """The checked-out branch, or "" when HEAD is detached."""
    result = subprocess.run(
        ["git", "rev-parse", "--abbrev-ref", "HEAD"],
        capture_output=True,
        text=True,
        check=False,
    )
    branch = result.stdout.strip()
    return "" if result.returncode != 0 or branch == "HEAD" else branch


def branch_runs(branch: str) -> list:
    """The branch's recent Build runs, from gh; raises GuardUnavailable when gh cannot answer.

    The workflow filter runs before the limit, so a live Build run cannot be pushed out of the
    answer by newer runs of another workflow on the same branch. A ref has at most one live Build
    run because Build's concurrency cancels the older one, and that run is the newest of its
    workflow, so the ten most recent are enough.
    """
    try:
        result = subprocess.run(
            [
                "gh",
                "run",
                "list",
                "--branch",
                branch,
                "--workflow",
                BUILD_WORKFLOW_FILE,
                "--limit",
                "10",
                "--json",
                "status,conclusion,databaseId,workflowName,headSha,url",
            ],
            capture_output=True,
            text=True,
            check=False,
            timeout=60,
        )
    except (OSError, subprocess.TimeoutExpired) as error:
        raise GuardUnavailable(f"gh run list could not run: {error}") from error
    if result.returncode != 0:
        detail = (result.stderr or result.stdout).strip().splitlines()
        raise GuardUnavailable(
            "gh run list failed" + (f": {detail[0]}" if detail else "")
        )
    try:
        return json.loads(result.stdout or "[]")
    except ValueError as error:
        raise GuardUnavailable(f"gh run list did not answer with JSON: {error}") from error


def main() -> int:
    branch = current_branch()
    if not branch:
        return 0
    try:
        runs = branch_runs(branch)
    except GuardUnavailable as error:
        print(f"pre-push: {error}; allowing the push.", file=sys.stderr)
        return 0
    message = refusal(runs)
    if message:
        print(message, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())