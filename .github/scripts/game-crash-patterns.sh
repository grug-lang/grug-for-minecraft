#!/usr/bin/env bash
# The lines that say a game process crashed, and the one that says grug-rs aborted it.
#
# Sourced, never run, by run-loader.sh, run-multiplayer.sh and run-multiplayer-installed.sh: a loader
# job and a dedicated leg read the same game's output, so the shapes live in one place rather than in
# copies that can drift a shape apart. The dedicated leg's own copy was missing the crash the server
# of #3069 threw, and the leg sat out its whole readiness window on a process that was already gone
# (#3075).

# The game's own thread. Fabric Loader runs the Alpha and Beta init entrypoints, and the block
# registration they trigger, on the applet's AWT thread, so a mod that fails there leaves the game
# thread waiting rather than crashing it. A broken grug invariant (Grug.fatal) is a crash wherever it
# is thrown.
GAME_CRASH_RE='Uncaught exception in thread "Minecraft main thread"|Exception in thread "Minecraft main thread"|Game crashed! Crash report saved to|Could not execute entrypoint stage|Broken grug invariant'

# A dedicated server answers on its own thread, and a server that cannot start at all reports the
# failure under main, under the launcher's own `[SEVERE] Unexpected exception` line, or as a bare
# exception class name that the loader logged with no thread line at all. The 1.2.5-forge server of
# #3069 wrote `java.lang.NoSuchMethodError: Server_get_store` on two prefix-free lines, the second
# under `2026-12-08 18:27:27 [SEVERE] Unexpected exception`, and wrote no `Exception in thread
# "main"` line, so the thread shapes above missed the crash the leg sat 600 s on (#3075).
#
# Both new shapes are anchored to the start of a line. A bare class name is not enough on its own:
# a healthy 1.20.6-forge server logs `java.lang.UnsupportedOperationException: Reflective
# setAccessible(true) disabled`, a `java.lang.IllegalAccessException` and two `JsonParseException`s,
# and a healthy 1.7.10-forge server logs four `java.io.FileNotFoundException`s for its missing config
# files, so the bare shape takes only the `*Error` classes (NoSuchMethodError, NoClassDefFoundError
# and the like), which no healthy leg of the six printed, and the launcher's line takes its own
# timestamp and the launcher's spelling.
SERVER_CRASH_RE='Uncaught exception in thread "Server thread"|Exception in thread "main"|Failed to start the minecraft server|^([A-Za-z_$][A-Za-z0-9_$]*\.)+[A-Za-z0-9_$]*Error(: |$)|^([0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2} )?\[SEVERE\] Unexpected exception'

# A Rust panic in grug-rs, which aborts the process rather than failing a test. Every Rust panic
# location ends in .rs:<line>:<col>, so match that rather than the bare words. See
# report-native-abort.sh for why that is worth its own status.
NATIVE_ABORT_RE='panicked at .*\.rs:[0-9]+:[0-9]+'
