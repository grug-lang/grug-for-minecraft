#!/usr/bin/env python3
"""Tests how .github/scripts/run-loader.sh classifies the ways a run can end.

A Rust panic in grug-rs aborts the JVM, which takes the runClient process down with it, so the
game process exiting is not on its own a diagnosis: the same "the process exited" line covers a
grug-rs abort, an infrastructure crash and a plain test failure. run-loader.sh therefore reads the
log as well as the exit status, and it has to keep doing both, because the failure mode this guards
is one where the classification is the only thing anyone sees.

The harness fakes the repository the script runs from: the real script and reporter, a gradlew that
replays a canned log and exits with a chosen code, and just enough of a loader for the script to
get as far as launching it.

Every case is a process of its own, run side by side with the others through parallel_test_runner.py:
the fake Gradle's sleeps are the whole cost of the suite, and each case already builds its own
repository and temporary directory, so the cases share nothing. GRUG_TEST_JOBS, or --jobs N, sets
the number of processes; a case named on the command line, or unittest's own options, run in this
process one at a time, the way the whole file did before.
"""

import json
import shlex
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent
REPO_ROOT = SCRIPTS.parent.parent

sys.path.insert(0, str(SCRIPTS))
import parallel_test_runner  # noqa: E402

# The panic from the 1.20.6-forge job of PR #118, as Gradle's log holds it (no timestamps).
PANIC_LOG = """\
[GRUG CI] Executing test: coverage/code/chest_inventory-Test.grug
[GRUG CI] PASS coverage/code/chest_inventory-Test.grug
thread '<unnamed>' (4275) panicked at gruggers/src/backend/bytecode.rs:1162:21:
RefCell already borrowed
thread '<unnamed>' (4275) panicked at library/core/src/panicking.rs:225:5:
panic in a function that cannot unwind
thread caused non-unwinding panic. aborting.
> Task :loaders:fake-loader:runClient FAILED
> Process 'command '/usr/lib/jvm/temurin-21-jdk-amd64/bin/java'' finished with non-zero exit value 134
"""

PASSING_LOG = """\
[GRUG CI] BOOT TO TITLE SCREEN SUCCESSFUL
[GRUG CI] Running 1 test...
[GRUG CI] ALL 1 TESTS PASSED
"""

FAILING_LOG = """\
[GRUG CI] Running 1 test...
[GRUG CI] FAIL coverage/code/block_pos-Test.grug
[GRUG CI] The origin should have been inside the world.
"""

# A normal test failure whose run then died inside the VM during shutdown. The loop sees the FAIL
# line first, so the classification stays a test failure, but the panic still has to be surfaced.
FAIL_THEN_PANIC_LOG = (
    FAILING_LOG
    + """\
thread '<unnamed>' (4275) panicked at gruggers/src/backend/bytecode.rs:1162:21:
RefCell already borrowed
thread caused non-unwinding panic. aborting.
"""
)

# The downloadAssets failure of #700, as the b1.7.3-ornithe job's log held it. Loom retries three
# times inside a second, so a transient hiccup outlives every one of them.
LOOM_DOWNLOAD_FAILURE_LOG = """\
> Task :downloadAssets FAILED
FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':downloadAssets' (registered by plugin 'fabric-loom').
> net.fabricmc.loom.util.download.DownloadException: Failed to download

* Exception is:
org.gradle.api.tasks.TaskExecutionException: Execution failed for task ':downloadAssets' (registered by plugin 'fabric-loom').
	Suppressed: net.fabricmc.loom.util.download.DownloadException: Failed download after 3 attempts
"""

# The same task under ForgeGradle, which is the second occurrence recorded on #700: its advice is
# literally to run the task again.
FORGE_DOWNLOAD_FAILURE_LOG = """\
> Task :loaders:fake-loader:downloadAssets FAILED
FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':loaders:fake-loader:downloadAssets'.
> Failed to get asset: minecraft/sounds/block/smoker/smoker4.ogg
  Some assets failed to download or validate, try running the task again.
"""

# The userdev resolution failure of #1173, as the 1.20.6-forge Windows job's log held it: one
# download from the Forge maven came back empty inside MinecraftUserRepo.getParents, so ForgeGradle
# threw at configuration, before the game started. Rerunning the job passed.
FORGE_USERDEV_FAILURE_LOG = """\
FAILURE: Build failed with an exception.

* What went wrong:
A problem occurred configuring project ':loaders:fake-loader'.
> Could not resolve dependency: net.minecraftforge:forge:1.20.6-50.1.0:userdev
"""

# The same ForgeGradle fetch failing for a different patcher artifact, as the 1.20.6-forge Windows
# job of run 47534463413 held it on 2026-12-05: the `universal` download came back empty and
# MinecraftUserRepo's patcher threw at configuration, before the game started. It is the same host
# hiccup as the userdev case, in a wording the dependency pattern does not match (#1173).
FORGE_PATCHER_FAILURE_LOG = """\
FAILURE: Build failed with an exception.

* What went wrong:
A problem occurred configuring project ':loaders:fake-loader'.
> Invalid patcher dependency, could not resolve universal: null
"""

# The dependency resolution failure of #728, as the 1.2.5-forge installed job's log held it: Maven
# Central served 404 for an artifact it serves a moment later. The retry costs one invocation.
RESOLUTION_FAILURE_LOG = """\
FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':fogPatch'.
> Could not resolve all files for configuration ':fogPatchTool'.
   > Could not find org.ow2.asm:asm:9.10.1.
     Searched in the following locations:
       - https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.10.1/asm-9.10.1.pom
       - https://libraries.minecraft.net/org/ow2/asm/asm/9.10.1/asm-9.10.1.pom
"""

# A metadata fetch of the production launch's installer answered 503 and the launch stopped at once,
# 0.25 s in, on run 45581181035's `b1.7.3-ornithe installed` job. `curl --fail` prints its status on
# stderr, which the launch writes into the log the retry decision reads, but the pattern knew only
# Gradle's and portablemc's own wordings, so a transient server error cost the job instead of one
# retry.
CURL_SERVER_ERROR_LOG = """\
curl: (22) The requested URL returned error: 503
"""

# A build script that names a method that does not exist also says "Could not find", and that is the
# code failing: the artifact pattern must not match it.
MISSING_METHOD_LOG = """\
FAILURE: Build failed with an exception.

* What went wrong:
A problem occurred evaluating project ':loaders:fake-loader'.
> Could not find method fixInheritedTool() for arguments [org.ow2.asm:asm:9.10.1] on project ':loaders:fake-loader'.
"""

# A Gradle failure that is neither a download nor the code failing in a way the script knows: it has
# to fail the job rather than earn a retry.
UNRECOGNISED_FAILURE_LOG = """\
FAILURE: Build failed with an exception.

* What went wrong:
A problem occurred configuring project ':loaders:fake-loader'.
> Could not create task ':loaders:fake-loader:runClient'.
"""

# The log is written after a short delay and the process lingers, because the run script polls once
# a second and classifies on the first poll that matches. A write that landed between a poll's own
# greps could show the panic to the abort check while the FAIL check still saw an empty log, which
# is a race the classification must not depend on; the delay keeps every write between two polls.
# The process lingers because a fake that exited instantly could win the poll race, which is the
# classification under test.
# Every invocation appends its arguments to FAKE_GRADLE_ARGS, so a test can assert what the script
# told Gradle to build with.
GRADLE = """\
#!/usr/bin/env bash
printf '%s\\n' "$*" >> "$FAKE_GRADLE_ARGS"
sleep "${FAKE_GRADLE_START_DELAY:-0.5}"
# A test that needs the log written at an exact point in the script's poll names a file here, and the
# fake game writes nothing until that file exists.
while [ -n "${FAKE_GRADLE_WAIT_FOR:-}" ] && [ ! -e "$FAKE_GRADLE_WAIT_FOR" ]; do sleep 0.05; done
# A test that needs the invocations to differ, such as the retry tests, names a directory here whose
# <n>.log and <n>.exit hold the nth invocation's log and exit code. The count file holds the number
# of the invocation this is, so the first one reads 1.
if [ -n "${FAKE_GRADLE_SEQUENCE:-}" ]; then
  attempt=$(cat "$FAKE_GRADLE_SEQUENCE/count" 2>/dev/null || echo 1)
  echo $((attempt + 1)) > "$FAKE_GRADLE_SEQUENCE/count"
  cat "$FAKE_GRADLE_SEQUENCE/$attempt.log"
  sleep "${FAKE_GRADLE_SLEEP:-2}"
  exit "$(cat "$FAKE_GRADLE_SEQUENCE/$attempt.exit")"
fi
cat "$FAKE_GRADLE_LOG"
sleep "${FAKE_GRADLE_SLEEP:-2}"
exit "${FAKE_GRADLE_EXIT:-0}"
"""

# The `jcmd` a fake leg finds on its PATH. CI's runner has a JDK, so the real jcmd would list the
# host's own JVMs and the dump would read a process this fixture never started. This one lists a
# single pid of the fixture (itself, which is a process of the leg) and answers the dump with a
# marker, so a case can tell that the leg dumped exactly what jvm-pids.py selected (#3143).
FAKE_JCMD = """\
#!/usr/bin/env bash
if [ "$1" = "-l" ]; then
  printf '%s net.fabricmc.loader.impl.launch.knot.KnotClient\\n' "$$"
  exit 0
fi
printf 'fake thread dump of %s\\n' "$1"
"""

# What FAKE_JCMD prints for a dump, which a case looks for where the leg's stacks went.
THREAD_DUMP = "fake thread dump of"


class RunLoaderTest(unittest.TestCase):
    """Runs the real script against a fake repository root."""

    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp)

        scripts = self.tmp / ".github" / "scripts"
        scripts.mkdir(parents=True)
        for name in (
            "run-loader.sh",
            "retryable-failure.sh",
            "pin-llvmpipe.sh",
            "game-crash-patterns.sh",
            "report-native-abort.sh",
            "mod-loaders.py",
            # A failing leg dumps its JVMs through this, so a fake leg without it ran the real
            # helper's path against a missing file and wrote no dump at all (#3143).
            "jvm-pids.py",
        ):
            shutil.copy(SCRIPTS / name, scripts / name)
        (scripts / "report-native-abort.sh").chmod(0o755)
        # The fake jcmd of every case, so the dump never lists the host's own JVMs.
        self.bin = self.tmp / "bin"
        self.bin.mkdir()
        (self.bin / "jcmd").write_text(FAKE_JCMD)
        (self.bin / "jcmd").chmod(0o755)
        # The mods selection reads each mod's about.json through the repository's metadata module, so
        # the fake repository carries it the way it carries the scripts.
        shutil.copy(REPO_ROOT / "recreation.py", self.tmp / "recreation.py")

        # One test file, so the run script's expected-test count is 1 and the success message in
        # the fake log is the one it actually looks for.
        code = self.tmp / "mods" / "fake" / "code"
        code.mkdir(parents=True)
        (code / "fake-Test.grug").write_text("export run() {}\n")

        saves = self.tmp / "test-saves"
        saves.mkdir()
        with zipfile.ZipFile(saves / "fake.zip", "w") as archive:
            archive.writestr("level.dat", "not a real world")

        loader = self.tmp / "loaders" / "fake-loader"
        loader.mkdir(parents=True)
        (loader / "test-save.txt").write_text("fake.zip\n")
        # A second loader a mod's declaration can name, so one mod can be left out of this run.
        (self.tmp / "loaders" / "some-other-loader").mkdir()

        gradlew = self.tmp / "gradlew"
        gradlew.write_text(GRADLE)
        gradlew.chmod(0o755)

    def run_script(
        self,
        log: str = "",
        exit_code: int = 0,
        extra_env: dict[str, str] | None = None,
        phase: str = "run",
        sequence: list[tuple[str, int]] | None = None,
        from_scripts_dir: bool = False,
    ) -> subprocess.CompletedProcess:
        log_file = self.tmp / "gradle.log"
        log_file.write_text(log)

        env = {
            # The fake gradlew replays a log instead of launching a game, and DISPLAY only has to
            # be non-empty: nothing here reaches a window.
            "FAKE_GRADLE_LOG": str(log_file),
            "FAKE_GRADLE_EXIT": str(exit_code),
            "FAKE_GRADLE_ARGS": str(self.tmp / "gradle-args.txt"),
            "DISPLAY": ":99",
            "HOME": str(self.tmp),
            "PATH": f"{self.bin}:/usr/bin:/bin:/usr/local/bin",
            "GRUG_CI_RUN_TIMEOUT": "30",
        }
        if sequence is not None:
            # One log and exit code per Gradle invocation, in the order the script makes them, which
            # is how a test says that the first attempt fails and the retry passes.
            directory = self.tmp / "gradle-sequence"
            shutil.rmtree(directory, ignore_errors=True)
            directory.mkdir()
            for index, (attempt_log, attempt_exit) in enumerate(sequence, 1):
                (directory / f"{index}.log").write_text(attempt_log)
                (directory / f"{index}.exit").write_text(str(attempt_exit))
            (directory / "count").write_text("1")
            env["FAKE_GRADLE_SEQUENCE"] = str(directory)
        env.update(extra_env or {})
        summary = self.tmp / "summary.md"
        # The script only appends when it has something to report, so start it as an empty file the
        # way GitHub does and read back whatever ended up there.
        summary.write_text("")
        env["GITHUB_STEP_SUMMARY"] = str(summary)

        if from_scripts_dir:
            # The invocation a contributor makes from inside the scripts directory: a bare file name
            # in BASH_SOURCE, which a source path resolved after the cd to the repository root
            # misses.
            command = ["./run-loader.sh", "fake-loader", phase]
            cwd = self.tmp / ".github" / "scripts"
        else:
            command = [
                str(self.tmp / ".github" / "scripts" / "run-loader.sh"),
                "fake-loader",
                phase,
            ]
            cwd = self.tmp
        result = subprocess.run(
            command,
            cwd=cwd,
            env=env,
            capture_output=True,
            text=True,
            check=False,
        )
        result.summary = summary.read_text()
        # Absent rather than empty when the script never got as far as Gradle, which is itself
        # something a test asserts.
        args_file = self.tmp / "gradle-args.txt"
        result.gradle_args = args_file.read_text() if args_file.exists() else ""
        return result

    def test_abort_is_reported_as_a_grug_panic_not_a_plain_exit(self):
        # Gradle exits 1 when the game aborts, so 1 is what the script waits on. The game's own 134
        # is in the log, and that is the code the report has to show.
        result = self.run_script(PANIC_LOG, 1)

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("aborted inside grug-rs", result.stderr)
        self.assertIn("panicked at gruggers/src/backend/bytecode.rs:1162:21", result.stderr)
        self.assertIn("RefCell already borrowed", result.stderr)
        # An abort report with no code in it reads like any other dead process, and one with
        # Gradle's 1 would name the wrong process.
        self.assertIn("exited with code 134", result.stderr)
        # The exit-status line is what an unclassified abort degrades into, so its absence is the
        # point: the run must not be reported as a bare exit.
        self.assertNotIn("build/game process exited", result.stderr)
        # The panic belongs in the job summary, not only in the raw log.
        self.assertIn("aborted inside grug-rs", result.summary)
        self.assertIn("RefCell already borrowed", result.summary)

    def test_plain_exit_still_reports_the_exit_code(self):
        result = self.run_script("[GRUG CI] Running 1 test...\n", 3)

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("build/game process exited (exit code 3)", result.stderr)
        # No panic in the log, so nothing should claim there was one.
        self.assertNotIn("inside grug-rs", result.stderr)
        self.assertEqual(result.summary, "")

    def test_boot_only_succeeds_once_grug_has_loaded_without_the_tests(self):
        boot = "[GRUG CI] GRUG LOADED\n"

        result = self.run_script(boot, 1, {"GRUG_CI_BOOT_ONLY": "1"})

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("loaded grug. The tests were not run", result.stdout)
        self.assertNotIn("passed all tests", result.stdout)
        # Without the setting the same log is a game that exited before the tests passed.
        self.assertNotEqual(self.run_script(boot, 1).returncode, 0)

    def test_boot_only_game_that_exits_between_the_log_reads_and_the_liveness_check_succeeds(self):
        # A boot-only game prints GRUG LOADED and exits at once, so it can do both between the
        # poll's last read of the log and its liveness test (#597). The grep shim creates a file
        # once the poll has made its last read (the panic marker's) and then holds the poll for
        # 1.5s, and the fake game writes its line and exits only after that file exists. The
        # script must not report the exit it then sees as a bare exit.
        signal = self.tmp / "last-read-done"
        shim = self.tmp / "shim"
        shim.mkdir()
        grep = shim / "grep"
        grep.write_text(
            "#!/usr/bin/env bash\n"
            '/usr/bin/grep "$@"; status=$?\n'
            f'case "$*" in *"panicked at"*) touch "{signal}"; sleep 1.5 ;; esac\n'
            "exit $status\n"
        )
        grep.chmod(0o755)

        result = self.run_script(
            "[GRUG CI] GRUG LOADED\n",
            0,
            {
                "GRUG_CI_BOOT_ONLY": "1",
                "FAKE_GRADLE_SLEEP": "0",
                "FAKE_GRADLE_WAIT_FOR": str(signal),
                "PATH": f"{shim}:/usr/bin:/bin:/usr/local/bin",
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("build/game process exited", result.stderr)

    def test_a_launch_under_a_shell_with_job_control_is_still_seen_as_running(self):
        # setsid forks and exits at once when its caller is already a process group leader, which is
        # what a shell with job control on makes the launch's background job, so the pid the polls
        # sample is a leader that is gone while Gradle is still building (#3146). SHELLOPTS hands
        # the script that shape on a host whose own shell has job control off, as #3142's case does
        # for run-multiplayer.sh, and the fake Gradle holds its passing log back past the second
        # poll, so every poll before the log lands samples the leader while the launch is still
        # building. Only a launch that keeps that leader alive names it.
        result = self.run_script(
            PASSING_LOG,
            0,
            {
                "FAKE_GRADLE_START_DELAY": "2",
                "SHELLOPTS": "braceexpand:hashall:interactive-comments:monitor",
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("successfully ran and passed all tests", result.stdout)
        self.assertNotIn("build/game process exited", result.stderr)

    def test_boot_only_line_that_arrives_in_the_same_batch_as_a_crash_succeeds(self):
        # Gradle forwards the game's output in batches, so one poll can read the file before the
        # batch lands and the next check after it, with the boot-only line and the crash line in
        # that one batch. That is what the 1.7.10-forge Windows leg of #2438 hit: GRUG LOADED and
        # FML's trapped System.exit reached the log together, and the poll reported the crash
        # although the line it waits for was in the file by the time it read it. The grep shim
        # appends both lines when the poll asks its first crash question, after the boot-only check
        # of that poll has already missed them.
        log = self.tmp / "loaders" / "fake-loader" / "run" / "ci-run-loader.log"
        shim = self.tmp / "shim"
        shim.mkdir()
        grep = shim / "grep"
        grep.write_text(
            "#!/usr/bin/env bash\n"
            '/usr/bin/grep "$@"; status=$?\n'
            f'case "$*" in *"FAIL "*) '
            f"printf '%s\\n' '[GRUG CI] GRUG LOADED' 'Game crashed! Crash report saved to: x'"
            f' >>"{log}" ;; esac\n'
            "exit $status\n"
        )
        grep.chmod(0o755)

        result = self.run_script(
            "> Task :loaders:fake-loader:runClient\n",
            0,
            {
                "GRUG_CI_BOOT_ONLY": "1",
                "PATH": f"{shim}:/usr/bin:/bin:/usr/local/bin",
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("loaded grug. The tests were not run", result.stdout)
        self.assertNotIn("crashed", result.stderr)

    def test_boot_only_still_fails_a_crash_before_grug_has_loaded(self):
        crash = "Broken grug invariant: no native\n"

        result = self.run_script(crash, 1, {"GRUG_CI_BOOT_ONLY": "1"})

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("crashed BEFORE reaching the title screen", result.stderr)

    def test_a_failing_test_is_reported_with_its_own_output(self):
        result = self.run_script(FAILING_LOG, 1)

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("tests failed", result.stderr)
        self.assertIn("FAIL coverage/code/block_pos-Test.grug", result.stderr)
        self.assertNotIn("inside grug-rs", result.stderr)

    def test_a_run_that_kept_going_lists_every_failed_test(self):
        log = (
            "[GRUG CI] TEST FAILED fake/code/a-Test.grug\n"
            "[GRUG CI] first reason\n"
            "[GRUG CI] TEST FAILED fake/code/b-Test.grug\n"
            "[GRUG CI] second reason\n"
            "[GRUG CI] FAIL 2 of 2 tests failed: fake/code/a-Test.grug, fake/code/b-Test.grug\n"
        )
        result = self.run_script(log, 1)

        self.assertEqual(result.returncode, 1, result.stdout)
        self.assertIn("fake-loader tests failed.", result.stderr)
        listed = result.stderr.split("The tests that failed before the run ended:")[1]
        for line in ("a-Test.grug", "first reason", "b-Test.grug", "second reason"):
            self.assertIn(line, listed)

    def test_a_run_that_kept_going_and_then_died_still_lists_the_failed_tests(self):
        log = "[GRUG CI] TEST FAILED fake/code/a-Test.grug\n[GRUG CI] first reason\n"
        result = self.run_script(log, 1)

        self.assertEqual(result.returncode, 1, result.stdout)
        self.assertIn("The tests that failed before the run ended:", result.stderr)

    def test_a_panic_after_a_failed_test_is_still_reported(self):
        result = self.run_script(FAIL_THEN_PANIC_LOG, 1)

        self.assertNotEqual(result.returncode, 0)
        # The classification stays a test failure, which is what the FAIL line deserves...
        self.assertIn("tests failed", result.stderr)
        self.assertIn("FAIL coverage/code/block_pos-Test.grug", result.stderr)
        # ...but the panic must not go unread just because the FAIL line came first.
        self.assertIn("panicked at gruggers/src/backend/bytecode.rs:1162:21", result.stderr)
        self.assertIn("RefCell already borrowed", result.stderr)
        self.assertIn("aborted inside grug-rs", result.summary)

    def test_a_passing_run_succeeds_and_writes_no_summary(self):
        result = self.run_script(PASSING_LOG, 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertEqual(result.summary, "")

    def test_a_missing_loader_is_a_usage_error(self):
        result = subprocess.run(
            [str(self.tmp / ".github" / "scripts" / "run-loader.sh"), "no-such-loader", "run"],
            cwd=self.tmp,
            capture_output=True,
            text=True,
            check=False,
        )

        self.assertEqual(result.returncode, 2)
        self.assertIn("No such loader directory", result.stderr)

    def test_a_prebuilt_grug_rs_library_is_handed_to_gradle(self):
        # CI builds the static library once and passes it down, which is the only way the loader jobs
        # skip cloneGrugRs and buildGrugRs. Gradle has to be told, so the property is what the script
        # is checked for.
        prebuilt = self.tmp / "libgruggers.a"
        prebuilt.write_bytes(b"not a real static library")

        result = self.run_script(PASSING_LOG, 0, {"GRUG_PREBUILT_GRUG_RS": str(prebuilt)})

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(f"-Pgrug.prebuiltGrugRs={prebuilt}", result.gradle_args)

    def test_no_prebuilt_library_means_gradle_builds_it(self):
        # Left unset, which is every local run: the property must be absent rather than empty, or
        # Gradle would stage nothing and link against a missing file.
        result = self.run_script(PASSING_LOG, 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("grug.prebuiltGrugRs", result.gradle_args)

    def test_a_prebuilt_library_that_is_not_there_fails_the_run(self):
        # An artifact download that silently produced nothing would otherwise fall back to building
        # grug-rs from scratch, which costs every job the time the sharing was meant to save and says
        # nothing about why.
        result = self.run_script(
            PASSING_LOG,
            0,
            {"GRUG_PREBUILT_GRUG_RS": str(self.tmp / "nowhere" / "libgruggers.a")},
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("GRUG_PREBUILT_GRUG_RS", result.stderr)
        self.assertIn("which is not a file", result.stderr)
        # It has to fail before the game is launched, or the run would report a pass that never used
        # the library it was handed.
        self.assertEqual(result.gradle_args, "")

    # build-run does the build and the game in one Gradle invocation (#678). The log is the build's
    # output, then the line Gradle prints when it starts the runClient task, then the game's.
    BUILD_LOG = "> Task :loaders:fake-loader:compileJava\n> Task :loaders:fake-loader:jar\n"
    GAME_START = "> Task :loaders:fake-loader:runClient\n"

    def test_build_run_builds_and_runs_in_one_gradle_invocation(self):
        result = self.run_script(
            self.BUILD_LOG + self.GAME_START + PASSING_LOG, 0, phase="build-run"
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        # One call, with the build tasks first and the game last: a failure in the build stops
        # Gradle before runClient. The split phases are two calls (core publish aside).
        calls = result.gradle_args.splitlines()
        self.assertEqual(len([c for c in calls if "runClient" in c]), 1, calls)
        game_call = next(c for c in calls if "runClient" in c)
        self.assertIn(
            ":loaders:fake-loader:classes :loaders:fake-loader:layerJar :loaders:fake-loader:test :loaders:fake-loader:runClient",
            game_call,
        )
        self.assertIn("--no-daemon", game_call)

    def test_build_run_in_a_standalone_loader_finds_the_game_start(self):
        # A standalone loader has its own wrapper and its own build, where the task is :runClient
        # and not :loaders:<loader>:runClient. The script runs that wrapper from the loader's
        # directory, after publishing core through the root one.
        loader = self.tmp / "loaders" / "fake-loader"
        (loader / "root.gradle").write_text("// standalone\n")
        shutil.copy(self.tmp / "gradlew", loader / "gradlew")

        result = self.run_script(
            "> Task :compileJava\n> Task :layerJar\n> Task :runClient\n" + PASSING_LOG,
            0,
            phase="build-run",
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        calls = result.gradle_args.splitlines()
        self.assertTrue(calls[0].startswith(":core:publishMavenJava"), calls)
        self.assertEqual(len([c for c in calls if "runClient" in c]), 1, calls)
        self.assertIn("classes layerJar test runClient", calls[-1])

    def test_the_run_phase_still_runs_only_the_game(self):
        result = self.run_script(PASSING_LOG, 0)

        game_call = next(c for c in result.gradle_args.splitlines() if "runClient" in c)
        self.assertNotIn(":build", game_call)
        self.assertNotIn("layerJar", game_call)
        self.assertNotIn("classes", game_call)

    def test_the_build_phase_still_builds_the_layer_without_a_game(self):
        # The layer job's phase: no display, no game, no log to poll.
        result = self.run_script("BUILD SUCCESSFUL\n", 0, {"DISPLAY": ""}, phase="build")

        self.assertEqual(result.returncode, 0, result.stderr)
        calls = result.gradle_args.splitlines()
        self.assertNotIn("runClient", result.gradle_args)
        # Only the layer: the build lifecycle would add the sources jar and its Loom remap, which
        # nothing downstream of this job reads (#737).
        self.assertIn(":loaders:fake-loader:layerJar :loaders:fake-loader:test", calls[-1])
        self.assertNotIn(":build", calls[-1])

    def test_a_compile_error_in_build_run_is_a_failed_build_and_not_a_game_that_exited(self):
        # Gradle ends with 1 and the game never starts. The build output has the words the game
        # checks look for ("FAIL ", a crash line), because a compiler can print anything.
        log = (
            "> Task :loaders:fake-loader:compileJava FAILED\n"
            "src/main/java/Broken.java:3: error: ';' expected\n"
            "FAIL a compiler may print this\n"
            "FAILURE: Build failed with an exception.\n"
            "* What went wrong:\n"
            "Execution failed for task ':loaders:fake-loader:compileJava'.\n"
            "> Compilation failed; see the compiler output below.\n"
        )

        result = self.run_script(log, 1, phase="build-run")

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Gradle failed to build fake-loader", result.stderr)
        self.assertIn("the game was never launched", result.stderr)
        self.assertIn("Broken.java:3: error: ';' expected", result.stderr)
        self.assertIn("Execution failed for task", result.stderr)
        self.assertNotIn("exited", result.stderr)
        self.assertNotIn("tests failed", result.stderr)
        self.assertNotIn("crashed", result.stderr)
        # A compile error is not a download failure, so the build runs once and the error is the
        # whole story of the job.
        self.assertEqual(len(result.gradle_args.splitlines()), 1)
        self.assertNotIn("failed fetching what it needs", result.stderr)

    def test_a_unit_test_failure_is_reported_as_tests_and_not_as_a_failed_build(self):
        # The loader's own unit tests run in the same Gradle invocation as the build, so a failure
        # there also ends the process before runClient, and it is not a build failure.
        log = (
            "> Task :loaders:fake-loader:test FAILED\n"
            "GrugSavedDataPacketDirectionTest > aServerRefusesASavedDataPacketAClientSends FAILED\n"
            "FAILURE: Build failed with an exception.\n"
            "* What went wrong:\n"
            "Execution failed for task ':loaders:fake-loader:test'.\n"
        )

        result = self.run_script(log, 1, phase="build-run")

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("fake-loader's unit tests failed", result.stderr)
        self.assertIn("the game was never launched", result.stderr)
        self.assertNotIn("Gradle failed to build fake-loader", result.stderr)

    def test_build_output_is_not_read_as_the_games(self):
        # A line of the build that looks like a failed test must not fail a run whose game passes,
        # and one that looks like a crash must not either.
        log = (
            self.BUILD_LOG
            + "Warning: FAIL is a word in this dependency\n"
            + "Game crashed! Crash report saved to: in a javadoc\n"
            + self.GAME_START
            + PASSING_LOG
        )

        result = self.run_script(log, 0, phase="build-run")

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)

    def test_a_game_failure_after_the_build_is_still_a_test_failure(self):
        result = self.run_script(
            self.BUILD_LOG + self.GAME_START + FAILING_LOG, 1, phase="build-run"
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("tests failed", result.stderr)
        self.assertIn("FAIL coverage/code/block_pos-Test.grug", result.stderr)
        self.assertNotIn("Gradle failed to build", result.stderr)

    def test_a_game_that_exits_after_the_build_is_an_exit_and_not_a_failed_build(self):
        result = self.run_script(
            self.BUILD_LOG + self.GAME_START + "[GRUG CI] Running 1 test...\n", 3, phase="build-run"
        )

        self.assertIn("build/game process exited (exit code 3)", result.stderr)
        self.assertNotIn("Gradle failed to build", result.stderr)

    # A download failure gets one more Gradle invocation, because the game never ran and the first
    # attempt's failure is a hiccup on an external host rather than a defect in the code (#700). The
    # cases below are the whole decision: every other way a job can end is not retried.
    def test_a_loom_asset_download_failure_is_retried_once(self):
        result = self.run_script(
            phase="build-run",
            sequence=[
                (LOOM_DOWNLOAD_FAILURE_LOG, 1),
                (self.BUILD_LOG + self.GAME_START + PASSING_LOG, 0),
            ],
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertIn("failed fetching what it needs", result.stderr)
        self.assertIn("DownloadException", result.stderr)
        self.assertEqual(len([c for c in result.gradle_args.splitlines() if "runClient" in c]), 2)
        # The failed attempt's log is kept beside the one the job reports from, so the hiccup is
        # still readable after a retry that passed.
        run_dir = self.tmp / "loaders" / "fake-loader" / "run"
        self.assertIn("DownloadException", (run_dir / "ci-run-loader.log.attempt-1").read_text())
        self.assertIn("ALL 1 TESTS PASSED", (run_dir / "ci-run-loader.log").read_text())

    def test_a_forge_asset_download_failure_is_retried_too(self):
        result = self.run_script(
            phase="build-run",
            sequence=[
                (FORGE_DOWNLOAD_FAILURE_LOG, 1),
                (self.BUILD_LOG + self.GAME_START + PASSING_LOG, 0),
            ],
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(
            "Failed to get asset: minecraft/sounds/block/smoker/smoker4.ogg", result.stderr
        )
        self.assertEqual(len(result.gradle_args.splitlines()), 2)

    def test_a_forge_userdev_resolution_failure_is_retried(self):
        # #1173: the 1.20.6-forge Windows job configures ForgeGradle through the game's own Gradle
        # invocation, so a failed userdev download ends it before runClient and the script sees an
        # exited process rather than a failed build. A rerun of the job passed, so one more
        # invocation is the fix.
        result = self.run_script(sequence=[(FORGE_USERDEV_FAILURE_LOG, 1), (PASSING_LOG, 0)])

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertIn(
            "Could not resolve dependency: net.minecraftforge:forge:1.20.6-50.1.0:userdev",
            result.stderr,
        )
        self.assertEqual(len(result.gradle_args.splitlines()), 2)

    def test_a_forge_patcher_resolution_failure_is_retried(self):
        # #1173: the same empty download from the Forge maven, for the `universal` patcher artifact
        # rather than the userdev one. The wording names the patcher, not a dependency coordinate,
        # so without its own alternative the job fails on one transient hiccup.
        result = self.run_script(sequence=[(FORGE_PATCHER_FAILURE_LOG, 1), (PASSING_LOG, 0)])

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertIn(
            "Invalid patcher dependency, could not resolve universal: null", result.stderr
        )
        self.assertEqual(len(result.gradle_args.splitlines()), 2)

    def test_a_dependency_resolution_failure_is_retried(self):
        # #728: a cold dependency graph asked Maven Central for an artifact it served a moment later,
        # and the job failed on the hiccup. The retry is the same one a download failure gets.
        result = self.run_script(
            phase="build-run",
            sequence=[
                (RESOLUTION_FAILURE_LOG, 1),
                (self.BUILD_LOG + self.GAME_START + PASSING_LOG, 0),
            ],
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("failed fetching what it needs", result.stderr)
        # The header comes before the coordinate in Gradle's output and the script prints the first
        # line it matched, so that is the one the job sees. The coordinate in the same log is what
        # makes the resolution failure recognisable; the negative case below pins its pattern.
        self.assertIn(
            "Could not resolve all files for configuration ':fogPatchTool'.", result.stderr
        )
        self.assertEqual(len(result.gradle_args.splitlines()), 2)

    def test_a_build_script_that_names_a_missing_method_is_not_retried(self):
        result = self.run_script(MISSING_METHOD_LOG, 1, phase="build-run")

        self.assertNotEqual(result.returncode, 0)
        self.assertNotIn("failed fetching what it needs", result.stderr)
        self.assertIn("Gradle failed to build fake-loader", result.stderr)
        self.assertEqual(len(result.gradle_args.splitlines()), 1)

    def test_a_download_failure_in_a_run_phase_is_retried(self):
        # A Windows loader job launches only the game, so a downloadAssets failure ends Gradle
        # before runClient and the script sees an exited process rather than a failed build. It is
        # still the same failure and still worth the retry.
        result = self.run_script(sequence=[(LOOM_DOWNLOAD_FAILURE_LOG, 1), (PASSING_LOG, 0)])

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertEqual(len(result.gradle_args.splitlines()), 2)

    def test_a_run_from_inside_the_scripts_directory_still_retries_a_download_failure(self):
        # `cd .github/scripts && ./run-loader.sh ...` leaves a bare file name in BASH_SOURCE, so a
        # source path built after the cd to the repository root points at a file that is not there.
        # The retry decision then aborts on the unbound MAX_GRADLE_ATTEMPTS, so a download hiccup
        # fails the job instead of earning its one retry (#1726).
        result = self.run_script(
            phase="build-run",
            sequence=[
                (LOOM_DOWNLOAD_FAILURE_LOG, 1),
                (self.BUILD_LOG + self.GAME_START + PASSING_LOG, 0),
            ],
            from_scripts_dir=True,
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("failed fetching what it needs", result.stderr)
        self.assertEqual(len([c for c in result.gradle_args.splitlines() if "runClient" in c]), 2)
        # The llvmpipe pin is sourced beside the classifier and prints its line.
        self.assertIn("llvmpipe pinned: GALLIUM_OVERRIDE_CPU_CAPS=sse4.1", result.stdout)

    def test_a_download_failure_in_the_build_phase_is_retried(self):
        result = self.run_script(
            phase="build",
            extra_env={"DISPLAY": ""},
            sequence=[(LOOM_DOWNLOAD_FAILURE_LOG, 1), ("BUILD SUCCESSFUL\n", 0)],
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(len(result.gradle_args.splitlines()), 2)
        self.assertIn(
            ":loaders:fake-loader:layerJar :loaders:fake-loader:test",
            result.gradle_args.splitlines()[-1],
        )

    def test_a_download_failure_publishing_core_is_retried(self):
        # The four standalone loaders publish core with the root wrapper before their own build, so
        # that invocation is a Gradle path of its own and earns the same retry.
        loader = self.tmp / "loaders" / "fake-loader"
        (loader / "root.gradle").write_text("// standalone\n")
        shutil.copy(self.tmp / "gradlew", loader / "gradlew")

        result = self.run_script(
            phase="build-run",
            sequence=[
                (LOOM_DOWNLOAD_FAILURE_LOG, 1),
                ("BUILD SUCCESSFUL\n", 0),
                ("> Task :runClient\n" + PASSING_LOG, 0),
            ],
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        calls = result.gradle_args.splitlines()
        self.assertTrue(calls[0].startswith(":core:publishMavenJava"), calls)
        self.assertTrue(calls[1].startswith(":core:publishMavenJava"), calls)
        self.assertIn("runClient", calls[2])

    def test_a_test_failure_is_not_retried(self):
        result = self.run_script(FAILING_LOG, 1)

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("tests failed", result.stderr)
        self.assertEqual(len(result.gradle_args.splitlines()), 1)
        self.assertNotIn("failed fetching what it needs", result.stderr)

    def test_a_game_that_ran_is_not_retried_for_a_download_like_line_in_its_log(self):
        # The run phase reads its whole log as the game's, so a message that looks like the download
        # failure could be the game's own. Gradle's runClient line says the game started, and a game
        # that ran is never repeated.
        log = (
            "> Task :loaders:fake-loader:runClient\n"
            "Failed to get asset: something the game logged\n"
        )

        result = self.run_script(log, 3)

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("build/game process exited (exit code 3)", result.stderr)
        self.assertEqual(len(result.gradle_args.splitlines()), 1)
        self.assertNotIn("failed fetching what it needs", result.stderr)

    def test_an_unrecognised_gradle_failure_is_not_retried(self):
        result = self.run_script(UNRECOGNISED_FAILURE_LOG, 1, phase="build-run")

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Gradle failed to build fake-loader", result.stderr)
        self.assertEqual(len(result.gradle_args.splitlines()), 1)
        self.assertNotIn("failed fetching what it needs", result.stderr)

    def test_a_production_install_that_fails_a_download_is_retried_once(self):
        # portablemc exits 1 when one entry of its asset batch resets the connection, and it does
        # not retry that class itself, so the install gets one more launch (#1149). The launcher's
        # own failure lines are printed, URL and reason included, so the job log holds them rather
        # than only the artifact of the run that failed.
        launcher = self.tmp / ".github" / "scripts" / "launch-production.sh"
        launcher.write_text(
            "#!/usr/bin/env bash\n"
            'echo launch >> "$FAKE_PRODUCTION_LAUNCHES"\n'
            'if [ "$(wc -l < "$FAKE_PRODUCTION_LAUNCHES")" -eq 1 ]; then\n'
            "  echo '         [ ERRO ] Failed to download 1 out of 3934 entries...'\n"
            "  echo '         [ ERRO ] https://piston-data.mojang.com/v1/objects/bd65/client-1.12.xml'\n"
            "  echo '                  I/O error: connection reset'\n"
            "  exit 1\n"
            "fi\n"
            "echo '         [  OK  ] Launched'\n"
            f"printf %s {shlex.quote(PASSING_LOG)}\n"
            "sleep 1\n"
        )
        launcher.chmod(0o755)
        universal = self.tmp / "universal.jar"
        universal.write_text("jar\n")
        launches = self.tmp / "production-launches.txt"

        result = self.run_script(
            phase="production",
            extra_env={
                "GRUG_UNIVERSAL_JAR": str(universal),
                "FAKE_PRODUCTION_LAUNCHES": str(launches),
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertEqual(len(launches.read_text().splitlines()), 2)
        self.assertIn("The launcher failed fetching what it needs", result.stderr)
        self.assertIn("client-1.12.xml", result.stderr)
        self.assertIn("I/O error: connection reset", result.stderr)
        self.assertIn("Retrying fake-loader, attempt 2 of 2", result.stderr)

    def test_a_production_install_whose_metadata_fetch_answered_503_is_retried_once(self):
        # The launch stopped before the game existed, so the attempt repeated nothing the game did.
        # Only a server error is retried: a 404 is the host's final answer.
        launcher = self.tmp / ".github" / "scripts" / "launch-production.sh"
        launcher.write_text(
            "#!/usr/bin/env bash\n"
            'echo launch >> "$FAKE_PRODUCTION_LAUNCHES"\n'
            'if [ "$(wc -l < "$FAKE_PRODUCTION_LAUNCHES")" -eq 1 ]; then\n'
            f"  printf %s {shlex.quote(CURL_SERVER_ERROR_LOG)}\n"
            "  exit 22\n"
            "fi\n"
            "echo '         [  OK  ] Launched'\n"
            f"printf %s {shlex.quote(PASSING_LOG)}\n"
            "sleep 1\n"
        )
        launcher.chmod(0o755)
        universal = self.tmp / "universal.jar"
        universal.write_text("jar\n")
        launches = self.tmp / "production-launches.txt"

        result = self.run_script(
            phase="production",
            extra_env={
                "GRUG_UNIVERSAL_JAR": str(universal),
                "FAKE_PRODUCTION_LAUNCHES": str(launches),
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertEqual(len(launches.read_text().splitlines()), 2)
        self.assertIn("The launcher failed fetching what it needs", result.stderr)
        self.assertIn("error: 503", result.stderr)
        self.assertIn("Retrying fake-loader, attempt 2 of 2", result.stderr)

    def test_a_production_metadata_fetch_that_answered_404_is_not_retried(self):
        # A 404 is the host's final answer: the retry exists for a hiccup, so the pattern must not
        # match every curl failure.
        launcher = self.tmp / ".github" / "scripts" / "launch-production.sh"
        launcher.write_text(
            "#!/usr/bin/env bash\n"
            'echo launch >> "$FAKE_PRODUCTION_LAUNCHES"\n'
            "echo 'curl: (22) The requested URL returned error: 404'\n"
            "exit 22\n"
        )
        launcher.chmod(0o755)
        universal = self.tmp / "universal.jar"
        universal.write_text("jar\n")
        launches = self.tmp / "production-launches.txt"

        result = self.run_script(
            phase="production",
            extra_env={
                "GRUG_UNIVERSAL_JAR": str(universal),
                "FAKE_PRODUCTION_LAUNCHES": str(launches),
            },
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(len(launches.read_text().splitlines()), 1)
        self.assertNotIn("Retrying fake-loader", result.stderr)

    def test_a_production_install_that_fails_again_reports_the_launcher_lines(self):
        # A retry that fails the same way is the job's failure: one more attempt is all the script
        # gives it, and the launcher's own lines put the URL and reason in the job log (#1149).
        launcher = self.tmp / ".github" / "scripts" / "launch-production.sh"
        launcher.write_text(
            "#!/usr/bin/env bash\n"
            'echo launch >> "$FAKE_PRODUCTION_LAUNCHES"\n'
            "echo '         [ ERRO ] Failed to download 1 out of 3934 entries...'\n"
            "echo '         [ ERRO ] https://piston-data.mojang.com/v1/objects/bd65/client-1.12.xml'\n"
            "echo '                  I/O error: connection reset'\n"
            "exit 1\n"
        )
        launcher.chmod(0o755)
        universal = self.tmp / "universal.jar"
        universal.write_text("jar\n")
        launches = self.tmp / "production-launches.txt"

        result = self.run_script(
            phase="production",
            extra_env={
                "GRUG_UNIVERSAL_JAR": str(universal),
                "FAKE_PRODUCTION_LAUNCHES": str(launches),
            },
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(len(launches.read_text().splitlines()), 2)
        self.assertIn("Retrying fake-loader, attempt 2 of 2", result.stderr)
        self.assertIn(
            "The install of fake-loader exited (exit code 1) before it reported a launch",
            result.stderr,
        )
        self.assertIn("client-1.12.xml", result.stderr)
        self.assertIn("I/O error: connection reset", result.stderr)

    def test_a_game_after_a_production_launch_is_not_restarted(self):
        # A game that reached the title screen is never repeated, even when the log it leaves holds
        # a line that looks like a download failure: only the install before the launch is retried.
        launcher = self.tmp / ".github" / "scripts" / "launch-production.sh"
        launcher.write_text(
            "#!/usr/bin/env bash\n"
            'echo launch >> "$FAKE_PRODUCTION_LAUNCHES"\n'
            "echo '         [  OK  ] Launched'\n"
            "echo '[GRUG CI] BOOT TO TITLE SCREEN SUCCESSFUL'\n"
            "echo '         [ ERRO ] Failed to download 1 out of 3934 entries...'\n"
            "exit 3\n"
        )
        launcher.chmod(0o755)
        universal = self.tmp / "universal.jar"
        universal.write_text("jar\n")
        launches = self.tmp / "production-launches.txt"

        result = self.run_script(
            phase="production",
            extra_env={
                "GRUG_UNIVERSAL_JAR": str(universal),
                "FAKE_PRODUCTION_LAUNCHES": str(launches),
            },
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(len(launches.read_text().splitlines()), 1)
        self.assertNotIn("Retrying", result.stderr)
        self.assertIn("after reaching the title screen but before passing tests", result.stderr)

    def test_a_production_retry_spends_what_is_left_of_the_install_limit(self):
        # The install limit starts at the first attempt and the retry gets what is left of it, never
        # a second window: a cold-cache install that is merely slow is not restarted with a fresh
        # 600 s, and two attempts cannot outlast the job's own 25 minutes (#1149).
        launcher = self.tmp / ".github" / "scripts" / "launch-production.sh"
        launcher.write_text(
            "#!/usr/bin/env bash\n"
            'echo launch >> "$FAKE_PRODUCTION_LAUNCHES"\n'
            'if [ "$(wc -l < "$FAKE_PRODUCTION_LAUNCHES")" -eq 1 ]; then\n'
            "  sleep 5\n"
            "  echo '         [ ERRO ] Failed to download 1 out of 3934 entries...'\n"
            "  exit 1\n"
            "fi\n"
            "sleep 5\n"
            "echo '         [  OK  ] Launched'\n"
            f"printf %s {shlex.quote(PASSING_LOG)}\n"
            "sleep 1\n"
        )
        launcher.chmod(0o755)
        universal = self.tmp / "universal.jar"
        universal.write_text("jar\n")
        launches = self.tmp / "production-launches.txt"

        result = self.run_script(
            phase="production",
            extra_env={
                "GRUG_UNIVERSAL_JAR": str(universal),
                "FAKE_PRODUCTION_LAUNCHES": str(launches),
                "GRUG_CI_INSTALL_TIMEOUT": "8",
                "GRUG_CI_RUN_TIMEOUT": "20",
            },
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(len(launches.read_text().splitlines()), 2)
        self.assertIn(
            "The install of fake-loader used its 8s limit without reporting a game start",
            result.stderr,
        )

    def write_production_launcher(
        self, install_seconds: float, game_seconds: float = 0.0
    ) -> dict[str, str]:
        # A launch-production.sh whose install takes install_seconds and then reports the launch the
        # way portablemc 5.0.6 does once it has spawned the game process, followed by a game that
        # prints the passing log game_seconds later. The install prints a line of the progress a
        # Forge install writes while it downloads.
        launcher = self.tmp / ".github" / "scripts" / "launch-production.sh"
        launcher.write_text(
            "#!/usr/bin/env bash\n"
            "echo '         [  ..  ] Fetching installer libraries'\n"
            f"sleep {install_seconds}\n"
            "echo '         [  OK  ] Launched'\n"
            f"sleep {game_seconds}\n"
            f"printf %s {shlex.quote(PASSING_LOG)}\n"
            "sleep 1\n"
        )
        launcher.chmod(0o755)
        universal = self.tmp / "universal.jar"
        universal.write_text("jar\n")
        return {"GRUG_UNIVERSAL_JAR": str(universal)}

    def test_a_slow_production_install_does_not_spend_the_game_budget(self):
        # The install takes longer than the game's 2s limit and the game then passes inside it. An
        # install without a limit of its own spends the game's budget and reads as a game that never
        # reached the title screen (#725).
        env = self.write_production_launcher(install_seconds=4)

        result = self.run_script(
            phase="production",
            extra_env={**env, "GRUG_CI_RUN_TIMEOUT": "2", "GRUG_CI_INSTALL_TIMEOUT": "20"},
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertIn("The install of fake-loader finished", result.stdout)

    def test_a_production_install_that_never_finishes_fails_on_the_install_limit(self):
        # Nothing reports a launch and nothing exits, so the install's own limit has to end the run,
        # and its message has to name the install rather than a title screen the game never reached.
        env = self.write_production_launcher(install_seconds=30)

        result = self.run_script(
            phase="production",
            extra_env={**env, "GRUG_CI_RUN_TIMEOUT": "20", "GRUG_CI_INSTALL_TIMEOUT": "2"},
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn(
            "The install of fake-loader used its 2s limit without reporting a game start",
            result.stderr,
        )
        self.assertIn("raise GRUG_CI_INSTALL_TIMEOUT", result.stderr)
        self.assertNotIn("waiting for fake-loader to reach the title screen", result.stderr)

    def test_the_game_after_a_production_install_keeps_its_own_limit(self):
        # The install is instant and the game then runs past its own 2s limit: the deadline the
        # launch resets has to be the game's, never the install's.
        env = self.write_production_launcher(install_seconds=0, game_seconds=5)

        result = self.run_script(
            phase="production",
            extra_env={**env, "GRUG_CI_RUN_TIMEOUT": "2", "GRUG_CI_INSTALL_TIMEOUT": "20"},
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn(
            "Timed out after 2s waiting for fake-loader to reach the title screen", result.stderr
        )
        self.assertNotIn("without reporting a game start", result.stderr)

    def test_a_retry_that_fails_again_fails_the_job_with_its_own_output(self):
        compile_log = (
            "> Task :loaders:fake-loader:compileJava FAILED\n"
            "src/main/java/Broken.java:3: error: ';' expected\n"
            "FAILURE: Build failed with an exception.\n"
            "* What went wrong:\n"
            "Execution failed for task ':loaders:fake-loader:compileJava'.\n"
        )

        result = self.run_script(
            phase="build-run",
            sequence=[(LOOM_DOWNLOAD_FAILURE_LOG, 1), (compile_log, 1)],
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Gradle failed to build fake-loader", result.stderr)
        self.assertIn("Broken.java:3: error: ';' expected", result.stderr)
        # Exactly one retry: a second failure is the job's failure, not another attempt.
        self.assertEqual(len([c for c in result.gradle_args.splitlines() if "runClient" in c]), 2)

    def write_slow_build(self, build_seconds: float, game_seconds: float) -> None:
        # A gradlew whose build takes build_seconds before it starts the game, and whose game then
        # prints the passing log after game_seconds.
        gradlew = self.tmp / "gradlew"
        gradlew.write_text(
            "#!/usr/bin/env bash\n"
            'printf \'%s\\n\' "$*" >> "$FAKE_GRADLE_ARGS"\n'
            'case "$*" in *runClient*) ;; *) exit 0 ;; esac\n'
            f"printf %s {shlex.quote(self.BUILD_LOG)}\n"
            f"sleep {build_seconds}\n"
            f"printf %s {shlex.quote(self.GAME_START)}\n"
            f"sleep {game_seconds}\n"
            f"printf %s {shlex.quote(PASSING_LOG)}\n"
            "sleep 1\n"
        )

    def test_the_run_timeout_starts_when_the_game_does(self):
        # The build takes longer than the 3s limit and the game 1s, so a limit that started at the
        # launch would time out and one that starts at the game's start passes.
        self.write_slow_build(build_seconds=5, game_seconds=1)

        result = self.run_script("", 0, {"GRUG_CI_RUN_TIMEOUT": "3"}, phase="build-run")

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)

    def test_the_run_timeout_still_covers_the_game(self):
        self.write_slow_build(build_seconds=0, game_seconds=10)

        result = self.run_script("", 0, {"GRUG_CI_RUN_TIMEOUT": "3"}, phase="build-run")

        self.assertNotEqual(result.returncode, 0)
        self.assertIn(
            "Timed out after 3s waiting for fake-loader to reach the title screen", result.stderr
        )
        # A timed-out leg is the one whose stack nobody has after it ends, so it dumps what
        # jvm-pids.py selects from the fake jcmd. Without the helper staged and on the path of the
        # fake repository, this line is absent and the case read as a leg that dumped nothing.
        self.assertIn("==> Thread dump of JVM", result.stderr)
        self.assertIn(THREAD_DUMP, result.stderr)

    def test_a_build_that_never_ends_times_out_as_a_build(self):
        gradlew = self.tmp / "gradlew"
        gradlew.write_text(
            "#!/usr/bin/env bash\n"
            'printf \'%s\\n\' "$*" >> "$FAKE_GRADLE_ARGS"\n'
            'case "$*" in *runClient*) echo "> Task :loaders:fake-loader:compileJava"; sleep 30 ;; esac\n'
        )

        result = self.run_script("", 0, {"GRUG_CI_BUILD_TIMEOUT": "2"}, phase="build-run")

        self.assertNotEqual(result.returncode, 0)
        self.assertIn(
            "Timed out after 2s building fake-loader, before its game started", result.stderr
        )

    def add_mod(self, name: str, tests: int) -> None:
        code = self.tmp / "mods" / name / "code"
        code.mkdir(parents=True)
        for index in range(tests):
            (code / f"t{index}-Test.grug").write_text("export run() {}\n")

    def add_about(
        self, name: str, loaders: list[str] | None = None, raw: str | None = None
    ) -> None:
        """Gives a mod an about.json: declaring loaders, omitting the key, or holding raw text."""
        about = self.tmp / "mods" / name / "about.json"
        if raw is not None:
            about.write_text(raw)
        elif loaders is None:
            about.write_text("{}\n")
        else:
            about.write_text(json.dumps({"loaders": loaders}))

    def selected_log(self, count: int) -> str:
        return f"[GRUG CI] Running {count} tests...\n[GRUG CI] ALL {count} TESTS PASSED\n"

    def test_selecting_mods_counts_only_their_tests(self):
        # fake has 1 test, other 2 and empty none: the full run is 3 and the run of other is 2, which
        # is the number the game prints, so a count that ignored the selection would time out.
        self.add_mod("other", 2)
        self.add_mod("empty", 0)

        result = self.run_script(self.selected_log(2), 0, {"GRUG_CI_MODS": "other"})

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("passed all tests", result.stdout)
        self.assertIn("(2 tests)", result.stdout)

    def test_an_unset_empty_or_blank_selection_counts_every_test(self):
        self.add_mod("other", 2)

        for extra in ({}, {"GRUG_CI_MODS": ""}, {"GRUG_CI_MODS": " \t "}):
            result = self.run_script(self.selected_log(3), 0, extra)

            self.assertEqual(result.returncode, 0, (extra, result.stderr))
            self.assertNotIn("GRUG_CI_MODS selects", result.stdout)

    def test_a_selection_is_trimmed_and_counts_a_repeated_mod_once(self):
        self.add_mod("other", 2)

        result = self.run_script(self.selected_log(3), 0, {"GRUG_CI_MODS": " other , fake,other"})

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("(3 tests)", result.stdout)

    def test_a_selected_mod_without_tests_expects_none(self):
        self.add_mod("empty", 0)

        result = self.run_script(self.selected_log(0), 0, {"GRUG_CI_MODS": "empty"})

        self.assertEqual(result.returncode, 0, result.stderr)

    # A mod's about.json loaders decides which loaders run its tests (#910).

    def test_a_mod_that_does_not_declare_this_loader_runs_no_test(self):
        # fake has 1 test and other 2, and other declares another loader, so the game prints 1 and
        # the script has to expect that rather than 3.
        self.add_mod("other", 2)
        self.add_about("other", ["some-other-loader"])

        result = self.run_script(self.selected_log(1), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("other declares some-other-loader, which is not fake-loader", result.stderr)
        self.assertIn("(1 tests)", result.stdout)

    def test_a_mod_that_declares_this_loader_runs_its_tests(self):
        self.add_mod("other", 2)
        self.add_about("other", ["fake-loader", "some-other-loader"])

        result = self.run_script(self.selected_log(3), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("some-other-loader", result.stderr)

    def test_an_about_json_without_the_key_runs_every_test(self):
        self.add_mod("other", 2)
        self.add_about("other")

        result = self.run_script(self.selected_log(3), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("mod-loaders", result.stderr)

    def test_an_about_json_that_does_not_parse_runs_the_mod_anyway(self):
        # A declaration that cannot be read is not evidence for skipping: the run happens.
        self.add_mod("other", 2)
        self.add_about("other", raw="{not json")

        result = self.run_script(self.selected_log(3), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("does not parse", result.stderr)

    def test_the_narrowed_selection_reaches_the_game_through_the_environment(self):
        self.add_mod("other", 2)
        self.add_about("other", ["some-other-loader"])
        gradlew = self.tmp / "gradlew"
        gradlew.write_text(
            GRADLE.replace(
                'cat "$FAKE_GRADLE_LOG"',
                'cat "$FAKE_GRADLE_LOG"; echo "mods=[${GRUG_CI_MODS-unset}]"',
            )
        )

        result = self.run_script(self.selected_log(1), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("mods=[fake]", result.stdout)

    def test_a_selection_left_with_no_supported_mod_runs_every_one_of_them(self):
        # Running nothing would pass the run with no test at all, which is the one answer worse
        # than running more than was asked for.
        self.add_mod("other", 2)
        self.add_about("other", ["some-other-loader"])

        result = self.run_script(self.selected_log(2), 0, {"GRUG_CI_MODS": "other"})

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("No mod that was asked for declares fake-loader", result.stdout)
        self.assertIn("(2 tests)", result.stdout)

    def test_a_helper_that_cannot_run_keeps_every_mod(self):
        self.add_mod("other", 2)
        self.add_about("other", ["some-other-loader"])
        (self.tmp / ".github" / "scripts" / "mod-loaders.py").unlink()

        result = self.run_script(self.selected_log(3), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("mod-loaders.py could not be run", result.stdout + result.stderr)

    def test_a_declaration_naming_a_loader_that_is_no_longer_there_runs_the_mod(self):
        # A renamed or removed loader leaves its name behind in a mod's set, and validate-about.yml
        # does not run on the pull request that removed the directory. Trusting the set would drop
        # the mod here and the job would pass having run none of its tests.
        self.add_mod("other", 2)
        self.add_about("other", ["some-loader-that-was-removed"])

        result = self.run_script(self.selected_log(3), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("which is no directory under loaders/", result.stderr)
        self.assertIn("runs on every loader", result.stderr)

    def test_a_carriage_return_from_the_helper_breaks_neither_the_count_nor_the_selection(self):
        # Windows writes the helper's line ending as \r\n. The last name would become "fake\r",
        # which counts no test and would be handed to the game as a mod that does not exist, so the
        # shell strips it before either uses the line.
        self.add_mod("other", 2)
        (self.tmp / ".github" / "scripts" / "mod-loaders.py").write_text(
            "#!/usr/bin/env python3\nimport sys\nsys.stdout.write('fake\\r\\n')\n"
        )
        gradlew = self.tmp / "gradlew"
        gradlew.write_text(
            GRADLE.replace(
                'cat "$FAKE_GRADLE_LOG"',
                'cat "$FAKE_GRADLE_LOG"; echo "mods=[${GRUG_CI_MODS-unset}]"',
            )
        )

        result = self.run_script(self.selected_log(1), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("(1 tests)", result.stdout)
        self.assertIn("mods=[fake]", result.stdout)
        self.assertNotIn("mods=[fake\\r]", result.stdout)

    def add_coverage_tests(self, names: list[str]) -> None:
        tests = self.tmp / "mods" / "coverage" / "tests"
        tests.mkdir(parents=True, exist_ok=True)
        for name in names:
            (tests / f"{name}-Test.grug").write_text("export tick() {}\n")

    def test_a_carried_over_coverage_test_is_not_expected_to_pass(self):
        # fake has 1 test and coverage 2, so the full run is 3. The game skips the carried-over
        # test, so it reports 2, and the script's own count has to lose it to accept that.
        self.add_coverage_tests(["a", "b"])

        result = self.run_script(
            self.selected_log(2), 0, {"GRUG_CI_COVERAGE_CARRY_OVER": "coverage/tests/a-Test.grug"}
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("carries over 1 coverage test(s)", result.stdout)
        self.assertIn("coverage/tests/a-Test.grug", result.stdout)

    def test_a_legs_own_test_is_run_rather_than_carried_over(self):
        # A pull request can carry over the very test a narrowed leg is there to run, which left the
        # leg expecting 0 tests and passing having run none (#3237).
        self.add_coverage_tests(["a", "b"])
        shutil.copy(SCRIPTS / "leg-selection.py", self.tmp / ".github" / "scripts")
        env = {
            "GRUG_CI_TESTS": "coverage/tests/a-Test.grug",
            "GRUG_CI_COVERAGE_CARRY_OVER": "coverage/tests/a-Test.grug,coverage/tests/b-Test.grug",
        }
        game = 'echo "carry-over=[$GRUG_CI_COVERAGE_CARRY_OVER]"\ncat "$FAKE_GRADLE_LOG"'
        gradlew = self.tmp / "gradlew"
        gradlew.write_text(GRADLE.replace('cat "$FAKE_GRADLE_LOG"', game))

        result = self.run_script(self.selected_log(1), 0, env)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("(1 tests)", result.stdout)
        self.assertIn("carry-over=[coverage/tests/b-Test.grug]", result.stdout)

        result = self.run_script(self.selected_log(0), 0, env)

        self.assertNotEqual(result.returncode, 0, result.stdout)

    def write_skip_list(self) -> None:
        shutil.copy(SCRIPTS / "leg-selection.py", self.tmp / ".github" / "scripts")
        skips = self.tmp / "loaders" / "fake-loader" / "ci-skip-tests.txt"
        skips.write_text("# why\n\nb-Test.grug\n")

    def test_a_loaders_skip_list_selects_every_other_coverage_test(self):
        self.add_coverage_tests(["a", "b", "forwarded_c"])
        self.write_skip_list()
        game = 'echo "tests=[$GRUG_CI_TESTS]"\ncat "$FAKE_GRADLE_LOG"'
        (self.tmp / "gradlew").write_text(GRADLE.replace('cat "$FAKE_GRADLE_LOG"', game))

        result = self.run_script(self.selected_log(1), 0)

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("tests=[coverage/tests/a-Test.grug]", result.stdout)

    def test_a_skip_list_that_leaves_no_coverage_test_fails(self):
        # An empty GRUG_CI_TESTS runs every test, the skipped one too (#3315).
        self.add_coverage_tests(["b", "forwarded_c"])
        self.write_skip_list()

        result = self.run_script(self.selected_log(0), 0)

        self.assertEqual(result.returncode, 2, result.stdout)
        self.assertIn("leave no coverage test", result.stderr)

    def test_a_skip_list_leaves_a_mods_directory_without_coverage_tests_alone(self):
        # A reference run stages its own mods directory, which holds no coverage test (#2438).
        self.add_coverage_tests(["a"])
        self.write_skip_list()
        harness = self.tmp / "harness"
        shutil.copytree(self.tmp / "mods" / "fake", harness / "fake")

        result = self.run_script(self.selected_log(1), 0, {"GRUG_MODS_DIR": str(harness)})

        self.assertEqual(result.returncode, 0, result.stderr)

    def test_a_test_selection_that_executes_nothing_fails(self):
        self.add_coverage_tests(["forwarded_a"])
        shutil.copy(SCRIPTS / "leg-selection.py", self.tmp / ".github" / "scripts")

        result = self.run_script(
            self.selected_log(0), 0, {"GRUG_CI_TESTS": "coverage/tests/forwarded_a-Test.grug"}
        )

        self.assertEqual(result.returncode, 2, result.stdout)
        self.assertIn("selects no test this run executes", result.stderr)

    def test_a_carried_over_forwarded_test_is_not_subtracted_from_the_expected_count(self):
        # The expected count leaves a forwarded_ test out, because a client's run never counts it.
        # Carrying one over has to subtract nothing then: the game skips it either way, so
        # subtracting it expects one test fewer than the game reports and fails a green run
        # (#1084). Both names are still reported as carried over, since both are.
        self.add_coverage_tests(["a", "forwarded_b"])

        result = self.run_script(
            self.selected_log(1),
            0,
            {
                "GRUG_CI_COVERAGE_CARRY_OVER": (
                    "coverage/tests/a-Test.grug,coverage/tests/forwarded_b-Test.grug"
                )
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("carries over 2 coverage test(s)", result.stdout)
        self.assertIn("coverage/tests/a-Test.grug", result.stdout)
        self.assertIn("coverage/tests/forwarded_b-Test.grug", result.stdout)

    def test_a_forwarded_only_carry_over_is_reported_in_full(self):
        # Nothing is subtracted here, because the count never included either test, but both were
        # carried over and the message has to say so: a list with no name after the colon reads
        # as if nothing was carried.
        self.add_coverage_tests(["forwarded_a", "forwarded_b"])

        result = self.run_script(
            self.selected_log(1),
            0,
            {
                "GRUG_CI_COVERAGE_CARRY_OVER": (
                    "coverage/tests/forwarded_a-Test.grug,coverage/tests/forwarded_b-Test.grug"
                )
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("carries over 2 coverage test(s)", result.stdout)
        self.assertIn("coverage/tests/forwarded_a-Test.grug", result.stdout)
        self.assertIn("coverage/tests/forwarded_b-Test.grug", result.stdout)

    def test_a_run_that_passed_the_uncarried_count_still_fails(self):
        # The subtraction is what the check depends on: the same run, counted as if nothing were
        # carried over, is a run that did not pass every test it was asked to.
        self.add_coverage_tests(["a", "b"])

        result = self.run_script(
            self.selected_log(3), 0, {"GRUG_CI_COVERAGE_CARRY_OVER": "coverage/tests/a-Test.grug"}
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("exited", result.stderr)

    def test_a_repeated_carry_over_name_counts_once(self):
        # A repeated name is one test, as the runner treats it: subtracting it twice would expect
        # one test fewer than the game runs and fail a green run.
        self.add_coverage_tests(["a", "b"])

        result = self.run_script(
            self.selected_log(2),
            0,
            {
                "GRUG_CI_COVERAGE_CARRY_OVER": (
                    "coverage/tests/a-Test.grug, coverage/tests/a-Test.grug"
                )
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("carries over 1 coverage test(s)", result.stdout)

    def test_a_selection_that_includes_coverage_subtracts_its_carried_over_test(self):
        self.add_coverage_tests(["a", "b"])

        result = self.run_script(
            self.selected_log(1),
            0,
            {
                "GRUG_CI_MODS": "coverage",
                "GRUG_CI_COVERAGE_CARRY_OVER": "coverage/tests/b-Test.grug",
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("(2 tests)", result.stdout)

    def test_a_selection_that_runs_no_coverage_test_cannot_carry_one_over(self):
        # A list of names with nothing being counted for the gate is refused rather than passed to
        # the runner. A forwarded_ name is no exception: it subtracts nothing, but it still says a
        # coverage test was carried over, and this selection runs none.
        self.add_coverage_tests(["a", "forwarded_b"])

        for name in ("a", "forwarded_b"):
            result = self.run_script(
                PASSING_LOG,
                0,
                {
                    "GRUG_CI_MODS": "fake",
                    "GRUG_CI_COVERAGE_CARRY_OVER": f"coverage/tests/{name}-Test.grug",
                },
            )

            self.assertEqual(result.returncode, 2, (name, result.stderr))
            self.assertIn("runs no coverage test", result.stderr)
            self.assertEqual(result.gradle_args, "")

    def test_an_empty_carry_over_entry_fails_before_the_game_starts(self):
        self.add_coverage_tests(["a"])
        for value in (
            "coverage/tests/a-Test.grug,",
            ",coverage/tests/a-Test.grug",
            "coverage/tests/a-Test.grug,,coverage/tests/a-Test.grug",
            ",",
        ):
            result = self.run_script(PASSING_LOG, 0, {"GRUG_CI_COVERAGE_CARRY_OVER": value})

            self.assertEqual(result.returncode, 2, (value, result.stderr))
            self.assertIn("empty entry", result.stderr)
            self.assertEqual(result.gradle_args, "")
            (self.tmp / "gradle-args.txt").unlink(missing_ok=True)

    def test_a_carry_over_name_that_is_no_coverage_test_fails_before_the_game_starts(self):
        self.add_coverage_tests(["a"])
        for value, message in (
            ("fake/tests/a-Test.grug", "not a coverage test"),
            ("coverage/tests/missing-Test.grug", "has no such coverage test"),
            ("coverage/code/a-Test.grug", "has no such coverage test"),
            ("coverage/tests", "has no such coverage test"),
        ):
            result = self.run_script(PASSING_LOG, 0, {"GRUG_CI_COVERAGE_CARRY_OVER": value})

            self.assertEqual(result.returncode, 2, (value, result.stderr))
            self.assertIn(message, result.stderr)
            self.assertEqual(result.gradle_args, "")
            (self.tmp / "gradle-args.txt").unlink(missing_ok=True)

    def test_an_unset_blank_or_empty_carry_over_changes_nothing(self):
        self.add_coverage_tests(["a"])

        for extra in (
            {},
            {"GRUG_CI_COVERAGE_CARRY_OVER": ""},
            {"GRUG_CI_COVERAGE_CARRY_OVER": " \t "},
        ):
            result = self.run_script(self.selected_log(2), 0, extra)

            self.assertEqual(result.returncode, 0, (extra, result.stderr))
            self.assertNotIn("carries over", result.stdout)

    def test_the_selection_reaches_the_game_through_the_environment(self):
        # The game is a child of the script, so an exported variable is all it takes; a fake gradlew
        # that prints what it sees stands in for the game.
        self.add_mod("other", 2)
        gradlew = self.tmp / "gradlew"
        gradlew.write_text(
            GRADLE.replace(
                'cat "$FAKE_GRADLE_LOG"',
                'cat "$FAKE_GRADLE_LOG"; echo "mods=[${GRUG_CI_MODS-unset}]"',
            )
        )

        result = self.run_script(self.selected_log(2), 0, {"GRUG_CI_MODS": "other"})

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("mods=[other]", result.stdout)

    def test_a_selected_name_that_is_no_mod_fails_before_the_game_starts(self):
        # The full count is 1 and the log below would pass it: only the early refusal says the typo
        # ran nothing.
        for value in ("typo", "fake,typo", "Fake", "fak"):
            result = self.run_script(PASSING_LOG, 0, {"GRUG_CI_MODS": value})

            self.assertEqual(result.returncode, 2, (value, result.stderr))
            self.assertIn("GRUG_CI_MODS names the mod", result.stderr)
            self.assertIn("The mods are: fake", result.stderr)
            self.assertEqual(result.gradle_args, "")
            (self.tmp / "gradle-args.txt").unlink(missing_ok=True)

    def test_an_empty_or_path_like_entry_fails_before_the_game_starts(self):
        for value, message in (
            ("fake,", "empty entry"),
            (",fake", "empty entry"),
            ("fake,,fake", "empty entry"),
            (",", "empty entry"),
            ("fake/code", "not a mod directory name"),
            ("..", "not a mod directory name"),
            (".", "not a mod directory name"),
        ):
            result = self.run_script(PASSING_LOG, 0, {"GRUG_CI_MODS": value})

            self.assertEqual(result.returncode, 2, (value, result.stderr))
            self.assertIn(message, result.stderr)
            self.assertEqual(result.gradle_args, "")


def main(argv: list[str]) -> int:
    """Runs every case in a process of its own, side by side, unless argv names cases."""
    jobs, args = parallel_test_runner.parse_jobs(argv)
    if args:
        # Anything unittest understands, a case name or -v for one, keeps the single-process run.
        unittest.main(argv=[sys.argv[0], *args])
    commands = []
    for group in unittest.defaultTestLoader.loadTestsFromModule(sys.modules[__name__]):
        for case in group:
            label = case.id().split(".", 1)[1]
            commands.append((label, [sys.executable, str(Path(__file__).resolve()), label]))
    return parallel_test_runner.run(commands, jobs)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
