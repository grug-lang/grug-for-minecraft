#!/usr/bin/env python3
"""Print whether a pull request's diff needs the installed-beside-JEI leg, ``true`` or ``false``.

    coexistence-needed.py <base> <head> [--repo <dir>]

The ``1.20.6-forge installed beside JEI`` job is the only leg with another mod installed beside
grug, and it is where a change that is green on every development and plain installed leg still
showed: the light and settle defect the #2302 series brought into `main` (#2397) and the stale layout
read of #2406 both reddened it alone. It used to run only on `main` and a dispatch, because its own
condition excluded every pull request, so such a change first showed after its merge (#2403).

A pull request runs the leg when its diff can change what that game sees: ``core/``, which every
loader compiles and every class of the installed game runs, ``mod_api.json``, which decides what grug
code calls and what the host generates, ``loaders/1.20.6-forge/``, the one loader this leg installs,
and the installed launch itself, which is installed-needed.py's ``LAUNCH_FILES`` and ``LAUNCH_DIRS``
and only an installed game runs. Every other path answers ``false``: another loader's own code, a
mod's files and its goldens, the CI's other machinery and prose reach no class this leg runs.

Only a pull request asks: a push and a dispatch keep the leg's universal-jar path, which runs on
every one of them, and main-selection.py reads this answer for the pull request's ``coexistence``
output alone. Every doubt answers true, which only runs the leg: an empty diff (more likely a
mistake than a no-op), a diff that cannot be computed, and any error in this script. The reasons go
to stderr, so the CI log says why the leg ran or did not.
"""

from __future__ import annotations

import argparse
import importlib.util
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
# The three change sets whose classes this leg's game runs: every loader compiles core, the API
# decides what the host generates, and this loader's own code is the adapter the installed game
# loads. The launch itself is installed-needed.py's, which only an installed game runs.
CORE = "core/"
MOD_API = "mod_api.json"
LOADER = "loaders/1.20.6-forge/"


def sibling(name: str):
    """One of the scripts beside this one, so every script reads a diff and a tree the same way."""
    spec = importlib.util.spec_from_file_location(name.replace("-", "_"), HERE / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def named(paths: list[str]) -> str:
    """The first few paths and how many more, so one log line stays readable on a wide diff."""
    listed = ", ".join(paths[:3])
    return listed if len(paths) <= 3 else f"{listed} and {len(paths) - 3} more"


def selects(paths: list[str]) -> tuple[bool, list[str]]:
    """Whether these changed paths reach the leg, and one line per reason for the CI log."""
    if not paths:
        return True, [
            "the diff is empty, which is more likely a mistake than a no-op, so the leg runs"
        ]
    core = [path for path in paths if path.startswith(CORE)]
    api = [path for path in paths if path == MOD_API]
    loader = [path for path in paths if path.startswith(LOADER)]
    launch = sibling("installed-needed").changed_launch(paths)
    lines = []
    if core:
        lines.append(
            f"the diff changes core's code ({named(core)}), which every loader compiles and the"
            " installed game runs, so the leg runs"
        )
    if api:
        lines.append(
            f"the diff changes {MOD_API}, which decides what grug code calls and what the host"
            " generates, so the leg runs"
        )
    if loader:
        lines.append(
            f"the diff changes 1.20.6-forge's own code ({named(loader)}), which is the adapter the"
            " installed game loads, so the leg runs"
        )
    if launch:
        lines.append(
            f"the diff changes the installed launch ({named(launch)}), which only an installed game"
            " runs, so the leg runs"
        )
    if not lines:
        lines.append(
            "no changed path reaches the installed 1.20.6-forge game (core/, mod_api.json,"
            " loaders/1.20.6-forge/ or the installed launch), so the leg is skipped"
        )
    return bool(core or api or loader or launch), lines


def needed(repo: Path, base: str, head: str) -> tuple[bool, list[str]]:
    """Whether the leg runs for this diff, and one line per reason for the CI log."""
    paths = sibling("affected-mods").changed_paths(repo, base, head)
    return selects(paths)


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=(__doc__ or "").split("\n\n")[0])
    parser.add_argument("base", help="the commit the pull request is compared with")
    parser.add_argument("head", help="the commit that is built")
    parser.add_argument("--repo", default=".", help="the git repository (default: the current one)")
    args = parser.parse_args(argv)
    repo = Path(args.repo)
    try:
        chosen, lines = needed(repo, args.base, args.head)
    except Exception as e:  # noqa: BLE001 - whatever went wrong, the leg runs
        chosen, lines = True, [f"{type(e).__name__}: {e}, so the leg runs"]
    for line in lines:
        print(f"coexistence-needed: {line}", file=sys.stderr)
    print(
        f"coexistence-needed: {'running' if chosen else 'skipping'} the installed-beside-JEI leg",
        file=sys.stderr,
    )
    print("true" if chosen else "false")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
