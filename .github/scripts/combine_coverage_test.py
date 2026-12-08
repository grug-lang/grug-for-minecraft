#!/usr/bin/env python3
"""Tests combine-coverage.py: a class initializer that only ran in a dropped segment counts, and
the recorded coverage of a carried-over test counts for the runner whose classes it was recorded
against and for core, which unions every runner's exec data (#786). A carried-over test also brings
the base run's other-mod segments, which reach only the everything reports, where they rescue the
initializers that ran in them (#897)."""

import contextlib
import csv
import importlib.util
import io
import struct
import subprocess
import sys
import tempfile
import unittest
import unittest.mock
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

SPEC = importlib.util.spec_from_file_location(
    "combine_coverage", Path(__file__).resolve().parent / "combine-coverage.py"
)
combine = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(combine)

HEADER = (
    "GROUP,PACKAGE,CLASS,INSTRUCTION_MISSED,INSTRUCTION_COVERED,BRANCH_MISSED,BRANCH_COVERED,"
    "LINE_MISSED,LINE_COVERED,COMPLEXITY_MISSED,COMPLEXITY_COVERED,METHOD_MISSED,"
    "METHOD_COVERED\n"
)


def counter_elements(counters):
    """The <counter> elements JaCoCo writes, from {type: (missed, covered)}."""
    return "".join(
        f'<counter type="{kind}" missed="{missed}" covered="{covered}"/>'
        for kind, (missed, covered) in counters.items()
    )


def report_xml(clinits):
    """A JaCoCo XML report shaped like its own, with the given <clinit> counters.

    Each entry is (class name suffix, initializer instruction misses, initializer branch misses),
    where a branch count of None means the initializer has no BRANCH counter, as JaCoCo leaves out
    for an initializer without a branch. The class's run() method is always missed, so the fixture
    shows what the rescue moves and what it must leave alone.
    """
    classes = ""
    package_totals = {}
    for name, instructions, branches in clinits:
        branch = {"BRANCH": (branches, 2 - branches)} if branches is not None else {}
        covered = instructions == 0
        initializer = {
            "INSTRUCTION": (instructions, 9 - instructions),
            **branch,
            "LINE": (0, 1) if covered else (1, 0),
            "COMPLEXITY": (0, 1) if covered else (1, 0),
            "METHOD": (0, 1) if covered else (1, 0),
        }
        method = {"INSTRUCTION": (4, 0), "LINE": (1, 0), "COMPLEXITY": (1, 0), "METHOD": (1, 0)}
        class_totals = {
            kind: (
                initializer.get(kind, (0, 0))[0] + method.get(kind, (0, 0))[0],
                initializer.get(kind, (0, 0))[1] + method.get(kind, (0, 0))[1],
            )
            for kind in ("INSTRUCTION", "BRANCH", "LINE", "COMPLEXITY", "METHOD")
            if kind in initializer or kind in method
        }
        class_totals["CLASS"] = (1, 0)
        for kind, (missed, covered) in class_totals.items():
            previous = package_totals.get(kind, (0, 0))
            package_totals[kind] = (previous[0] + missed, previous[1] + covered)
        classes += (
            f'<class name="net/grug/Outer{name}" sourcefilename="Outer{name[1:]}.java">'
            f'<method name="&lt;clinit&gt;" desc="()V" line="1">'
            f"{counter_elements(initializer)}</method>"
            f'<method name="run" desc="()V" line="2">{counter_elements(method)}</method>'
            f"{counter_elements(class_totals)}</class>"
        )
        classes += (
            f'<sourcefile name="Outer{name[1:]}.java">'
            f'<line nr="1" mi="{instructions}" ci="{9 - instructions}" '
            f'mb="{branches if branches is not None else 0}" '
            f'cb="{2 - branches if branches is not None else 0}"/>'
            f'<line nr="2" mi="4" ci="0" mb="0" cb="0"/>'
            f"{counter_elements({kind: value for kind, value in class_totals.items()})}"
            f"</sourcefile>"
        )
    return (
        f'<report name="r"><package name="net/grug">{classes}'
        f"{counter_elements(package_totals)}</package>"
        f"{counter_elements(package_totals)}</report>"
    )


def class_file(clinit_lines, method_lines=()):
    """A minimal class file whose initializer and run() methods have these line tables.

    method_lines holds one line list per run() method. The file carries a constant pool with the
    class, field-reference and attribute-name entries a real one has, one field, and a Code
    attribute with a LineNumberTable per method, which is the structure the report's reader walks.
    """
    pool = []

    def utf8(value):
        pool.append(struct.pack(">BH", 1, len(value)) + value.encode())
        return len(pool)

    def class_entry(name_index):
        pool.append(struct.pack(">BH", 7, name_index))
        return len(pool)

    def name_and_type(name_index, desc_index):
        pool.append(struct.pack(">BHH", 12, name_index, desc_index))
        return len(pool)

    def field_ref(class_index, nat_index):
        pool.append(struct.pack(">BHH", 9, class_index, nat_index))
        return len(pool)

    this_name = utf8("net/grug/Outer")
    this_class = class_entry(this_name)
    super_name = utf8("java/lang/Object")
    super_class = class_entry(super_name)
    clinit_name = utf8("<clinit>")
    descriptor = utf8("()V")
    code_name = utf8("Code")
    table_name = utf8("LineNumberTable")
    run_name = utf8("run")
    field_name = utf8("VALUE")
    field_desc = utf8("I")
    field_ref(this_class, name_and_type(field_name, field_desc))

    def method(name_index, lines):
        pairs = b"".join(struct.pack(">HH", i, line) for i, line in enumerate(lines))
        table = struct.pack(">H", len(lines)) + pairs
        attribute = struct.pack(">HI", table_name, len(table)) + table
        body = (
            struct.pack(">HHI", 0, 0, 0)  # max_stack, max_locals, code_length
            + struct.pack(">H", 0)  # exception_table_length
            + struct.pack(">H", 1)  # attributes_count
            + attribute
        )
        return (
            struct.pack(">HHHH", 0x0008, name_index, descriptor, 1)
            + struct.pack(">HI", code_name, len(body))
            + body
        )

    data = struct.pack(">IHHH", 0xCAFEBABE, 0, 52, len(pool) + 1) + b"".join(pool)
    data += struct.pack(">HHH", 0x0021, this_class, super_class)
    data += struct.pack(">H", 0)  # interfaces
    data += struct.pack(">H", 1)  # fields
    data += struct.pack(">HHHH", 0x0008, field_name, field_desc, 0)
    data += struct.pack(">H", 1 + len(method_lines))  # methods
    data += method(clinit_name, clinit_lines)
    for lines in method_lines:
        data += method(run_name, lines)
    data += struct.pack(">H", 0)  # class attributes
    return data


def shaped_fixture(clinit_lines, clinit_ran, methods):
    """A one-class (report XML, CSV row) pair shaped like JaCoCo's own report.

    The <clinit> has one instruction per line and runs iff clinit_ran. Each other method is
    (name, line, instructions, ran) with one line. Every counter is a sum of its parts, so the
    class, sourcefile, package and report totals stay consistent, as JaCoCo writes them.
    """
    method_xmls = []
    line_totals = {}
    method_counters = []

    def add_method(name, start, lines, ran):
        total = sum(count for _, count in lines)
        missed = 0 if ran else total
        counters = {
            "INSTRUCTION": (missed, total - missed),
            "LINE": (0 if ran else len(lines), len(lines) if ran else 0),
            "COMPLEXITY": (0 if ran else 1, 1 if ran else 0),
            "METHOD": (0 if ran else 1, 1 if ran else 0),
        }
        shown = "&lt;clinit&gt;" if name == "<clinit>" else name
        method_xmls.append(
            f'<method name="{shown}" desc="()V" line="{start}">'
            f"{counter_elements(counters)}</method>"
        )
        for number, count in lines:
            line = line_totals.setdefault(number, [0, 0])
            line[0] += 0 if ran else count
            line[1] += count if ran else 0
        method_counters.append(counters)

    add_method("<clinit>", min(clinit_lines), [(n, 1) for n in clinit_lines], clinit_ran)
    for name, line, instructions, ran in methods:
        add_method(name, line, [(line, instructions)], ran)
    totals = {
        kind: (
            sum(counters[kind][0] for counters in method_counters),
            sum(counters[kind][1] for counters in method_counters),
        )
        for kind in ("INSTRUCTION", "LINE", "COMPLEXITY", "METHOD")
    }
    totals["CLASS"] = (
        (0, 1) if any(counters["INSTRUCTION"][1] for counters in method_counters) else (1, 0)
    )
    shown_totals = counter_elements(totals)
    # A sourcefile carries every counter but CLASS, which is a class-level measure.
    source_totals = counter_elements(
        {kind: value for kind, value in totals.items() if kind != "CLASS"}
    )
    line_xmls = "".join(
        f'<line nr="{number}" mi="{line[0]}" ci="{line[1]}" mb="0" cb="0"/>'
        for number, line in sorted(line_totals.items())
    )
    report = (
        f'<report name="r"><package name="net/grug">'
        f'<class name="net/grug/Outer" sourcefilename="Outer.java">'
        f"{''.join(method_xmls)}{shown_totals}</class>"
        f'<sourcefile name="Outer.java">{line_xmls}{source_totals}</sourcefile>'
        f"{shown_totals}</package>{shown_totals}</report>"
    )
    row = (
        f"core,net.grug,Outer,{totals['INSTRUCTION'][0]},{totals['INSTRUCTION'][1]},0,0,"
        f"{totals['LINE'][0]},{totals['LINE'][1]},{totals['COMPLEXITY'][0]},"
        f"{totals['COMPLEXITY'][1]},{totals['METHOD'][0]},{totals['METHOD'][1]}\n"
    )
    return report, row


class RescueClassInitializersTest(unittest.TestCase):
    def rescue_files(self, counted_xml, everything_xml, rows, class_files):
        with tempfile.TemporaryDirectory() as tmp:
            tmp = Path(tmp)
            classes = tmp / "classes"
            for name, data in class_files.items():
                path = classes / f"{name}.class"
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(data)
            (tmp / "counted.xml").write_text(counted_xml)
            (tmp / "everything.xml").write_text(everything_xml)
            (tmp / "report.csv").write_text(HEADER + rows)
            combine.rescue_class_initializers(
                tmp / "report.csv", tmp / "counted.xml", tmp / "everything.xml", classes
            )
            return (
                (tmp / "report.csv").read_text().replace("\r\n", "\n"),
                ET.parse(tmp / "counted.xml").getroot(),
            )

    def rescue(self, counted, everything, rows):
        seen = {name for name, _, _ in counted} | {name for name, _, _ in everything}
        class_files = {
            f"net/grug/Outer{name}": class_file([1], method_lines=[[2]]) for name in seen
        }
        return self.rescue_files(report_xml(counted), report_xml(everything), rows, class_files)

    def test_counts_an_initializer_only_a_dropped_segment_ran(self):
        out, xml = self.rescue(
            counted=[("$Kind", 9, 2)],
            everything=[("$Kind", 0, 0)],
            rows="core,net.grug,Outer.Kind,13,0,2,0,2,0,2,0,2,0\n",
        )
        # The initializer's 9 instructions, 2 branches, 1 line, complexity and method move to
        # covered; run()'s 4 instructions and its line stay missed.
        self.assertEqual(out, HEADER + "core,net.grug,Outer.Kind,4,9,0,2,1,1,1,1,1,1\n")
        # The XML moves with the CSV, or a passing run uploads a per-line report that says the
        # initializer was missed (#897).
        cls = xml.find("package/class")
        initializer = {
            counter.get("type"): (counter.get("missed"), counter.get("covered"))
            for counter in cls.find("method").findall("counter")
        }
        self.assertEqual(
            initializer,
            {
                "INSTRUCTION": ("0", "9"),
                "BRANCH": ("0", "2"),
                "LINE": ("0", "1"),
                "COMPLEXITY": ("0", "1"),
                "METHOD": ("0", "1"),
            },
        )
        self.assertEqual(
            dict(
                (counter.get("type"), (counter.get("missed"), counter.get("covered")))
                for counter in cls.findall("counter")
            )["CLASS"],
            ("0", "1"),
        )
        line = xml.find("package/sourcefile/line")
        self.assertEqual((line.get("nr"), line.get("mi"), line.get("ci")), ("1", "0", "9"))
        # The report's own totals move by the same amounts: they are sums, not independent.
        totals = {
            counter.get("type"): (counter.get("missed"), counter.get("covered"))
            for counter in xml.findall("counter")
        }
        self.assertEqual(totals["INSTRUCTION"], ("4", "9"))
        self.assertEqual(totals["LINE"], ("1", "1"))
        self.assertEqual(totals["CLASS"], ("0", "1"))

    def test_a_spanning_initializer_moves_every_line_it_owns(self):
        # A static field declared below a method puts its initializer into the same <clinit> on the
        # field's own line, so the initializer's lines 4 and 12 are not adjacent. Guessing the span
        # [4, 4 + lines) moved line 4 and left 12 missed, contradicting the method's LINE counter.
        lines = [4, 12]
        counted_xml, counted_row = shaped_fixture(lines, False, [])
        everything_xml, _ = shaped_fixture(lines, True, [])
        out, xml = self.rescue_files(
            counted_xml, everything_xml, counted_row, {"net/grug/Outer": class_file(lines)}
        )
        self.assertEqual(out, HEADER + "core,net.grug,Outer,0,2,0,0,0,2,0,1,0,1\n")
        covered = {
            line.get("nr"): (line.get("mi"), line.get("ci"))
            for line in xml.findall("package/sourcefile/line")
        }
        self.assertEqual(covered, {"4": ("0", "1"), "12": ("0", "1")})
        initializer = xml.find("package/class/method")
        self.assertEqual(
            dict(
                (counter.get("type"), (counter.get("missed"), counter.get("covered")))
                for counter in initializer.findall("counter")
            )["LINE"],
            ("0", "2"),
        )

    def test_an_initializer_span_does_not_claim_a_method_line_inside_it(self):
        # run() is on line 5, between the initializer's lines 4 and 7, and ran only in the
        # everything report. Guessing the span [4, 4 + 2) moved line 5 too, claiming run()'s code
        # as counted when only another mod's segment ran it.
        lines = [4, 7]
        counted_xml, counted_row = shaped_fixture(lines, False, [("run", 5, 4, False)])
        everything_xml, _ = shaped_fixture(lines, True, [("run", 5, 4, True)])
        out, xml = self.rescue_files(
            counted_xml,
            everything_xml,
            counted_row,
            {"net/grug/Outer": class_file(lines, method_lines=[[5]])},
        )
        self.assertEqual(out, HEADER + "core,net.grug,Outer,4,2,0,0,1,2,1,1,1,1\n")
        covered = {
            line.get("nr"): (line.get("mi"), line.get("ci"))
            for line in xml.findall("package/sourcefile/line")
        }
        self.assertEqual(covered["4"], ("0", "1"))
        self.assertEqual(covered["7"], ("0", "1"))
        self.assertEqual(
            covered["5"], ("4", "0"), "run()'s line stays as the counted report had it"
        )
        methods = {
            method.get("name"): {
                counter.get("type"): (counter.get("missed"), counter.get("covered"))
                for counter in method.findall("counter")
            }
            for method in xml.findall("package/class/method")
        }
        self.assertEqual(methods["run"]["INSTRUCTION"], ("4", "0"))
        self.assertEqual(methods["run"]["LINE"], ("1", "0"))

    def test_a_line_another_method_shares_leaves_the_xml_alone(self):
        # ExtractResponse$Kind's real shape: the enum's initializer and its generated values(),
        # valueOf() and $values() all have code on the declaration's line. Moving that line would
        # count those methods too while their counters stay missed, so the XML is left as the
        # counted report wrote it; the CSV, the gate, still counts the initializer.
        lines = [4, 7]
        counted_xml, counted_row = shaped_fixture(lines, False, [("run", 7, 4, False)])
        everything_xml, _ = shaped_fixture(lines, True, [("run", 7, 4, True)])
        with contextlib.redirect_stdout(io.StringIO()) as log:
            out, xml = self.rescue_files(
                counted_xml,
                everything_xml,
                counted_row,
                {"net/grug/Outer": class_file(lines, method_lines=[[7]])},
            )
        self.assertIn("also hold another method's code", log.getvalue())
        self.assertEqual(out, HEADER + "core,net.grug,Outer,4,2,0,0,1,2,1,1,1,1\n")
        covered = {
            line.get("nr"): (line.get("mi"), line.get("ci"))
            for line in xml.findall("package/sourcefile/line")
        }
        self.assertEqual(covered["4"], ("1", "0"))
        self.assertEqual(covered["7"], ("5", "0"))
        initializer = xml.find("package/class/method")
        self.assertEqual(
            dict(
                (counter.get("type"), (counter.get("missed"), counter.get("covered")))
                for counter in initializer.findall("counter")
            )["INSTRUCTION"],
            ("2", "0"),
        )

    def test_grug_entities_shaped_initializer_moves_every_line_it_owns(self):
        # GrugEntities' real <clinit> line table: fields at 19, 20, 22, a static block at 32, 34,
        # 36, 39, 40, and the field declared at 170. run() is on 24, inside the span a contiguous
        # guess would take from line 19, and ran only in the everything report.
        lines = [19, 20, 22, 32, 34, 36, 39, 40, 170]
        counted_xml, counted_row = shaped_fixture(lines, False, [("run", 24, 4, False)])
        everything_xml, _ = shaped_fixture(lines, True, [("run", 24, 4, True)])
        out, xml = self.rescue_files(
            counted_xml,
            everything_xml,
            counted_row,
            {"net/grug/Outer": class_file(lines, method_lines=[[24]])},
        )
        self.assertEqual(out, HEADER + "core,net.grug,Outer,4,9,0,0,1,9,1,1,1,1\n")
        covered = {
            line.get("nr"): (line.get("mi"), line.get("ci"))
            for line in xml.findall("package/sourcefile/line")
        }
        for number in lines:
            self.assertEqual(covered[str(number)], ("0", "1"), number)
        self.assertEqual(covered["24"], ("4", "0"))

    def test_a_class_without_a_class_file_leaves_its_xml_alone(self):
        # Without the line table there is no safe way to know which lines the initializer owns, so
        # the CSV still counts it (the gate) and the XML stays as it was, consistent with itself.
        lines = [4, 12]
        counted_xml, counted_row = shaped_fixture(lines, False, [])
        everything_xml, _ = shaped_fixture(lines, True, [])
        with contextlib.redirect_stdout(io.StringIO()) as log:
            out, xml = self.rescue_files(counted_xml, everything_xml, counted_row, {})
        self.assertIn("left the XML record of net.grug.Outer untouched", log.getvalue())
        self.assertIn("class file could not be read", log.getvalue())
        self.assertEqual(out, HEADER + "core,net.grug,Outer,0,2,0,0,0,2,0,1,0,1\n")
        initializer = xml.find("package/class/method")
        self.assertEqual(
            dict(
                (counter.get("type"), (counter.get("missed"), counter.get("covered")))
                for counter in initializer.findall("counter")
            )["INSTRUCTION"],
            ("2", "0"),
        )

    def test_leaves_an_initializer_nothing_ran(self):
        rows = "core,net.grug,Outer.Kind,13,0,2,0,2,0,2,0,2,0\n"
        out, _xml = self.rescue(counted=[("$Kind", 9, 2)], everything=[("$Kind", 9, 2)], rows=rows)
        self.assertEqual(out, HEADER + rows)

    def test_leaves_what_the_counted_segments_already_covered(self):
        rows = "core,net.grug,Outer.Kind,4,9,0,2,1,1,1,1,1,1\n"
        out, _xml = self.rescue(counted=[("$Kind", 0, 0)], everything=[("$Kind", 0, 0)], rows=rows)
        self.assertEqual(out, HEADER + rows)

    def test_an_initializer_without_branches_has_no_branch_counter(self):
        out, xml = self.rescue(
            counted=[("", 9, None)],
            everything=[("", 0, None)],
            rows="core,net.grug,Outer,13,0,0,0,2,0,2,0,2,0\n",
        )
        self.assertEqual(out, HEADER + "core,net.grug,Outer,4,9,0,0,1,1,1,1,1,1\n")
        self.assertIsNone(xml.find("package/sourcefile/counter[@type='BRANCH']"))

    def test_ignores_a_class_only_one_report_holds(self):
        rows = "core,net.grug,Outer.Kind,13,0,2,0,2,0,2,0,2,0\n"
        out, _xml = self.rescue(counted=[("$Kind", 9, 2)], everything=[], rows=rows)
        self.assertEqual(out, HEADER + rows)


class CarryOverTest(unittest.TestCase):
    """The --carry-over path of main(): the JaCoCo CLI is stubbed, so only what each runner's
    report is handed is under test, which is exactly what the carry-over changes: the carried exec
    of a runner's test reaches that runner's report, where its loader classes count, and core's,
    which unions every runner's exec data."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        artifacts = self.root / "artifacts"
        for runner in ("core", "1.20.6-forge"):
            (artifacts / f"coverage-exec-{runner}").mkdir(parents=True)
            (artifacts / f"coverage-exec-{runner}" / "000-boot.exec").write_bytes(b"")
            (artifacts / f"coverage-classes-{runner}").mkdir(parents=True)
            (artifacts / f"coverage-classes-{runner}" / "C.class").write_bytes(b"")
        self.artifacts = artifacts
        self.output = self.root / "output"
        self.runner = "1.20.6-forge"
        self.carry_exec = self.root / "coverage.tests.a-Test.grug.exec"
        self.carry_exec.write_bytes(b"")
        self.report_calls = []
        self.csv_row = ""
        # One test gives the report stub a missed initializer that only the carried replay makes
        # run, which is the #897 shape: nothing of this run's tests can make it run.
        self.initializer_rescue = False
        self.replay_exec = None
        self.orig_report = combine.jacoco_report
        self.orig_argv = sys.argv
        self.addCleanup(setattr, sys, "argv", self.orig_argv)
        self.errors = ""

    def fake_report(self, cli, execs, classes, sources, csv_path, xml_path):
        self.report_calls.append((tuple(execs), csv_path))
        if self.initializer_rescue and csv_path.name == "core.csv":
            # The initializer ran in the other mod's segment, which the carried replay holds, and
            # nowhere else: the same shape a real run's dropped data gives the rescue. The class
            # file's line table is what tells the rescue which lines the initializer owns.
            covered = self.replay_exec is not None and self.replay_exec in execs
            row = (
                "core,net.grug,Outer.Kind,0,9,0,0,0,1,0,1,0,1"
                if covered
                else "core,net.grug,Outer.Kind,9,0,0,0,1,0,1,0,1,0"
            )
            csv_path.write_text(HEADER + row + "\n")
            xml_path.write_text(report_xml([("$Kind", 0 if covered else 9, 0)]))
            class_path = classes / "net/grug/Outer$Kind.class"
            class_path.parent.mkdir(parents=True, exist_ok=True)
            class_path.write_bytes(class_file([1], method_lines=[[2]]))
            return
        if csv_path.name == "1.20.6-forge.csv":
            # A loader's own class that the carried-over test alone covers: the loader's report
            # counts it only when it was handed that test's exec, the defect this pins.
            carried = any(path.name == self.carry_exec.name for path in execs)
            row = (
                "1.20.6-forge,net.grug,ForgeAdapter,0,4,0,0,0,0,0,0,0,0"
                if carried
                else "1.20.6-forge,net.grug,ForgeAdapter,4,0,0,0,0,0,0,0,0,0"
            )
            csv_path.write_text(HEADER + row + "\n")
        else:
            csv_path.write_text(HEADER + self.csv_row)
        xml_path.write_text('<report name="r"></report>')

    def run_main(self, *extra_args):
        sys.argv = [
            "combine-coverage.py",
            "--artifacts",
            str(self.artifacts),
            "--jacoco-cli",
            str(self.root / "cli.jar"),
            "--output",
            str(self.output),
            *extra_args,
        ]
        # Patched for this run only: this module's later classes use the real report, and a stub
        # left behind would make their JaCoCo invocations silently do nothing.
        errors = io.StringIO()
        combine.jacoco_report = self.fake_report
        try:
            with contextlib.redirect_stderr(errors):
                return combine.main()
        finally:
            combine.jacoco_report = self.orig_report
            self.errors = errors.getvalue()

    def report_execs(self, name, everything=False):
        return next(
            execs
            for execs, csv_path in self.report_calls
            if csv_path.name == name
            and (csv_path.parent.name == "everything-reports") == everything
        )

    def core_report_execs(self, everything=False):
        return self.report_execs("core.csv", everything)

    def loader_report_execs(self, everything=False):
        return self.report_execs("1.20.6-forge.csv", everything)

    def test_a_carried_exec_counts_for_its_own_runner_and_for_core(self):
        self.assertEqual(
            self.run_main("--carry-over", f"{self.runner}:{self.carry_exec}"),
            0,
        )
        core_execs = [path.name for path in self.core_report_execs()]
        self.assertIn("coverage.tests.a-Test.grug.exec", core_execs)
        self.assertIn("000-boot.exec", core_execs)
        # The loader's report analyses the carried exec against the loader's own classes, which
        # is what makes a loader class the test covered count.
        loader_execs = [path.name for path in self.loader_report_execs()]
        self.assertIn("coverage.tests.a-Test.grug.exec", loader_execs)

    def test_a_carried_exec_of_another_runner_is_not_counted_for_a_loader(self):
        # The test's coverage of a class no other loader holds cannot be analysed by this one.
        self.assertEqual(
            self.run_main("--carry-over", f"core:{self.carry_exec}"),
            0,
        )
        self.assertIn(
            "coverage.tests.a-Test.grug.exec", [path.name for path in self.core_report_execs()]
        )
        self.assertNotIn(
            "coverage.tests.a-Test.grug.exec",
            [path.name for path in self.loader_report_execs()],
        )

    def test_a_carried_exec_is_what_covers_a_loader_class(self):
        # The loader's own class is covered only by the carried-over test: handed to the loader's
        # report, the line is covered and the gate passes; named for another runner, the loader's
        # line is missed and the gate fails, which is what the per-runner split prevents.
        self.assertEqual(
            self.run_main("--carry-over", f"{self.runner}:{self.carry_exec}", "--require-100"), 0
        )
        self.assertEqual(
            self.run_main("--carry-over", f"another-loader:{self.carry_exec}", "--require-100"), 1
        )

    def test_a_missing_carry_over_exec_is_dropped_not_fatal(self):
        missing = self.root / "gone.exec"
        self.assertEqual(self.run_main("--carry-over", f"{self.runner}:{missing}"), 0)
        # A file an artifact rename or expiry left behind fails safe, but the log has to name it:
        # an under-count with no line about the missing file reads like a test that simply ran.
        self.assertIn(f"--carry-over names {missing}", self.errors)
        self.assertIn("is not a file", self.errors)
        self.assertIn("not counted", self.errors)
        for execs, _name in self.report_calls:
            for path in execs:
                self.assertTrue(path.is_file(), path)

    def test_a_carried_other_mod_exec_is_only_the_everything_reports_dropped_data(self):
        # #897: the other mods' replay is the base run's dropped data, which the gate reads only
        # for the class initializer it made run. Handing it to the counted report would count
        # another mod's test as a coverage test that ran.
        other_mods = self.root / "other-mods"
        other_mods.mkdir()
        replay = other_mods / "1.20.6-forge.exec"
        replay.write_bytes(b"")
        self.assertEqual(self.run_main("--carry-over-dropped", f"{self.runner}:{replay}"), 0)
        self.assertNotIn(replay, self.core_report_execs())
        self.assertIn(replay, self.core_report_execs(everything=True))
        self.assertIn(replay, self.loader_report_execs(everything=True))

    def test_a_carried_other_mod_exec_rescues_a_missed_initializer(self):
        # #897, end to end through main: the initializer ran only in another mod's segment of the
        # base run. Without the replay the counted report misses it and the gate fails; with it,
        # the replay reaches only the everything report, the rescue moves the initializer in the
        # counted CSV and XML, and the uploaded report says what the CSV says.
        other_mods = self.root / "other-mods"
        other_mods.mkdir()
        replay = other_mods / "1.20.6-forge.exec"
        replay.write_bytes(b"")
        self.replay_exec = replay
        self.initializer_rescue = True
        # The loader class is covered by its carried test in both runs, so only the initializer
        # can be what the gate counts as missed.
        carried = ("--carry-over", f"{self.runner}:{self.carry_exec}")
        self.assertEqual(self.run_main(*carried, "--require-100"), 1)
        self.assertEqual(
            self.run_main(
                *carried, "--carry-over-dropped", f"{self.runner}:{replay}", "--require-100"
            ),
            0,
        )
        with (self.output / "core.csv").open(newline="") as handle:
            row = next(row for row in csv.DictReader(handle) if row["CLASS"] == "Outer.Kind")
        self.assertEqual((row["INSTRUCTION_MISSED"], row["INSTRUCTION_COVERED"]), ("0", "9"))
        clinit = ET.parse(self.output / "core.xml").getroot().find("package/class/method")
        self.assertEqual(
            [
                (counter.get("type"), counter.get("missed"), counter.get("covered"))
                for counter in clinit.findall("counter")
            ][0],
            ("INSTRUCTION", "0", "9"),
        )

    def test_a_carried_other_mod_exec_counts_for_its_own_loader_and_core(self):
        replay = self.root / "another-loader.exec"
        replay.write_bytes(b"")
        # The loader has a dropped segment of its own, so it gets an everything report at all,
        # which is where another loader's replay must not appear.
        (self.artifacts / "coverage-exec-1.20.6-forge" / "001-jei.tests.x.dropped").write_bytes(b"")
        self.assertEqual(self.run_main("--carry-over-dropped", f"another-loader:{replay}"), 0)
        # Core unions every runner's dropped data, so another loader's replay counts there; a
        # loader's report analyses only the execs recorded against its own classes.
        self.assertIn(replay, self.core_report_execs(everything=True))
        self.assertNotIn(replay, self.loader_report_execs(everything=True))

    def test_a_missing_carry_over_dropped_exec_is_dropped_not_fatal(self):
        missing = self.root / "gone-dropped.exec"
        self.assertEqual(self.run_main("--carry-over-dropped", f"{self.runner}:{missing}"), 0)
        self.assertIn(f"--carry-over-dropped names {missing}", self.errors)
        self.assertIn("is not a file", self.errors)
        self.assertIn("not counted", self.errors)

    def test_a_carry_over_dropped_without_a_runner_is_an_error(self):
        replay = self.root / "replay.exec"
        replay.write_bytes(b"")
        self.assertEqual(self.run_main("--carry-over-dropped", str(replay)), 1)
        self.assertEqual(self.report_calls, [])

    def test_the_report_stub_does_not_outlive_the_run(self):
        # The stub exists to record what each report was handed, and this module's next class runs
        # in the same process: one left patched would make its real JaCoCo invocation a no-op.
        self.assertEqual(self.run_main("--carry-over", f"{self.runner}:{self.carry_exec}"), 0)
        self.assertIs(combine.jacoco_report, self.orig_report)

    def test_a_carry_over_without_a_runner_is_an_error(self):
        # The runner names which report's classes the exec was recorded against, and a spec
        # without one would count a loader's classes nowhere: refuse it rather than guess.
        self.assertEqual(self.run_main("--carry-over", str(self.carry_exec)), 1)
        self.assertEqual(self.report_calls, [])

    def test_the_gate_still_fails_when_the_carry_over_leaves_a_missed_line(self):
        # A carry-over counts coverage, it is not a pass: a missed line still fails the gate.
        self.csv_row = "core,net.grug,Outer,4,0,0,0,1,0,1,0,1,0\n"
        self.assertEqual(
            self.run_main("--carry-over", f"{self.runner}:{self.carry_exec}", "--require-100"), 1
        )

    def test_the_gate_passes_when_the_carry_over_covers_the_last_line(self):
        self.csv_row = "core,net.grug,Outer,0,4,0,0,0,1,0,1,0,1\n"
        self.assertEqual(
            self.run_main("--carry-over", f"{self.runner}:{self.carry_exec}", "--require-100"),
            0,
        )


class ServerExecTest(unittest.TestCase):
    """The dedicated server's exec data (#1027): a server-exec-<loader> artifact is appended to that
    loader's exec list, so the one report over that loader's classes unions the client run and the
    server run. A separate report would be summed with the client's by sum_csvs, which adds the
    missed counts, so the same class would be counted twice and its misses twice over.

    The report is stubbed, so these cases say what reaches each report and how many reports a runner
    gets. They cannot say which of an exec file's classes JaCoCo matches: a class whose bytes differ
    from the staged ones is dropped by the real CLI, which is why a server's own loader classes
    count only on the two legs that run the staged dev classes."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.artifacts = self.root / "artifacts"
        for runner in ("core", "1.20.6-forge", "a1.1.2_01-ornithe"):
            (self.artifacts / f"coverage-exec-{runner}").mkdir(parents=True)
            (self.artifacts / f"coverage-exec-{runner}" / "000-boot.exec").write_bytes(b"")
            (self.artifacts / f"coverage-classes-{runner}").mkdir(parents=True)
            (self.artifacts / f"coverage-classes-{runner}" / "C.class").write_bytes(b"")
        self.output = self.root / "output"
        self.report_calls = []
        self.log = ""
        self.orig_report = combine.jacoco_report
        self.orig_argv = sys.argv
        self.addCleanup(setattr, sys, "argv", self.orig_argv)

    def fake_report(self, cli, execs, classes, sources, csv_path, xml_path):
        self.report_calls.append((tuple(execs), csv_path))
        # One class per runner, so a runner reported twice shows up as a doubled row in the combined
        # CSV rather than as a row two runners' coverage of one class would also give.
        names = {
            "core.csv": ("core", "CoreReached"),
            "a1.1.2_01-ornithe.csv": ("a1.1.2_01-ornithe", "AlphaReached"),
        }
        name, cls = names.get(csv_path.name, ("1.20.6-forge", "ServerReached"))
        csv_path.write_text(HEADER + f"{name},net.grug,{cls},4,0,0,0,1,0,1,0,1,0\n")
        xml_path.write_text('<report name="r"></report>')

    def run_main(self, *extra_args):
        sys.argv = [
            "combine-coverage.py",
            "--artifacts",
            str(self.artifacts),
            "--jacoco-cli",
            str(self.root / "cli.jar"),
            "--output",
            str(self.output),
            *extra_args,
        ]
        # Patched for this run only: this module's other classes use the real report.
        combine.jacoco_report = self.fake_report
        captured = io.StringIO()
        try:
            with contextlib.redirect_stdout(captured):
                status = combine.main()
        finally:
            combine.jacoco_report = self.orig_report
            self.log = captured.getvalue()
        return status

    def report_execs(self, name):
        return next(execs for execs, csv_path in self.report_calls if csv_path.name == name)

    def combined_rows(self):
        with (self.output / "combined.csv").open(newline="") as handle:
            return list(csv.DictReader(handle))

    def server_exec(self, runner="1.20.6-forge"):
        directory = self.artifacts / f"server-exec-{runner}"
        directory.mkdir(parents=True, exist_ok=True)
        exec_file = directory / "004-coverage.tests.use_block_effects-Test.grug.exec"
        exec_file.write_bytes(b"")
        return exec_file

    def test_a_loader_without_server_data_keeps_only_its_client_run(self):
        # Another leg recorded data and this one did not, which is what a leg whose server could not
        # attach its agent looks like. The artifact that is there is appended to the runner it names
        # and to core, and the runner with none keeps exactly its client's exec.
        other = self.server_exec("a1.1.2_01-ornithe")
        # An Ornithe server's classes come from its layer jar (#169): one that holds the client's
        # own class moves nothing.
        layer = self.artifacts / "layer-a1.1.2_01-ornithe"
        layer.mkdir()
        with zipfile.ZipFile(layer / "g.jar", "w") as jar:
            jar.writestr("C.class", b"")
        self.assertEqual(self.run_main(), 0)
        self.assertEqual(
            [path.name for path in self.report_execs("1.20.6-forge.csv")], ["000-boot.exec"]
        )
        # The Ornithe runner reads a filtered copy of the server's exec (#169).
        self.assertTrue(
            any(p.name.endswith(other.name) for p in self.report_execs("a1.1.2_01-ornithe.csv"))
        )
        self.assertIn(other, self.report_execs("core.csv"))
        self.assertIn("appending 1 dedicated-server exec file(s) to a1.1.2_01-ornithe", self.log)
        # Nothing is appended for the leg that recorded nothing, and no line claims otherwise.
        self.assertNotIn("to 1.20.6-forge's report", self.log)

    def test_a_failing_server_only_measurement_leaves_the_gate_verdict_alone(self):
        (self.artifacts / "coverage-classes-1.20.6-forge" / "ServerForgeAdapter.class").write_bytes(
            b"x"
        )
        exec_file = self.server_exec()
        self.assertEqual(exec_file.exists(), True)
        reports = self.fake_report

        def report(cli, execs, classes, sources, csv_path, xml_path):
            if csv_path.name == "measure.csv":
                raise RuntimeError("jacoco broke")
            return reports(cli, execs, classes, sources, csv_path, xml_path)

        self.fake_report = report
        self.assertEqual(self.run_main(), 0)
        self.assertIn(
            "server-only 1.20.6-forge: not measured: RuntimeError: jacoco broke", self.log
        )
        self.assertIn("combined instruction coverage", self.log)

    def test_a_server_exec_is_appended_to_its_loader_and_to_core(self):
        exec_file = self.server_exec()
        self.assertEqual(self.run_main(), 0)
        # The loader's own report reads its classes against both runs, which is what makes a
        # server-only class of that loader measurable at all.
        self.assertEqual(
            self.report_execs("1.20.6-forge.csv"),
            (self.artifacts / "coverage-exec-1.20.6-forge" / "000-boot.exec", exec_file),
        )
        # Core unions every runner's exec data, so the server's coverage of core's classes counts
        # there too, as the client's does.
        self.assertIn(exec_file, self.report_execs("core.csv"))

    def test_the_same_exec_reaches_one_report_and_counts_once(self):
        # A copy of the client's own boot, which is the shape a leg uploads when its server and its
        # client record the same core classes: both files reach the loader's one report, where
        # JaCoCo merges them by class id instead of adding their counts, and sum_csvs reads one CSV
        # for the runner. A second report over the same classes would add its miss to the first's,
        # so this class would read as 8 missed instead of 4.
        server = self.server_exec()
        (server.parent / "000-boot.exec").write_bytes(
            (self.artifacts / "coverage-exec-1.20.6-forge" / "000-boot.exec").read_bytes()
        )
        self.assertEqual(self.run_main(), 0)
        self.assertEqual(len(self.report_calls), 3)
        loader_execs = self.report_execs("1.20.6-forge.csv")
        self.assertIn(server.parent / "000-boot.exec", loader_execs)
        self.assertIn(self.artifacts / "coverage-exec-1.20.6-forge" / "000-boot.exec", loader_execs)
        rows = [row for row in self.combined_rows() if row["CLASS"] == "ServerReached"]
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["INSTRUCTION_MISSED"], "4")

    def test_a_server_dropped_segment_reaches_the_rescue_input(self):
        # The server writes the other mods' segments as .dropped, and the class initializer rescue
        # reads them as the second report's extra input (#1309): globbing only *.exec left them out.
        server = self.server_exec()
        dropped = server.parent / "005-other.tests.x-Test.grug.dropped"
        dropped.write_bytes(b"")
        self.assertEqual(self.run_main(), 0)
        everything = [
            execs
            for execs, csv_path in self.report_calls
            if csv_path.parent.name == "everything-reports" and csv_path.stem == "1.20.6-forge"
        ]
        self.assertEqual(len(everything), 1)
        self.assertIn(dropped, everything[0])
        self.assertIn(server, everything[0])

    def test_a_server_only_class_is_covered_by_the_server_exec_alone(self):
        # A class only the dedicated server loads (1.2.5's Grug125ServerAdapter, staged from the
        # server jar by coverageClasses, #1324) has hits in the server exec and none in the
        # client's. The stub reports it covered only when the server's exec reaches the report, so
        # the 100% gate passes through the appended exec and through nothing else.
        server = self.server_exec()

        def report(cli, execs, classes, sources, csv_path, xml_path):
            self.report_calls.append((tuple(execs), csv_path))
            # Core and the other runners are fully covered, so only ServerOnly decides the gate.
            full = csv_path.name != "1.20.6-forge.csv" or server in execs
            missed, covered = (0, 4) if full else (4, 0)
            csv_path.write_text(
                HEADER + f"{csv_path.stem},net.grug,ServerOnly,{missed},{covered},0,0,1,0,1,0,1,0\n"
            )
            xml_path.write_text('<report name="r"></report>')
            return []

        self.fake_report = report
        self.assertEqual(self.run_main("--require-100"), 0)
        rows = [
            row
            for row in self.combined_rows()
            if row["CLASS"] == "ServerOnly" and row["GROUP"] == "1.20.6-forge"
        ]
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["INSTRUCTION_COVERED"], "4")

    def test_the_classes_the_server_data_cannot_match_are_printed_per_runner(self):
        self.server_exec()

        def report(cli, execs, classes, sources, csv_path, xml_path):
            self.report_calls.append((tuple(execs), csv_path))
            csv_path.write_text(HEADER)
            xml_path.write_text('<report name="r"></report>')
            return (
                ["net.grug.Grug125Adapter", "net.grug.GrugPacketRegister"]
                if (csv_path.name == "1.20.6-forge.csv")
                else []
            )

        self.fake_report = report
        self.assertEqual(self.run_main(), 0)
        self.assertIn(
            "1.20.6-forge: exec data of 2 class(es) does not match the staged class bytes", self.log
        )
        self.assertIn("net.grug.Grug125Adapter, net.grug.GrugPacketRegister", self.log)
        self.assertNotIn("core: exec data", self.log)

    def test_unmatched_classes_are_parsed_from_the_cli_warnings(self):
        text = (
            "[WARN] Execution data for class net/grug/A does not match.\n"
            "[WARN] Execution data for class net/grug/A does not match.\n"
            "[INFO] Analyzing 3 classes.\n"
        )
        self.assertEqual(combine.DOES_NOT_MATCH.findall(text), ["net/grug/A", "net/grug/A"])

    def test_a_failing_jacoco_run_prints_its_output_before_it_raises(self):
        failed = subprocess.CompletedProcess(
            ["java"], 1, stdout="[ERROR] Exception while analyzing net/grug/A\n"
        )
        out = io.StringIO()
        with (
            unittest.mock.patch.object(combine.subprocess, "run", return_value=failed),
            contextlib.redirect_stdout(out),
            self.assertRaises(subprocess.CalledProcessError),
        ):
            combine.jacoco_report(
                Path("cli.jar"), [Path("a.exec")], Path("classes"), [], Path("o.csv"), Path("o.xml")
            )

        self.assertIn("Exception while analyzing net/grug/A", out.getvalue())


def exec_bytes(*names, ids=None):
    """A JaCoCo exec file holding one class block per name: the writer's header, a session, and
    for each class a long id, the UTF name and a 10 probe array (a count and two packed bytes).

    The id is the class's index unless ids names one, which a test that checks the recorded id
    against real class bytes needs."""
    data = bytearray(b"\x01\xc0\xc0\x10\x07")
    session = b"s"
    data += b"\x10" + len(session).to_bytes(2, "big") + session + bytes(16)
    for index, name in enumerate(names):
        raw = name.encode()
        recorded = index if ids is None else ids[name]
        data += b"\x11" + recorded.to_bytes(8, "big") + len(raw).to_bytes(2, "big") + raw
        data += bytes([10, 0b10101010, 0b11])
    return bytes(data)


class ServerClassSetTest(unittest.TestCase):
    """The Ornithe dedicated server runs the remapped layer jar, whose bytes differ from the client's
    dev classes, so its exec data cannot match the client set (#169). A class only the server ran is
    analysed from the layer jar against the server's exec data; one both ran stays the client's."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def layer_jar(self, classes):
        jar = self.root / "layer.jar"
        with zipfile.ZipFile(jar, "w") as archive:
            archive.writestr("fabric.mod.json", "{}")
            for name, body in classes.items():
                archive.writestr(name + ".class", body)
        return jar

    def client_tree(self, classes):
        tree = self.root / "client-classes"
        for name, body in classes.items():
            target = tree / (name + ".class")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(body)
        return tree

    def test_exec_blocks_round_trip_and_name_every_class(self):
        data = exec_bytes("net/A", "net/B$C")
        blocks = list(combine.exec_blocks(data))
        self.assertEqual([name for _, name, _ in blocks], [None, None, "net/A", "net/B$C"])
        self.assertEqual(b"".join(raw for _, _, raw in blocks), data)

    def test_an_unknown_block_is_an_error_rather_than_a_silent_truncation(self):
        with self.assertRaises(ValueError):
            list(combine.exec_blocks(b"\x01\xc0\xc0\x10\x07\x77"))

    def test_exec_without_drops_only_the_named_classes(self):
        source = self.root / "a.exec"
        source.write_bytes(exec_bytes("net/A", "net/B", "net/C"))
        [filtered] = combine.exec_without([source], {"net/B"}, self.root / "out")
        self.assertEqual(combine.exec_class_names([filtered]), {"net/A", "net/C"})
        self.assertEqual(combine.exec_class_names([source]), {"net/A", "net/B", "net/C"})

    def test_the_set_is_split_by_bytes_and_by_whether_the_client_ran_the_class(self):
        client = self.client_tree(
            {
                "net/Same": b"1",
                "net/ServerOnly": b"client bytes",
                "net/Both": b"client bytes",
                "net/ClientOnly": b"3",
            }
        )
        jar = self.layer_jar(
            {
                "net/Same": b"1",
                "net/ServerOnly": b"server bytes",
                "net/Both": b"server bytes",
                "net/ServerOnly$Nested": b"n",
                "GrugItem": b"excluded by name",
            }
        )
        client_dir, server_dir, moved, stayed = combine.server_class_set(
            jar,
            client,
            {"net/Both", "net/Same"},
            {"net/Both", "net/Same"},
            {"net/Both", "net/ServerOnly"},
            set(),
            self.root / "work",
        )
        self.assertEqual(moved, ["net/ServerOnly", "net/ServerOnly$Nested"])
        self.assertEqual(stayed, {"net/Both"})
        server_files = sorted(p.relative_to(server_dir).as_posix() for p in server_dir.rglob("*"))
        self.assertEqual(
            [f for f in server_files if f.endswith(".class")],
            ["net/ServerOnly$Nested.class", "net/ServerOnly.class"],
        )
        self.assertEqual((server_dir / "net/ServerOnly.class").read_bytes(), b"server bytes")
        client_files = sorted(
            p.relative_to(client_dir).as_posix() for p in client_dir.rglob("*.class")
        )
        self.assertEqual(client_files, ["net/Both.class", "net/ClientOnly.class", "net/Same.class"])
        self.assertEqual((client_dir / "net/Both.class").read_bytes(), b"client bytes")

    def test_a_unit_test_does_not_claim_a_class_the_dedicated_server_owns(self):
        client = self.client_tree({"net/Cursor": b"client bytes", "net/Touched": b"client bytes"})
        jar = self.layer_jar({"net/Cursor": b"server bytes", "net/Touched": b"server bytes"})
        # test.exec names both classes and the client game ran neither, but only Cursor is one of
        # the dedicated server's own: the server's data is the measurement to count.
        client_dir, server_dir, moved, stayed = combine.server_class_set(
            jar,
            client,
            {"net/Cursor", "net/Touched"},
            set(),
            {"net/Cursor", "net/Touched"},
            {"Cursor"},
            self.root / "work",
        )
        self.assertEqual(moved, ["net/Cursor"])
        self.assertEqual(stayed, {"net/Touched"})
        self.assertFalse((client_dir / "net/Cursor.class").exists())
        self.assertEqual((server_dir / "net/Cursor.class").read_bytes(), b"server bytes")
        self.assertTrue((client_dir / "net/Touched.class").is_file())

    def test_a_unit_test_keeps_a_class_neither_the_client_nor_the_server_owns(self):
        client = self.client_tree({"net/Touched": b"client bytes"})
        jar = self.layer_jar({"net/Touched": b"server bytes"})
        # The dedicated server ran the class but it is not one of its own, so the unit test's data
        # on the client's bytes is what counts and the class stays the client's.
        client_dir, _server_dir, moved, stayed = combine.server_class_set(
            jar,
            client,
            {"net/Touched"},
            set(),
            {"net/Touched"},
            set(),
            self.root / "work",
        )
        self.assertEqual(moved, [])
        self.assertEqual(stayed, {"net/Touched"})
        self.assertTrue((client_dir / "net/Touched.class").is_file())

    def test_a_class_the_client_game_ran_stays_the_clients_even_when_the_server_owns_it(self):
        client = self.client_tree({"net/Both": b"client bytes"})
        jar = self.layer_jar({"net/Both": b"server bytes"})
        client_dir, _server_dir, moved, stayed = combine.server_class_set(
            jar,
            client,
            {"net/Both"},
            {"net/Both"},
            {"net/Both"},
            {"Both"},
            self.root / "work",
        )
        self.assertEqual(moved, [])
        self.assertEqual(stayed, {"net/Both"})
        self.assertTrue((client_dir / "net/Both.class").is_file())


class OrnitheServerSetMainTest(unittest.TestCase):
    """main() reports an Ornithe runner twice when its layer jar and server exec are there: the
    client set with the client exec and the server's data for classes it can match, and the server
    set with the server's exec alone, and the two CSVs are summed."""

    def test_the_server_set_is_reported_apart_and_the_client_set_gets_no_unmatchable_data(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            artifacts = root / "artifacts"
            adapter = "net/grug/minecraft/ornithe/ServerOrnitheAdapter"
            for runner in ("core", "a1.1.2_01-ornithe"):
                (artifacts / f"coverage-exec-{runner}").mkdir(parents=True)
                (artifacts / f"coverage-classes-{runner}").mkdir(parents=True)
            client_exec = artifacts / "coverage-exec-a1.1.2_01-ornithe" / "000-boot.exec"
            client_exec.write_bytes(exec_bytes("net/Both"))
            # The loader's JUnit run loads the dedicated server's own adapter with the client's dev
            # bytes, which the client game never does, so its data must not claim the class: the
            # server's own report is the measurement that counts (#1850).
            (artifacts / "coverage-exec-a1.1.2_01-ornithe" / "test.exec").write_bytes(
                exec_bytes(adapter)
            )
            (artifacts / "coverage-exec-core" / "000-boot.exec").write_bytes(b"")
            (artifacts / "coverage-classes-core" / "C.class").write_bytes(b"")
            classes = artifacts / "coverage-classes-a1.1.2_01-ornithe"
            (classes / "net").mkdir()
            (classes / "net" / "Both.class").write_bytes(b"client")
            (classes / "net" / "grug" / "minecraft" / "ornithe").mkdir(parents=True)
            (classes / adapter).with_suffix(".class").write_bytes(b"client")
            server = artifacts / "server-exec-a1.1.2_01-ornithe"
            server.mkdir()
            (server / "000-boot.exec").write_bytes(exec_bytes("net/Both", adapter))
            layer = artifacts / "layer-a1.1.2_01-ornithe"
            layer.mkdir()
            with zipfile.ZipFile(layer / "grug-a1.1.2_01-ornithe.jar", "w") as archive:
                archive.writestr("net/Both.class", b"server")
                archive.writestr(adapter + ".class", b"server")

            calls = []

            def report(cli, execs, class_dir, sources, csv_path, xml_path):
                calls.append(
                    (
                        csv_path.name,
                        sorted(p.name for p in class_dir.rglob("*.class")),
                        [combine.exec_class_names([p]) for p in execs if p.stat().st_size],
                    )
                )
                csv_path.write_text(HEADER + f"{csv_path.stem},net,X,0,4,0,0,1,0,1,0,1,0\n")
                xml_path.write_text('<report name="r"></report>')
                return []

            argv = sys.argv
            original = combine.jacoco_report
            combine.jacoco_report = report
            sys.argv = [
                "combine-coverage.py",
                "--artifacts",
                str(artifacts),
                "--jacoco-cli",
                str(root / "cli.jar"),
                "--output",
                str(root / "output"),
                "--require-100",
            ]
            out = io.StringIO()
            try:
                with contextlib.redirect_stdout(out):
                    self.assertEqual(combine.main(), 0)
            finally:
                combine.jacoco_report = original
                sys.argv = argv

            by_name = {name: (files, names) for name, files, names in calls}
            self.assertEqual(by_name["a1.1.2_01-ornithe.csv"][0], ["Both.class"])
            # The client set's report has no adapter class to match, so the server's data for it is
            # dropped there; the server set is where it is counted.
            self.assertEqual(
                by_name["a1.1.2_01-ornithe.csv"][1],
                [{"net/Both"}, {adapter}, {adapter}],
            )
            self.assertEqual(
                by_name["a1.1.2_01-ornithe-server.csv"][0], ["ServerOrnitheAdapter.class"]
            )
            self.assertEqual(by_name["a1.1.2_01-ornithe-server.csv"][1], [{"net/Both", adapter}])
            self.assertIn("1 class(es) only the dedicated server ran", out.getvalue())
            self.assertTrue((root / "output" / "a1.1.2_01-ornithe-server.csv").is_file())


class OrnitheServerSetEdgeTest(unittest.TestCase):
    """The absent-layer, layer-only and nothing-moved cases of the Ornithe server set (#169)."""

    def run_case(self, with_layer, layer_classes, client_classes):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        root = Path(tmp.name)
        artifacts = root / "artifacts"
        runner = "a1.1.2_01-ornithe"
        for name in ("core", runner):
            (artifacts / f"coverage-exec-{name}").mkdir(parents=True)
            (artifacts / f"coverage-classes-{name}").mkdir(parents=True)
            (artifacts / f"coverage-exec-{name}" / "000-boot.exec").write_bytes(b"")
        (artifacts / "coverage-classes-core" / "C.class").write_bytes(b"")
        classes = artifacts / f"coverage-classes-{runner}"
        for name, body in client_classes.items():
            (classes / (name + ".class")).write_bytes(body)
        server = artifacts / f"server-exec-{runner}"
        server.mkdir()
        (server / "000-boot.exec").write_bytes(exec_bytes("A"))
        if with_layer:
            (artifacts / f"layer-{runner}").mkdir()
            with zipfile.ZipFile(artifacts / f"layer-{runner}" / "g.jar", "w") as jar:
                for name, body in layer_classes.items():
                    jar.writestr(name + ".class", body)
        calls = []

        def report(cli, execs, class_dir, sources, csv_path, xml_path):
            calls.append(csv_path.name)
            csv_path.write_text(HEADER + f"{csv_path.stem},net,X,0,4,0,0,1,0,1,0,1,0\n")
            xml_path.write_text('<report name="r"></report>')
            return []

        argv, original = sys.argv, combine.jacoco_report
        combine.jacoco_report = report
        sys.argv = [
            "combine-coverage.py",
            "--artifacts",
            str(artifacts),
            "--jacoco-cli",
            str(root / "cli.jar"),
            "--output",
            str(root / "output"),
        ]
        err = io.StringIO()
        try:
            with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(err):
                code = combine.main()
        finally:
            combine.jacoco_report, sys.argv = original, argv
        return code, calls, err.getvalue()

    def test_server_exec_without_a_layer_jar_fails_loudly(self):
        code, calls, err = self.run_case(False, {}, {"A": b"c"})
        self.assertEqual(code, 1)
        self.assertIn("no layer-a1.1.2_01-ornithe artifact", err)
        self.assertEqual(calls, [])

    def test_a_class_only_the_layer_jar_has_is_reported_from_the_server_set(self):
        code, calls, _ = self.run_case(True, {"A": b"s"}, {"B": b"c"})
        self.assertEqual(code, 0)
        self.assertIn("a1.1.2_01-ornithe-server.csv", calls)

    def test_an_identical_layer_moves_nothing_and_reports_no_second_set(self):
        code, calls, _ = self.run_case(True, {"A": b"c"}, {"A": b"c"})
        self.assertEqual(code, 0)
        self.assertNotIn("a1.1.2_01-ornithe-server.csv", calls)


class BaseServerExecCarryOverTest(unittest.TestCase):
    """The base run's server-exec artifacts count for a runner whose own run uploaded none, so a
    diff that runs no dedicated leg keeps the last recording (#1602)."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def base(self, **runners):
        for runner, names in runners.items():
            directory = self.root / f"server-exec-{runner}"
            directory.mkdir(parents=True)
            (directory / "a.exec").write_bytes(exec_bytes(*names))
        return combine.base_server_exec(self.root)

    def test_no_leg_ran_so_the_base_data_is_taken(self):
        base = self.base(a=["net/A"])
        taken, lines = combine.carry_over_server_exec({"a": {"classes": Path("c")}}, base)
        self.assertEqual(list(taken), ["a"])
        self.assertIn("carrying over 1", lines[0])

    def test_a_leg_that_ran_keeps_its_own_data_and_nothing_is_carried(self):
        base = self.base(a=["net/A"])
        runners = {"a": {"classes": Path("c"), "server_exec": [Path("own.exec")]}}
        taken, lines = combine.carry_over_server_exec(runners, base)
        self.assertEqual(taken, {})
        self.assertIn("own leg uploaded", lines[0])

    def test_a_base_without_server_exec_carries_nothing_and_says_so(self):
        for directory in (None, self.root / "missing", self.root):
            taken, lines = combine.carry_over_server_exec(
                {"a": {"classes": Path("c")}}, combine.base_server_exec(directory)
            )
            self.assertEqual(taken, {})
            self.assertIn("base run has none", lines[0])

    def test_a_base_directory_of_other_artifacts_or_empty_ones_is_no_server_exec(self):
        (self.root / "coverage-exec-core").mkdir()
        (self.root / "server-exec-a").mkdir()
        self.assertEqual(combine.base_server_exec(self.root), {})

    def test_a_runner_this_run_lacks_is_not_carried(self):
        base = self.base(gone=["net/A"])
        taken, lines = combine.carry_over_server_exec({}, base)
        self.assertEqual(taken, {})
        self.assertIn("no classes", lines[0])

    def test_dropped_files_travel_with_the_exec_files(self):
        self.base(a=["net/A"])
        (self.root / "server-exec-a" / "b.dropped").write_bytes(exec_bytes("net/B"))
        taken, _ = combine.carry_over_server_exec(
            {"a": {"classes": Path("c")}}, combine.base_server_exec(self.root)
        )
        self.assertEqual([p.name for p in taken["a"][1]], ["b.dropped"])

    def test_ids_that_no_longer_match_are_named_and_only_the_carried_ones(self):
        base = self.base(a=["net/A", "net/B"])
        stale = combine.carried_unmatched(["net/B", "net/Own"], base["a"][0])
        self.assertEqual(stale, ["net/B"])
        self.assertEqual(combine.carried_unmatched([], base["a"][0]), [])

    def test_an_ornithe_runner_with_a_layer_jar_takes_the_carried_data_as_its_server_exec(self):
        base = self.base(**{"a1.1.2_01-ornithe": ["net/A"], "1.20.6-forge": ["net/B"]})
        layer = Path("layer.jar")
        runners = {
            "a1.1.2_01-ornithe": {"classes": Path("c"), "layer_jar": layer},
            "1.20.6-forge": {"classes": Path("c")},
        }
        taken, _ = combine.carry_over_server_exec(runners, base)
        combine.apply_carried_server_exec(runners, taken)
        ornithe = runners["a1.1.2_01-ornithe"]
        self.assertEqual(ornithe["server_exec"], base["a1.1.2_01-ornithe"][0])
        self.assertEqual(ornithe["exec"], base["a1.1.2_01-ornithe"][0])
        forge = runners["1.20.6-forge"]
        self.assertEqual(forge["exec"], base["1.20.6-forge"][0])
        self.assertNotIn("server_exec", forge)

    def test_an_ornithe_runner_without_its_own_layer_jar_is_analysed_from_the_base_legs_jar(self):
        # A pull request that ran no dedicated leg has no layer job, so the carried data was
        # recorded against bytes only the base leg's jar has (#1674).
        base = self.base(**{"a1.1.2_01-ornithe": ["net/A"], "1.20.6-forge": ["net/B"]})
        jar_dir = self.root / "server-layer-a1.1.2_01-ornithe"
        jar_dir.mkdir()
        (jar_dir / "grug-a1.1.2_01-ornithe.jar").write_bytes(b"jar")
        (self.root / "server-layer-empty").mkdir()
        layers = combine.base_server_layers(self.root)
        self.assertEqual(list(layers), ["a1.1.2_01-ornithe"])
        runners = {
            "a1.1.2_01-ornithe": {"classes": Path("c")},
            "1.20.6-forge": {"classes": Path("c")},
        }
        taken, _ = combine.carry_over_server_exec(runners, base)
        combine.apply_carried_server_exec(runners, taken, layers)
        ornithe = runners["a1.1.2_01-ornithe"]
        self.assertEqual(ornithe["layer_jar"], layers["a1.1.2_01-ornithe"])
        self.assertEqual(ornithe["server_exec"], base["a1.1.2_01-ornithe"][0])
        self.assertNotIn("layer_jar", runners["1.20.6-forge"])

    def test_a_runner_with_its_own_layer_jar_keeps_it(self):
        base = self.base(**{"a1.1.2_01-ornithe": ["net/A"]})
        own = Path("own.jar")
        runners = {"a1.1.2_01-ornithe": {"classes": Path("c"), "layer_jar": own}}
        taken, _ = combine.carry_over_server_exec(runners, base)
        combine.apply_carried_server_exec(runners, taken, {"a1.1.2_01-ornithe": Path("base.jar")})
        self.assertEqual(runners["a1.1.2_01-ornithe"]["layer_jar"], own)

    def test_no_base_directory_has_no_layers(self):
        self.assertEqual(combine.base_server_layers(None), {})
        self.assertEqual(combine.base_server_layers(self.root / "missing"), {})

    def test_an_ornithe_runner_without_a_layer_jar_keeps_the_plain_append(self):
        base = self.base(**{"b1.7.3-ornithe": ["net/A"]})
        runners = {"b1.7.3-ornithe": {"classes": Path("c")}}
        taken, _ = combine.carry_over_server_exec(runners, base)
        combine.apply_carried_server_exec(runners, taken)
        self.assertNotIn("server_exec", runners["b1.7.3-ornithe"])
        self.assertEqual(runners["b1.7.3-ornithe"]["exec"], base["b1.7.3-ornithe"][0])


class ServerOnlyMeasurementTest(unittest.TestCase):
    """The twenty-one server-only classes are excluded from every report, so the coverage job
    measures them apart: the annotation is renamed in a copy of the bytes, the exec data is cut to
    those classes and rewritten to the renamed bytes' ids, and each class's missed count is printed
    (#1600). The measurement is not a gate input."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.orig_report = combine.jacoco_report
        self.addCleanup(setattr, combine, "jacoco_report", self.orig_report)

    def class_tree(self, classes):
        tree = self.root / "classes"
        for name, body in classes.items():
            target = tree / (name + ".class")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(body)
        return tree

    def test_the_annotation_is_renamed_without_changing_the_length(self):
        body = b"\x01Lnet/grug/minecraft/grug/GrugGenerated;\x02 a reason"
        patched = combine.unmask_generated(body)
        self.assertEqual(len(patched), len(body))
        self.assertNotIn(b"Generated", patched)
        self.assertEqual(combine.unmask_generated(b"plain"), b"plain")
        self.assertNotEqual(combine.class_id(body), combine.class_id(patched))

    def test_the_class_id_is_the_jacoco_crc64(self):
        # A real class and the id JaCoCo wrote for it: net/grug/minecraft/forge/GrugForgeDevMod from
        # coverage-classes-1.20.6-forge of build.yml dispatch 45053541096, whose coverage-exec-
        # 1.20.6-forge/000-boot.exec holds the block for it under the id 8816ffa12e20a3af.
        data = bytes.fromhex(
            ""
            "cafebabe0000004100140a000200030700040c000500060100296e65742f677275672f6d696e656372616674"
            "2f626f6f7473747261702f47727567466f7267654d6f640100063c696e69743e010003282956070008010028"
            "6e65742f677275672f6d696e6563726166742f666f7267652f47727567466f7267654465764d6f6401000443"
            "6f646501000f4c696e654e756d6265725461626c650100124c6f63616c5661726961626c655461626c650100"
            "047468697301002a4c6e65742f677275672f6d696e6563726166742f666f7267652f47727567466f72676544"
            "65764d6f643b01000a536f7572636546696c6501001447727567466f7267654465764d6f642e6a6176610100"
            "1952756e74696d6556697369626c65416e6e6f746174696f6e730100234c6e65742f6d696e65637261667466"
            "6f7267652f666d6c2f636f6d6d6f6e2f4d6f643b01000576616c756501000467727567002100070002000000"
            "000001000100050006000100090000002f00010001000000052ab70001b100000002000a0000000600010000"
            "000e000b0000000c000100000005000c000d00000002000e00000002000f00100000000b0001001100010012"
            "730013"
        )
        self.assertEqual(len(data), 443)
        self.assertEqual(combine.class_id(data), 0x8816FFA12E20A3AF)
        self.assertEqual(combine.class_id(b""), 0)

    def test_the_exec_is_cut_to_the_named_classes_under_their_new_ids(self):
        source = self.root / "a.exec"
        source.write_bytes(exec_bytes("net/A", "net/B", "net/C"))
        [cut] = combine.exec_with_ids(
            [source], {"net/B": (1, 0x1122334455667788)}, self.root / "out"
        )
        blocks = [(name, raw) for _, name, raw in combine.exec_blocks(cut.read_bytes())]
        self.assertEqual([name for name, _ in blocks], [None, None, "net/B"])
        self.assertEqual(blocks[2][1][1:9], bytes.fromhex("1122334455667788"))

    def test_a_block_recorded_against_other_class_bytes_is_dropped_and_counted(self):
        source = self.root / "a.exec"
        source.write_bytes(exec_bytes("net/A", "net/B"))
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            [cut] = combine.exec_with_ids(
                [source],
                {"net/A": (7, 0x11), "net/B": (1, 0x22)},
                self.root / "out",
            )
        # A was recorded against id 0, not the 7 the class bytes this run has give it, so its
        # probes are not counted against those bytes; B's id matches and is rewritten.
        self.assertEqual(combine.exec_class_names([cut]), {"net/B"})
        self.assertIn("dropped 1 class block", out.getvalue())

    def test_the_report_runs_over_the_renamed_copies_of_the_wanted_classes_only(self):
        tree = self.class_tree(
            {
                "net/x/GrugServerRun": b"Lx/GrugGenerated;",
                "net/x/GrugServerRun$Inner": b"inner",
                "net/x/Unrelated": b"Lx/GrugGenerated;",
            }
        )
        source = self.root / "a.exec"
        source.write_bytes(
            exec_bytes(
                "net/x/GrugServerRun",
                "net/x/Unrelated",
                ids={
                    "net/x/GrugServerRun": combine.class_id(b"Lx/GrugGenerated;"),
                    "net/x/Unrelated": 0,
                },
            )
        )
        seen_calls = []

        def report(cli, execs, classes, sources, csv_path, xml_path):
            seen_calls.append(
                (
                    sorted(p.relative_to(classes).as_posix() for p in classes.rglob("*.class")),
                    (classes / "net/x/GrugServerRun.class").read_bytes(),
                    [combine.exec_class_names([e]) for e in execs],
                )
            )
            csv_path.write_text(
                HEADER
                + "g,net.x,GrugServerRun,5,10,2,4,0,0,0,0,0,0\n"
                + "g,net.x,GrugServerRun$Inner,0,3,0,0,0,0,0,0,0,0\n"
            )
            return []

        combine.jacoco_report = report
        rows, seen = combine.measure_server_only(
            "1.20.6-forge", tree, [source], self.root / "cli.jar", self.root / "work"
        )
        [(files, body, execs)] = seen_calls
        self.assertEqual(files, ["net/x/GrugServerRun$Inner.class", "net/x/GrugServerRun.class"])
        self.assertEqual(body, b"Lx/GrugGeneratxd;")
        self.assertEqual(execs, [{"net/x/GrugServerRun"}])
        self.assertEqual(
            rows,
            [("net/x/GrugServerRun", 5, 10, 2, 4), ("net/x/GrugServerRun$Inner", 0, 3, 0, 0)],
        )
        self.assertEqual(seen, {"net/x/GrugServerRun"})

    def test_a_runner_without_a_wanted_class_measures_nothing(self):
        tree = self.class_tree({"net/x/Other": b"x"})
        combine.jacoco_report = lambda *a: self.fail("no report without a class")
        self.assertEqual(
            combine.measure_server_only("1.2.5-forge", tree, [], Path("cli"), self.root / "w"),
            ([], set()),
        )

    def test_every_class_prints_its_counts_and_a_missing_one_says_so(self):
        out = io.StringIO()
        rows = [("net/GrugServerRun", 5, 10, 2, 4), ("net/GrugServerRun$Inner", 0, 3, 0, 0)]
        with contextlib.redirect_stdout(out):
            combine.print_measurements("1.2.5-forge", rows, {"net/GrugServerRun"}, "staged")
        lines = out.getvalue().splitlines()
        self.assertEqual(
            lines[0],
            "server-only 1.2.5-forge net/GrugServerRun: 5 instructions and 2 branches missed "
            "(10 and 4 covered) staged",
        )
        self.assertTrue(lines[1].endswith("staged (no exec data: not run)"), lines[1])
        for name in ("Grug125ServerAdapter", "GrugControlServer125"):
            self.assertIn(
                f"server-only 1.2.5-forge {name}: not in the staged class bytes, not measured",
                lines,
            )

    def test_a_failing_measurement_is_a_line_not_a_crash(self):
        tree = self.class_tree({"net/x/GrugServerRun": b"x"})

        def report(*args):
            raise subprocess.CalledProcessError(1, "java")

        combine.jacoco_report = report
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            combine.report_server_only(
                "1.20.6-forge", {"classes": tree}, [], Path("cli"), self.root / "o"
            )
        self.assertIn("server-only 1.20.6-forge: not measured: CalledProcessError", out.getvalue())
        self.assertFalse((self.root / "o" / "server-only" / "1.20.6-forge").exists())

    def test_a_bad_layer_jar_is_a_line_not_a_crash(self):
        jar = self.root / "layer.jar"
        jar.write_bytes(b"not a zip")
        out = io.StringIO()
        info = {"classes": self.root, "layer_jar": jar, "server_exec": [Path("s.exec")]}
        with contextlib.redirect_stdout(out):
            combine.report_server_only("b1.7.3-ornithe", info, [], Path("cli"), self.root / "o")
        self.assertIn("server-only b1.7.3-ornithe: not measured: BadZipFile", out.getvalue())

    def test_only_the_wanted_layer_entries_are_extracted(self):
        jar = self.root / "layer.jar"
        with zipfile.ZipFile(jar, "w") as archive:
            archive.writestr("net/x/ServerOrnitheAdapter.class", b"a")
            archive.writestr("net/x/ServerOrnitheAdapter$W.class", b"b")
            archive.writestr("net/x/Other.class", b"c")
        server = self.root / "server.exec"
        server.write_bytes(exec_bytes("net/x/ServerOrnitheAdapter"))
        trees = []

        def report(cli, execs, classes, sources, csv_path, xml_path):
            trees.append(sorted(p.name for p in classes.rglob("*.class")))
            csv_path.write_text(HEADER)
            return []

        combine.jacoco_report = report
        info = {"classes": self.root, "layer_jar": jar, "server_exec": [server]}
        with contextlib.redirect_stdout(io.StringIO()):
            combine.report_server_only("a1.1.2_01-ornithe", info, [], Path("cli"), self.root / "o")
        self.assertEqual(trees, [["ServerOrnitheAdapter$W.class", "ServerOrnitheAdapter.class"]])

    def test_the_twenty_one_classes_are_named(self):
        self.assertEqual(sum(len(names) for names in combine.SERVER_ONLY.values()), 21)

    def test_an_ornithe_runner_without_server_data_or_a_layer_jar_is_not_measured(self):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            combine.report_server_only(
                "a1.1.2_01-ornithe", {"classes": self.root}, [], Path("cli"), self.root
            )
        self.assertEqual(
            out.getvalue(),
            "server-only a1.1.2_01-ornithe: no dedicated-server exec data, not measured\n",
        )

    def test_an_ornithe_runner_is_measured_from_the_layer_jar_against_the_server_exec(self):
        jar = self.root / "layer.jar"
        with zipfile.ZipFile(jar, "w") as archive:
            archive.writestr("net/x/ServerOrnitheAdapter.class", b"layer bytes")
        server = self.root / "server.exec"
        server.write_bytes(
            exec_bytes(
                "net/x/ServerOrnitheAdapter",
                ids={"net/x/ServerOrnitheAdapter": combine.class_id(b"layer bytes")},
            )
        )
        calls = []

        def report(cli, execs, classes, sources, csv_path, xml_path):
            calls.append(
                (
                    (classes / "net/x/ServerOrnitheAdapter.class").read_bytes(),
                    [combine.exec_class_names([e]) for e in execs],
                )
            )
            csv_path.write_text(HEADER + "g,net.x,ServerOrnitheAdapter,1,2,3,4,0,0,0,0,0,0\n")
            return []

        combine.jacoco_report = report
        out = io.StringIO()
        info = {"classes": self.root / "missing", "layer_jar": jar, "server_exec": [server]}
        with contextlib.redirect_stdout(out):
            combine.report_server_only(
                "a1.1.2_01-ornithe", info, [Path("client.exec")], Path("cli"), self.root / "o"
            )
        self.assertEqual(calls, [(b"layer bytes", [{"net/x/ServerOrnitheAdapter"}])])
        self.assertIn(
            "server-only a1.1.2_01-ornithe net/x/ServerOrnitheAdapter: 1 instructions and 3 branches "
            "missed (2 and 4 covered) layer jar",
            out.getvalue().splitlines(),
        )


class FilteredClassesTest(unittest.TestCase):
    """A loader's class tree is copied without the excluded classes, and the copy keeps its
    directory even when nothing is left in it: JaCoCo is pointed at that path, and it fails on a
    missing directory rather than reporting no classes (1.7.10's layer before a port calls its
    adapter, #2438)."""

    def test_the_copy_keeps_its_directory_when_every_class_is_excluded(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            tree = root / "classes/net/grug/minecraft"
            tree.mkdir(parents=True)
            excluded = sorted(combine.EXCLUDED_CLASSES)[0]
            (tree / (excluded + ".class")).write_bytes(b"\xca\xfe\xba\xbe")
            (tree / "Kept.class").write_bytes(b"\xca\xfe\xba\xbe")
            destination = root / "filtered"

            self.assertEqual(combine.filtered_classes(root / "classes", destination), destination)
            self.assertEqual(sorted(p.name for p in destination.rglob("*.class")), ["Kept.class"])

            (tree / "Kept.class").unlink()
            combine.filtered_classes(root / "classes", destination)
            self.assertTrue(destination.is_dir())
            self.assertEqual(list(destination.rglob("*.class")), [])


if __name__ == "__main__":
    unittest.main()
