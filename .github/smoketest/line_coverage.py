#!/usr/bin/env python3
"""Line and branch coverage of the smoketest host (src/) from the mods/coverage/ tests, for the smoketest job (#1589).

    line_coverage.py <gcov-json-file> <source>... [--assert]

The first argument is the output of ``gcov --json-format --stdout`` (``-`` reads stdin), one
document per data file, and the rest are the sources to measure, told apart by file name. A line is
covered when its count is above 0, and a branch (gcov's per-line ``branches``) when its count is
above 0. A marker excludes its line and that line's branches alike. Every marker carries the UTC
minute of its last review and, except for ``_STOP``, a written reason, so that a missing test is
never hidden by a bare marker (#2375):

    code();  // SMOKETEST_EXCL@2026-01-02T03:04Z: why no committed test can reach this line
    code();  // SMOKETEST_EXCL_BRANCH@2026-01-02T03:04Z: why no committed test can take this line's other branch
    // SMOKETEST_EXCL_START@2026-01-02T03:04Z: why no committed test can reach these lines
    ...
    // SMOKETEST_EXCL_STOP@2026-01-02T03:04Z

The stamp is exactly ``YYYY-MM-DDTHH:MMZ``. The _BRANCH form hides only the branches of its line, so
the line itself must still run to count as covered. A marker whose stamp is missing or malformed, a
marker other than _STOP with no reason, a _STOP with a reason, a _STOP whose stamp differs from its
_START's, a START with no STOP, a STOP with no START and a nested START are all problems. A problem
is reported against its line and the marker excludes nothing, so a broken block leaves its lines
counted rather than hiding them. It prints both percentages and the uncovered ``line`` numbers and
branch lines, and exits 0, unless ``--assert`` is given, which exits 1 below 100% of either or on a
bad marker. The job runs with the assertion on by default; a diagnostic run turns it off by
setting SMOKETEST_ASSERT_COVERAGE to exactly `false`.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from datetime import datetime
from pathlib import Path

# The UTC minute at which a person or agent last checked that the reason still holds (#2375). It
# holds a colon, so the stamp alternative comes before the loose one that still recognises a broken
# stamp and lets the reason be read; otherwise the first colon would cut the stamp at its hour.
STAMP = r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}Z"

# The marker has to start a // comment: the text outside a comment, such as a string, is no marker.
# The lookahead rejects a longer name such as SMOKETEST_EXCLUSIVE, while a digit passes, so a stamp
# glued straight onto the name is recognised and reported instead of skipped. It is not a \b because
# @ and a missing stamp are not word boundaries.
MARKER = re.compile(
    r"^(?:[^\"\n]|\"(?:[^\"\\\n]|\\.)*\")*?//\s*SMOKETEST_EXCL(_START|_STOP|_BRANCH)?"
    r"(?![A-Za-z_])(?:@(" + STAMP + r"(?=:|\s|$)|[^\s:]*))?(?:\s*:\s*(\S.*))?"
)


def _stamp_problem(number: int, stamp: str | None) -> str | None:
    """What is wrong with a marker's stamp, or None when it is exactly YYYY-MM-DDTHH:MMZ."""
    if not stamp:
        return f"line {number}: an exclusion needs a stamp after @"
    if not re.fullmatch(STAMP, stamp):
        return f"line {number}: the stamp @{stamp} is not YYYY-MM-DDTHH:MMZ"
    try:
        datetime.strptime(stamp, "%Y-%m-%dT%H:%MZ")
    except ValueError:
        return f"line {number}: the stamp @{stamp} is not a real UTC minute"
    return None


def _scan(source: str) -> tuple[set[int], set[int], list[str]]:
    """The lines excluded, the lines whose branches alone are excluded, and the marker problems.

    A range's lines stay pending until its _STOP closes it, so a _STOP that cannot be matched to a
    well-formed _START withdraws the whole block instead of leaving it half excluded.
    """
    excluded: set[int] = set()
    branches: set[int] = set()
    problems: list[str] = []
    start: int | None = None  # the line of the open SMOKETEST_EXCL_START
    start_stamp: str | None = None
    start_good = False
    pending: list[int] = []
    for number, line in enumerate(source.splitlines(), 1):
        match = MARKER.search(line)
        if match is None:
            if start is not None:
                pending.append(number)
            continue
        kind, stamp, reason = match.group(1) or "", match.group(2), match.group(3)
        stamp_problem = _stamp_problem(number, stamp)
        if stamp_problem is not None:
            problems.append(stamp_problem)
        good = stamp_problem is None
        if kind != "_STOP" and not reason:
            problems.append(f"line {number}: an exclusion needs a reason after a colon")
            good = False
        if start is not None:
            pending.append(number)
        if kind == "_BRANCH":
            if good:
                branches.add(number)
            continue  # excludes branches only
        if kind == "_START":
            if start is not None:
                problems.append(
                    f"line {number}: SMOKETEST_EXCL_START inside the one at line {start}"
                )
                # The outer START is a problem, so its block hides nothing; the inner one starts
                # fresh and may still be well formed.
            start, start_stamp, start_good = number, stamp, good
            pending = [number]
        elif kind == "_STOP":
            if start is None:
                problems.append(f"line {number}: SMOKETEST_EXCL_STOP with no START")
            else:
                if reason:
                    problems.append(f"line {number}: SMOKETEST_EXCL_STOP takes no reason")
                    good = False
                if good and start_stamp is not None and stamp != start_stamp:
                    problems.append(
                        f"line {number}: SMOKETEST_EXCL_STOP stamp @{stamp} differs from"
                        f" the START's @{start_stamp}"
                    )
                    good = False
                if start_good and good:
                    excluded.update(pending)
            start, start_stamp, start_good, pending = None, None, False, []
        elif good:
            excluded.add(number)
    if start is not None:
        problems.append(f"line {start}: SMOKETEST_EXCL_START is never stopped")
    return excluded, branches, problems


def branch_excluded_lines(source: str) -> set[int]:
    """The 1-based lines whose branches (and only those) a _BRANCH marker excludes."""
    return _scan(source)[1]


def excluded_lines(source: str) -> tuple[set[int], list[str]]:
    """The 1-based lines excluded by a well-formed marker, and the problems with the markers."""
    excluded, _, problems = _scan(source)
    return excluded, problems


def measure(gcov: dict, source: str, name: str = "smoketest.c") -> tuple:
    """Counted lines, covered lines, uncovered lines, counted branches, covered branches, the
    uncovered branches as (line, index) pairs, and the marker problems."""
    excluded, branch_lines, problems = _scan(source)
    counts: dict[int, int] = {}
    branches: dict[tuple[int, int], int] = {}
    for file in gcov.get("files", []):
        if Path(file["file"]).name != name:
            continue
        for line in file["lines"]:
            number = line["line_number"]
            counts[number] = counts.get(number, 0) + line["count"]
            for index, branch in enumerate(line.get("branches", [])):
                key = (number, index)
                branches[key] = branches.get(key, 0) + branch["count"]
    counted = {n: c for n, c in counts.items() if n not in excluded}
    missed = sorted(n for n, c in counted.items() if c == 0)
    branch_excluded = excluded | branch_lines
    kept = {k: c for k, c in branches.items() if k[0] not in branch_excluded}
    missed_branches = sorted(k for k, c in kept.items() if c == 0)
    return (
        len(counted),
        len(counted) - len(missed),
        missed,
        len(kept),
        len(kept) - len(missed_branches),
        missed_branches,
        problems,
    )


def load(raw: str) -> dict:
    """The files of every gcov document in the text, which holds one per data file."""
    files: list = []
    decoder = json.JSONDecoder()
    rest = raw.strip()
    while rest:
        document, end = decoder.raw_decode(rest)
        files += document.get("files", [])
        rest = rest[end:].lstrip()
    return {"files": files}


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=(__doc__ or "").split("\n\n")[0])
    parser.add_argument("gcov_json")
    parser.add_argument("sources", nargs="+")
    parser.add_argument("--assert", dest="check", action="store_true")
    args = parser.parse_args(argv)
    raw = sys.stdin.read() if args.gcov_json == "-" else Path(args.gcov_json).read_text()
    gcov = load(raw)
    total = covered = btotal = bcovered = 0
    missed: list[str] = []
    bmissed: list[str] = []
    problems: list[str] = []
    for source in args.sources:
        name = Path(source).name
        t, c, m, bt, bc, bm, p = measure(gcov, Path(source).read_text(), name)
        total, covered, btotal, bcovered = total + t, covered + c, btotal + bt, bcovered + bc
        missed += [f"{name}:{n}" for n in m]
        # One entry per line, with how many of its branches are uncovered.
        per_line: dict[int, int] = {}
        for number, _ in bm:
            per_line[number] = per_line.get(number, 0) + 1
        bmissed += [f"{name}:{n} ({count})" for n, count in per_line.items()]
        problems += [f"{name} {problem}" for problem in p]
    percent = 100.0 * covered / total if total else 0.0
    bpercent = 100.0 * bcovered / btotal if btotal else 0.0
    print(f"smoketest line coverage: {covered}/{total} lines, {percent:.1f}%")
    if missed:
        print("uncovered lines: " + ", ".join(missed))
    print(f"smoketest branch coverage: {bcovered}/{btotal} branches, {bpercent:.1f}%")
    if bmissed:
        print("uncovered branches: " + ", ".join(bmissed))
    for problem in problems:
        print(f"::warning::smoketest exclusion problem, {problem}")
        print(f"EXCLUSION PROBLEM: {problem}")
    if args.check and (missed or bmissed or problems or total == 0):
        print("coverage assertion: FAILED")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
