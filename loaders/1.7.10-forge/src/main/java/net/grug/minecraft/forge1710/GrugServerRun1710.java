package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugRunOrigin;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.minecraft.server.MinecraftServer;

/**
 * Drives the test runner on a 1.7.10 dedicated server, one tick at a time (#2438).
 *
 * <p>FML 1.7.10 posts {@link TickEvent.ServerTickEvent} on its event bus, which {@code
 * FMLCommonHandler.onPostServerTick} fires at the end of every server tick, after the worlds have
 * ticked. The run starts on the first tick whose world is ready and needs no client: this slice
 * runs the suite server-side only, so there is no player to wait for and the room is built around
 * the adapter's fixed start. When the run ends, passed or failed, the server shuts down, and the
 * script watching the log judges the verdict from the lines the runner printed.
 *
 * <p>The shutdown cannot be a {@code System.exit}: 1.7.10's {@code FMLSecurityManager} traps an
 * exit from mod code and the event bus swallows the resulting exception, so the server would keep
 * ticking. Ending the server's own loop is what stops the process here, the same way FML stops a
 * server that was told to restart.
 *
 * <p>Only a CI run starts anything: a player's server has no {@code GRUG_CI}, and the handler then
 * does nothing at all. A client's integrated server is left alone too, because the adapter behind
 * this run is the dedicated one and the client's own path lands with its own wiring.
 */
public final class GrugServerRun1710 {

    private static GrugTestRunner runner;

    private GrugServerRun1710() {}

    /** Registers the tick with FML, from the layer's start. */
    public static void install() {
        cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new GrugServerRun1710());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!"true".equals(System.getenv("GRUG_CI"))) {
            return;
        }
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        if (!adapter.getSide().isDedicatedServer()) {
            return;
        }
        // The runner is built from the watcher's file map, which is empty until the engine is
        // asked what it has loaded: on a client that poll happens every tick, and a server has no
        // such hook, so this run asks itself. The first poll reports every compiled file, so the
        // map is whole before the runner is built; later polls are what a test's hot reload needs.
        String[] updatedResources =
                GrugModsWatcher.update(message -> System.out.println("[GRUG CI] " + message));
        if (updatedResources.length > 0) {
            // A server has no resources to reload, so a changed resource counts as reloaded at
            // once, which is what lets a test wait for its own change to be noticed.
            GrugModsWatcher.noteLoaderReloadFinished(GrugModsWatcher.takePendingReloadPaths());
        }
        if (runner != null && runner.isFinished()) {
            return;
        }
        if (runner == null) {
            // The world arrives a few ticks after FML constructs the layer. Starting before its
            // chunks are there would build the room in placeholder chunks, and the save's own
            // terrain is what the readiness probe reads.
            if (!adapter.isWorldReady(null)) {
                return;
            }
            runner = new GrugTestRunner();
            System.out.println(
                    "[GRUG CI] CI mode active, running the tests on the dedicated server.");
        }
        runner.tick(null);
        // Says where the run built its rooms, once per JVM, as every loader's server run does.
        GrugRunOrigin.reportOnce(adapter.getTestOrigin());
        // The room build and the test's first call land on different server ticks, so this tick
        // ends here rather than running the first call in the same tick as the build.
        if (runner.roomBuiltThisTick()) {
            return;
        }
        if (runner.isFinished()) {
            System.out.println(
                    "[GRUG CI] The server run finished: "
                            + (runner.isPassed() ? "passed" : "failed")
                            + ".");
            System.out.flush();
            // Ends the server's own loop; the process then leaves through its normal shutdown.
            MinecraftServer.getServer().initiateShutdown();
        }
    }
}
