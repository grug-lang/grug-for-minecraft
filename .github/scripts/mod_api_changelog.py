#!/usr/bin/env python3
"""Writes the mod_api.md diff since the previous release, for the weekly release's changelog.

    mod_api_changelog.py --previous <ref> --current <ref> --out <path>

The release body gets one collapsed block holding the API's own diff, so a player or a mod author
can see what the API gained or lost without opening the compare page (#2461). The diff is
``git diff --no-color <previous> <current> -- mod_api.md``, verbatim; the summary above it names
how many entries were added, removed and modified.

An entry is a line of mod_api.md that is not blank, does not start with ``#`` and is not the
generated-file notice, so headings and the notice never count as entries. ``count_changes``
classifies two entry lists with ``difflib.SequenceMatcher``: an ``insert`` opcode adds, a ``delete``
removes, and a ``replace`` reports ``min(len(old), len(new))`` modified plus the excess as added or
removed, which is what turns a changed line into one modified entry rather than one added and one
removed.

This is a changelog section, never a gate: a previous ref this checkout cannot resolve writes a
block that says so and exits 0, and a missing mod_api.md at the previous ref counts as empty. A
genuine failure, such as git itself failing on a resolved ref, still raises and fails the run.
"""

from __future__ import annotations

import argparse
import difflib
import subprocess
import sys
from pathlib import Path

MOD_API = "mod_api.md"
# The first line mod_api.md is generated with, which is not an entry.
NOTICE_PREFIX = "Generated from mod_api.json"
NO_CHANGES = "No changes."
NO_COMPARISON = "No comparison."


def entry_lines(text: str) -> list:
    """The entry lines of mod_api.md's text, in order, without blank lines, headings or the notice."""
    entries = []
    for line in text.splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith("#") or stripped.startswith(NOTICE_PREFIX):
            continue
        entries.append(line.rstrip())
    return entries


def count_changes(previous: list, current: list) -> tuple:
    """The added, removed and modified entry counts between the two entry lists."""
    added = removed = modified = 0
    # autojunk would treat a repeated line as junk in a long list, and mod_api.md has hundreds.
    matcher = difflib.SequenceMatcher(None, previous, current, autojunk=False)
    for tag, i1, i2, j1, j2 in matcher.get_opcodes():
        old = i2 - i1
        new = j2 - j1
        if tag == "insert":
            added += new
        elif tag == "delete":
            removed += old
        elif tag == "replace":
            modified += min(old, new)
            added += max(new - old, 0)
            removed += max(old - new, 0)
    return added, removed, modified


def summary(added: int, removed: int, modified: int) -> str:
    return f"{MOD_API}: {added} added, {removed} removed, {modified} modified"


def format_block(title: str, body: str) -> str:
    """The collapsed block the release body carries, with the body in a diff fence."""
    return "\n".join(
        [
            "<details>",
            f"<summary>{title}</summary>",
            "",
            "```diff",
            body.rstrip(),
            "```",
            "",
            "</details>",
            "",
        ]
    )


def git(*args: str) -> str:
    return subprocess.run(["git", *args], check=True, capture_output=True, text=True).stdout


def ref_exists(ref: str) -> bool:
    """Whether git resolves the ref to a commit."""
    result = subprocess.run(
        ["git", "rev-parse", "--verify", "--quiet", f"{ref}^{{commit}}"],
        capture_output=True,
        text=True,
    )
    return result.returncode == 0 and bool(result.stdout.strip())


def read_entries(ref: str) -> list:
    """The ref's mod_api.md entries; a ref that has no mod_api.md has none."""
    exists = subprocess.run(["git", "cat-file", "-e", f"{ref}:{MOD_API}"], capture_output=True)
    if exists.returncode != 0:
        return []
    return entry_lines(git("show", f"{ref}:{MOD_API}"))


def build_block(previous: str, current: str) -> str:
    """The block for the two refs, or one saying the previous release could not be compared."""
    if not ref_exists(previous):
        title = f"{MOD_API}: the previous release {previous} could not be compared"
        return format_block(title, NO_COMPARISON)
    added, removed, modified = count_changes(read_entries(previous), read_entries(current))
    diff = git("diff", "--no-color", previous, current, "--", MOD_API)
    return format_block(summary(added, removed, modified), diff or NO_CHANGES)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--previous", required=True, help="the previous release's tag or commit")
    parser.add_argument("--current", required=True, help="the release's tag or commit")
    parser.add_argument("--out", required=True, type=Path, help="the file to write the block to")
    args = parser.parse_args(argv)

    block = build_block(args.previous, args.current)
    args.out.write_text(block, encoding="utf-8")
    print(block.splitlines()[1])
    return 0


if __name__ == "__main__":
    sys.exit(main())
