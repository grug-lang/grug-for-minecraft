#!/usr/bin/env python3
"""Tests contract.py: a new entry must be implemented, and a line must not outlive its gap."""

import importlib.util
import json
import unittest
from pathlib import Path

SPEC = importlib.util.spec_from_file_location(
    "contract", Path(__file__).resolve().parent / "contract.py"
)
contract = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(contract)

LOG = """in mod_api.json with no implementation:
  Level.get_mob_cap
  RenderContext.draw_box
contract: 400 entries, 398 implemented, 2 missing, 0 orphans
"""

BASELINE = """# the gaps
Level.get_mob_cap temporary: nobody asks the host yet, #1252
RenderContext.draw_box graphics: the host paints nothing
"""


class ParseTest(unittest.TestCase):
    def test_reads_the_missing_entries_and_the_summary(self):
        missing, summary = contract.parse_contract(LOG)
        self.assertEqual(missing, ["Level.get_mob_cap", "RenderContext.draw_box"])
        self.assertEqual(summary, 2)

    def test_a_log_without_the_section_is_caught(self):
        missing, summary = contract.parse_contract(
            "contract: 400 entries, 400 implemented, 0 missing, 0 orphans\n"
        )
        self.assertEqual(missing, [])
        self.assertEqual(summary, 0)

    def test_an_unreadable_summary_raises(self):
        with self.assertRaises(ValueError):
            contract.parse_contract("contract: nonsense\n")

    def test_reads_entries_kinds_and_reasons(self):
        entries, problems = contract.parse_baseline(BASELINE)
        self.assertEqual(problems, [])
        self.assertEqual(entries["Level.get_mob_cap"][0], contract.TEMPORARY)
        self.assertEqual(entries["RenderContext.draw_box"][0], contract.GRAPHICS)

    def test_a_line_needs_a_kind_and_a_reason(self):
        for line in (
            "Level.get_mob_cap",
            "Level.get_mob_cap temporary",
            "Level.get_mob_cap temporary:",
            "Level.get_mob_cap wrong: a reason",
        ):
            with self.subTest(line=line):
                _, problems = contract.parse_baseline(line + "\n")
                self.assertEqual(len(problems), 1, problems)

    def test_a_duplicate_is_a_problem(self):
        _, problems = contract.parse_baseline("A.b graphics: one\nA.b graphics: two\n")
        self.assertEqual(len(problems), 1)


class CheckTest(unittest.TestCase):
    def entries(self, text=BASELINE):
        entries, problems = contract.parse_baseline(text)
        self.assertEqual(problems, [])
        return entries

    def test_an_exact_baseline_passes(self):
        missing = ["Level.get_mob_cap", "RenderContext.draw_box"]
        self.assertEqual(contract.check(missing, self.entries(), final=False), [])

    def test_a_new_missing_entry_fails(self):
        problems = contract.check(
            ["Something.new"] + ["Level.get_mob_cap", "RenderContext.draw_box"],
            self.entries(),
            final=False,
        )
        self.assertEqual(len(problems), 1)
        self.assertIn("Something.new", problems[0])

    def test_a_stale_line_fails(self):
        problems = contract.check(["RenderContext.draw_box"], self.entries(), final=False)
        self.assertEqual(len(problems), 1)
        self.assertIn("Level.get_mob_cap", problems[0])

    def test_a_new_entry_must_be_implemented_or_graphical(self):
        missing = ["Level.get_mob_cap", "RenderContext.draw_box"]
        entries = self.entries()
        temporary = contract.check(missing, entries, final=False, new_entries={"Level.get_mob_cap"})
        self.assertEqual(len(temporary), 1)
        self.assertIn("Level.get_mob_cap is a new mod_api.json entry", temporary[0])
        self.assertIn("graphics", temporary[0])
        self.assertEqual(
            contract.check(missing, entries, final=False, new_entries={"RenderContext.draw_box"}),
            [],
        )

    def test_a_new_entry_missing_from_the_baseline_fails_once(self):
        entries = self.entries()
        problems = contract.check(
            ["Something.new", "Level.get_mob_cap", "RenderContext.draw_box"],
            entries,
            final=False,
            new_entries={"Something.new"},
        )
        self.assertEqual(len(problems), 1)
        self.assertIn("not in contract_baseline.txt", problems[0])

    def test_closure_needs_only_graphics_left(self):
        missing = ["Level.get_mob_cap", "RenderContext.draw_box"]
        problems = contract.check(missing, self.entries(), final=True)
        self.assertEqual(len(problems), 1)
        self.assertIn("temporary", problems[0])
        only_graphics = self.entries("RenderContext.draw_box graphics: the host paints nothing\n")
        self.assertEqual(contract.check(["RenderContext.draw_box"], only_graphics, final=True), [])

    def test_a_line_for_an_entry_the_base_did_not_list_fails(self):
        # The entry was implemented at base, so this change removed its implementation.
        problems = contract.check(
            ["Level.get_mob_cap", "RenderContext.draw_box"],
            self.entries(),
            final=False,
            base_entries={"RenderContext.draw_box": "graphics"},
        )
        self.assertEqual(len(problems), 1)
        self.assertIn("Level.get_mob_cap", problems[0])
        self.assertIn("implemented at base", problems[0])

    def test_a_new_entry_may_be_listed_without_the_base_listing_it(self):
        missing = ["Level.get_mob_cap", "RenderContext.draw_box", "Something.new"]
        entries = self.entries(BASELINE + "Something.new graphics: a frame call\n")
        self.assertEqual(
            contract.check(
                missing,
                entries,
                final=False,
                new_entries={"Something.new"},
                base_entries={
                    "Level.get_mob_cap": "temporary",
                    "RenderContext.draw_box": "graphics",
                },
            ),
            [],
        )

    def test_the_base_baseline_kinds_skip_comments_and_reasons(self):
        kinds = contract.baseline_kinds(
            "# a comment\nLevel.get_mob_cap temporary: nobody asks, #1252\nRenderContext.draw_box graphics: none\n"
        )
        self.assertEqual(
            kinds, {"Level.get_mob_cap": "temporary", "RenderContext.draw_box": "graphics"}
        )

    def test_a_base_kind_with_no_space_before_its_reason_is_still_that_kind(self):
        # parse_baseline accepts ``temporary:x``, so the base reader has to read the kind as
        # temporary rather than ``temporary:x``, or the closure relabel rule misses it.
        kinds = contract.baseline_kinds("Something.odd temporary:x\n")
        self.assertEqual(kinds, {"Something.odd": "temporary"})

    def test_a_base_line_it_cannot_parse_still_names_its_entry_and_kind(self):
        # The base is read to judge this change only, so a malformed line there is not this
        # change's to report; it must still stop its entry from looking new.
        kinds = contract.baseline_kinds(
            "Something.odd temporary no colon and no reason\nToo.short\n"
        )
        self.assertEqual(kinds, {"Something.odd": "temporary"})

    def test_a_stubbed_line_is_the_one_kind_a_registered_entry_may_keep(self):
        # The host registers the call so a test that makes it does not error, and marks every run
        # STUBBED, so the entry is implemented and still unmodelled work.
        entries = self.entries(
            BASELINE + "Something.answered stubbed: answers, unmodelled, #1586\n"
        )
        self.assertEqual(
            contract.check(["Level.get_mob_cap", "RenderContext.draw_box"], entries, final=False),
            [],
        )

    def test_a_stubbed_line_for_an_entry_the_smoketest_lacks_fails(self):
        entries = self.entries(BASELINE + "Something.absent stubbed: nothing registers it\n")
        problems = contract.check(
            ["Something.absent", "Level.get_mob_cap", "RenderContext.draw_box"],
            entries,
            final=False,
        )
        self.assertEqual(len(problems), 1)
        self.assertIn("does not implement it at all", problems[0])

    def test_closure_fails_while_a_stubbed_gap_is_listed(self):
        entries = self.entries(
            "RenderContext.draw_box stubbed: it answers, the host models it not\n"
        )
        problems = contract.check([], entries, final=True)
        self.assertEqual(len(problems), 1)
        self.assertIn("still listed as stubbed", problems[0])

    def test_a_new_entry_cannot_be_stubbed(self):
        entries = self.entries(BASELINE + "Something.new stubbed: a new call, mocked\n")
        missing = ["Level.get_mob_cap", "RenderContext.draw_box", "Something.new"]
        problems = contract.check(missing, entries, final=False, new_entries={"Something.new"})
        self.assertTrue(
            any("is a new mod_api.json entry" in problem for problem in problems), problems
        )
        self.assertTrue(
            any("does not implement it at all" in problem for problem in problems), problems
        )

    def test_closure_refuses_to_relabel_a_temporary_gap_as_graphics(self):
        base = {"RenderContext.draw_box": "temporary"}
        graphics = self.entries("RenderContext.draw_box graphics: the host paints nothing\n")
        problems = contract.check(
            ["RenderContext.draw_box"], graphics, final=True, base_entries=base
        )
        self.assertEqual(len(problems), 1)
        self.assertIn("listed as graphics here but as temporary at the base commit", problems[0])

    def test_closure_refuses_to_relabel_a_registered_stub_as_graphics(self):
        base = {"RenderContext.draw_box": "stubbed"}
        graphics = self.entries("RenderContext.draw_box graphics: the host paints nothing\n")
        problems = contract.check(
            ["RenderContext.draw_box"], graphics, final=True, base_entries=base
        )
        self.assertEqual(len(problems), 1)
        self.assertIn("listed as graphics here but as stubbed at the base commit", problems[0])

    def test_closure_accepts_a_graphics_gap_the_base_also_called_graphics(self):
        base = {"RenderContext.draw_box": "graphics"}
        graphics = self.entries("RenderContext.draw_box graphics: the host paints nothing\n")
        self.assertEqual(
            contract.check(["RenderContext.draw_box"], graphics, final=True, base_entries=base), []
        )


class EntryNamesTest(unittest.TestCase):
    def test_names_match_what_the_contract_prints(self):
        api = {
            "entities": {"Item": {"methods": {"get_count": {}}}},
            "classes": {
                "Level": {"methods": {"count_mobs": {}}, "static_methods": {"of": {}}},
            },
            "host_functions": {"give_item": {}},
        }
        self.assertEqual(
            contract.entry_names(api),
            {"give_item", "Item.get_count", "Level.count_mobs", "Level.of"},
        )

    def test_the_repository_mod_api_is_readable(self):
        api = json.loads((Path(__file__).resolve().parents[2] / "mod_api.json").read_text())
        names = contract.entry_names(api)
        self.assertIn("give_item", names)
        self.assertIn("TestTickContext.screenshot", names)


if __name__ == "__main__":
    unittest.main()
