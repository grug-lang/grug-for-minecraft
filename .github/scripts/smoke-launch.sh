#!/usr/bin/env bash
# .github/scripts/smoke-launch.sh <recipe> <jar> <work-dir>
#
# Boots a game grug has no layer for with <jar> as its only mod, installed the way a player's
# launcher installs it, and requires what #493 promises there. Each recipe is named by a game in
# universal_jar.py's GAMES, which picks one game per mechanism a mod loader reads the jar by, and is
# listed by `universal_jar.py smoke-matrix`.
#
# Where grug's code runs (Forge, NeoForge, FML 1.7.10 to 1.12.2 and the Fabric family), the game has to stop with grug's
# own error, "grug does not run on ...", through its loader's error path: not with another error
# first, and without grug starting. Where it does not (FML 1.3 to 1.6 and ModLoader), the game has to
# load to its first screen with grug inactive: grug's boot marker cannot be the signal there, so
# the recipe waits on a line its game or loader logs once loading is over, then for the log to go
# quiet with the game still running, and fails on a crash, a crash report, a loader complaint about
# the jar, or any sign that grug started. Either way the screen is captured at the end for a person
# to look at.
#
# <work-dir> receives game/ (the game directory), launch.log and title.png.
#
# The script's own deadline, GRUG_SMOKE_TIMEOUT, defaults to 480 seconds, under the smoke job's
# 10-minute timeout in build.yml, so a game that never decides is reported here with the log's tail
# and not cancelled with nothing printed (#1335). A deadline that expires before the launcher printed
# `Launched` is reported as an install that never got the game started, since the game's own window
# never began. GRUG_SMOKE_HEARTBEAT (30 seconds) is how often the script says how far the launch has
# got.
#
# A launcher that stops while installing, before it spawns the game, is reported as that and not as
# a game that exited, with its own [ ERRO ] lines, the launch's exit status and a log whose progress
# lines are not replayed once per update; an install that failed fetching what it needs is retried
# once, because it repeats nothing the game did (#1431, #1149).
#
# An install can also stall without reporting anything (#2059): one Forge 1.6.4 install spent the
# whole 480-second window on a progress bar stuck at "100.0% (5/6)", the log still growing by a few
# hundred bytes every heartbeat, while a healthy boot of that game reached its loader's end 16.2
# seconds after the script started and the slowest of the nine games took 44.9 seconds. Silence is
# therefore not the signal; the install gets its own budget. GRUG_SMOKE_INSTALL (120 seconds) is how
# long one attempt may install before `Launched`, and past it the attempt's process group is ended,
# its log kept as launch.log.attempt-<n>, its last progress line printed and one retry started with
# the rest of the window. Twice the slowest measured game is 90 seconds, and 120 leaves the retry
# 360 of the 480 seconds, well over the third it needs. The retry is bounded by the window rather
# than by the first attempt's budget, so a healthy retry that installs longer than that budget still
# finishes. `deadline` is still `SECONDS` plus GRUG_SMOKE_TIMEOUT once, before either attempt, so a
# retry never moves it and the smoke job's 10-minute timeout in build.yml still holds. After
# `Launched` no budget applies, because a quiet game is what the game's own deadline reports.

set -euo pipefail
# A background job shares this shell's process group instead of getting a group of its own. Each
# launch is put in a session of its own by the setsid below, which then execs in place because it is
# not a group leader, so the pid this script samples and kills is the session leader that names the
# whole launch. A step shell with job control on hands the job its own group, and setsid then forks
# and exits at once, which loses the launch's group and a sample of its pid (#3146).
set +m

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
# shellcheck source-path=SCRIPTDIR source=launcher.sh
source "${REPO_ROOT}/.github/scripts/launcher.sh"

# ModLoader for Beta 1.7.3 as a player installs it today. Risugami's original builds a File from its
# own code source, which launchwrapper, the way every current launcher boots Beta, reports as a jar:
# URI, so it stops the launch with "URI is not hierarchical". The ModloaderFix build changes only
# that path; its mod_ discovery, which this game tests, is the original's.
MODLOADER_URL="https://github.com/coffeenotfound/ModloaderFix-b1.7.3/releases/download/v1.0.0/ModLoader.Fix.b1.7.3-1.0.0.jar"
MODLOADER_SHA256="725591f1e27624f210206e057f9a38b85f28b955bb7ff25bf2ee2449994f1e8c"

# Forge's and NeoForge's early loading window opens its GL window against a 10-second deadline and,
# when a headless display misses it, blocks forever in a message box. run-loader.sh switches it off
# for the same reason; it only decides whether a loading screen is drawn.
no_early_window() {
  mkdir -p "${GAME_DIR}/config"
  printf 'earlyWindowControl = false\n' >"${GAME_DIR}/config/fml.toml"
}

# Forge 1.16.5 is the one game here whose FMLConfig watches config/fml.toml for changes. On a fresh
# game directory it copies its default, which lacks defaultConfigPath, then corrects the file while
# the watcher reloads it on another thread, which can end the launch with a
# ConcurrentModificationException before the game starts (#3273). Its correction also removes unknown
# keys, so this is exactly the set of keys it defines, each with its default, and it corrects nothing.
# The later Forge and NeoForge FMLConfig watch nothing, so their partial file above is safe.
complete_fml_config_1_16() {
  mkdir -p "${GAME_DIR}/config"
  printf 'splashscreen = true\nmaxThreads = -1\nversionCheck = true\ndefaultConfigPath = "defaultconfigs"\n' \
    >"${GAME_DIR}/config/fml.toml"
}

# Patches ModLoader into a copy of the vanilla b1.7.3 client jar, the way a player installed it:
# ModLoader's classes replace the game's, and META-INF goes, since its signature no longer matches.
install_modloader() {
  local id="$1" vanilla="${MAIN_DIR}/versions/b1.7.3" dir="${MAIN_DIR}/versions/$1"
  local zip="${CACHE_DIR}/modloader-fix-b1.7.3-1.0.0.jar"
  cached_download "$MODLOADER_URL" "$zip"
  echo "${MODLOADER_SHA256}  ${zip}" | sha256sum --check --quiet
  mkdir -p "$dir"
  python3 - "$vanilla/b1.7.3.json" "$vanilla/b1.7.3.jar" "$zip" "$id" "$dir" <<'EOF'
import json, sys, zipfile
profile, vanilla, modloader, id, out = sys.argv[1:]
with zipfile.ZipFile(modloader) as patch:
    added = {n: patch.read(n) for n in patch.namelist() if not n.startswith("META-INF/")}
with zipfile.ZipFile(vanilla) as game, zipfile.ZipFile(f"{out}/{id}.jar", "w") as jar:
    for info in game.infolist():
        if not info.filename.startswith("META-INF/") and info.filename not in added:
            jar.writestr(info, game.read(info))
    for name, data in added.items():
        jar.writestr(name, data)
with open(profile) as f:
    version = json.load(f)
version["id"] = id
# No download entry, so the launcher runs this patched jar rather than fetching Mojang's again.
version.get("downloads", {}).pop("client", None)
with open(f"{out}/{id}.json", "w") as f:
    json.dump(version, f)
EOF
}

# What `launch` runs in the background, in a process group of its own: installs the recipe's game
# and replaces itself with it.
launch() {
  local recipe="$1"
  case "$recipe" in
    forge-1.21.1) no_early_window && start --jvm-policy mojang "forge::1.21.1-52.1.0" ;;
    forge-1.16.5) complete_fml_config_1_16 && start --jvm-policy mojang "forge::1.16.5-36.2.34" ;;
    forge-1.11.2) start --jvm-policy mojang "forge::1.11.2-13.20.1.2588" ;;
    forge-1.6.4) start --jvm-policy mojang "forge::1.6.4-9.11.1.1345" ;;
    neoforge-20.4) no_early_window && start --jvm-policy mojang "neoforge::20.4.253" ;;
    neoforge-21.1) no_early_window && start --jvm-policy mojang "neoforge::21.1.264" ;;
    babric-b1.7.3)
      # Babric as launch-production.sh installs it for StationAPI, without StationAPI.
      babric_lwjgl
      babric_profile 0.17.3
      start "${LEGACY_LIBRARIES[@]}" --jvm-policy system-then-mojang "${BABRIC_LWJGL[@]}" "$BABRIC_VERSION"
      ;;
    modloader-b1.7.3)
      # The dry run only installs the vanilla version, but its output is the only place a fetch that
      # failed there names its URL and status, so it goes to the launch log: discarded, a failed
      # install looked like a game that never started and was never retried (#1431).
      portablemc start --dry b1.7.3
      install_modloader b1.7.3-modloader
      start --jvm-policy mojang b1.7.3-modloader
      ;;
    *)
      echo "==> ERROR: smoke-launch.sh has no recipe ${recipe}." >&2
      exit 2
      ;;
  esac
}

if [ "${1:-}" = --launch ]; then
  GAME_DIR="$3"
  launch "$2"
fi

if [ "$#" -ne 3 ]; then
  echo "Usage: $0 <recipe> <jar> <work-dir>" >&2
  exit 2
fi
RECIPE="$1"
JAR="$(cd "$(dirname "$2")" && pwd)/$(basename "$2")"
WORK="$3"
mkdir -p "$WORK"
WORK="$(cd "$WORK" && pwd)"
GAME_DIR="${WORK}/game"
LOG="${WORK}/launch.log"

# EXPECT is error or inert. For an inert game, READY is the launch log's line that says loading is
# over, and COMPLAINTS are its loader's words for a jar it refuses, skips or warns about, which must
# appear neither there nor in LOADER_LOG, a log the loader keeps of its own.
LOADER_LOG="$LOG"
COMPLAINTS=''
case "$RECIPE" in
  forge-1.21.1 | forge-1.16.5 | forge-1.11.2 | neoforge-20.4 | neoforge-21.1 | babric-b1.7.3)
    EXPECT=error
    ;;
  forge-1.6.4)
    EXPECT=inert
    # Its ASM 4 cannot read the jar's first class, so FML ignores the jar with a warning: the
    # designed outcome, which a crash or a crash report would contradict.
    READY='Forge Mod Loader has successfully loaded'
    ;;
  modloader-b1.7.3)
    EXPECT=inert
    # ModLoader prints this once it has read the mods folder and the class path for mod_ classes,
    # and logs each one it loads to ModLoader.txt. The launcher's last progress line ends in a
    # carriage return, which can leave one in front of it.
    READY=$'^\r?Done\\.'
    LOADER_LOG="${GAME_DIR}/ModLoader.txt"
    COMPLAINTS='Mod Loaded|Failed to load mod'
    ;;
  *)
    echo "==> ERROR: smoke-launch.sh has no recipe ${RECIPE}." >&2
    exit 2
    ;;
esac
# grug's error, from core's GrugUnsupportedGameException.
GRUG_ERROR='grug does not run on'
# A crash on any version: the report every version writes, and the ways a thread dies before one.
CRASHES='---- Minecraft Crash Report ----|Exception in thread "main"|Exception in thread "Minecraft main thread"|Could not execute entrypoint stage|Broken grug invariant'
# grug's own log lines; GrugModsDirectory also creates grug_mods/ in the game directory once a layer
# starts, which problems() checks.
GRUG_STARTED='\[GRUG'
# portablemc prints this once it has spawned the game, and only then: its install events end with
# "Loader installed, retrying to start the game", a word this does not contain. Its absence when the
# process is gone says the launcher stopped while installing, which is a launcher failure and not a
# game that exited (#1431).
LAUNCHED='Launched'
# The launcher's own words for a fetch it gave up on. portablemc retries a timeout or a decode error
# but not a connection reset or a 404 for an artifact a mirror serves a moment later, so one bad
# response ends the whole install (#1431, #1149).
LAUNCHER_FETCH_FAILED='\[ ERRO \] Failed to download'
# One launch and one retry, the rule run-loader.sh applies to a production install: the game never
# started, so the retry repeats nothing it did, and a third attempt would only delay an outage no
# single job can ride out.
MAX_LAUNCH_ATTEMPTS=2
# The launched process's own exit status, kept because `wait` reports it only once; cleared when an
# attempt starts, so a retry never reports the attempt before it.
launch_status=
# Whether an attempt has ended on its install budget, so a deadline that expires during the retry
# names the install budget rather than reporting a slow install.
budget_used=
# portablemc and the game move the cursor back over a progress line with carriage returns, so one
# log line can hold hundreds of updates. A CI log splits them into as many lines, which buries the
# error that follows them (#1431).
CR=$'\r'

rm -rf "$GAME_DIR"
mkdir -p "${GAME_DIR}/mods" "$MAIN_DIR"
cp "$JAR" "${GAME_DIR}/mods/"

attempt=1
# Starts an attempt in its own process group, with its output in the launch log, so cleanup ends the
# launcher and the game together and a retry starts from an empty log.
start_launch() {
  : >"$LOG"
  # A previous attempt's status must not be reported for this one, and the install budget measures
  # from this attempt's start rather than from the launch's.
  launch_status=
  attempt_started=$SECONDS
  # --wait keeps the session leader GAME_PID names alive until the process it started has ended, so
  # a setsid that decides to fork still leaves a pid the liveness samples and the status wait can
  # read (#3146).
  setsid --wait "$0" --launch "$RECIPE" "$GAME_DIR" >"$LOG" 2>&1 &
  GAME_PID=$!
}
start_launch
stop_game() { kill -- "-$GAME_PID" 2>/dev/null || true; }
trap stop_game EXIT

# Problems in the logs and the game directory, printed one per line.
problems() {
  # A game that stops with grug's error crashes and writes a crash report on purpose, and the
  # crash's first lines can reach the log before the line with grug's message, so for it only an
  # exit without that message is a failure, which the wait below reports.
  if [ "$EXPECT" = inert ]; then
    grep -E -m1 -e "$CRASHES" "$LOG" | sed 's/^/crashed: /' || true
    if compgen -G "${GAME_DIR}/crash-reports/*" >/dev/null; then
      echo "crashed: $(ls "${GAME_DIR}/crash-reports")"
    fi
  fi
  if [ -n "$COMPLAINTS" ]; then
    grep -E -m3 -e "$COMPLAINTS" "$LOG" "$LOADER_LOG" 2>/dev/null | sed 's/^/the loader complained: /' || true
  fi
  grep -E -m3 -e "$GRUG_STARTED" "$LOG" | sed 's/^/grug started: /' || true
  if [ -d "${GAME_DIR}/grug_mods" ]; then echo "grug started: it created grug_mods/"; fi
}

# Prints the log as a person reads it: each line as the terminal last drew it, so the hundreds of
# progress updates behind one carriage return are not replayed and the lines that follow them are
# readable in the job log (#1431).
log_lines() {
  local line
  while IFS= read -r line || [ -n "$line" ]; do
    printf '%s\n' "${line##*"${CR}"}"
  done <"$LOG"
}

# The log's last $1 lines, as a person reads them.
log_tail() {
  log_lines | tail -n "$1"
}

# The launcher's own account of a failed install: portablemc's [ ERRO ] line and the URL, path and
# reason beneath it. Empty when the launcher wrote none.
launcher_errors() {
  if grep -aq -F '[ ERRO ]' "$LOG"; then
    log_lines | grep -a -m1 -A10 -F '[ ERRO ]' || true
  fi
}

# Sets launch_status from the launched process's own exit status, taken the one time `wait` can
# report it: a second wait on the same pid reports 127. Only called once the process is known to be
# gone, since wait blocks. Sets the variable rather than printing it, so the wait happens in this
# shell and not in a subshell that no longer owns the child.
take_launch_status() {
  if [ -z "$launch_status" ]; then
    launch_status=0
    wait "$GAME_PID" 2>/dev/null || launch_status=$?
  fi
}

# Reports a failure with what the launch itself said, then stops.
fail() {
  local errors
  echo "==> ERROR: ${RECIPE}: $1" >&2
  errors=$(launcher_errors)
  if [ -n "$errors" ]; then
    echo "==> The launcher's own report:" >&2
    printf '%s\n' "$errors" >&2
  fi
  echo "==> The launch log's last 60 lines:" >&2
  log_tail 60 >&2
  exit 1
}

# One more launch when the attempt never reached `Launched` and $1 says why it repeats nothing the
# game did: a fetch the launcher gave up on, or an install that outlived its budget, whose report $2
# prints. Returns 0 when it restarted the launch and 1 when this attempt is final, which includes
# any log that holds `Launched`: a game that ran is never repeated.
retry_launch() {
  local reason="$1" report="${2:-}"
  [ "$attempt" -lt "$MAX_LAUNCH_ATTEMPTS" ] || return 1
  if grep -aq -E -e "$LAUNCHED" "$LOG"; then return 1; fi
  cp "$LOG" "${LOG}.attempt-${attempt}"
  echo "==> ${RECIPE}: ${reason}, not on the game:" >&2
  if [ -n "$report" ]; then "$report" >&2; fi
  echo "==> Retrying the launch, attempt $((attempt + 1)) of ${MAX_LAUNCH_ATTEMPTS}." >&2
  echo "==> The failed attempt's log is ${LOG}.attempt-${attempt}." >&2
  attempt=$((attempt + 1))
  start_launch
  return 0
}

# The launcher's last progress update as the terminal drew it. portablemc rewrites one line with
# carriage returns and often ends the log right after one, so the last segment `log_lines` prints is
# empty while the segment before it holds "Downloading ... (5/6)", the position #2059 found stuck.
# Splits the log on a carriage return, drops the empty segments and keeps the last, which is the
# install's last visible progress rather than its byte count.
last_progress_line() {
  tr '\r' '\n' <"$LOG" | grep -a -v -e '^$' | tail -n 1 | cut -c 1-200 || true
}

# What the install was doing when its budget ran out, printed by retry_launch and by the failures
# below, so a reader sees the stuck progress position and not only a timeout.
install_report() {
  echo "==> The launcher was still installing; its last progress line was:"
  last_progress_line | sed 's/^/    /'
}

# Prints where each attempt's log is, oldest first, so a failure after a retry points a reader at the
# first attempt's install as well as the live one.
attempt_log_paths() {
  local n
  for ((n = 1; n < attempt; n++)); do printf '%s ' "${LOG}.attempt-${n}"; done
  printf '%s\n' "$LOG"
}

# Fails an install that used its budget, naming the reason, every attempt's log and the live log's
# tail that fail() prints.
fail_install() {
  echo "==> The attempt logs are: $(attempt_log_paths)" >&2
  fail "$1"
}

# Called on every pass of a wait loop while the launched process is alive. The first attempt may
# install for GRUG_SMOKE_INSTALL seconds; an attempt that outlives it has its process group ended,
# its log kept, its last progress line printed and one retry started with the rest of the window,
# which is that retry's budget, so a healthy retry that installs longer than the first budget still
# finishes. Returns 0 when it restarted the launch and 1 when there is nothing to do. A log that
# holds `Launched` is never checked: a quiet game is normal there, and the game's own deadline
# reports it. With no time left for a retry, the failure names the install budget and both logs
# rather than reporting a slow install.
install_budget_exceeded() {
  if grep -aq -E -e "$LAUNCHED" "$LOG"; then return 1; fi
  [ "$attempt" -eq 1 ] || return 1
  if [ $((SECONDS - attempt_started)) -lt "$INSTALL_TIMEOUT" ]; then return 1; fi
  budget_used=1
  stop_game
  # Waits for the ended group, so the retry's log cannot be written to by the attempt it replaces.
  wait "$GAME_PID" 2>/dev/null || true
  # Checked before starting a retry: a launch started into an expiring window would truncate the log
  # this failure prints and leave the retry no time to reach `Launched` (#2059 review).
  if [ "$SECONDS" -ge "$deadline" ]; then
    install_report >&2
    fail_install "the install used its ${INSTALL_TIMEOUT}s budget and the ${SMOKE_TIMEOUT}s window had no time left for a retry"
  fi
  if ! retry_launch "the install used its ${INSTALL_TIMEOUT}s budget" install_report; then
    if grep -aq -E -e "$LAUNCHED" "$LOG"; then
      fail "the launcher started the game as its install budget expired"
    fi
    install_report >&2
    fail_install "the install used its ${INSTALL_TIMEOUT}s budget and was still installing, not on the game"
  fi
  return 0
}

# Called once the launched process is gone: names what stopped it and its exit status, retries a
# launcher install that failed fetching what it needs, and otherwise fails with $1 and the status.
# The fetch-failure line is the evidence that this attempt may be repeated, as the install budget
# is for its own retry; either way retry_launch refuses once `Launched` is in the log.
process_stopped() {
  local summary="$1" status
  take_launch_status
  status=$launch_status
  if ! grep -aq -E -e "$LAUNCHED" "$LOG"; then
    if grep -aq -E -e "$LAUNCHER_FETCH_FAILED" "$LOG" \
      && retry_launch "the launcher failed fetching what it needs" launcher_errors; then
      return 0
    fi
    fail "the launcher exited with status ${status} before it started the game"
  fi
  fail "${summary} (status ${status})"
}

# Called when the deadline expires: names the phase it caught. Without `Launched` the launcher was
# still installing or starting the game, so the game's own window never began and reporting the game
# as the one that failed to decide would send the next reader to the wrong place (#1431).
# run-loader.sh separates the two the same way, by starting the game's window at `Launched`. A retry
# that began after an attempt used its install budget keeps that fact, so its quiet install is named
# as the install budget rather than reported as a slow install (#2059).
deadline_fail() {
  if grep -aq -E -e "$LAUNCHED" "$LOG"; then
    fail "$1 within the timeout"
    return
  fi
  if [ -n "$budget_used" ]; then
    install_report >&2
    fail_install "the launcher was still installing when the ${SMOKE_TIMEOUT}s window ended, after an attempt used its ${INSTALL_TIMEOUT}s install budget"
  fi
  fail "the launcher had not started the game when the ${SMOKE_TIMEOUT}s window ended: no Launched line, so it was still installing"
}

# The whole launch's own deadline, a retry included, under the smoke job's 10-minute timeout so a
# launch that never decides is reported here rather than cancelled with nothing printed (#1335).
SMOKE_TIMEOUT=${GRUG_SMOKE_TIMEOUT:-480}
deadline=$((SECONDS + SMOKE_TIMEOUT))

# The install budget of one attempt, measured from that attempt's start: the first attempt may spend
# this long installing before `Launched` (#2059). Twice the slowest of the nine `without a layer`
# games in run 46521750298 is 89.8 seconds (NeoForge 21.1, 44.9 seconds from the script's start to
# grug's error, which bounds its install from above), so 120 is at least twice the worst measured
# game and leaves the retry 360 of the 480 seconds, well over the third it needs.
INSTALL_TIMEOUT=${GRUG_SMOKE_INSTALL:-120}

# Prints a line every GRUG_SMOKE_HEARTBEAT seconds with the elapsed time and the log's size, so a
# launch that stalls is attributable to the phase its log reached from the job log alone.
heartbeat_every=${GRUG_SMOKE_HEARTBEAT:-30}
next_heartbeat=$((SECONDS + heartbeat_every))
heartbeat() {
  if [ "$SECONDS" -lt "$next_heartbeat" ]; then return; fi
  next_heartbeat=$((SECONDS + heartbeat_every))
  local state=running
  kill -0 "$GAME_PID" 2>/dev/null || state=exited
  echo "==> ${RECIPE}: ${SECONDS}s, game ${state}, log $(stat -c %s "$LOG") bytes, last line: $(log_lines | tail -n 1 | head -c 120)"
}

# The files a game that stops with grug's error can say so in. Its own logs count as well as the
# launcher's capture of its output: on 2026-11-15 a NeoForge 21.1 client wrote the error to
# logs/latest.log and its crash report and then stopped writing to the launcher's pipe, so the
# capture never held it (#1335).
grug_error_files() {
  echo "$LOG"
  local f
  for f in "${GAME_DIR}/logs/latest.log" "${GAME_DIR}"/crash-reports/*; do
    if [ -f "$f" ]; then echo "$f"; fi
  done
}
grug_error_line() {
  local f line
  while IFS= read -r f; do
    line=$(grep -a -m1 -o -e "${GRUG_ERROR}.*" "$f" 2>/dev/null | head -c 300 || true)
    if [ -n "$line" ]; then echo "$line"; return 0; fi
  done < <(grug_error_files)
  return 1
}

# Waits until the log has been quiet for $1 seconds, failing on a problem, and, for an inert game, if
# the game exits. A cold cache downloads the game, its libraries and its assets first.
settle() {
  local quiet_since=$SECONDS size=-1 current settle_deadline=$((SECONDS + 180))
  while [ $((SECONDS - quiet_since)) -lt "$1" ]; do
    current=$(stat -c %s "$LOG")
    if [ "$current" != "$size" ]; then size=$current quiet_since=$SECONDS; fi
    if [ -n "$(problems)" ]; then fail "$(problems)"; fi
    if ! kill -0 "$GAME_PID" 2>/dev/null; then
      if [ "$EXPECT" = inert ]; then
        take_launch_status
        fail "the game exited after loading ended (status ${launch_status})"
      fi
      return
    fi
    if [ "$SECONDS" -ge "$settle_deadline" ]; then fail "the log never went quiet"; fi
    heartbeat
    sleep 1
  done
}

if [ "$EXPECT" = error ]; then
  while true; do
    # Sampled before the log is read, so a game that printed the error and exited is not missed.
    alive=true
    kill -0 "$GAME_PID" 2>/dev/null || alive=false
    error_line=$(grug_error_line) && break
    if [ -n "$(problems)" ]; then fail "$(problems)"; fi
    if [ "$alive" = false ]; then
      process_stopped "the game exited without grug's error"
      continue
    fi
    if install_budget_exceeded; then continue; fi
    if [ "$SECONDS" -ge "$deadline" ]; then deadline_fail "grug's error did not appear"; fi
    heartbeat
    sleep 2
  done
  echo "==> ${RECIPE}: stopped with grug's error: ${error_line}"
  # Gives the loader time to put its error screen or window up before the capture.
  settle 5
  import -window root "${WORK}/title.png"
  echo "==> ${RECIPE}: see ${WORK}/title.png"
  exit 0
fi

while true; do
  alive=true
  kill -0 "$GAME_PID" 2>/dev/null || alive=false
  grep -E -q -e "$READY" "$LOG" && break
  if [ -n "$(problems)" ]; then fail "$(problems)"; fi
  if [ "$alive" = false ]; then
    process_stopped "the game exited before loading ended"
    continue
  fi
  if install_budget_exceeded; then continue; fi
  if [ "$SECONDS" -ge "$deadline" ]; then deadline_fail "loading did not end"; fi
  heartbeat
  sleep 2
done
echo "==> ${RECIPE}: loading ended ($(grep -E -m1 -o -e "$READY" "$LOG"))"

# Waits for the game to settle on its first screen. A loader that rejects the jar does so around this
# point, with an error screen, a crash report or a warning.
settle 15

import -window root "${WORK}/title.png"
echo "==> ${RECIPE}: reached its first screen with grug inactive; see ${WORK}/title.png"
