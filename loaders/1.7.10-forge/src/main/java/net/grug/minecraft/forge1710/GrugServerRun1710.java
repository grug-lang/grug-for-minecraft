package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugRunOrigin;
import net.grug.minecraft.core.GrugServerRunArms;
import net.grug.minecraft.core.GrugServerTick;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.GrugGenerated;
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
 * <p>Only a CI run installs the handler: {@code GrugModLoader} registers it only when {@code
 * GRUG_CI} is set, so a player's server never starts anything. A client's integrated server posts
 * the same tick event, and the run ignores it there because the client has its own path.
 */
public final class GrugServerRun1710 {

    private static GrugTestRunner runner;

    /** Set once the run has printed its verdict, so the ticks before the halt stay quiet. */
    private static boolean finished;

    private GrugServerRun1710() {}

    /** Registers the tick with FML, from the layer's start. */
    public static void install() {
        cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new GrugServerRun1710());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            net.grug.minecraft.grug.GrugServerRoots.tick(
                    cpw.mods.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance());
        }
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        // FML posts every tick twice, and the world has already moved by the end one. The event
        // also fires on a client's integrated server, where the client's own path runs the tests,
        // so only a dedicated server drives this run. Both sides of that rule are core's tested
        // GrugServerTick.servesRun.
        if (!GrugServerTick.servesRun(
                event.phase == TickEvent.Phase.END, adapter.getSide().isDedicatedServer())) {
            return;
        }
        if (finished) {
            return;
        }
        // The runner is built from the watcher's file map, which is empty until the engine is
        // asked what it has loaded: on a client that poll happens every tick, and a server has no
        // such hook, so this run asks itself. The first poll reports every compiled file, so the
        // map is whole before the runner is built; later polls are what a test's hot reload needs.
        String[] updatedResources =
                GrugModsWatcher.update(message -> System.out.println("[GRUG CI] " + message));
        noteServerReload(updatedResources);
        // Core's tested step starts the run once its world is ready, ticks it, and hands what
        // either threw to failThrown. The start is guarded too: a runner built for a test name the
        // run does not hold throws as it is constructed, and FML's event bus swallows that throw
        // and keeps the server ticking, so the leg would exit with no verdict at all (#2486).
        runner =
                GrugServerRunArms.step(
                        runner,
                        () -> adapter.isWorldReady(null),
                        () -> {
                            GrugTestRunner started = new GrugTestRunner();
                            System.out.println(
                                    "[GRUG CI] CI mode active, running the tests on the"
                                            + " dedicated server.");
                            return started;
                        },
                        GrugServerRun1710::tickRunner,
                        GrugServerRun1710::failThrown);
    }

    /** One tick of a run that exists, and the report and shutdown of a finished one. */
    private static void tickRunner(GrugTestRunner started) {
        started.tick(null);
        // Says where the run built its rooms, once per JVM, as every loader's server run does.
        GrugRunOrigin.reportOnce(GrugCore.getAdapter().getTestOrigin());
        // The room build and the test's first call land on different server ticks, so this tick
        // ends here rather than running the first call in the same tick as the build.
        if (started.roomBuiltThisTick()) {
            return;
        }
        if (started.isFinished()) {
            finish(started.isPassed());
        }
    }

    /**
     * Ends a run whose start or tick threw. The event bus would swallow the throw and the leg would
     * exit without a verdict, which reads as a hang to whoever watches the log, so say what stopped
     * the run.
     */
    private static void failThrown(Throwable thrown) {
        System.out.println("[GRUG CI] FAIL the server run threw " + thrown);
        thrown.printStackTrace(System.out);
        finish(false);
    }

    /** Prints the verdict and ends the server once, so a halt's remaining ticks stay quiet. */
    private static void finish(boolean passed) {
        if (finished) {
            return;
        }
        finished = true;
        System.out.println(GrugServerRunArms.finishedLine(passed));
        System.out.flush();
        // Ends the server's own loop; the process then leaves through its normal shutdown.
        MinecraftServer.getServer().initiateShutdown();
    }

    /**
     * Marks the mod files a poll reported as changed, which on a server is immediate: it has no
     * resources to reload, so a changed file counts as reloaded at once, which is what lets a test
     * wait for its own change to be noticed.
     */
    @GrugGenerated(
            "a test changes a mod file through set_mod_file_state, which asks the joined client,"
                    + " and this leg runs with no client, so no test here can make the poll report"
                    + " a change; the note itself is GrugModsWatcher's, covered on the legs that"
                    + " join a client")
    private static void noteServerReload(String[] updatedResources) {
        if (updatedResources.length > 0) {
            GrugModsWatcher.noteLoaderReloadFinished(GrugModsWatcher.takePendingReloadPaths());
        }
    }
}
