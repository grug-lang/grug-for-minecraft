#!/usr/bin/env python3
"""Tests mod_api_changelog.py: the release body's mod_api.md diff block and its counts (#2461)."""

import importlib.util
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / "mod_api_changelog.py"

SPEC = importlib.util.spec_from_file_location("mod_api_changelog", SCRIPT)
mod_api_changelog = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(mod_api_changelog)

NOTICE = "Generated from mod_api.json by mod_api_catalog.py; do not edit.\n"


def doc(*lines):
    """A mod_api.md with the generated notice, a heading and the given entry lines."""
    return NOTICE + "\n# Entities\n\n## Block\n" + "\n".join(lines) + "\n"


class CountTests(unittest.TestCase):
    """The counting rule over entry lists, without git."""

    def test_entries_skip_blank_lines_headings_and_the_notice(self):
        text = NOTICE + "\n# Entities\n\n## Block\nexport tick(ctx: TestTickContext)\n\n"
        self.assertEqual(
            mod_api_changelog.entry_lines(text),
            ["export tick(ctx: TestTickContext)"],
        )

    def test_no_change(self):
        entries = ["export a()", "export b()"]
        self.assertEqual(mod_api_changelog.count_changes(entries, entries), (0, 0, 0))

    def test_added_only(self):
        self.assertEqual(
            mod_api_changelog.count_changes(["export a()"], ["export a()", "export b()"]),
            (1, 0, 0),
        )

    def test_removed_only(self):
        self.assertEqual(
            mod_api_changelog.count_changes(["export a()", "export b()"], ["export a()"]),
            (0, 1, 0),
        )

    def test_a_changed_line_is_one_modified_entry(self):
        self.assertEqual(
            mod_api_changelog.count_changes(
                ["export tick(a: number)"], ["export tick(a: number, b: number)"]
            ),
            (0, 0, 1),
        )

    def test_a_replace_with_more_new_lines_reports_the_excess_as_added(self):
        self.assertEqual(
            mod_api_changelog.count_changes(["export gone()"], ["export one()", "export two()"]),
            (1, 0, 1),
        )

    def test_a_replace_with_fewer_new_lines_reports_the_excess_as_removed(self):
        self.assertEqual(
            mod_api_changelog.count_changes(["export one()", "export two()"], ["export gone()"]),
            (0, 1, 1),
        )

    def test_two_entries_that_swap_places_are_not_an_add_and_a_remove(self):
        # The first and last entry trade places around two unchanged ones. No entry joins or leaves
        # the file, so the counts must show no add or remove: SequenceMatcher reads the two moved
        # lines as replacements, and that is what the counts report.
        self.assertEqual(
            mod_api_changelog.count_changes(
                ["export a()", "export b()", "export c()", "export d()"],
                ["export d()", "export b()", "export c()", "export a()"],
            ),
            (0, 0, 2),
        )

    def test_a_long_file_counts_exactly_with_autojunk_off(self):
        # Python's default autojunk treats a line repeated in more than 1% of a file this long as
        # junk, and a real mod_api.md repeats entries (`.screen_width() number` six times), so the
        # matcher runs with autojunk=False. This 250-entry fixture repeats one real entry 249 times
        # around one unique line, whose change the default matcher misreports as 125 modified.
        repeated = ".screen_width() number"
        before = [repeated] * 125 + ["export changed_one()"] + [repeated] * 124
        after = [repeated] * 125 + ["export changed_two()"] + [repeated] * 124
        previous = mod_api_changelog.entry_lines(doc(*before))
        current = mod_api_changelog.entry_lines(doc(*after))

        self.assertEqual(len(previous), 250)
        self.assertEqual(len(current), 250)
        counts = mod_api_changelog.count_changes(previous, current)
        self.assertEqual(counts, (0, 0, 1))
        self.assertEqual(
            mod_api_changelog.summary(*counts),
            "mod_api.md: 0 added, 0 removed, 1 modified",
        )

    def test_summary_names_the_three_counts(self):
        self.assertEqual(
            mod_api_changelog.summary(2, 1, 1), "mod_api.md: 2 added, 1 removed, 1 modified"
        )


class Repo:
    """A throwaway git repository the script runs in."""

    def __init__(self, path):
        self.path = Path(path)
        self.git("init", "-q")
        self.git("config", "user.email", "test@example.invalid")
        self.git("config", "user.name", "Test")
        self.git("config", "commit.gpgsign", "false")

    def git(self, *args):
        return subprocess.run(
            ["git", *args], cwd=self.path, check=True, capture_output=True, text=True
        )

    def commit(self, text, message="change", name="mod_api.md", allow_empty=False):
        if text is not None:
            (self.path / name).write_text(text)
        self.git("add", "-A")
        args = ["commit", "-q", "-m", message]
        if allow_empty:
            args.append("--allow-empty")
        self.git(*args)
        return self.git("rev-parse", "HEAD").stdout.strip()

    def block(self, previous, current):
        out = self.path / "out.md"
        result = subprocess.run(
            [
                sys.executable,
                str(SCRIPT),
                "--previous",
                previous,
                "--current",
                current,
                "--out",
                str(out),
            ],
            cwd=self.path,
            capture_output=True,
            text=True,
        )
        return result, out.read_text() if out.exists() else None


class BlockTests(unittest.TestCase):
    """The block's exact shape and the refs it is built from."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.repo = Repo(self.tmp.name)

    def test_no_change_still_writes_the_block(self):
        text = doc("export a()", "export b()")
        first = self.repo.commit(text, "one")
        second = self.repo.commit(None, "two", allow_empty=True)
        result, block = self.repo.block(first, second)
        self.assertEqual(result.returncode, 0)
        self.assertEqual(
            block,
            "<details>\n"
            "<summary>mod_api.md: 0 added, 0 removed, 0 modified</summary>\n"
            "\n"
            "```diff\n"
            "No changes.\n"
            "```\n"
            "\n"
            "</details>\n",
        )

    def test_added_only(self):
        first = self.repo.commit(doc("export a()"), "one")
        second = self.repo.commit(doc("export a()", "export b()"), "two")
        result, block = self.repo.block(first, second)
        self.assertEqual(result.returncode, 0)
        self.assertIn("<summary>mod_api.md: 1 added, 0 removed, 0 modified</summary>", block)
        self.assertIn("+export b()", block)

    def test_removed_only(self):
        first = self.repo.commit(doc("export a()", "export b()"), "one")
        second = self.repo.commit(doc("export a()"), "two")
        result, block = self.repo.block(first, second)
        self.assertEqual(result.returncode, 0)
        self.assertIn("<summary>mod_api.md: 0 added, 1 removed, 0 modified</summary>", block)
        self.assertIn("-export b()", block)

    def test_a_signature_change_is_modified(self):
        first = self.repo.commit(doc("export tick(a: number)"), "one")
        second = self.repo.commit(doc("export tick(a: number, b: number)"), "two")
        result, block = self.repo.block(first, second)
        self.assertEqual(result.returncode, 0)
        self.assertIn("<summary>mod_api.md: 0 added, 0 removed, 1 modified</summary>", block)
        self.assertIn("-export tick(a: number)", block)
        self.assertIn("+export tick(a: number, b: number)", block)

    def test_a_heading_only_change_counts_nothing_but_keeps_the_diff(self):
        first = self.repo.commit(doc("export a()"), "one")
        second = self.repo.commit(doc("export a()").replace("## Block", "## Blocky"), "two")
        result, block = self.repo.block(first, second)
        self.assertEqual(result.returncode, 0)
        self.assertIn("<summary>mod_api.md: 0 added, 0 removed, 0 modified</summary>", block)
        self.assertIn("-## Block", block)
        self.assertIn("+## Blocky", block)
        self.assertNotIn("No changes.", block)

    def test_a_file_absent_at_the_previous_ref_is_empty(self):
        first = self.repo.commit("unrelated\n", "one", name="other.txt")
        second = self.repo.commit(doc("export a()", "export b()"), "two")
        result, block = self.repo.block(first, second)
        self.assertEqual(result.returncode, 0)
        self.assertIn("<summary>mod_api.md: 2 added, 0 removed, 0 modified</summary>", block)
        self.assertIn("+export a()", block)

    def test_an_unresolvable_ref_exits_zero_and_names_it(self):
        current = self.repo.commit(doc("export a()"), "one")
        result, block = self.repo.block("v0.0.0-does-not-exist", current)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("Traceback", result.stderr)
        self.assertIn(
            "<summary>mod_api.md: the previous release v0.0.0-does-not-exist could not be compared"
            "</summary>",
            block,
        )
        self.assertIn("No comparison.", block)

    def test_end_to_end_over_two_commits(self):
        first = self.repo.commit(
            doc("export a()", "export b()", "export c()", "export tick(x: number)"), "one"
        )
        second = self.repo.commit(
            doc("export a()", "export c()", "export d()", "export tick(x: number, y: number)"),
            "two",
        )
        result, block = self.repo.block(first, second)
        self.assertEqual(result.returncode, 0)
        self.assertIn("<summary>mod_api.md: 1 added, 1 removed, 1 modified</summary>", block)
        self.assertTrue(block.startswith("<details>\n<summary>"))
        self.assertTrue(block.endswith("```\n\n</details>\n"))
        self.assertIn("diff --git a/mod_api.md b/mod_api.md", block)
        self.assertNotIn("\x1b[", block)


if __name__ == "__main__":
    unittest.main()
