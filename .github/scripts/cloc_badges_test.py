#!/usr/bin/env python3
"""Tests cloc-badges.py: how grug is counted and what each badge JSON says (#2346)."""

import importlib.util
import json
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / "cloc-badges.py"

SPEC = importlib.util.spec_from_file_location("cloc_badges", SCRIPT)
cloc_badges = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(cloc_badges)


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


class JavaCodeLinesTest(unittest.TestCase):
    def test_the_code_column_is_read(self):
        report = json.dumps({"Java": {"nFiles": 1, "code": 124414}})
        self.assertEqual(cloc_badges.java_code_lines(report), 124414)

    def test_a_report_without_java_is_refused(self):
        with self.assertRaises(ValueError):
            cloc_badges.java_code_lines(json.dumps({"SUM": {"code": 1}}))

    def test_java_without_a_code_count_is_refused(self):
        with self.assertRaises(ValueError):
            cloc_badges.java_code_lines(json.dumps({"Java": {"nFiles": 1}}))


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


class GrugCountTest(unittest.TestCase):
    def test_build_output_is_skipped(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "mods" / "a").mkdir(parents=True)
            (root / "mods" / "a" / "one.grug").write_text("a\n# b\n\nc\n")
            (root / "build").mkdir()
            (root / "build" / "two.grug").write_text("d\n")
            self.assertEqual(cloc_badges.grug_count(root), 2)

    def test_a_sibling_of_a_skipped_name_is_read(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "buildings").mkdir()
            (root / "buildings" / "one.grug").write_text("a\n")
            self.assertEqual(cloc_badges.grug_count(root), 1)


if __name__ == "__main__":
    unittest.main()
