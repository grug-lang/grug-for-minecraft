#!/usr/bin/env python3
"""Tests run.sh's smoketest assertion defaults: contract and tests on, coverage off until #2220.

A push to main never runs the smoketest job, and the dispatch and schedule runs that do are
``continue-on-error``, so nothing in the pipeline would notice a later edit that turned a default
back off. This reads run.sh and pins the three expressions themselves, without building or running
the host.
"""

import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
RUN_SH = HERE.parent / "smoketest" / "run.sh"

# The expression each switch must use, exactly as written in run.sh. A revert to off unless set to
# exactly `true` no longer contains the one for the contract or test assertion, and a revert of the
# coverage default no longer contains its expression either.
CONTRACT = '[ "${SMOKETEST_ASSERT_CONTRACT:-true}" != false ]'
TESTS = '[ "${SMOKETEST_ASSERT_TESTS:-true}" != false ]'
COVERAGE = '[ "${SMOKETEST_ASSERT_COVERAGE:-}" = true ]'


class SmoketestAssertionsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.text = RUN_SH.read_text(encoding="utf-8")

    def assert_pinned(self, switch: str, fragment: str, meaning: str) -> None:
        """Fail naming the switch, what it must mean, and the lines run.sh has instead."""
        if fragment in self.text:
            return
        named = [line.strip() for line in self.text.splitlines() if switch in line]
        self.fail(
            f"{switch}: {meaning}; expected `{fragment}` in run.sh, but the lines naming the "
            f"switch are {named or 'none'}"
        )

    def test_contract_is_on_unless_false(self) -> None:
        self.assert_pinned(
            "SMOKETEST_ASSERT_CONTRACT",
            CONTRACT,
            "must default on, and be off only when set to exactly false",
        )

    def test_tests_are_on_unless_false(self) -> None:
        self.assert_pinned(
            "SMOKETEST_ASSERT_TESTS",
            TESTS,
            "must default on, and be off only when set to exactly false",
        )

    def test_coverage_is_off_until_2220(self) -> None:
        self.assert_pinned(
            "SMOKETEST_ASSERT_COVERAGE",
            COVERAGE,
            "must stay off, and be on only when set to exactly true",
        )
        block = self.text.split("set -u", 1)[0]
        switches = block[block.index("# Switches.") :] if "# Switches." in block else ""
        if "#2220" not in switches:
            self.fail(
                "SMOKETEST_ASSERT_COVERAGE: the switch comment must name #2220, the issue that "
                f"reaches 100% before the default can turn on; found {switches!r}"
            )


if __name__ == "__main__":
    unittest.main()
