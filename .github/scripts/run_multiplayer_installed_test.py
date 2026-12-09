#!/usr/bin/env python3
"""Tests the launch shape of .github/scripts/run-multiplayer-installed.sh.

The script installs a dedicated server and an installed client from the universal jar, starts both
with setsid, and samples the pids it backgrounded while the server is not ready and while the client
has not joined. This fixture fakes the install around those launches: a curl that writes an
installer, an installer that writes the two server jars, a python that answers the OSL fetch, and a
java and launch-production.sh that stand in for the two games. What stays real is the script, its
setsid launches and its liveness samples.

The games are fakes, so a passing leg here proves nothing about Minecraft: it proves that the
sampled pids name the launches for as long as they run.
"""

import shutil
import subprocess
import sys
import tempfile
import time
import unittest
import zipfile
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent
LOADER = "b1.7.3-ornithe"

# Hands the fixture's copy of the installer to the -o path the script asks for.
CURL = """\
#!/usr/bin/env bash
out=""
while [ $# -gt 0 ]; do
  if [ "$1" = "-o" ]; then out="$2"; shift 2; continue; fi
  shift
done
[ -n "$out" ] || exit 1
cp "$FAKE_CURL_SOURCE" "$out"
"""

# The two jars the script reads back as a usable install, which are the only thing it wants from the
# installer's output.
INSTALLER = """\
#!/usr/bin/env bash
dir=""
while [ $# -gt 0 ]; do
  if [ "$1" = "-d" ]; then dir="$2"; shift 2; continue; fi
  shift
done
[ -n "$dir" ] || exit 1
mkdir -p "$dir"
printf 'server\\n' > "$dir/server.jar"
printf 'launch\\n' > "$dir/fabric-server-launch.jar"
exit 0
"""

# python3 as the script finds it: the OSL jar it fetches from Modrinth is answered with an empty
# file, and every other call is the real interpreter the fixture was started with.
PYTHON = """\
#!/usr/bin/env bash
if [ "$1" != "-" ]; then exec "$FAKE_REAL_PYTHON" "$@"; fi
program=$(mktemp) || exit 1
trap 'rm -f "$program"' EXIT
cat > "$program"
if grep -q 'api.modrinth.com' "$program"; then
  : > "$3"
  exit 0
fi
exec "$FAKE_REAL_PYTHON" "$@" < "$program"
"""

# The installed server. It records the pid that was launched so the case can tell whether the
# script's group kill ended the game, prints the ready line, and logs the player in only once the
# installed client has started, as a real server does.
JAVA = """\
#!/usr/bin/env bash
printf '%s\\n' "$$" > "${FAKE_SERVER_PID_FILE:?}"
sleep "${FAKE_SERVER_READY_DELAY:-0}"
printf 'Done (1.2s)! For help, type "help"\\n'
while [ ! -e "${FAKE_CLIENT_STARTED:?}" ]; do sleep 0.05; done
printf 'Compiled 1 grug files successfully\\n'
printf 'FakePlayer logged in with entity id 1\\n'
exec sleep 600
"""

# The installed client. It records its pid and its start, and stays up until the script's cleanup
# ends it.
LAUNCH_PRODUCTION = """\
#!/usr/bin/env bash
printf '%s\\n' "$$" > "${FAKE_CLIENT_PID_FILE:?}"
: > "${FAKE_CLIENT_STARTED:?}"
exec sleep 600
"""


class RunMultiplayerInstalledTest(unittest.TestCase):
    """Runs the real script against a fake installation."""

    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp)

        scripts = self.tmp / ".github" / "scripts"
        scripts.mkdir(parents=True)
        for name in ("run-multiplayer-installed.sh", "pin-llvmpipe.sh", "game-crash-patterns.sh"):
            shutil.copy(SCRIPTS / name, scripts / name)
        (scripts / "launch-production.sh").write_text(LAUNCH_PRODUCTION)
        (scripts / "launch-production.sh").chmod(0o755)

        self.bin = self.tmp / "bin"
        self.bin.mkdir()
        for name, content in (
            ("curl", CURL),
            ("java", JAVA),
            ("python3", PYTHON),
        ):
            (self.bin / name).write_text(content)
            (self.bin / name).chmod(0o755)
        self.installer = self.tmp / "installer"
        self.installer.write_text(INSTALLER)

        loader = self.tmp / "loaders" / LOADER
        loader.mkdir(parents=True)
        (loader / "server-version.txt").write_text("b1.7.3\n")
        (loader / "test-save.txt").write_text("fake.zip\n")
        (loader / "gradle.properties").write_text("loader_version=0.5.4\nosl_version=0.15.0\n")

        saves = self.tmp / "test-saves"
        saves.mkdir()
        with zipfile.ZipFile(saves / "fake.zip", "w") as archive:
            archive.writestr("world/level.dat", b"")

        coverage = self.tmp / "mods" / "coverage"
        coverage.mkdir(parents=True)
        (coverage / "about.json").write_text("{}\n")

        self.jar = self.tmp / "universal" / "grug.jar"
        self.jar.parent.mkdir()
        self.jar.write_text("jar\n")

        self.server_pid_file = self.tmp / "server.pid"
        self.client_pid_file = self.tmp / "client.pid"
        self.client_started = self.tmp / "client-started"

    def run_script(self, extra_env=None):
        env = {
            "DISPLAY": ":99",
            "HOME": str(self.tmp),
            "PATH": f"{self.bin}:/usr/bin:/bin:/usr/local/bin",
            "GRUG_UNIVERSAL_JAR": str(self.jar),
            "GRUG_CI_SERVER_TIMEOUT": "30",
            "GRUG_CI_RUN_TIMEOUT": "60",
            "FAKE_CURL_SOURCE": str(self.installer),
            "FAKE_REAL_PYTHON": sys.executable,
            "FAKE_SERVER_PID_FILE": str(self.server_pid_file),
            "FAKE_CLIENT_PID_FILE": str(self.client_pid_file),
            "FAKE_CLIENT_STARTED": str(self.client_started),
        }
        env.update(extra_env or {})
        return subprocess.run(
            [str(self.tmp / ".github" / "scripts" / "run-multiplayer-installed.sh"), LOADER],
            cwd=self.tmp,
            env=env,
            capture_output=True,
            text=True,
            stdin=subprocess.DEVNULL,
            timeout=120,
        )

    def process_ended(self, pid, timeout=2.0):
        # SIGTERM ends the fake at once, but its new parent may not have collected the zombie yet,
        # which is gone for this test's purpose.
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            try:
                if Path(f"/proc/{pid}/stat").read_text().split()[2] == "Z":
                    return True
            except FileNotFoundError:
                return True
            time.sleep(0.02)
        return False

    def test_a_launch_under_a_shell_with_job_control_is_still_seen_as_running(self):
        # setsid forks and exits at once when its caller is already a process group leader, which is
        # what a shell with job control on makes each backgrounded launch, so the pids the waits
        # sample are leaders that are gone while the server and the client are still starting
        # (#3146). SHELLOPTS hands the script that shape on a host whose own shell has job control
        # off, as #3142's case does for run-multiplayer.sh. The server holds its ready line back past
        # the second sample, so no sample can be rescued by the log, and the client is launched only
        # after that line, so the run loop samples both pids too. A bare setsid is judged dead in the
        # readiness wait; with --wait the leg reaches the client, and the cleanup's group kill is what
        # ends both games.
        result = self.run_script(
            {
                "FAKE_SERVER_READY_DELAY": "3",
                "SHELLOPTS": "braceexpand:hashall:interactive-comments:monitor",
            }
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("grug loaded in the dedicated server from the universal jar", result.stdout)
        self.assertNotIn("exited before it was ready", result.stderr)
        self.assertNotIn("exited before a client joined", result.stderr)
        # Both pids the script sampled are game processes, and the group kill ends them.
        for name, pid_file in (
            ("server", self.server_pid_file),
            ("client", self.client_pid_file),
        ):
            pid = int(pid_file.read_text())
            self.assertTrue(self.process_ended(pid), f"the {name} {pid} outlived the script")


if __name__ == "__main__":
    unittest.main()
