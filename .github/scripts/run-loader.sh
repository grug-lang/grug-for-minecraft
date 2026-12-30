#!/usr/bin/env bash
# scripts/ci/run-loader.sh <loader-dir-name> <build|build-run|run|update-goldens|production>
#
# build compiles the loader and writes its layer of the universal jar, without launching the game.
# build-run is build followed by run in one Gradle invocation, so the job pays one Gradle start and
# one configuration instead of two. The game's time limit starts when Gradle starts the runClient
# task, not before, and a Gradle failure before that point is reported as a failed build.
#
# CI asks for the tasks it consumes rather than for the `build` lifecycle (#737): layerJar for the
# layer job, and classes, layerJar and runClient for the build-run. `build` also assembles a sources
# jar and, on Loom, remaps it, and nothing in CI reads either: the layer job uploads only
# build/layer/grug-<loader>.jar and the coverage gate takes the compiled classes that `classes`
# produces. A local `./gradlew build` is unchanged and still builds everything.
#
# GRUG_CI_BOOT_ONLY, when set, makes the game stop itself with status 0 as soon as grug has compiled
# its mods (GrugBootOnly in core prints GRUG_LOADED_MSG first), instead of waiting for the tests. It
# is for a platform that cannot give a whole run what it needs, such as OpenGL and the Linux
# goldens. The game never opens a window, and the run succeeds on that line.
#
# production runs the same tests in an installed game instead of the development run: it hands the
# universal jar named by GRUG_UNIVERSAL_JAR (which .github/scripts/universal_jar.py assembles from
# every loader's layerJar) to launch-production.sh, which installs the game and mod loader the way a
# player's launcher does and runs it with that jar alone. The installer downloads the game and its
# loader before the game exists, so that install has a limit of its own, GRUG_CI_INSTALL_TIMEOUT,
# and GRUG_CI_RUN_TIMEOUT starts at the line that reports the game has launched (#725).

set -uo pipefail
# A background job shares this shell's process group instead of getting a group of its own. Each
# launch is put in a session of its own by the setsid below, which then execs in place because it is
# not a group leader, so the pid this script samples and kills is the session leader that names the
# whole launch. A step shell with job control on hands the job its own group, and setsid then forks
# and exits at once, which loses the launch's group and a sample of its pid (#3146).
set +m

if [ "$#" -ne 2 ] || { [ "$2" != build ] && [ "$2" != build-run ] && [ "$2" != run ] && [ "$2" != update-goldens ] && [ "$2" != production ]; }; then
  echo "Usage: $0 <loader-dir-name> <build|build-run|run|update-goldens|production>" >&2
  exit 2
fi
LOADER="$1"
PHASE="$2"

# The script's own directory, resolved before any cd: invoked as ./run-loader.sh from this
# directory, BASH_SOURCE is a bare name and a path built from it after the cd below names the
# repository root instead, so the files sourced later would not be found (#1726).
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
cd "$REPO_ROOT"

# Beta/Alpha's chunk renderer sorts chunks with a comparator that is not transitive whenever two
# chunks share a distance, which makes TimSort abort the render thread with "Comparison method
# violates its general contract!" and kills the run. The legacy merge sort tolerates it. The
# property has to reach the forked game JVM, so pass it to every JVM the launcher starts.
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djava.util.Arrays.useLegacyMergeSort=true"

# A Rust panic in grug-rs cannot unwind out of an extern "C" frame, so it aborts the JVM instead of
# failing a test. Rust's default backtrace stops at the panic hook, which leaves the report as a
# list of std frames with the grug entry point at the bottom and nothing in between, so the frame
# that was running when it aborted is missing. "full" prints the whole stack instead, which is the
# only thing that says which grug code path reached the abort. The environment variable has to
# reach the forked game JVM, which is why it is exported rather than passed to Gradle.
export RUST_BACKTRACE="${RUST_BACKTRACE:-full}"

LOADER_DIR="loaders/${LOADER}"
if [ ! -d "$LOADER_DIR" ]; then
  echo "No such loader directory: $LOADER_DIR" >&2
  exit 2
fi

# Git Bash on a Windows runner reports OSTYPE=msys. Windows has no X server to start: the game opens
# its window on the runner's desktop.
case "${OSTYPE:-}" in msys* | cygwin*) WINDOWS=true ;; *) WINDOWS=false ;; esac

if [ "$PHASE" != build ] && [ "$WINDOWS" = false ] && [ -z "${DISPLAY:-}" ]; then
  echo "DISPLAY is not set. Start an X server first, e.g. run under xvfb-run." >&2
  exit 2
fi

# Print the CPU and pin llvmpipe to one rasterizer on every CPU class (#1550).
if [ "$PHASE" != build ] && [ "$WINDOWS" = false ]; then
  # shellcheck source=pin-llvmpipe.sh
  . "${SCRIPT_DIR}/pin-llvmpipe.sh"
fi

mkdir -p "${LOADER_DIR}/run"
LOG_FILE="${REPO_ROOT}/${LOADER_DIR}/run/ci-run-loader.log"

# The game directory: the loader's run/ for a development run, and for a production run a fresh one
# under build/ that holds nothing but what an installed game would.
GAME_DIR="${REPO_ROOT}/${LOADER_DIR}/run"
if [ "$PHASE" = production ]; then
  GAME_DIR="${REPO_ROOT}/${LOADER_DIR}/build/production-game"
  LOG_FILE="${REPO_ROOT}/${LOADER_DIR}/build/ci-production.log"
  rm -rf "$GAME_DIR"
  mkdir -p "$GAME_DIR"
fi

# Exporting as an environment variable ensures it safely passes to the forked Minecraft JVM
export GRUG_CI=true
gradle_args=(-Dgrug.activeLoader="$LOADER" --stacktrace)

# Gradle's parallel project execution, so core's tasks and the active loader's overlap in the one
# invocation a loader job runs. It goes here and not in org.gradle.parallel in gradle.properties,
# which has no way to be conditional on the environment: a plain local `./gradlew build` keeps
# Gradle's sequential default. See #702.
gradle_args+=(-Dorg.gradle.parallel=true)

# CI builds the grug-rs static library once per run and passes it to every job as an artifact,
# because it is the same file for all six loaders. Handing it over takes cloneGrugRs and buildGrugRs
# out of the task graph, which is a git fetch plus a cargo build this job would otherwise repeat. Left
# unset locally, where building grug-rs from the pinned revision is the point.
if [ -n "${GRUG_PREBUILT_GRUG_RS:-}" ]; then
  if [ ! -f "$GRUG_PREBUILT_GRUG_RS" ]; then
    echo "==> ERROR: GRUG_PREBUILT_GRUG_RS is set to '$GRUG_PREBUILT_GRUG_RS', which is not a file." >&2
    exit 1
  fi
  gradle_args+=(-Pgrug.prebuiltGrugRs="$GRUG_PREBUILT_GRUG_RS")
fi

# Accept unmatched screenshot captures into the mods' screenshots/ directories, so a contributor
# reviews the new PNGs in the working tree instead of copying them out of the artifacts directory.
if [ "$PHASE" = update-goldens ]; then
  export GRUG_UPDATE_GOLDENS=1
fi

# The loader's test order record: the test runner reads it to run the tests that failed the last
# recorded run first, then the rest slowest first, and writes it back when the run ends, so the
# file in the repository holds what the last run measured. The path is a repository file, so a run
# in a throwaway tree updates a copy that is uploaded and committed rather than lost with the tree;
# the runner in core reads the variable.
export GRUG_CI_TEST_TIMES_FILE="${REPO_ROOT}/${LOADER_DIR}/test-times.json"

# The universal jar a production run launches, resolved before the cd below. It is assembled from
# all six loaders, which no single loader's build produces, so it is handed in rather than built.
if [ "$PHASE" = production ]; then
  if [ -z "${GRUG_UNIVERSAL_JAR:-}" ] || [ ! -f "$GRUG_UNIVERSAL_JAR" ]; then
    echo "==> ERROR: production launches the universal jar; set GRUG_UNIVERSAL_JAR to one assembled by .github/scripts/universal_jar.py." >&2
    exit 2
  fi
  UNIVERSAL_JAR="$(cd "$(dirname "$GRUG_UNIVERSAL_JAR")" && pwd)/$(basename "$GRUG_UNIVERSAL_JAR")"
fi

# What counts as a failure worth another try, and how many attempts a leg may make. It is shared with
# run-multiplayer.sh, whose joined client is a Gradle build of its own (#1702).
# shellcheck source=retryable-failure.sh
. "${SCRIPT_DIR}/retryable-failure.sh"

# What counts as a crash of the game, shared with run-multiplayer.sh so a dedicated server's startup
# crash is read with the same shapes this job's game is (#3075).
# shellcheck source=game-crash-patterns.sh
. "${SCRIPT_DIR}/game-crash-patterns.sh"

# Runs a Gradle invocation whose output nothing else reads, and once more when it failed fetching
# what the build needs rather than on the code. The log of the attempt that failed is kept beside the
# one that decided the job, so a retry that passes still leaves the hiccup readable.
gradle_with_retry() {
  local log="$1" attempt=1 status reason
  shift
  while :; do
    "$@" 2>&1 | tee "$log"
    status=${PIPESTATUS[0]}
    if [ "$status" -eq 0 ]; then
      return 0
    fi
    if [ "$attempt" -ge "$MAX_GRADLE_ATTEMPTS" ] || ! reason=$(retryable_failure "$log"); then
      return "$status"
    fi
    cp "$log" "${log}.attempt-${attempt}"
    echo "==> Gradle failed fetching what it needs, not on the code: $reason" >&2
    echo "==> Retrying the same Gradle invocation, attempt $((attempt + 1)) of ${MAX_GRADLE_ATTEMPTS}." >&2
    echo "==> The failed attempt's log is ${log#"${REPO_ROOT}/"}.attempt-${attempt}" >&2
    attempt=$((attempt + 1))
  done
}

# Standalone loaders have their own Gradle wrapper and consume core from the repository the root
# build publishes it into, so that publish has to happen before the loader's own build runs. A
# production run builds no loader: the universal jar already holds core.
if [ -f "${LOADER_DIR}/root.gradle" ]; then
  if [ "$PHASE" != production ]; then
    echo "==> Publishing core into build/maven"
    gradle_with_retry "${REPO_ROOT}/${LOADER_DIR}/run/ci-publish.log" \
      ./gradlew :core:publishMavenJavaPublicationToGrugBuildRepository "${gradle_args[@]}" || exit 1
  fi
  cd "$LOADER_DIR"
  task_prefix=""
else
  task_prefix=":loaders:${LOADER}:"
fi

# The build also writes the loader's layer of the universal jar to build/layer/grug-<loader>.jar,
# which CI hands to universal_jar.py. layerJar depends on the remapped or reobfuscated jar itself
# (remapJar on the Loom loaders, reobfJar on 1.2.5-forge), so asking for it alone cannot upload a
# stale layer; `build` would only add the sources jar and the lifecycle's own aggregation.
#
# `test` is the loader's own unit tests, which pin rules of the game's classes that only exist with
# the game loaded, such as a packet the server would otherwise read from a client (#1097). They run
# here and in the game jobs below: a loader without a test source set answers NO-SOURCE, and the
# tests of one that has them need no display and no game loop.
if [ "$PHASE" = build ]; then
  echo "==> Building $LOADER and its layer of the universal jar (no game launch)"
  gradle_with_retry "${REPO_ROOT}/${LOADER_DIR}/run/ci-build.log" \
    ./gradlew "${task_prefix}layerJar" "${task_prefix}test" "${gradle_args[@]}"
  exit
fi

# One invocation for both: the build tasks come first, so a Gradle failure in them stops the run
# before runClient starts, and runClient follows. `classes` is the coverage gate's input (the
# compiled classes of the loader) and is in the graph through runClient anyway; naming it says so.
# `test` runs the loader's own unit tests, as the build phase does.
run_tasks=("${task_prefix}runClient")
if [ "$PHASE" = build-run ]; then
  run_tasks=(
    "${task_prefix}classes"
    "${task_prefix}layerJar"
    "${task_prefix}test"
    "${task_prefix}runClient"
  )
fi

# The tests the run is about to load. A reference run points GRUG_MODS_DIR at a harness-only
# directory, so its count comes from there rather than from every mod in the repository.
#
# GRUG_CI_MODS, a comma separated list of mod directory names, runs only those mods' tests (every
# mod is still loaded). Unset, empty or blank starts from every mod. The runner in core reads the
# same variable, and the count has to agree with it, so the names are checked here first: a name that
# is not a mod directory, or an empty entry, stops the script before the game starts instead of passing
# a run that quietly ran less than it was asked to.
MODS_DIR="${GRUG_MODS_DIR:-${REPO_ROOT}/mods}"
GRUG_CI_MODS="${GRUG_CI_MODS:-}"
candidate_mods=()
selected_mods=" "
if [ -n "${GRUG_CI_MODS//[[:space:]]/}" ]; then
  # The comma appended here keeps read from dropping a last empty entry, such as the one in "a,".
  IFS=, read -r -a requested_mods <<< "${GRUG_CI_MODS},"
  for mod in "${requested_mods[@]}"; do
    mod="${mod#"${mod%%[![:space:]]*}"}"
    mod="${mod%"${mod##*[![:space:]]}"}"
    if [ -z "$mod" ]; then
      echo "==> ERROR: GRUG_CI_MODS has an empty entry, but each has to name a mod: '${GRUG_CI_MODS}'" >&2
      exit 2
    fi
    case "$mod" in
      */* | .*)
        echo "==> ERROR: GRUG_CI_MODS names '${mod}', which is not a mod directory name." >&2
        exit 2
        ;;
    esac
    if [ ! -d "${MODS_DIR}/${mod}" ]; then
      echo "==> ERROR: GRUG_CI_MODS names the mod '${mod}', but ${MODS_DIR} has no such directory. The mods are: $(ls "$MODS_DIR" | tr '\n' ' ')" >&2
      exit 2
    fi
    # A name repeated in the list counts once, as the runner treats it.
    case "$selected_mods" in *" ${mod} "*) continue ;; esac
    selected_mods="${selected_mods}${mod} "
    candidate_mods+=("$mod")
  done
else
  for mod_dir in "${MODS_DIR}"/*/; do
    [ -d "$mod_dir" ] || continue
    candidate_mods+=("$(basename "$mod_dir")")
  done
fi

# A mod's about.json may declare the loaders it supports (#910). A loader the mod does not declare
# never runs its tests here: its blocks, its goldens and its rendering are that loader's own, and a
# golden is named after the loader that produced it. A mod that declares nothing runs everywhere, and
# so does one whose about.json cannot be read, or whose set names no loaders/ directory, or whose
# answer this cannot compute, which is the direction that runs more rather than less. The rule lives
# in .github/scripts/mod-loaders.py, so the shell consumes one answer rather than repeating it.
PYTHON=python3
[ "$WINDOWS" = true ] && PYTHON=python

# A leg whose adapter answers only a few calls sets GRUG_CI_TESTS to one test, while a dispatch sets
# GRUG_CI_MODS to the mod it is proving. The runner intersects the two, and a test path belongs to
# one mod, so a selection that names another mod intersects to no test and prints `ALL 0 TESTS
# PASSED`, which the multiplayer leg rejects and this run would accept as an empty pass. The
# decision has one home, .github/scripts/leg-selection.py (#3059): keep the leg's own test, or run
# no test because the selection does not name its mod. That is a boot-only run, so the loader still boots and records the boot segment the coverage gate counts,
# and the job's coverage upload still has its exec.
GRUG_CI_TESTS="${GRUG_CI_TESTS:-}"
# A loader whose adapter cannot pass every coverage test yet lists the ones it fails in its own
# ci-skip-tests.txt, and runs every other one, so the list shrinks as the adapter grows and a new
# test runs there from the day it is added. A mods directory with no coverage tests, such as a
# reference run's harness, has nothing to select from and runs as it is.
skip_file="${REPO_ROOT}/loaders/${LOADER}/ci-skip-tests.txt"
if [ -z "${GRUG_CI_TESTS//[[:space:]]/}${GRUG_CI_BOOT_ONLY:-}" ] && [ -f "$skip_file" ] &&
  [ -d "${MODS_DIR}/coverage/tests" ]; then
  GRUG_CI_TESTS=$(cd "$MODS_DIR" && printf '%s\n' coverage/tests/*-Test.grug |
    grep -v '/forwarded_' |
    awk -F/ 'NR == FNR { if ($0 !~ /^(#|$)/) skip[$0] = 1; next } !($NF in skip)' "$skip_file" - |
    paste -sd, -)
  if [ -z "$GRUG_CI_TESTS" ]; then
    echo "==> ERROR: ${skip_file} and the forwarded_ rule leave no coverage test in ${MODS_DIR}" \
      "to run, and an empty GRUG_CI_TESTS would run every test." >&2
    exit 2
  fi
  export GRUG_CI_TESTS
fi
if [ -n "${GRUG_CI_TESTS//[[:space:]]/}" ]; then
  leg_outcome=$("$PYTHON" "${REPO_ROOT}/.github/scripts/leg-selection.py" "$LOADER" \
    --mods "${GRUG_CI_MODS:-}" --tests "$GRUG_CI_TESTS" --mods-dir "$MODS_DIR")
  case "$leg_outcome" in
    own-test) ;;
    skip)
      # No selected mod's tests run here, so the game stops once grug has loaded. The candidate
      # list is emptied so the mods rule below does not report that it will run the one that just
      # left the loader out, which a boot-only run never reaches.
      GRUG_CI_BOOT_ONLY=1
      export GRUG_CI_BOOT_ONLY
      GRUG_CI_TESTS=""
      GRUG_CI_MODS=""
      candidate_mods=()
      ;;
    *)
      echo "==> ERROR: leg-selection.py printed '${leg_outcome}', which is no outcome." >&2
      exit 2
      ;;
  esac
fi

running_mods=("${candidate_mods[@]}")
if [ "${#candidate_mods[@]}" -gt 0 ]; then
  if supported=$("$PYTHON" "${REPO_ROOT}/.github/scripts/mod-loaders.py" "$LOADER" \
    --mods-dir "$MODS_DIR" -- "${candidate_mods[@]}"); then
    # The helper writes a line ending of its own, and Git Bash would keep a carriage return from a
    # Windows run inside the last name, where it would break the count and GRUG_CI_MODS alike.
    supported="${supported//$'\r'/}"
    if [ -n "$supported" ]; then
      running_mods=()
      IFS=, read -r -a running_mods <<< "$supported"
    else
      echo "==> No mod that was asked for declares $LOADER, so every one of them runs," \
        "which runs more than was asked for"
    fi
  else
    echo "==> mod-loaders.py could not be run, so every mod runs on $LOADER"
  fi
fi
EXPECTED_TESTS=0
for mod in "${running_mods[@]}"; do
  # A forwarded_ test (#1040) runs only on a dedicated server that forwards client calls, so a
  # client's run skips it and does not count it.
  EXPECTED_TESTS=$((EXPECTED_TESTS + $(find "${MODS_DIR}/${mod}" -name "*-Test.grug" ! -name "forwarded_*" | wc -l | tr -d ' ')))
done
if [ "${#running_mods[@]}" -ne "${#candidate_mods[@]}" ]; then
  # The runner has to be told the same list the count is for, and an empty GRUG_CI_MODS would mean
  # every mod, the opposite of what the declarations left.
  GRUG_CI_MODS=$(IFS=,; echo "${running_mods[*]}")
  export GRUG_CI_MODS
  selected_mods=" "
  for mod in "${running_mods[@]}"; do
    selected_mods="${selected_mods}${mod} "
  done
fi
if [ -n "${GRUG_CI_MODS//[[:space:]]/}" ]; then
  echo "==> GRUG_CI_MODS selects the tests of:${selected_mods}(${EXPECTED_TESTS} tests)"
fi

# GRUG_CI_COVERAGE_CARRY_OVER, a comma separated list of coverage test paths, carries over the
# recorded coverage of those tests from the base commit's run instead of rerunning them (#786).
# The coverage job counts the carried-over tests' exec data in the gate, and the runner in core
# skips exactly these tests, so the count the game will report as passed has to lose them. The
# names are checked against the tree first, like GRUG_CI_MODS: a name that is not a loaded
# coverage test stops the script before the game starts instead of passing a run that quietly
# skipped less, or more, than it was asked to. The list is only a carry-over when a pull
# request's base has the recorded map; a push to main, a dispatch and the fallbacks all leave it
# empty, which changes nothing.
#
# A test the leg's own GRUG_CI_TESTS names is never carried over: it is what this leg is there to
# run on its adapter, and carrying it over would leave the leg expecting and passing no test (#3237).
GRUG_CI_COVERAGE_CARRY_OVER="${GRUG_CI_COVERAGE_CARRY_OVER:-}"
if [ -n "${GRUG_CI_COVERAGE_CARRY_OVER//[[:space:]]/}" ]; then
  # Every carried name, which the message reports and the no-coverage guard counts.
  carried_total=0
  # The carried names the expected count above includes, which is what the count loses.
  carried=0
  carried_tests=" "
  kept_carry_over=()
  leg_tests=",${GRUG_CI_TESTS//[[:space:]]/},"
  # The comma appended here keeps read from dropping a last empty entry, such as the one in "a,".
  IFS=, read -r -a carry_over_list <<< "${GRUG_CI_COVERAGE_CARRY_OVER},"
  for test in "${carry_over_list[@]}"; do
    test="${test#"${test%%[![:space:]]*}"}"
    test="${test%"${test##*[![:space:]]}"}"
    if [ -z "$test" ]; then
      echo "==> ERROR: GRUG_CI_COVERAGE_CARRY_OVER has an empty entry, but each has to name a coverage test: '${GRUG_CI_COVERAGE_CARRY_OVER}'" >&2
      exit 2
    fi
    case "$test" in
      coverage/*) ;;
      *)
        echo "==> ERROR: GRUG_CI_COVERAGE_CARRY_OVER names '${test}', which is not a coverage test: each has to name a test under coverage/." >&2
        exit 2
        ;;
    esac
    if [ ! -f "${MODS_DIR}/${test}" ]; then
      echo "==> ERROR: GRUG_CI_COVERAGE_CARRY_OVER names '${test}', but ${MODS_DIR} has no such coverage test." >&2
      exit 2
    fi
    # A name repeated in the list counts once, as the runner treats it.
    case "$carried_tests" in *" ${test} "*) continue ;; esac
    case "$leg_tests" in
      *",${test},"*)
        echo "==> ${test} is one of this leg's own GRUG_CI_TESTS, so it runs rather than being carried over"
        continue
        ;;
    esac
    kept_carry_over+=("$test")
    carried_tests="${carried_tests}${test} "
    carried_total=$((carried_total + 1))
    # A forwarded_ test is not in the expected count above, because a client's run skips it.
    # Carrying one over must then subtract nothing: the game skips it either way, and subtracting
    # it would expect fewer tests than the game reports and fail a green run (#1084). It is still
    # carried over and still named to the game, which skips it like any carried-over test.
    case "$test" in
      */forwarded_*-Test.grug) continue ;;
    esac
    carried=$((carried + 1))
  done
  # The runner skips what this names, so it has to lose the leg's own tests too.
  GRUG_CI_COVERAGE_CARRY_OVER=$(IFS=,; echo "${kept_carry_over[*]}")
  export GRUG_CI_COVERAGE_CARRY_OVER
  # The carry-over subtracts only when the coverage mod's tests are counted at all: the mods
  # selection above may have left them out, in which case there is nothing to carry over.
  counting_coverage=true
  if [ -n "${GRUG_CI_MODS//[[:space:]]/}" ]; then
    case " ${selected_mods} " in *" coverage "*) ;; *) counting_coverage=false ;; esac
  fi
  if [ "$counting_coverage" = false ]; then
    if [ "$carried_total" -gt 0 ]; then
      echo "==> ERROR: GRUG_CI_COVERAGE_CARRY_OVER names ${carried_total} coverage test(s), but the mods selection runs no coverage test." >&2
      exit 2
    fi
  else
    EXPECTED_TESTS=$((EXPECTED_TESTS - carried))
    echo "==> GRUG_CI_COVERAGE_CARRY_OVER carries over ${carried_total} coverage test(s) from the base commit's recorded coverage, whose assertions do not rerun:${carried_tests# }"
  fi
fi

# GRUG_CI_RELOAD_BETWEEN_REPEATS, read by the runner in core, makes it leave the world and enter
# it again at every pass boundary of a GRUG_CI_REPEATS run, so the next pass starts in a world the
# client has just rejoined (#2145). It needs GRUG_CI_REPEATS of at least 2 and is off unless set;
# the rejoin proof in build.yml is the run that sets it. The script passes it through unchanged.

# GRUG_CI_TESTS, a comma separated list of test paths, runs only those tests, as the runner in core
# reads the same variable for (#2145). A run that cannot execute every test of its mods selection
# names the ones it can, and the count the game prints as passed is then the count of these, not of
# the mods selection: a one-test launch under GRUG_CI_MODS=buildguide would otherwise wait for the
# whole mod's count. The names are checked against the tree and against the selected mods first, so
# a name the run cannot execute stops the script before the game starts instead of passing a run
# that quietly ran less than its launch was asked to.
GRUG_CI_TESTS="${GRUG_CI_TESTS:-}"
if [ -n "${GRUG_CI_TESTS//[[:space:]]/}" ]; then
  selected_tests=" "
  selected_test_count=0
  # The comma appended here keeps read from dropping a last empty entry, such as the one in "a,".
  IFS=, read -r -a requested_tests <<< "${GRUG_CI_TESTS},"
  for test in "${requested_tests[@]}"; do
    test="${test#"${test%%[![:space:]]*}"}"
    test="${test%"${test##*[![:space:]]}"}"
    if [ -z "$test" ]; then
      echo "==> ERROR: GRUG_CI_TESTS has an empty entry, but each has to name a test: '${GRUG_CI_TESTS}'" >&2
      exit 2
    fi
    case "$test" in
      */tests/*-Test.grug) ;;
      *)
        echo "==> ERROR: GRUG_CI_TESTS names '${test}', which is not a mod test path such as buildguide/tests/restart_state-Test.grug." >&2
        exit 2
        ;;
    esac
    if [ ! -f "${MODS_DIR}/${test}" ]; then
      echo "==> ERROR: GRUG_CI_TESTS names '${test}', but ${MODS_DIR#"${REPO_ROOT}/"}/${test} does not exist." >&2
      exit 2
    fi
    case " ${running_mods[*]} " in
      *" ${test%%/*} "*) ;;
      *)
        echo "==> ERROR: GRUG_CI_TESTS names '${test}', but its mod is not in this launch's mods selection." >&2
        exit 2
        ;;
    esac
    # A name repeated in the list counts once, as the runner treats it.
    case "$selected_tests" in *" ${test} "*) continue ;; esac
    selected_tests="${selected_tests}${test} "
    # A forwarded_ test runs only on a dedicated server that forwards client calls, as the initial
    # count above says.
    case "$test" in
      */forwarded_*-Test.grug) continue ;;
    esac
    selected_test_count=$((selected_test_count + 1))
  done
  # `ALL 0 TESTS PASSED` would pass a leg that checked nothing. A leg that is meant to run none is
  # boot-only, which leg-selection.py decides above and which empties GRUG_CI_TESTS.
  if [ "$selected_test_count" -eq 0 ]; then
    echo "==> ERROR: GRUG_CI_TESTS selects no test this run executes:${selected_tests}" >&2
    exit 2
  fi
  EXPECTED_TESTS=$selected_test_count
  echo "==> GRUG_CI_TESTS selects the tests of:${selected_tests}(${EXPECTED_TESTS} tests)"
fi
SUCCESS_MSG="[GRUG CI] ALL ${EXPECTED_TESTS} TESTS PASSED"
BOOT_MSG="[GRUG CI] BOOT TO TITLE SCREEN SUCCESSFUL"
GRUG_LOADED_MSG="[GRUG CI] GRUG LOADED"

if [ "$PHASE" != build ]; then
  if [ ! -f "${REPO_ROOT}/${LOADER_DIR}/test-save.txt" ]; then
    echo "==> ERROR: ${LOADER_DIR}/test-save.txt is missing. Every loader must specify a test save." >&2
    exit 1
  fi

  # Read the target zip name, trimming any whitespace/newlines
  SAVE_ZIP=$(tr -d ' \n\r' < "${REPO_ROOT}/${LOADER_DIR}/test-save.txt")
  
  if [ -z "$SAVE_ZIP" ] || [ ! -f "${REPO_ROOT}/test-saves/${SAVE_ZIP}" ]; then
    echo "==> ERROR: ${LOADER_DIR}/test-save.txt specifies '${SAVE_ZIP}', but the zip was not found in test-saves/." >&2
    exit 1
  fi

  # Replace the run's saves with a pristine copy every launch. The game autosaves into run/, so
  # reusing the directory lets the world and the player's health/position drift between runs; a
  # mutated world is what made the screenshot test flaky.
  echo "==> Replacing ${GAME_DIR#"${REPO_ROOT}/"}/saves with a fresh copy of test-saves/${SAVE_ZIP}"
  rm -rf "${GAME_DIR}/saves"
  mkdir -p "${GAME_DIR}/saves/"
  # Git Bash has no unzip, so the save is unpacked by Python, which every runner has. PYTHON is the
  # interpreter the mods selection above already picked (on Windows python3 can be a Microsoft Store
  # stub that opens the store instead of running anything).
  "$PYTHON" -m zipfile -e "${REPO_ROOT}/test-saves/${SAVE_ZIP}" "${GAME_DIR}/saves/"
fi

# Forge's early load window is cosmetic and can only hurt a headless CI run: it creates its GL window
# from a scheduled task with a hard 10-second deadline, and when it misses that deadline it aborts
# with "Failed to initialize graphics window" and blocks forever in a TinyFileDialogs message box
# (there is no desktop), so the game never reaches the title screen. That is the Forge CI flake. The
# switch lives in the game's config file rather than a system property, and run/ is not committed, so
# write it here before the game reads it. earlyWindowControl=false makes Forge use its DummyProvider,
# which just means there is no loading screen.
if [ "$PHASE" != build ] && grep -q "net.minecraftforge.gradle" "${LOADER_DIR}/build.gradle" 2>/dev/null; then
  FML_CONFIG="${GAME_DIR}/config/fml.toml"
  mkdir -p "$(dirname "$FML_CONFIG")"
  if [ -f "$FML_CONFIG" ] && grep -q "^earlyWindowControl" "$FML_CONFIG"; then
    sed -i 's/^earlyWindowControl.*/earlyWindowControl = false/' "$FML_CONFIG"
  elif [ -f "$FML_CONFIG" ]; then
    printf '\n#Disable the cosmetic early load window (CI has no desktop to fall back to).\nearlyWindowControl = false\n' >> "$FML_CONFIG"
  else
    printf '#Disable the cosmetic early load window (CI has no desktop to fall back to).\nearlyWindowControl = false\n' > "$FML_CONFIG"
  fi
fi

timeout_secs="${GRUG_CI_RUN_TIMEOUT:-120}"
# Each pass after the first adds this many seconds, so the watch scales with GRUG_CI_REPEATS.
timeout_secs=$((timeout_secs + ${GRUG_CI_RUN_TIMEOUT_PER_EXTRA_REPEAT:-0} * (${GRUG_CI_REPEATS:-1} - 1)))
# A production launch installs the game and its mod loader before the game exists: the launcher
# downloads the client, its libraries and its assets, and Forge additionally fetches its installer
# libraries and generates MCP data. All of that is network-bound, and a slow network there must not
# spend the game's budget, which is what made a slow install read as a game that never started
# (#725). The install has its own limit, the same 600s guard against a hang that a build-run's build
# gets, while the game's own limit above is unchanged.
install_timeout_secs="${GRUG_CI_INSTALL_TIMEOUT:-600}"
# The crash shapes and the abort pattern come from game-crash-patterns.sh, so this job and a
# dedicated leg read the same lines (#3075). The abort keeps its own name because it is a status of
# its own here.
crash_re="$GAME_CRASH_RE"
ABORT_RE="$NATIVE_ABORT_RE"

# A reference run stages the real mod's jars beside the run, in GRUG_REFERENCE_MODS_DIR. The
# 1.2.5-forge build copies them into its own run/mods, whose prepareRunDir owns that directory;
# every other loader's development run scans run/mods without anything writing it, so a reference
# run puts the jars there before the game starts and takes out again exactly what it put in. A
# normal run never sees them.
reference_mods_staged=()
if [ -n "${GRUG_REFERENCE_MODS_DIR:-}" ] && { [ "$PHASE" = run ] || [ "$PHASE" = build-run ]; }; then
  mkdir -p "${GAME_DIR}/mods"
  for reference_mod in "${GRUG_REFERENCE_MODS_DIR}"/*.jar; do
    [ -e "$reference_mod" ] || continue
    staged_mod="${GAME_DIR}/mods/$(basename "$reference_mod")"
    cp -f "$reference_mod" "$staged_mod"
    reference_mods_staged+=("$staged_mod")
  done
  echo "==> Staged ${#reference_mods_staged[@]} reference mod jar(s) in ${GAME_DIR#"${REPO_ROOT}/"}/mods"
fi

gradle_pid=""
tail_pid=""

cleanup() {
  if [ "${#reference_mods_staged[@]}" -gt 0 ]; then
    rm -f "${reference_mods_staged[@]}"
  fi
  [ -n "$tail_pid" ] && kill "$tail_pid" 2>/dev/null || true
  [ -n "$gradle_pid" ] || return 0
  kill -TERM -- "-${gradle_pid}" 2>/dev/null || true
  for _ in $(seq 1 10); do
    kill -0 "$gradle_pid" 2>/dev/null || break
    sleep 1
  done
  kill -KILL -- "-${gradle_pid}" 2>/dev/null || true
  # Git Bash has no process groups to signal, and the game is a Windows process it cannot reach
  # through its own pid, so the runner's Java processes are ended by name.
  if [ "$WINDOWS" = true ]; then taskkill //F //T //IM java.exe >/dev/null 2>&1 || true; fi
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

if [ "$PHASE" = build-run ]; then
  echo "==> Building and launching $LOADER in one Gradle invocation, waiting up to ${timeout_secs}s from the game's start for the tests to pass..."
elif [ "$PHASE" = production ]; then
  echo "==> Installing $LOADER, waiting up to ${install_timeout_secs}s for the install and then up to ${timeout_secs}s for the tests to pass..."
else
  echo "==> Launching $LOADER, waiting up to ${timeout_secs}s for the tests to pass..."
fi
# The launch runs under setsid, and --wait keeps the session leader this script samples alive until
# the process it started has ended, so a setsid that decides to fork leaves a pid that names the
# launch for its whole life (#3146). Windows has no setsid, and cleanup ends its Java processes by
# name instead.
SETSID="setsid --wait"
[ "$WINDOWS" = true ] && SETSID=

# The task is :runClient in a standalone loader's own build, which has no task prefix.
game_start_re="^> Task ${task_prefix:-:}runClient( |\$)"

# The end of a production install, which is where the game's own limit starts. portablemc 5.0.6
# prints "Launched" once it has spawned the game process, and only then: its install events end
# with "Loader installed, retrying to start the game", a word "Launched" does not contain. A loader
# whose production launch installs nothing (1.2.5-forge and 1.7.10-forge run the game from their
# Gradle task) prints the harness line instead, in launch-production.sh, so its limit starts at the
# launch as before.
production_game_start_re='Launched|\[GRUG CI\] GAME LAUNCHING'

# The launcher's own account of a failed install: portablemc's [ ERRO ] lines name the URL and the
# reason, which its batch summary alone does not. Prints a fixed ten-line window from the first
# [ ERRO ] line, so the URL and the reason lines that carry no prefix are included and a second
# failed entry can be too. Falls back to the log's last ten lines when the launcher wrote no [ ERRO ]
# line; an empty log leaves only the caller's exit line and the line naming the log (#1149).
launcher_errors() {
  if grep -q -F '[ ERRO ]' "$LOG_FILE"; then
    grep -m1 -A10 -F '[ ERRO ]' "$LOG_FILE" >&2
  else
    tail -n 10 "$LOG_FILE" >&2
  fi
}

# One attempt, and one more when the first failed fetching what the build or the install needs
# rather than on the code. The game never started in that case, so repeating the whole invocation
# repeats nothing the game did; any other outcome ends the job here, with the log of the attempt
# that decided it.
#
# The install's limit runs from the first attempt and a retry spends what is left of it rather than
# asking for a second window. A cold-cache install that is merely slow is never restarted, and the
# two attempts cannot outlast the job's own 25 minutes (#1149).
production_deadline=$((SECONDS + install_timeout_secs))
attempt=1
while :; do
  : > "$LOG_FILE"

  # Follow the log in the background so we get real-time output in the CI console
  tail -f "$LOG_FILE" &
  tail_pid=$!

  # setsid gives the launch its own process group so cleanup can kill Gradle and the game together,
  # and --wait keeps that group's leader, whose pid the polls sample, alive until the launch has
  # ended (#3146). Windows has no process group, and cleanup ends its Java processes by name instead.
  if [ "$PHASE" = production ]; then
    $SETSID "${REPO_ROOT}/.github/scripts/launch-production.sh" "$LOADER" "$GAME_DIR" "$UNIVERSAL_JAR" >"$LOG_FILE" 2>&1 &
  else
    $SETSID ./gradlew "${run_tasks[@]}" "${gradle_args[@]}" --no-daemon >"$LOG_FILE" 2>&1 &
  fi
  gradle_pid=$!

  # Where the game's own output starts in the log, as a byte offset for tail -c. A run phase starts
  # with the game, so that is the whole log. In build-run the log first holds the build, whose output
  # (a compiler warning that mentions a failure, say) must not be read as the game's, so the game is
  # only looked for after the line Gradle prints when it starts the runClient task, and the time limit
  # starts there too: a slow build never eats the game's budget. The build has a limit of its own, a
  # guard against a hang that is well inside the job's. A production launch starts the same way with
  # its installer's output, so its game is looked for at the line that reports the launch, and that
  # is where its limit starts; the install's own limit runs before it.
  log_offset=1
  game_started=true
  deadline=$((SECONDS + timeout_secs))
  if [ "$PHASE" = build-run ]; then
    game_started=false
    deadline=$((SECONDS + ${GRUG_CI_BUILD_TIMEOUT:-600}))
  elif [ "$PHASE" = production ]; then
    game_started=false
    deadline=$production_deadline
  fi

  # grep over the game's part of the log.
  game_log_grep() {
    if [ "$log_offset" -le 1 ]; then
      grep "$@" "$LOG_FILE"
    else
      grep "$@" < <(tail -c "+${log_offset}" "$LOG_FILE")
    fi
  }

  status=timeout
  reached_title=false
  while [ "$SECONDS" -lt "$deadline" ]; do
    # Sampled before the log is read, never after: a process that dies between the reads and a
    # liveness test written last would leave its final line unread and be reported as a bare exit.
    # A game that was already dead here wrote everything it ever will before this point, so the
    # reads below see all of it. A boot-only game prints GRUG LOADED and exits at once, so it hit
    # exactly that window (#597).
    alive=true
    kill -0 "$gradle_pid" 2>/dev/null || alive=false

    if [ "$game_started" = false ]; then
      if [ "$PHASE" = production ]; then
        # The launcher is installing the game and its mod loader. Once it reports the launch, the
        # game's own limit replaces the install's, and the game's checks below run from there.
        if grep -q -E "$production_game_start_re" "$LOG_FILE"; then
          game_started=true
          deadline=$((SECONDS + timeout_secs))
          echo "==> The install of $LOADER finished and its game starts. Waiting up to ${timeout_secs}s for the tests to pass..."
        elif [ "$alive" = false ]; then
          # The launcher ended before it reported a launch, so the install failed and its log says
          # why. That is an exit, the same classification a failed install had before it had a
          # limit of its own.
          status=exited
          break
        else
          sleep 1
          continue
        fi
      else
        start_line=$(grep -b -m1 -E "$game_start_re" "$LOG_FILE" || true)
        if [ -n "$start_line" ]; then
          game_started=true
          log_offset=$(( ${start_line%%:*} + 1 ))
          deadline=$((SECONDS + timeout_secs))
          echo "==> The build of $LOADER finished and its game starts. Waiting up to ${timeout_secs}s for the tests to pass..."
        elif [ "$alive" = false ]; then
          # Gradle ended before it started the game, so the build failed. A compile error is that, and
          # the log above says which; it is not a game that exited.
          status=buildfailed
          break
        else
          sleep 1
          continue
        fi
      fi
    fi

    if [ "$reached_title" = false ] && grep -q -F "$BOOT_MSG" "$LOG_FILE"; then
      echo "==> $LOADER reached the title screen. Waiting for tests to complete..."
      reached_title=true
    fi

    if grep -q -F "$SUCCESS_MSG" "$LOG_FILE"; then status=success; break; fi
    # A boot-only run is done once grug has loaded: the native loaded, the VM started and the mods
    # compiled, which is everything specific to grug on the platform. A crash before that is still
    # caught by the checks below.
    if [ -n "${GRUG_CI_BOOT_ONLY:-}" ] && grep -q -F "$GRUG_LOADED_MSG" "$LOG_FILE"; then status=success; break; fi
    if game_log_grep -q "FAIL "; then status=failed; break; fi
    if game_log_grep -q -E "$crash_re"; then
      # Gradle forwards the game's output in batches, so the batch that lands between this poll's
      # boot check above and this one can hold both the line that ends a boot-only run and the
      # crash line: the 1.7.10-forge Windows leg printed GRUG LOADED and FML's trapped System.exit
      # in one batch (#2438). Read the log again here, so a boot-only run whose line arrived in
      # that batch is still the pass it is, and a crash before the line stays a crash.
      if [ -n "${GRUG_CI_BOOT_ONLY:-}" ] && grep -q -F "$GRUG_LOADED_MSG" "$LOG_FILE"; then
        status=success
      else
        status=crashed
      fi
      break
    fi
    # Checked before the liveness test below, because a Rust panic is written to the log a moment
    # before the process dies: on the poll that sees both, the liveness test would report a bare
    # "exited" and the panic, which is the whole diagnosis, would go unread.
    if game_log_grep -q -E "$ABORT_RE"; then status=aborted; break; fi
    if [ "$alive" = false ]; then status=exited; break; fi
    sleep 1
  done

  # Kill tail manually so it doesn't leak into the next attempt
  [ -n "$tail_pid" ] && kill "$tail_pid" 2>/dev/null || true
  tail_pid=""

  if [ "$attempt" -ge "$MAX_GRADLE_ATTEMPTS" ]; then
    break
  fi
  # Only a failure before the game started can be a download: buildfailed is Gradle ending before
  # runClient, and exited is the same in a run phase, which has no build to tell it from a game that
  # exited. A test failure, a crash, an abort and a timeout are never retried. A production install
  # is retried too, because its launcher gives up on a single bad connection and the install before
  # the launch repeats nothing the game did (#1149).
  if [ "$status" != buildfailed ] && [ "$status" != exited ]; then
    break
  fi
  # The run phase reads the whole log as the game's, so a line in it that looks like a download
  # failure could be the game's own. Gradle's runClient line is what says the game started, and a
  # game that ran is never repeated; a production launch's equivalent is the line its launcher
  # prints when the game is spawned, so an install that failed before it can be retried but a game
  # that reached the title screen and then failed cannot (#1149).
  started_re="$game_start_re"
  if [ "$PHASE" = production ]; then
    started_re="$production_game_start_re"
  fi
  if [ "$status" = exited ] && grep -q -E "$started_re" "$LOG_FILE"; then
    break
  fi
  if ! reason=$(retryable_failure "$LOG_FILE"); then
    break
  fi
  cp "$LOG_FILE" "${LOG_FILE}.attempt-${attempt}"
  if [ "$PHASE" = production ]; then
    echo "==> The launcher failed fetching what it needs, not on the code:" >&2
    launcher_errors
  else
    echo "==> Gradle failed fetching what it needs, not on the code: $reason" >&2
  fi
  echo "==> Retrying $LOADER, attempt $((attempt + 1)) of ${MAX_GRADLE_ATTEMPTS}." >&2
  echo "==> The failed attempt's log is ${LOG_FILE#"${REPO_ROOT}/"}.attempt-${attempt}" >&2
  attempt=$((attempt + 1))
done

# Prints the grug-rs abort report for the log, if it holds one, and puts the same text in the job
# summary so the panic is readable from the checks list instead of only from the raw log.
report_native_abort() {
  local report
  report=$("${REPO_ROOT}/.github/scripts/report-native-abort.sh" "$LOG_FILE" "$1" || true)
  [ -n "$report" ] || return 0

  printf '%s\n' "$report" >&2

  if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
    {
      echo "### $LOADER aborted inside grug-rs"
      echo
      echo 'A Rust panic in grug-rs cannot unwind out of an \`extern "C"\` frame, so it aborts the'
      echo 'JVM rather than failing a test.'
      echo
      echo '```'
      printf '%s\n' "$report"
      echo '```'
    } >>"$GITHUB_STEP_SUMMARY"
  fi
}

case "$status" in
  success)
    if [ -n "${GRUG_CI_BOOT_ONLY:-}" ]; then
      echo "==> $LOADER loaded grug. The tests were not run: this is a boot-only run."
    else
      echo "==> $LOADER successfully ran and passed all tests."
    fi
    ;;
  failed)
    echo "==> $LOADER tests failed." >&2
    game_log_grep -n -B2 -A10 "FAIL " >&2 || true
    # The loop classifies on the first FAIL line, so a panic that lands after it, during shutdown
    # for example, would otherwise be reported as a plain test failure and never surfaced.
    report_native_abort ""
    ;;
  crashed)
    if [ "$reached_title" = true ]; then
      echo "==> $LOADER's game thread crashed AFTER reaching the title screen." >&2
    else
      echo "==> $LOADER's game thread crashed BEFORE reaching the title screen." >&2
    fi
    echo "==> First fatal error in $LOG_FILE:" >&2
    game_log_grep -n -m1 -B2 -A14 -E "$crash_re" >&2 || true
    ;;
  aborted)
    # The poll loop matched a panic that aborts the process, so this normally returns at once. Stop
    # at the loop's deadline anyway: a log string that only looks like a panic must not make the
    # script wait past the timeout it promises.
    while kill -0 "$gradle_pid" 2>/dev/null && [ "$SECONDS" -lt "$deadline" ]; do
      sleep 1
    done
    exit_code=""
    if ! kill -0 "$gradle_pid" 2>/dev/null; then
      wait "$gradle_pid"
      exit_code=$?
    fi
    if [ "$reached_title" = true ]; then
      echo "==> $LOADER's game process aborted inside grug-rs after reaching the title screen." >&2
    else
      echo "==> $LOADER's game process aborted inside grug-rs before reaching the title screen." >&2
    fi
    report_native_abort "$exit_code"
    ;;
  buildfailed)
    wait "$gradle_pid"
    exit_code=$?
    # A loader's own unit tests run in the same invocation as the build, so their failure reaches
    # this state too, and it is not a build failure.
    if grep -q -E "> Task .*:test FAILED" "$LOG_FILE"; then
      echo "==> $LOADER's unit tests failed (exit code $exit_code), so the game was never launched." >&2
    else
      echo "==> Gradle failed to build $LOADER (exit code $exit_code), so the game was never launched." >&2
    fi
    # The compiler's complaints, then Gradle's own account of what went wrong.
    grep -n -m20 "error:" "$LOG_FILE" >&2 || true
    grep -n -m1 -A12 "^\* What went wrong:" "$LOG_FILE" >&2 || true
    echo "==> See $LOG_FILE" >&2
    ;;
  exited)
    wait "$gradle_pid"
    exit_code=$?
    if [ "$PHASE" = production ] && [ "$game_started" = false ]; then
      # Only the launcher ran, and its own account of why it stopped is its [ ERRO ] lines: the
      # batch summary says one entry failed without naming it, so the lines after it say which
      # download failed and why. Without this they reach only the artifact, which the job log does
      # not hold (#1149).
      echo "==> The install of $LOADER exited (exit code $exit_code) before it reported a launch." >&2
      launcher_errors
    elif [ "$reached_title" = true ]; then
      echo "==> $LOADER's build/game process exited (exit code $exit_code) after reaching the title screen but before passing tests." >&2
    else
      echo "==> $LOADER's build/game process exited (exit code $exit_code) before reaching the title screen." >&2
    fi
    # A panic written to the log after the loop's own check still lands here, so the report is
    # attempted here too rather than only in the aborted branch above.
    report_native_abort "$exit_code"
    echo "==> See $LOG_FILE" >&2
    ;;
  timeout)
    if [ "$PHASE" = production ] && [ "$game_started" = false ]; then
      # The install never reported a launch, so the game has not started and its own limit has not
      # been spent. Saying it timed out "waiting to reach the title screen" would blame the game
      # for the installer's network, and naming the seconds would overstate a retry that spent only
      # what was left of the first attempt's window, so the line names the shared limit.
      echo "==> The install of $LOADER used its ${install_timeout_secs}s limit without reporting a game start." >&2
      echo "==> The game's own ${timeout_secs}s limit had not started." >&2
      echo "==> Check $LOG_FILE, and raise GRUG_CI_INSTALL_TIMEOUT if the installer was still making progress." >&2
    elif [ "$game_started" = false ]; then
      echo "==> Timed out after ${GRUG_CI_BUILD_TIMEOUT:-600}s building $LOADER, before its game started." >&2
      echo "==> Check $LOG_FILE, and raise GRUG_CI_BUILD_TIMEOUT if it was still making progress." >&2
    elif [ "$reached_title" = true ]; then
      echo "==> Timed out after ${timeout_secs}s waiting for $LOADER tests to pass (but it DID reach the title screen)." >&2
      echo "==> Check $LOG_FILE, and raise GRUG_CI_RUN_TIMEOUT if it was still making progress." >&2
    else
      echo "==> Timed out after ${timeout_secs}s waiting for $LOADER to reach the title screen." >&2
      echo "==> Check $LOG_FILE, and raise GRUG_CI_RUN_TIMEOUT if it was still making progress." >&2
    fi

    if command -v jcmd >/dev/null 2>&1; then
      # Which JVMs to dump is jvm-pids.py, one rule for this script and run-multiplayer.sh: Gradle's
      # own daemon, wrapper, launcher and worker are left out, and nothing else is, because the
      # game's command line holds Gradle's cache paths and filtering on those once skipped the game
      # entirely.
      echo "==> JVMs found by jcmd:" >&2
      jcmd -l 2>&1 | cut -c1-160 >&2 || true
      for jp in $(jcmd -l 2>/dev/null | "${PYTHON}" "${SCRIPT_DIR}/jvm-pids.py"); do
        # Every thread, not only the game's own: the holder of a lock the game threads wait on is
        # some other thread, and printing only the four game threads is what made #2405's dump
        # unable to name it.
        echo "==> Thread dump of JVM $jp:" >&2
        jcmd "$jp" Thread.print >&2 2>&1 || true
      done
    fi
    ;;
esac

# A run under GRUG_CI_KEEP_GOING goes on past a failed test, so the log can name several before the
# line that ended the watch, or before a crash or a hang that left no summary (#3281).
if [ "$status" != success ] && grep -q -F '[GRUG CI] TEST FAILED' "$LOG_FILE"; then
  echo "==> The tests that failed before the run ended:" >&2
  grep -F -A1 '[GRUG CI] TEST FAILED' "$LOG_FILE" >&2
fi

[ "$status" = success ]
