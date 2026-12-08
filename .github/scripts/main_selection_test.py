#!/usr/bin/env python3
"""Tests main-selection.py: what a run of build.yml selects, per event, and each conservative default."""

import contextlib
import importlib.util
import io
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / "main-selection.py"

# affected_mods_test.py already has the throwaway repository the diffs are taken in.
REPO_SPEC = importlib.util.spec_from_file_location(
    "affected_mods_test", HERE / "affected_mods_test.py"
)
repo_module = importlib.util.module_from_spec(REPO_SPEC)
REPO_SPEC.loader.exec_module(repo_module)

# The five loaders that run a suite, each built the way it is, because the family a loader belongs
# to and the code two of them share are read from their own build files rather than listed here.
# 1.7.10-forge is left out because its boot is the only thing a run reaches, so no test selection
# can name it (#2438).
ORNITHE = """plugins { id 'fabric-loom' }
sourceSets {
    main {
        java { srcDir '../../shared/ornithe/src/main/java' }
    }
}
"""
# The root properties a release bumps, and the value it leaves behind, which is the one-line diff
# main-selection.py has to recognise (#2266).
PROPERTIES = """minecraft_version=b1.7.3
mod_version=1.7.0
mod_id=grug
"""
BUMPED = """minecraft_version=b1.7.3
mod_version=1.7.1
mod_id=grug
"""
BASE = {
    "gradle.properties": PROPERTIES,
    "loaders/1.20.6-forge/build.gradle": "plugins { id 'net.minecraftforge.gradle' }\n",
    "loaders/1.20.6-forge/gradle.properties": "minecraft_version=1.20.6\n",
    "loaders/1.20.6-forge/src/main/java/Forge.java": "class Forge {}\n",
    "loaders/1.2.5-forge/build.gradle": "sourceSets { main { java { srcDir generatedSourcesDir } } }\n",
    "loaders/1.2.5-forge/src/main/java/Forge125.java": "class Forge125 {}\n",
    "loaders/a1.1.2_01-ornithe/build.gradle": ORNITHE,
    "loaders/a1.1.2_01-ornithe/src/main/java/Alpha.java": "class Alpha {}\n",
    "loaders/b1.7.3-ornithe/build.gradle": ORNITHE,
    "loaders/b1.7.3-ornithe/src/main/java/Beta.java": "class Beta {}\n",
    "loaders/b1.7.3-stationapi/build.gradle.kts": 'plugins { id("fabric-loom") }\n',
    "loaders/b1.7.3-stationapi/src/main/java/Station.java": "class Station {}\n",
    "shared/ornithe/src/main/java/net/grug/Shared.java": "class Shared {}\n",
    "core/src/Main.java": "class Main {}\n",
    "mod_api.json": "{}",
    # affected-mods.py always selects coverage and refuses to narrow without it.
    "mods/coverage/about.json": '{"name": "coverage"}',
    "mods/coverage/code/frame-Block.grug": "on_tick() {}\n",
    # The mod the reference job runs, whose harness is nothing here.
    "mods/buildcraft/about.json": '{"name": "BuildCraft"}',
    "mods/buildcraft/code/wrench-Item.grug": "on_use() {}\n",
    # A mod named by nothing and naming nothing, which only its own changes reach.
    "mods/examplemod/about.json": '{"name": "Example"}',
    "mods/examplemod/code/foo-Block.grug": "on_tick() {}\n",
    ".github/scripts/run-loader.sh": "# run\n",
    ".github/workflows/build.yml": "name: Build\n",
}
ALL = [
    "1.2.5-forge",
    "1.20.6-forge",
    "a1.1.2_01-ornithe",
    "b1.7.3-ornithe",
    "b1.7.3-stationapi",
]
# One per mechanism a mod loader reads a jar by: the newest Forge, the 1.2.5 Forge, and of the three
# Fabric-family loaders the one no other loader shares code with.
REPRESENTATIVES = ["1.2.5-forge", "1.20.6-forge", "b1.7.3-stationapi"]
# A port that runs only on a loader no family represents, which is the normal shape of one.
PORT = {
    "mods/betaonly/about.json": '{"loaders": ["b1.7.3-ornithe"]}',
    "mods/betaonly/code/thing-Block.grug": "on_tick() {}\n",
}


class SelectionCase(unittest.TestCase):
    """A throwaway repository whose base commit is FIXTURE, and the script's answer for a run."""

    FIXTURE = BASE

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.repo = repo_module.Repo(Path(self.tmp.name))
        self.base = self.repo.commit(self.FIXTURE, "base")

    def select(
        self,
        event: str,
        changes: dict,
        base: str | None = None,
        coverage_only=False,
        no_carry_over=False,
    ):
        """The script's outputs for a run whose head commit holds these changes."""
        self.repo.commit(changes)
        args = [
            sys.executable,
            str(SCRIPT),
            event,
            self.base if base is None else base,
            "--repo",
            str(self.repo.path),
        ]
        if coverage_only:
            args.append("--coverage-only")
        if no_carry_over:
            args.append("--no-carry-over")
        result = subprocess.run(args, capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.reason = result.stderr
        outputs = {}
        for line in result.stdout.splitlines():
            key, _, value = line.partition("=")
            outputs[key] = value
        return outputs

    def reset(self):
        """The next select() has to be taken from the base again, since the history keeps growing."""
        self.repo.git("reset", "-q", "--hard", self.base)

    def every(self, coexistence: str = "false") -> dict:
        """The outputs of a run that selects nothing away."""
        return {
            "build": {loader: "" for loader in ALL},
            "installed": {loader: "" for loader in ALL},
            "mods": "",
            "smoke": "true",
            "reference": "true",
            "coexistence": coexistence,
            "tier": "code",
        }

    def answer(self, outputs: dict) -> dict:
        """The outputs as the loader-to-mods maps the workflow reads out of them."""
        return {
            "build": {entry["dir"]: entry["mods"] for entry in json.loads(outputs["build"])},
            "installed": {
                entry["dir"]: entry["mods"] for entry in json.loads(outputs["installed"])
            },
            "mods": outputs["mods"],
            "smoke": outputs["smoke"],
            "reference": outputs["reference"],
            "coexistence": outputs["coexistence"],
            "tier": outputs["tier"],
        }


class PushTest(SelectionCase):
    """A push to main runs the mods it merged, on the loaders that reach them, and the gate elsewhere."""

    def test_a_mod_only_merge_runs_that_mod_and_coverage_on_the_representatives(self):
        outputs = self.answer(
            self.select("push", {"mods/examplemod/code/foo-Block.grug": "on_tick() { x() }\n"})
        )
        # The representatives run the merged mod's tests, and every other loader still runs
        # coverage's, which is what keeps the coverage gate counting every loader.
        self.assertEqual(
            outputs["build"],
            {
                "1.2.5-forge": "coverage,examplemod",
                "1.20.6-forge": "coverage,examplemod",
                "a1.1.2_01-ornithe": "coverage",
                "b1.7.3-ornithe": "coverage",
                "b1.7.3-stationapi": "coverage,examplemod",
            },
        )
        self.assertEqual(
            outputs["installed"],
            {
                "1.2.5-forge": "coverage,examplemod",
                "1.20.6-forge": "coverage,examplemod",
                "b1.7.3-stationapi": "coverage,examplemod",
            },
        )
        self.assertEqual(outputs["mods"], "coverage,examplemod")
        # A smoke game boots the jar with no layer, so a mod's own files cannot reach it, and the
        # reference harness holds neither this mod's code nor its screenshots.
        self.assertEqual(outputs["smoke"], "false")
        self.assertEqual(outputs["reference"], "false")
        self.assertIn("the tests of coverage, examplemod run", self.reason)

    def test_a_golden_merge_runs_the_changed_mod_on_every_loader(self):
        # A golden is a capture per loader, so the loaders its pull request skipped are exactly the
        # ones that fail the push on it (#1088, #1044). Every loader runs the merged mod's tests, so
        # the coverage gate still sees every loader's data as well.
        outputs = self.answer(
            self.select("push", {"mods/examplemod/screenshots/capture/1.2.5-forge.png": "png\n"})
        )
        self.assertEqual(outputs["build"], {loader: "coverage,examplemod" for loader in ALL})
        self.assertEqual(outputs["installed"], {loader: "coverage,examplemod" for loader in ALL})
        self.assertIn("every loader runs", self.reason)

    def test_an_asset_merge_runs_the_changed_mod_on_every_loader(self):
        outputs = self.answer(
            self.select("push", {"mods/examplemod/assets/grug/lang/en_us.json": "{}\n"})
        )
        self.assertEqual(outputs["build"], {loader: "coverage,examplemod" for loader in ALL})

    def test_a_port_that_declares_a_loader_runs_it_with_the_selection(self):
        outputs = self.answer(self.select("push", PORT))
        self.assertEqual(outputs["mods"], "betaonly,coverage")
        # b1.7.3-ornithe is no family's representative, so without the declaration the port's tests
        # would never run on the loader it says they are for.
        self.assertEqual(outputs["build"]["b1.7.3-ornithe"], "betaonly,coverage")
        self.assertEqual(outputs["build"]["a1.1.2_01-ornithe"], "coverage")
        self.assertEqual(sorted(outputs["installed"]), sorted([*REPRESENTATIVES, "b1.7.3-ornithe"]))

    def test_a_port_declaring_a_representative_and_another_loader_runs_both(self):
        # The declared 1.20.6-forge job is already there as its family's representative, and that is
        # no job on b1.7.3-ornithe, which the port declares too (#920 review).
        outputs = self.answer(
            self.select(
                "push",
                {
                    "mods/twoloaders/about.json": (
                        '{"loaders": ["1.20.6-forge", "b1.7.3-ornithe"]}'
                    ),
                    "mods/twoloaders/code/thing-Block.grug": "on_tick() {}\n",
                },
            )
        )
        self.assertEqual(outputs["build"]["b1.7.3-ornithe"], "coverage,twoloaders")
        self.assertEqual(outputs["installed"]["b1.7.3-ornithe"], "coverage,twoloaders")
        self.assertEqual(sorted(outputs["installed"]), sorted([*REPRESENTATIVES, "b1.7.3-ornithe"]))

    def test_a_core_change_runs_every_mod_on_the_representatives(self):
        outputs = self.answer(
            self.select("push", {"core/src/Main.java": "class Main { int x; }\n"})
        )
        self.assertEqual(outputs["mods"], "")
        # An empty mod list is every mod, so the representatives run the whole suite.
        self.assertEqual(
            outputs["build"],
            {
                "1.2.5-forge": "",
                "1.20.6-forge": "",
                "a1.1.2_01-ornithe": "coverage",
                "b1.7.3-ornithe": "coverage",
                "b1.7.3-stationapi": "",
            },
        )
        self.assertEqual(outputs["installed"], {loader: "" for loader in REPRESENTATIVES})
        self.assertEqual(outputs["smoke"], "true")
        self.assertEqual(outputs["reference"], "true")
        # Only a pull request asks whether the coexistence leg's own game is reached (#2403): a push
        # runs the leg through the universal jar whatever the diff holds.
        self.assertEqual(outputs["coexistence"], "false")

    def test_a_loader_only_change_runs_every_mod_on_its_family(self):
        outputs = self.answer(
            self.select(
                "push", {"loaders/1.20.6-forge/src/main/java/Forge.java": "class F { int x; }\n"}
            )
        )
        # A loaders/ path is outside every mod, so the mod axis is every mod; the loader axis is the
        # representatives, which this loader already is.
        self.assertEqual(outputs["mods"], "")
        self.assertEqual(
            outputs["build"],
            {
                "1.2.5-forge": "",
                "1.20.6-forge": "",
                "a1.1.2_01-ornithe": "coverage",
                "b1.7.3-ornithe": "coverage",
                "b1.7.3-stationapi": "",
            },
        )
        self.assertEqual(outputs["smoke"], "true")

    def test_a_change_confined_to_a_representative_runs_the_representatives(self):
        # The loader axis does not add a loader nothing in the diff reaches, so the two Ornithe
        # loaders, which no representative of their family is, run the gate's mod alone.
        outputs = self.answer(
            self.select(
                "push",
                {"loaders/b1.7.3-stationapi/src/main/java/Station.java": "class S { int x; }\n"},
            )
        )
        self.assertEqual(
            outputs["build"],
            {
                "1.2.5-forge": "",
                "1.20.6-forge": "",
                "a1.1.2_01-ornithe": "coverage",
                "b1.7.3-ornithe": "coverage",
                "b1.7.3-stationapi": "",
            },
        )

    def test_a_change_to_a_shared_directory_runs_the_loaders_that_compile_it(self):
        outputs = self.answer(
            self.select(
                "push",
                {"shared/ornithe/src/main/java/net/grug/Shared.java": "class S { int x; }\n"},
            )
        )
        # Both Ornithe loaders compile the shared directory, so both run the suite, and with the
        # representatives that is every loader.
        self.assertEqual(outputs["build"], {loader: "" for loader in ALL})
        self.assertEqual(sorted(outputs["installed"]), ALL)

    def test_a_script_change_runs_the_representatives(self):
        outputs = self.answer(
            self.select("push", {".github/scripts/run-loader.sh": "# run again\n"})
        )
        self.assertEqual(sorted(outputs["installed"]), REPRESENTATIVES)
        self.assertEqual(outputs["build"]["a1.1.2_01-ornithe"], "coverage")
        self.assertEqual(outputs["smoke"], "true")

    def test_a_workflow_change_runs_every_loader_with_every_mod_once(self):
        outputs = self.answer(
            self.select("push", {".github/workflows/build.yml": "name: Build\non: push\n"})
        )
        # No family's representative covers a job condition, so a workflow edit runs every loader.
        self.assertEqual(outputs["build"], {loader: "" for loader in ALL})
        self.assertEqual(outputs["installed"], {loader: "" for loader in ALL})
        self.assertEqual(outputs["smoke"], "true")
        self.assertEqual(outputs["reference"], "true")

    def test_an_action_change_runs_every_loader_too(self):
        # The setup action is the same machinery as the workflow that calls it: a change there can
        # reach every loader job, and only a full run says it still runs them.
        outputs = self.answer(
            self.select("push", {".github/actions/setup-loader-build/action.yml": "name: setup\n"})
        )
        self.assertEqual(outputs["build"], {loader: "" for loader in ALL})

    def test_the_default_reference_mod_running_is_what_keeps_its_job(self):
        # buildcraft's own harness is not in this diff, so only its loader could need the job.
        outputs = self.answer(
            self.select("push", {"loaders/1.2.5-forge/src/main/java/Forge125.java": "class F {}\n"})
        )
        self.assertEqual(outputs["reference"], "true")

    # What the selector does when it cannot narrow: everything runs.

    def test_an_empty_diff_runs_every_loader_with_every_mod(self):
        self.assertEqual(self.answer(self.select("push", {})), self.every())

    def test_a_base_that_cannot_be_read_runs_everything(self):
        outputs = self.select(
            "push", {"core/src/Main.java": "class Main { int y; }\n"}, base="0" * 40
        )
        self.assertEqual(self.answer(outputs), self.every())
        self.assertIn("cannot be read", self.reason)

    def test_a_push_with_no_base_runs_everything(self):
        outputs = self.select("push", {"core/src/Main.java": "class Main { int z; }\n"}, base="")
        self.assertEqual(self.answer(outputs), self.every())

    def test_a_mod_that_declares_a_loader_no_directory_provides_runs_on_the_representatives(self):
        outputs = self.answer(
            self.select(
                "push",
                {
                    "mods/stale/about.json": '{"loaders": ["b1.7.3-gone"]}',
                    "mods/stale/code/thing-Block.grug": "on_tick() {}\n",
                },
            )
        )
        # The name nothing provides cannot select a job, so the mod runs on every loader instead,
        # which here means the representatives' jobs.
        self.assertEqual(sorted(outputs["installed"]), REPRESENTATIVES)
        self.assertEqual(outputs["mods"], "coverage,stale")

    def test_a_head_tree_without_the_coverage_mod_runs_every_mod_everywhere(self):
        # The gate's own mod is what a loader narrowed out of the suite still runs, so without it
        # nothing can be narrowed: the loader axis then runs the selection on every loader.
        outputs = self.answer(
            self.select(
                "push",
                {
                    "mods/coverage/about.json": None,
                    "mods/coverage/code/frame-Block.grug": None,
                    "core/src/Main.java": "class Main { int w; }\n",
                },
            )
        )
        self.assertEqual(outputs["mods"], "")
        self.assertEqual(outputs["build"], {loader: "" for loader in ALL})


class VersionBumpTest(SelectionCase):
    """A release's one-line mod_version bump runs only the jobs that read the value (#2266)."""

    def test_a_version_only_push_runs_the_two_readers_and_skips_the_matrix(self):
        outputs = self.answer(self.select("push", {"gradle.properties": BUMPED}))
        # The jobs that read the value: core's configuration of gradle/grug-core.gradle and the
        # 1.20.6-forge build, which is the only one that stamps it into META-INF/mods.toml. No
        # coverage, dedicated, layer, installed, smoke or reference job can see the change; the
        # universal jar's check and 1.2.5-forge's generated constant are left to the next full run.
        self.assertEqual(outputs["build"], {"1.20.6-forge": "coverage"})
        self.assertEqual(outputs["installed"], {})
        self.assertEqual(outputs["mods"], "coverage")
        self.assertEqual(outputs["smoke"], "false")
        self.assertEqual(outputs["reference"], "false")
        self.assertEqual(outputs["tier"], "version")
        self.assertIn("the run is the version tier", self.reason)
        self.assertIn("universal_jar.py check", self.reason)

    def test_a_version_only_pull_request_runs_the_same_two_readers(self):
        outputs = self.answer(self.select("pull_request", {"gradle.properties": BUMPED}))
        self.assertEqual(outputs["build"], {"1.20.6-forge": "coverage"})
        self.assertEqual(outputs["installed"], {})
        self.assertEqual(outputs["tier"], "version")
        self.assertIn("the run is the version tier", self.reason)

    def test_a_second_changed_key_keeps_today_s_answer(self):
        outputs = self.answer(
            self.select(
                "push",
                {
                    "gradle.properties": (
                        "minecraft_version=b1.7.4\nmod_version=1.7.1\nmod_id=grug\n"
                    )
                },
            )
        )
        self.assertEqual(outputs["tier"], "code")
        self.assertEqual(outputs["mods"], "")
        self.assertEqual(
            outputs["build"],
            {
                "1.2.5-forge": "",
                "1.20.6-forge": "",
                "a1.1.2_01-ornithe": "coverage",
                "b1.7.3-ornithe": "coverage",
                "b1.7.3-stationapi": "",
            },
        )
        self.assertEqual(outputs["installed"], {loader: "" for loader in REPRESENTATIVES})

    def test_a_loader_s_own_properties_keeps_today_s_answer(self):
        outputs = self.answer(
            self.select(
                "push",
                {"loaders/1.20.6-forge/gradle.properties": "minecraft_version=1.20.7\n"},
            )
        )
        self.assertEqual(outputs["tier"], "code")
        self.assertEqual(outputs["mods"], "")
        self.assertEqual(sorted(outputs["build"]), ALL)
        self.assertEqual(outputs["installed"], {loader: "" for loader in REPRESENTATIVES})

    def test_a_value_that_is_not_major_minor_patch_keeps_today_s_answer(self):
        outputs = self.answer(
            self.select(
                "push",
                {"gradle.properties": "minecraft_version=b1.7.3\nmod_version=1.7\nmod_id=grug\n"},
            )
        )
        self.assertEqual(outputs["tier"], "code")
        self.assertEqual(outputs["mods"], "")
        self.assertEqual(sorted(outputs["build"]), ALL)

    def test_a_root_file_other_than_the_properties_keeps_today_s_answer(self):
        outputs = self.answer(self.select("push", {"settings.gradle.kts": "// changed\n"}))
        self.assertEqual(outputs["tier"], "code")
        self.assertEqual(outputs["mods"], "")
        self.assertEqual(sorted(outputs["build"]), ALL)


class PullRequestTest(SelectionCase):
    """A pull request keeps the matrix it has: only the loaders its diff reaches (#637)."""

    def test_a_mod_only_pull_request_runs_its_selected_loaders_only(self):
        outputs = self.answer(
            self.select(
                "pull_request", {"mods/examplemod/code/foo-Block.grug": "on_tick() { x() }\n"}
            )
        )
        # No coverage-only job: a pull request's 20-job budget is what #637 narrowed, and its gate is
        # whole through the representatives.
        self.assertEqual(
            outputs["build"], {loader: "coverage,examplemod" for loader in REPRESENTATIVES}
        )
        self.assertEqual(outputs["smoke"], "false")
        self.assertEqual(outputs["reference"], "false")

    def test_a_golden_pull_request_runs_every_loader(self):
        # All five fit the 20-job cap, and a golden differs per loader, so a pull request cannot
        # narrow one to the loaders its source files name (#1088). Its installed jobs follow the
        # mod's declarations instead: examplemod declares none, so it runs on every loader.
        outputs = self.answer(
            self.select(
                "pull_request",
                {"mods/examplemod/screenshots/capture/1.2.5-forge.png": "png\n"},
            )
        )
        self.assertEqual(outputs["build"], {loader: "coverage,examplemod" for loader in ALL})
        self.assertEqual(outputs["installed"], {loader: "coverage,examplemod" for loader in ALL})

    def test_a_launch_change_with_a_mod_change_runs_every_installed_job(self):
        # A golden or launch change decides the installed jobs on its own, so a mod change beside it
        # cannot narrow them to the loaders the axes picked (#2118).
        outputs = self.answer(
            self.select(
                "pull_request",
                {
                    ".github/scripts/launcher.sh": "# changed\n",
                    "mods/examplemod/code/foo-Block.grug": "on_tick() { x() }\n",
                },
            )
        )
        self.assertEqual(outputs["tier"], "code")
        self.assertEqual(outputs["installed"], {loader: "" for loader in ALL})
        self.assertIn("installed launch", self.reason)

    def test_a_launcher_profile_pull_request_runs_every_installed_job(self):
        # A profile is not under .github/scripts/, so this diff is the code tier, and the installed
        # jobs still have to run on every loader (#2118).
        outputs = self.answer(
            self.select(
                "pull_request",
                {".github/launcher-profiles/fabric-loader-0.17.3-b1.7.3.json": "{}\n"},
            )
        )
        self.assertEqual(outputs["tier"], "code")
        self.assertEqual(outputs["installed"], {loader: "" for loader in ALL})
        self.assertIn("installed launch", self.reason)

    def test_a_grug_pull_request_runs_no_installed_job(self):
        # A `.grug` change is exercised by the loader jobs, and a capture it moves is replaced in
        # the same pull request, whose golden path then runs the installed job (#2118).
        outputs = self.answer(
            self.select(
                "pull_request", {"mods/examplemod/code/foo-Block.grug": "on_tick() { x() }\n"}
            )
        )
        self.assertEqual(
            outputs["build"], {loader: "coverage,examplemod" for loader in REPRESENTATIVES}
        )
        self.assertEqual(outputs["installed"], {})
        self.assertIn("no installed job", self.reason)

    def test_a_core_pull_request_runs_the_representatives_with_every_mod(self):
        outputs = self.answer(
            self.select("pull_request", {"core/src/Main.java": "class Main { int x; }\n"})
        )
        self.assertEqual(outputs["build"], {loader: "" for loader in REPRESENTATIVES})
        self.assertEqual(outputs["installed"], {})

    def test_a_core_pull_request_reaches_the_installed_beside_jei_leg(self):
        # A core change runs on every loader and on the installed game, and the coexistence leg is
        # the only run beside another mod, so it runs before the merge (#2403).
        outputs = self.answer(
            self.select("pull_request", {"core/src/Main.java": "class Main { int x; }\n"})
        )
        self.assertEqual(outputs["coexistence"], "true")
        self.assertIn("changes core's code", self.reason)

    def test_a_mod_api_pull_request_reaches_the_installed_beside_jei_leg(self):
        outputs = self.answer(self.select("pull_request", {"mod_api.json": "{}\n"}))
        self.assertEqual(outputs["coexistence"], "true")

    def test_a_pull_request_to_this_loader_reaches_the_installed_beside_jei_leg(self):
        outputs = self.answer(
            self.select(
                "pull_request",
                {"loaders/1.20.6-forge/src/main/java/Forge.java": "class Forge { int x; }\n"},
            )
        )
        self.assertEqual(outputs["coexistence"], "true")

    def test_a_launch_pull_request_reaches_the_installed_beside_jei_leg(self):
        outputs = self.answer(
            self.select("pull_request", {".github/launcher-profiles/forge-1.20.6.json": "{}\n"})
        )
        self.assertEqual(outputs["coexistence"], "true")
        self.assertIn("installed launch", self.reason)

    def test_another_mod_or_loader_pull_request_leaves_the_coexistence_leg_alone(self):
        for changes in (
            {"mods/examplemod/code/foo-Block.grug": "on_tick() { x() }\n"},
            {"loaders/1.2.5-forge/src/main/java/Forge125.java": "class Forge125 { int y; }\n"},
        ):
            with self.subTest(changes=changes):
                self.reset()
                outputs = self.answer(self.select("pull_request", changes))
                self.assertEqual(outputs["coexistence"], "false")
                self.assertIn("so the leg is skipped", self.reason)

    def test_a_pull_request_that_touches_the_reference_harness_runs_the_reference_job(self):
        outputs = self.answer(
            self.select(
                "pull_request",
                {"mods/buildcraft/tests/screen-Test.grug": 'tick() { ctx.screenshot("x") }\n'},
            )
        )
        self.assertEqual(outputs["reference"], "true")

    def test_a_pull_request_that_touches_only_another_mod_skips_the_reference_job(self):
        outputs = self.answer(
            self.select("pull_request", {"mods/examplemod/code/foo-Block.grug": "# new\n"})
        )
        self.assertEqual(outputs["reference"], "false")

    def test_a_pull_request_that_cannot_be_diffed_runs_everything(self):
        outputs = self.select(
            "pull_request", {"core/src/Main.java": "class Main { int y; }\n"}, base="1" * 40
        )
        self.assertEqual(self.answer(outputs), self.every(coexistence="true"))

    def test_a_pull_request_with_no_base_runs_everything_and_selects_the_coexistence_leg(self):
        # The installed matrix of a full run runs arm A today, but the leg must not depend on that:
        # #2403's gate counts it, and a full run is what an unreadable selection falls back to.
        outputs = self.select(
            "pull_request", {"core/src/Main.java": "class Main { int z; }\n"}, base=""
        )
        self.assertEqual(self.answer(outputs), self.every(coexistence="true"))


class NoCarryOverTest(SelectionCase):
    """A pull request that carries over no coverage test runs every loader, since no map can stand in.

    A pull request opened before its base commit's main run uploaded a map carries nothing over and
    runs every coverage test, but a skipped loader's core coverage can only be reconstructed from a
    map (#2062). Without one, the matrix keeps every loader, the ones the axes did not select on
    `mods/coverage`'s tests alone (#2313).
    """

    def test_a_pull_request_with_a_carry_over_keeps_the_representatives(self):
        # The normal case is unchanged: the base commit's map stands in for the skipped loaders.
        outputs = self.answer(
            self.select(
                "pull_request", {"mods/examplemod/code/foo-Block.grug": "on_tick() { x() }\n"}
            )
        )
        self.assertEqual(
            outputs["build"], {loader: "coverage,examplemod" for loader in REPRESENTATIVES}
        )
        self.assertNotIn("#2313", self.reason)

    def test_a_pull_request_without_a_carry_over_runs_every_loader(self):
        outputs = self.answer(
            self.select(
                "pull_request",
                {"mods/examplemod/code/foo-Block.grug": "on_tick() { x() }\n"},
                no_carry_over=True,
            )
        )
        # The unselected loaders run the gate's own mod alone, which is what keeps their adapter's
        # and their core's coverage in the report the gate reads.
        self.assertEqual(
            outputs["build"],
            {
                "1.2.5-forge": "coverage,examplemod",
                "1.20.6-forge": "coverage,examplemod",
                "a1.1.2_01-ornithe": "coverage",
                "b1.7.3-ornithe": "coverage",
                "b1.7.3-stationapi": "coverage,examplemod",
            },
        )
        # The installed jobs are decided on their own and stay as they were.
        self.assertEqual(outputs["installed"], {})
        self.assertIn("carries over no coverage test", self.reason)
        self.assertIn("#2313", self.reason)

    def test_a_core_pull_request_without_a_carry_over_runs_every_loader(self):
        # The evidence of #2313: a core branch only an unselected loader reaches was counted as
        # missed, because that loader's own exec data is the only source of its core coverage.
        outputs = self.answer(
            self.select(
                "pull_request",
                {"core/src/Main.java": "class Main { int x; }\n"},
                no_carry_over=True,
            )
        )
        self.assertEqual(outputs["mods"], "")
        self.assertEqual(
            outputs["build"],
            {
                "1.2.5-forge": "",
                "1.20.6-forge": "",
                "a1.1.2_01-ornithe": "coverage",
                "b1.7.3-ornithe": "coverage",
                "b1.7.3-stationapi": "",
            },
        )

    def test_a_push_is_the_same_with_or_without_a_carry_over(self):
        # A push already runs every loader, so the flag cannot change it.
        change = {"mods/examplemod/code/foo-Block.grug": "on_tick() { x() }\n"}
        with_flag = self.answer(self.select("push", change, no_carry_over=True))
        self.reset()
        without_flag = self.answer(self.select("push", change))
        self.assertEqual(with_flag["build"], without_flag["build"])
        self.assertEqual(sorted(with_flag["build"]), ALL)
        self.assertNotIn("#2313", self.reason)

    def test_the_narrow_tiers_are_the_same_with_or_without_a_carry_over(self):
        # A diff of nothing a class reads runs no coverage, dedicated or layer job, so a missing map
        # cannot widen it; the version tier's two readers are pinned in VersionBumpTest.
        for changes, build, tier in (
            (
                {".github/scripts/run-loader.sh": "# run again\n"},
                {"1.20.6-forge": "coverage"},
                "scripts",
            ),
            ({"AGENTS.md": "agents changed\n"}, {}, "docs"),
        ):
            with self.subTest(tier=tier):
                self.reset()
                outputs = self.answer(self.select("pull_request", changes, no_carry_over=True))
                self.assertEqual(outputs["tier"], tier)
                self.assertEqual(outputs["build"], build)


class CapturedPullRequestTest(SelectionCase):
    """A golden pull request runs the installed jobs only of the loaders its mod supports."""

    FIXTURE = {
        **BASE,
        "mods/examplemod/about.json": '{"name": "Example", "loaders": ["1.2.5-forge", "1.20.6-forge"]}',
        "mods/examplemod/screenshots/capture/1.2.5-forge.png": "png",
        "mods/examplemod/screenshots/capture/1.20.6-forge.png": "png",
    }

    def test_a_golden_pull_request_runs_the_installed_jobs_of_its_mod_s_loaders(self):
        outputs = self.answer(
            self.select(
                "pull_request",
                {"mods/examplemod/screenshots/capture/1.2.5-forge.png": "other\n"},
            )
        )
        # The loader jobs still run every loader, because a golden differs per loader (#1088),
        # while the installed jobs run the two this mod says it supports (#2118), because a match
        # against any reference in the directory satisfies either loader's test.
        self.assertEqual(outputs["build"], {loader: "coverage,examplemod" for loader in ALL})
        self.assertEqual(
            outputs["installed"],
            {loader: "coverage,examplemod" for loader in ("1.2.5-forge", "1.20.6-forge")},
        )
        self.assertIn("installed jobs on 1.2.5-forge, 1.20.6-forge", self.reason)


class NoClassTest(SelectionCase):
    """A pull request whose diff cannot change a class runs only the jobs that prove the pipeline (#1815)."""

    def test_a_script_pull_request_runs_one_loader_job_and_no_gate(self):
        outputs = self.answer(
            self.select("pull_request", {".github/scripts/run-loader.sh": "# run again\n"})
        )
        # One representative loader job, the newest mechanism, runs the gate's own mod to prove the
        # pipeline still runs: the gate itself is skipped, so its tests only exercise that job.
        self.assertEqual(outputs["build"], {"1.20.6-forge": "coverage"})
        self.assertEqual(outputs["installed"], {})
        self.assertEqual(outputs["mods"], "coverage")
        self.assertEqual(outputs["smoke"], "false")
        self.assertEqual(outputs["reference"], "false")
        self.assertEqual(outputs["tier"], "scripts")
        self.assertEqual(outputs["coexistence"], "false")
        self.assertIn("the run is the scripts tier", self.reason)
        self.assertIn("no class changed, so no coverage can move", self.reason)
        self.assertIn("1.20.6-forge", self.reason)

    def test_a_launcher_pull_request_runs_the_installed_jobs(self):
        # The launcher is the CI's own machinery, but no development job runs it, so the scripts
        # tier keeps its installed jobs on every loader (#2118).
        outputs = self.answer(
            self.select("pull_request", {".github/scripts/launcher.sh": "# changed\n"})
        )
        self.assertEqual(outputs["tier"], "scripts")
        self.assertEqual(outputs["build"], {"1.20.6-forge": "coverage"})
        self.assertEqual(outputs["installed"], {loader: "coverage" for loader in ALL})
        self.assertIn("installed launch", self.reason)
        # The leg runs from the installed matrix this change already selects, not the coexistence
        # trigger, so the trigger answers false here (#2403).
        self.assertEqual(outputs["coexistence"], "false")
        self.assertIn("the run is the scripts tier", self.reason)

    def test_the_scripts_tier_is_the_ci_own_machinery(self):
        for path, content in (
            (".github/scripts/prune-caches.py", "# new\n"),
            (".github/scripts/prune_caches_test.py", "# new\n"),
            (".github/workflows/main-dispatch.yml", "name: main\n"),
            (".github/actions/setup-loader-build/action.yml", "name: setup\n"),
            (".github/smoketest/smoketest.c", "int x;\n"),
            (".pre-commit-config.yaml", "repos: []\n"),
        ):
            with self.subTest(path=path):
                self.reset()
                outputs = self.answer(self.select("pull_request", {path: content}))
                self.assertEqual(outputs["tier"], "scripts")
                self.assertEqual(outputs["build"], {"1.20.6-forge": "coverage"})

    def test_a_prose_pull_request_runs_no_loader_job(self):
        # discover, pre-commit and the fixed pr gate job are the whole run.
        for path, content in (
            ("AGENTS.md", "agents changed\n"),
            ("README.md", "readme changed\n"),
            ("mod_api.md", "api changed\n"),
            (".github/PULL_REQUEST_TEMPLATE.md", "template\n"),
            (".github/ISSUE_TEMPLATE/bug.yml", "name: Bug\n"),
            (".gitignore", "/changed\n"),
            (".gitattributes", "*.png binary\n"),
            (".editorconfig", "root = true\n"),
            ("LICENSE", "license changed\n"),
            ("ruff.toml", "line-length = 100\n"),
        ):
            with self.subTest(path=path):
                self.reset()
                outputs = self.answer(self.select("pull_request", {path: content}))
                self.assertEqual(outputs["tier"], "docs")
                self.assertEqual(outputs["build"], {})
                self.assertEqual(outputs["installed"], {})
                self.assertEqual(outputs["smoke"], "false")
                self.assertEqual(outputs["reference"], "false")
                self.assertEqual(outputs["coexistence"], "false")
                self.assertIn("the run is the docs tier", self.reason)
                self.assertIn("no class changed, so no coverage can move", self.reason)

    def test_a_mixed_prose_and_script_diff_is_still_scripts_only(self):
        outputs = self.answer(
            self.select(
                "pull_request",
                {"AGENTS.md": "agents changed\n", ".github/scripts/no-tests.py": "# new\n"},
            )
        )
        self.assertEqual(outputs["tier"], "scripts")

    def test_a_script_and_a_grug_file_keeps_the_full_answer(self):
        # A grug file is code, so the pipeline-proof tier is not enough: the whole answer runs.
        outputs = self.answer(
            self.select(
                "pull_request",
                {
                    ".github/workflows/build.yml": "name: Build\non: push\n",
                    "mods/examplemod/code/foo-Block.grug": "# changed\n",
                },
            )
        )
        self.assertEqual(outputs["tier"], "code")
        # The workflow path is the CI's own machinery, which no representative covers, so every
        # loader runs once (the rule that already exists); the grug file is what keeps the tier.
        self.assertEqual(outputs["build"], {loader: "" for loader in ALL})

    def test_only_a_diff_of_nothing_a_class_reads_gets_the_narrow_answer(self):
        # Each of these changes a class, a grug file, a mod's metadata, a golden, the API or a world,
        # so every one keeps today's answer: the pinned half of #1815's exactness.
        for path, content, build in (
            (
                "core/src/Main.java",
                "class Main { int x; }\n",
                {loader: "" for loader in REPRESENTATIVES},
            ),
            (
                "mods/examplemod/code/foo-Block.grug",
                "on_tick() { y() }\n",
                {loader: "coverage,examplemod" for loader in REPRESENTATIVES},
            ),
            (
                "mods/examplemod/about.json",
                '{"name": "Example", "x": 1}',
                {loader: "coverage,examplemod" for loader in REPRESENTATIVES},
            ),
            (
                "mods/examplemod/assets/grug/textures/block/foo_block.png",
                "png\n",
                # A texture the diff adds can rebuild a stitched atlas, so every mod runs on every
                # loader (#1575), which is why the mod axis is every mod.
                {loader: "" for loader in ALL},
            ),
            (
                "mod_api.json",
                '{"host_functions": []}',
                {loader: "" for loader in REPRESENTATIVES},
            ),
            (
                "test-saves/world.zip",
                "zip\n",
                {loader: "" for loader in REPRESENTATIVES},
            ),
            (
                "loaders/1.20.6-forge/src/main/java/Forge.java",
                "class F { int x; }\n",
                {loader: "" for loader in REPRESENTATIVES},
            ),
            (
                "mods/examplemod/README.md",
                "mod readme\n",
                {loader: "coverage,examplemod" for loader in REPRESENTATIVES},
            ),
            (
                "notes.txt",
                "notes\n",
                {loader: "" for loader in REPRESENTATIVES},
            ),
        ):
            with self.subTest(path=path):
                self.reset()
                outputs = self.answer(self.select("pull_request", {path: content}))
                self.assertEqual(outputs["tier"], "code")
                self.assertEqual(outputs["build"], build)

    def test_a_push_of_a_script_diff_still_runs_every_loader(self):
        # The tier narrows a pull request only: main is the run that has to count every loader, and
        # its prose-alone narrowing is no-tests.py's (#822).
        outputs = self.answer(
            self.select("push", {".github/scripts/run-loader.sh": "# run again\n"})
        )
        self.assertEqual(outputs["tier"], "code")
        self.assertEqual(sorted(outputs["build"]), ALL)

    def test_every_doubt_keeps_the_full_answer(self):
        # An empty diff and a diff this cannot read answer with everything, as they did before, and
        # a pull request also selects the coexistence leg rather than leave it to arm A.
        empty = self.answer(self.select("pull_request", {}))
        self.assertEqual(empty["tier"], "code")
        self.assertEqual(empty["coexistence"], "true")
        outputs = self.answer(self.select("pull_request", {"AGENTS.md": "# new\n"}, base="2" * 40))
        self.assertEqual(outputs["tier"], "code")
        self.assertEqual(outputs["coexistence"], "true")
        self.assertEqual(sorted(outputs["build"]), ALL)


class FullRunTest(SelectionCase):
    """A dispatch and the weekly schedule select nothing away: every loader, every mod."""

    def test_the_weekly_schedule_runs_every_loader_with_every_mod(self):
        outputs = self.select("schedule", {"mods/examplemod/code/foo-Block.grug": "# new\n"})
        self.assertEqual(self.answer(outputs), self.every())

    def test_a_dispatch_runs_every_loader_with_every_mod(self):
        outputs = self.select(
            "workflow_dispatch", {"mods/examplemod/code/foo-Block.grug": "# new\n"}
        )
        self.assertEqual(self.answer(outputs), self.every())

    def test_an_event_the_script_does_not_know_runs_everything(self):
        outputs = self.select("repository_dispatch", {})
        self.assertEqual(self.answer(outputs), self.every())

    def test_the_coverage_only_dispatch_narrows_the_development_jobs_to_the_gate(self):
        outputs = self.answer(self.select("workflow_dispatch", {}, coverage_only=True))
        self.assertEqual(outputs["build"], {loader: "coverage" for loader in ALL})
        # Every other job runs as in a full run, which is what makes the dispatch a measurement of
        # the gate rather than of a smaller pipeline.
        self.assertEqual(outputs["installed"], {loader: "" for loader in ALL})
        self.assertEqual(outputs["mods"], "")
        self.assertEqual(outputs["smoke"], "true")
        self.assertEqual(outputs["reference"], "true")


class EverythingFlagTest(unittest.TestCase):
    """`--everything` is what a discover step that wrote no selection falls back to."""

    def test_the_fallback_is_the_full_run(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        repo = repo_module.Repo(Path(tmp.name))
        repo.commit(BASE, "base")
        result = subprocess.run(
            [sys.executable, str(SCRIPT), "--everything", "--repo", str(repo.path)],
            capture_output=True,
            text=True,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        outputs = {
            key: value
            for key, _, value in (line.partition("=") for line in result.stdout.splitlines())
        }
        build = {entry["dir"]: entry["mods"] for entry in json.loads(outputs["build"])}
        self.assertEqual(build, {loader: "" for loader in ALL})
        self.assertEqual(outputs["mods"], "")
        self.assertEqual((outputs["smoke"], outputs["reference"]), ("true", "true"))
        self.assertEqual(outputs["tier"], "code")


class UnreadableTreeTest(unittest.TestCase):
    """A selection that cannot name a loader runs everything or fails, never green with nothing."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.repo = repo_module.Repo(Path(self.tmp.name))
        self.repo.commit(BASE, "base")
        spec = importlib.util.spec_from_file_location("main_selection", SCRIPT)
        self.script = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(self.script)
        self.added = self.script.sibling("added-loaders")

    def run_main(self):
        """`main`'s exit code and its two streams, in this throwaway repository."""
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = self.script.main(["push", "", "--repo", str(self.repo.path)])
        return code, out.getvalue(), err.getvalue()

    def test_a_head_tree_that_cannot_be_read_falls_back_to_the_checkout(self):
        # A git that cannot read HEAD does not remove the loaders/ a run builds, so the checkout's own
        # directories still name every loader and the run is a full one.
        with (
            mock.patch.object(self.added, "tree_loaders", side_effect=RuntimeError("no git")),
            mock.patch.object(self.added, "loader_dirs", return_value=ALL),
        ):
            code, out, err = self.run_main()
        self.assertEqual(code, 0, err)
        outputs = {
            key: value for key, _, value in (line.partition("=") for line in out.splitlines())
        }
        build = {entry["dir"]: entry["mods"] for entry in json.loads(outputs["build"])}
        self.assertEqual(build, {loader: "" for loader in ALL})
        self.assertIn("the checkout's loaders/ decides", err)

    def test_a_tree_with_no_loader_fails_instead_of_printing_an_empty_matrix(self):
        # `build=[]` makes build's `!= '[]'` condition skip it and coverage with it, so the run would
        # be green with no test at all. A tree that cannot name one loader fails the step instead.
        with (
            mock.patch.object(self.added, "tree_loaders", side_effect=RuntimeError("no git")),
            mock.patch.object(self.added, "loader_dirs", side_effect=RuntimeError("no loaders")),
        ):
            code, out, err = self.run_main()
        self.assertEqual(code, 1)
        self.assertNotIn("build=", out)
        self.assertIn("this step fails", err)


if __name__ == "__main__":
    unittest.main()
