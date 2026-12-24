package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugRunOrigin;
import net.grug.minecraft.core.GrugServerRunArms;
import net.grug.minecraft.core.GrugServerTick;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Drives the test runner on a 1.12.2 dedicated server, one tick at a time (#3168), the way {@code
 * GrugServerRun1710} does.
 *
 * <p>The run starts on the first tick whose world is ready and needs no client, so the room is
 * built around the adapter's fixed start. When the run ends, passed or failed, the server's own
 * loop is ended, and the script watching the log judges the verdict from the lines the runner
 * printed. Only a CI run of a dedicated server installs the handler.
 */
public final class GrugServerRun1122 {

    private static GrugTestRunner runner;

    /** Set once the run has printed its verdict, so the ticks before the halt stay quiet. */
    private static boolean finished;

    private GrugServerRun1122() {}

    /** Registers the tick with Forge, from the layer's start. */
    public static void install() {
        MinecraftForge.EVENT_BUS.register(new GrugServerRun1122());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            net.grug.minecraft.grug.GrugServerRoots.tick(
                    net.minecraftforge.fml.common.FMLCommonHandler.instance()
                            .getMinecraftServerInstance());
        }
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        // FML posts every tick twice, and the world has already moved by the end one. Both sides of
        // that rule are core's tested GrugServerTick.servesRun.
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
                        GrugServerRun1122::tickRunner,
                        GrugServerRun1122::failThrown);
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
        FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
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
