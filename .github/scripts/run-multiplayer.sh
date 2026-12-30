#!/usr/bin/env bash
# .github/scripts/run-multiplayer.sh <loader-dir-name>
#
# Runs a loader's suite on a dedicated server with a real client connected to it (#167): the loader's
# runServer in the background, then, once the server says it is ready, its runClient pointed at the
# server through the game's quick play. The server drives the tests (GrugServerRun) and stops itself
# when they end; this script reads its log for the same [GRUG CI] lines run-loader.sh watches, and
# reads the client's log for a crash and for a [GRUG CI] FAIL, because the joined client reports
# what it drew there and that report has to fail the leg (#1101).
#
# The server runs every test, and a client-only call goes to the joined client (#1040). This script
# reads no test file. It waits for `[GRUG CI] ALL <n> TESTS PASSED` with any
# n of at least 1 and prints the line, so a run that selected nothing is not green. GRUG_CI_TESTS, a
# comma separated list of runner paths, narrows the run further for a try-out. The client is not
# started with GRUG_CI, so it opens no world of its own and runs no tests: it is only the player the
# server's tests are built around. GRUG_CI_SERVER_ONLY runs a loader whose adapter has no client
# path yet with no client at all (#2438): the room is built around the save's own player and the
# leg ends on the server's own verdict line.
#
# The 1.20.6 leg is the one with a second player (#1027): run-client-with-second.sh starts it on its
# own X display and its own game directory before the client Gradle asked for, so the two real START
# messages, the room and the held item and cursor have a second real connection to be told apart
# from. Every other loader launches exactly one client.
#
# A loader whose directory holds server-version.txt has no runServer: its dedicated server is a
# game of its own that Ornithe's native installer sets up (a1.1.2_01-ornithe, whose Alpha server
# a0.2.1 is numbered apart from the 1.1.2_01 client, #1021, and b1.7.3-ornithe, #163). The script then builds core's release
# jar and the loader's layer, assembles them into the universal jar a player would drop in, installs
# the server beside it with OSL, and starts it from the jar; the client still comes from runClient.
#
# A standalone loader without server-version.txt (b1.7.3-stationapi, #165) runs the dedicated server
# the way a development client runs: its own Gradle build's runServer, in run-server, after core has
# been published into build/maven for it to resolve.
#
# Needs a display for the client, so run it under xvfb-run. 1.12.2-forge, 1.2.5-forge, 1.20.6-forge,
# 1.7.10-forge,
# a1.1.2_01-ornithe, b1.7.3-ornithe and b1.7.3-stationapi have a server run so far.

set -uo pipefail
# A background job shares this shell's process group instead of getting a group of its own. Each
# launch is put in a session of its own by the setsid below, which then execs in place because it is
# not a group leader, so the pid this script samples and kills is the session leader that names the
# whole launch. A step shell with job control on hands the job its own group, and setsid then forks
# and exits at once, which loses the launch's group and a sample of its pid (#3137).
set +m

if [ "$#" -ne 1 ]; then
  echo "Usage: $0 <loader-dir-name>" >&2
  exit 2
fi
LOADER="$1"
# The script's own directory, resolved before any cd: invoked as ./run-multiplayer.sh from this
# directory, BASH_SOURCE is a bare name and a path built from it after the cd below names the
# repository root instead, so the files sourced later would not be found (#1726).
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
cd "$REPO_ROOT"

LOADER_DIR="loaders/${LOADER}"
if [ ! -d "$LOADER_DIR" ]; then
  echo "No such loader directory: $LOADER_DIR" >&2
  exit 2
fi
if [ -z "${DISPLAY:-}" ]; then
  echo "DISPLAY is not set. Start an X server first, e.g. run under xvfb-run." >&2
  exit 2
fi
# shellcheck source=pin-llvmpipe.sh
. "${SCRIPT_DIR}/pin-llvmpipe.sh"
# What counts as a failure worth another try, and how many attempts a leg may make, shared with
# run-loader.sh so the joined client's build is retried on exactly the failures the server's is
# (#1702).
# shellcheck source=retryable-failure.sh
. "${SCRIPT_DIR}/retryable-failure.sh"
# What counts as a crash of the game, shared with run-loader.sh so a dedicated server's startup crash
# is read with the same shapes that job's game is (#3075).
# shellcheck source=game-crash-patterns.sh
. "${SCRIPT_DIR}/game-crash-patterns.sh"
SERVER_DIR="${REPO_ROOT}/${LOADER_DIR}/run-server"
# The installed Ornithe server, which is the server's toolchain and not its world (#1244). The script
# below wipes run-server and extracts a pristine save into it before every launch, so the install
# lives beside it, in a directory of its own that setup-loader-build caches. A restored job whose
# install matches the key this job computed asks maven.ornithemc.net for neither the installer nor the
# libraries.
ORNITHE_SERVER_DIR="${REPO_ROOT}/${LOADER_DIR}/ornithe-server"
CLIENT_DIR="${REPO_ROOT}/${LOADER_DIR}/run"
SERVER_LOG="${REPO_ROOT}/${LOADER_DIR}/run-server-ci.log"
CLIENT_LOG="${REPO_ROOT}/${LOADER_DIR}/run-client-ci.log"
SECOND_CLIENT_DIR="${REPO_ROOT}/${LOADER_DIR}/run-second"
SECOND_CLIENT_LOG="${SECOND_CLIENT_DIR}/second-client-launch.log"
SECOND_CLIENT_START_FILE="${SECOND_CLIENT_DIR}/start-now"
PORT=25565
SUCCESS_RE='\[GRUG CI\] ALL [1-9][0-9]* TESTS PASSED'
# Forge prints `Done (1.2s)! For help`, Alpha prints `Done! For help`.
READY_RE='Done( \(.*\))?! For help, type "help"'
ORNITHE_INSTALLER_VERSION=0.5.4
SERVER_VERSION=""
if [ -f "${LOADER_DIR}/server-version.txt" ]; then
  SERVER_VERSION=$(tr -d ' \n\r' < "${LOADER_DIR}/server-version.txt")
fi
STANDALONE=false
[ -f "${LOADER_DIR}/root.gradle" ] && STANDALONE=true

# The same crash lines run-loader.sh watches, plus the server's own thread and a server that fails to
# start, and a Rust abort, which kills the process. The shapes are shared from game-crash-patterns.sh
# so the two scripts cannot drift apart (#3075).
crash_re="${GAME_CRASH_RE}|${SERVER_CRASH_RE}|${NATIVE_ABORT_RE}"

# A client whose Gradle already started the game's own task is never repeated, as run-loader.sh's
# run phase holds: the whole log of a run phase is the game's, so a line in it that looks like a
# download failure could be the game's own, and a game that ran is not a flake (#1702).
client_game_start_re='^> Task (:loaders:[^ :]+)?:runClient( |$)'

# The second client is 1.20.6's alone (#1027): that is the leg the second-player test runs on, and
# another client would cost every other leg a boot for a property only this one proves.
SECOND_CLIENT=false
if [ "$LOADER" = "1.20.6-forge" ]; then
  SECOND_CLIENT=true
fi

# The failing arm of the starter-left stop (#1301): the starter's client is killed once the run has
# begun, while the second player stays connected, and the leg passes only when the server stops with
# the starter-left message. A server that asked whether anyone is connected would carry on with the
# second player instead and reach the end of the suite, which this mode reports as a failure. Only the
# leg with a second player can show it.
STARTER_LEAVES=false
if [ -n "${GRUG_CI_STARTER_LEAVES:-}" ]; then
  if [ "$SECOND_CLIENT" != true ]; then
    echo "GRUG_CI_STARTER_LEAVES needs the leg with a second player, which is 1.20.6-forge." >&2
    exit 2
  fi
  STARTER_LEAVES=true
  # The one test that asks the player's client nothing while it runs (#1301). The starter is killed
  # once it is executing: a forwarded call in flight would freeze the server on the dead client for
  # its whole timeout and end the run on that call's error before the server could notice the leaver.
  export GRUG_CI_TESTS=coverage/tests/starter_left_window-Test.grug
fi
starter_killed=false

# A dispatch's GRUG_CI_MODS and the server-only leg's own GRUG_CI_TESTS meet in the runner with a
# logical AND, and a test path belongs to one mod, so a selection that names another mod selects no
# test and the runner prints `ALL 0 TESTS PASSED`, which this leg rejects. leg-selection.py decides
# (#3059): keep the leg's own test, or run no test because the selection does not name its mod. That
# is a boot-only run, so the server still boots and records the boot segment the coverage gate
# counts, and the leg reports a boot rather than zero tests. It is not a quiet pass: a leg that
# should have run a test but selected none still fails. The starter-leaves arm sets its own test on
# 1.20.6-forge, a leg whose own GRUG_CI_TESTS is otherwise empty and whose one test must run, so the
# decision is the server-only leg's alone.
if [ "${GRUG_CI_SERVER_ONLY:-}" = "1" ] && [ -n "${GRUG_CI_TESTS:-}" ]; then
  leg_outcome=$(python3 "${REPO_ROOT}/.github/scripts/leg-selection.py" "$LOADER" \
    --mods "${GRUG_CI_MODS:-}" --tests "$GRUG_CI_TESTS" --mods-dir "${REPO_ROOT}/mods")
  case "$leg_outcome" in
    own-test) ;;
    skip)
      GRUG_CI_BOOT_ONLY=1
      export GRUG_CI_BOOT_ONLY
      GRUG_CI_TESTS=""
      ;;
    *)
      echo "==> ERROR: leg-selection.py printed '${leg_outcome}', which is no outcome." >&2
      exit 2
      ;;
  esac
fi

# A loader whose adapter is still being ported lists the coverage tests it cannot pass in its own
# ci-skip-tests.txt, and its client leg runs every other coverage test (run-loader.sh). This leg
# runs the same ones, and the forwarded_ tests, which need the joined client it has (#2438). Only
# mods/coverage runs there, so no other mod's test is required of it. A dispatch whose selection
# leaves coverage out has nothing to run, so the server only boots.
COVERAGE_ONLY=false
skip_file="${REPO_ROOT}/loaders/${LOADER}/ci-skip-tests.txt"
if [ -z "${GRUG_CI_TESTS:-}" ] && [ -f "$skip_file" ] && [ -d "${REPO_ROOT}/mods/coverage/tests" ]; then
  COVERAGE_ONLY=true
  selected_mods="${GRUG_CI_MODS:-}"
  case ",${selected_mods//[[:space:]]/}," in
    ,, | *,coverage,*)
      GRUG_CI_TESTS=$(cd "${REPO_ROOT}/mods" && printf '%s\n' coverage/tests/*-Test.grug |
        awk -F/ 'NR == FNR { if ($0 !~ /^(#|$)/) skip[$0] = 1; next } !($NF in skip)' "$skip_file" - |
        paste -sd, -)
      export GRUG_CI_TESTS
      ;;
    *)
      export GRUG_CI_BOOT_ONLY=1 GRUG_CI_SERVER_ONLY=1
      ;;
  esac
fi

# A mod runs on the loaders its about.json declares (mod-loaders.py), and this leg narrows the same
# way the client leg does (run-loader.sh): without it a dedicated server runs the tests of a mod that
# has no goldens or adapter for this loader. A selection that leaves nothing supported runs as asked.
if [ -z "${GRUG_CI_TESTS:-}" ] && [ -z "${GRUG_CI_BOOT_ONLY:-}" ] && [ -d "${REPO_ROOT}/mods" ]; then
  candidates="${GRUG_CI_MODS:-}"
  candidates="${candidates//[[:space:]]/}"
  if [ -z "$candidates" ]; then
    candidates=$(cd "${REPO_ROOT}/mods" && printf '%s\n' */ | sed 's|/$||' | paste -sd, -)
  fi
  IFS=, read -r -a candidate_mods <<<"$candidates"
  supported=$(python3 "${REPO_ROOT}/.github/scripts/mod-loaders.py" "$LOADER" \
    --mods-dir "${REPO_ROOT}/mods" -- "${candidate_mods[@]}")
  supported="${supported//$'\r'/}"
  if [ -n "$supported" ] && [ "$supported" != "$candidates" ]; then
    export GRUG_CI_MODS="$supported"
  fi
fi

export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djava.util.Arrays.useLegacyMergeSort=true"
export RUST_BACKTRACE="${RUST_BACKTRACE:-full}"

# The test-control channel's fault injection (#1040): the server waits 5 s for an answer (30 s on Alpha,
# whose software-rendered client took over 3 s to read the request while it loaded chunks, and stays
# under Alpha's 60 s silence timeout), and the
# joined client never answers a capture 7 pixels wide, and holds the answer to one 9 pixels wide until it handles the next request, so the stale answer lands while that request waits.
# mods/coverage's forwarded_ tests expect exactly those errors, so a run that passes proves the
# timeout, and that a late answer is dropped.
CONTROL_TIMEOUT_MILLIS=5000
if [ "$LOADER" = "a1.1.2_01-ornithe" ]; then
  CONTROL_TIMEOUT_MILLIS=30000
fi
# The Beta, 1.2.5 and 1.12.2 clients read their socket with a 30 s timeout, and a frozen server sends
# nothing, so
# their wait stays under it.
if [ "$LOADER" = "1.12.2-forge" ] || [ "$LOADER" = "1.2.5-forge" ] || [ "$LOADER" = "b1.7.3-ornithe" ] ||
  [ "$LOADER" = "b1.7.3-stationapi" ]; then
  CONTROL_TIMEOUT_MILLIS=20000
fi
# 1.7.10's client reads its socket with a 20 s timeout (NetworkManager's ReadTimeoutHandler), so a
# 20 s wait races it and the client leaves before the server gives up.
if [ "$LOADER" = "1.7.10-forge" ]; then
  CONTROL_TIMEOUT_MILLIS=15000
fi
export GRUG_CI_CONTROL_TIMEOUT_MILLIS=$CONTROL_TIMEOUT_MILLIS

# The server gives up waiting for a client at four fifths of this script's own deadline (#1023), so
# its "no player joined" failure is always reported before the generic timeout below can hide it.
# GrugServerJoin holds the same fraction as its default and decides the timeout.
export GRUG_CI_JOIN_TIMEOUT_MILLIS=$(( ${GRUG_CI_RUN_TIMEOUT:-300} * 800 ))

gradle_args=(-Dgrug.activeLoader="$LOADER" --stacktrace --no-daemon)
if [ -n "${GRUG_PREBUILT_GRUG_RS:-}" ]; then
  gradle_args+=(-Pgrug.prebuiltGrugRs="$GRUG_PREBUILT_GRUG_RS")
fi

# The server's world is a pristine copy of the loader's test save every launch, as run-loader.sh does
# for the client. The save's folder name is the level name the server has to be told.
SAVE_ZIP=$(tr -d ' \n\r' < "${REPO_ROOT}/${LOADER_DIR}/test-save.txt")
rm -rf "$SERVER_DIR"
mkdir -p "$SERVER_DIR"
if ! python3 -m zipfile -e "${REPO_ROOT}/test-saves/${SAVE_ZIP}" "$SERVER_DIR/"; then
  echo "The test save test-saves/${SAVE_ZIP} is missing or is not a valid zip." >&2
  exit 1
fi
LEVEL_NAME=$(python3 - "$SERVER_DIR" <<'PY'
import os, sys
names = [n for n in sorted(os.listdir(sys.argv[1])) if os.path.isdir(os.path.join(sys.argv[1], n))]
print(names[0] if names else "")
PY
)
if [ -z "$LEVEL_NAME" ]; then
  echo "The test save test-saves/${SAVE_ZIP} holds no world folder, so the server has no level name." >&2
  exit 1
fi
echo "eula=true" > "${SERVER_DIR}/eula.txt"
# online-mode is off because a development client has no Mojang session to prove, and view-distance
# is small because the tests build in a room around the player.
cat > "${SERVER_DIR}/server.properties" <<PROPS
online-mode=false
level-name=${LEVEL_NAME}
server-port=${PORT}
view-distance=4
simulation-distance=4
max-tick-time=-1
spawn-protection=0
PROPS
if [ -n "$SERVER_VERSION" ] || [ "$STANDALONE" = true ] || [ "$LOADER" = "1.7.10-forge" ] ||
    [ "$LOADER" = "1.12.2-forge" ]; then
  # An old server spawns monsters and animals around the player by itself, and a mob in the test
  # room or a hit on the test player would fail a test for a reason the test is not about.
  printf 'spawn-monsters=false\nspawn-animals=false\n' >> "${SERVER_DIR}/server.properties"
fi

# Forge's cosmetic early window can only hurt a headless run (see run-loader.sh).
if [ -z "$SERVER_VERSION" ] && [ "$STANDALONE" = false ]; then
  for dir in "$SERVER_DIR" "$CLIENT_DIR"; do
    mkdir -p "${dir}/config"
    printf '#Disable the cosmetic early load window (CI has no desktop to fall back to).\nearlyWindowControl = false\n' > "${dir}/config/fml.toml"
  done
fi
rm -rf "${CLIENT_DIR}/saves"
# A first launch shows the accessibility onboarding screen, which holds the client there and so
# never lets quick play connect; the options file says it was already shown.
mkdir -p "$CLIENT_DIR"
printf 'onboardAccessibility:false\nnarrator:0\n' > "${CLIENT_DIR}/options.txt"

# The second client of the 1.20.6 leg gets a game directory of its own, so two clients cannot write
# the same log, options file or capture directory. It is wiped like the server's world, so a
# restored build cannot leave a previous run's files in it.
if [ "$SECOND_CLIENT" = true ]; then
  rm -rf "$SECOND_CLIENT_DIR"
  mkdir -p "${SECOND_CLIENT_DIR}/config"
  printf 'onboardAccessibility:false\nnarrator:0\n' > "${SECOND_CLIENT_DIR}/options.txt"
  printf '#Disable the cosmetic early load window (CI has no desktop to fall back to).\nearlyWindowControl = false\n' > "${SECOND_CLIENT_DIR}/config/fml.toml"
  rm -f "$SECOND_CLIENT_START_FILE"
fi

server_pid=""
client_pid=""
tail_pid=""
client_tail_pid=""
second_tail_pid=""
xvfb_pid=""
cleanup() {
  local status=$?
  # Under GRUG_CI_KEEP_GOING the server goes on past a failed test, so its log can name several
  # before whatever ended the leg, a crash or a hang included (#3281).
  if [ "$status" -ne 0 ] && grep -q -F '[GRUG CI] TEST FAILED' "$SERVER_LOG" 2>/dev/null; then
    echo "==> The tests that failed before the leg ended:" >&2
    grep -F -A1 '[GRUG CI] TEST FAILED' "$SERVER_LOG" >&2
  fi
  # A run that did not pass leaves the stacks of both game JVMs next to the logs, which is the only
  # way to see where a process that went quiet was stuck. The JVMs are every JVM `jcmd -l` names,
  # less Gradle's own, and never a `pgrep -f` pattern: the pattern sat in pgrep's own command line,
  # so the leg dumped its wrapper instead, and it named the server's main class only, so a joined
  # client that went quiet had no stack at all (#3143, #3138).
  if [ "$status" -ne 0 ] && command -v jcmd >/dev/null 2>&1; then
    echo "==> JVMs found by jcmd:" >> "${REPO_ROOT}/${LOADER_DIR}/run-threads-ci.log"
    jcmd -l 2>&1 | cut -c1-160 >> "${REPO_ROOT}/${LOADER_DIR}/run-threads-ci.log" || true
    for pid in $(jcmd -l 2>/dev/null | python3 "${SCRIPT_DIR}/jvm-pids.py"); do
      echo "==> Thread dump of java process ${pid}" >> "${REPO_ROOT}/${LOADER_DIR}/run-threads-ci.log"
      timeout 20 jcmd "$pid" Thread.print >> "${REPO_ROOT}/${LOADER_DIR}/run-threads-ci.log" 2>&1 || true
    done
  fi
  for pid in "$tail_pid" "$client_tail_pid" "$second_tail_pid"; do
    [ -n "$pid" ] && kill "$pid" 2>/dev/null || true
  done
  [ -n "$xvfb_pid" ] && kill "$xvfb_pid" 2>/dev/null || true
  # The second client runs in a session of its own, so the client's process group does not reach it.
  local second_pid=""
  if [ "$SECOND_CLIENT" = true ] && [ -f "${SECOND_CLIENT_DIR}/second-client.pid" ]; then
    second_pid=$(cat "${SECOND_CLIENT_DIR}/second-client.pid" 2>/dev/null || true)
  fi
  for pid in "$client_pid" "$server_pid" "$second_pid"; do
    [ -n "$pid" ] && kill -TERM -- "-${pid}" 2>/dev/null || true
  done
  sleep 3
  for pid in "$client_pid" "$server_pid" "$second_pid"; do
    [ -n "$pid" ] && kill -KILL -- "-${pid}" 2>/dev/null || true
  done
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

: > "$SERVER_LOG"
: > "$CLIENT_LOG"
tail -n +1 -F "$SERVER_LOG" 2>/dev/null | sed -u 's/^/[server] /' &
tail_pid=$!

# Builds what an installed Ornithe server loads, the way a player gets it: core's release jar and the
# loader's layer in the universal jar, beside the OSL bundle, in the mods folder of a server that
# Ornithe's native installer set up (#1021). The mods the suite tests are put where a player puts a
# mod they downloaded, and the bundled ones are turned on by their state, as launch-production.sh
# does. Everything it prints goes to the server's log, which the watch below reads.
#
# The installer's output, its libraries, the game jar and the launch jar, is a toolchain a cache entry
# can hold: it never reaches the world, which run-server extracts from the test save (#1244). A run
# that already has it under ORNITHE_SERVER_DIR therefore skips the installer and every download it
# makes, and the world is still a pristine copy.
install_ornithe_server() {
  local installer="${REPO_ROOT}/${LOADER_DIR}/ornithe-installer-cli"
  echo "==> Building the layer and core's release jar for ${LOADER}"
  GRUG_CI=true ./gradlew :core:shadowJar :core:publishMavenJavaPublicationToGrugBuildRepository \
    "${gradle_args[@]}" -x test || return 1
  # A standalone loader has its own Gradle wrapper, so its tasks have no project prefix. The agent's
  # path is printed by the same invocation: the server below is launched from a jar rather than
  # through Gradle, so it cannot pick up what gradle/jacoco-loader.gradle attaches to runClient, and
  # reading the path back keeps the agent's version in that one place (#1027).
  (cd "$LOADER_DIR" && GRUG_CI=true ./gradlew layerJar printJacocoAgentPath \
    "${gradle_args[@]}" -x test) || return 1
  local core version
  # A restored build/ keeps the jars of every earlier commit, so the newest one is this build's.
  core=$(ls -t core/build/libs/*-release.jar | head -n1)
  version=$(basename "$core" | sed -E 's/^core-(.+)-release\.jar$/\1/')
  # The loader the client is built with is also the one the server gets: without this the installer
  # picks its own `latest`, which the cache entry could then never notice had moved.
  local loader_version
  loader_version=$(sed -n 's/^[[:space:]]*loader_version[[:space:]]*=[[:space:]]*//p' "${LOADER_DIR}/gradle.properties" | tr -d '\r' | head -n1)
  if [ -z "$loader_version" ]; then
    echo "==> ${LOADER_DIR}/gradle.properties declares no loader_version, so the server cannot be pinned." >&2
    return 1
  fi
  # A restored entry can be one the prefix matched for the same loader but a different key, so what
  # the install was built for is read rather than assumed. The action's hash covers the game, loader
  # and OSL versions and this script, and a local run has no action, so the game version alone stands
  # in for it. The installer records nothing like this, so the install writes it once complete.
  # server.jar is part of what makes it complete: ornithe-installer-rs writes
  # fabric-server-launch.jar before it downloads server.jar, and exits 0 after a download it could
  # not make, so neither the exit status nor the launch jar says the server is there (#1251). A
  # write that failed partway leaves the jar empty, so its size is checked rather than its name.
  local install_marker="${GRUG_ORNITHE_SERVER_HASH:-$SERVER_VERSION}"
  local installed=""
  if [ -f "${ORNITHE_SERVER_DIR}/.grug-server-install" ]; then
    installed=$(tr -d ' \n\r' < "${ORNITHE_SERVER_DIR}/.grug-server-install")
  fi
  if [ "$installed" = "$install_marker" ] &&
    [ -s "${ORNITHE_SERVER_DIR}/fabric-server-launch.jar" ] &&
    [ -s "${ORNITHE_SERVER_DIR}/server.jar" ]; then
    echo "==> Using the installed Ornithe server ${SERVER_VERSION} in ${ORNITHE_SERVER_DIR}"
  else
    rm -rf "$ORNITHE_SERVER_DIR"
    curl --fail --silent --show-error --location \
      "https://maven.ornithemc.net/releases/net/ornithemc/ornithe-installer-rs/ornithe-installer-rs-linux-x86_64/${ORNITHE_INSTALLER_VERSION}/ornithe-installer-rs-linux-x86_64-${ORNITHE_INSTALLER_VERSION}-cli" \
      -o "$installer" || return 1
    chmod +x "$installer"
    echo "==> Installing the Ornithe server ${SERVER_VERSION} with loader ${loader_version} into ${ORNITHE_SERVER_DIR}"
    "$installer" server -m "$SERVER_VERSION" --loader-version "$loader_version" \
      -d "$ORNITHE_SERVER_DIR" || return 1
    if [ ! -s "${ORNITHE_SERVER_DIR}/server.jar" ]; then
      # The installer exits 0 after a download it could not make, and a write that failed partway
      # leaves an empty jar, so an absent or empty server.jar is the only sign the install failed.
      # Removing the directory keeps its launch jar from being taken for a complete install, so the
      # next run installs again rather than failing at launch.
      echo "==> The Ornithe installer left no usable server.jar in ${ORNITHE_SERVER_DIR}, so the install failed; removing it so the next run tries again." >&2
      rm -rf "$ORNITHE_SERVER_DIR"
      return 1
    fi
    printf '%s\n' "$install_marker" > "${ORNITHE_SERVER_DIR}/.grug-server-install"
  fi
  # The game opens its world from run-server, so the toolchain is copied beside the extracted save
  # after it is there and before the server starts.
  cp -a "${ORNITHE_SERVER_DIR}/." "$SERVER_DIR/" || return 1
  mkdir -p "${SERVER_DIR}/mods" "${SERVER_DIR}/grug_mods"
  python3 .github/scripts/universal_jar.py assemble --core "$core" --version "$version" \
    --out "${SERVER_DIR}/mods/grug.jar" "${LOADER_DIR}/build/layer/grug-${LOADER}.jar" || return 1
  local osl
  osl=$(sed -n 's/^[[:space:]]*osl_version[[:space:]]*=[[:space:]]*//p' "${LOADER_DIR}/gradle.properties" | tr -d '\r' | head -n1)
  python3 - "$osl" "${SERVER_DIR}/mods/osl-${osl}.jar" <<'PY' || return 1
import json, sys, urllib.request
version, out = sys.argv[1], sys.argv[2]
request = urllib.request.Request(
    "https://api.modrinth.com/v2/project/osl/version",
    headers={"User-Agent": "grug-lang/grug-for-minecraft CI"},
)
versions = json.load(urllib.request.urlopen(request))
url = next(
    f["url"]
    for v in versions
    if v["version_number"] == version and "ornithe" in v["loaders"]
    for f in v["files"]
    if f["primary"]
)
urllib.request.urlretrieve(url, out)
PY
  cp -r mods/coverage "${SERVER_DIR}/grug_mods/"
  python3 - mods "${SERVER_DIR}/grug_mods_state.json" <<'PY'
import json, pathlib, sys
mods = sorted(p.name for p in pathlib.Path(sys.argv[1]).iterdir() if p.is_dir() and p.name != "coverage")
pathlib.Path(sys.argv[2]).write_text(json.dumps({"mods": {name: {"on": True} for name in mods}}) + "\n")
PY
}

# A run narrowed by GRUG_CI_MODS is a partial run (#2414): a required test is required only when its
# mod is selected, and a test of a mod the run leaves out is expected to be absent. The selection is
# a comma separated list of mod directory names, and a test path's mod is its first segment
# (buildcraft/tests/x-Test.grug is buildcraft). An unset, empty or blank selection is a full run, in
# which every required test is required, because that is what a pull request and a push to main run.
mod_selected() {
  local test_path="$1"
  local mod="${test_path%%/*}"
  [ "$COVERAGE_ONLY" != true ] || [ "$mod" = coverage ] || return 1
  local selection="${GRUG_CI_MODS:-}"
  # Blank means full: the dispatch input is empty on a pull request and a push to main.
  [ -n "${selection//[[:space:]]/}" ] || return 0
  local name
  local IFS=,
  for name in $selection; do
    # A name may be padded, as the runner's own parse tolerates (#909).
    name="${name#"${name%%[![:space:]]*}"}"
    name="${name%"${name##*[![:space:]]}"}"
    [ "$name" = "$mod" ] && return 0
  done
  return 1
}

# A CI run that could not record its coverage must not report success, which is GrugCoverage's own
# rule. The segments are written by the game itself, so an agent that never attached, or a directory
# the upload cannot see, would otherwise look exactly like a leg that recorded everything and let the
# coverage report count less without a word (#1027). A leg whose server never starts its tests fails
# earlier, so reaching the pass line means the server ran and has to have cut at least the boot.
require_server_coverage() {
  local segments
  segments=$(find "${REPO_ROOT}/${LOADER_DIR}/build/jacoco-server" -maxdepth 1 -name '*.exec' 2>/dev/null | wc -l)
  if [ "$segments" -eq 0 ]; then
    echo "==> ${LOADER}'s dedicated server recorded no coverage: ${LOADER_DIR}/build/jacoco-server holds no .exec." >&2
    exit 1
  fi
  echo "==> The dedicated server of ${LOADER} recorded ${segments} coverage segment(s) in ${LOADER_DIR}/build/jacoco-server."
}

# Level.name answers the address a client dialled when it joined somebody else's server, so
# buildguide keys its state file per server instead of under the server's shared copy of the world
# (#2134). The joined client is the only client that can answer it and Level.name is not a
# forwarded call, so the client prints the first name it gives and this asserts that line. A loader
# whose wiring reads the shared copy name instead (1.2.5's MpServer, b1.7.3's or Alpha's world name)
# fails here. 1.20.6 keeps its current-server read unchanged and prints nothing.
require_joined_level_name() {
  case "$LOADER" in
    1.20.6-forge) return ;;
  esac
  local expected="[GRUG MULTIPLAYER] the joined client's first level name is 127.0.0.1:${PORT}"
  if ! grep -qF "$expected" "$CLIENT_LOG"; then
    echo "==> The joined client did not answer the address it dialled as its first Level.name." >&2
    grep -F "[GRUG MULTIPLAYER] the joined client's first level name" "$CLIENT_LOG" >&2 || true
    exit 1
  fi
  echo "==> The joined client answered 127.0.0.1:${PORT} as its first Level.name."
}

# The second player (#1027), asserted from the logs both clients and the server wrote, because those
# are the only record of a real connection: exactly one starter from two real START messages, the
# second player's answer ignored, its connection still there after the freezes, and the control
# channel's own test passed on the room the starter owns.
require_second_player() {
  local starts
  starts=$(grep -cF ' started the run' "$SERVER_LOG" || true)
  if [ "$starts" -ne 1 ]; then
    echo "==> Two real START messages must leave exactly one starter, but the server logged ${starts} start(s)." >&2
    grep -F '[GRUG CONTROL]' "$SERVER_LOG" >&2 || true
    exit 1
  fi
  for log in "$CLIENT_LOG" "$SECOND_CLIENT_LOG"; do
    if ! grep -qF '[GRUG CONTROL] this client started a run, and sent the start' "$log"; then
      echo "==> A client never sent its real START: ${log#"$REPO_ROOT"/}" >&2
      exit 1
    fi
  done
  # The clients say they sent a start whether or not the server accepted it, so the one start line
  # alone cannot tell an accepted second start from an ignored one. The server's own ignored line
  # is what proves it saw the second START and refused it; without it the count of one could be one
  # start that arrived.
  if ! grep -qF ' sent a start, which was ignored' "$SERVER_LOG"; then
    echo "==> The server logged no second START to ignore, so only one real START reached it." >&2
    grep -F '[GRUG CONTROL]' "$SERVER_LOG" >&2 || true
    exit 1
  fi
  # A refused client that kept its run would hold its player's view level, so where the second
  # player looks in the player model capture would depend on that client's frame rate (#3226).
  if ! grep -qF "[GRUG CONTROL] the server ended this client's run" "$SECOND_CLIENT_LOG"; then
    echo "==> The second client's refused start was never ended, so it still holds its view." >&2
    exit 1
  fi
  # The two starts above prove the second player exists; this line proves the second_player test can
  # tell it apart from the starter. Both join at the world spawn, so without the move a run that
  # picked the second player would pass the camera comparison the test exists for.
  if ! grep -qF ' Moved a second player 8 blocks from the starter' "$SERVER_LOG"; then
    echo "==> The server did not move the second player away, so the test could not fail for a wrong pick." >&2
    grep -F '[GRUG CI] Moved a second player' "$SERVER_LOG" >&2 || true
    exit 1
  fi
  # The run keeps the players it owns out of the world's damage (#1738). This leg joins its players
  # in the server's default game mode, survival, and a zombie slew the second player about a minute
  # into run 45499221636; a slain player lies down below the crop the player model test captures, so
  # that test then waited out its bound. A leg that kept no player is one where the world can do
  # that again.
  if ! grep -qF " out of the world's damage" "$SERVER_LOG"; then
    echo "==> The server never kept a player out of the world's damage, so the world can slay one out of a capture." >&2
    grep -F '[GRUG CI] Kept ' "$SERVER_LOG" >&2 || true
    exit 1
  fi
  # The marking is the cause, and this is its outcome: a player the world slew anyway is the flake
  # itself (#1738), and no test is about a mob hurting a player the run moves and photographs. The
  # vanilla death message is what the log carries, so the leg fails on it rather than on the marking
  # alone, which a player slain before or after it would still satisfy.
  if grep -qF ' was slain by ' "$SERVER_LOG"; then
    echo "==> A player was slain during the run, so the world can take one out of a test." >&2
    grep -F ' was slain by ' "$SERVER_LOG" >&2 || true
    exit 1
  fi
  # A request only ever goes to the starter's connection, so the second client receiving none is
  # what makes its answer a stranger's: it answers the first request ids on every tick, and the
  # server must ignore them while the starter's answer completes the call.
  if grep -qF '[GRUG CONTROL] request ' "$SECOND_CLIENT_LOG"; then
    echo "==> The second client received a control request, so it is not only a second player." >&2
    exit 1
  fi
  if ! grep -qF '[GRUG CONTROL] request ' "$CLIENT_LOG"; then
    echo "==> The starter's client received no control request, so the channel never ran there." >&2
    exit 1
  fi
  # The count is printed after the last forwarded call, so two players still connected is the
  # freeze not having dropped the second one. The server halts right after printing it, so this
  # waits for the line rather than for the process.
  local deadline=$((SECONDS + 30))
  until grep -qF '[GRUG CI] The run ended with 2 player(s) connected.' "$SERVER_LOG"; do
    if [ "$SECONDS" -ge "$deadline" ]; then
      echo "==> The run did not end with both players still connected." >&2
      grep -F '[GRUG CI] The run ended with' "$SERVER_LOG" >&2 || true
      exit 1
    fi
    sleep 1
  done
  echo "==> Two real clients: exactly one starter, its answers, and both connections survived the freezes."
}

# A server whose Gradle already started its runServer is never repeated, as the client's build and
# run-loader.sh's run phase hold: the log after that line is the game's, so a line in it that looks
# like a download failure could be the game's own, and a server that started has written its world.
server_game_start_re='^> Task (:loaders:[^ :]+)?:runServer( |$)'

# The server's Gradle launch, kept as the command and the directory it ran in so a retry repeats
# exactly the invocation that failed. A server launched from a jar has no build to repeat, so that
# branch leaves the command empty and keeps its single launch.
server_command=()
server_env=()
server_dir="$REPO_ROOT"
server_attempt=1
# setsid gives each process its own group, so the cleanup ends Gradle and the game together, and
# server_pid is the group's leader, which is what cleanup and the retry below end. --wait keeps that
# leader alive until the child it starts has ended, so a setsid that decides to fork, which it does
# when its caller is already a process group leader, leaves server_pid live for exactly as long as
# the launch it names rather than dying while the launch still writes its log (#3137).
start_server_build() {
  # A retry starts from an empty log, so what decided the leg is that attempt's output alone; the
  # first attempt keeps whatever the caller wrote before it, such as the standalone publish.
  if [ "$server_attempt" -gt 1 ]; then
    : > "$SERVER_LOG" || true
  fi
  (
    # The build runs where its Gradle wrapper lives, which is the loader's own directory for a
    # standalone loader. A directory that is gone by now fails here, before Gradle is started.
    cd "$server_dir" || exit 1
    exec >>"$SERVER_LOG" 2>&1
    GRUG_CI=true setsid --wait env "${server_env[@]}" "${server_command[@]}"
  ) &
  server_pid=$!
}

# One attempt and one retry, and only for a server build that died fetching what it needs before the
# ready line: the rule the joined client's build follows (#1702) and the one run-loader.sh has
# always applied to a loader's own build. A build that failed on a download never started the game,
# so the retry repeats nothing the game did; a build whose runServer had started, a compile error, a
# crash or a second failure ends the leg as it did before. The retry is bounded by the shared
# MAX_GRADLE_ATTEMPTS, so it is never a third attempt, and the failed attempt's log is kept beside
# the one that decided the leg, as the client's retry keeps its own.
retry_server_build() {
  local reason
  if [ "${#server_command[@]}" -eq 0 ] || [ "$server_attempt" -ge "$MAX_GRADLE_ATTEMPTS" ]; then
    return 1
  fi
  if grep -q -E "$server_game_start_re" "$SERVER_LOG"; then
    return 1
  fi
  if ! reason=$(retryable_failure "$SERVER_LOG"); then
    return 1
  fi
  # The attempt that died ran in a process group of its own, so anything it left there is ended
  # before the retry writes the same world, rather than outliving the launch it belonged to.
  kill -KILL -- "-${server_pid}" 2>/dev/null || true
  cp "$SERVER_LOG" "${SERVER_LOG}.attempt-${server_attempt}"
  echo "==> The server failed fetching what it needs, not on the code: $reason" >&2
  echo "==> Retrying the server, attempt $((server_attempt + 1)) of ${MAX_GRADLE_ATTEMPTS}." >&2
  echo "==> The failed attempt's server log is ${SERVER_LOG#"${REPO_ROOT}/"}.attempt-${server_attempt}" >&2
  server_attempt=$((server_attempt + 1))
  start_server_build
}

echo "==> Building and starting the dedicated server of ${LOADER}"
if [ -n "$SERVER_VERSION" ]; then
  if ! install_ornithe_server >"$SERVER_LOG" 2>&1; then
    cat "$SERVER_LOG" >&2
    echo "==> Installing the dedicated server of ${LOADER} failed." >&2
    exit 1
  fi
  # The layer build above printed the agent jar it attaches to runClient, and this server records
  # with the same one, into a directory of its own so the two runs cannot overwrite each other's
  # segments (#1027). A build that printed no path would run the server uninstrumented, which every
  # later step reads as no server coverage rather than as the defect it is, so it fails here.
  jacoco_agent=$(sed -n 's/^JACOCO_AGENT=//p' "$SERVER_LOG" | tail -n1)
  if [ -z "$jacoco_agent" ]; then
    echo "==> The ${LOADER} build printed no JACOCO_AGENT= line, so its dedicated server cannot record coverage." >&2
    exit 1
  fi
  # A restored build/ can hold the segments of an earlier run, which would be counted as this run's.
  rm -rf "${REPO_ROOT}/${LOADER_DIR}/build/jacoco-server"
  cd "$SERVER_DIR"
  # --wait for the reason start_server_build gives above: the pid sampled below is the launch's own
  # only if the leader it names outlives the process it started (#3137).
  GRUG_CI=true setsid --wait java \
    "-Dgrug.coverage.dir=${REPO_ROOT}/${LOADER_DIR}/build/jacoco-server" \
    "-javaagent:${jacoco_agent}=output=none,dumponexit=false,includes=net.grug.*:net.minecraft.crafting.*" \
    -jar fabric-server-launch.jar nogui >>"$SERVER_LOG" 2>&1 &
  server_pid=$!
  cd "$REPO_ROOT"
elif [ "$STANDALONE" = true ]; then
  # A standalone loader consumes core from the repository the root build publishes it into, so that
  # publish happens first, as run-loader.sh does.
  echo "==> Publishing core into build/maven" >"$SERVER_LOG"
  if ! GRUG_CI=true ./gradlew :core:publishMavenJavaPublicationToGrugBuildRepository \
    "${gradle_args[@]}" -x test >>"$SERVER_LOG" 2>&1; then
    cat "$SERVER_LOG" >&2
    echo "==> Publishing core for ${LOADER} failed." >&2
    exit 1
  fi
  server_dir="${REPO_ROOT}/${LOADER_DIR}"
  server_command=(./gradlew runServer "${gradle_args[@]}" -x test)
  start_server_build
else
  # The server is told this leg has a second player (#1027), because it moves that player away from
  # the starter before the tests read the room. Only 1.20.6 has one, and it is the loader that
  # reaches this branch, so the variable never reaches another leg.
  if [ "$SECOND_CLIENT" = true ]; then
    server_env=(GRUG_CI_SECOND_PLAYER=1)
  fi
  server_command=(./gradlew ":loaders:${LOADER}:classes" ":loaders:${LOADER}:runServer" "${gradle_args[@]}" -x test)
  start_server_build
fi

build_deadline=$((SECONDS + ${GRUG_CI_BUILD_TIMEOUT:-600}))
# A boot-only leg asks only that the platform starts grug (#2438): the server stops itself as soon
# as the mods have compiled, before it opens the level or accepts a player, so this waits for that
# line rather than for the ready line and starts no client. The client's own boot-only proof is the
# loader job's.
if [ -n "${GRUG_CI_BOOT_ONLY:-}" ]; then
  while ! grep -qF '[GRUG CI] GRUG LOADED' "$SERVER_LOG"; do
    # Sampled before the log is read, as the ready loop below and run-loader.sh since #597 do, so a
    # launch that dies is read again in the dead branch below before this pass decides anything about
    # it (#3126). A server still alive here is judged again on the next pass.
    server_alive=true
    kill -0 "$server_pid" 2>/dev/null || server_alive=false
    # The same crash read the ready loop below makes, and for the same reason: a boot-only leg's
    # Gradle launch outlives the game JVM it forked, so a server that crashed at startup left this
    # loop waiting out the whole window for a line that could never come (#3075).
    if line=$(grep -m1 -E "$crash_re" "$SERVER_LOG"); then
      # The line can land between this pass's condition and this read, and a server that wrote it
      # loaded grug: there is nothing a crash after that line can take from a boot-only leg.
      if grep -qF '[GRUG CI] GRUG LOADED' "$SERVER_LOG"; then
        break
      fi
      echo "==> The dedicated server crashed before it loaded grug: ${line}" >&2
      grep -n -m1 -B2 -A14 -E "$crash_re" "$SERVER_LOG" >&2 || true
      exit 1
    fi
    if [ "$server_alive" = false ]; then
      # The condition and the crash read above both ran before this sample, so a marker the launch
      # wrote as it exited became readable only after them, and this pass would fail a leg that
      # loaded grug (#3126). Read the log again before deciding, as the server-only loop below
      # repeats its verdict read for the same reason.
      if grep -qF '[GRUG CI] GRUG LOADED' "$SERVER_LOG"; then
        break
      fi
      # A leg that died fetching what it needs before grug loaded gets the same one retry the ready
      # loop below gives it, inside the same build window (#2479). A boot-only leg is still a Gradle
      # launch, so a transient download fails it where every other leg is allowed the retry.
      if retry_server_build; then
        continue
      fi
      echo "==> The dedicated server exited before grug loaded." >&2
      tail -n 40 "$SERVER_LOG" >&2
      exit 1
    fi
    if [ "$SECONDS" -ge "$build_deadline" ]; then
      echo "==> The dedicated server did not load grug after ${GRUG_CI_BUILD_TIMEOUT:-600}s." >&2
      exit 1
    fi
    sleep 1
  done
  echo "==> [GRUG CI] The dedicated server of ${LOADER} loaded grug. The tests were not run: this is a boot-only run."
  exit 0
fi
while ! grep -qE "$READY_RE" "$SERVER_LOG"; do
  # Sampled before the log is read, never after, as the run loop below and run-loader.sh since #597
  # do: a launch that wrote its ready line and exited between this pass's condition and this sample
  # has already written everything it ever will, and the dead branch below reads the log again before
  # it judges the launch, so that line is not lost (#3126). A server still alive here is judged again
  # on the next pass.
  server_alive=true
  kill -0 "$server_pid" 2>/dev/null || server_alive=false
  # A server that crashed while it started writes the crash into its log and leaves the Gradle launch
  # that forked it still alive, so the liveness test below never fires on that shape: the 1.2.5-forge
  # leg of #3069 threw `java.lang.NoSuchMethodError: Server_get_store` at 18:27:28 and printed "not
  # ready" 588 s later (#3075). Read the log for a crash before anything else, as the run loop below
  # already does after the ready line, and fail with the crash rather than with a timeout. A crash is
  # never the download failure the liveness test's retry exists for, so this check comes before it.
  if line=$(grep -m1 -E "$crash_re" "$SERVER_LOG"); then
    # The ready line can land between this pass's condition and this read, and a server that wrote it
    # is ready: the run loop below judges a crash that follows the line, as it already did.
    if grep -qE "$READY_RE" "$SERVER_LOG"; then
      break
    fi
    echo "==> The dedicated server crashed before it was ready: ${line}" >&2
    grep -n -m1 -B2 -A14 -E "$crash_re" "$SERVER_LOG" >&2 || true
    exit 1
  fi
  if [ "$server_alive" = false ]; then
    # The retry spends what is left of the first attempt's window rather than asking for a second
    # one, as run-loader.sh's retry does: two full windows at the default would own 1200 s of a job
    # that also runs the suite, and a late first attempt would get the leg cancelled with no verdict
    # instead of reporting that its build timed out.
    if retry_server_build; then
      continue
    fi
    # The condition read and the crash read above both ran before this sample, so a ready line the
    # launch flushed as it exited became readable only after them, and this pass would fail a leg
    # that became ready (#3126). An attempt that is not retryable is judged by that line before the
    # exit is reported; a retryable one was repeated above, from an empty log, as it always was.
    if grep -qE "$READY_RE" "$SERVER_LOG"; then
      break
    fi
    echo "==> The dedicated server process exited before it was ready." >&2
    exit 1
  fi
  if [ "$SECONDS" -ge "$build_deadline" ]; then
    echo "==> The dedicated server was not ready after ${GRUG_CI_BUILD_TIMEOUT:-600}s." >&2
    exit 1
  fi
  sleep 2
done
# A loader whose adapter answers only the server side (#2438) runs the suite with no joined client:
# its room is built around the save's own player, and this judges the run from the server's own
# verdict line. GRUG_CI_TESTS narrows the suite to the tests that reach only calls the adapter has,
# because a client-side call has no one to forward to here. The client path lands with its own
# wiring, and this flag goes with it.
if [ "${GRUG_CI_SERVER_ONLY:-}" = "1" ]; then
  server_only_deadline=$((SECONDS + ${GRUG_CI_RUN_TIMEOUT:-300}))
  while :; do
    # Sampled before the log is read, never after, as the joined-client loop below and run-loader.sh
    # since #597 do: a server that writes its verdict and exits between a read and a liveness test
    # written last leaves that verdict unread, and the leg reports a bare exit for a run that passed
    # (#3058). A server that dies after this sample is judged on the next pass.
    server_alive=true
    kill -0 "$server_pid" 2>/dev/null || server_alive=false
    if grep -qF '[GRUG CI] FAIL' "$SERVER_LOG"; then
      echo "==> A test failed on the dedicated server." >&2
      grep -m1 -B 5 -A 10 -F '[GRUG CI] FAIL' "$SERVER_LOG" >&2
      exit 1
    fi
    if line=$(grep -m1 -E "$SUCCESS_RE" "$SERVER_LOG"); then
      echo "==> ${line}, run on the dedicated server with no client."
      halt_deadline=$((SECONDS + ${GRUG_CI_HALT_TIMEOUT:-60}))
      while kill -0 "$server_pid" 2>/dev/null; do
        if [ "$SECONDS" -ge "$halt_deadline" ]; then
          echo "==> The suite passed, but the dedicated server did not halt within ${GRUG_CI_HALT_TIMEOUT:-60}s." >&2
          exit 1
        fi
        sleep 1
      done
      exit 0
    fi
    if [ "$server_alive" = false ]; then
      # The sample says the server is gone, so the reads above may have landed just before its last
      # write became visible. Both are repeated once before the leg is called verdict-less.
      if grep -qF '[GRUG CI] FAIL' "$SERVER_LOG"; then
        echo "==> A test failed on the dedicated server." >&2
        grep -m1 -B 5 -A 10 -F '[GRUG CI] FAIL' "$SERVER_LOG" >&2
        exit 1
      fi
      if line=$(grep -m1 -E "$SUCCESS_RE" "$SERVER_LOG"); then
        echo "==> ${line}, run on the dedicated server with no client."
        exit 0
      fi
      echo "==> The dedicated server exited without reporting a verdict." >&2
      tail -n 80 "$SERVER_LOG" >&2
      exit 1
    fi
    if [ "$SECONDS" -ge "$server_only_deadline" ]; then
      echo "==> The dedicated server run did not finish after ${GRUG_CI_RUN_TIMEOUT:-300}s." >&2
      tail -n 80 "$SERVER_LOG" >&2
      exit 1
    fi
    sleep 1
  done
fi
echo "==> The dedicated server is ready. Starting a client that joins 127.0.0.1:${PORT}"

client_task=":loaders:${LOADER}:runClient"
client_dir="$REPO_ROOT"
if [ -f "${LOADER_DIR}/root.gradle" ]; then
  client_task=runClient
  client_dir="${REPO_ROOT}/${LOADER_DIR}"
fi

# The 1.20.6 leg's second player (#1027) gets an X display of its own, since two GL clients cannot
# share one and killing the job's xvfb-run server would take the first client with it. A free
# display number is picked so a leftover lock from a re-run does not stop the leg.
second_client_env=()
if [ "$SECOND_CLIENT" = true ]; then
  display_num=97
  while [ -e "/tmp/.X${display_num}-lock" ]; do
    display_num=$((display_num + 1))
  done
  export GRUG_SECOND_CLIENT_DISPLAY=":${display_num}"
  # -ac because the job's xvfb-run leaves XAUTHORITY pointing at its own display's cookie, which this
  # server would not know; the display only ever accepts local connections.
  Xvfb "${GRUG_SECOND_CLIENT_DISPLAY}" -screen 0 1280x720x24 +extension RANDR +extension GLX -ac >/dev/null 2>&1 &
  xvfb_pid=$!
  # Xvfb writes its lock and socket before it accepts connections, so a client started on it at
  # once can die with "Unable to open X display", which the wrapper would report as a client that
  # never joined. The display answering xset is the readiness that avoids that race; the deadline
  # is short because Xvfb either starts in a second or has failed.
  xvfb_deadline=$((SECONDS + 30))
  until xset -display "${GRUG_SECOND_CLIENT_DISPLAY}" q >/dev/null 2>&1; do
    if ! kill -0 "$xvfb_pid" 2>/dev/null; then
      echo "==> Xvfb exited before ${GRUG_SECOND_CLIENT_DISPLAY} accepted connections." >&2
      exit 1
    fi
    if [ "$SECONDS" -ge "$xvfb_deadline" ]; then
      echo "==> Xvfb did not accept connections on ${GRUG_SECOND_CLIENT_DISPLAY} after 30s." >&2
      exit 1
    fi
    sleep 0.2
  done
  second_client_env=(
    "GRUG_CI_CLIENT_WRAPPER=${REPO_ROOT}/.github/scripts/run-client-with-second.sh"
    "GRUG_SECOND_CLIENT_DIR=${SECOND_CLIENT_DIR}"
    "GRUG_SECOND_CLIENT_DISPLAY=${GRUG_SECOND_CLIENT_DISPLAY}"
    "GRUG_SECOND_CLIENT_START_FILE=${SECOND_CLIENT_START_FILE}"
  )
fi
# The joined client's build. It is a Gradle invocation of its own, started once the server is ready,
# and it gets the same one retry run-loader.sh gives its own builds (#1702): a client that died in
# Loom's downloadAssets failed on a hiccup on resources.download.minecraft.net, not on the code, and
# repeating the build repeats nothing the server did, because its tests have not started. The log of
# the attempt that failed is kept beside the one that decided the leg, as run-loader.sh keeps its
# `.attempt-<n>` logs, so the hiccup is still readable after a retry that passed.
#
# GRUG_CI_CLIENT_GAME_SPEED gives the joined client the clock a client-only leg runs at, since
# GRUG_CI has to be unset for it to join a server instead of opening a world of its own (#2395). It
# is the client's alone: the server already gets its speed from GRUG_CI. It follows
# GRUG_CI_MAX_GAME_SPEED, the lever that puts a run back in real time, so an arm that sets that to 1
# compares both sides at real time instead of running the clock anyway, and the loader clamps a
# larger value to its own cap. The variable is set for every loader's client, and the two b1.7.3
# loaders read it today: a loader that starts reading it also needs its own connection timeout held
# open at that speed, the way ConnectionTimeoutMixin does for them, because the timeout is a
# real-time rule.
start_client() {
  : > "$CLIENT_LOG"
  # --wait for the reason start_server_build gives: the client's own liveness checks below, and the
  # starter kill above, read this pid as the launch, so it must outlive the launch's child too
  # (#3137).
  (cd "$client_dir" && exec env -u GRUG_CI -u GRUG_CI_TESTS -u GRUG_CI_CONTROL_TIMEOUT_MILLIS GRUG_CI_CLIENT_GAME_SPEED="${GRUG_CI_MAX_GAME_SPEED:-10}" GRUG_CI_CONTROL_DROP_WIDTH=7 GRUG_CI_CONTROL_LATE_WIDTH=9 GRUG_CI_CONNECT="127.0.0.1:${PORT}" "${second_client_env[@]}" setsid --wait ./gradlew "$client_task" "${gradle_args[@]}" -x test) >"$CLIENT_LOG" 2>&1 &
  client_pid=$!
}

# One attempt and one retry, and only for a client build that failed fetching what it needs: a compile
# error, a crash, a game that already started and an unrecognised failure all end the leg here, as
# they end a loader job, because a retry would only delay the real report. The retry runs inside the
# run's own deadline, which started at the client launch, so a leg cannot outlast the job by retrying:
# a build started past it would be killed by the next pass, and the leg would report the timeout
# instead of the client failure this check just identified (#1702).
client_attempt=1
retry_client_build() {
  local reason
  if [ "$client_attempt" -ge "$MAX_GRADLE_ATTEMPTS" ]; then
    return 1
  fi
  if grep -q -E "$client_game_start_re" "$CLIENT_LOG"; then
    return 1
  fi
  if ! reason=$(retryable_failure "$CLIENT_LOG"); then
    return 1
  fi
  if [ "$SECONDS" -ge "$deadline" ]; then
    echo "==> Not retrying the client: the run's ${GRUG_CI_RUN_TIMEOUT:-300}s deadline has passed." >&2
    return 1
  fi
  cp "$CLIENT_LOG" "${CLIENT_LOG}.attempt-${client_attempt}"
  echo "==> The client failed fetching what it needs, not on the code: $reason" >&2
  echo "==> Retrying the client, attempt $((client_attempt + 1)) of ${MAX_GRADLE_ATTEMPTS}." >&2
  echo "==> The failed attempt's client log is ${CLIENT_LOG#"${REPO_ROOT}/"}.attempt-${client_attempt}" >&2
  client_attempt=$((client_attempt + 1))
  start_client
}

tail -n +1 -F "$CLIENT_LOG" 2>/dev/null | sed -u 's/^/[client] /' &
client_tail_pid=$!
start_client
if [ "$SECOND_CLIENT" = true ]; then
  tail -n +1 -F "$SECOND_CLIENT_LOG" 2>/dev/null | sed -u 's/^/[second] /' &
  second_tail_pid=$!
fi

# A client-side failure is a test failure too (#1101): the joined client reports what it drew, and a
# block that declared custom rendering and drew nothing is such a line. The capture can still pass
# while it is there, so the leg fails on it rather than only on a crash.
fail_on_client_failure() {
  if grep -qF '[GRUG CI] FAIL' "$CLIENT_LOG"; then
    echo "==> A test failed on the joined client." >&2
    grep -m1 -B 5 -A 10 -F '[GRUG CI] FAIL' "$CLIENT_LOG" >&2
    exit 1
  fi
}

# True once the arm has killed the starter and the server has written the starter-left marker, which
# the arm's own check judges on the next pass.
starter_left_marker_landed() {
  [ "$STARTER_LEAVES" = true ] && [ "$starter_killed" = true ] \
    && grep -qF '[GRUG CI] FAIL the test player left' "$SERVER_LOG"
}

deadline=$((SECONDS + ${GRUG_CI_RUN_TIMEOUT:-300}))
while :; do
  # Sampled before the log is read, never after: a server that writes its last line and exits between
  # the reads and a liveness test written last leaves that line unread, and the leg reports a bare
  # exit for a run that passed, which is how main's retry leg died once (#1715). run-loader.sh holds
  # this order for the same reason since #597: a server that is already gone here wrote everything it
  # ever will before this point, so the reads below see all of it, and one that dies after the sample
  # is judged on the next pass.
  server_alive=true
  kill -0 "$server_pid" 2>/dev/null || server_alive=false
  # The second player holds its real START until the server has accepted the first one (#1027), so
  # the file it watches is written here. That keeps the two starts in the order the test asserts:
  # exactly one starter, and the second start arriving while a starter exists.
  if [ "$SECOND_CLIENT" = true ] && [ ! -e "$SECOND_CLIENT_START_FILE" ] && grep -qF ' started the run' "$SERVER_LOG"; then
    touch "$SECOND_CLIENT_START_FILE"
  fi
  if [ "$STARTER_LEAVES" = true ]; then
    # The starter leaves once the test that makes no client calls is executing, so the run is under
    # way, the starter's START has been accepted and a second player is still connected: the case
    # where the starter-left question and a non-empty player list give different answers.
    if [ "$starter_killed" = false ] && grep -qF '[GRUG CI] Executing test: coverage/tests/starter_left_window-Test.grug' "$SERVER_LOG"; then
      echo "==> Killing the starter's client while the second player stays connected."
      kill -TERM -- "-${client_pid}" 2>/dev/null || true
      starter_killed=true
    fi
    if [ "$starter_killed" = true ]; then
      if grep -qE "$SUCCESS_RE" "$SERVER_LOG"; then
        echo "==> The suite finished although its starter had left, so the run followed another player." >&2
        exit 1
      fi
      if grep -qF '[GRUG CI] FAIL the test player left' "$SERVER_LOG"; then
        # The marker and the player count are two println calls, so a poll can land between them;
        # the count line is waited for briefly before it is judged.
        count_deadline=$((SECONDS + 5))
        until grep -qF '[GRUG CI] The player who started the run disconnected while' "$SERVER_LOG" || [ "$SECONDS" -ge "$count_deadline" ]; do
          sleep 0.2
        done
        if ! grep -qF 'disconnected while 1 player(s) were still on the dedicated server' "$SERVER_LOG"; then
          echo "==> The run stopped for the starter leaving, but not with the second player still connected." >&2
          grep -F '[GRUG CI] The player who started' "$SERVER_LOG" >&2 || true
          exit 1
        fi
        echo "==> The run stopped when its starter left, with the second player still connected."
        exit 0
      fi
    fi
  fi
  # A failure is checked before the success line, so a log holding both is a failure.
  # In the starter-left arm the starter-left marker is the expected failure, and it can land after
  # the arm's own check above and before this one; the arm judges it on the next pass, so it is not
  # counted as a test failure here.
  if grep -F '[GRUG CI] FAIL' "$SERVER_LOG" | { [ "$STARTER_LEAVES" = true ] && [ "$starter_killed" = true ] && grep -vF '[GRUG CI] FAIL the test player left' || cat; } | grep -q .; then
    echo "==> A test failed on the dedicated server." >&2
    grep -m1 -B 5 -A 10 -F '[GRUG CI] FAIL' "$SERVER_LOG" >&2
    # Under GRUG_CI_KEEP_GOING the client's own line waited for this end, and is printed too.
    fail_on_client_failure
    exit 1
  fi
  # Under GRUG_CI_KEEP_GOING a failure the client reports does not end the watch, so the server
  # goes on to name every test that fails; the leg fails on it when the suite ends (#3281).
  # A client that never became ready runs nothing the server forwards to it, so that ends the leg
  # at once in either mode.
  if [ "${GRUG_CI_KEEP_GOING:-}" != 1 ] || grep -qF '[GRUG CI] FAIL world readiness' "$CLIENT_LOG"; then
    fail_on_client_failure
  fi
  if line=$(grep -m1 -E "$SUCCESS_RE" "$SERVER_LOG"); then
    # The arm's own check above can have read the log just before this line landed. A suite that
    # finishes in the arm is the failure the arm exists to show, whatever else it printed.
    if [ "$STARTER_LEAVES" = true ]; then
      echo "==> The suite finished although its starter had left, so the run followed another player." >&2
      exit 1
    fi
    fail_on_client_failure
    grep -E '\[GRUG CI\] Skipped ' "$SERVER_LOG"
    # A server skips a forwarded_ test it cannot forward, and a skip is a green run: the tests below
    # have to show as passed. The forwarded_ ones are the channel's own tests, including
    # forwarded_world_settled, which is the control for the forwarded settle answer (#1086),
    # forwarded_capture_same_tick, which is what a settle ask's flush is for (#1123), and the screen
    # calls (#1094), which every leg that forwards them asks here: the reads and close_screen with
    # no screen, the open GUI's reads, and open_inventory, which every leg's server forwards to the
    # joined client's own inventory: 1.20.6 and 1.2.5 from the start, and Alpha and both b1.7.3 legs
    # since #882, whose server refused it before that, so no leg's list names it. The pixel tests
    # run on every server leg, the joined client's frame being made to match a singleplayer one
    # (#1514); coverage_frame_saved_number, coverage_frame_saved_list_energy, coverage_mesh_saved_number and
    # coverage_mesh_saved_reinit run on every server leg now that a loader sends saved numbers, a
    # list's item and the energy store to the client's copy (#1093), sends a chunk-mesh block's
    # saved data with the block update that rebuilds its mesh, and inits a kept tile from the block
    # that is there (#1101). client_saved_number runs there too: it asks the joined client's copy of
    # a block that draws into the chunk mesh and per frame for the number a save wrote with no
    # redraw, which is the change send #1162 adds, and the one fact a capture cannot tell from a
    # frame drawn too early (#1179). coverage_mesh_frame_saved_number runs there too, and its
    # captures wait on that same read. client_block_entity_cleared runs there because only a
    # dedicated leg's joined client keeps a gone grug block's tile until this fix removes it
    # (#2107): the test places one, clears it, reads that the client's own chunk map holds no tile
    # there, then places it again and reads that it holds a live one. A client leg's world is the
    # client's own, where the game already removes the tile, so it cannot fail without the fix.
    if [ "$LOADER" = "1.20.6-forge" ] || [ "$LOADER" = "1.2.5-forge" ] || [ "$LOADER" = "1.7.10-forge" ] || [ "$LOADER" = "1.12.2-forge" ] || [ "$LOADER" = "a1.1.2_01-ornithe" ] || [ "$LOADER" = "b1.7.3-ornithe" ] || [ "$LOADER" = "b1.7.3-stationapi" ]; then
      for required in forwarded_capture forwarded_capture_dropped forwarded_capture_late forwarded_capture_late_then forwarded_capture_same_tick forwarded_world_settled forwarded_screen_open forwarded_screen_width forwarded_gui_left forwarded_gui_top forwarded_gui_width forwarded_gui_height forwarded_close_screen forwarded_open_inventory client_block_entity_cleared client_saved_number coverage_frame_saved_number coverage_frame_saved_list_energy coverage_mesh_saved_number coverage_mesh_saved_reinit coverage_mesh_frame_saved_number; do
        mod_selected "coverage/tests/${required}" || continue
        if ! grep -qF "[GRUG CI] PASS coverage/tests/${required}-Test.grug" "$SERVER_LOG"; then
          echo "==> The run passed, but coverage/tests/${required}-Test.grug did not run on the dedicated server." >&2
          exit 1
        fi
      done
    fi
    # A server leg that never ran a use_block test could still pass its run, so every leg must show
    # that these ran (#1090). The coverage
    # tests are the call itself and the face it clicks, and the other three are its first proof: a
    # block entity change, a placement, and the wrench.
    for use_block in coverage/tests/use_block_effects coverage/tests/use_block_faces buildcraft/tests/redstone_engine_wrench buildcraft/tests/wooden_pipe_wrench coverage/tests/decline_use_places; do
      mod_selected "$use_block" || continue
      if ! grep -qF "[GRUG CI] PASS ${use_block}-Test.grug" "$SERVER_LOG"; then
        echo "==> The run passed, but ${use_block}-Test.grug did not run on the dedicated server." >&2
        exit 1
      fi
    done
    # The tests #1032 promoted have to show as passed too, or a leg that never ran one would still
    # look green. On the 1.20.6 leg
    # sound also exercises the new play_ui_sound forwarding, because that leg plays its button click;
    # a 1.2.5 leg plays nothing, so its PASS only proves the test ran there.
    for promoted in coverage/tests/decline_use coverage/tests/sound; do
      mod_selected "$promoted" || continue
      if ! grep -qF "[GRUG CI] PASS ${promoted}-Test.grug" "$SERVER_LOG"; then
        echo "==> The run passed, but ${promoted}-Test.grug did not run on the dedicated server." >&2
        exit 1
      fi
    done
    # The tests #1390, #1425 and #1430 made run on the legs whose proof passed (#1040) have to show
    # as passed too, or a leg that skips one quietly would still look green. The click release is
    # required on every leg, since #1390 fixes it on 1.20.6 and no leg's list names it, and so is
    # the forced-normalization probe, which no list names any more (#1430). The overlay pair and the
    # forced-normalization item list are required here on the three legs whose lists stopped naming
    # them: proof run 44642603736 passed the overlay pair and the item list on 1.2.5-forge and
    # b1.7.3-ornithe, and run 44650333692 passed all three on 1.20.6-forge. b1.7.3-stationapi's list
    # stopped naming the overlay pair too, which the overlay check below requires there (proof run
    # 44809935576), but it still names the item list; a1.1.2_01 names all three, because its server
    # does not apply the container click the joined client presses (#1393), so requiring them there
    # would fail a leg that is right to skip them.
    server_unlisted="coverage/tests/click_screen_release coverage/tests/hook_forced_normalization"
    case "$LOADER" in
      1.2.5-forge|1.20.6-forge|b1.7.3-ornithe)
        server_unlisted="$server_unlisted coverage/tests/overlay jei/tests/jei jei/tests/item_list_forced_normalization"
        ;;
    esac
    for unlisted in $server_unlisted; do
      mod_selected "$unlisted" || continue
      if ! grep -qF "[GRUG CI] PASS ${unlisted}-Test.grug" "$SERVER_LOG"; then
        echo "==> The run passed, but ${unlisted}-Test.grug did not run on the dedicated server." >&2
        exit 1
      fi
    done
    # The wall-backed buildcraft captures have to show as passed, or a leg that skips one (its export
    # reverted) would still look green. Each compares against its single flat golden, so a leg whose
    # joined client draws a different picture fails in the test itself; this check catches one not
    # running at all and passing quietly.
    # The four #1161 promoted (cobblestone_pipe_shapes, redstone_engine, redstone_engine_animation
    # and redstone_engine_facings) are required on every leg. The joined client counts its control
    # run as a run and owns the view, so it pins the vignette, the flicker, the fog and the particles
    # the client-only run pins, and it is levelled and held at the room's eye, which is what makes it
    # draw the same frame as the client-only run did (#1161). Run 45485069437 (#1711) passed all four
    # on all five legs, each capture logging the camera at the room's eye, and 45490692989 (#1720)
    # did so on four of them before the fifth stopped at #1695's intermittent stationapi light.
    # The wooden pipe captures are required on the legs whose proof recorded them. The requirement
    # only proves the test ran there: a capture that differed would fail its leg whichever list
    # names it.
    wall_backed_tests="buildcraft/tests/cobblestone_pipe_shapes buildcraft/tests/redstone_engine buildcraft/tests/redstone_engine_animation buildcraft/tests/redstone_engine_facings"
    case "$LOADER" in
      1.2.5-forge|b1.7.3-stationapi)
        # Proof 43764853785 (#1096) added wooden_pipe_items on 1.2.5-forge, and 44202563938 (#1096)
        # passed wooden_pipe_shapes on both once the item sweep told the joined client. Proof
        # 43821458574 (#1096, #1351) passed wooden_pipe_items on b1.7.3-stationapi once #1360 dropped
        # the stale entities.
        wall_backed_tests="$wall_backed_tests buildcraft/tests/wooden_pipe_items buildcraft/tests/wooden_pipe_shapes"
        ;;
      a1.1.2_01-ornithe|b1.7.3-ornithe)
        # Proof 44189598116 (#1096) passed wooden_pipe_shapes on a1.1.2_01 once a model texture first
        # made inside a chunk compile was uploaded outside the display list, and 44202563938 passed
        # it on b1.7.3-ornithe.
        wall_backed_tests="$wall_backed_tests buildcraft/tests/wooden_pipe_shapes"
        ;;
      1.20.6-forge)
        # The leg the four #1161 captures were promoted on keeps the wooden pipe pair required too.
        wall_backed_tests="$wall_backed_tests buildcraft/tests/wooden_pipe_items buildcraft/tests/wooden_pipe_shapes"
        ;;
    esac
    missing_wall_backed=""
    for wall_backed in $wall_backed_tests; do
      mod_selected "$wall_backed" || continue
      if ! grep -qF "[GRUG CI] PASS ${wall_backed}-Test.grug" "$SERVER_LOG"; then
        missing_wall_backed="$missing_wall_backed ${wall_backed}-Test.grug"
      fi
    done
    # Every capture this leg skipped is named at once, so one log says which ones are missing instead
    # of stopping at the first and leaving the rest for another run. A case that omits all four on a
    # fake leg pins the whole list.
    if [ -n "$missing_wall_backed" ]; then
      echo "==> The run passed, but these tests did not run on the dedicated server:${missing_wall_backed}" >&2
      exit 1
    fi
    # The server prints the origin it builds the run's rooms around (#1161), which is what tells a
    # camera disagreement from a light one in the logs. Requiring the line keeps a leg whose print was
    # lost, or that answered null, from passing on its required PASS lines alone, since neither the
    # captures nor any test reads it.
    # A server whose game logs System.out through log4j, as 1.7.10's does, prints it behind a prefix.
    if ! grep -qE '(^|: )\[GRUG CI\] Test origin is Vec3\[x=-?[0-9][0-9.Ee+-]*, y=-?[0-9][0-9.Ee+-]*, z=-?[0-9][0-9.Ee+-]*\]\.$' "$SERVER_LOG"; then
      echo "==> The run passed, but its server printed no test origin line (#1161)." >&2
      exit 1
    fi
    # The parity #1161 added has to be proven on every leg that carries it: Test.camera reads the
    # joined client's camera on a dedicated server, and coverage/tests/camera asserts it is the eye
    # the room was built around. A loader whose capture client ignored the eye would otherwise
    # still be green, so every loader is required, the a1.1.2_01 one since its camera was fixed
    # (#1190).
    if mod_selected coverage/tests/camera && ! grep -qF '[GRUG CI] PASS coverage/tests/camera-Test.grug' "$SERVER_LOG"; then
      echo "==> The run passed, but coverage/tests/camera-Test.grug did not run on the dedicated server." >&2
      exit 1
    fi
    # The runner snaps the server's copy of the joined player to the centre of its block (#1161),
    # and test_origin_follows_the_test_player asserts the origin the room was built from is that
    # centre. Only 1.20.6-forge's save starts the player off the centre, so only there does a
    # loader that lost its snapPlayerForTestOnServer override answer from the joined position and
    # fail it; the 1.2.5, a1.1.2_01 and b1.7.3 saves already start centred, so their PASS is the
    # guard that the origin still comes from the test player. Requiring it also catches a leg that
    # skipped the test instead.
    if mod_selected coverage/tests/test_origin_follows_the_test_player && ! grep -qF '[GRUG CI] PASS coverage/tests/test_origin_follows_the_test_player-Test.grug' "$SERVER_LOG"; then
      echo "==> The run passed, but coverage/tests/test_origin_follows_the_test_player-Test.grug did not run on the dedicated server." >&2
      exit 1
    fi
    # The b1.7.3-ornithe and a1.1.2_01-ornithe capture clients pin their own player at the eye a
    # capture names (#1178, #1161), and forwarded_capture_pinned_eye proves the frame a capture
    # reads is drawn from that pin while the client is off the room's floor, and that it keeps
    # holding it across a second capture window (#1193). No other loader's capture client pins, so
    # the test returns early there and only these two legs are asked for it. The a1 leg needs it in
    # particular: its joined client's camera followed the snap and restore packets, and the burst of
    # server-skipped tests left it below the room while the server was frozen in a capture, which is
    # the drift the pin removes.
    case "$LOADER" in
      b1.7.3-ornithe | a1.1.2_01-ornithe)
        if mod_selected coverage/tests/forwarded_capture_pinned_eye && ! grep -qF '[GRUG CI] PASS coverage/tests/forwarded_capture_pinned_eye-Test.grug' "$SERVER_LOG"; then
          echo "==> The run passed, but coverage/tests/forwarded_capture_pinned_eye-Test.grug did not run on the dedicated server." >&2
          exit 1
        fi
        ;;
    esac
    # The remote GUI test (#168), the GUI capture tests and the three container-click tests run on
    # the servers that can open a container for their player, 1.20.6, 1.2.5, b1.7.3-ornithe,
    # b1.7.3-stationapi and a1.1.2_01 (#1098). a1.1.2_01's arm leaves out the two
    # autocrafting-table tests, whose server has no recipe manager; every other test here must show
    # it ran on every leg. A capture compares against the unchanged client-only golden, so a leg
    # whose panel draws differently fails in the test itself; this check catches the test not
    # running at all on that leg (renamed, or no longer recognised as declared).
    # A server that stops opening the menu fails the test on its own tick budget, before this is
    # reached. The captures wait on the server's own state, so they run here; the item texture swap
    # is the one that cannot, because it defines plain tick and waits for a resource reload to finish
    # on the client the frame comes from and the server cannot observe that reload. It stays
    # client-only. The click tests are the proof that the server's slot order is the client's on the
    # 1.2.5 leg, whose whole game-speed loop runs between two runner ticks: on 1.20.6 the next
    # server tick's own task queue would apply the click before the runner's next tick anyway. On
    # 1.20.6 the pair also splits the click's two halves, gui_click taking the release path (the
    # cursor carries a stack) and gui_click_empty the press path (the cursor is empty), so a leg that
    # runs both proves both. gui_click_twice makes two presses in one tick, so a leg that does not
    # run it is the leg where #1666's double-click defect could come back unseen (#1703), and
    # gui_click_two_in_a_tick makes two presses in one tick whose two effects are read on the next
    # tick, which is the count of click barriers a dedicated server owes (#1774).
    case "$LOADER" in
      1.12.2-forge|1.20.6-forge|1.2.5-forge|1.7.10-forge|b1.7.3-ornithe|b1.7.3-stationapi)
        gui_tests="coverage/tests/remote_gui coverage/tests/item_icon coverage/tests/gui_builder coverage/tests/gui_click coverage/tests/gui_click_empty coverage/tests/gui_click_twice coverage/tests/gui_click_two_in_a_tick buildcraft/tests/autocrafting_table buildcraft/tests/redstone_engine_item"
        ;;
      a1.1.2_01-ornithe)
        # Its server has no recipe manager, so the two autocrafting-table tests stay unsupported
        # there (#1098): inserting into the table's grid asks for a recipe result the server
        # cannot compute. The two container-click tests run there since #1402 stopped the client's
        # copy of the block entity from erasing the server's slot (#1393; proofs 44412261265 and
        # 44414059306 passed them).
        gui_tests="coverage/tests/remote_gui coverage/tests/item_icon coverage/tests/gui_builder coverage/tests/gui_click coverage/tests/gui_click_empty coverage/tests/gui_click_twice coverage/tests/gui_click_two_in_a_tick"
        ;;
      *)
        gui_tests=""
        ;;
    esac
    if [ -n "$gui_tests" ]; then
      for gui in $gui_tests; do
        mod_selected "$gui" || continue
        if ! grep -qF "[GRUG CI] PASS ${gui}-Test.grug" "$SERVER_LOG"; then
          echo "==> The run passed, but ${gui}-Test.grug did not run on the dedicated server." >&2
          exit 1
        fi
      done
    fi
    # The screen input #1094 forwards needs a screen the server can open for its player. 1.2.5's
    # and both b1.7.3 servers' interaction managers open the chest these tests place by right-
    # clicking it (#1388), 1.20.6's game mode does, and the Alpha server sends the joined client the
    # block's own activation, so the chest opens there too (#1494). The forwarded tests place the
    # chest and click it in the same tick, which is also the ordering this packet's delayed queue
    # has to keep.
    if [ "$LOADER" = "1.20.6-forge" ] || [ "$LOADER" = "1.2.5-forge" ] || [ "$LOADER" = "1.7.10-forge" ] || [ "$LOADER" = "1.12.2-forge" ] || [ "$LOADER" = "b1.7.3-ornithe" ] || [ "$LOADER" = "b1.7.3-stationapi" ] || [ "$LOADER" = "a1.1.2_01-ornithe" ]; then
      for input in forwarded_press_screen_key forwarded_scroll_screen; do
        mod_selected "coverage/tests/${input}" || continue
        if ! grep -qF "[GRUG CI] PASS coverage/tests/${input}-Test.grug" "$SERVER_LOG"; then
          echo "==> The run passed, but coverage/tests/${input}-Test.grug did not run." >&2
          exit 1
        fi
      done
    fi
    # The overlay and item-list tests #1099 promoted. A joined client answers overlay_supported and
    # overlay_drawn now, the give an overlay's click makes is named to the server, and the client
    # records whether its drawn mark was clear when a screen's first frame began (#1391), so these
    # tests open the client's screen and drive the overlay on it.
    # overlay-Test and jei-Test are required on the four legs whose lists dropped them since the
    # cursor write and read reach the server's player (#1389). a1.1.2_01 does not require both, because
    # its server does not apply the container click the joined client presses (#1393).
    # overlay_screen_open is required too, and is unlisted everywhere.
    # The five-leg proof of #1227 made the forced-normalization item list client-only on every leg,
    # because a dedicated server cannot force that GL state. Its #1237 failure on b1.7.3-ornithe's
    # joined item list is fixed by #1238, so paging and scroll are required there again. Each loader's
    # list carries the reason and the numbers.
    case "$LOADER" in
      1.20.6-forge)
        # give_requires_operator is the permission-checked give's own proof (#882): it flips the
        # player's operator status on this server and presses the overlay's item from the joined
        # client, so it runs on the legs that have the operator-checked path.
        # inventory_forwarded is #1759's proof: the same joined client names a slot write and a drop
        # to the server, which applies them to the chest the test placed.
        overlay_tests="coverage/tests/give_requires_operator coverage/tests/inventory_forwarded coverage/tests/overlay coverage/tests/overlay_click_hook coverage/tests/overlay_key coverage/tests/overlay_probe_gives_nothing coverage/tests/overlay_screen_open coverage/tests/overlay_scroll jei/tests/jei jei/tests/hotkey jei/tests/paging jei/tests/scroll jei/tests/item_list_forced_normalization"
        excluded="jei/tests/item_list_forced_normalization"
        ;;
      1.2.5-forge)
        overlay_tests="coverage/tests/give_requires_operator coverage/tests/inventory_forwarded coverage/tests/overlay coverage/tests/overlay_click_hook coverage/tests/overlay_key coverage/tests/overlay_probe_gives_nothing coverage/tests/overlay_screen_open coverage/tests/overlay_scroll jei/tests/jei jei/tests/hotkey jei/tests/paging jei/tests/scroll jei/tests/item_list_forced_normalization"
        excluded="jei/tests/item_list_forced_normalization"
        ;;
      b1.7.3-stationapi)
        overlay_tests="coverage/tests/give_requires_operator coverage/tests/inventory_forwarded coverage/tests/overlay coverage/tests/overlay_click_hook coverage/tests/overlay_key coverage/tests/overlay_probe_gives_nothing coverage/tests/overlay_screen_open coverage/tests/overlay_scroll jei/tests/jei jei/tests/hotkey jei/tests/paging jei/tests/scroll jei/tests/item_list_forced_normalization"
        # The forced-normalization item list: a dedicated server cannot force that GL state, and
        # the joined client's capture differs from the golden in 5967, all 12672 and 11614 of 12672
        # pixels (1.20.6, 1.2.5, stationapi).
        excluded="jei/tests/item_list_forced_normalization"
        ;;
      a1.1.2_01-ornithe)
        overlay_tests="coverage/tests/give_requires_operator coverage/tests/inventory_forwarded coverage/tests/overlay coverage/tests/overlay_click_hook coverage/tests/overlay_key coverage/tests/overlay_probe_gives_nothing coverage/tests/overlay_screen_open coverage/tests/overlay_scroll jei/tests/jei jei/tests/hotkey jei/tests/paging jei/tests/scroll jei/tests/item_list_forced_normalization"
        # Three tests are client-only here: the forced-normalization item list, because a dedicated
        # server cannot force that GL state, and the overlay click and the JEI click, because this
        # server does not apply the container click the joined client presses (#1393; proof run
        # 44809935576 failed overlay-Test at its left click). paging and scroll are back after #1238
        # gave the coverage mod's two fixtures drawable item models, and this leg runs both.
        excluded="coverage/tests/overlay jei/tests/jei jei/tests/item_list_forced_normalization"
        ;;
      b1.7.3-ornithe)
        overlay_tests="coverage/tests/give_requires_operator coverage/tests/inventory_forwarded coverage/tests/overlay coverage/tests/overlay_click_hook coverage/tests/overlay_key coverage/tests/overlay_probe_gives_nothing coverage/tests/overlay_screen_open coverage/tests/overlay_scroll jei/tests/jei jei/tests/hotkey jei/tests/paging jei/tests/scroll jei/tests/item_list_forced_normalization"
        # Only the forced-normalization item list is client-only here: a dedicated server cannot
        # force that GL state. paging and scroll are back after #1238 gave the coverage mod's two
        # fixtures drawable item models, and this leg runs both.
        excluded="jei/tests/item_list_forced_normalization"
        ;;
      *)
        overlay_tests=""
        excluded=""
        ;;
    esac
    if [ -n "$overlay_tests" ]; then
      for overlay in $overlay_tests; do
        # A skipped test prints no PASS line and no marker line, so a promotion its loader's
        # promotion that stays client-only is not required here.
        case " $excluded " in
          *" $overlay "*)
            continue
            ;;
        esac
        mod_selected "$overlay" || continue
        if ! grep -qF "[GRUG CI] PASS ${overlay}-Test.grug" "$SERVER_LOG"; then
          echo "==> The run passed, but ${overlay}-Test.grug did not run on the dedicated server." >&2
          exit 1
        fi
        # A PASS alone does not prove the overlay was drawn: a test that finds overlay_supported
        # false returns on its first tick and prints the same PASS line. The line below is written
        # only when the joined client answered that it drew the running test's overlay, so a leg
        # whose forwarding failed the guard fails here instead of passing with the suite skipped.
        if ! grep -qF "[GRUG MULTIPLAYER] ${overlay}-Test.grug drew the overlay" "$SERVER_LOG"; then
          echo "==> The run passed, but ${overlay}-Test.grug never saw its overlay drawn on the joined client, so that leg skipped it instead of running it." >&2
          exit 1
        fi
      done
    fi
    require_server_coverage
    require_joined_level_name
    if [ "$SECOND_CLIENT" = true ]; then
      # The second-player test's assertions are about the starter, and this is the only leg with a
      # second real player, so a leg that skipped it would pass with the property unproven.
      if mod_selected coverage/tests/second_player && ! grep -qF '[GRUG CI] PASS coverage/tests/second_player-Test.grug' "$SERVER_LOG"; then
        echo "==> The run passed, but coverage/tests/second_player-Test.grug did not run." >&2
        exit 1
      fi
      require_second_player
    fi
    # The server stops itself right after the marker, which is what ends the process this script
    # watches (#1023), so a server still up after the grace period is a run that did not end.
    halt_deadline=$((SECONDS + ${GRUG_CI_HALT_TIMEOUT:-60}))
    while kill -0 "$server_pid" 2>/dev/null; do
      if [ "$SECONDS" -ge "$halt_deadline" ]; then
        echo "==> The suite passed, but the dedicated server did not halt within ${GRUG_CI_HALT_TIMEOUT:-60}s." >&2
        exit 1
      fi
      sleep 1
    done
    echo "==> ${line}, run on the dedicated server with a client connected."
    exit 0
  fi
  # The server halts right after the marker, so a marker that landed since the arm's check is in the
  # log by now; the next pass judges it instead of this one reporting an exit or a timeout. The
  # check is repeated right before each of those reports below, because the marker can also land
  # between this one and them.
  if starter_left_marker_landed; then
    continue
  fi
  if line=$(grep -m1 -E "$crash_re" "$SERVER_LOG"); then
    echo "==> The dedicated server crashed: ${line}" >&2
    exit 1
  fi
  if line=$(grep -m1 -E "$crash_re" "$CLIENT_LOG"); then
    echo "==> The client crashed: ${line}" >&2
    exit 1
  fi
  if [ "$server_alive" = false ]; then
    if starter_left_marker_landed; then
      continue
    fi
    echo "==> The dedicated server exited without an ALL n TESTS PASSED line." >&2
    exit 1
  fi
  if ! kill -0 "$client_pid" 2>/dev/null && ! grep -q '\[GRUG CI\] CI mode active' "$SERVER_LOG"; then
    # The server has not started the tests, so the client's build is the only thing that ran, and a
    # build that failed on a download is worth starting once more (#1702).
    if retry_client_build; then
      continue
    fi
    echo "==> The client exited before the server started the tests." >&2
    # Gradle's own account of why, in the job log and not only in the artifact, as run-loader.sh
    # prints it for a build that failed.
    if ! grep -m1 -A12 '^\* What went wrong:' "$CLIENT_LOG" >&2; then
      tail -n 20 "$CLIENT_LOG" >&2 || true
    fi
    echo "==> See ${CLIENT_LOG#"${REPO_ROOT}/"}" >&2
    exit 1
  fi
  if [ "$SECONDS" -ge "$deadline" ]; then
    if starter_left_marker_landed; then
      continue
    fi
    echo "==> Timed out after ${GRUG_CI_RUN_TIMEOUT:-300}s without an ALL n TESTS PASSED line." >&2
    exit 1
  fi
  if [ "$STARTER_LEAVES" = true ]; then
    sleep 0.2
  else
    sleep 2
  fi
done
