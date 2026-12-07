#!/usr/bin/env python3
"""Tests that a release's mod_version bump rekeys no cache a run writes (#1002, #2445).

`mod_version` is a line in the root gradle.properties and every release changes it (#499). It
resolves nothing, so a key that hashes it writes a new generation of its family on every bump. The
bumped entry is the one every later run hits, because its key matches from then on and
`actions/cache` does not re-save on a hit. The entry written before the bump is the dead one:
`restore-keys` hands a run the newest entry of a family and never an older one (#1805). So the bump
writes 456.7 MB of the five Windows dependency entries for nothing, and the store holds two
generations of that family, 913 MB, until the prune deletes the older one. On 2026-12-05 and again
on 2026-12-07 the bump did exactly that, and #2445 is the cap that growth runs into.

The Windows boot job computes that key in a bash step, because hashFiles cannot skip a line, so the
test runs that step: it fills the step's expressions in for one leg, puts two gradle.properties
files that differ only in mod_version in front of it, and asserts the keys are equal. A change to
another root property, which can decide what the build resolves, must still move the key.

Only a step that writes an entry can add to the store, so a restore-only step is not held to the
first rule: it reads through restore-keys and writes nothing. A key that a step computes for a later
save (the Windows job's, the action's Ornithe install) cannot be read here, so the rule covers a
literal hashFiles argument, and the Windows step is held to its mod_version filter directly.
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
PRECOMMIT = REPO / ".github" / "workflows" / "pre-commit.yml"
# The files with a step that writes an entry today: both workflows that do, and the action that
# computes the loaders' keys. Every other file of those two directories is checked to write none.
KEY_FILES = [BUILD, LOADER_ACTION, PRECOMMIT]
WINDOWS_JOB = "windows"
LOADER = "1.20.6-forge"
FILES_HASH = "f" * 64

# The cache actions that write an entry: `actions/cache` saves after a miss, and `actions/cache/save`
# saves without ever reading. `actions/cache/restore` writes nothing.
CACHE_WRITERS = ("actions/cache@", "actions/cache/save@")
MOD_VERSION_LINE = "grep -v '^mod_version='"
QUOTED = re.compile(r"""['"]([^'"]+)['"]""")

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
            if uses.startswith(CACHE_WRITERS) and (step.get("with") or {}).get("key"):
                yield path.name, step


def hashed_files(expression):
    """The arguments of every hashFiles call in a step input."""
    return re.findall(r"hashFiles\((.*?)\)\s*\}\}", expression, re.S)


def hashes_root_properties(pattern):
    """Whether a hashFiles glob can match the root gradle.properties, whose mod_version moves.

    A loader's own file is spelled `format('loaders/{0}/gradle.properties', ...)`, so a glob under
    `loaders/` is that loader's, not the root one. Everything else that names or can reach a
    `.properties` file at the root is the root one: the bare name, `**/gradle.properties` as
    setup-java spells it, and a `*.properties` glob that sweeps the whole root.
    """
    if "loaders/" in pattern:
        return False
    name = re.sub(r"^(?:\*\*/|\*/)+", "", pattern)
    return name == "gradle.properties" or name.endswith(".properties")


def hashed_root_properties(expression):
    """The globs of a step's cache key that can match the root gradle.properties."""
    found = []
    for arguments in hashed_files(expression):
        found += [name for name in QUOTED.findall(arguments) if hashes_root_properties(name)]
    return found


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
                    checked += 1
                    self.assertEqual(
                        hashed_root_properties(step["with"]["key"]),
                        [],
                        f"{name} hashes a glob that can reach the root gradle.properties, whose"
                        " mod_version changes every release",
                    )
        # A file that stopped yielding steps would make every key pass without looking.
        self.assertGreater(checked, 0)

    def test_every_file_that_writes_a_cache_is_listed(self):
        writing = set()
        for directory, pattern in (
            (REPO / ".github" / "workflows", "*.yml"),
            (REPO / ".github" / "actions", "*/action.yml"),
        ):
            for path in sorted(directory.glob(pattern)):
                if any(True for _ in cache_writers(path)):
                    writing.add(path)
        self.assertEqual(
            writing - set(KEY_FILES), set(), "a file that writes a cache is not checked"
        )
        self.assertIn(PRECOMMIT, KEY_FILES)

    def test_the_windows_key_is_computed_without_mod_version(self):
        step = key_step(windows_cache_step())
        self.assertIn(MOD_VERSION_LINE, step["run"])
        self.assertIn("RUNNER_OS", step["run"])


class RootPropertiesGlobTest(unittest.TestCase):
    def test_a_glob_that_can_reach_the_root_properties_is_caught(self):
        for pattern in (
            "gradle.properties",
            "**/gradle.properties",
            "*.properties",
            "**/*.properties",
            "gradle/*.properties",
        ):
            with self.subTest(pattern=pattern):
                self.assertTrue(hashes_root_properties(pattern), pattern)

    def test_a_loader_own_file_is_not_the_root_one(self):
        for pattern in (
            "loaders/{0}/gradle.properties",
            "loaders/*/gradle.properties",
            "settings.gradle.kts",
            "gradle/jacoco-loader.gradle",
        ):
            with self.subTest(pattern=pattern):
                self.assertFalse(hashes_root_properties(pattern), pattern)

    def test_a_save_step_is_a_writer(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "workflow.yml"
            path.write_text(
                "jobs:\n"
                "  job:\n"
                "    steps:\n"
                "      - uses: actions/cache/save@deadbeef\n"
                "        with:\n"
                "          key: k-${{ hashFiles('**/gradle.properties') }}\n"
            )
            writers = list(cache_writers(path))
        self.assertEqual(len(writers), 1)
        self.assertEqual(
            hashed_root_properties(writers[0][1]["with"]["key"]), ["**/gradle.properties"]
        )

    def test_a_restore_step_is_not_a_writer(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "action.yml"
            path.write_text(
                "runs:\n"
                "  using: composite\n"
                "  steps:\n"
                "    - uses: actions/cache/restore@deadbeef\n"
                "      with:\n"
                "        key: k-${{ hashFiles('gradle.properties') }}\n"
            )
            self.assertEqual(list(cache_writers(path)), [])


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
        # A changed input outside the bump still restores the family's newest entry, so a miss costs
        # what the entry lacks and never a cold fetch.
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
