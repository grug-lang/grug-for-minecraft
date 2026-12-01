#!/usr/bin/env python3
"""Checks that every mixin a loader's mixin config names has a source file in the tree.

The universal jar job runs the same check on the assembled jar (universal_jar.py), but that job runs
only on a push to main, so a config left naming a mixin whose class was deleted boots the pull
request's loader into a MixinApplyError instead (#2077).
"""

import json
import sys
from pathlib import Path

SIDES = ("mixins", "client", "server")


def configs(repo):
    return sorted(repo.glob("loaders/*/src/main/resources/*.mixins.json")) + sorted(
        repo.glob("shared/*/src/main/resources/*.mixins.json")
    )


def source_roots(repo):
    return sorted(repo.glob("loaders/*/src/main/java")) + sorted(
        repo.glob("shared/*/src/main/java")
    )


def problems(repo):
    """Every mixin a config names that no source file holds, each with its config."""
    repo = Path(repo)
    roots = source_roots(repo)
    found = []
    for config in configs(repo):
        try:
            data = json.loads(config.read_text())
        except (OSError, ValueError) as error:
            found.append(f"{config.relative_to(repo)}: {error}")
            continue
        package = str(data.get("package", "")).replace(".", "/")
        grug = data.get("grug", {})
        listed = []
        for side in SIDES:
            listed += data.get(side, [])
            listed += grug.get(side, [])
        for mixin in listed:
            relative = f"{package}/{mixin.replace('.', '/')}.java"
            if not any((root / relative).is_file() for root in roots):
                found.append(f"{config.relative_to(repo)} names {mixin}, which has no source file")
    return found


def main():
    found = problems(Path(__file__).resolve().parent.parent.parent)
    for problem in found:
        print(problem, file=sys.stderr)
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
