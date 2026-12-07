package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugArms;
import net.grug.minecraft.core.GrugBlockRegion;
import net.grug.minecraft.core.GrugClientLight;
import net.grug.minecraft.core.GrugClientSavedNumbers;
import net.grug.minecraft.core.GrugClientTestCalls;
import net.grug.minecraft.core.GrugControlServer;
import net.grug.minecraft.core.GrugLightSync;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugOverlayCalls;
import net.grug.minecraft.core.GrugPlayerFloor;
import net.grug.minecraft.core.GrugScreenCalls;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerDimension;
import net.grug.minecraft.core.GrugTestPlayerMove;
import net.grug.minecraft.core.GrugUseBlockFace;
import net.grug.minecraft.core.GrugWorldRevision;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugTestState;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The adapter for a 1.20.6 dedicated server, which is the same loader as {@link ForgeAdapter} in a
 * second process rather than a second mode.
 *
 * <p>It extends the client adapter rather than implementing {@link
 * net.grug.minecraft.core.ModLoaderAdapter} again, because everything that is not about which
 * process this is, is the same code: the registries have no client in them, the recipe manager has
 * no client in it, and neither has any of the inventory or entity host functions.
 *
 * <p>Only the side and the player are replaced. {@code getLevel} is not, because the client adapter
 * already prefers the running server's world when there is one, and a dedicated server has one from
 * the moment it starts. {@code getTestOrigin} is not either: it and the client adapter's {@code
 * testPlayerEye} go through {@link #testPlayer()}, so a server is measured from the player it chose
 * rather than from the null local client player. See #188.
 *
 * <p>The client-only functions are inherited too, and are not overridden here: each one refuses
 * itself through {@code ModLoaderAdapter.refuseWithoutAClient}, which is what turns a screenshot
 * test on a server into an err naming the function, rather than an exception from inside {@code
 * net.minecraft.client}. {@code useBlockForTest} is not one of them and is overridden: a click is
 * not a client-only function, so the server right-clicks in its own world, the world the test reads
 * (#1090). {@code playUiSound} is overridden as well: the sound engine belongs to the client, so a
 * server forwards the play to the player who started the run (#1032). The screen calls are
 * forwarded the same way (#1094), and so are the cursor calls, which this server answers from its
 * own menu because that is the menu a click is applied to.
 */
public class ServerForgeAdapter extends ForgeAdapter {

    /**
     * How thin the column is that asks which collision boxes cover the player's own point. It only
     * has to be non-zero so a box whose edge is exactly on the point still intersects it.
     */
    private static final double POINT_EDGE = 1e-9;

    /**
     * Whether the restore after the last test travelled, so its client still has to be waited for.
     */
    private boolean travelRestorePending;

    @Override
    public GrugSide getSide() {
        return GrugSide.DEDICATED_SERVER;
    }

    /**
     * A dedicated server holds no client copy of the world, and the read that would ask for one is
     * forwarded to the joined client, so reaching this is a defect in the caller.
     */
    @Override
    @GrugGenerated("a defect in the caller: the runner reads the client level only on a client")
    public Object clientLevel() {
        throw Grug.fatal("A dedicated server has no client level: the read is forwarded instead.");
    }

    /**
     * The save's own name, which on a dedicated server is the only side that knows it. The server
     * is current here: a dedicated server answers this while it ticks, which is when a test runs.
     */
    @Override
    public String levelName(Object levelObj) {
        return ServerLifecycleHooks.getCurrentServer().getWorldData().getLevelName();
    }

    /** A server has no frame to sample: only a client's render thread reports one. */
    @Override
    @GrugGenerated("no frame exists on a dedicated server, so no render thread calls this")
    public void onFrameRendered() {}

    /**
     * The runner snaps the test player on a server through {@code snapPlayerForTestOnServer}, which
     * is what {@code snapPlayerForTest} picks for this side, so the client half is never called.
     */
    @Override
    @GrugGenerated("a defect in the caller: the runner snaps a server's player on the server")
    public void snapPlayerForTestOnClient() {
        throw Grug.fatal("A dedicated server snaps its player on the server, not on a client.");
    }

    /**
     * The screen calls this server makes, which its joined client performs: a server has no screen
     * of its own, so every one of them is a round trip to the client of the player who started the
     * run (#1094). A failure is a host function error, which fails the test.
     */
    private final GrugScreenCalls.Forwarded screens =
            new GrugScreenCalls.Forwarded(
                    GrugControlForge::server, ServerForgeAdapter::forwardedCallFailed);

    /**
     * The camera reads this server makes, which its joined client answers with its own camera: a
     * dedicated server has none, so a test that asserts where the client draws from asks there
     * (#1161). A failure is a host function error, which fails the test.
     */
    private final GrugTestCamera.Forwarded camera =
            new GrugTestCamera.Forwarded(
                    GrugControlForge::server, ServerForgeAdapter::forwardedCallFailed);

    /**
     * The saved-number reads this server makes, which its joined client answers from its own copy
     * of the block entity: a dedicated server holds the simulated copy, not the one the client's
     * frame pass reads (#1162).
     */
    private final GrugClientSavedNumbers.Forwarded savedNumbers =
            new GrugClientSavedNumbers.Forwarded(
                    GrugControlForge::server, ServerForgeAdapter::forwardedCallFailed);

    /**
     * The overlay reads this server makes, which its joined client answers about the frame it
     * draws: an overlay belongs to a client's frame pass, so a server never records one (#1099). A
     * failure is a host function error, which fails the test.
     */
    private final GrugOverlayCalls.Forwarded overlays =
            new GrugOverlayCalls.Forwarded(
                    GrugControlForge::server, ServerForgeAdapter::forwardedCallFailed);

    /**
     * The mining crack and the client resource files of a hot reload, which the joined client
     * answers from its own world and its own mods directory (#1040): the crack is its frame pass's,
     * and a texture is read by the client alone.
     */
    private final GrugClientTestCalls.Forwarded clientTestCalls =
            new GrugClientTestCalls.Forwarded(
                    GrugControlForge::server, ServerForgeAdapter::forwardedCallFailed);

    /** A forwarded call the joined client could not answer is a host function error. */
    @GrugGenerated("a forwarded call fails only when the joined client cannot answer it")
    private static void forwardedCallFailed(String message) {
        Grug.hostFunctionErrorHappened(Grug.statePtr, message);
    }

    @Override
    public GrugClientTestCalls.Forwarded forwardedClientTestCalls() {
        return clientTestCalls;
    }

    /**
     * A dedicated server has no client, no integrated server and no save text to draw, and the
     * inherited call reaches for the client's {@code Minecraft}. A test whose name asks for the
     * forced save therefore gets none here, which is right: the indicator it exists for is drawn by
     * the client that runs the test, not by this process.
     */
    @Override
    public void requestAutosaveForTest() {}

    /**
     * The first player who joined.
     *
     * <p>A server has no local player, so a test that wants one to build fixtures around and to
     * right-click with has to be given one of the connected players. Which one does not matter: the
     * tests share one world and build in bands above the origin, so the choice only decides whose
     * position {@code TestTickContext.get_origin} reports. The inherited {@code testPlayerEye} and
     * {@code getTestOrigin} both go through this answer, so choosing the player here is all a
     * server has to do.
     */
    @Override
    public Object testPlayer() {
        var server = ServerLifecycleHooks.getCurrentServer();
        // The player who started the run, when one has: it is their screen the forwarded calls use,
        // and the room, the held item and the cursor are built for them. Once a run started, that
        // player is the only answer: when they have left there is no test player, and picking
        // another would move the run to a player who never started it (#1027).
        Object starter = GrugControlForge.server().starter();
        if (starter != null) {
            return server.getPlayerList().getPlayer((UUID) starter);
        }
        var players = server.getPlayerList().getPlayers();
        return players.isEmpty() ? null : (ServerPlayer) players.get(0);
    }

    /**
     * Moves this server's copy of the test player to the feet position when the server has that
     * chunk, through the teleport the run's floor hold uses, so the joined client's camera follows
     * (#1040). False when there is no player, no world or the chunk is not loaded, which the caller
     * reports without moving anyone: a teleport into a chunk the joined client has not received
     * crashes this generation of the game.
     */
    @Override
    public boolean setPlayerPositionForTest(double x, double y, double z) {
        ServerPlayer player = (ServerPlayer) testPlayer();
        ServerLevel level = (ServerLevel) getLevel();
        boolean hasWorld = Objects.nonNull(level);
        boolean loaded =
                GrugArms.askIf(
                        hasWorld,
                        false,
                        () ->
                                level.hasChunkAt(
                                        new BlockPos(
                                                (int) Math.floor(x), 64, (int) Math.floor(z))));
        return GrugArms.askIf(
                GrugTestPlayerMove.canMove(Objects.nonNull(player), hasWorld, loaded),
                false,
                () -> movePlayer(player, x, y, z));
    }

    private static boolean movePlayer(ServerPlayer player, double x, double y, double z) {
        GrugServerRun.moveToFeet(player, x, y, z);
        GrugTestState.playerMovedTo(x, y, z);
        return true;
    }

    /**
     * Test only: moves this server's copy of the test player into the named dimension through the
     * game's own cross-dimension teleport, which keeps this player object and sends the respawn
     * packet the joined client follows (#2158). False when this version has no such dimension, as a
     * key naming a datapack dimension the save does not carry.
     *
     * <p>The game's respawn replaces the client's level and puts its player at the destination's
     * spawn, and the game's own chunk send and the packets the next test's room build sends run
     * while that is still arriving. A test that ends in another dimension would then leave the next
     * test's room sent to a client still in the level the last one left, so the travel does not
     * answer until that client holds the destination's blocks at the player's feet and its own
     * player is there (#2302, the rule #2242 added to b1.7.3-ornithe).
     */
    @Override
    public boolean setDimensionForTest(String dimension) {
        return travelToDimensionForTest(dimension, "TestTickContext.set_dimension");
    }

    @Override
    public boolean setDimensionForTest(String dimension, String caller) {
        return travelToDimensionForTest(dimension, caller);
    }

    @GrugGenerated(
            "the no-server and no-player arms: a run that switches is on its server thread with a"
                    + " joined player")
    private boolean travelToDimensionForTest(String dimension, String caller) {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse(dimension);
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer player = (ServerPlayer) testPlayer();
        if (parsed == null || server == null || player == null) {
            return false;
        }
        ServerLevel target = ForgeAdapter.dimensionLevel(server, parsed);
        if (target == null) {
            return false;
        }
        if (player.level() == target) {
            return true;
        }
        player.teleportTo(
                target,
                player.getX(),
                player.getY(),
                player.getZ(),
                player.getYRot(),
                player.getXRot());
        if (player.level() != target) {
            return false;
        }
        boolean arrived = awaitClientDestination(player, target, false, caller);
        // A later travel that fails must not drop an earlier one's pending restore: that restore's
        // client is still where its respawn left it, and the cleanup has to wait for it (#2242).
        travelRestorePending |= arrived;
        return arrived;
    }

    /**
     * Waits until the joined client holds the destination's blocks at the player's column and
     * answers settled, then answers whether it arrived.
     *
     * <p>The ask carries the three blocks of the player's column through the same checksum a
     * client-only settle uses ({@link GrugBlockRegion}): a client still in the level it left
     * answers a different one there, and an unreceived chunk answers absent. The chunks are sent
     * after the respawn on the same connection, so a checksum that matches proves the client
     * applied the destination's chunk to the destination's level. A server with no starter has no
     * client to wait for. The deadline ends the wait, and the test then fails with the reason
     * rather than skipping the arm as a host that cannot travel.
     *
     * <p>The chunks sent are not only the player's own: the next test's room, and the light around
     * it, reaches into the neighbouring ones, and a chunk the game still has queued for this
     * connection is not one it sends that room's changes to. See {@link #sendRoomChunks}.
     *
     * <p>{@code resendTeleport} is the restore after a travel. It waits on the same region, and
     * sends the position once more after that settle: the client lost its copy of the level with
     * the respawn and can already have fallen through it by the time the chunk arrives, so the
     * position has to follow the ground. It cannot also require the camera as the travel's original
     * wait did: this wait runs on the server thread with its tick held, so the client's player is
     * never ticked and can fall through the level it lost, and its camera and the server's player
     * then never agree. The region's settle answer is what proves the client holds this level
     * (#2302).
     *
     * <p>{@code caller} names the call the wait belongs to, so a timeout says which one did not
     * arrive.
     */
    @GrugGenerated(
            "the timeout arm: a healthy client holds the destination's blocks within a few frames")
    private boolean awaitClientDestination(
            ServerPlayer player, ServerLevel destination, boolean resendTeleport, String caller) {
        if (!GrugControlForge.server().hasStarter()) {
            return true;
        }
        int x = (int) Math.floor(player.getX());
        int z = (int) Math.floor(player.getZ());
        int feet = (int) Math.floor(player.getY());
        // The game's own chunk send runs between ticks, which this wait holds, so the
        // destination's chunks are loaded and sent here, after the respawn the travel already
        // sent: the connection keeps that order, so the client applies them to the level it has
        // just switched to (#2302, the rule #2242 added to b1.7.3-ornithe). They have to be there
        // for the ask's checksum: a server without them would read every position as air and agree
        // with a client in a level that is mostly air too.
        sendRoomChunks(player, destination);
        GrugBlockRegion region = new GrugBlockRegion();
        region.note(x, feet - 1, z);
        region.note(x, feet, z);
        region.note(x, feet + 1, z);
        String ask =
                region.ask(
                        (bx, by, bz) ->
                                Block.getId(destination.getBlockState(new BlockPos(bx, by, bz))),
                        (cx, cz) -> destination.hasChunk(cx, cz));
        long deadline = System.nanoTime() + DESTINATION_TIMEOUT_NANOS;
        // One fresh revision is enough: the chunk went out before it, so an answer settled at this
        // revision has the client's own copy of the destination's chunk (#2302).
        GrugWorldRevision.bump();
        while (System.nanoTime() < deadline) {
            Boolean settled = askSettled(ask, caller);
            if (settled == null) {
                // The refusal is reported and the client is not answering, so another ask would
                // only spend a second timeout on it.
                return false;
            }
            if (!settled) {
                continue;
            }
            if (resendTeleport) {
                // The ground is there now, so put the client back on it. The next room build's
                // packets ride the same connection after this one (#2242).
                player.connection.teleport(
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        player.getYRot(),
                        player.getXRot());
            }
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                caller
                        + ": the joined client did not reach the position the server holds within"
                        + " 20 seconds");
        return false;
    }

    /**
     * Sends the joined client every chunk the next test's room can reach, and takes each one out of
     * the connection's pending-chunk set first.
     *
     * <p>A respawn for a dimension change replaces the client's copy of its level, and the game
     * queues the whole new view again. That queue is per connection rather than per level, and the
     * send that drains it runs between ticks, which a travel's wait holds: so a chunk of the view
     * can still be waiting there when the wait's ask is answered, and the game reads a chunk with
     * an entry as one the client does not hold while it broadcasts a change. The next room's build
     * changes blocks and light in every chunk it reaches, and a chunk the game does not consider
     * held has those changes dropped instead of queued, so nothing sends them afterwards (#2302).
     * The send here is the client's copy of the destination's chunks, and the removal is what lets
     * the build's own changes through.
     *
     * <p>The view is moved to the player first, because the game's tick would do that for the
     * position the restore put them in and the tick is held here (#2242). The chunks are the ones
     * within {@link #ROOM_REACH_CHUNKS} of the player's own, which is what a room of the widest
     * radius the host builds covers, and the run gives the client a render distance of two chunks
     * so that it holds them.
     */
    private static void sendRoomChunks(ServerPlayer player, ServerLevel destination) {
        destination.getChunkSource().move(player);
        ChunkPos centre = player.chunkPosition();
        for (int dx = -ROOM_REACH_CHUNKS; dx <= ROOM_REACH_CHUNKS; dx++) {
            for (int dz = -ROOM_REACH_CHUNKS; dz <= ROOM_REACH_CHUNKS; dz++) {
                ChunkPos pos = new ChunkPos(centre.x + dx, centre.z + dz);
                // A chunk with an entry is one the game has not sent to this level, so the removal
                // sends no forget packet for it and the send below is its only copy.
                if (player.connection.chunkSender.isPending(pos.toLong())) {
                    player.connection.chunkSender.dropChunk(player, pos);
                }
                LevelChunk chunk = destination.getChunk(pos.x, pos.z);
                player.connection.send(
                        new ClientboundLevelChunkWithLightPacket(
                                chunk, destination.getLightEngine(), null, null));
            }
        }
    }

    /**
     * Asks the joined client whether it holds {@code ask} at the settle generation the wait has
     * open, and answers its answer, or null when the client refused the ask, whose refusal is
     * reported.
     */
    private static Boolean askSettled(String ask, String caller) {
        return GrugLinkArms.callOrReport(
                () -> GrugControlForge.server().worldSettled(ask),
                caller + ": ",
                (Boolean) null,
                ServerForgeAdapter::travelAskFailed);
    }

    /** A travel's settle ask fails only when the joined client cannot answer it. */
    @GrugGenerated("a travel's settle ask fails only when the joined client cannot answer it")
    private static void travelAskFailed(String message) {
        Grug.hostFunctionErrorHappened(Grug.statePtr, message);
    }

    /**
     * How long a dimension travel waits for the joined client: the destination's blocks and the
     * client's player during the travel, and the restored player before the next test.
     */
    private static final long DESTINATION_TIMEOUT_NANOS = 20_000_000_000L;

    /**
     * How many chunks from the player's own the next test's room can reach. The widest room the
     * host builds has a radius of 30 plus its wall ring (#948), and the player can stand anywhere
     * in their chunk, so the farthest block is at most 30 + 1 + 15 = 46 from the chunk's origin,
     * which is two chunks. The run gives the client a render distance of two chunks for the same
     * reason, so every one of these chunks is one the server sends it.
     */
    private static final int ROOM_REACH_CHUNKS = 2;

    /**
     * Snaps this server's copy of the test player to their block centre through the same teleport
     * its floor hold uses, so the room, origin and fixtures land on the grid a client-only run's
     * snap puts them on (#1161). The joined client's camera and view follow the packet.
     */
    @Override
    public void snapPlayerForTestOnServer() {
        GrugServerRun.snapToBlockCentre((ServerPlayer) testPlayer());
    }

    /**
     * Puts this server's copy of the test player back where the snap found them, through the
     * teleport that carries the joined client's camera back too. The inherited answer restores a
     * client's own player and has none here, so a dedicated server has to restore its own copy.
     */
    @Override
    public void restorePlayerAfterTest() {
        boolean restored = GrugServerRun.restoreTestPlayer((ServerPlayer) testPlayer());
        boolean wait = GrugTestPlayerDimension.restoreWaitNeeded(travelRestorePending, restored);
        // Cleared before the wait, so a wait that times out spends this test's one message and its
        // one timeout, and the next test does not pay for it again (#2302).
        travelRestorePending = false;
        if (wait) {
            awaitRestoredClient();
        }
    }

    /**
     * Waits until the joined client is back at the position the restore put the server's player, so
     * the next test's room is built around a player the client already has (#2302, #2242).
     *
     * <p>The travel's own wait proved the client holds the destination level, but the restore then
     * moved the server's player to the position the next room is built around. A travel's respawn
     * replaced the client's player and its copy of the level, and the restore's teleport alone can
     * leave it falling through ground it no longer holds, so the wait is the destination's for the
     * position the restore put the server's player in.
     */
    @GrugGenerated("the no-player arm: a traveling test has a joined client")
    private void awaitRestoredClient() {
        ServerPlayer player = (ServerPlayer) testPlayer();
        if (player == null) {
            return;
        }
        awaitClientDestination(player, player.serverLevel(), true, "The test runner");
    }

    /**
     * Ready once the server's world around the player is loaded, the player is out of any block and
     * the player has landed, the same rule every other dedicated-server loader asks.
     *
     * <p>The inherited answer only proves the chunks arrived, which says nothing about a player
     * still falling when the first test starts, and the test origin is read from the player's
     * position, so that origin would differ between runs (#1052). {@code onGround} alone is not
     * enough either: the server copies it from the client's movement packets, and a client that
     * fell through the terrain while its chunks were arriving reports a position a fraction of a
     * block inside the ground, which the server accepts because the box its collision check tests
     * is contracted by 0.0625. From there the client's own collision never reports support, so the
     * wait timed out with the client in the world and the run already started (#1136, the rule
     * #1095 added to b1.7.3-ornithe). {@link GrugPlayerFloor#mayStart} is that rule, so the
     * server's own ground is enough and a player inside a block is never accepted.
     */
    @Override
    public boolean isWorldReady(Object playerObj) {
        Player player = (Player) playerObj;
        return GrugArms.askIf(
                super.isWorldReady(playerObj),
                false,
                () ->
                        GrugPlayerFloor.mayStart(
                                solidBlocks(getLevel()),
                                player.getX(),
                                player.getY(),
                                player.getZ(),
                                player.onGround()));
    }

    /**
     * The collision shapes of a level's blocks, as {@link GrugPlayerFloor} reads them: the top of
     * the highest box that covers the player's own point, which is what the game's own collision
     * meets there. A slab's floor is half a block below its block top, a stair's lower step is not
     * its upper one, and a block with no collision box at all, such as a torch or a plant, is not a
     * floor (#1102, #1136).
     *
     * <p>The shape a {@code BlockState} answers is relative to its block position and may hold more
     * than one box, as a stair's two steps do, so each box is filtered by the player's own point
     * rather than the block's whole footprint being taken. The boxes are the game's own collision
     * shapes, so a block with no collision such as water or a plant answers none.
     */
    public static GrugPlayerFloor.BlockSource solidBlocks(Object levelObj) {
        Level level = (Level) levelObj;
        return (x, y, z, pointX, pointZ) -> {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                return GrugPlayerFloor.BlockSource.NO_COLLISION;
            }
            double localX = pointX - x;
            double localZ = pointZ - z;
            double top = GrugPlayerFloor.BlockSource.NO_COLLISION;
            for (AABB box : shape.toAabbs()) {
                top =
                        GrugArms.raisedTop(
                                top,
                                localX,
                                localZ,
                                box.minX,
                                box.maxX,
                                box.minZ,
                                box.maxZ,
                                box.maxY,
                                POINT_EDGE);
            }
            return top;
        };
    }

    /**
     * Right-clicks a block on this server's own world, so a server-run test's click lands in the
     * world the test reads (#1090).
     *
     * <p>A forwarded click would deadlock: the client's {@code MultiPlayerGameMode} sends a use
     * packet the server thread is blocked inside this call and so cannot process. So the click is
     * made here instead, through the server player's own {@code ServerPlayerGameMode.useItemOn},
     * which is what {@code ServerGamePacketListenerImpl.handleUseItemOn} reaches for a client's use
     * packet: the block's use first, and the held item's use against it when the block declines.
     *
     * <p>The face is the one a ray from the test player's eye to the block's centre enters, which
     * is the face the player sees of it: the top of a block below the eye, the bottom of one above
     * it, and the side facing the player of one at its level. The client path asks {@link
     * GrugUseBlockFace} with the same eye, so both sides click the same face for the same fixture
     * (#1106).
     */
    @Override
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        GrugArms.ifType(
                testPlayer(),
                ServerPlayer.class,
                player -> useBlockAs(player, (ServerLevel) levelObj, x, y, z),
                ServerForgeAdapter::noPlayerToClickWith);
    }

    @GrugGenerated("a run's clicks happen while the player who started it is joined")
    private static void noPlayerToClickWith() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.use_block: There is no player to right-click with.");
    }

    private void useBlockAs(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        BlockPos pos = new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        Direction face =
                Direction.values()[
                        GrugUseBlockFace.face(
                                testPlayerEye(player), pos.getX(), pos.getY(), pos.getZ())];
        BlockHitResult hit =
                new BlockHitResult(
                        new net.minecraft.world.phys.Vec3(x + 0.5, y + 0.5, z + 0.5),
                        face,
                        pos,
                        false);
        ItemStack held = player.getMainHandItem();
        InteractionResult result =
                player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND, hit);
        // The game hands the click to the held item when the block passed it on, which is how a
        // declining block still lets a food be eaten or a pearl be thrown (#1919). The test's click
        // stands in for that client, so it sends the same second half.
        if (GrugBlockUse.heldItemUseFollows(result == InteractionResult.PASS, !held.isEmpty())) {
            player.gameMode.useItem(player, level, held, InteractionHand.MAIN_HAND);
        }
    }

    /**
     * Played by the client of the player who started the run, which owns the sound engine (#1040).
     *
     * <p>The sound registry is in both processes on this version, so {@code hasSound} stays the
     * inherited registry answer and a server needs no client to probe a sound. The engine a sound
     * plays on is the client's, so this call is forwarded like the four other loaders' servers
     * forward it (#1032).
     */
    @Override
    public void playUiSound(String path, double volume, double pitch) {
        GrugArms.tryAsk(
                () -> {
                    GrugControlForge.server().playUiSound(path, volume, pitch);
                    return Boolean.TRUE;
                },
                ServerForgeAdapter::uiSoundFailed);
    }

    @GrugGenerated("a forwarded sound fails only when the joined client cannot answer it")
    private static Boolean uiSoundFailed(GrugControlServer.ControlException e) {
        Grug.hostFunctionErrorHappened(Grug.statePtr, "play_ui_sound: " + e.getMessage());
        return Boolean.FALSE;
    }

    /**
     * Forwards the capture to the joined client of the player who started the run and waits for the
     * answer with the world frozen (#1040, option A). The request names the eye the test's room was
     * built above, so the client draws from the same place a run it drove would have (#1161). A
     * failure, including a timeout, is a host function error, which fails the test.
     */
    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        // Arguments first, as on a client, then forward: a bad rectangle never reaches the client.
        String bad = GrugScreenshots.rectangleProblem(x1, y1, x2, y2);
        if (bad != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.capture: " + bad);
            return null;
        }
        try {
            return GrugControlForge.server()
                    .capture(captureEye(), (int) x1, (int) y1, (int) x2, (int) y2);
        } catch (GrugControlServer.ControlException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.capture: " + e.getMessage());
            return null;
        }
    }

    /**
     * The eye the capture is drawn from: where the test moved the player to, else the origin the
     * running test's room was built above, less {@link GrugTestOrigin#LIFT}, or null when this side
     * has no player to measure one from.
     */
    private Vec3 captureEye() {
        return GrugTestState.captureEye(this::getTestOrigin);
    }

    /** The joined client's own camera, which is where its captures are drawn from (#1161). */
    @Override
    public Vec3 testCamera() {
        return camera.camera();
    }

    /** The crack is drawn by the joined client's frame pass, so the client answers. */
    @Override
    public boolean miningCrackForTest(Object levelObj, double x, double y, double z) {
        return clientTestCalls.miningCrack(x, y, z);
    }

    /** The joined client's own copy of a saved number, which is the copy its frame pass reads. */
    @Override
    public double savedNumberOnClient(double x, double y, double z, String name) {
        return savedNumbers.savedNumber(x, y, z, name);
    }

    /** The tile is the joined client's own copy, which its chunk map holds without the lookup. */
    @Override
    public boolean clientBlockEntityPresent(double x, double y, double z) {
        return clientTestCalls.clientBlockEntityPresent(x, y, z);
    }

    /**
     * Whether the joined client draws overlays at all, which a server's own answer would deny
     * (#1099): the loader marks support where it registers the screen hooks, and a server has none.
     */
    @Override
    public boolean overlaySupportedForTest() {
        return overlays.supported();
    }

    /**
     * Whether a frame of the joined client drew the overlay of the running test's mod on the screen
     * it has open (#1099): the mark belongs to that client's frame pass, not to this server's.
     */
    @Override
    public boolean overlayDrawnForTest(String mod) {
        return overlays.drawn(mod);
    }

    /**
     * Whether the joined client's drawn mark was already clear when the first frame of its open
     * screen began (#1391): the frames are that client's, and it records the mark at the moment the
     * screen's first frame begins, which a server cannot reconstruct from its own empty client.
     */
    @Override
    public boolean overlayFirstFrameClearedForTest(String mod) {
        return overlays.firstFrameCleared(mod);
    }

    /**
     * Whether the joined client asks the overlays' world key, HUD and world exports, which this
     * server's own answer would deny: the loader marks support where it registers the hooks, and a
     * server has none (#1040).
     */
    @Override
    public boolean worldOverlaySupportedForTest() {
        return overlays.worldSupported();
    }

    /**
     * Whether a frame of the joined client drew the world overlay of the running test's mod since
     * its last key press (#1040): the mark belongs to that client's frame pass.
     */
    @Override
    public boolean worldOverlayDrawnForTest() {
        return overlays.worldDrawn(GrugTestState.currentTestMod);
    }

    /** The press is delivered by the joined client's own key path (#1040). */
    @Override
    public void pressWorldKey(int key, boolean ctrl) {
        overlays.pressWorldKey(GrugTestState.currentTestMod, key, ctrl);
    }

    /**
     * This server forwards a test's client-only calls to the player who started the run (#1040).
     */
    @Override
    public boolean forwardsClientCalls() {
        return true;
    }

    /**
     * Closes the menu the test player has open, which this server's half of closing the joined
     * client's screen: {@code ServerPlayer.closeContainer} sends the packet that client closes it
     * with. The client is then asked to close its own screen too (#1094), because the screen call
     * is the client's and a client that closed its screen itself (Escape, say) has already sent
     * this server the packet that empties the menu. One client serves the whole run, so a screen a
     * test opened outlives it, and a capture test that follows a GUI test would otherwise take a
     * frame of the panel rather than of the world (#418). The inherited answer reaches for {@code
     * Minecraft.getInstance()}, a client class the server refuses to load, and the runner calls
     * this before the run's first test. See #167.
     */
    @Override
    public void closeOpenScreenForTest() {
        GrugArms.ifType(
                testPlayer(),
                ServerPlayer.class,
                ServerForgeAdapter::closeServerMenu,
                ServerForgeAdapter::noPlayerToClose);
        screens.closeScreen();
    }

    @GrugGenerated("a run starts only once its player has joined, so a player is always there")
    private static void noPlayerToClose() {}

    private static void closeServerMenu(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
    }

    /**
     * Whether the joined client of the player who started the run has a screen open (#1094).
     *
     * <p>This is the client's own screen, which is what a test that captures a panel waits for. It
     * used to answer from this server's container menu, which is the menu that client's screen is
     * built from: that answer turns true when {@code ServerPlayer.openMenu} stores the menu, before
     * the open-screen packet has reached the client, so it did not say the client had drawn
     * anything. The container menu is still this server's half of a click in item 2 of #1094.
     */
    @Override
    public boolean isScreenOpenForTest() {
        return screens.screenOpen();
    }

    /**
     * The joined client's screen is the only one there is, so the open-or-closed answer names it.
     */
    @Override
    public long screenIdentityForTest() {
        return isScreenOpenForTest() ? 1 : 0;
    }

    /** The client's screen width, measured by the client of the player who started the run. */
    @Override
    public double screenWidthForTest() {
        return screens.read(GrugScreenCalls.SCREEN_WIDTH);
    }

    /** The client's GUI x, measured by the client of the player who started the run. */
    @Override
    public double guiLeftForTest() {
        return screens.read(GrugScreenCalls.GUI_LEFT);
    }

    /** The client's GUI y, measured by the client of the player who started the run. */
    @Override
    public double guiTopForTest() {
        return screens.read(GrugScreenCalls.GUI_TOP);
    }

    /** The client's GUI width, measured by the client of the player who started the run. */
    @Override
    public double guiWidthForTest() {
        return screens.read(GrugScreenCalls.GUI_WIDTH);
    }

    /** The client's GUI height, measured by the client of the player who started the run. */
    @Override
    public double guiHeightForTest() {
        return screens.read(GrugScreenCalls.GUI_HEIGHT);
    }

    /** Pressed on the client's screen, by the client of the player who started the run (#1094). */
    @Override
    public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
        return screens.pressScreenKey(key, ctrl, shift, release);
    }

    /**
     * Pressed as AltGr on the client's screen, by the client of the player who started the run
     * (#1906).
     */
    @Override
    public boolean pressScreenKeyAltgr(int key) {
        return screens.pressScreenKeyAltgr(key);
    }

    /** Turned on the client's screen, by the client of the player who started the run (#1094). */
    @Override
    public boolean scrollScreen(double x, double y, double delta) {
        return screens.scrollScreen(x, y, delta);
    }

    /**
     * Pressed on the client's screen, by the client of the player who started the run (#1094).
     *
     * <p>The container half of the click is this server's: {@code GUI.open} reaches {@code
     * ServerPlayer.openMenu}, so this server's menu is the one that client's screen shows, and the
     * click packet the client's press sends lands in this server's own slots. It is applied by
     * {@link GrugControlServer#applyClientWork} on a later tick, never inside this call, because
     * the server thread is frozen here and cannot read the packet.
     */
    @Override
    public boolean clickScreen(double x, double y, double button) {
        return screens.clickScreen(x, y, (int) button);
    }

    /** Opened by the client of the player who started the run (#1094). */
    @Override
    public void openInventory(Object playerObj) {
        screens.openInventory();
    }

    /**
     * The item on the mouse cursor of this server's own menu, which is the menu the joined client's
     * screen is built from (#1094). The inherited answer reads {@code Minecraft.getInstance()} and
     * the client's screen, which a dedicated server refuses to load.
     *
     * <p>The menu is the one the click is applied to: {@code AbstractContainerMenu.doClick} uses
     * the carried stack this answer reads, so a carried item set here and a click afterwards agree
     * even though the click packet carries the client's own copy of it.
     */
    @Override
    public Object carriedItem() {
        return withMenu(
                menu -> {
                    ItemStack carried = menu.getCarried();
                    return carried.isEmpty() ? null : (Object) carried.getItem();
                },
                ServerForgeAdapter::noMenuAnswer);
    }

    /** Sets the cursor of this server's own menu, which a click then applies (#1094). */
    @Override
    public void setCarriedItem(Object itemObj) {
        withMenu(
                menu -> {
                    setCarriedOn(menu, itemObj);
                    return Boolean.TRUE;
                },
                ServerForgeAdapter::noMenuToSetCarried);
    }

    @GrugGenerated("a run's cursor work happens while the player is joined")
    private static Boolean noMenuToSetCarried() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.set_carried_item: There is no player with a menu open.");
        return Boolean.FALSE;
    }

    private static void setCarriedOn(AbstractContainerMenu menu, Object itemObj) {
        // A grug Item is never null, so there is no empty arm: deleteCarriedItem clears the cursor.
        menu.setCarried(
                new ItemStack(
                        (Item) Objects.requireNonNull(itemObj, "set_carried_item: no item"), 1));
        // The cursor is not a slot the container's own update carries, so the client's screen would
        // keep whatever it had while this server's menu carries the item the click applies. The
        // game syncs it as window -1 slot -1, which is what broadcastChanges sends once the carried
        // differs from the last copy it sent (#1094).
        menu.broadcastChanges();
        sendCarriedToClient(menu);
    }

    /** Clears the cursor of this server's own menu, and the client's copy of it (#1094). */
    @Override
    public void deleteCarriedItem() {
        withMenu(
                menu -> {
                    menu.setCarried(ItemStack.EMPTY);
                    menu.broadcastChanges();
                    sendCarriedToClient(menu);
                    return Boolean.TRUE;
                },
                ServerForgeAdapter::noMenuToDeleteCarried);
    }

    @GrugGenerated("a run's cursor work happens while the player is joined")
    private static Boolean noMenuToDeleteCarried() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "OverlayClickContext.delete_carried_item: There is no player with a menu open.");
        return Boolean.FALSE;
    }

    /**
     * Sends the menu's whole state, whose carried stack is the client's cursor, to the client
     * (#1390). The game's own cursor sync is window -1 slot -1, and a client whose screen is the
     * creative inventory skips it: {@code ClientPacketListener.handleContainerSetSlot} sets the
     * player's cursor from window -1 only while the screen is not a {@code
     * CreativeModeInventoryScreen}, because that screen keeps its own cursor. The screen's menu
     * answers and takes the cursor through the player's inventory menu ({@code
     * CreativeModeInventoryScreen.ItemPickerMenu}), and the content packet of window 0 sets that
     * menu's carried whatever screen is open, so this is the state the game itself sends when the
     * inventory opens. A screen that takes window -1 gets the same item twice.
     */
    private static void sendCarriedToClient(AbstractContainerMenu menu) {
        menu.sendAllDataToRemote();
    }

    /** What {@code present} makes of the menu of this server's test player, else {@code absent}. */
    private <R> R withMenu(Function<AbstractContainerMenu, R> present, Supplier<R> absent) {
        return GrugArms.mapType(
                testPlayer(),
                ServerPlayer.class,
                player -> present.apply(player.containerMenu),
                absent);
    }

    @GrugGenerated("a run's cursor work happens while the player is joined")
    private static Object noMenuAnswer() {
        return null;
    }

    /**
     * A dedicated server has no client copy of any chunk, so no placement owes an update to wait
     * for. The inherited answer reads {@code Minecraft.getInstance().level}, which is null here.
     * See #167.
     */
    @Override
    protected boolean clientHasChunk(int x, int z) {
        return false;
    }

    /**
     * Asks the client of the player who started the run whether it has drawn the server's world,
     * with the world frozen, and answers the same to the test (#1086). A server on its own is
     * settled as soon as a test asks, because no client frame, light copy or block packet is owed
     * to anyone; that is also the answer when no client has started a run. The inherited answer
     * compares the client's copy of the room with the server's, and there is no client here. See
     * #167.
     */
    @Override
    public boolean isWorldSettled() {
        return GrugArms.askIf(
                GrugControlForge.server().hasStarter(),
                true,
                () ->
                        GrugArms.tryAsk(
                                () -> GrugControlForge.server().worldSettled(),
                                ServerForgeAdapter::worldSettledFailed));
    }

    @GrugGenerated("a forwarded settled check fails only when the joined client cannot answer it")
    private static Boolean worldSettledFailed(GrugControlServer.ControlException e) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "TestTickContext.world_settled: " + e.getMessage());
        return Boolean.TRUE;
    }

    /**
     * Whether the joined client's copy holds the light this server's world has in the section the
     * position falls in, asked of the client with the world frozen (#1207).
     *
     * <p>The client's light is the copy its frame pass draws, and this server cannot read it, so
     * the answer is the client's own section compared with the server's. A section's bytes rather
     * than one position's light, both so this answers the same thing as a client-only run and
     * because the capture shows the room, not one block: a section whose light has arrived in part
     * is one the next frame can still draw with the older light elsewhere. A server with no starter
     * has no frame to protect and answers true, as {@link #isWorldSettled} does. The inherited
     * answer reads a null client level here. See #167.
     *
     * <p>The server's light is sampled after the settled check and again after the joined client
     * answers, so a light batch that the engine had already scheduled and that publishes during the
     * client round trip makes the samples differ rather than passing the pre-batch light for the
     * room's, on the joined client's answer too, and the engine is asked once more after both. A
     * client answer of {@link GrugClientLight#CANNOT_VERIFY} is true, because an answer that is not
     * the client's fault must not hold a run until its deadline, while {@link
     * GrugClientLight#NOT_RECEIVED} is false, because a section the client was never sent cannot
     * hold the world's light. See {@link GrugLightSync#lightApplied}, #1240 and #1248.
     */
    @Override
    public boolean lightApplied(double x, double y, double z) {
        long simulated = sectionLightFingerprint(getLevel(), x, y, z);
        return GrugArms.askIf(
                GrugLightSync.mayAsk(simulated, GrugControlForge.server().hasStarter()),
                true,
                () ->
                        GrugArms.askIf(
                                lightEngineSettled(getLevel()),
                                false,
                                () ->
                                        GrugArms.tryAsk(
                                                () -> askClientLight(simulated, x, y, z),
                                                ServerForgeAdapter::lightAppliedFailed)));
    }

    private boolean askClientLight(long simulated, double x, double y, double z)
            throws GrugControlServer.ControlException {
        long client = (long) GrugControlForge.server().clientLightFingerprint(x, y, z);
        long settled = sectionLightFingerprint(getLevel(), x, y, z);
        return GrugLightSync.lightApplied(
                lightEngineSettled(getLevel()), simulated, settled, client);
    }

    @GrugGenerated("a forwarded light check fails only when the joined client cannot answer it")
    private static Boolean lightAppliedFailed(GrugControlServer.ControlException e) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "TestTickContext.light_applied: " + e.getMessage());
        return Boolean.TRUE;
    }

    /**
     * Never reloading: the client's resource reload is the only thing the flag tracks, and a server
     * has no client resources. The inherited answer stays true once a test touches a watched file,
     * because nothing on a server runs the reload that would lower it, and the runner then waits
     * out its deadline and fails the next test. Found by the whole-suite server run of #167.
     */
    @Override
    public boolean isLoaderReloading() {
        return false;
    }

    /**
     * Drops a give the joined client sent for the test that just ended, so the next test starts
     * with the inventory its reset cleared rather than an item that give added (#1144). The queue
     * lives in core's server, and only this loader holds that server. The superclass also bumps the
     * count that drops a give the game queued for the server thread.
     */
    @Override
    public void forgetQueuedGivesForTest() {
        super.forgetQueuedGivesForTest();
        GrugControlForge.server().forgetQueuedGives();
    }
}
