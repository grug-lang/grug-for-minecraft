package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugPlayerFloor;
import net.grug.minecraft.core.GrugRunOrigin;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugServerJoin;
import net.grug.minecraft.core.GrugServerRunArms;
import net.grug.minecraft.core.GrugServerTick;
import net.grug.minecraft.core.GrugStarterPlacement;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1710.control.GrugControl1710;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;

import java.util.List;
import java.util.concurrent.locks.LockSupport;

/**
 * Drives the test runner on a 1.7.10 dedicated server, one tick at a time (#2438).
 *
 * <p>FML 1.7.10 posts {@link TickEvent.ServerTickEvent} on its event bus, which {@code
 * FMLCommonHandler.onPostServerTick} fires at the end of every server tick, after the worlds have
 * ticked. The run starts once the joined client has started it (#1040) and its player stands on the
 * floor at the test save's start, and a join deadline keeps a client that never connects from
 * hanging it. When the run ends, passed or failed, the server shuts down, and the script watching
 * the log judges the verdict from the lines the runner printed.
 *
 * <p>The shutdown cannot be a {@code System.exit}: 1.7.10's {@code FMLSecurityManager} traps an
 * exit from mod code and the event bus swallows the resulting exception, so the server would keep
 * ticking. Ending the server's own loop is what stops the process here, the same way FML stops a
 * server that was told to restart.
 *
 * <p>Only a CI run installs the handler: {@code GrugModLoader} registers it only when {@code
 * GRUG_CI} is set, so a player's server never starts anything by itself. A client's integrated
 * server posts the same tick event, and the run ignores it there because the client has its own
 * path.
 */
public final class GrugServerRun1710 {

    private static GrugTestRunner runner;

    private static long waitStartMillis;

    private static long lastReportMillis;

    private static final GrugStarterPlacement STARTER_PLACEMENT = new GrugStarterPlacement();

    private static final GrugPlayerFloor.HoldLog HOLD_LOG = new GrugPlayerFloor.HoldLog();

    /** Set once the run has printed its verdict, so the ticks before the halt stay quiet. */
    private static boolean finished;

    /** One tick of the game's own 20 a second. */
    private static final long TICK_NANOS = 50_000_000L;

    private static long lastTickNanos = System.nanoTime();

    private GrugServerRun1710() {}

    /** Registers the tick with FML, from the layer's start. */
    public static void install() {
        GrugControl1710.install();
        cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new GrugServerRun1710());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        // FML posts every tick twice, and the world has already moved by the end one. The event
        // also fires on a client's integrated server, where the client's own path runs the tests,
        // so only a dedicated server drives this run. Both sides of that rule are core's tested
        // GrugServerTick.servesRun.
        if (!GrugServerTick.servesRun(
                event.phase == TickEvent.Phase.END, adapter.getSide().isDedicatedServer())) {
            return;
        }
        GrugControl1710.runTasks();
        // A redraw goes out after the tick's own block changes, which the server has sent by now:
        // a client drops one for a block it has not seen change yet (#1211).
        GrugSavedDataSync.flush();
        for (Object player :
                net.minecraft.server.MinecraftServer.getServer()
                        .getConfigurationManager()
                        .playerEntityList) {
            GrugBagSync1710.tick((net.minecraft.entity.player.EntityPlayerMP) player);
        }
        if (finished) {
            return;
        }
        paceTick();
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
                        GrugServerRun1710::readyToStart,
                        () -> {
                            GrugTestRunner started = new GrugTestRunner();
                            System.out.println(
                                    "[GRUG CI] CI mode active & player loaded after "
                                            + (System.currentTimeMillis() - waitStartMillis)
                                            + " ms. Firing tests!");
                            return started;
                        },
                        GrugServerRun1710::tickRunner,
                        GrugServerRun1710::failThrown);
    }

    /**
     * Whether the run may start: the player who started it is on the floor in a world that has
     * arrived. Until then the player is placed at the save's start and held there, and the wait is
     * reported.
     */
    @GrugGenerated(
            "its waiting arms depend on how long the joined client takes, and its failing arm ends"
                    + " the run it is part of; the decisions are core's tested classes")
    private static boolean readyToStart() {
        long now = System.currentTimeMillis();
        if (waitStartMillis == 0) {
            waitStartMillis = now;
        }
        List<?> players = MinecraftServer.getServer().getConfigurationManager().playerEntityList;
        EntityPlayerMP waiting = (EntityPlayerMP) GrugCore.getAdapter().testPlayer();
        if (waiting != null) {
            holdPlayer(waiting);
            if (STARTER_PLACEMENT.shouldPlace(GrugControl1710.server().starter())) {
                ServerForge1710Adapter.teleport(
                        waiting,
                        Forge1710Adapter.START_X,
                        Forge1710Adapter.START_FEET_Y,
                        Forge1710Adapter.START_Z,
                        0.0F,
                        0.0F);
                System.out.println("[GRUG CI] placed the test player at the save's start");
                return false;
            }
        }
        if (GrugLinkArms.startReady(
                players.isEmpty(),
                GrugControl1710.server()::hasStarter,
                waiting,
                ready -> GrugCore.getAdapter().isWorldReady(ready))) {
            ServerForge1710Adapter.holdHeight(waiting.boundingBox.minY);
            return true;
        }
        String[] report =
                GrugServerJoin.timeoutReportIfDue(
                        waitStartMillis, now, GrugServerJoin.timeoutMillis());
        if (report != null) {
            GrugServerJoin.print(System.out, report);
            finish(false);
        } else if (GrugServerJoin.waitReportDue(!players.isEmpty(), now, lastReportMillis)) {
            lastReportMillis = now;
            EntityPlayerMP first = (EntityPlayerMP) players.get(0);
            System.out.println(
                    GrugServerJoin.waitMessage(first.posX, first.boundingBox.minY, first.posZ));
        }
        return false;
    }

    /**
     * Keeps the run's ticks no closer together than the game's own 50 ms. A forwarded call holds
     * the server thread until the client answers, and the 1.7.10 server loop then runs every tick
     * it missed back to back, which spends a test's tick budget in a fraction of a second while
     * what the test waits for, such as a changed mod file, takes real time.
     */
    @GrugGenerated("it sleeps only when the server loop is catching up after a stall")
    private static void paceTick() {
        long wait = lastTickNanos + TICK_NANOS - System.nanoTime();
        if (wait > 0) {
            LockSupport.parkNanos(wait);
        }
        lastTickNanos = System.nanoTime();
    }

    /** One tick of a run that exists, and the report and shutdown of a finished one. */
    private static void tickRunner(GrugTestRunner started) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = (EntityPlayerMP) GrugCore.getAdapter().testPlayer();
        if (player == null) {
            starterLeft(server);
            return;
        }
        // The harness turns natural spawning off through server.properties, which also makes the
        // game remove the monsters and animals a test spawns (#1040). The worlds' own natural
        // spawning was set from the properties at load and stays off.
        for (WorldServer world : server.worldServers) {
            world.difficultySetting = EnumDifficulty.NORMAL;
        }
        server.setCanSpawnAnimals(true);
        holdPlayer(player);
        // What the joined client sent during the last tick's calls, such as a forwarded click's
        // packet (#1094), before the test looks at its outcome.
        GrugControl1710.server().applyClientWork();
        started.tick(player);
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

    /** Fails the run because the player who started it left, which only a failing run reaches. */
    @GrugGenerated("it ends the run it is part of; the text is core's tested GrugServerJoin")
    private static void starterLeft(MinecraftServer server) {
        GrugServerJoin.print(
                System.out,
                GrugServerJoin.starterLeftReport(
                        server.getConfigurationManager().playerEntityList.size()));
        finish(false);
    }

    /**
     * Puts the player back on the floor the server's own world has under them: a client that fell
     * into the ground while its chunks arrived never reports support again (#1095).
     */
    @GrugGenerated("it moves a player only when the joined client has fallen into the ground")
    private static void holdPlayer(EntityPlayerMP player) {
        double feet = player.boundingBox.minY;
        double floor =
                GrugPlayerFloor.floorTop(
                        ServerForge1710Adapter.solidBlocks(player.worldObj),
                        player.posX,
                        feet,
                        player.posZ);
        if (GrugPlayerFloor.below(feet, floor)) {
            ServerForge1710Adapter.teleport(
                    player,
                    player.posX,
                    floor,
                    player.posZ,
                    player.rotationYaw,
                    player.rotationPitch);
            HOLD_LOG.record(System.out, floor, feet, System.currentTimeMillis());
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
        GrugControl1710.server().endRun();
        HOLD_LOG.printSummary(System.out);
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
            "a test changes a mod file through set_mod_file_state, which the joined client writes"
                    + " in its own directory, so no test makes the server's poll report a change;"
                    + " the note itself is GrugModsWatcher's, covered on the client legs")
    private static void noteServerReload(String[] updatedResources) {
        if (updatedResources.length > 0) {
            GrugModsWatcher.noteLoaderReloadFinished(GrugModsWatcher.takePendingReloadPaths());
        }
    }
}
