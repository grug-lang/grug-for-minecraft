#!/usr/bin/env python3
"""Check the smoketest's contract against contract_baseline.txt (#1548, #1589).

    contract.py <contract-log> <contract_baseline.txt> [--base-mod-api <mod_api.json>]
                [--base-baseline <contract_baseline.txt>] [--assert-final]

The first argument is the output of ``smoketest --contract``, which lists every ``mod_api.json``
entry with no implementation and then a ``contract:`` summary line. The baseline names the entries
the smoketest deliberately does not implement, each with a kind and a written reason:

    RenderContext.draw_box graphics: the host paints nothing, so no test can observe a drawn box
    TestTickContext.force_gc temporary: a collection pass the entity store does not have yet, #1586

``graphics`` is the only kind that may still be listed when #1548 closes: the host exists to run
logic, so an entry that draws or measures a frame is out of its scope. ``temporary`` is this issue's
remaining work and must be implemented before the issue can close. ``stubbed`` is the middle case:
the host registers the entry, because a test that calls a missing one errors, but every call marks
the run STUBBED, so the call answers without modelling what the loader does and a test that passes
on it proves nothing about the game. It also fails ``--assert-final``, and it is the only kind
allowed for an entry the host does implement.

A pull request that adds a ``mod_api.json`` entry without implementing it in ``smoketest.c`` fails
here. With ``--base-mod-api`` (the base commit's ``mod_api.json``) the check knows which entries the
change introduced, and such an entry may be missing only when it is listed as ``graphics``: a new
logic entry must be implemented in the same change, and a new graphics entry carries a reason a
reviewer reads. Without that option, an entry missing and not listed still fails, so the gate never
passes silently. A line whose entry is now implemented also fails, so the baseline stays exactly the
host's current gap.

``--base-baseline`` (the base commit's ``contract_baseline.txt``) closes the opposite direction: a
line is then legal only for an entry the base commit's baseline already listed, or for an entry this
change adds to ``mod_api.json``. A change that deletes an implementation and lists the entry as a
deliberate gap was implemented at base, so its line is new here and fails. The option is left out
for a base that has no ``contract_baseline.txt`` at all, which is only the change that introduces
the gate, and the removal rule is skipped then rather than guessed.
``--assert-final`` is the closure check: it also fails while any ``temporary`` or ``stubbed`` entry
is listed, so it passes only when every gap left is graphical, and it refuses a gap this change
relabels as ``graphics`` when the base commit called it work.
"""

from __future__ import annotations

import argparse
import importlib.util
import json
import sys
from pathlib import Path

GRAPHICS = "graphics"
TEMPORARY = "temporary"
STUBBED = "stubbed"
KINDS = (GRAPHICS, TEMPORARY, STUBBED)
MISSING_HEADER = "in mod_api.json with no implementation:"


def sibling(name: str):
    spec = importlib.util.spec_from_file_location(
        name.replace("-", "_"), Path(__file__).resolve().parent / f"{name}.py"
    )
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def entry_names(api: dict) -> set[str]:
    """Every entry name ``smoketest --contract`` prints: ``Class.method`` or a host function's."""
    table = sibling("gen_api_table")
    return {f"{cls}.{name}" if cls else name for cls, name in table.rows(api)}


def parse_contract(log: str) -> tuple[list[str], int | None]:
    """The entries listed with no implementation, and the count the summary line reports."""
    missing: list[str] = []
    summary: int | None = None
    in_missing = False
    for line in log.splitlines():
        stripped = line.strip()
        if line == MISSING_HEADER:
            in_missing = True
            continue
        if in_missing:
            if line.startswith("  ") and stripped:
                missing.append(stripped)
                continue
            in_missing = False
        if stripped.startswith("contract: "):
            # contract: <n> entries, <n> implemented, <n> missing, <n> orphans
            parts = stripped.split()
            try:
                summary = int(parts[5])
            except (IndexError, ValueError):
                raise ValueError(f"the contract summary is not readable: {stripped!r}") from None
    return missing, summary


def parse_baseline(text: str) -> tuple[dict[str, tuple[str, str]], list[str]]:
    """The baseline entries mapped to (kind, reason), and the problems with the file."""
    entries: dict[str, tuple[str, str]] = {}
    problems: list[str] = []
    for number, raw in enumerate(text.splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        name, space, rest = line.partition(" ")
        if not space:
            problems.append(f"line {number}: {line!r} needs a kind and a reason after the name")
            continue
        kind, colon, reason = rest.partition(":")
        kind = kind.strip()
        reason = reason.strip()
        if kind not in KINDS:
            problems.append(
                f"line {number}: {name} has kind {kind!r}, which is not one of {', '.join(KINDS)}"
            )
            continue
        if not colon or not reason:
            problems.append(f"line {number}: {name} needs a reason after a colon")
            continue
        if name in entries:
            problems.append(f"line {number}: {name} is listed twice")
            continue
        entries[name] = (kind, reason)
    return entries, problems


def baseline_kinds(text: str) -> dict[str, str]:
    """The kind each entry a baseline file lists has, however malformed the rest of its line is.

    The base is read only to judge this change, so a line it cannot parse is not this change's to
    report: its first word and second word are taken as the name and the kind.
    """
    kinds: dict[str, str] = {}
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split(None, 2)
        if len(parts) >= 2:
            # The kind ends at the reason's colon, which a line may write with no space after it,
            # so ``temporary:x`` has to read as ``temporary`` or the closure relabel rule misses it.
            kinds[parts[0]] = parts[1].split(":", 1)[0].strip()
    return kinds


def check(
    missing: list[str],
    entries: dict[str, tuple[str, str]],
    final: bool,
    new_entries: set[str] | None = None,
    base_entries: dict[str, str] | None = None,
) -> list[str]:
    """Every way the contract and the baseline disagree, as lines to print."""
    problems: list[str] = []
    missing_set = set(missing)
    new_entries = new_entries or set()
    for name in missing:
        if name not in entries:
            problems.append(
                f"{name} has no implementation in the smoketest and is not in contract_baseline.txt;"
                " implement it in smoketest.c, or list it there with a kind and a reason"
            )
    for name, (kind, _) in entries.items():
        if name in missing_set:
            if kind == STUBBED:
                problems.append(
                    f"{name} is listed as {STUBBED}, but the smoketest does not implement it at"
                    f" all, so there is nothing to stub: implement it, or list it as {TEMPORARY}"
                )
            continue
        if kind == STUBBED:
            continue
        problems.append(
            f"{name} is in contract_baseline.txt but the smoketest implements it; remove that line"
        )
    for name in sorted(new_entries & missing_set):
        kind = entries.get(name, (None, None))[0]
        if kind == GRAPHICS or name not in entries:
            # graphics is allowed, and an entry absent from the baseline is already reported above.
            continue
        problems.append(
            f"{name} is a new mod_api.json entry and is listed as {kind or 'nothing'};"
            " implement it in smoketest.c in this change, or, when the host cannot answer it at"
            f" all, mark it {GRAPHICS} with the reason why"
        )
    if base_entries is not None:
        for name in sorted(entries):
            if name in base_entries or name in new_entries:
                continue
            problems.append(
                f"{name} is listed in contract_baseline.txt, but the base commit's baseline did"
                " not list it and this change does not add it to mod_api.json, so the entry was"
                " implemented at base: implement it in smoketest.c again, rather than listing a"
                " removed implementation as a deliberate gap"
            )
    if final:
        for name, (kind, _) in entries.items():
            if kind != GRAPHICS:
                problems.append(
                    f"{name} is still listed as {kind}; #1548 can close only when the one gap left"
                    f" is {GRAPHICS}"
                )
            elif base_entries is not None and base_entries.get(name) in (TEMPORARY, STUBBED):
                problems.append(
                    f"{name} is listed as {GRAPHICS} here but as {base_entries[name]} at the base"
                    " commit: moving a gap into the kind closure accepts hides that it is still"
                    " work, so implement it instead, or leave the kind the base gave it"
                )
    return problems


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=(__doc__ or "").split("\n\n")[0])
    parser.add_argument("contract_log")
    parser.add_argument("baseline")
    parser.add_argument(
        "--mod-api",
        metavar="PATH",
        help="this commit's mod_api.json (default: the repository's)",
    )
    parser.add_argument(
        "--base-mod-api",
        metavar="PATH",
        help="the base commit's mod_api.json, so a newly added entry is judged as new",
    )
    parser.add_argument(
        "--base-baseline",
        metavar="PATH",
        help="the base commit's contract_baseline.txt, so a line for an entry that was"
        " implemented at base fails",
    )
    parser.add_argument("--assert-final", dest="final", action="store_true")
    args = parser.parse_args(argv)
    log = sys.stdin.read() if args.contract_log == "-" else Path(args.contract_log).read_text()
    try:
        missing, summary = parse_contract(log)
    except ValueError as e:
        print(f"::error::contract: {e}")
        return 1
    entries, problems = parse_baseline(Path(args.baseline).read_text())
    mod_api = Path(args.mod_api or Path(__file__).resolve().parents[2] / "mod_api.json")
    if not mod_api.is_file():
        problems.append(f"the mod_api.json at {mod_api} does not exist")
        new_entries: set[str] = set()
    elif args.base_mod_api:
        new_entries = entry_names(json.loads(mod_api.read_text())) - entry_names(
            json.loads(Path(args.base_mod_api).read_text())
        )
    else:
        new_entries = set()
    base_entries: dict[str, str] | None = None
    if args.base_baseline:
        base_entries = baseline_kinds(Path(args.base_baseline).read_text())
    if summary is None:
        problems.append("the contract log has no 'contract:' summary line")
    elif summary != len(missing):
        problems.append(
            f"the contract summary says {summary} entries are missing, but {len(missing)} are listed"
        )
    problems.extend(check(missing, entries, args.final, new_entries, base_entries))
    print(
        f"contract baseline: {len(missing)} missing, {len(entries)} listed,"
        f" {len(set(missing) - entries.keys())} unlisted, {len(entries.keys() - set(missing))} stale"
    )
    for problem in problems:
        print(f"::error::contract: {problem}")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
