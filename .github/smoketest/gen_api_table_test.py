#!/usr/bin/env python3
"""Tests gen_api_table.py: its rows, its stubs, its counted thunks and their table (#1585, #2487)."""

import importlib.util
import json
import tempfile
import unittest
from pathlib import Path

SPEC = importlib.util.spec_from_file_location(
    "gen_api_table", Path(__file__).resolve().parent / "gen_api_table.py"
)
gat = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(gat)

API = {
    "host_functions": {"give_item": {}},
    "classes": {"Level": {"methods": {"count_mobs": {}}, "static_methods": {"of": {}}}},
    "entities": {"Item": {"methods": {"get_count": {}}}},
}


def block(text, opener, closer):
    body = text.split(opener, 1)[1].split(closer, 1)[0]
    return [line.strip() for line in body.splitlines() if line.strip()]


class RowsTest(unittest.TestCase):
    def test_functions_then_classes_then_entities(self):
        self.assertEqual(
            list(gat.rows(API)),
            [(None, "give_item"), ("Level", "count_mobs"), ("Level", "of"), ("Item", "get_count")],
        )

    def test_a_function_is_labelled_by_its_name_alone(self):
        self.assertEqual(gat.label(None, "give_item"), "give_item")
        self.assertEqual(gat.label("Level", "of"), "Level.of")


class TableTest(unittest.TestCase):
    def setUp(self):
        self.text = gat.table(API)

    def test_one_count_and_one_thunk_per_row(self):
        self.assertIn("static uint64_t host_call_counts[4];", self.text)
        self.assertIn("static const host_fn host_call_thunks[4] = {", self.text)
        for i in range(4):
            self.assertIn("host_call_counts[%d]++" % i, self.text)
            self.assertIn("static union grug_value counted_%d(ARGS)" % i, self.text)

    def test_each_thunk_runs_the_row_the_host_selected(self):
        # The host fills host_call_targets[row] with the implementation, or the stub when the entry
        # is missing, so the thunk's own row is the only thing it needs to name.
        self.assertIn("return host_call_target(0, gst, a, g);", self.text)
        self.assertIn("return host_call_target(3, gst, a, g);", self.text)

    def test_the_thunk_table_names_every_thunk_in_row_order(self):
        self.assertEqual(
            block(self.text, "host_call_thunks[4] = {", "};"),
            ["counted_0,", "counted_1,", "counted_2,", "counted_3,"],
        )

    def test_each_row_names_its_class_its_name_and_its_stub(self):
        self.assertIn('{NULL, "give_item", stub_0},', self.text)
        self.assertIn('{"Level", "count_mobs", stub_1},', self.text)
        self.assertIn('{"Level", "of", stub_2},', self.text)
        self.assertIn('{"Item", "get_count", stub_3},', self.text)

    def test_a_stub_names_the_entry_as_the_contract_prints_it(self):
        self.assertIn('mark_missing_entry("give_item")', self.text)
        self.assertIn('mark_missing_entry("Level.count_mobs")', self.text)

    def test_every_row_stays_inside_the_macro(self):
        # A missing continuation would leave the rest of the rows outside API_ROWS, which compiles
        # and then silently registers fewer entries than mod_api.json has.
        rows = self.text.split("#define API_ROWS \\\n", 1)[1].splitlines()
        self.assertEqual(len(rows), 4, rows)
        for line in rows:
            self.assertTrue(line.strip().rstrip("\\").strip().endswith(","), line)
        for line in rows[:-1]:
            self.assertTrue(line.endswith(" \\"), line)
        self.assertFalse(rows[-1].endswith(" \\"), rows[-1])

    def test_the_counts_and_thunks_are_declared_before_anything_that_uses_them(self):
        # The generated text is included before host_call_target's definition, so its declaration
        # and the counts array have to come first.
        self.assertLess(self.text.index("host_call_counts[4];"), self.text.index("counted_0"))
        self.assertLess(
            self.text.index("host_call_target(size_t row"), self.text.index("counted_0")
        )


class MainTest(unittest.TestCase):
    def test_writes_the_file_it_is_given(self):
        with tempfile.TemporaryDirectory() as tmp:
            api_path = Path(tmp) / "mod_api.json"
            out_path = Path(tmp) / "api_table.inc"
            api_path.write_text(json.dumps(API), encoding="utf-8")
            gat.main(["gen_api_table.py", str(api_path), str(out_path)])
            self.assertEqual(out_path.read_text(encoding="utf-8"), gat.table(API))

    def test_the_repository_api_table_has_a_count_and_a_thunk_for_every_entry(self):
        api = json.loads((Path(__file__).resolve().parents[2] / "mod_api.json").read_text())
        text = gat.table(api)
        n = len(list(gat.rows(api)))
        self.assertIn("static uint64_t host_call_counts[%d];" % n, text)
        self.assertIn("static const host_fn host_call_thunks[%d] = {" % n, text)
        self.assertEqual(len(block(text, "host_call_thunks[%d] = {" % n, "};")), n)


if __name__ == "__main__":
    unittest.main()
