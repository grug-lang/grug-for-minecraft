#!/usr/bin/env python3
"""Refuse an accept dispatch that names no mod.

    accept-mods.py <accept> <mods>

exits 0 when the dispatch may run, and 1 with a one-line message when ``accept`` is true and
``mods`` is empty. The discover job runs it on every dispatch before any loader job starts, so a
dispatch that would accept every mod's mismatches fails the run instead of spending it.

An accept writes a loader's PNG only where a capture matches none of that directory's references
(#1092, #2066), so its tree is reviewed as a whole: a run that also matched every other mod's
mismatches would leave a tree nobody can review, and each of those mismatches is another mod's
defect rather than this accept's golden. The mods filter is therefore part of an accept's meaning,
not an optimisation. A run that is not an accept (``accept`` is false, which is every pull request,
push, schedule and plain dispatch) selects everything as it always has.
"""

from __future__ import annotations

import sys


def refusal(accept: str, mods: str) -> str | None:
    """The one-line reason this dispatch must not run, or None when it may."""
    if accept == "true" and not mods.strip():
        return (
            "accept-mods: an accept dispatch must name its mod in the mods input, because a run"
            " with no mods filter would accept every other mod's mismatches too"
        )
    return None


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print("usage: accept-mods.py <accept> <mods>", file=sys.stderr)
        return 2
    accept, mods = argv
    reason = refusal(accept, mods)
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
