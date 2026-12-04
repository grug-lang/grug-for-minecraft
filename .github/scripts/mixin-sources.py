#!/usr/bin/env python3
"""Checks that every mixin a loader's mixin config names has a source file in the tree.

The universal jar job runs the same check on the assembled jar (universal_jar.py), but that job runs
only on a push to main, so a config left naming a mixin whose class was deleted boots the pull
request's loader into a MixinApplyError instead (#2077).
"""

import json
import re
import sys
from pathlib import Path

SIDES = ("mixins", "client", "server")


def configs(repo):
    return sorted(repo.glob("loaders/*/src/main/resources/*.mixins.json")) + sorted(
        repo.glob("shared/*/src/main/resources/*.mixins.json")
    )


def loader_roots(repo, loader):
    """The source roots the build compiles for one loader."""
    root = repo / "loaders" / loader
    roots = [root / "src/main/java"]
    for build in sorted(root.glob("build.gradle*")):
        try:
            text = build.read_text()
        except OSError:
            continue
        for shared in re.findall(r"shared/([^/'\"]+)/src/main/java", text):
            roots.append(repo / "shared" / shared / "src/main/java")
    return roots


def config_modules(repo, config):
    """The modules that compile this config, each with the source roots it compiles.

    A loader config belongs to its own loader, and is checked against that loader's tree and the
    shared trees its build compiles. A sibling loader's class must not satisfy it, because that jar
    never compiles the sibling's source and the game would boot into a MixinApplyError. A shared
    config is compiled into every loader that includes its shared tree, so a class it names has to
    exist for each of those loaders: the shared tree itself, or that loader's own tree. A shared
    config no loader includes is checked against its own tree alone.
    """
    parts = config.relative_to(repo).parts
    if parts[0] == "loaders":
        return [loader_roots(repo, parts[1])]
    shared = repo / "shared" / parts[1] / "src/main/java"
    modules = []
    loaders = repo / "loaders"
    if loaders.is_dir():
        for loader in sorted(loaders.iterdir()):
            if not loader.is_dir():
                continue
            roots = loader_roots(repo, loader.name)
            if shared in roots:
                modules.append(roots)
    return modules or [[shared]]


def problems(repo):
    """Every mixin a config names that no source file of a module compiling it holds."""
    repo = Path(repo)
    found = []
    for config in configs(repo):
        modules = config_modules(repo, config)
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
            if not all(any((root / relative).is_file() for root in roots) for roots in modules):
                found.append(f"{config.relative_to(repo)} names {mixin}, which has no source file")
    return found


def main():
    found = problems(Path(__file__).resolve().parent.parent.parent)
    for problem in found:
        print(problem, file=sys.stderr)
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
