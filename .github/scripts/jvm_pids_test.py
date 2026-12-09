#!/usr/bin/env python3
"""Tests jvm-pids.py: a failed leg dumps every game JVM and none of Gradle's.

#3143: run-multiplayer.sh selected the JVMs with a ``pgrep -f`` pattern that matched its own
``timeout`` wrapper, so every failing leg spent its dump on a pid that was not a JVM, and the
pattern named the server's main class only, so a joined client that went quiet had no stack.
"""

import importlib.util
import subprocess
import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / "jvm-pids.py"
SPEC = importlib.util.spec_from_file_location("jvm_pids", SCRIPT)
jvm_pids = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(jvm_pids)

# One leg of run-multiplayer.sh as `jcmd -l` prints it: the joined client, the dedicated server, the
# Gradle daemon the client was launched through, Gradle's launcher, and jcmd's own JVM.
LEG = """\
4321 net.fabricmc.loader.impl.launch.knot.KnotClient
4322 net.fabricmc.loader.impl.launch.knot.KnotServer
4323 org.gradle.launcher.daemon.bootstrap.GradleDaemon 8.14
4324 org.gradle.launcher.GradleMain --build-file settings.gradle.kts
4325 sun.tools.jcmd.JCmd -l
"""


class JvmPidsTest(unittest.TestCase):
    def test_a_joined_client_is_dumped(self):
        # The regression of #3138: a pattern that named KnotServer never matched this process, and
        # it is the one that goes quiet on a dedicated leg.
        listing = "4321 net.fabricmc.loader.impl.launch.knot.KnotClient\n"
        self.assertEqual(jvm_pids.pids(listing), ["4321"])

    def test_both_game_jvms_of_a_multiplayer_leg_are_dumped(self):
        self.assertEqual(jvm_pids.pids(LEG), ["4321", "4322"])

    def test_forges_own_launchers_are_dumped(self):
        listing = """\
4326 cpw.mods.bootstraplauncher.BootstrapLauncher
4327 net.minecraft.launchwrapper.Launch
4328 forge_userdev
"""
        self.assertEqual(jvm_pids.pids(listing), ["4326", "4327", "4328"])

    def test_gradles_own_jvms_are_left_out(self):
        listing = """\
500 org.gradle.wrapper.GradleWrapperMain --project-dir grug
501 worker.org.gradle.process.internal.worker.GradleWorkerMain
502 /home/runner/.gradle/wrapper/dists/gradle-8.14-bin/x/gradle-8.14/lib/gradle-launcher-8.14.jar
503 /home/runner/.gradle/wrapper/dists/gradle-8.14-bin/x/gradle-8.14/lib/gradle-wrapper-shared.jar
"""
        self.assertEqual(jvm_pids.pids(listing), [])

    def test_a_line_that_is_not_a_listing_is_skipped(self):
        listing = "\nnot a listing\n4321\n   \n"
        self.assertEqual(jvm_pids.pids(listing), [])

    def test_a_header_or_banner_line_is_not_a_pid(self):
        # Anything jcmd prints that is not `pid mainclass` (a header, a progress line, a diagnostic
        # on stderr that the pipeline lets through) is not a pid to dump.
        listing = """\
JVMs running:
4321:
No such process
4322 net.fabricmc.loader.impl.launch.knot.KnotClient
"""
        self.assertEqual(jvm_pids.pids(listing), ["4322"])

    def test_a_game_jvm_whose_arguments_name_gradle_is_still_dumped(self):
        # #3143 again: the whole line was scanned, and a game launched through Gradle carries
        # Gradle's cache paths in its arguments, so the game itself matched and was skipped. Only
        # the main class or jar says which JVM a line is.
        listing = """\
4400 net.fabricmc.loader.impl.launch.knot.KnotClient --class-path /home/runner/.gradle/wrapper/dists/gradle-8.14-bin/x/lib/gradle-launcher-8.14.jar
4401 net.fabricmc.loader.impl.launch.knot.KnotServer -Dorg.gradle.appname=gradle-wrapper
4402 net.minecraft.launchwrapper.Launch --jar GradleMain-something.jar
"""
        self.assertEqual(jvm_pids.pids(listing), ["4400", "4401", "4402"])

    def test_an_empty_listing_prints_nothing_and_succeeds(self):
        # The shell pipes `jcmd -l 2>/dev/null` into this, so a machine without jcmd and a machine
        # with no JVM both answer an empty listing. Either must be a leg that keeps going.
        result = subprocess.run(
            [sys.executable, str(SCRIPT)], input="", capture_output=True, text=True
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stdout, "")
        self.assertEqual(jvm_pids.pids(""), [])

    def test_the_script_prints_the_pids_it_reads_from_stdin(self):
        # The shell pipes `jcmd -l` into this script, so the contract is stdin to stdout.
        result = subprocess.run(
            [sys.executable, str(SCRIPT)], input=LEG, capture_output=True, text=True
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stdout.split(), ["4321", "4322"])

    def test_both_legs_select_with_the_helper_and_not_a_pgrep_pattern(self):
        # #3143's own cause: a pattern in the command line matches the pgrep wrapper, so no dump
        # is of a JVM. Nothing else in either script selects a process by pattern, and the helper
        # must be a real call: a name that appears only in the comment above the loop dumps
        # nothing, so it is looked for in the lines that are not comments.
        for script in ("run-multiplayer.sh", "run-loader.sh"):
            text = (HERE / script).read_text()
            code = "\n".join(
                line for line in text.splitlines() if not line.lstrip().startswith("#")
            )
            self.assertNotIn("pgrep", code, script)
            self.assertRegex(
                code,
                r"jcmd -l[^\n]*\|\s*(?:\"?\$\{PYTHON\}\"?|python3)\s+"
                r"\"?\$\{SCRIPT_DIR\}/jvm-pids\.py",
                script,
            )

    def test_both_legs_keep_the_leg_alive_when_a_pid_exits_before_its_dump(self):
        # The listing and the dump are two processes apart, so a JVM can be gone by the dump: jcmd
        # then exits non-zero for a pid that no longer exists. Both scripts run the dump under
        # `|| true`, so a pid that died is not what fails the leg.
        for script in ("run-multiplayer.sh", "run-loader.sh"):
            code = "\n".join(
                line
                for line in (HERE / script).read_text().splitlines()
                if not line.lstrip().startswith("#")
            )
            self.assertRegex(
                code,
                r"(?m)^\s*.*jcmd\s+\"?\$\{?[a-z]+\}?\"? Thread\.print .*\|\| true$",
                script,
            )


if __name__ == "__main__":
    unittest.main()
