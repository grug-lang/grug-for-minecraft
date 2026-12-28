package net.grug.minecraft.ornithe.server;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugPlayerFloor;
import net.grug.minecraft.core.GrugRunOrigin;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSendBuffer;
import net.grug.minecraft.core.GrugServerJoin;
import net.grug.minecraft.core.GrugStarterPlacement;
import net.grug.minecraft.core.GrugTeleportTag;
import net.grug.minecraft.core.GrugTestPlayerDimension;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.grug.minecraft.ornithe.GrugSendQueue;
import net.grug.minecraft.ornithe.ServerOrnitheAdapter;
import net.grug.minecraft.ornithe.control.GrugControlBeta;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.BlockUpdatePacket;
import net.minecraft.network.packet.InventoryMenuSlotContentPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.world.World;

import java.util.List;
import java.util.function.IntSupplier;

/**
 * Drives the test runner on a b1.7.3 dedicated server, from the end of the server's own tick. The
 * client drives it from its tick in {@code GrugClientHooks}, and a dedicated server has no client,
 * so without this nothing there starts a suite. See #163 and #167.
 *
 * <p>OSL hands the server's lifecycle over ({@code MinecraftServerEvents.TICK_END}), so there is no
 * mixin of grug's own. The run starts once a player has joined and landed, and the deadline keeps a
 * client that never connects from hanging it. When the run ends, passed or failed, the process
 * exits, which is what ends the scripts watching it.
 */
public final class GrugServerRun {
    /** How long to wait for a client to join before failing the run. */
    static final long PLAYER_JOIN_TIMEOUT_MILLIS = GrugServerJoin.timeoutMillis();

    private static GrugTestRunner runner = null;
    private static long waitStartMillis = 0;
    private static long lastReportMillis = 0;
    private static boolean done = false;
    private static boolean advancing = false;

    /**
     * Where the test save's own player stands, as feet: the position a client-only run's room is
     * built around, because its player starts from the save. A joined player starts from the
     * world's random spawn instead, and the renderer's single precision arithmetic rounds a wall
     * texel edge differently at another absolute position, so a joined capture differed from the
     * golden by a column of pixels. The server therefore places the joined player here before the
     * run starts (#1213).
     */
    private static final double START_X = -18.5;

    private static final double START_FEET_Y = 70.0;
    private static final double START_Z = -63.5;

    /** The player as the snap found them, so the end of the test can put them back (#1161). */
    private static final GrugTestPlayerSnap.ServerSave SNAP =
            new GrugTestPlayerSnap.ServerSave(START_X, START_Z);

    /** Remembers the starter placed at the start above, so each new starter is placed once. */
    private static final GrugStarterPlacement STARTER_PLACEMENT = new GrugStarterPlacement();

    private static int gameSpeed = 1;

    /**
     * The pace this harness runs the world at: it stops producing world ticks while the joined
     * client's connection holds more than core's low-water mark (#1802).
     */
    private static final GrugSendBuffer SEND_BUFFER = new GrugSendBuffer(System::getenv);

    /** What the joined client's connection still holds unwritten, which the pace is decided on. */
    private static final IntSupplier QUEUED_BYTES =
            () -> GrugSendQueue.queued((Connection) GrugControlBeta.server().starter());

    /** How many times the hold put the player back on the floor, and when it last said so. */
    private static final GrugPlayerFloor.HoldLog HOLD_LOG = new GrugPlayerFloor.HoldLog();

    private GrugServerRun() {}

    /**
     * Sends the block changes the chunk maps have queued, which the server only does at the end of
     * its own tick: a frozen tick never reaches it (#1040).
     */
    public static void flushBlockChanges() {
        GrugLinkArms.deliver(
                net.ornithemc.osl.lifecycle.api.server.MinecraftServerInstance.get(),
                server -> server.playerManager.tick());
    }

    /**
     * Sends {@code packet} to the players in {@code world}, and to no one else: the packet carries
     * a position, and a client in another dimension applies it to whatever block sits at those
     * coordinates in its own world.
     */
    public static void sendToWorld(World world, Packet packet) {
        GrugLinkArms.deliver(
                net.ornithemc.osl.lifecycle.api.server.MinecraftServerInstance.get(),
                server ->
                        GrugLinkArms.deliver(
                                server.playerManager,
                                players -> players.sendPacket(packet, world.dimension.id)));
    }

    /** The dedicated server's only world, or null before the server exists. */
    public static World world() {
        return GrugLinkArms.mapOrNull(
                net.ornithemc.osl.lifecycle.api.server.MinecraftServerInstance.get(),
                server -> server.getWorld(0));
    }

    /** The joined players, or an empty list before the server exists. */
    public static List<?> players() {
        // The empty-before-the-server arm is the core helper's, covered by its unit test: a game
        // run always has the server by the time a saved number changes.
        return GrugLinkArms.membersOrNone(
                net.ornithemc.osl.lifecycle.api.server.MinecraftServerInstance.get(),
                server -> server.playerManager.players);
    }

    /** Sends {@code packet} to one player, the one a server-opened GUI belongs to (#1098). */
    public static void sendToPlayer(PlayerEntity player, Packet packet) {
        GrugLinkArms.applyTo(
                player,
                ServerPlayerEntity.class,
                joined -> joined.networkHandler.sendPacket(packet));
    }

    /**
     * Installs {@code menu} as the open menu of {@code player}, which sends the menu's slot
     * contents after the packet that opened it (#1098). The game's own listener is the player, and
     * it is added only after the screen packet so the client has a menu for those slots to land in.
     */
    public static void listenToMenu(PlayerEntity player, InventoryMenu menu) {
        GrugLinkArms.applyTo(player, ServerPlayerEntity.class, menu::addListener);
    }

    /**
     * Closes the menu this server has open for {@code player}, as the game's own close does, so
     * both sides are back on the player's own inventory, window 0 (#1094). A player already on
     * their own inventory has nothing to close.
     */
    public static void closeOpenMenu(PlayerEntity player) {
        GrugLinkArms.applyTo(player, ServerPlayerEntity.class, GrugServerRun::closeMenuIfOther);
    }

    private static void closeMenuIfOther(ServerPlayerEntity player) {
        GrugLinkArms.runIf(
                GrugLinkArms.otherMenuOpen(player.menu, player.playerMenu), player::closeMenu);
    }

    /**
     * Tells {@code player}'s client what this server's cursor holds (#1098). The cursor is not a
     * slot a menu's own update sends, so the game syncs it as window -1 slot -1, which is what a
     * click that changes it does.
     */
    public static void sendCursor(PlayerEntity player) {
        GrugLinkArms.applyTo(
                player,
                ServerPlayerEntity.class,
                serverPlayer ->
                        serverPlayer.networkHandler.sendPacket(
                                new InventoryMenuSlotContentPacket(
                                        -1, -1, player.inventory.getCursorItem())));
    }

    /**
     * The ticks the world takes for each of the runner's, which is how the server runs a test at
     * the loader's maximum game speed (#677): the server's own loop gives one, and this runs the
     * rest before the runner's tick.
     */
    public static void setGameSpeed(int speed) {
        gameSpeed = speed;
    }

    /** Called at the end of every tick of the server. */
    public static void onServerTick(MinecraftServer server) {
        // A test's own tick may run the world again through #advance; the flush belongs after the
        // burst, not inside it (#1191).
        GrugLinkArms.runUnless(advancing, () -> tickOutsideAdvance(server));
    }

    private static void tickOutsideAdvance(MinecraftServer server) {
        // #1802: when the joined client is behind, this step is not run at all, so neither the
        // runner nor the flush queue anything and the game's own loop comes around again, which
        // lets the connection's write thread drain the backlog.
        SEND_BUFFER.advance(
                QUEUED_BYTES,
                1,
                () -> {
                    GrugLinkArms.runIfCi(
                            System::getenv,
                            () -> GrugLinkArms.runUnless(done, () -> tickOrFail(server)));
                    // Every tick, in a CI run or not: the server installs the deferring transport
                    // whenever it starts, so a server outside CI would otherwise hold every change
                    // it ever made (#1191). The flush covers every world the server runs, after the
                    // tick's own block changes. A redraw this flush sends goes after those block
                    // changes, because the client drops a redraw for a position whose block it has
                    // not seen change yet (#1211).
                    if (GrugSavedDataSync.hasHeldRedraws()) {
                        flushBlockChanges();
                    }
                    GrugSavedDataSync.flush();
                });
    }

    /** Runs one tick of the run, and ends the process with a failure when it throws. */
    @GrugGenerated(
            "its catch arm ends the server process through stop, with the run failed: a test that"
                    + " reached it would end the very run it is part of")
    private static void tickOrFail(MinecraftServer server) {
        try {
            tick(server);
        } catch (Throwable thrown) {
            // The server loop would end the process without a word, which reads as a hang to
            // whoever watches the log, so say what stopped the run.
            System.out.println("[GRUG CI] FAIL the server run threw " + thrown);
            thrown.printStackTrace(System.out);
            stop(1);
        }
    }

    /**
     * Runs the world's own tick {@code ticks} times from inside a test's tick, which is what {@code
     * TestTickContext.tick_level} asks for (#780), in the order the server's own tick runs a world.
     * Answers how many ticks ran.
     */
    public static int advance(World target, int ticks) {
        advancing = true;
        try {
            // #1802: a batch of world ticks queues packets for the joined client faster than it
            // applies them, and the game closes the player once its connection holds 1 MiB, so the
            // batch stops at the tick the client falls behind on and answers what it ran.
            return SEND_BUFFER.advance(
                    QUEUED_BYTES,
                    ticks,
                    () -> {
                        target.tick();
                        while (target.doLightUpdates()) {}
                        target.tickEntities();
                    });
        } finally {
            advancing = false;
        }
    }

    /**
     * Looks for changed mod files, which a client does every tick and a server has no hook for.
     * Without it a hot reload a test asks for never happens. A server has no resources to reload,
     * so a changed resource counts as reloaded at once.
     */
    private static void pollModFiles() {
        String[] changed =
                GrugModsWatcher.update(message -> System.out.println("[GRUG CI] " + message));
        if (changed.length > 0) {
            GrugModsWatcher.noteLoaderReloadFinished(GrugModsWatcher.takePendingReloadPaths());
        }
    }

    private static void tick(MinecraftServer server) {
        // Deliberately an untyped list: see ServerOrnitheAdapter.testPlayer.
        List<?> players = server.playerManager.players;
        pollModFiles();

        if (runner == null) {
            if (waitStartMillis == 0) {
                waitStartMillis = System.currentTimeMillis();
            }
            PlayerEntity waiting = (PlayerEntity) GrugCore.getAdapter().testPlayer();
            if (waiting != null) {
                holdPlayer(waiting);
            }
            if (waiting instanceof ServerPlayerEntity
                    && STARTER_PLACEMENT.shouldPlace(GrugControlBeta.server().starter())) {
                ServerPlayerEntity placed = (ServerPlayerEntity) waiting;
                placed.networkHandler.teleport(START_X, START_FEET_Y, START_Z, 0.0F, 0.0F);
                placed.velocityY = 0.0;
                System.out.println(
                        "[GRUG CI] placed the test player at the save's start "
                                + START_X
                                + ", "
                                + START_FEET_Y
                                + ", "
                                + START_Z);
                return;
            }
            // The run starts when a player has started it (#1040): the joined client sends its
            // start once it is in the world.
            if (GrugLinkArms.startReady(
                    players.isEmpty(),
                    GrugControlBeta.server()::hasStarter,
                    waiting,
                    ready -> GrugCore.getAdapter().isWorldReady(ready))) {
                System.out.println(
                        "[GRUG CI] CI mode active & player loaded after "
                                + (System.currentTimeMillis() - waitStartMillis)
                                + " ms. Firing tests!");
                SNAP.holdHeight(waiting.shape.minY);
                runner = new GrugTestRunner();
            } else {
                failJoinTimeoutIfDue();
                reportWaiting(players);
                return;
            }
        }

        GrugLinkArms.choose(
                GrugLinkArms.starterLeft(players, GrugControlBeta.starterPlayer()),
                GrugServerRun::failPlayerLeft,
                () -> runTicks(server));
    }

    /** Ticks the runner once per world tick, at the game's speed, while the starter is here. */
    private static void runTicks(MinecraftServer server) {

        // The runner ticks once per world tick, as the client's does at speed: a server tick has
        // run the world once already, and each extra tick of a faster game is a world tick followed
        // by a runner tick. Running the extra world ticks first and the runner once let an item a
        // test dropped fall out of the area its check looks in between two runner ticks (#163).
        // The server's setup sets the difficulty from "spawn-monsters", which the harness turns off
        // so that nothing spawns around the test player, and difficulty 0 makes the game remove
        // every monster a test spawns in its first tick. Tests run at the difficulty the client's
        // own options default to, normal, and spawn-monsters still decides the spawning (#1040).
        server.getWorld(0).difficulty = 2;
        // The same setup reads "spawn-animals", also turned off by the harness, and the world's
        // entity update then marks every animal dead on its first update, which killed the pigs
        // the mob cap overlay test spawns. The worlds' natural-spawn flags were set from the
        // properties at load and are not read from here, so raising the server's flag keeps
        // natural spawns off and lets a spawned animal live (#1040).
        server.spawnAnimals = true;
        for (int step = 0; step < gameSpeed; step++) {
            if (step > 0) {
                advance(server.getWorld(0), 1);
            }
            PlayerEntity player = (PlayerEntity) GrugCore.getAdapter().testPlayer();
            GrugLinkArms.applyTo(player, PlayerEntity.class, GrugServerRun::holdPlayer);
            // Applies what the joined client sent during the previous tick's calls, which here is a
            // forwarded click's packet (#1094). The game's own tick reads the connection too, but
            // only after this whole game-speed loop, and a test asserts on the tick after its
            // click.
            GrugControlBeta.server().applyClientWork();
            runner.tick(player);
            GrugRunOrigin.reportOnce(GrugCore.getAdapter().getTestOrigin());
            if (runner.roomBuiltThisTick()) return;
            finishIfDone();
        }
    }

    /** Ends the process once the runner has finished, with a status that says whether it passed. */
    @GrugGenerated(
            "it ends the server process after the last coverage segment is written, so nothing in"
                    + " it can be counted")
    private static void finishIfDone() {
        if (runner.isFinished()) {
            stop(runner.isPassed() ? 0 : 1);
        }
    }

    /**
     * Snaps the server's copy of the test player to the centre of the block they stand in on x and
     * z, with yaw and pitch at 0, before the runner builds the room (#1161).
     *
     * <p>A client-only run's player is snapped by the adapter, so its room, origin and fixtures sit
     * on the block grid with a level view; a dedicated server skipped that and built from wherever
     * the joined client stood. The feet are the bottom of the box, as {@link #holdPlayer} reads
     * them, and the height is left to that hold; the player is not moved again after the build. The
     * teleport is the same server move the floor hold uses, so it carries the joined client's
     * camera and view with the player. The player as they were is saved first, so {@link
     * #restoreTestPlayer} can put them back.
     */
    public static void snapToBlockCentre(PlayerEntity player) {
        GrugLinkArms.applyTo(player, ServerPlayerEntity.class, GrugServerRun::snapPlayer);
    }

    private static void snapPlayer(ServerPlayerEntity serverPlayer) {
        SNAP.save(
                serverPlayer,
                serverPlayer.x,
                serverPlayer.shape.minY,
                serverPlayer.z,
                serverPlayer.yaw,
                serverPlayer.pitch,
                GrugLevelKey.ofNumber(serverPlayer.dimension));
        serverPlayer.networkHandler.teleport(
                GrugTeleportTag.x(SNAP.snappedX()),
                SNAP.snappedY(),
                SNAP.snappedZ(),
                SNAP.snappedYaw(),
                SNAP.snappedPitch());
    }

    /**
     * Puts the server's copy of the test player back where {@link #snapToBlockCentre} found them,
     * with the view they had, so a test that moved the player leaves nothing behind for the next
     * one to inherit. The runner calls this when every test ends, whether it passed, failed or
     * aborted.
     *
     * <p>A test that ended in another dimension is travelled back through {@link
     * net.grug.minecraft.core.ModLoaderAdapter#setDimensionForTest} before the position is put
     * back, with the wait that path makes for the joined client, so the next test's room is built
     * in the level this one started in (#2302). The teleport sends the packet, so the joined
     * client's camera and view go back with the player. A player this server does not own, or a
     * snap that did not run, restores nothing.
     *
     * <p>Answers whether the restore's own travel took: false is a travel that failed, already
     * reported by {@link GrugTestPlayerDimension#travelBack}, and the runner must not wait for a
     * destination that never arrived (#2302).
     */
    public static boolean restoreTestPlayer(PlayerEntity player) {
        boolean[] restored = {false};
        GrugLinkArms.runIf(
                SNAP.claimRestore(player),
                () ->
                        GrugLinkArms.applyTo(
                                player,
                                ServerPlayerEntity.class,
                                found -> restored[0] = restorePlayer(found)));
        return restored[0];
    }

    private static boolean restorePlayer(ServerPlayerEntity serverPlayer) {
        boolean travelled =
                GrugTestPlayerDimension.travelBack(GrugCore.getAdapter(), SNAP.savedDimension());
        serverPlayer.networkHandler.teleport(
                GrugTeleportTag.x(SNAP.savedX()),
                SNAP.savedY(),
                SNAP.savedZ(),
                SNAP.savedYaw(),
                SNAP.savedPitch());
        SNAP.clear();
        return travelled;
    }

    /**
     * Sends the joined client the block {@code player} stands on and then their position (#3260).
     * The chunk maps' queued changes go out as delayed data, which the connection writes after its
     * ordinary queue, so a teleport overtakes the floor the room just put under the player. This
     * one block is not delayed, which keeps it ahead of the teleport that follows it.
     */
    public static void sendFloor(PlayerEntity player) {
        GrugLinkArms.applyTo(player, ServerPlayerEntity.class, GrugServerRun::sendFloorTo);
    }

    private static void sendFloorTo(ServerPlayerEntity player) {
        flushBlockChanges();
        double feet = player.shape.minY;
        BlockUpdatePacket floor =
                new BlockUpdatePacket(
                        (int) Math.floor(player.x),
                        (int) Math.floor(feet) - 1,
                        (int) Math.floor(player.z),
                        player.world);
        floor.shouldDelay = false;
        player.networkHandler.sendPacket(floor);
        player.networkHandler.teleport(player.x, feet, player.z, player.yaw, player.pitch);
        player.velocityY = 0.0;
    }

    /**
     * Moves the server's copy of the test player to the feet position, keeping their view, through
     * the teleport the floor hold uses so the joined client's camera follows (#1040).
     */
    public static void moveToFeet(PlayerEntity player, double x, double feetY, double z) {
        GrugLinkArms.applyTo(
                player,
                ServerPlayerEntity.class,
                serverPlayer -> {
                    serverPlayer.networkHandler.teleport(
                            GrugTeleportTag.x(x), feetY, z, serverPlayer.yaw, serverPlayer.pitch);
                    serverPlayer.velocityY = 0.0;
                });
    }

    /**
     * Puts the player back on the ground the server's own world has under them.
     *
     * <p>A client that fell through the terrain while its chunks were arriving reports a position a
     * fraction of a block inside the ground, and the server accepts it because the box its
     * collision check tests is contracted by 0.0625. The client's own collision then never reports
     * support, so the wait for {@code onGround} never ends (#1095). The ground is in the server's
     * world, so the server teleports the player to the top of the collision column under them
     * whenever they are below it, and zeroes {@code velocityY} so the fall does not continue. The
     * top is the block's collision shape, not its full cube, so a player on a slab is put on the
     * slab's top at 70.5 rather than half a block above it (#1102). Once the feet are exactly on
     * the floor the client lands on it and reports support again.
     *
     * <p>The same hold runs during the run, so a player who ends a tick below the room's floor is
     * put back on it before the runner ticks. It does nothing while a rebuild has cleared the floor
     * and the player is falling, because there is no floor to put them on yet. No host function
     * moves the player down, so holding the feet at the floor cannot hide a test's own movement.
     */
    private static void holdPlayer(PlayerEntity player) {
        // The world the player is in, not the overworld: a test that travelled to the nether has
        // that dimension's floor under it, and reading the overworld's at the same x and z lifted
        // the player from 68.5 to 85, into mid-air in the nether (#2158).
        GrugLinkArms.deliver(player.world, world -> holdIn(player, world));
    }

    private static void holdIn(PlayerEntity player, World world) {
        GrugPlayerFloor.BlockSource blocks = ServerOrnitheAdapter.solidBlocks(world);
        double feet = player.shape.minY;
        double floor = GrugPlayerFloor.floorTop(blocks, player.x, feet, player.z);
        GrugLinkArms.runIfWith(
                GrugPlayerFloor.below(feet, floor),
                player,
                feet,
                floor,
                GrugServerRun::holdOnFloor);
    }

    /**
     * The arm of the floor hold that puts the player back. The decision to enter it is core's
     * {@link GrugPlayerFloor#below}, and the count, the throttle and the text of its report are
     * core's {@link GrugPlayerFloor.HoldLog}, which core's unit tests cover.
     */
    @GrugGenerated(
            "it runs only when the joined client has fallen into the ground, which the client's own"
                    + " collision prevents and a test cannot make it do; the teleport and the call"
                    + " of core's tested log are all that is in it (#1136)")
    private static void holdOnFloor(PlayerEntity player, double feet, double floor) {
        ServerPlayerEntity serverPlayer = (ServerPlayerEntity) player;
        serverPlayer.networkHandler.teleport(
                serverPlayer.x, floor, serverPlayer.z, serverPlayer.yaw, serverPlayer.pitch);
        serverPlayer.velocityY = 0.0;
        HOLD_LOG.record(System.out, floor, feet, System.currentTimeMillis());
    }

    /**
     * Fails the run when no player joined in time, which only a failing run reaches. Every waiting
     * tick calls it and core's {@link GrugServerJoin#timeoutReportIfDue} answers whether it is due.
     */
    @GrugGenerated(
            "its failing arm ends the server process through stop, with the run failed: a test that"
                    + " reached it would end the very run it is part of; the decision and the text"
                    + " are core's tested GrugServerJoin.timeoutReportIfDue")
    private static void failJoinTimeoutIfDue() {
        String[] report =
                GrugServerJoin.timeoutReportIfDue(
                        waitStartMillis, System.currentTimeMillis(), PLAYER_JOIN_TIMEOUT_MILLIS);
        if (report == null) {
            return;
        }
        GrugServerJoin.print(System.out, report);
        stop(1);
    }

    /**
     * Says now and then that the run still waits for the world around a joined player. Core's
     * {@link GrugServerJoin#waitReportDue} decides and words it; the read of the player's position
     * is the game's.
     */
    @GrugGenerated(
            "the report is due only after a joined player has waited five seconds for the world,"
                    + " which depends on how long the client takes to load; the decision and the"
                    + " text are core's tested GrugServerJoin.waitReportDue and waitMessage")
    private static void reportWaiting(List<?> players) {
        long now = System.currentTimeMillis();
        if (!GrugServerJoin.waitReportDue(!players.isEmpty(), now, lastReportMillis)) {
            return;
        }
        lastReportMillis = now;
        PlayerEntity player = (PlayerEntity) players.get(0);
        System.out.println(GrugServerJoin.waitMessage(player.x, player.shape.minY, player.z));
    }

    /** Fails the run because the starter left it, which only a failing run reaches. */
    @GrugGenerated(
            "it disconnects the starter in core's server and ends the server process through stop,"
                    + " with the run failed: a test that reached it would end the very run it is"
                    + " part of; the text is core's tested GrugServerJoin.everyoneLeftReport")
    private static void failPlayerLeft() {
        GrugControlBeta.server().onDisconnect(GrugControlBeta.server().starter());
        GrugServerJoin.print(System.out, GrugServerJoin.everyoneLeftReport());
        stop(1);
    }

    /** Ends the server process; a non-zero status says the run did not pass. */
    @GrugGenerated(
            "it ends the server process after the last coverage segment is written, so nothing in"
                    + " it can be counted")
    private static void stop(int status) {
        done = true;
        GrugControlBeta.server().endRun();
        HOLD_LOG.printSummary(System.out);
        System.out.flush();
        System.exit(status);
    }
}
