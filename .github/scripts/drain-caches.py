#!/usr/bin/env python3
"""Delete the caches of a merged pull request, which no later run can restore (#825).

    drain-caches.py <pull-request> [--dry-run] [--api-base <url>] [--repo-slug <owner/repo>]
    drain-caches.py --run-event <workflow_run payload> [--dry-run] [--api-base <url>] [--repo-slug ...]
    drain-caches.py --push-event <push payload> [--dry-run] [--api-base <url>] [--repo-slug ...]

A cache entry is readable only from the ref that wrote it and from the default branch, so the
entries under a pull request's ``refs/pull/<n>/merge`` and under its head branch cannot be restored
once it merges: a merged pull request never runs again, its head branch is deleted on merge here, and
the push to ``main`` that carried it recomputes its keys under ``refs/heads/main``. Nothing else
removes them, so they sat in the store until the 10 GB cap evicted something a run still needed,
which happened twice before (#699). This deletes exactly those two refs of one merged pull request,
and nothing else: an unmerged pull request's entries are still its own (it can be reopened and run
again), ``main``'s are never named, and a head branch whose owner is not this repository is not in
this store's refs at all. A head branch that outlived its merge is drained with the rest: its work is
in ``main``, and a branch kept for later is new work that warms its own caches.

``--run-event`` is the second pass. A pull request merged before its run finished still has jobs
going, and a job saves its caches at the end, so entries land under those refs after the
``--push-event`` drain has run. The run's own completion is later than every one of
its saves, so the workflow drains the pull requests that event names and the late entries go too.

``--push-event`` is the first pass now that GitHub refuses the ``pull_request_target`` event in a
public repository unless a repository policy allows it (#2210). A rebase merge is a push to
``main``, and GitHub records the pushed head commit under the pull request it came from, so the
push names the pull request to drain. The workflow file and script are the ones on the pushed
commit, which is code the merge already brought to ``main``, and no pull request that has not
merged is run.

It reads the pull request itself rather than trusting its caller, so running it by hand for a pull
request that has not merged deletes nothing. ``--dry-run`` prints what it would delete.

Prints one line per ref with the entries and bytes it deleted, then a total, and exits 1 when a
deletion failed, so a drain that stopped working is a red run rather than a store filling up. An
entry the cap evicted between the listing and the deletion is reported as already gone, not failed,
and a 5xx answer from the cache backend is retried before it counts as one, because a ``DELETE`` is
idempotent and that answer is transient.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

# A branch of one of these names is never drained, whatever names it. Neither can be a merged pull
# request's head here, so this only stops a mistake from emptying the default branch's caches.
PROTECTED_REFS = ("refs/heads/main", "refs/heads/master")
# The most entries one listing page holds. The script pages until a page comes back short, so an
# empty store, a store over the cap and a pull request with a full generation all work.
PER_PAGE = 100
# How often one deletion is asked for when the cache backend answers 5xx, and how long the second
# attempt waits, doubled for each further one. Three attempts span a few seconds, which is enough
# for a backend that is answering transiently and short enough that a store that really refuses one
# entry cannot hold the job past its own 10 minutes (#1832).
DELETE_ATTEMPTS = 3
DELETE_RETRY_SECONDS = 2


def api(url: str, token: str, method: str = "GET"):
    """The JSON at url, authenticated with the workflow's token, or None for 204, or raises."""
    request = urllib.request.Request(
        url,
        method=method,
        headers={
            "Authorization": f"Bearer {token}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
        },
    )
    with urllib.request.urlopen(request) as response:
        if response.status == 204:
            return None
        return json.load(response)


def pull_request(api_base: str, slug: str, number: int, token: str) -> dict:
    """The pull request GitHub holds, which carries whether it merged and what its branch is."""
    return api(f"{api_base}/repos/{slug}/pulls/{number}", token)


def refs_to_drain(pull: dict, number: int, slug: str) -> list[str]:
    """The refs of this pull request that no run can restore any more, or [] when it has not merged.

    The merge ref is this repository's whatever the head is, since the base repository runs the pull
    request's workflows and a cache is written to the repository whose run wrote it. The head branch
    is drained only when the pull request's own repository holds it: a fork's branch of the same name
    in this repository is another piece of work, and a deleted fork names no branch at all.
    """
    if not pull.get("merged_at"):
        return []
    refs = [f"refs/pull/{number}/merge"]
    head = pull.get("head") or {}
    head_repo = head.get("repo") or {}
    branch = head.get("ref") or ""
    base = (pull.get("base") or {}).get("ref") or ""
    if head_repo.get("full_name") != slug or not branch or branch == base:
        return refs
    ref = f"refs/heads/{branch}"
    if ref not in PROTECTED_REFS:
        refs.append(ref)
    return refs


def pull_requests_in_run(event: dict) -> list[int]:
    """The pull requests a completed run names, in order and without repeats.

    A run of a merged pull request can save a cache after the merge's drain has run, and its
    completion is later than every one of its saves, which is why the workflow calls this with the
    ``workflow_run`` event (#825). A run that names none, such as a push to ``main`` or a dispatch on
    a branch, names no pull request and so nothing to drain.
    """
    numbers: list[int] = []
    for pull in (event.get("workflow_run") or {}).get("pull_requests") or []:
        number = (pull or {}).get("number")
        if isinstance(number, int) and number not in numbers:
            numbers.append(number)
    return numbers


def pull_requests_in_push(payload: dict, api_base: str, slug: str, token: str) -> list[int]:
    """The pull requests GitHub records the pushed head commit under, in order and without repeats.

    A rebase merge is a push to ``main`` whose head is a commit of the merged pull request, and
    GitHub maps that commit back to the pull request (#2210). A push of a commit no pull request
    holds, such as a merge commit made on ``main`` itself, names none. The caller re-reads each pull
    request before deleting anything, so a number whose pull request has not merged drains nothing.
    """
    sha = payload.get("after") or (payload.get("head_commit") or {}).get("id") or ""
    if not sha or not sha.strip("0"):
        return []
    pulls = api(f"{api_base}/repos/{slug}/commits/{sha}/pulls", token) or []
    numbers: list[int] = []
    for pull in pulls:
        number = (pull or {}).get("number")
        if isinstance(number, int) and number not in numbers:
            numbers.append(number)
    return numbers


def caches_of(api_base: str, slug: str, ref: str, token: str) -> list[dict]:
    """Every cache entry of one ref, paged, as GitHub lists it."""
    url = f"{api_base}/repos/{slug}/actions/caches"
    entries: list[dict] = []
    page = 1
    while True:
        params = urllib.parse.urlencode({"ref": ref, "per_page": PER_PAGE, "page": page})
        batch = api(f"{url}?{params}", token).get("actions_caches") or []
        entries.extend(batch)
        if len(batch) < PER_PAGE:
            return entries
        page += 1


def delete_cache(api_base: str, slug: str, cache_id: int, token: str) -> bool:
    """Delete one entry, False when it was already gone, and raise on any other refusal.

    A 5xx is the cache backend answering transiently rather than a verdict about the request, and a
    ``DELETE`` is idempotent, so the same request repeated either deletes the entry or finds it
    already gone. A 4xx is a verdict about the request or the token, which repeating cannot change.
    """
    url = f"{api_base}/repos/{slug}/actions/caches/{cache_id}"
    attempt = 0
    while True:
        attempt += 1
        try:
            api(url, token, method="DELETE")
            return True
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return False
            if e.code < 500 or attempt >= DELETE_ATTEMPTS:
                raise
            print(
                f"drain-caches: {cache_id}: attempt {attempt} of {DELETE_ATTEMPTS} answered"
                f" {e.code}, retrying",
                file=sys.stderr,
            )
            time.sleep(DELETE_RETRY_SECONDS * attempt)


def megabytes(count: int) -> str:
    """A byte count as the audits report it, in millions of bytes with one decimal."""
    return f"{count / 1_000_000:.1f} MB"


def drain(api_base: str, slug: str, number: int, token: str, dry_run: bool) -> int:
    """Drain one merged pull request's refs, and return the exit code."""
    pull = pull_request(api_base, slug, number, token)
    refs = refs_to_drain(pull, number, slug)
    action = "would delete" if dry_run else "deleted"
    if not refs:
        print(
            f"drain-caches: #{number} has not merged, so its refs are still its own; deleted nothing",
            file=sys.stderr,
        )
        return 0
    print(f"drain-caches: #{number} merged, draining {', '.join(refs)}", file=sys.stderr)
    total_entries = total_bytes = gone = 0
    failures = 0
    for ref in refs:
        entries = caches_of(api_base, slug, ref, token)
        ref_entries = ref_bytes = 0
        for entry in entries:
            cache_id = entry["id"]
            if not dry_run:
                try:
                    if not delete_cache(api_base, slug, cache_id, token):
                        gone += 1
                        continue
                except Exception as e:  # noqa: BLE001 - one failed entry still drains the rest
                    failures += 1
                    print(
                        f"drain-caches: {ref}: {cache_id} ({entry['key']}) could not be deleted:"
                        f" {type(e).__name__}: {e}",
                        file=sys.stderr,
                    )
                    continue
            ref_entries += 1
            ref_bytes += entry["size_in_bytes"]
        total_entries += ref_entries
        total_bytes += ref_bytes
        print(f"drain-caches: {ref}: {ref_entries} entries, {megabytes(ref_bytes)} {action}")
    print(
        f"drain-caches: {total_entries} entries, {megabytes(total_bytes)} {action},"
        f" {gone} already gone"
    )
    if failures:
        print(f"drain-caches: {failures} entries could not be deleted", file=sys.stderr)
        return 1
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=(__doc__ or "").split("\n\n")[0])
    parser.add_argument("number", type=int, nargs="?", help="the pull request's number")
    parser.add_argument(
        "--run-event",
        metavar="PATH",
        help="a workflow_run event payload: drain every pull request the run names",
    )
    parser.add_argument(
        "--push-event",
        metavar="PATH",
        help="a push event payload: drain the pull request its head commit belongs to",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="print what would be deleted, and delete nothing",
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
            "drain-caches: deleted nothing: GITHUB_REPOSITORY is not set, which names the repository",
            file=sys.stderr,
        )
        return 1
    if (args.run_event is not None) + (args.push_event is not None) + (args.number is not None) > 1:
        parser.error("a pull request number, --run-event and --push-event name different things")
    if args.number is None and args.run_event is None and args.push_event is None:
        parser.error("a pull request number, --run-event or --push-event is required")
    try:
        if args.run_event is not None:
            with open(args.run_event, encoding="utf-8") as payload:
                numbers = pull_requests_in_run(json.load(payload))
            if not numbers:
                print(
                    "drain-caches: the run names no pull request, so there is nothing to drain",
                    file=sys.stderr,
                )
                return 0
            return max(
                drain(args.api_base, args.repo_slug, n, token, args.dry_run) for n in numbers
            )
        if args.push_event is not None:
            with open(args.push_event, encoding="utf-8") as payload:
                numbers = pull_requests_in_push(
                    json.load(payload), args.api_base, args.repo_slug, token
                )
            if not numbers:
                print(
                    "drain-caches: the pushed commit names no pull request,"
                    " so there is nothing to drain",
                    file=sys.stderr,
                )
                return 0
            return max(
                drain(args.api_base, args.repo_slug, n, token, args.dry_run) for n in numbers
            )
        return drain(args.api_base, args.repo_slug, args.number, token, args.dry_run)
    except Exception as e:  # noqa: BLE001 - a drain that cannot read the API has not finished
        print(
            f"drain-caches: stopped: {type(e).__name__}: {e};"
            f" whatever was deleted before this point stays deleted",
            file=sys.stderr,
        )
        return 1


if __name__ == "__main__":
    sys.exit(main())
