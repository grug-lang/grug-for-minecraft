#!/usr/bin/env python3
"""Tests cloc-badges.py: the tracked-file list, both counts and the badge JSON (#2346)."""

import contextlib
import importlib.util
import io
import json
import os
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest import mock

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / "cloc-badges.py"

SPEC = importlib.util.spec_from_file_location("cloc_badges", SCRIPT)
cloc_badges = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(cloc_badges)

# A cloc that records its arguments and prints a report the test wrote, so the suite needs no cloc.
FAKE_CLOC = """#!/bin/sh
printf '%s\\n' "$@" > "$CLOC_ARGS"
cat "$CLOC_OUT"
"""


def git_repo(directory):
    """A repository whose index holds what the test adds, which is all git ls-files reads."""
    subprocess.run(["git", "init", "-q"], cwd=directory, check=True)
    return Path(directory)


def git_add(root, *names):
    subprocess.run(["git", "add", "--", *names], cwd=root, check=True)


def fake_cloc_env(root, n_files, code):
    """A fake cloc on PATH and the environment that points it at its report and argument file."""
    fake_dir = root / "fakebin"
    fake_dir.mkdir()
    fake = fake_dir / "cloc"
    fake.write_text(FAKE_CLOC)
    fake.chmod(0o755)
    report = root / "report.json"
    report.write_text(json.dumps({"Java": {"nFiles": n_files, "code": code}}))
    return {
        "PATH": str(fake_dir) + os.pathsep + os.environ["PATH"],
        "CLOC_ARGS": str(root / "args.txt"),
        "CLOC_OUT": str(report),
    }


class GrugLinesTest(unittest.TestCase):
    def test_blank_lines_are_not_counted(self):
        self.assertEqual(cloc_badges.grug_lines("\n\n   \n\t\n"), 0)

    def test_a_comment_is_not_counted_when_it_is_indented(self):
        self.assertEqual(cloc_badges.grug_lines("# one\n   # two\n\t# three\n"), 0)

    def test_a_hash_inside_a_line_is_code(self):
        self.assertEqual(cloc_badges.grug_lines('print("a # b")\n'), 1)

    def test_code_lines_between_comments_are_counted(self):
        text = "started: bool = false\n\n# a note\nexport tick(ctx: TestTickContext) {\n}\n"
        self.assertEqual(cloc_badges.grug_lines(text), 3)


class GrugCountTest(unittest.TestCase):
    def test_only_tracked_grug_files_are_counted(self):
        with tempfile.TemporaryDirectory() as directory:
            root = git_repo(directory)
            (root / "mods" / "a").mkdir(parents=True)
            (root / "mods" / "a" / "one.grug").write_text("a\n# b\n\nc\n")
            (root / "stray.grug").write_text("d\n")
            git_add(root, "mods/a/one.grug")
            self.assertEqual(cloc_badges.grug_count(root), 2)

    def test_build_output_is_skipped(self):
        with tempfile.TemporaryDirectory() as directory:
            root = git_repo(directory)
            (root / ".gitignore").write_text("build/\n")
            (root / "mods").mkdir()
            (root / "mods" / "one.grug").write_text("a\n")
            (root / "build").mkdir()
            (root / "build" / "two.grug").write_text("b\n")
            git_add(root, ".gitignore", "mods/one.grug")
            self.assertEqual(cloc_badges.grug_count(root), 1)


class JavaCodeLinesTest(unittest.TestCase):
    def test_the_code_column_is_read(self):
        report = json.dumps({"Java": {"nFiles": 1, "code": 124414}})
        self.assertEqual(cloc_badges.java_report(report)["code"], 124414)

    def test_a_report_without_java_is_refused(self):
        with self.assertRaises(ValueError):
            cloc_badges.java_report(json.dumps({"SUM": {"code": 1}}))

    def test_java_without_a_code_count_is_refused(self):
        with self.assertRaises(ValueError):
            cloc_badges.java_report(json.dumps({"Java": {"nFiles": 1}}))


class RunClocTest(unittest.TestCase):
    def test_the_flags_and_every_file_reach_cloc(self):
        with tempfile.TemporaryDirectory() as directory:
            root = git_repo(directory)
            (root / "B.java").write_text("class B {}\n")
            git_add(root, "B.java")
            env = fake_cloc_env(root, n_files=1, code=7)
            with mock.patch.dict(os.environ, env):
                self.assertEqual(cloc_badges.run_cloc(root, ["B.java"]), 7)
            flags = (root / "args.txt").read_text().splitlines()
        self.assertIn("--skip-uniqueness", flags)
        self.assertIn("--include-lang=Java", flags)
        self.assertTrue(any(flag.startswith("--list-file=") for flag in flags))

    def test_a_file_cloc_could_not_read_fails_the_count(self):
        with tempfile.TemporaryDirectory() as directory:
            root = git_repo(directory)
            (root / "B.java").write_text("class B {}\n")
            git_add(root, "B.java")
            env = fake_cloc_env(root, n_files=0, code=0)
            with mock.patch.dict(os.environ, env):
                with self.assertRaisesRegex(ValueError, "counted 0 of 1"):
                    cloc_badges.run_cloc(root, ["B.java"])


class BadgeTest(unittest.TestCase):
    def test_a_badge_carries_its_label_and_a_grouped_count(self):
        self.assertEqual(
            cloc_badges.badge("cloc Java", 124414, "orange"),
            {
                "schemaVersion": 1,
                "label": "cloc Java",
                "message": "124,414",
                "color": "orange",
            },
        )

    def test_the_two_files_are_written(self):
        with tempfile.TemporaryDirectory() as directory:
            cloc_badges.write_badges(directory, 124414, 70899)
            java = json.loads((Path(directory) / "cloc-java.json").read_text())
            grug = json.loads((Path(directory) / "cloc-grug.json").read_text())
        self.assertEqual(java["label"], "cloc Java")
        self.assertEqual(java["message"], "124,414")
        self.assertEqual(grug["label"], "cloc grug")
        self.assertEqual(grug["message"], "70,899")

    def test_main_writes_both_files_from_the_tracked_tree(self):
        with tempfile.TemporaryDirectory() as directory:
            root = git_repo(directory)
            (root / "B.java").write_text("class B {}\n")
            (root / "one.grug").write_text("a\n# b\n")
            git_add(root, "B.java", "one.grug")
            env = fake_cloc_env(root, n_files=1, code=7)
            out = root / "out"
            with mock.patch.dict(os.environ, env), contextlib.redirect_stdout(io.StringIO()):
                cloc_badges.main(["--repo", str(root), "--out", str(out)])
            java = json.loads((out / "cloc-java.json").read_text())
            grug = json.loads((out / "cloc-grug.json").read_text())
        self.assertEqual(java["message"], "7")
        self.assertEqual(grug["message"], "1")


if __name__ == "__main__":
    unittest.main()
