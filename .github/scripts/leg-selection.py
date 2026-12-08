#!/usr/bin/env python3
"""Choose what a leg whose own test filter meets a mods selection runs (#3059).

    leg-selection.py <loader> [--mods <csv>] [--tests <csv>] [--mods-dir <dir>]
                               [--loaders-dir <dir>]

prints one of three outcomes on stdout and the reason on stderr:

    own-test       the leg keeps its own GRUG_CI_TESTS, because the selection names that test's mod
    mods-filter    the leg drops its own filter and runs the selection's tests instead
    skip           no selected mod declares this loader, so the leg runs no test

A leg whose adapter answers only a few calls sets ``GRUG_CI_TESTS`` to one test while a dispatch
sets ``GRUG_CI_MODS`` to the mod it is proving, and the runner intersects the two filters. A test
path belongs to one mod, so a selection whose mod is not that test's intersects to no test, the
runner prints ``ALL 0 TESTS PASSED``, and the leg rejects a run that selected nothing. This decides
which of the two filters the leg should keep, or whether it has nothing to run at all.

A skip is a boot-only run, not a silent pass: the loader still boots and records the boot segment
the coverage gate counts, and the leg reports that it ran no test. That is the same shape a loader
whose platform cannot run the suite uses, and it keeps the rule that a leg which should have run a
test but selected none still fails (the multiplayer leg's ``ALL [1-9] TESTS PASSED``).

``mods``'s declaration and the loader support rule live in mod-loaders.py, so this cannot disagree
with the rest of the selection. The rule and its tests are pure, so the shell consumes one answer.

The direction, like every selection here, runs more rather than less: an absent mods selection keeps
the leg's own test (the full run that a pull request, a push and a plain dispatch get), and a
declaration that cannot be read runs the mod on every loader.
"""

from __future__ import annotations

import argparse
import importlib.util
import sys
from pathlib import Path
from typing import NamedTuple, Sequence

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent

OWN_TEST = "own-test"
MODS_FILTER = "mods-filter"
SKIP = "skip"


def sibling(name: str):
    """One of the scripts beside this one, so the loader rule has a single implementation."""
    spec = importlib.util.spec_from_file_location(name.replace("-", "_"), HERE / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


mod_loaders = sibling("mod-loaders")


class Decision(NamedTuple):
    """One of the outcomes above and the line the leg's log says about it."""

    outcome: str
    reason: str


def declares(loaders: set | None, loader: str) -> bool:
    """Whether a mod's declaration includes this loader, where None means every loader."""
    return loaders is None or loader in loaders


def refusal(mod: str, loaders: set, loader: str) -> str:
    """Why one selected mod runs no test on this loader, in mod-loaders.py's own words."""
    return f"{mod} declares {', '.join(sorted(loaders))}, not {loader}"


def choose(
    mods: Sequence[str],
    leg_tests: Sequence[str],
    loader: str,
    declared: dict[str, set | None],
) -> Decision:
    """The filter this leg keeps, from the selection, its own tests and the declarations.

    ``mods`` is the dispatch's selection in the order it was given, ``leg_tests`` the leg's own
    GRUG_CI_TESTS, and ``declared`` each selected mod's loaders set, None for every loader. An empty
    ``mods`` is the full run and keeps the leg's own test unchanged.
    """
    if not mods:
        return Decision(OWN_TEST, "no mods selection, so the leg runs its own test")

    supported = [mod for mod in mods if declares(declared.get(mod), loader)]
    if not supported:
        detail = "; ".join(refusal(mod, declared[mod], loader) for mod in mods)
        return Decision(
            SKIP,
            f"none of the selected mods declares {loader}, so its tests do not run on it: {detail}",
        )

    leg_mods = sorted({test.split("/", 1)[0] for test in leg_tests if test.strip()})
    if not leg_mods:
        return Decision(
            MODS_FILTER,
            f"{', '.join(supported)} declares {loader} and the leg sets no test filter, so the"
            " selection's tests run",
        )
    if set(leg_mods) <= set(supported):
        return Decision(
            OWN_TEST,
            f"the leg's own test is of {', '.join(leg_mods)}, which the selection names and which"
            f" declares {loader}, so it runs",
        )
    return Decision(
        MODS_FILTER,
        f"the selection names no test of the leg's own {', '.join(leg_mods)}, so the tests of"
        f" {', '.join(supported)} run instead on {loader}",
    )


def split(value: str) -> list[str]:
    """The comma separated names, trimmed, without empty entries and without a repeated name."""
    names = []
    for name in value.split(","):
        name = name.strip()
        if name and name not in names:
            names.append(name)
    return names


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=(__doc__ or "").split("\n\n")[0])
    parser.add_argument("loader", help="the loader directory the leg is for")
    parser.add_argument("--mods", default="", help="the dispatch's mods selection")
    parser.add_argument("--tests", default="", help="the leg's own test filter")
    parser.add_argument(
        "--mods-dir",
        type=Path,
        default=Path("mods"),
        help="the directory the mods are in (default: mods)",
    )
    parser.add_argument(
        "--loaders-dir",
        type=Path,
        default=ROOT / "loaders",
        help="the repository's loaders/ directory (default: the one in this script's repository)",
    )
    args = parser.parse_args(argv)

    mods = split(args.mods)
    declared = {}
    for mod in mods:
        declared[mod], line = mod_loaders.declaration(args.mods_dir, args.loaders_dir, mod)
        if line is not None:
            print(f"==> leg-selection: {line}", file=sys.stderr)

    decision = choose(mods, split(args.tests), args.loader, declared)
    print(f"==> leg-selection: {decision.reason}", file=sys.stderr)
    sys.stdout.write(f"{decision.outcome}\n")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
