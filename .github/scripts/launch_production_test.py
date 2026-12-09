#!/usr/bin/env python3
"""Tests that the StationAPI jar is cached and digest-checked, not fetched with a bare curl (#3106).

The b1.7.3-stationapi installed launch used to fetch StationAPI with a single `curl --fail`, so a
single connection refused from maven.glass-launcher.net ended the install and reddened every
installed leg of that loader and `main`. The jar now comes from the pinned GitHub release asset
(byte-identical to the Maven artifact), is checked against its pinned sha256, falls back to the
Maven host only when GitHub does not answer with the pinned bytes, and lives in launcher.sh's cache,
which the installed jobs restore.

The launch is run against a fake repository, a fake portablemc and a fake curl whose body the test
rewrites the pinned digest for: a cached jar must copy into the game without any request, a cold
cache must fetch through cached_download's retries, a partial or wrong body must be discarded before
it reaches the game, and a failed cold fetch must leave no jar and say where the jar belongs. The
installed jobs' cache steps are checked against the script's path and key, so the two ends cannot
drift apart without a red test.
"""

import hashlib
import os
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

import yaml

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[1]
BUILD = REPO / ".github" / "workflows" / "build.yml"
LOADER = "b1.7.3-stationapi"
VERSION = "2.0.0-alpha.6.2"
# The digest GitHub's release API reports for the tag, and the byte-identical Maven artifact's.
PINNED_SHA256 = "fd557e5d05630e79913e9cf422804039be0117b45a1e9f0e03dcc89eddc22602"
GITHUB_URL = (
    "https://github.com/ModificationStation/StationAPI/releases/download/"
    f"{VERSION}/StationAPI-{VERSION}.jar"
)
MAVEN_URL = (
    "https://maven.glass-launcher.net/releases/net/modificationstation/StationAPI/"
    f"{VERSION}/StationAPI-{VERSION}.jar"
)
# The fake jar the test's curl serves, and the digest the copied script is rewritten to pin, so the
# check is exercised without needing the real 32 MB artifact.
FAKE_JAR = b"stationapi jar"
FAKE_SHA256 = hashlib.sha256(FAKE_JAR).hexdigest()
# The directory build.yml restores, relative to the runner's home, and the path launch-production.sh
# keeps the jar in under CACHE_DIR, whose default is ${HOME}/.cache/grug-production.
CACHE_PATH = "~/.cache/grug-production/stationapi"
JOB_NAMES = ("production", "windows-installed")

# Records its arguments and answers `Launched`, so a completed branch ends there.
FAKE_PORTABLEMC = """\
#!/usr/bin/env bash
printf '%s\\n' "$@" >>"$PORTABLECMC_LOG"
exit 0
"""

# Records every call, so a warm cache can prove it made none, and answers the -o path a cold cache
# asks for as CURL_MODE says: the pinned bytes, a body cut off halfway, a body from the wrong jar,
# or a connection refused.
FAKE_CURL = """\
#!/usr/bin/env bash
printf '%s\\n' "$*" >>"$CURL_LOG"
output=
while [ "$#" -gt 0 ]; do
  case "$1" in
    -o) output="$2"; shift 2 ;;
    *) shift ;;
  esac
done
case "${CURL_MODE:-fail}" in
  success) printf '%s' "$CURL_BODY" >"$output"; exit 0 ;;
  wrong) printf 'a different jar' >"$output"; exit 0 ;;
  # A body cut off halfway, which is what cached_download's .part name exists for.
  partial) printf 'half a jar' >"$output" ;;
esac
echo "curl: (7) Failed to connect to maven.glass-launcher.net port 443" >&2
exit 7
"""


def steps(job_name):
    document = yaml.safe_load(BUILD.read_text())
    return document["jobs"][job_name]["steps"]


def step_named(job_name, name):
    found = [step for step in steps(job_name) if step.get("name") == name]
    if len(found) != 1:
        raise AssertionError(f"{job_name} has {len(found)} steps named {name!r}")
    return found[0]


class LaunchProductionTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, True)
        repo = self.tmp / "repo"
        scripts = repo / ".github" / "scripts"
        scripts.mkdir(parents=True)
        shutil.copy(HERE / "launcher.sh", scripts / "launcher.sh")
        script = (HERE / "launch-production.sh").read_text()
        # The real artifact cannot be committed to the test, so the copy pins the fake body's
        # digest; test_the_release_asset_is_the_pinned_source checks the real constant.
        self.assertIn(PINNED_SHA256, script)
        (scripts / "launch-production.sh").write_text(script.replace(PINNED_SHA256, FAKE_SHA256))
        profiles = repo / ".github" / "launcher-profiles"
        profiles.mkdir()
        (profiles / "fabric-loader-0.17.3-b1.7.3.json").write_text("{}\n")
        loader = repo / "loaders" / LOADER
        loader.mkdir(parents=True)
        (loader / "gradle.properties").write_text(
            f"minecraft_version = b1.7.3\nloader_version = 0.17.3\nstationapi_version = {VERSION}\n"
        )
        (repo / "mods" / "coverage").mkdir(parents=True)
        self.scripts = scripts
        self.jar = self.tmp / "jar" / "grug.jar"
        self.jar.parent.mkdir()
        self.jar.write_text("grug")
        self.game = self.tmp / "game"
        self.cache = self.tmp / "cache"
        # cached_download's callers all hit the cache on the paths this test drives, so the LWJGL
        # files are already there and only the StationAPI fetch can reach the fake curl.
        lwjgl = self.cache / "lwjgl-2.9.4+legacyfabric.17"
        lwjgl.mkdir(parents=True)
        for name in (
            "lwjgl-2.9.4+legacyfabric.17.jar",
            "lwjgl_util-2.9.4+legacyfabric.17.jar",
            "lwjgl-platform-2.9.4+legacyfabric.17-natives-linux.jar",
        ):
            (lwjgl / name).write_text("lwjgl")
        bin_dir = self.cache / "portablemc-5.0.6" / "bin"
        bin_dir.mkdir(parents=True)
        (bin_dir / "portablemc").write_text(FAKE_PORTABLEMC)
        (bin_dir / "portablemc").chmod(0o755)
        self.fakes = self.tmp / "bin"
        self.fakes.mkdir()
        (self.fakes / "curl").write_text(FAKE_CURL)
        (self.fakes / "curl").chmod(0o755)
        self.curl_log = self.tmp / "curl.log"
        self.portablemc_log = self.tmp / "portablemc.log"

    @property
    def cached_jar(self):
        return self.cache / "stationapi" / f"StationAPI-{VERSION}.jar"

    @property
    def game_jar(self):
        return self.game / "mods" / f"StationAPI-{VERSION}.jar"

    def cache_fake_jar(self):
        self.cached_jar.parent.mkdir(parents=True)
        self.cached_jar.write_bytes(FAKE_JAR)

    def run_launch(self, mode):
        env = dict(
            os.environ,
            PATH=f"{self.fakes}:{os.environ['PATH']}",
            GRUG_PRODUCTION_CACHE=str(self.cache),
            CURL_MODE=mode,
            CURL_BODY=FAKE_JAR.decode(),
            CURL_LOG=str(self.curl_log),
            PORTABLECMC_LOG=str(self.portablemc_log),
        )
        env.pop("JAVA_HOME", None)
        return subprocess.run(
            [
                "bash",
                str(self.scripts / "launch-production.sh"),
                LOADER,
                str(self.game),
                str(self.jar),
            ],
            env=env,
            capture_output=True,
            text=True,
            timeout=60,
        )

    def curls(self):
        return self.curl_log.read_text() if self.curl_log.exists() else ""

    def test_a_warm_cache_copies_the_jar_without_a_request(self):
        self.cache_fake_jar()
        result = self.run_launch("fail")
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertEqual(self.game_jar.read_bytes(), FAKE_JAR)
        self.assertEqual(self.curls(), "", "a warm cache must not fetch anything")
        self.assertIn("fabric-loader-0.17.3-b1.7.3", self.portablemc_log.read_text())

    def test_a_cold_cache_fetches_the_release_asset_through_cached_downloads_retries(self):
        result = self.run_launch("success")
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        calls = self.curls()
        self.assertIn(GITHUB_URL, calls)
        self.assertNotIn(MAVEN_URL, calls, "GitHub's release asset answers, so no fallback is used")
        # cached_download's contract: a connection that fails is retried, unlike the bare curl the
        # launch used before.
        self.assertIn("--retry 3", calls)
        self.assertIn("--retry-all-errors", calls)
        self.assertEqual(self.cached_jar.read_bytes(), FAKE_JAR)
        self.assertEqual(self.game_jar.read_bytes(), FAKE_JAR)
        self.assertFalse(Path(f"{self.cached_jar}.part").exists())

    def test_a_tampered_cache_entry_is_fetched_again(self):
        self.cached_jar.parent.mkdir(parents=True)
        self.cached_jar.write_bytes(b"tampered")
        result = self.run_launch("success")
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertIn("does not match its pinned sha256", result.stderr)
        self.assertEqual(self.cached_jar.read_bytes(), FAKE_JAR)
        self.assertEqual(self.game_jar.read_bytes(), FAKE_JAR)

    def test_the_maven_host_is_only_a_fallback(self):
        result = self.run_launch("fail")
        self.assertNotEqual(result.returncode, 0)
        calls = self.curls().splitlines()
        self.assertEqual(len(calls), 2, self.curls())
        self.assertIn(GITHUB_URL, calls[0])
        self.assertIn(MAVEN_URL, calls[1])
        self.assertIn("could not be fetched from any pinned source", result.stderr)
        self.assertIn(f"StationAPI-{VERSION}.jar", result.stderr)
        self.assertIn(FAKE_SHA256, result.stderr)
        self.assertFalse(self.cached_jar.exists())
        self.assertFalse(self.game_jar.exists())

    def test_a_partial_or_wrong_body_never_reaches_the_game(self):
        for mode in ("partial", "wrong"):
            with self.subTest(mode=mode):
                shutil.rmtree(self.cache / "stationapi", ignore_errors=True)
                shutil.rmtree(self.game, ignore_errors=True)
                result = self.run_launch(mode)
                self.assertNotEqual(result.returncode, 0)
                self.assertIn("did not answer with a jar whose sha256 is", result.stderr)
                self.assertFalse(self.cached_jar.exists())
                self.assertFalse(Path(f"{self.cached_jar}.part").exists())
                self.assertFalse(self.game_jar.exists())


class CacheStepTest(unittest.TestCase):
    def test_the_release_asset_is_the_pinned_source(self):
        script = (HERE / "launch-production.sh").read_text()
        self.assertIn(PINNED_SHA256, script)
        self.assertIn(
            '"https://github.com/ModificationStation/StationAPI/releases/download/'
            '${stationapi}/StationAPI-${stationapi}.jar"',
            script,
        )
        # The Maven artifact stays a fallback, and the digest check is what admits either source.
        self.assertIn(
            '"https://maven.glass-launcher.net/releases/net/modificationstation/StationAPI/', script
        )
        self.assertIn("sha256sum --check --quiet", script)

    def test_both_installed_jobs_cache_the_directory_the_script_reads(self):
        script = (HERE / "launch-production.sh").read_text()
        self.assertIn(
            'stationapi_jar="${CACHE_DIR}/stationapi/StationAPI-${stationapi}.jar"', script
        )
        for job in JOB_NAMES:
            with self.subTest(job=job):
                step = step_named(job, "Cache the StationAPI jar (b1.7.3-stationapi only)")
                self.assertEqual(step["with"]["path"], CACHE_PATH)
                self.assertIn("matrix.dir == 'b1.7.3-stationapi'", step["if"])

    def test_the_key_names_the_pinned_version(self):
        for job in JOB_NAMES:
            with self.subTest(job=job):
                read = step_named(job, "Read the StationAPI version (b1.7.3-stationapi only)")
                self.assertIn("stationapi_version", read["run"])
                self.assertIn(f"loaders/{LOADER}/gradle.properties", read["run"])
                self.assertEqual(read["id"], "stationapi")
                cache = step_named(job, "Cache the StationAPI jar (b1.7.3-stationapi only)")
                self.assertIn("${{ steps.stationapi.outputs.version }}", cache["with"]["key"])

    def test_the_smoke_job_restores_the_babric_libraries_entry(self):
        # The 2026-12-09 outage also reddened `Babric b1.7.3 without StationAPI`, whose install
        # fetches Babric's own libraries from the same host: it shares the installed job's entry.
        step = step_named("smoke", "Cache the launcher's libraries (Babric only)")
        self.assertEqual(step["if"], "matrix.recipe == 'babric-b1.7.3'")
        self.assertEqual(step["with"]["path"], "~/.cache/grug-production/main/libraries")
        self.assertEqual(
            step["with"]["restore-keys"], f"grug-libraries-v1-${{{{ runner.os }}}}-{LOADER}-"
        )


if __name__ == "__main__":
    unittest.main()
