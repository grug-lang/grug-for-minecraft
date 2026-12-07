#!/usr/bin/env python3
"""Tests that a release's mod_version bump rekeys no loader cache (#1002, #2445).

`mod_version` is a line in the root gradle.properties and every release changes it (#499). It
resolves nothing, so a key that hashes it writes a new generation whose content is the previous
generation's, and restore-keys means no run ever needs that generation: the entry is dead the moment
it is written and the store holds it until the prune (#1805). On 2026-12-05 and 2026-12-07 the two
bumps rewrote the five Windows dependency entries, 456.7 MB per bump, and #2445 is the cap that
growth runs into.

The Windows boot job computes that key in a bash step, because hashFiles cannot skip a line, so the
test runs that step: it fills the step's expressions in for one leg, puts two gradle.properties
files that differ only in mod_version in front of it, and asserts the keys are equal. A change to
another root property, which can decide what the build resolves, must still move the key.

Only a step that writes an entry can add to the store, so a restore-only step is not held to the
first rule: it reads through restore-keys and writes nothing.
"""

import os
import re
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

import yaml

REPO = Path(__file__).resolve().parents[2]
BUILD = REPO / ".github" / "workflows" / "build.yml"
LOADER_ACTION = REPO / ".github" / "actions" / "setup-loader-build" / "action.yml"
# Every file whose cache keys write an entry: the workflow and the action that computes the loaders'.
KEY_FILES = [BUILD, LOADER_ACTION]
WINDOWS_JOB = "windows"
LOADER = "1.20.6-forge"
FILES_HASH = "f" * 64

# The bare file name, which a key that hashes the whole root gradle.properties names. A loader's own
# properties are written `format('loaders/{0}/gradle.properties', ...)`, so they do not match.
ROOT_PROPERTIES = re.compile(r"""['"]gradle\.properties['"]""")
MOD_VERSION_LINE = "grep -v '^mod_version='"

PROPERTIES = {
    "minecraft_version": "1.20.6",
    "loader_version": "1.17.1",
    "mod_id": "grug",
}
BEFORE = dict(PROPERTIES, mod_version="1.7.1")
AFTER = dict(PROPERTIES, mod_version="2.0.0")
MOVED = dict(PROPERTIES, mod_version="1.7.1", loader_version="1.18.0")


def jobs(path):
    """Every job of a workflow, and the steps of a composite action as its one job."""
    document = yaml.safe_load(path.read_text())
    if "jobs" in document:
        return document["jobs"]
    return {"action": {"steps": document["runs"]["steps"]}}


def cache_writers(path):
    """The steps of a file that can write an entry, as (filename, step)."""
    for job in jobs(path).values():
        for step in job.get("steps") or []:
            uses = step.get("uses") or ""
            if uses.startswith("actions/cache@") and (step.get("with") or {}).get("key"):
                yield path.name, step


def hashed_files(expression):
    """The arguments of every hashFiles call in a step input."""
    return re.findall(r"hashFiles\((.*?)\)\s*\}\}", expression, re.S)


def windows_cache_step():
    steps = [
        step
        for step in jobs(BUILD)[WINDOWS_JOB]["steps"]
        if (step.get("uses") or "").startswith("actions/cache@")
        and (step.get("with") or {}).get("path") == "~/.gradle/caches/modules-2"
    ]
    if len(steps) != 1:
        raise AssertionError(f"expected one Windows dependency cache step, found {len(steps)}")
    return steps[0]


def key_step(step):
    """The step whose output the cache step's key names."""
    match = re.fullmatch(r"\$\{\{ steps\.([^.]+)\.outputs\.key \}\}", step["with"]["key"])
    if match is None:
        raise AssertionError(f"the key is not a step output: {step['with']['key']}")
    for candidate in jobs(BUILD)[WINDOWS_JOB]["steps"]:
        if candidate.get("id") == match.group(1):
            return candidate
    raise AssertionError(f"no step has the id {match.group(1)}")


def compute_key(step, properties, files_hash=FILES_HASH, os_name="Windows", loader=LOADER):
    """The key the step writes, with its expressions filled in for one matrix leg."""
    script = step["run"].replace("${{ matrix.dir }}", loader)
    install = tempfile.mkdtemp()
    try:
        root = Path(install)
        (root / "gradle.properties").write_text(
            "".join(f"{name}={value}\n" for name, value in properties.items())
        )
        output = root / "github_output"
        output.write_text("")
        env = dict(
            os.environ,
            RUNNER_OS=os_name,
            FILES_HASH=files_hash,
            GITHUB_OUTPUT=str(output),
        )
        subprocess.run(
            ["bash", "-euo", "pipefail", "-c", script],
            cwd=root,
            env=env,
            check=True,
            capture_output=True,
            text=True,
        )
        keys = [
            line[len("key=") :]
            for line in output.read_text().splitlines()
            if line.startswith("key=")
        ]
    finally:
        shutil.rmtree(install, ignore_errors=True)
    if len(keys) != 1:
        raise AssertionError(f"the step wrote {len(keys)} keys, expected one")
    return keys[0]


class NoReleaseVersionTest(unittest.TestCase):
    def test_no_writer_hashes_the_whole_root_properties(self):
        checked = 0
        for path in KEY_FILES:
            for name, step in cache_writers(path):
                with self.subTest(file=name, step=step.get("name")):
                    key = step["with"]["key"]
                    for arguments in hashed_files(key):
                        checked += 1
                        self.assertIsNone(
                            ROOT_PROPERTIES.search(arguments),
                            f"{name} hashes the whole root gradle.properties, whose mod_version"
                            " changes every release",
                        )
        # A regex that stopped matching would make every key pass without looking.
        self.assertGreater(checked, 0)

    def test_the_windows_key_is_computed_without_mod_version(self):
        step = key_step(windows_cache_step())
        self.assertIn(MOD_VERSION_LINE, step["run"])
        self.assertIn("RUNNER_OS", step["run"])


class WindowsKeyTest(unittest.TestCase):
    def test_a_release_bump_keeps_the_key(self):
        step = key_step(windows_cache_step())
        self.assertEqual(compute_key(step, BEFORE), compute_key(step, AFTER))

    def test_another_root_property_moves_the_key(self):
        # If every root property were dropped from the key, this would pass vacuously.
        step = key_step(windows_cache_step())
        self.assertNotEqual(compute_key(step, BEFORE), compute_key(step, MOVED))

    def test_the_key_names_the_os_the_loader_and_the_files(self):
        step = key_step(windows_cache_step())
        key = compute_key(step, BEFORE)
        self.assertTrue(key.startswith(f"grug-gradle-Windows-{LOADER}-"), key)
        self.assertIn(FILES_HASH, key)

    def test_the_cache_step_falls_back_to_the_previous_generation(self):
        # A bump still restores the generation before it, so this saves the store and costs no fetch.
        step = windows_cache_step()
        self.assertEqual(
            step["with"]["restore-keys"], "grug-gradle-${{ runner.os }}-${{ matrix.dir }}-"
        )


class LoaderActionTest(unittest.TestCase):
    def test_the_action_still_strips_mod_version(self):
        document = yaml.safe_load(LOADER_ACTION.read_text())
        scripts = " ".join(step.get("run") or "" for step in document["runs"]["steps"])
        self.assertIn(MOD_VERSION_LINE, scripts)


if __name__ == "__main__":
    unittest.main()
