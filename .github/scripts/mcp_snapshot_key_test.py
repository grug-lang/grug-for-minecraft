#!/usr/bin/env python3
"""Tests that a 1.7.10 MCP snapshot cache key names every file its pins live in (#2479).

The snapshot's three pins (`minecraft_version`, `forge_version` and `mcp_version`) are lines of
loaders/1.7.10-forge/gradle.properties, while the download list and the remap are the loader's build
file and tools/setup_mcp.py. A key that leaves the properties file out restores the old snapshot on
an exact hit after a bump, and no run can save the replacement, because `actions/cache` does not save
on a hit. The action and build.yml compute the same key in four steps (the action's, the Windows
job's, and the two installed jobs'), so every one of them is checked.

The test finds each tracked file of the loader that assigns one of the pin names and asserts the
step's `hashFiles` names it. A pin that moves to another file therefore fails until the key names
that file too, and the build file and the script stay named because they hold the download list and
the remap.
"""

import re
import subprocess
import unittest
from pathlib import Path

import yaml

REPO = Path(__file__).resolve().parents[2]
ACTION = REPO / ".github" / "actions" / "setup-loader-build" / "action.yml"
BUILD = REPO / ".github" / "workflows" / "build.yml"
KEY_FILES = (ACTION, BUILD)
LOADER = "loaders/1.7.10-forge"
SNAPSHOT_PATH = f"{LOADER}/mcp1710"
PINS = ("minecraft_version", "forge_version", "mcp_version")
# The download list and the remap, which the key has always named beside the pins.
INPUTS = (f"{LOADER}/build.gradle", f"{LOADER}/tools/setup_mcp.py")
QUOTED = re.compile(r"""['"]([^'"]+)['"]""")
ASSIGNMENT = re.compile(r"^\s*(?:%s)\s*=" % "|".join(PINS), re.M)


def steps(path):
    """Every step of a workflow, and the steps of a composite action as its one job."""
    document = yaml.safe_load(path.read_text())
    if "jobs" in document:
        return [step for job in document["jobs"].values() for step in job.get("steps") or []]
    return document["runs"]["steps"]


def snapshot_steps():
    """The steps that restore or save the snapshot, as (filename, step)."""
    for path in KEY_FILES:
        for step in steps(path):
            with_ = step.get("with") or {}
            paths = with_.get("path")
            if isinstance(paths, str) and SNAPSHOT_PATH in paths.splitlines():
                yield path.name, step


def hashed(step):
    """The files a step's hashFiles call reads, as spelled in the key."""
    return QUOTED.findall(step["with"]["key"])


def pin_files():
    """The tracked files of the loader that assign one of the three pin names."""
    listed = subprocess.run(
        ["git", "ls-files", LOADER],
        cwd=REPO,
        check=True,
        capture_output=True,
        text=True,
    ).stdout.split()
    found = set()
    for name in listed:
        try:
            text = (REPO / name).read_text()
        except (OSError, UnicodeDecodeError):
            continue
        if ASSIGNMENT.search(text):
            found.add(name)
    return found


class SnapshotKeyTest(unittest.TestCase):
    def test_the_properties_file_holds_all_three_pins(self):
        text = (REPO / LOADER / "gradle.properties").read_text()
        for pin in PINS:
            with self.subTest(pin=pin):
                self.assertRegex(text, rf"(?m)^{pin}=\S")

    def test_every_step_keys_on_every_pin_file(self):
        files = pin_files()
        # The three pins live in the loader's properties file today. The scan above is what keeps a
        # pin that moves to another file from leaving the key quietly short.
        self.assertIn(f"{LOADER}/gradle.properties", files)
        checked = 0
        for name, step in snapshot_steps():
            checked += 1
            with self.subTest(file=name, step=step.get("name")):
                missing = sorted(files - set(hashed(step)))
                self.assertEqual(
                    missing,
                    [],
                    f"{name}'s {step.get('name')} key does not hash {missing}",
                )
        self.assertGreater(checked, 0, "no step restores or saves the 1.7.10 snapshot")

    def test_every_step_still_keys_on_the_build_and_the_script(self):
        for name, step in snapshot_steps():
            with self.subTest(file=name, step=step.get("name")):
                missing = sorted(set(INPUTS) - set(hashed(step)))
                self.assertEqual(
                    missing,
                    [],
                    f"{name}'s {step.get('name')} key no longer hashes {missing}",
                )


if __name__ == "__main__":
    unittest.main()
