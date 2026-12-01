#!/usr/bin/env python3
"""Refuse an accept dispatch that names no mod, or that narrows the suite to coverage alone.

    accept-mods.py <accept> <mods> <coverage-only>

exits 0 when the dispatch may run, and 1 with a one-line message when ``accept`` is true and
``mods`` is empty, or when ``accept`` is true while ``coverage-only`` is too. The discover job runs
it on every dispatch before any loader job starts, so a dispatch that would accept every mod's
mismatches, or that would accept nothing at all, fails the run instead of spending it.

An accept writes a loader's PNG only where a capture matches none of that directory's references
(#1092, #2066), so its tree is reviewed as a whole: a run that also matched every other mod's
mismatches would leave a tree nobody can review, and each of those mismatches is another mod's
defect rather than this accept's golden. The mods filter is therefore part of an accept's meaning,
not an optimisation. The coverage-only input is incompatible with it for the same reason: it fills
every development job's mods with ``coverage`` (#831), which the loader job prefers over the
dispatch's ``mods``, so an accept that also set it would run no test of the mod it names, write no
golden of that mod, and still go green. A run that is not an accept (``accept`` is false, which is
every pull request, push, schedule and plain dispatch) selects everything as it always has.
"""

from __future__ import annotations

import sys


def refusal(accept: str, mods: str, coverage_only: str) -> str | None:
    """The one-line reason this dispatch must not run, or None when it may."""
    if accept == "true" and not mods.strip():
        return (
            "accept-mods: an accept dispatch must name its mod in the mods input, because a run"
            " with no mods filter would accept every other mod's mismatches too"
        )
    if accept == "true" and coverage_only == "true":
        return (
            "accept-mods: the accept and coverage-only inputs cannot be combined, because an accept"
            " cannot narrow the suite to mods/coverage: the goldens it exists to write are the"
            " named mod's"
        )
    return None


def main(argv: list[str]) -> int:
    if len(argv) != 3:
        print("usage: accept-mods.py <accept> <mods> <coverage-only>", file=sys.stderr)
        return 2
    accept, mods, coverage_only = argv
    reason = refusal(accept, mods, coverage_only)
    if reason:
        print(reason, file=sys.stderr)
        return 1
    if accept == "true":
        print(f"accept-mods: accepting the captures of {mods}", file=sys.stderr)
    else:
        print("accept-mods: not an accept dispatch", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
