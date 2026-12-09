#!/usr/bin/env bash
# The smoketest job's steps (#1589), runnable locally: builds the host twice, once with
# AddressSanitizer and UBSan and once with gcov instrumentation, runs every mods/coverage/ logic
# test on each, and prints the contract, line and branch coverage counts. A build or sanitizer
# failure, a failing selftest, an orphaned or duplicate implementation and a host that does not start
# fail it. The contract always fails when a mod_api.json entry is missing and contract_baseline.txt
# does not list it, or when a line there names an entry the host now implements, so a pull request
# cannot add an entry without its smoketest implementation (#1548). The counts of passing tests and
# coverage are reported unless a switch below turns one into a failure.
#
# It also runs the benchmark mode's own test (#3104): the proof benchmark under
# mods/coverage/benchmarks/ builds one row, once with SMOKETEST_BENCH_ITEMS and
# SMOKETEST_BENCH_SLOTS naming the counts the row divides by and once without them.
#
#   GRUG_RS=<grug-rs checkout holding target/release/libgruggers.a> .github/smoketest/run.sh
#
#   SMOKETEST_MOD_NAMES=<mod>[,<mod>...|all]
#       Also run these mods' logic tests and report the counts. A failing one never fails the run:
#       the host approximates some subsystems, so a FAIL says nothing about the port, and the real
#       loader stays the oracle (#1589). A host crash or a sanitizer finding still fails. On a pull
#       request the job passes no value and the mods are the ones SMOKETEST_BASE_SHA's diff
#       changed; the weekly dispatch passes `all`; a porting agent passes the one mod it works on.
#
# Switches. All three assertions are on by default, and off only when the variable is set to
# exactly `false` (so `true`, `0` and empty leave them on), which is how a diagnostic run turns one
# off without touching a repository setting:
#   SMOKETEST_ASSERT_CONTRACT   fail unless the only entries still missing are the graphical ones
#                               contract_baseline.txt allows, the #1548 closure check
#   SMOKETEST_ASSERT_COVERAGE   fail below 100% line or branch coverage of smoketest.c (see line_coverage.py)
#   SMOKETEST_ASSERT_TESTS      fail when a test fails, not only on a sanitizer error or a crash
# Nothing here is cached: a run takes about a second.
set -u
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
build=$(mktemp -d)
trap 'rm -rf "$build"' EXIT
export GRUG_RS=${GRUG_RS:?set GRUG_RS to a grug-rs checkout with target/release/libgruggers.a}
status=0

tests=$(cd "$root/mods/coverage" && ls tests/*-Test.grug | sed 's|^|coverage/|')

# Sanitizer findings abort with exit code 99, which a test failure (exit 1) never uses.
export ASAN_OPTIONS="exitcode=99:detect_leaks=1"
export UBSAN_OPTIONS="exitcode=99:print_stacktrace=1"
export LSAN_OPTIONS="exitcode=99:suppressions=$here/lsan.supp"

# The sanitizer and selftest builds need no coverage data, so they use clang when it is installed:
# its -O2 build of the host takes about half gcc's, and those two builds are most of this job. The
# coverage build below stays gcc even when clang is present, because line_coverage.py reads gcov's
# branch numbering and the #2220 arm lists are written in it, which another compiler numbers again.
# The host models some state that no test reads yet, which clang warns is set but never used in a
# global and gcc does not warn about, so clang gets that class of warning turned off to keep
# -Werror honest. The spelling is the one every clang has: the newer, narrower
# -Wno-unused-but-set-global is unknown to clang 18, which the ubuntu-24.04 image runs.
cc=$(command -v clang || command -v gcc)
echo "== compiler: $("$cc" --version | head -1)"
cflags="-O2 -g -Wall -Wextra -Wpedantic -Werror -std=gnu11"
[ "${cc##*/}" = clang ] && cflags="$cflags -Wno-unused-but-set-variable"

run() { # <binary> <label>
    # shellcheck disable=SC2086
    "$1" "$root" $tests >"$build/$2.log" 2>&1
    local rc=$?
    local pass fail
    pass=$(grep -c '^PASS' "$build/$2.log")
    fail=$(grep -c '^FAIL' "$build/$2.log")
    echo "$2: $pass tests passed, $fail failed (exit $rc)"
    if [ $((pass + fail)) -eq 0 ]; then
        echo "::error::the $2 run printed no PASS or FAIL line, so the host did not start (exit $rc)"
        tail -60 "$build/$2.log"
        status=1
    elif [ "$rc" -gt 1 ]; then
        echo "::error::the $2 run crashed or a sanitizer found something (exit $rc)"
        tail -60 "$build/$2.log"
        status=1
    elif [ "$rc" -eq 1 ] && [ "${SMOKETEST_ASSERT_TESTS:-true}" != false ]; then
        grep '^FAIL' "$build/$2.log" | head -20
        status=1
    fi
}

echo "== AddressSanitizer and UBSan =="
make -C "$here" CC="$cc" CFLAGS="$cflags" OUT="$build/asan" SAN="-fsanitize=address,undefined -fno-sanitize-recover=undefined -fno-omit-frame-pointer" >/dev/null || exit 1
run "$build/asan" sanitizers

# The benchmark mode's own test (#3104): the proof benchmark under mods/coverage/benchmarks/ builds a
# row at a size the harness passes, and the same file is never part of the suite. The first run names
# the item and slot counts the row divides by, the second leaves them unset so both arms are checked.
echo "== benchmark mode: the proof benchmark's row =="
bench=coverage/benchmarks/place_and_read-Benchmark.grug
check_benchmark_log() { # <log> <items|-> <slots|->
    local log=$1 items=$2 slots=$3 rows
    rows=$(grep -c '^BENCHMARK' "$log" || true)
    if [ "$rows" -ne 1 ]; then
        echo "::error::the benchmark run printed $rows BENCHMARK rows instead of one"
        cat "$log"
        status=1
        return
    fi
    if ! awk -F'\t' -v items="$items" -v slots="$slots" '
        /^BENCHMARK/ {
            ok = 1
            for (i = 2; i <= NF; i++) {
                split($i, kv, "=")
                field[kv[1]] = kv[2]
            }
            if (field["scenario"] != "place_and_read-Benchmark.grug") ok = 0
            if (field["nodes"] != "4") ok = 0
            if (field["ticks"] + 0 <= 0) ok = 0
            if (field["calls_per_tick"] + 0 <= 0) ok = 0
            if (field["wall_ms"] + 0 < 0) ok = 0
            if ((items == "-") ? field["calls_per_item"] != "-" : field["calls_per_item"] + 0 <= 0) ok = 0
            if ((slots == "-") ? field["calls_per_slot"] != "-" : field["calls_per_slot"] + 0 <= 0) ok = 0
        }
        END { exit ok ? 0 : 1 }
    ' "$log"; then
        echo "::error::the benchmark row does not hold the fields and values the mode promises"
        grep '^BENCHMARK' "$log"
        status=1
    else
        grep '^BENCHMARK' "$log" | sed 's/^/  /'
    fi
}
SMOKETEST_BENCH_ITEMS=40 SMOKETEST_BENCH_SLOTS=12 "$build/asan" "$root" --benchmark=4 "$bench" >"$build/bench.log" 2>&1 || status=1
check_benchmark_log "$build/bench.log" 40 12
"$build/asan" "$root" --benchmark=4 "$bench" >"$build/bench-nodividers.log" 2>&1 || status=1
check_benchmark_log "$build/bench-nodividers.log" - -

echo "== core/src/main/native: adapter.c and the generated adapter compile with the smoketest's own warning flags =="
jdk=$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")
native="$here/../../core/src/main/native"
generated=$(mktemp -d)
python3 "$here/../../core/generate.py" "$here/../../mod_api.json" "$generated/adapter_generated.c" "$generated/ExportFns.java" "$generated/GenericHostFunctions.java" || status=1
for c in "$native/adapter.c" "$generated/adapter_generated.c"; do
    "$cc" -fsyntax-only -std=gnu11 -Wall -Wextra -Wpedantic -Werror -I"$jdk/include" -I"$jdk/include/linux" -I"$native" "$c" || status=1
done
rm -rf "$generated"

echo "== selftest.c: C tests of the pure helpers, with known answers from a real JDK =="
make -C "$here" CC="$cc" CFLAGS="$cflags" SELFTEST="$build/selftest" "$build/selftest" SAN="-fsanitize=address,undefined -fno-sanitize-recover=undefined -fno-omit-frame-pointer" >/dev/null || exit 1
"$build/selftest" || status=1

echo "== line and branch coverage of smoketest.c, from the mods/coverage/ tests =="
make -C "$here" CC=gcc OUT="$build/cov" CFLAGS="-O0 -g -Wall -Wextra -Wpedantic -Werror -std=gnu11" SAN="--coverage" >/dev/null || exit 1
run "$build/cov" coverage
# A second run with SMOKETEST_CALL_COUNTS set covers the host call count report's own arm (#2487)
# and shows the block a variant harness parses; the counts accumulate into the same gcda, so the
# coverage gate sees both runs.
export SMOKETEST_CALL_COUNTS=1
run "$build/cov" call-counts
echo "the call count block, as a harness parses it:"
grep '^CALLS' "$build/call-counts.log" | head -5
unset SMOKETEST_CALL_COUNTS
(cd "$build" && gcov --branch-probabilities --json-format --stdout cov-smoketest.gcda >gcov.json 2>/dev/null)
cov_args=()
[ "${SMOKETEST_ASSERT_COVERAGE:-true}" != false ] && cov_args=(--assert)
python3 "$here/line_coverage.py" "$build/gcov.json" "$here/smoketest.c" "${cov_args[@]}" || status=1

# A pull request runs the mods it changed as a report, never a gate (#1589): the host stubs every
# graphics call and cannot open a second process, so a FAIL there says nothing about the port. A
# silent drift the other way is what costs a porting agent a CI round trip, so the counts are
# printed whichever they are, and only a crash or a sanitizer finding fails the job.
mods=${SMOKETEST_MOD_NAMES:-}
if [ -z "$mods" ] && [ -n "${SMOKETEST_BASE_SHA:-}" ]; then
    # The mods the diff itself names, not affected-mods.py's answer: that one widens to every mod
    # for a change outside mods/, and a diff that changed no mod has nothing for this report to say.
    # A fetch that fails leaves the changed mods unknown, and a report that was never printed is a
    # silent drift, so it fails the job rather than only the contract check below (#2207).
    if git -C "$root" fetch --quiet --no-tags --depth=1 origin "$SMOKETEST_BASE_SHA" 2>/dev/null; then
        # A rename names both paths, as affected-mods.py asks for, so the mod a file left still runs
        # its remaining tests rather than being dropped from the report.
        if ! changed=$(git -C "$root" diff --no-renames --name-only "$SMOKETEST_BASE_SHA" HEAD -- 'mods/*'); then
            echo "::error::the diff against $SMOKETEST_BASE_SHA could not be read, so the mods this change touched are unknown"
            status=1
            changed=
        fi
        mods=$(printf '%s\n' "$changed" | cut -d/ -f2 | sort -u | paste -sd, -)
    else
        echo "::error::the base $SMOKETEST_BASE_SHA could not be fetched, so the mods this change touched are unknown"
        status=1
    fi
fi
if [ "$mods" = all ]; then
    mods=$(cd "$root/mods" && ls -d */tests 2>/dev/null | cut -d/ -f1 | paste -sd, -)
fi
extra=()
ran=
for mod in ${mods//,/ }; do
    [ "$mod" = coverage ] && continue
    before=${#extra[@]}
    for f in "$root/mods/$mod"/tests/*-Test.grug; do
        [ -e "$f" ] || continue
        extra+=("$mod/tests/$(basename "$f")")
    done
    if [ ${#extra[@]} -eq "$before" ]; then
        # A mistyped name would otherwise read as "that mod has no tests", the false-green direction
        # this report exists to close, so it is named.
        echo "no logic tests to report for '$mod': there is no mods/$mod/tests/*-Test.grug"
    else
        ran="${ran:+$ran,}$mod"
    fi
done
if [ ${#extra[@]} -gt 0 ]; then
    echo "== the changed mods' logic tests, reported only =="
    "$build/asan" "$root" "${extra[@]}" >"$build/mods.log" 2>&1
    mods_rc=$?
    passed=$(grep -c '^PASS' "$build/mods.log")
    stubbed=$(grep -c '^STUBBED' "$build/mods.log")
    failed=$(grep -c '^FAIL' "$build/mods.log")
    echo "$ran: $passed passed, $failed failed, $stubbed stubbed (exit $mods_rc)"
    # A FAIL line carries the source position and the reason sits on the two lines after it, so print
    # them too: a report that names only the position cannot say what drifted.
    grep -A2 '^FAIL' "$build/mods.log" | head -60
    if [ "$mods_rc" -gt 1 ]; then
        echo "::error::the changed-mod run crashed or a sanitizer found something (exit $mods_rc)"
        tail -40 "$build/mods.log"
        status=1
    fi
fi

echo "== contract: every mod_api.json entry needs an implementation =="
"$build/asan" --contract >"$build/contract.log"
contract_rc=$?
tail -1 "$build/contract.log"
if [ "$contract_rc" -ge 2 ]; then
    # An orphan or a duplicate is a defect of the host (a typo, a removed function), not progress.
    echo "::error::the contract check found an implementation that mod_api.json does not have, or one registered twice"
    cat "$build/contract.log"
    status=1
else
    base_args=()
    if [ -n "${SMOKETEST_BASE_SHA:-}" ]; then
        # A base commit that cannot be read is the gate's own failure, not a warning: without it
        # neither a new entry nor a line for an entry that was implemented at base can be judged,
        # and the gate would pass exactly the change it exists to refuse.
        if ! git -C "$root" fetch --quiet --no-tags --depth=1 origin "$SMOKETEST_BASE_SHA" 2>/dev/null ||
            ! git -C "$root" show "$SMOKETEST_BASE_SHA:mod_api.json" >"$build/base_mod_api.json"; then
            echo "::error::the base commit $SMOKETEST_BASE_SHA could not be read, so an entry this change added and a line for an entry that was implemented at base cannot be judged against it"
            status=1
        else
            base_args=(--base-mod-api "$build/base_mod_api.json")
            # The base predates the gate in the change that introduced it, which has no baseline
            # there; any later base has one, and then a line for an entry it did not list is a
            # removed implementation.
            if git -C "$root" show "$SMOKETEST_BASE_SHA:.github/smoketest/contract_baseline.txt" >"$build/base_baseline.txt" 2>/dev/null; then
                base_args+=(--base-baseline "$build/base_baseline.txt")
            else
                echo "::warning::the base commit $SMOKETEST_BASE_SHA has no contract_baseline.txt, so a line for an entry that was implemented at base cannot be refused; only the gate's own change is expected to have such a base"
            fi
        fi
    fi
    contract_args=()
    [ "${SMOKETEST_ASSERT_CONTRACT:-true}" != false ] && contract_args=(--assert-final)
    python3 "$here/contract.py" "$build/contract.log" "$here/contract_baseline.txt" "${base_args[@]}" "${contract_args[@]}" || status=1
fi
exit $status
