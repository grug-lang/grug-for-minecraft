#!/usr/bin/env python3
"""Tests line_coverage.py: line and branch counts, review stamps and exclusions that need a reason."""

import importlib.util
import unittest
from pathlib import Path

SPEC = importlib.util.spec_from_file_location(
    "line_coverage", Path(__file__).resolve().parent / "line_coverage.py"
)
lc = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(lc)

STAMP = "2026-01-02T03:04Z"
LATER = "2026-01-02T03:05Z"


def gcov(counts: dict, name="/x/smoketest.c", branches: dict | None = None) -> dict:
    """``branches`` maps a line to the counts of its branches."""
    branches = branches or {}
    lines = [
        {
            "line_number": n,
            "count": c,
            "branches": [
                {"count": b, "fallthrough": False, "throw": False} for b in branches.get(n, [])
            ],
        }
        for n, c in counts.items()
    ]
    return {"files": [{"file": name, "lines": lines}]}


def lines_of(result):
    """The line half of measure's result: total, covered, missed, problems."""
    return result[0], result[1], result[2], result[6]


class LineCoverageTest(unittest.TestCase):
    def test_counts_covered_and_missed_lines(self):
        total, covered, missed, problems = lines_of(
            lc.measure(gcov({1: 3, 2: 0, 3: 1}), "a\nb\nc\n")
        )
        self.assertEqual((total, covered, missed, problems), (3, 2, [2], []))

    def test_other_files_are_ignored(self):
        total, *_ = lc.measure(gcov({1: 0}, name="/usr/include/x.h"), "a\n")
        self.assertEqual(total, 0)

    def test_a_line_with_a_stamp_and_reason_is_excluded(self):
        src = f"a\nb // SMOKETEST_EXCL@{STAMP}: no test can reach this\nc\n"
        total, covered, missed, problems = lines_of(lc.measure(gcov({1: 1, 2: 0, 3: 1}), src))
        self.assertEqual((total, covered, missed, problems), (2, 2, [], []))

    def test_a_range_with_a_stamp_and_reason_is_excluded(self):
        src = (
            f"a\n// SMOKETEST_EXCL_START@{STAMP}: aborts the process\nb\nc\n"
            f"// SMOKETEST_EXCL_STOP@{STAMP}\nd\n"
        )
        total, covered, missed, problems = lines_of(lc.measure(gcov({1: 1, 3: 0, 4: 0, 6: 1}), src))
        self.assertEqual((total, covered, missed, problems), (2, 2, [], []))

    def test_a_missing_stamp_is_a_problem_and_excludes_nothing(self):
        src = "a\nb // SMOKETEST_EXCL: an allocation failure\nc\n"
        result = lc.measure(gcov({1: 1, 2: 0, 3: 1}, branches={2: [1, 0]}), src)
        total, covered, missed, _, _, bmissed, problems = result
        # The line and its branches both stay counted, and the problem names the line.
        self.assertEqual((total, covered, missed), (3, 2, [2]))
        self.assertEqual(bmissed, [(2, 1)])
        self.assertEqual(len(problems), 1)
        self.assertIn("line 2", problems[0])

    def test_a_malformed_stamp_is_a_problem_and_excludes_nothing(self):
        for stamp in (
            "2026-01-02T03:04:05Z",  # seconds
            "2026-01-02T03:04+02:00",  # a numeric offset
            "26-01-02T03:04Z",  # a two-digit year
            "2026-01-02 03:04Z",  # a space
            "2026-01-02T03:04",  # no Z
            "2026-1-02T03:04Z",  # a one-digit month
            "2026-01-02T03:04ZZ",  # a trailing character
            "",  # nothing after the @
        ):
            with self.subTest(stamp=stamp):
                src = f"a // SMOKETEST_EXCL@{stamp}: an allocation failure\n"
                total, _, missed, problems = lines_of(lc.measure(gcov({1: 0}), src))
                self.assertEqual((total, missed), (1, [1]))
                self.assertTrue(problems)
                self.assertIn("line 1", problems[0])

    def test_a_stamp_glued_to_the_marker_name_is_a_problem(self):
        src = "a // SMOKETEST_EXCL2026-01-02T03:04Z: an allocation failure\n"
        total, _, missed, problems = lines_of(lc.measure(gcov({1: 0}), src))
        # The missing @ makes it a marker with no stamp, so it is reported instead of skipped.
        self.assertEqual((total, missed), (1, [1]))
        self.assertTrue(any("needs a stamp" in p for p in problems))

    def test_a_minute_that_does_not_exist_is_a_problem(self):
        for stamp in ("2026-13-07T01:53Z", "2026-02-30T01:53Z", "2026-01-02T24:00Z"):
            with self.subTest(stamp=stamp):
                src = f"a // SMOKETEST_EXCL@{stamp}: an allocation failure\n"
                excluded, problems = lc.excluded_lines(src)
                self.assertEqual(excluded, set())
                self.assertTrue(any("not a real UTC minute" in p for p in problems))

    def test_a_marker_without_a_reason_is_a_problem_and_excludes_nothing(self):
        for src, counts, total_lines in (
            (f"a // SMOKETEST_EXCL@{STAMP}\n", {1: 1}, 1),
            (f"a // SMOKETEST_EXCL@{STAMP}:   \n", {1: 1}, 1),
            (
                f"// SMOKETEST_EXCL_START@{STAMP}\na\n// SMOKETEST_EXCL_STOP@{STAMP}\n",
                {1: 1, 2: 0},
                2,
            ),
        ):
            with self.subTest(src=src):
                total, _, _, problems = lines_of(lc.measure(gcov(counts), src))
                self.assertTrue(problems)
                self.assertEqual(total, total_lines)

    def test_a_branch_marker_hides_only_the_branches_of_its_line(self):
        src = f"a\nb // SMOKETEST_EXCL_BRANCH@{STAMP}: the arm needs an allocation failure\nc\n"
        result = lc.measure(gcov({1: 1, 2: 0, 3: 1}, branches={2: [1, 0], 3: [1, 0]}), src)
        total, covered, missed, btotal, bcovered, bmissed, problems = result
        # The line still has to run, and only line 2's branches are hidden.
        self.assertEqual((total, covered, missed), (3, 2, [2]))
        self.assertEqual((btotal, bcovered, bmissed, problems), (2, 1, [(3, 1)], []))

    def test_a_branch_marker_needs_a_stamp_and_a_reason_to_hide_anything(self):
        for marker in (
            f"a // SMOKETEST_EXCL_BRANCH@{STAMP}\n",  # no reason
            "a // SMOKETEST_EXCL_BRANCH: the arm needs an allocation failure\n",  # no stamp
            (
                "a // SMOKETEST_EXCL_BRANCH@2026-01-02T03:04:05Z:"
                ": the arm needs an allocation failure\n"
            ),  # a malformed stamp
        ):
            with self.subTest(marker=marker):
                result = lc.measure(gcov({1: 1}, branches={1: [1, 0]}), marker)
                self.assertEqual(result[3:6], (2, 1, [(1, 1)]))
                self.assertTrue(result[6])
        # A well-formed _BRANCH does hide them, which is what the cases above must differ from.
        good = f"a // SMOKETEST_EXCL_BRANCH@{STAMP}: an allocation failure\n"
        self.assertEqual(lc.measure(gcov({1: 1}, branches={1: [1, 0]}), good)[3:7], (0, 0, [], []))

    def test_a_branch_marker_inside_a_range_does_not_end_it(self):
        src = (
            f"// SMOKETEST_EXCL_START@{STAMP}: r\n"
            f"a // SMOKETEST_EXCL_BRANCH@{STAMP}: x\n"
            f"b\n// SMOKETEST_EXCL_STOP@{STAMP}\nc\n"
        )
        self.assertEqual(lc.excluded_lines(src), ({1, 2, 3, 4}, []))

    def test_a_marker_inside_a_string_is_no_marker(self):
        src = 'puts("// SMOKETEST_EXCL: not a comment");\n'
        total, covered, missed, problems = lines_of(lc.measure(gcov({1: 0}), src))
        self.assertEqual((total, covered, missed, problems), (1, 0, [1], []))
        src = f'puts("x"); // SMOKETEST_EXCL@{STAMP}: after a string\n'
        self.assertEqual(lc.measure(gcov({1: 0}), src)[0], 0)

    def test_a_longer_name_is_no_marker(self):
        src = f"// SMOKETEST_EXCLUSIVE@{STAMP}: not a marker\n"
        self.assertEqual(lc.excluded_lines(src), (set(), []))

    def test_a_stop_stamp_must_match_its_start(self):
        src = (
            f"// SMOKETEST_EXCL_START@{STAMP}: aborts the process\n"
            "a\n"
            f"// SMOKETEST_EXCL_STOP@{LATER}\n"
        )
        total, covered, missed, problems = lines_of(lc.measure(gcov({1: 1, 2: 0}), src))
        # A block cannot be half re-reviewed, so none of its lines is excluded.
        self.assertEqual((total, covered, missed), (2, 1, [2]))
        self.assertEqual(len(problems), 1)
        self.assertIn("line 3", problems[0])

    def test_a_bad_stop_withdraws_the_whole_block(self):
        src = (
            f"// SMOKETEST_EXCL_START@{STAMP}: aborts the process\n"
            "a\n"
            f"// SMOKETEST_EXCL_STOP@{STAMP}: reviewed above\n"
            "b\n"
        )
        excluded, problems = lc.excluded_lines(src)
        # The STOP is a problem, so the block before it and the line after it are both counted.
        self.assertEqual(excluded, set())
        self.assertTrue(any("takes no reason" in p for p in problems))

    def test_a_start_without_a_stamp_reports_no_none_mismatch(self):
        src = f"// SMOKETEST_EXCL_START: aborts the process\na\n// SMOKETEST_EXCL_STOP@{STAMP}\n"
        excluded, problems = lc.excluded_lines(src)
        self.assertEqual(excluded, set())
        self.assertTrue(any("needs a stamp" in p for p in problems))
        self.assertFalse(any("None" in p for p in problems))

    def test_a_stop_takes_no_reason(self):
        src = (
            f"// SMOKETEST_EXCL_START@{STAMP}: aborts the process\n"
            "a\n"
            f"// SMOKETEST_EXCL_STOP@{STAMP}: reviewed above\n"
        )
        total, covered, missed, problems = lines_of(lc.measure(gcov({1: 1, 2: 0}), src))
        self.assertEqual((total, covered, missed), (2, 1, [2]))
        self.assertTrue(any("takes no reason" in p for p in problems))

    def test_a_stop_with_no_start_is_a_problem_and_excludes_nothing(self):
        src = f"a\n// SMOKETEST_EXCL_STOP@{STAMP}\n"
        total, covered, missed, problems = lines_of(lc.measure(gcov({1: 0, 2: 1}), src))
        self.assertEqual((total, covered, missed), (2, 1, [1]))
        self.assertTrue(any("no START" in p for p in problems))

    def test_unbalanced_ranges_are_problems(self):
        self.assertTrue(lc.excluded_lines(f"// SMOKETEST_EXCL_START@{STAMP}: r\na\n")[1])
        self.assertTrue(lc.excluded_lines(f"a\n// SMOKETEST_EXCL_STOP@{STAMP}\n")[1])
        self.assertTrue(
            lc.excluded_lines(
                f"// SMOKETEST_EXCL_START@{STAMP}: r\n"
                f"// SMOKETEST_EXCL_START@{STAMP}: r\n"
                f"// SMOKETEST_EXCL_STOP@{STAMP}\n"
            )[1]
        )

    def test_an_unclosed_start_excludes_nothing(self):
        src = f"// SMOKETEST_EXCL_START@{STAMP}: aborts the process\na\n"
        excluded, problems = lc.excluded_lines(src)
        # The START is a problem, so its block hides nothing.
        self.assertEqual(excluded, set())
        self.assertTrue(any("never stopped" in p for p in problems))

    def test_a_nested_start_excludes_only_its_own_block(self):
        src = (
            f"// SMOKETEST_EXCL_START@{STAMP}: outer\n"
            "a\n"
            f"// SMOKETEST_EXCL_START@{STAMP}: inner\n"
            "b\n"
            f"// SMOKETEST_EXCL_STOP@{STAMP}\n"
            "c\n"
        )
        excluded, problems = lc.excluded_lines(src)
        # The outer START is the problem, so only the inner block is excluded.
        self.assertEqual(excluded, {3, 4, 5})
        self.assertTrue(any("inside the one at line 1" in p for p in problems))

    def test_branches_are_counted_and_an_uncovered_one_is_listed(self):
        g = gcov({1: 3, 2: 3}, branches={1: [2, 0], 2: [1, 1]})
        _, _, _, btotal, bcovered, bmissed, problems = lc.measure(g, "a\nb\n")
        self.assertEqual((btotal, bcovered, bmissed, problems), (4, 3, [(1, 1)], []))

    def test_a_marker_excludes_the_branches_of_its_line_and_range(self):
        src = (
            "a\n"
            f"b // SMOKETEST_EXCL@{STAMP}: alloc\n"
            f"// SMOKETEST_EXCL_START@{STAMP}: r\n"
            "c\n"
            f"// SMOKETEST_EXCL_STOP@{STAMP}\n"
        )
        g = gcov({1: 1, 2: 1, 4: 1}, branches={1: [1, 0], 2: [0, 0], 4: [0]})
        _, _, _, btotal, bcovered, bmissed, _ = lc.measure(g, src)
        self.assertEqual((btotal, bcovered, bmissed), (2, 1, [(1, 1)]))

    def test_mixed_lines_covered_and_branches_not(self):
        g = gcov({1: 5, 2: 0}, branches={1: [5, 0]})
        total, covered, missed, btotal, bcovered, bmissed, _ = lc.measure(g, "a\nb\n")
        self.assertEqual((total, covered, missed), (2, 1, [2]))
        self.assertEqual((btotal, bcovered, bmissed), (2, 1, [(1, 1)]))

    def test_assert_fails_on_an_uncovered_branch_alone(self):
        import json
        import subprocess
        import sys
        import tempfile

        with tempfile.TemporaryDirectory() as d:
            j, c = Path(d, "g.json"), Path(d, "smoketest.c")
            c.write_text("a\nb\n")
            script = str(Path(lc.__file__ or SPEC.origin))

            def run(*extra):
                return subprocess.run(
                    [sys.executable, script, str(j), str(c), *extra], capture_output=True, text=True
                )

            j.write_text(json.dumps(gcov({1: 1, 2: 1}, branches={2: [1, 0]})))
            self.assertEqual(run().returncode, 0)
            self.assertIn("1/2 branches, 50.0%", run().stdout)
            self.assertIn("uncovered branches: smoketest.c:2 (1)", run().stdout)
            self.assertEqual(run("--assert").returncode, 1)
            c.write_text(f"a\nb // SMOKETEST_EXCL@{STAMP}: alloc failure\n")
            self.assertEqual(run("--assert").returncode, 0)

    def test_assert_flag_fails_below_full_coverage_only_when_asked(self):
        import json
        import subprocess
        import sys
        import tempfile

        with tempfile.TemporaryDirectory() as d:
            j, c = Path(d, "g.json"), Path(d, "smoketest.c")
            j.write_text(json.dumps(gcov({1: 1, 2: 0})))
            c.write_text("a\nb\n")
            script = str(Path(lc.__file__ or SPEC.origin))

            def run(*extra):
                return subprocess.run(
                    [sys.executable, script, str(j), str(c), *extra], capture_output=True, text=True
                )

            self.assertEqual(run().returncode, 0)
            self.assertIn("1/2", run().stdout)
            self.assertEqual(run("--assert").returncode, 1)
            c.write_text("a // SMOKETEST_EXCL\nb\n")
            loud = run()
            self.assertEqual(loud.returncode, 0)
            self.assertIn("EXCLUSION PROBLEM", loud.stdout)
            c.write_text("a\nb\n")
            j.write_text(json.dumps(gcov({1: 1, 2: 4})))
            self.assertEqual(run("--assert").returncode, 0)

    def test_several_sources_and_documents_add_up(self):
        import json
        import subprocess
        import sys
        import tempfile

        with tempfile.TemporaryDirectory() as d:
            j, a, b = Path(d, "g.json"), Path(d, "a.c"), Path(d, "b.c")
            a.write_text("a\nb\n")
            b.write_text("a\n")
            documents = [gcov({1: 1, 2: 0}, name="src/a.c"), gcov({1: 1}, name="src/b.c")]
            j.write_text("".join(json.dumps(doc) + "\n" for doc in documents))
            script = str(Path(lc.__file__ or SPEC.origin))
            out = subprocess.run(
                [sys.executable, script, str(j), str(a), str(b), "--assert"],
                capture_output=True,
                text=True,
            )
            self.assertEqual(out.returncode, 1)
            self.assertIn("2/3 lines", out.stdout)
            self.assertIn("uncovered lines: a.c:2", out.stdout)


if __name__ == "__main__":
    unittest.main()
