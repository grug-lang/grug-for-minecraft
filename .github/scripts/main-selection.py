#!/usr/bin/env python3
"""Choose what a run of build.yml selects: the mods each loader job runs, and which jobs run (#909).

    main-selection.py <event> <base> [--repo <dir>] [--coverage-only] [--no-carry-over]
                      [--everything]

prints the discover job's outputs, one ``key=value`` line each, ready for ``$GITHUB_OUTPUT``:

    build=[{"dir": "1.2.5-forge", "mods": "coverage"}, ...]
    installed=[{"dir": "1.2.5-forge", "mods": "buildcraft,coverage"}]
    mods=buildcraft,coverage
    smoke=false
    reference=false
    coexistence=true
    tier=code

``build`` is the matrix of the development loader jobs, ``installed`` the matrix of the jobs that run
the suite again in a player's install, and ``mods`` the selection those jobs run, empty for "every
mod". ``coexistence`` says whether a pull request's diff reaches the installed 1.20.6-forge game the
installed-beside-JEI leg runs (#2403), which coexistence-needed.py answers. ``smoke`` and
``reference`` say whether those two jobs can see anything the diff changed, and
``tier`` says which of the four answers below the diff got: ``code`` runs the jobs the two axes
select, the three narrower tiers select no coverage, dedicated, layer or reference job, and
``version`` also keeps the one loader job whose build reads the repository version. The reasons
go to stderr, so the discover job's log says why the run got the selection it did.

A pull request's ``installed`` matrix is narrower than its ``build`` one: it holds the loaders whose
installed jobs installed-needed.py says a changed golden can reach (#2118), and no loader when the
diff changes neither a golden nor the installed launch, because a game installed the way a player's
launcher installs one is only worth a runner when it draws a frame the diff can move or runs the
launch the diff changes.

``coexistence`` is asked of the ``code`` tier alone, and false on every other answer, and a push and
a dispatch do not ask it: the leg it names runs on those events through the universal jar whatever
the diff reaches, so only a pull request reads it. ``core/``, ``mod_api.json``,
``loaders/1.20.6-forge/`` and the installed launch answer true, because that leg is the only run with
another mod beside grug and a change there is green on every development and plain installed leg
until it reddens this one (#2397, #2406). Every other path answers false, and an empty or unreadable
diff, or a pull request with no base commit, answers true: the direction that runs the leg, since a
doubt must never leave it skipped.

Three rules, from #707's design (#909):

1. The mod axis is affected-mods.py's answer, the same one a pull request gets (#310, #628): the
   mods the diff touches, plus everything that names them, plus ``coverage``. A diff that leaves
   mods/ runs every mod.
2. The loader axis is affected-loaders.py's answer (#637): the loaders the diff reaches plus one
   representative per loader family, or the loaders a selected mod declares (#910). A change under
   ``.github/workflows/`` or ``.github/actions/`` runs every loader once instead, because no
   representative covers a job condition or an action: a broken one only shows on the jobs it edits.
3. A workflow_dispatch and the weekly schedule (#909's third rule) select nothing away: every loader
   runs every mod, which is the full pass #310 asks for and the run no selection can shrink.

A diff that changes nothing a test can measure runs at most the one build whose configuration reads
the changed value, and no dedicated leg, layer job or coverage gate (#1815), because such a diff
costs job slots that the real work waits behind, and none of them can say anything about it. The gate
is the safety net that notices a class nobody covers, so the predicate is exact and every doubt runs
more: only a path that is the CI's own machinery, prose, an editor's configuration or the
repository's own version is outside it, and one path that is not makes the run the full answer. There
are three narrower answers, because a script can break the pipeline, a paragraph cannot, and a
release's version bump cannot change an outcome:

- ``scripts``: every changed path is under ``.github/scripts/``, ``.github/workflows/``,
  ``.github/actions/`` or ``.github/smoketest/``, or is ``.pre-commit-config.yaml``. The run is
  ``discover``, ``pre-commit``, ``core`` and one loader job, the representative of the newest
  mechanism, running ``mods/coverage``'s tests: they prove the pipeline still runs, and no coverage,
  dedicated, layer or reference job can see anything they changed.
- ``docs``: every changed path is prose or an editor's configuration (the ``DOCS_*`` sets below), so
  only ``discover``, ``pre-commit`` and the fixed ``pr gate`` job run.
- ``version``: the only changed file is the root ``gradle.properties`` and its only changed line is
  ``mod_version=<major>.<minor>.<patch>``, which is a release's own bump (#2264, #2266) and changes
  no class any test measures. Core's ``gradle/grug-core.gradle`` reads it for the core jar's version,
  the 1.20.6-forge build stamps it into ``META-INF/mods.toml``, and 1.2.5-forge generates a string
  constant from it for ModLoader's ``getVersion``, whose digits this shape already fixes, so no test
  can fail on it. The two release workflows compare it with a tag on their own events, and the
  universal jar's check reads the nested versions the layers were stamped with. So that build and
  core's tests run the gate's own mod, while the nested versions are left to the release's full
  dispatch, which assembles a layer for every loader. Every other ``gradle.properties`` change, one
  under ``loaders/`` and a diff that also touches anything else keeps the answer it had.
- ``code``: everything else, which keeps the whole answer above, including a diff that mixes a
  workflow with one ``.grug`` file, because that file is code.

The scripts and docs tiers narrow a pull request only. A push to main runs every loader's job because
main is the run that has to count every loader (#909), and its prose-alone narrowing is no-tests.py's
(#822); a dispatch and the schedule are the full runs. The version tier narrows a push too, because
the release's version bump is a one-line merge whose push run would otherwise be that same full
matrix, while the release dispatch still assembles and checks the universal jar. A skipped
``coverage`` job leaves ``pr gate`` green, which already counts a skipped need as satisfied and still
fails a red one.

A run that compares a head tree with a base commit (a push to main and a pull request) asks the
first two; an empty base, a base it cannot read, an empty diff and any error in this script answer
with everything, the direction that runs more, and a pull request among those answers also selects
the coexistence leg, since only an installed job would run it otherwise. The full run's loader list
comes from the head tree or, if git cannot read that, from the checkout's own ``loaders/``. A tree
that names no loader at all fails the step rather than print an empty matrix, which would skip every
job and report a green run that tested nothing.

What a selected loader runs is the mod axis, and what a loader the axes leave out runs is only
``mods/coverage``: combine-coverage.py builds each loader's report from that loader's own exec data
and classes, and the gate is 100%, so a loader job narrowed to the coverage mod is what keeps every
loader's adapter counted (#909). Its cost is flat in the number of mods rather than growing with the
catalogue: #707 measured 95 to 149 s a job, and this branch's own dispatch measured 77 to 148 s,
against a suite that gains about 16 s per port per loader. A pull request narrows its matrix to the
selected loaders and nothing else (#637: the 20 job cap), and a push runs every loader's job, because
main is the run that has to count every loader; the installed suite is the suite again, so it runs on
the selected loaders with the same mods.

A pull request that carries over no coverage test is the exception. No map then stands in for a
loader the axes leave out, so each loader has to measure its own core coverage: the development
matrix is the full one, with the loaders the axes left out on ``mods/coverage``'s tests alone
(#2313). That is the common race, a base commit whose run has not uploaded a map yet (#786), and
also a selector that can carry none of the tests over (a ``core/`` or ``mod_api.json`` change, a
block or item file added, coverage's own non-test files): the map then counts no carried test, so it
stands in for nothing. The workflow passes ``--no-carry-over`` when its lookup carried nothing over,
and the normal case, a base whose map covers the tests that would run, keeps the narrowed matrix. A
push, a dispatch and the schedule answer the same whether or not the flag is set, since they never
narrow the loader axis.

The smoke games and the reference job are asked separately, because they observe other things: the
smoke games boot the universal jar on games grug has no layer for, which no file inside a mod can
reach, and reference-needed.py answers for the reference job's own harness and runtime.
"""

from __future__ import annotations

import argparse
import importlib.util
import json
import re
import sys
from functools import lru_cache
from pathlib import Path, PurePosixPath

HERE = Path(__file__).resolve().parent
MODS = "mods"
# A change to the CI's own machinery. A job condition, a matrix or an action decides every job, and no
# family's representative is the one that runs it, so such a diff runs every loader once.
PIPELINE = (".github/workflows/", ".github/actions/")
# The CI's own code and machinery: a change to one of these can break the pipeline itself, and no
# loader compiles it, so the scripts tier runs the jobs that prove the pipeline still runs (#1815).
SCRIPTS = (".github/actions/", ".github/scripts/", ".github/smoketest/", ".github/workflows/")
SCRIPTS_FILES = (".pre-commit-config.yaml",)
# A changed path that is prose or an editor's configuration: no class, no mod, no golden and no gate
# reads one, so the docs tier runs discover and pre-commit alone (#1815). A mod's own files are never
# in it, since its text files are what its tests read.
DOCS_DIRS = (".github/ISSUE_TEMPLATE/",)
DOCS_FILES = (".editorconfig", ".gitattributes", ".gitignore", "LICENSE", "ruff.toml")
DOCS_NAMES = ("CODEOWNERS", "README")
DOCS_SUFFIXES = (".md",)
# The events that build a head tree from a base commit, and so can narrow what they run. Every other
# event a dispatch or the schedule can deliver is the full run.
DIFFED = ("push", "pull_request")
# A release's own commit raises the repository version and changes nothing else (#2264, #2266).
ROOT_PROPERTIES = "gradle.properties"
# The one loader whose build stamps the repository version into a resource, through its
# `version = mod_version` and the processResources expansion of META-INF/mods.toml.
VERSION_LOADER = "1.20.6-forge"
# The one line such a bump may change, with the value the release workflows require of it.
VERSION_LINE = re.compile(r"mod_version=[0-9]+\.[0-9]+\.[0-9]+")


@lru_cache(maxsize=None)
def sibling(name: str):
    """One of the scripts beside this one, so every script reads a diff and a tree the same way."""
    spec = importlib.util.spec_from_file_location(name.replace("-", "_"), HERE / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def every_mod_outputs(loaders: list[str]) -> dict:
    """The outputs of a run that selects nothing away: every loader with every mod."""
    return {
        "build": [{"dir": loader, "mods": ""} for loader in loaders],
        "installed": [{"dir": loader, "mods": ""} for loader in loaders],
        "mods": "",
        "smoke": "true",
        "reference": "true",
        "coexistence": "false",
        "tier": "code",
    }


def everything(repo: Path, reason: str) -> tuple[dict, list[str]]:
    """The full run's outputs and the line that says why this run is one.

    The loaders come from the head tree, and a tree this cannot read comes from the checkout's own
    ``loaders/``, since a git that fails does not remove the directories the run builds. A repository
    with neither cannot name a loader at all, and ``main`` then fails the step: printing an empty
    matrix would make the run green with nothing in it, which is the one answer this script must
    never give.
    """
    added = sibling("added-loaders")
    try:
        loaders = sorted(added.tree_loaders(repo, "HEAD"))
    except Exception as e:  # noqa: BLE001 - the working tree is still the tree this run builds
        loaders = added.loader_dirs(repo)
        reason += f"; the head tree cannot be read ({e!r}), so the checkout's loaders/ decides"
    return every_mod_outputs(loaders), [reason]


def unresolved(repo: Path, event: str, reason: str) -> tuple[dict, list[str]]:
    """A run whose base or diff cannot be read, with the coexistence leg on for a pull request.

    Everything runs here, so a pull request's installed matrix is non-empty and arm A runs the leg
    today; but that matrix is what an installed job needs, and answering false would leave the leg
    skipped with ``pr gate`` green if a later change emptied the matrix or bypassed arm A. The
    documented direction for every doubt is to run the leg, so a pull request answers true. A push
    and a dispatch keep false: the universal arm is how the leg runs on those events.
    """
    outputs, lines = everything(repo, reason)
    if event == "pull_request":
        outputs["coexistence"] = "true"
    return outputs, lines


def inside_a_mod(path: str) -> bool:
    """Whether a path belongs to a mod, which is the only place a smoke game cannot see it."""
    return len(PurePosixPath(path).parts) >= 3 and PurePosixPath(path).parts[0] == MODS


def mod_axis(repo: Path, base: str) -> tuple[list[str] | None, list[str]]:
    """affected-mods.py's answer, where None means every mod, and one line per reason."""
    affected = sibling("affected-mods")
    try:
        selection = affected.affected_mods(repo, base, "HEAD")
    except affected.SelectEverything as e:
        return None, [f"every mod's tests run: {e}"]
    except Exception as e:  # noqa: BLE001 - a selection that cannot be computed runs every mod
        return None, [f"every mod's tests run: the selection cannot be computed ({e!r})"]
    if selection is None:
        return None, ["every mod's tests run: the diff reaches every mod's tests"]
    return selection, [f"the tests of {', '.join(selection)} run"]


def loader_axis(repo: Path, base: str, loaders: list[str]) -> tuple[list[str], list[str]]:
    """affected-loaders.py's answer for the loaders that run the selection, and its reasons."""
    try:
        selected, lines = sibling("affected-loaders").select(repo, base, "HEAD")
    except Exception as e:  # noqa: BLE001 - a selection that cannot be computed runs every loader
        return loaders, [f"every loader runs: the selection cannot be computed ({e!r})"]
    selected = sorted(set(selected) & set(loaders))
    if not selected:
        # No loader could be named, which an empty matrix would turn into no job at all.
        return loaders, [*lines, "no loader could be selected, so every loader runs the selection"]
    return selected, lines


def coverage_mod(repo: Path) -> bool:
    """Whether the head tree holds the mod every run has to run, which a narrowed loader runs alone."""
    affected = sibling("affected-mods")
    try:
        return affected.ALWAYS in affected.tree_files(repo, "HEAD")
    except Exception:  # noqa: BLE001 - a tree this cannot read leaves no mod to narrow to
        return False


def coexistence_axis(event: str, paths: list[str]) -> tuple[bool, list[str]]:
    """coexistence-needed.py's answer for this diff, and its reasons.

    The installed-beside-JEI leg runs on a push and a dispatch through the universal jar whatever the
    diff reaches, so only a pull request asks (#2403), and only the ``code`` tier: every narrower
    answer has no class for that leg to see. A selection that cannot be computed runs the leg.
    """
    if event != "pull_request" or not paths:
        return False, []
    try:
        return sibling("coexistence-needed").selects(paths)
    except Exception as e:  # noqa: BLE001 - a selection that cannot be computed runs the leg
        return True, [f"the coexistence leg's selection cannot be computed ({e!r}), so it runs"]


def docs_path(path: str) -> bool:
    """Whether a changed path is prose or an editor's configuration, which no class or gate reads."""
    parts = PurePosixPath(path).parts
    if not parts or parts[0] == MODS:
        return False
    if any(path.startswith(directory) for directory in DOCS_DIRS):
        return True
    if path in DOCS_FILES:
        return True
    name = parts[-1]
    return name in DOCS_NAMES or PurePosixPath(name).suffix in DOCS_SUFFIXES


def scripts_path(path: str) -> bool:
    """Whether a changed path is the CI's own machinery, which can break the pipeline but no class."""
    return path in SCRIPTS_FILES or any(path.startswith(prefix) for prefix in SCRIPTS)


def diff_tier(paths: list[str]) -> tuple[str, str]:
    """Which answer a readable, non-empty diff gets (``code``, ``scripts`` or ``docs``), and why."""
    if not paths:
        return "code", ""
    machinery = [path for path in paths if scripts_path(path)]
    if all(docs_path(path) for path in paths if not scripts_path(path)):
        # A diff that mixes prose with the CI's own machinery is the scripts tier, which runs more:
        # the pre-commit and core jobs are what prove the pipeline after such a change.
        if machinery:
            return "scripts", (
                f"all {len(paths)} changed paths are the CI's own machinery, prose or an editor's"
                " configuration, which no loader compiles, so the run is the scripts tier"
            )
        return "docs", (
            f"all {len(paths)} changed paths are prose or an editor's configuration, which no loader"
            " compiles, no mod ships and the gate never counts, so the run is the docs tier"
        )
    return "code", ""


def version_only(repo: Path, base: str, paths: list[str], loaders: list[str]) -> str | None:
    """Why this diff is the repository version's bump alone, or None when anything else changed.

    The rule is exact so that a change beside the version keeps the answer it had: one changed path,
    the root ``gradle.properties``, and one changed line, ``mod_version=<major>.<minor>.<patch>``.
    The loader job that reads the value has to exist in the head tree, and a file this cannot read
    is no narrowing at all.
    """
    if paths != [ROOT_PROPERTIES] or VERSION_LOADER not in loaders:
        return None
    git = sibling("affected-mods").git
    try:
        before = git(repo, "show", f"{base}:{ROOT_PROPERTIES}").decode("utf-8", "replace")
        after = git(repo, "show", f"HEAD:{ROOT_PROPERTIES}").decode("utf-8", "replace")
    except Exception:  # noqa: BLE001 - a file this cannot read keeps today's selection
        return None
    old, new = before.splitlines(), after.splitlines()
    if len(old) != len(new):
        return None
    changed = [(was, now) for was, now in zip(old, new) if was != now]
    if len(changed) != 1:
        return None
    was, now = changed[0]
    if not was.startswith("mod_version=") or VERSION_LINE.fullmatch(now) is None:
        return None
    return (
        f"the only changed line is {now} in the root {ROOT_PROPERTIES}, which changes no class a"
        " test measures, so the run is the version tier"
    )


def version_tier(reason: str) -> tuple[dict, list[str]]:
    """The outputs of a diff that only raises the repository version, and the lines saying why.

    The readers a job here can measure are core's configuration of ``gradle/grug-core.gradle`` and
    the 1.20.6-forge build's stamp into ``META-INF/mods.toml``, so those two jobs run the gate's own
    mod. The 1.2.5-forge build also turns the value into a generated constant, whose digits this shape
    already fixes, and the universal jar's check reads the nested versions that cannot be seen without
    a layer for every loader, so the log names those rather than spending that matrix here (#2266).
    """
    mods = sibling("affected-mods").ALWAYS
    lines = [
        reason,
        "no core class changed, so no coverage can move: the coverage, dedicated and layer jobs are"
        f" skipped, and {VERSION_LOADER}'s build alone runs {mods}'s tests",
        "core's tests configure gradle/grug-core.gradle, which reads mod_version for the core jar's"
        " version, and 1.20.6-forge's build stamps it into META-INF/mods.toml, so those two jobs"
        " prove the readers a test can measure",
        "1.2.5-forge generates a GrugVersion constant from the value for ModLoader's getVersion,"
        " which this shape already fixes and no test asserts, so its job is left to the next full"
        " run",
        "the nested versions universal_jar.py check reads need a layer for every loader, so only the"
        " release's full dispatch proves them; release.yml and weekly-release.yml read the value"
        " from git on their own events, and a value that is not <major>.<minor>.<patch> keeps the"
        " full selection",
        "the smoke games boot the universal jar, which this run does not assemble, so they are"
        " skipped with it",
    ]
    return {
        "build": [{"dir": VERSION_LOADER, "mods": mods}],
        "installed": [],
        "mods": mods,
        "smoke": "false",
        "reference": "false",
        "coexistence": "false",
        "tier": "version",
    }, lines


def newest_loader(repo: Path, loaders: list[str]) -> str:
    """The representative of the newest mechanism, the loader job the scripts tier runs."""
    affected = sibling("affected-loaders")
    semver = sibling("universal_jar").compare_semver
    current = set(loaders)
    # The same shares affected-loaders.py's own representative choice uses: a loader that shares
    # code with another ranks below one that does not, at the same Minecraft. A shared directory
    # reaches every loader whose build compiles it, so the directory is inverted first.
    compiling: dict[str, set[str]] = {}
    for loader, dirs in affected.shared_dirs(repo, "HEAD").items():
        if loader in current:
            for directory in dirs:
                compiling.setdefault(directory, set()).add(loader)
    shares: dict[str, set[str]] = {loader: set() for loader in loaders}
    for users in compiling.values():
        for loader in users:
            shares[loader].update(users - {loader})
    games = affected.game_of(loaders)
    best = ""
    newest = ""
    # representatives() answers one loader per mechanism, so the newest game among them names the
    # mechanism whose representative is the job that proves the pipeline: Forge on 1.20.6 today.
    for loader in sorted(affected.representatives(loaders, shares=shares).values()):
        game = games.get(loader)
        minecraft = game.minecraft if game is not None else "0"
        if not best or semver(minecraft, newest) > 0:
            best, newest = loader, minecraft
    return best


def no_class(repo: Path, tier: str, reason: str, base: str = "") -> tuple[dict, list[str]]:
    """The outputs of a pull request whose diff cannot change a class, and the lines saying why."""
    loaders = sorted(sibling("added-loaders").tree_loaders(repo, "HEAD"))
    mods = ""
    build = []
    installed = []
    installed_lines = []
    if tier == "scripts":
        # One representative loader job proves the pipeline still runs. The gate's own mod is the
        # cheapest suite and no gate reads it, because the coverage job is skipped.
        mods = sibling("affected-mods").ALWAYS
        representative = newest_loader(repo, loaders)
        # A tree that names no loader has no job to run: the empty matrix is what the discover step
        # refuses, and its fallback runs everything, which is the failure today's run has too.
        build = [{"dir": representative, "mods": mods}] if representative else []
        # The installed launch is a script the development job never runs, so the scripts tier runs
        # the installed jobs it can break, as installed-needed.py decides (#2118).
        try:
            launch_loaders, installed_lines = sibling("installed-needed").needed(repo, base, "HEAD")
        except Exception as e:  # noqa: BLE001 - a selection that cannot be narrowed runs more
            launch_loaders = loaders
            installed_lines = [f"the installed jobs cannot be narrowed ({e!r}), so every one runs"]
        if launch_loaders:
            installed = [{"dir": loader, "mods": mods} for loader in launch_loaders]
        else:
            installed_lines = []
    lines = [
        reason,
        "no class changed, so no coverage can move: the coverage, dedicated and layer jobs are"
        " skipped",
    ]
    lines.extend(installed_lines)
    if tier == "docs":
        lines.append("the run is the docs tier: only discover, pre-commit and pr gate run")
    elif build:
        lines.append(
            f"the run is the scripts tier: {mods} runs on {build[0]['dir']} alone, with core's"
            " tests, to prove the pipeline still runs"
        )
    else:
        lines.append("the scripts tier names no loader, so the run selects everything")
    return {
        "build": build,
        "installed": installed,
        "mods": mods,
        "smoke": "false",
        "reference": "false",
        "coexistence": "false",
        "tier": tier,
    }, lines


def coverage_only(repo: Path) -> tuple[dict, list[str]]:
    """#831's dispatch input: the development jobs measure the coverage gate and the rest runs whole.

    The gate counts each loader's own adapter lines from that loader's own exec data, so the
    coverage-only shape is what measures the gate with the whole mod set absent, and the dispatch's
    other jobs run as in a full run, which is what makes the measurement about the gate.
    """
    loaders = sorted(sibling("added-loaders").tree_loaders(repo, "HEAD"))
    if not coverage_mod(repo):
        return everything(
            repo,
            "the coverage-only input is set but the head tree holds no"
            f" {sibling('affected-mods').ALWAYS} mod, so every mod runs",
        )
    affected = sibling("affected-mods")
    outputs = every_mod_outputs(loaders)
    outputs["build"] = [{"dir": loader, "mods": affected.ALWAYS} for loader in loaders]
    return outputs, [
        f"the coverage-only input is set, so every development job runs {affected.ALWAYS}'s tests"
        " alone and every other job runs as in a full run"
    ]


def decide(repo: Path, event: str, base: str = "", no_carry_over: bool = False):
    """The outputs of this run, and one line per reason for the discover job's log."""
    loaders = sorted(sibling("added-loaders").tree_loaders(repo, "HEAD"))
    if event not in DIFFED:
        return everything(repo, f"this is a {event} run, which runs every loader with every mod")
    if not base:
        return unresolved(
            repo, event, f"a {event} run with no base commit to compare with runs everything"
        )

    affected = sibling("affected-mods")
    reference = sibling("reference-needed")
    try:
        paths = affected.changed_paths(repo, base, "HEAD")
    except Exception as e:  # noqa: BLE001 - a diff that cannot be read runs everything
        return unresolved(
            repo, event, f"the diff against {base} cannot be read ({e!r}), so everything runs"
        )
    if not paths:
        return unresolved(
            repo, event, "the diff is empty, which is more likely a mistake than a no-op"
        )

    # A release's own version bump reads like no class: the reader it keeps is named in its log. The
    # rule answers on a push too, because the bump's push run is the full matrix it exists to avoid.
    version_reason = version_only(repo, base, paths, loaders)
    if version_reason is not None:
        return version_tier(version_reason)

    # A diff that changes no class runs none of the jobs that could only tell about a class (#1815).
    # A push is not narrowed this way: main is the run that has to count every loader, and its
    # prose-alone narrowing is no-tests.py's (#822).
    if event == "pull_request":
        tier, tier_reason = diff_tier(paths)
        if tier != "code":
            return no_class(repo, tier, tier_reason, base)

    # The installed-beside-JEI leg's trigger (#2403), asked of the code tier alone: every narrower
    # answer has no class that leg's game runs.
    coexistence, coexistence_lines = coexistence_axis(event, paths)

    # Rule 1: the mod axis, which is affected-mods.py's own answer.
    selection, lines = mod_axis(repo, base)
    lines.extend(coexistence_lines)
    selection_text = "" if selection is None else ",".join(selection)

    # Rule 2: the loader axis, which is affected-loaders.py's, plus the CI's own machinery.
    selected, loader_lines = loader_axis(repo, base, loaders)
    lines.extend(loader_lines)
    pipeline = sorted({path for path in paths if path.startswith(PIPELINE)})
    if pipeline:
        selected = loaders
        lines.append(
            f"{', '.join(pipeline[:3])}{' and more' if len(pipeline) > 3 else ''} is the CI's own"
            " machinery, so every loader runs it once: no representative covers a job condition"
        )

    # The mods a loader the axes leave out runs: only the gate's own mod, so its adapter's lines stay
    # in the report the gate reads. A head tree without that mod has nothing to narrow to, so such a
    # loader runs the selection as well, which runs more.
    has_coverage = coverage_mod(repo)
    gate_mods = affected.ALWAYS if has_coverage else selection_text

    chosen = set(selected)
    build = [
        {"dir": loader, "mods": selection_text if loader in chosen else gate_mods}
        for loader in loaders
    ]
    installed = [{"dir": loader, "mods": selection_text} for loader in loaders if loader in chosen]

    if event == "pull_request":
        # A pull request runs only the loaders it selected (#637: the plan allows 120 concurrent jobs
        # shared by the whole organisation), so its matrix is the selection and not every loader.
        # Unless it carries over no coverage test: then no map stands in for a loader the selection
        # leaves out, so every loader's own exec data is the only source of that loader's core
        # coverage and the full matrix above is kept (#2313).
        if no_carry_over and has_coverage:
            lines.append(
                "the run carries over no coverage test, so no map stands in for a loader the"
                " selection leaves out: every loader measures its own core coverage,"
                f" {len(loaders)} development jobs run with the unselected ones on"
                f" {affected.ALWAYS}'s tests alone (#2313)"
            )
        else:
            build = installed
        # Its installed jobs are narrower still: installed-needed.py runs only the ones whose mod
        # has a capture the diff can move (#2118), and none when no capture changes. The loader
        # jobs keep the whole selection, since a `.grug` file can still change a test's result.
        # The installed rows are built from installed-needed's own set and not from that selection,
        # because a launch change runs every installed job even beside a mod change whose loaders
        # the axes leave out (#2118).
        try:
            capture_loaders, installed_lines = sibling("installed-needed").needed(
                repo, base, "HEAD"
            )
        except Exception as e:  # noqa: BLE001 - a selection that cannot be narrowed runs more
            capture_loaders = loaders
            installed_lines = [f"the installed jobs cannot be narrowed ({e!r}), so every one runs"]
        lines.extend(installed_lines)
        kept = set(capture_loaders)
        installed = [
            {"dir": loader, "mods": selection_text} for loader in loaders if loader in kept
        ]

    # The smoke games boot the universal jar on games grug has no layer for, so a mod's own files
    # cannot change what they see. A file directly in mods/ belongs to no mod, so it is not inside
    # one and runs them.
    smoke = any(not inside_a_mod(path) for path in paths)
    lines.append(
        "the smoke games run: the diff holds a path outside every mod"
        if smoke
        else "the smoke games can be skipped: every changed path is inside a mod"
    )

    try:
        needed, reference_reason = sibling("reference-needed").needed(
            repo,
            base,
            "HEAD",
            reference.REFERENCE_MOD,
            reference.REFERENCE_LOADER,
        )
    except Exception as e:  # noqa: BLE001 - whatever went wrong, the reference job runs
        needed, reference_reason = True, f"the answer cannot be computed ({e!r}), so it runs"
    lines.append(f"the reference job {'runs' if needed else 'can be skipped'}: {reference_reason}")

    outputs = {
        "build": build,
        "installed": installed,
        "mods": selection_text,
        "smoke": "true" if smoke else "false",
        "reference": "true" if needed else "false",
        "coexistence": "true" if coexistence else "false",
        "tier": "code",
    }
    return outputs, lines


def print_outputs(outputs: dict) -> None:
    for key, value in outputs.items():
        print(f"{key}={json.dumps(value) if isinstance(value, list) else value}")


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=(__doc__ or "").split("\n\n")[0])
    parser.add_argument("event", nargs="?", default="", help="github.event_name")
    parser.add_argument("base", nargs="?", default="", help="the commit the run started from")
    parser.add_argument("--repo", default=".", help="the git repository (default: the current one)")
    parser.add_argument(
        "--coverage-only",
        action="store_true",
        help="run only the coverage mod's tests in the development jobs, a dispatch's input (#831)",
    )
    parser.add_argument(
        "--no-carry-over",
        action="store_true",
        help=(
            "the run carries over no coverage test, so a pull request keeps every loader in its"
            " development matrix (#2313)"
        ),
    )
    parser.add_argument(
        "--everything",
        action="store_true",
        help="print the full run's outputs without reading a diff, the fallback a failed read uses",
    )
    args = parser.parse_args(argv)

    repo = Path(args.repo)
    try:
        if args.everything:
            outputs, lines = everything(repo, "the run asks for everything")
        elif args.coverage_only:
            outputs, lines = coverage_only(repo)
        else:
            outputs, lines = decide(repo, args.event, args.base, args.no_carry_over)
    except Exception as e:  # noqa: BLE001 - whatever went wrong, every loader runs with every mod
        try:
            outputs, lines = everything(repo, f"{type(e).__name__}: {e}, so everything runs")
        except Exception as missing:  # noqa: BLE001 - no loader can be named, so the step fails
            # An empty build matrix is not "everything": the build job's `build != '[]'` condition
            # would skip it and coverage with it, and the run would go green with no test at all.
            # Failing the step is the only honest answer left, and the workflow's fallback runs the
            # script again before it gives up (#920 review).
            print(
                f"main-selection: {type(e).__name__}: {e}, and {type(missing).__name__}:"
                f" {missing}: no loader can be named from this tree, so this step fails rather than"
                " report a run with nothing in it",
                file=sys.stderr,
            )
            return 1

    for line in lines:
        print(f"main-selection: {line}", file=sys.stderr)
    summary = ", ".join(
        f"{entry['dir']}: {entry['mods'] or 'every mod'}" for entry in outputs["build"]
    )
    print(
        f"main-selection: the {outputs['tier']} tier's development jobs run"
        f" {summary or 'no loader'}",
        file=sys.stderr,
    )
    print_outputs(outputs)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
