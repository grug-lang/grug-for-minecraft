#!/usr/bin/env python3
"""Tests run.sh's smoketest assertion defaults: all three switches on unless exactly `false`.

A push to main never runs the smoketest job, and the dispatch and schedule runs that do are
``continue-on-error``, so nothing in the pipeline would notice a later edit that turned a default
back off. This reads run.sh and pins the three expressions themselves, without building or running
the host.
"""

import os
import re
import subprocess
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
RUN_SH = HERE.parent / "smoketest" / "run.sh"

# The expression each switch must use, exactly as written in run.sh. Any revert to off unless set
# to exactly `true` no longer contains the one for its switch.
CONTRACT = '[ "${SMOKETEST_ASSERT_CONTRACT:-true}" != false ]'
TESTS = '[ "${SMOKETEST_ASSERT_TESTS:-true}" != false ]'
COVERAGE = '[ "${SMOKETEST_ASSERT_COVERAGE:-true}" != false ]'
SWITCHES = ("SMOKETEST_ASSERT_CONTRACT", "SMOKETEST_ASSERT_COVERAGE", "SMOKETEST_ASSERT_TESTS")

# The bracket test a switch reads, whichever argument list it fills afterwards.
EXPRESSION = re.compile(r'\[ "\$\{(SMOKETEST_ASSERT_[A-Z]+):-([^}]*)\}" != false \]')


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

    def test_coverage_is_on_unless_false(self) -> None:
        self.assert_pinned(
            "SMOKETEST_ASSERT_COVERAGE",
            COVERAGE,
            "must default on, and be off only when set to exactly false",
        )
        block = self.text.split("set -u", 1)[0]
        switches = block[block.index("# Switches.") :] if "# Switches." in block else ""
        if "on by default" not in switches:
            self.fail(
                "SMOKETEST_ASSERT_COVERAGE: the switch comment must say all three switches are on "
                f"by default; found {switches!r}"
            )
        if "#2220" in switches:
            self.fail(
                "SMOKETEST_ASSERT_COVERAGE: the switch comment must no longer say the switch waits "
                f"for #2220; found {switches!r}"
            )

    def switch_is_on(self, expression: str, switch: str, value: str | None) -> bool:
        """Evaluate the expression run.sh itself uses, with the switch set to ``value``."""
        env = dict(os.environ)
        env.pop(switch, None)
        if value is not None:
            env[switch] = value
        return subprocess.run(["bash", "-c", expression], env=env).returncode == 0

    def test_each_switch_is_on_unless_false(self) -> None:
        found = {match.group(1): match.group(0) for match in EXPRESSION.finditer(self.text)}
        for switch in SWITCHES:
            with self.subTest(switch=switch):
                if switch not in found:
                    named = [line.strip() for line in self.text.splitlines() if switch in line]
                    self.fail(
                        f"{switch}: must default on, and be off only when set to exactly false; "
                        f"expected `{switch}:-true` in a `!= false` test in run.sh, but the lines "
                        f"naming the switch are {named or 'none'}"
                    )
                expression = found[switch]
                for value in (None, "", "0", "true"):
                    self.assertTrue(
                        self.switch_is_on(expression, switch, value),
                        f"{switch}: {value!r} must leave the switch on, from `{expression}`",
                    )
                self.assertFalse(
                    self.switch_is_on(expression, switch, "false"),
                    f"{switch}: exactly `false` must turn the switch off, from `{expression}`",
                )


if __name__ == "__main__":
    unittest.main()
