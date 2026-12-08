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

The branch is the remote branch each refspec names, not the checked-out one: a push from a checkout
of `main` can write another branch, and checking `main`'s runs would miss a live run on the branch it
writes and let the push supersede it. A ref that is not a branch, a tag, or a delete (a local sha of
zeros) writes no branch and is allowed. An empty pipe means the push sends nothing, which git also
does for an already-up-to-date branch, so it is allowed too; only a terminal, which a hand run gets,
falls back to the checked-out branch, so running the hook by hand still checks something.

A push is allowed when the branch is detached, when it has no Build run, when the only live runs
belong to another workflow (Pre-commit is seconds long and is not what the concurrency cancels),
and when gh cannot answer (no network, a spent quota, no gh), which warns instead: the guard must
never be the reason work stops. A refusal names the branch and the run, says how to watch it, and
says that `git push --no-verify` is for a run that hung or a supersession the pusher accepts.
"""

import json
import subprocess
import sys

BUILD_WORKFLOW = "Build"
BUILD_WORKFLOW_FILE = "build.yml"
LIVE_STATUSES = ("queued", "in_progress")


class GuardUnavailable(Exception):
    """gh could not answer, so the guard has no opinion about this push."""


def refusal(runs: list, branch: str = "") -> str:
    """The refusal for a branch's runs, or "" when the push may go ahead.

    Pure: the runs are dicts as `gh run list --json` returns them, so a test needs no network. The
    branch is the one the message names, and an empty one reads as "this branch" for a caller that
    has only one.
    """
    target = f"branch {branch}" if branch else "this branch"
    for run in runs:
        if run["workflowName"] != BUILD_WORKFLOW:
            continue
        if run["status"] not in LIVE_STATUSES:
            continue
        run_id = run["databaseId"]
        return (
            f"A {BUILD_WORKFLOW} run for {target} is {run['status']}: run {run_id} "
            f"{run['url']}\n"
            f"Pushing now supersedes it. Watch it with "
            f".github/scripts/watch-run.sh {run_id}, or push with `git push --no-verify` if that "
            f"run hung or you accept the supersession."
        )
    return ""


def pushed_branches(lines: list) -> list:
    """The branches a push writes, from pre-push's refspec lines, in order and without repeats.

    git gives four whitespace-separated fields per ref: local ref, local sha, remote ref and remote
    sha. A delete has a local sha of zeros and a tag's remote ref is outside `refs/heads/`, so
    neither names a branch whose run a push could supersede. Pure, so its cases need no repository.
    """
    branches = []
    for line in lines:
        fields = line.split()
        if len(fields) < 4:
            continue
        local_sha, remote_ref = fields[1], fields[2]
        if local_sha == "0" * 40:
            continue
        prefix = "refs/heads/"
        if not remote_ref.startswith(prefix):
            continue
        branch = remote_ref[len(prefix) :]
        if branch and branch not in branches:
            branches.append(branch)
    return branches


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


def refspec_lines():
    """The refspec lines pre-push wrote on stdin, or None when there is no pipe to read.

    A hook gets a pipe even when it has nothing to send, and git runs it that way for an
    already-up-to-date push, so an empty pipe means this push writes nothing and is allowed rather
    than falling back. A hand run gets a terminal, and reading that would wait for input, so a tty
    returns None and the caller falls back to the checked-out branch.
    """
    try:
        if sys.stdin is not None and sys.stdin.isatty():
            return None
        if sys.stdin is None:
            return []
        return sys.stdin.read().splitlines()
    except (OSError, ValueError):
        return []


def main() -> int:
    lines = refspec_lines()
    if lines is None:
        branch = current_branch()
        branches = [branch] if branch else []
    else:
        branches = pushed_branches(lines)
    for branch in branches:
        try:
            runs = branch_runs(branch)
        except GuardUnavailable as error:
            print(f"pre-push: {error}; allowing the push to {branch}.", file=sys.stderr)
            continue
        message = refusal(runs, branch)
        if message:
            print(message, file=sys.stderr)
            return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())