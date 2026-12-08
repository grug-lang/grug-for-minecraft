#!/usr/bin/env bash
# The lines that say a game process crashed, and the one that says grug-rs aborted it.
#
# Sourced, never run, by run-loader.sh and run-multiplayer.sh: a loader job and a dedicated leg read
# the same game's output, so the shapes live in one place rather than in two copies that can drift a
# shape apart. The dedicated leg's copy was missing the crash the server of #3069 threw, and the leg
# sat out its whole readiness window on a process that was already gone (#3075).

# The game's own thread. Fabric Loader runs the Alpha and Beta init entrypoints, and the block
# registration they trigger, on the applet's AWT thread, so a mod that fails there leaves the game
# thread waiting rather than crashing it. A broken grug invariant (Grug.fatal) is a crash wherever it
# is thrown.
GAME_CRASH_RE='Uncaught exception in thread "Minecraft main thread"|Exception in thread "Minecraft main thread"|Game crashed! Crash report saved to|Could not execute entrypoint stage|Broken grug invariant'

# A dedicated server answers on its own thread, and a server that cannot start at all reports the
# failure under main or as the launcher's own line. The 1.2.5-forge server of #3069 threw
# `java.lang.NoSuchMethodError: Server_get_store` under main while the mod loader started (#3075).
SERVER_CRASH_RE='Uncaught exception in thread "Server thread"|Exception in thread "main"|Failed to start the minecraft server'

# A Rust panic in grug-rs, which aborts the process rather than failing a test. Every Rust panic
# location ends in .rs:<line>:<col>, so match that rather than the bare words. See
# report-native-abort.sh for why that is worth its own status.
NATIVE_ABORT_RE='panicked at .*\.rs:[0-9]+:[0-9]+'