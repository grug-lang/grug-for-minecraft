#!/usr/bin/env python3
"""Print whether a pull request's captures need the installed jobs, ``true`` or ``false``.

    installed-needed.py <base> <head> [--repo <dir>] [--loaders]

A pull request used to run no installed job, and an accept dispatch skips them too (#2090), so a
golden could merge into `main` without an installed launch ever drawing its frame. The development
loader legs and the installed legs take the same capture through different launchers, and one can
differ by a few pixels while the other matches every reference, which reddens every later run of
`main` on that capture (#2114, #2088). So a pull request that adds, replaces or removes a golden runs
the installed jobs of the loaders that golden's mod supports, and one that changes no golden runs
none.

The golden is ``mods/<mod>/screenshots/**/*.png``, in either the base or the head tree: a removed
capture still changes what that loader's game compares, and a capture's own directory holds one PNG
per loader that runs its test. A ``.png`` anywhere else is no golden (a mod's icon or another image
no installed leg compares), and the script says so in the log rather than treating every image change
as one. A path that changes but names no PNG under a mod's ``screenshots/`` tree changes no capture:
a `.grug` file, `core/` and a paragraph all answer ``false``.

The loaders are the mod's own support set: its about.json ``loaders`` list, absent meaning every
loader, read by affected-loaders.py so a mod's support set cannot disagree with the loaders its tests
run on. They are narrowed to the loaders a capture exists on in either tree, since only a loader with
a PNG has a frame to compare.

Only a pull request asks this question: a push to `main`, the schedule and a dispatch run the
installed jobs as they always have, and main-selection.py consults this script to narrow the pull
request's installed matrix only. Every doubt answers true, which only runs the jobs: an empty diff
(more likely a mistake than a no-op), a diff that cannot be computed (an unreachable base, a failing
git), and any error in this script. The reasons go to stderr, so the CI log says why the installed
jobs ran or did not.
"""

from __future__ import annotations

import argparse
import importlib.util
import json
import sys
from pathlib import Path, PurePosixPath

HERE = Path(__file__).resolve().parent
MODS = "mods"
# The tree whose PNGs are the goldens no installed leg compares from anywhere else.
SCREENSHOTS = "screenshots"
PNG = ".png"


def sibling(name: str):
    """One of the scripts beside this one, so every script reads a diff and a tree the same way."""
    spec = importlib.util.spec_from_file_location(name.replace("-", "_"), HERE / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def known_loaders(repo: Path, head: str) -> list[str]:
    """The loaders at the head tree, or the checkout's own directories when git cannot read it."""
    added = sibling("added-loaders")
    try:
        return sorted(added.tree_loaders(repo, head))
    except Exception:  # noqa: BLE001 - the checkout's directories still name every loader
        return sorted(added.loader_dirs(repo))


def capture_loaders(repo: Path, ref: str, mod: str, known: set[str]) -> set[str]:
    """The loaders a mod has a golden for at ``ref``: each PNG's name is the loader that drew it."""
    found = set()
    for path, _ in sibling("affected-mods").tree_files(repo, ref).get(mod, []):
        parts = PurePosixPath(path).parts
        if len(parts) < 2 or parts[0] != SCREENSHOTS:
            continue
        if parts[-1].lower().endswith(PNG):
            found.add(PurePosixPath(parts[-1]).stem)
    return found & known


def changed_captures(paths: list[str]) -> tuple[set[str], list[str]]:
    """The mods whose golden tree the diff changes, and the line naming each other image."""
    mods: set[str] = set()
    lines: list[str] = []
    for path in paths:
        parts = PurePosixPath(path).parts
        if len(parts) >= 3 and parts[0] == MODS and parts[2] == SCREENSHOTS:
            if parts[-1].lower().endswith(PNG):
                mods.add(parts[1])
                continue
        if path.lower().endswith(PNG):
            lines.append(
                f"refusing {path} as a golden: it is a .png outside a mod's screenshots/ tree, so"
                " no installed job compares it"
            )
    return mods, lines


def needed(repo: Path, base: str, head: str) -> tuple[list[str], list[str]]:
    """The loaders whose installed jobs run, and one line per reason for the CI log."""
    paths = sibling("affected-mods").changed_paths(repo, base, head)
    if not paths:
        return known_loaders(repo, head), [
            "the diff is empty, which is more likely a mistake than a no-op, so every installed job"
            " runs"
        ]
    mods, lines = changed_captures(paths)
    if not mods:
        return [], lines + [
            "no changed path is a golden under a mod's screenshots/ tree, so no installed job runs"
        ]

    loaders = known_loaders(repo, head)
    known = set(loaders)
    # affected-loaders.py reads the same declarations for the loader axis, so a mod's support set
    # cannot disagree with the loaders its own tests run on.
    declarations, untrusted = sibling("affected-loaders").mod_loaders(repo, head, mods, known)
    chosen: set[str] = set()
    for mod in sorted(mods):
        if mod in untrusted:
            lines.append(
                f"{mod} declares {', '.join(untrusted[mod])}, which is no loaders/ directory, so it"
                " is treated as declared on every loader"
            )
        declared = declarations.get(mod)
        declared = known if declared is None else declared
        captures = capture_loaders(repo, base, mod, known) | capture_loaders(repo, head, mod, known)
        if not captures:
            lines.append(
                f"{mod} changes a golden, but it has no capture on any loader, so no installed job"
                " compares it"
            )
            continue
        run = declared & captures
        if not run:
            lines.append(
                f"{mod} changes a golden with captures on {', '.join(sorted(captures))}, but it"
                " declares none of those loaders, so no installed job compares it"
            )
            continue
        chosen.update(run)
        lines.append(
            f"{mod} changes a golden, which can move the capture on {', '.join(sorted(run))}, so"
            " its installed jobs run"
        )
    return sorted(chosen), lines


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=(__doc__ or "").split("\n\n")[0])
    parser.add_argument("base", help="the commit the pull request is compared with")
    parser.add_argument("head", help="the commit that is built")
    parser.add_argument("--repo", default=".", help="the git repository (default: the current one)")
    parser.add_argument(
        "--loaders", action="store_true", help="print the JSON list of loaders instead"
    )
    args = parser.parse_args(argv)
    repo = Path(args.repo)
    try:
        chosen, lines = needed(repo, args.base, args.head)
    except Exception as e:  # noqa: BLE001 - whatever went wrong, the installed jobs run
        try:
            chosen = known_loaders(repo, args.head)
        except Exception:  # noqa: BLE001 - no loader can be named, so no job can run either
            chosen = []
        lines = [
            f"{type(e).__name__}: {e}, so every installed job runs"
            if chosen
            else f"{type(e).__name__}: {e}, and no loader can be named, so no installed job runs"
        ]
    for line in lines:
        print(f"installed-needed: {line}", file=sys.stderr)
    verdict = (
        "running the installed jobs of " + ", ".join(chosen)
        if chosen
        else "skipping the installed jobs"
    )
    print(f"installed-needed: {verdict}", file=sys.stderr)
    print(json.dumps(chosen) if args.loaders else ("true" if chosen else "false"))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
