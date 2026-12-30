package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugBlockRegion;
import net.grug.minecraft.core.GrugClientLight;
import net.grug.minecraft.core.GrugClientSavedNumbers;
import net.grug.minecraft.core.GrugClientTestCalls;
import net.grug.minecraft.core.GrugControlServer;
import net.grug.minecraft.core.GrugGameSpeed;
import net.grug.minecraft.core.GrugLightResend;
import net.grug.minecraft.core.GrugLightSync;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugOverlayCalls;
import net.grug.minecraft.core.GrugPlayerFloor;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugScreenCalls;
import net.grug.minecraft.core.GrugSettleState;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerDimension;
import net.grug.minecraft.core.GrugTestPlayerMove;
import net.grug.minecraft.core.GrugUseBlockFace;
import net.grug.minecraft.core.GrugWorldRevision;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugTestState;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.grug.minecraft.ornithe.block.entity.GrugSavedDataPacket;
import net.grug.minecraft.ornithe.control.GrugControlBeta;
import net.grug.minecraft.ornithe.gui.GrugMenu;
import net.grug.minecraft.ornithe.gui.GrugScreenPacket;
import net.grug.minecraft.ornithe.server.GrugServerRun;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.LoadWorldChunkPacket;
import net.minecraft.network.packet.WorldChunkPacket;
import net.minecraft.network.packet.WorldTimePacket;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.ornithemc.osl.lifecycle.api.server.MinecraftServerInstance;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The adapter for a b1.7.3 dedicated server, which is the same loader as {@link OrnitheAdapter} in
 * a second process rather than a second mode.
 *
 * <p>It extends the client adapter rather than implementing {@link
 * net.grug.minecraft.core.ModLoaderAdapter} again, because everything that is not about which
 * process this is, is the same code: the block registry has no client in it, the recipe manager has
 * no client in it, and neither has any of the inventory or entity host functions. What a server
 * cannot inherit is the pair of handles, the player position convention and the player the origin
 * follows. The position convention is the one override that matters here: this server's player
 * keeps the feet in {@code y}, so {@link #testPlayerEye} adds the eye height above the room's floor
 * anchor (#1178).
 *
 * <p>What that leaves is the calls that are neither client-only nor server-only. {@code
 * useBlockForTest} is one: a click is not a client-only function, so the server right-clicks in its
 * own world, the world the test reads (#1090). {@code GUI.open} is another, since the menu it
 * builds belongs to wherever it runs, so this server builds its own menu and sends it to the joined
 * client (#1098). A call a test makes on a screen is the client's even when the server's menu is
 * its subject, so {@code openInventory} and {@code clickScreen} are forwarded to that client, and
 * the cursor calls set this server's own cursor and sync it to the screen that draws it. The other
 * client-only functions are inherited and each refuses itself through {@code
 * ModLoaderAdapter.refuseWithoutAClient}, which is what turns a screenshot test on a server into an
 * err naming the function, rather than an exception from inside {@code net.minecraft.client}.
 *
 * <p>The coverage gate counts this class from the dedicated server's own run (#1647): a guard arm
 * no run reaches lives in a tested core helper, and what no test can force is annotated per method.
 */
public class ServerOrnitheAdapter extends OrnitheAdapter {

    /**
     * How thin the column is that asks which collision boxes cover the player's own point. It only
     * has to be non-zero so a box whose edge is exactly on the point still intersects it.
     */
    private static final double POINT_EDGE = 1e-9;

    /**
     * The dedicated server has no client to clear a toast on, and the base adapter would ask for a
     * Minecraft instance this process does not have, so the test runner's call is a no-op here: the
     * joined client marks its own achievements before it captures anything (#1576).
     */
    @Override
    public void markAchievementsEarnedForTest() {}

    @Override
    public GrugSide getSide() {
        return GrugSide.DEDICATED_SERVER;
    }

    /**
     * Sets the world's time and tells the joined client at once, rather than leave it to the game's
     * own time packet, which the server sends every 20 of its ticks: a test at the maximum game
     * speed runs 10 ticks for each of those, so the packet is 200 of a test's ticks away and a
     * capture taken in the test that set the time would be built at the hour the run happened to be
     * at instead of the one the test set (#2111). The client applies the packet and recomputes its
     * darkness on its own tick, so the 40 ticks a test waits before it places what it captures are
     * enough for the hour it chose.
     */
    @Override
    public void setWorldTime(Object levelObj, long time) {
        super.setWorldTime(levelObj, time);
        // The field is set rather than the packet constructed with the time: the server's game
        // classes have that constructor and the client's do not, and a call the client's classes
        // lack is a NoSuchMethodError at runtime, the way a client-only method on the server was
        // (#1956).
        WorldTimePacket packet = new WorldTimePacket();
        packet.time = time;
        GrugServerRun.sendToWorld((World) levelObj, packet);
    }

    /**
     * A dedicated server has no screen to show, so a mod's {@code Screen.new()} is refused here
     * rather than reaching the client-only host the base adapter makes.
     */
    @Override
    public boolean ownedScreensSupported() {
        return false;
    }

    /**
     * Opens the block entity's GUI as this server's own menu and has the joined client show it
     * (#1098). Beta's {@code GUI.open} used to build the screen on the client alone, so a click
     * from it carried slot ids for a menu this server did not have; now both sides build the same
     * slots from the layout this sends, and the click lands in the server's inventory.
     *
     * <p>Whatever menu the player had open is closed first, one at a time as the game does, so the
     * client's next screen starts from window 0. The layout packet goes out before the menu's own
     * content packets, because a client applies a content packet only to a screen that is already
     * up under that window id.
     *
     * <p>The window id is never 0: the client treats window 0 as the player's own inventory, so a
     * menu opened under it would never receive its slot contents.
     */
    @Override
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        Inventory inventory = (Inventory) blockEntityObj;
        BlockEntity blockEntity = (BlockEntity) blockEntityObj;
        GrugGuiBuilder layout = (GrugGuiBuilder) guiBuilderObj;

        GrugServerRun.closeOpenMenu(player);

        GrugMenu menu =
                new GrugMenu(
                        player,
                        inventory,
                        layout,
                        player.world,
                        blockEntity.x,
                        blockEntity.y,
                        blockEntity.z);
        int windowId = nextWindowId();
        menu.networkId = windowId;
        player.menu = menu;
        GrugServerRun.sendToPlayer(
                player,
                new GrugScreenPacket(
                        windowId, blockEntity.x, blockEntity.y, blockEntity.z, layout));
        // A number saved while nothing drew and no screen was open was never sent, so the data
        // follows the screen packet rather than a frame later (#3133).
        GrugSavedDataSync.opened(blockEntity);
        GrugServerRun.listenToMenu(player, menu);
    }

    /**
     * The window id the next {@code GUI.open} installs its menu under, one after another as
     * vanilla's own counter does. It must not be 0, which is the player's own inventory.
     */
    private static int nextWindowId() {
        windowId = windowId % 99 + 1;
        return windowId;
    }

    private static int windowId = 0;

    // The screen functions a client adapter implements. The ones a test makes on a screen are
    // forwarded to the client of the player who started the run (#1094); GUI.open builds the block
    // entity's menu here, so the client's screen is the one this server's slots belong to (#1098).
    // The pointer calls are the menu's, so this server answers them itself: a click is applied to
    // this server's own menu, and a carried stack only the client knows would not be the one the
    // click uses.

    /**
     * Opens the player's own inventory on the client of the player who started the run, whose own
     * inventory it is (#1094).
     *
     * <p>The menu this server has open is closed first, so both sides are on the player's own
     * inventory, window 0, by the time the client's screen is up: a press there carries window 0,
     * which this server only accepts as its own player's inventory menu.
     */
    @Override
    public void openInventory(Object playerObj) {
        GrugLinkArms.applyTo(playerObj, PlayerEntity.class, GrugServerRun::closeOpenMenu);
        screens.openInventory();
    }

    /**
     * Closes the menu this server has open, which this server's half of closing the joined client's
     * screen: {@code closeMenu} sends the packet that client closes it with. The client is then
     * asked to close its own screen too (#1094), because the screen call is the client's and a
     * client that closed its screen itself (Escape, say) has already sent this server the packet
     * that empties the menu. One client serves the whole run, so a screen a test opened outlives
     * it, and a capture test that follows a GUI test would otherwise take a frame of the panel
     * rather than of the world (#418).
     */
    @Override
    public void closeOpenScreenForTest() {
        GrugLinkArms.applyTo(testPlayer(), PlayerEntity.class, GrugServerRun::closeOpenMenu);
        screens.closeScreen();
    }

    /**
     * Pressed on the client's screen, by the client of the player who started the run (#1094).
     *
     * <p>The screen is the block entity's menu, which this server built in {@code GUI.open} under
     * the window id it sent to that client, so the click packet the press sends names this server's
     * menu and lands in this server's slots. It is applied by {@link
     * GrugControlServer#applyClientWork} on a later tick, never inside this call, because the
     * server thread is frozen here and cannot read it.
     */
    @Override
    public boolean clickScreen(double x, double y, double button) {
        return screens.clickScreen(x, y, (int) button);
    }

    /**
     * Sets the carried stack this server's next click uses, and tells the client, so a frame it
     * draws and a click it predicts both agree with it (#1094).
     */
    @Override
    public void setCarriedItem(Object itemObj) {
        GrugLinkArms.deliverOrReport(
                testPlayer(),
                "TestTickContext.set_carried_item: There is no player to set a cursor on.",
                ServerOrnitheAdapter::reportFailure,
                playerObj -> setCursor((PlayerEntity) playerObj, (Item) itemObj));
    }

    @Override
    void putCursorStack(PlayerEntity player, ItemStack stack) {
        player.inventory.setCursorItem(stack);
        GrugServerRun.sendCursor(player);
    }

    private static void setCursor(PlayerEntity player, Item item) {
        player.inventory.setCursorItem(new ItemStack(item));
        GrugServerRun.sendCursor(player);
    }

    /** Clears the carried stack, and the client's copy of it (#1094). */
    @Override
    public void deleteCarriedItem() {
        GrugLinkArms.deliverOrReport(
                testPlayer(),
                "OverlayClickContext.delete_carried_item: There is no player to clear a cursor"
                        + " on.",
                ServerOrnitheAdapter::reportFailure,
                playerObj -> clearCursor((PlayerEntity) playerObj));
    }

    private static void clearCursor(PlayerEntity player) {
        player.inventory.setCursorItem(null);
        GrugServerRun.sendCursor(player);
    }

    /**
     * The screen calls this server makes, which its joined client performs: a server has no screen
     * of its own, so every one of them is a round trip to the client of the player who started the
     * run (#1094). A failure is a host function error, which fails the test.
     */
    private final GrugScreenCalls.Forwarded screens =
            new GrugScreenCalls.Forwarded(
                    GrugControlBeta::server, ServerOrnitheAdapter::reportFailure);

    /**
     * The camera reads this server makes, which its joined client answers with its own camera: a
     * dedicated server has none, so a test that asserts where the client draws from asks there
     * (#1161). A failure is a host function error, which fails the test.
     */
    private final GrugTestCamera.Forwarded camera =
            new GrugTestCamera.Forwarded(
                    GrugControlBeta::server, ServerOrnitheAdapter::reportFailure);

    /**
     * Whether a travel has left the joined client somewhere the next test would inherit: its
     * respawn replaces the player, and the restore's teleport can still be in flight when the next
     * test starts (#2242). Only a test that travelled sets this, and a later travel that fails
     * leaves an earlier one's restore pending rather than clearing it.
     */
    private boolean travelRestorePending;

    /**
     * The saved-number reads this server makes, which its joined client answers from its own copy
     * of the block entity: a dedicated server holds the simulated copy, not the one the client's
     * frame pass reads (#1162).
     */
    private final GrugClientSavedNumbers.Forwarded savedNumbers =
            new GrugClientSavedNumbers.Forwarded(
                    GrugControlBeta::server, ServerOrnitheAdapter::reportFailure);

    /**
     * The light comparisons this server makes, which its joined client answers from its own copy of
     * the section: a dedicated server holds the simulated copy, not the one the client's frame pass
     * bakes the room from (#1240).
     */
    private final GrugClientLight.Forwarded clientLight =
            new GrugClientLight.Forwarded(
                    GrugControlBeta::server, ServerOrnitheAdapter::reportFailure);

    /**
     * The overlay reads this server makes, which its joined client answers about the frame it
     * draws: an overlay belongs to a client's frame pass, so a server never records one (#1099). A
     * failure is a host function error, which fails the test.
     */
    private final GrugOverlayCalls.Forwarded overlays =
            new GrugOverlayCalls.Forwarded(
                    GrugControlBeta::server, ServerOrnitheAdapter::reportFailure);

    /**
     * The mining crack and the client resource files of a hot reload, which the joined client
     * answers from its own world and its own mods directory (#1040): the crack is its frame pass's,
     * and a texture is read by the client alone.
     */
    private final GrugClientTestCalls.Forwarded clientTestCalls =
            new GrugClientTestCalls.Forwarded(
                    GrugControlBeta::server, ServerOrnitheAdapter::reportFailure);

    @Override
    public GrugClientTestCalls.Forwarded forwardedClientTestCalls() {
        return clientTestCalls;
    }

    /**
     * Reports a failed call of the joined client as a host function error, which fails the test.
     */
    @GrugGenerated(
            "a call fails only when the joined client cannot answer it or refuses it, which a"
                    + " passing run never has")
    private static void reportFailure(String message) {
        Grug.hostFunctionErrorHappened(Grug.statePtr, message);
    }

    @Override
    public Object getLevel() {
        return MinecraftServerInstance.get().getWorld(0);
    }

    @Override
    public String levelName(Object levelObj) {
        return OrnitheAdapter.levelNameOf((World) levelObj);
    }

    /**
     * The first player who joined.
     *
     * <p>A server has no local player, so a test that wants one to build fixtures around and to
     * right-click with has to be given one of the connected players. Which one does not matter: the
     * tests share one world, and they are told to build in bands above the origin rather than at a
     * player, so the choice only decides whose position {@code TestTickContext.get_origin} reports.
     * The inherited {@code testPlayerEye} and {@code getTestOrigin} both go through this answer, so
     * choosing the player here is all a server has to do. See #188.
     */
    @Override
    public Object testPlayer() {
        // Deliberately not List<ServerPlayerEntity>. Fabric Loader will not define a class the game
        // marked server-only in a client, so any reference the verifier has to resolve here would
        // break every client. A local variable's type argument is erased and so would survive, but
        // it promises a type the runtime cannot hand over: the next loop or cast written in this
        // method would break the client, and nothing at the call site would say why.
        // The player who started the run, when one has: forwarded calls use their screen (#1040).
        return GrugControlBeta.server()
                .runPlayer(
                        starter -> GrugControlBeta.starterPlayer(),
                        () -> {
                            List<?> players = MinecraftServerInstance.get().playerManager.players;
                            return players.isEmpty() ? null : players.get(0);
                        });
    }

    /**
     * The number the server player's dimension holds, which follows a travel. The world {@link
     * #getLevel()} answers is world 0 whatever dimension the player is in.
     */
    @Override
    public String testPlayerDimension() {
        return GrugLevelKey.ofNumber(((PlayerEntity) testPlayer()).dimension);
    }

    /**
     * Whether the server's operator list holds the player, which is the game's own check: {@code
     * PlayerManager.isOp} lower-cases the name and looks it up in the set {@code ops.txt} fills
     * (#1331). A dedicated server has no singleplayer owner, so the list is the whole answer.
     */
    @Override
    public boolean isOperator(Object playerObj) {
        return MinecraftServerInstance.get().playerManager.isOp(((PlayerEntity) playerObj).name);
    }

    /** Adds the player to the server's operator list, which the game saves to {@code ops.txt}. */
    @Override
    public void makeOperator(Object playerObj) {
        MinecraftServerInstance.get().playerManager.addOp(((PlayerEntity) playerObj).name);
    }

    /**
     * Removes the player from the server's operator list, which the game saves to {@code ops.txt}.
     */
    @Override
    public void removeOperator(Object playerObj) {
        MinecraftServerInstance.get().playerManager.removeOp(((PlayerEntity) playerObj).name);
    }

    /**
     * Right-clicks a block on this server's own world, so a server-run test's click lands in the
     * world the test reads (#1090).
     *
     * <p>A forwarded click would deadlock: the client's interaction manager sends a use packet the
     * server thread is blocked inside this call and so cannot process. So the click is made here
     * instead, through the same {@code ServerPlayerInteractionManager.useBlock} the game's own
     * server calls when a client's use packet arrives. Asking it rather than calling the block's
     * {@code use} and the held item's {@code useOn} in that order here is what lets a vanilla block
     * answer: a chest opens through its own {@code use}, which sends this player the game's
     * container screen, and a chest with a solid block above it stays shut because the game's rule
     * says so (#1388).
     *
     * <p>The face is the one a ray from the test player's eye to the block's centre enters, which
     * is the face the player sees of it: the top of a block below the eye, the bottom of one above
     * it, and the side facing the player of one at its level. The client path asks {@link
     * GrugUseBlockFace} with the same eye, so both sides click the same face for the same fixture
     * (#1106). This generation's {@code Block.use} takes no face, so it is the held item's {@code
     * useOn} that sees it.
     */
    @Override
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        GrugLinkArms.deliverOrReport(
                (PlayerEntity) testPlayer(),
                "TestTickContext.use_block: There is no player to right-click with.",
                ServerOrnitheAdapter::reportFailure,
                player -> useBlockAs(world, player, x, y, z));
    }

    private void useBlockAs(World world, PlayerEntity player, double x, double y, double z) {
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);

        // World.getBlock() hands back a block id rather than a Block in this generation, and 0 is
        // air. A click names a block, so a position with none is a mistake in the test rather than
        // a click on nothing.
        if (world.getBlock(blockX, blockY, blockZ) <= 0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block: There is no block at "
                            + blockX
                            + ", "
                            + blockY
                            + ", "
                            + blockZ
                            + ".");
            return;
        }

        ((ServerPlayerEntity) player)
                .interactionManager.useBlock(
                        player,
                        world,
                        player.inventory.getSelectedItem(),
                        blockX,
                        blockY,
                        blockZ,
                        GrugUseBlockFace.face(testPlayerEye(player), blockX, blockY, blockZ));
    }

    /** Asked of the client of the player who started the run, with the world frozen (#1040). */
    @Override
    public boolean hasSound(String path) {
        return GrugLinkArms.callOrReport(
                () -> GrugControlBeta.server().hasSound(path),
                "has_sound: ",
                false,
                ServerOrnitheAdapter::reportFailure);
    }

    /** Played by the client of the player who started the run, which owns the sound engine. */
    @Override
    public void playUiSound(String path, double volume, double pitch) {
        GrugLinkArms.runOrReport(
                () -> GrugControlBeta.server().playUiSound(path, volume, pitch),
                "play_ui_sound: ",
                ServerOrnitheAdapter::reportFailure);
    }

    /**
     * Forwards the capture to the joined client of the player who started the run and waits for the
     * answer with the world frozen (#1040, option A). Arguments are checked first, as on a client.
     */
    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        String bad = GrugScreenshots.rectangleProblem(x1, y1, x2, y2);
        if (bad != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.capture: " + bad);
            return null;
        }
        try {
            return GrugControlBeta.server()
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
     * Whether the joined client's copy holds the light this server's world has in the section the
     * position falls in (#1240). The client's light is the copy its frame pass draws, and this
     * server cannot read it, so the answer is the client's own fingerprint compared with this
     * server's. A server with no starter has no client frame to protect and answers true, as {@link
     * #isWorldSettled} does.
     *
     * <p>No light-engine gate is needed here: this version computes its light on the server tick,
     * so the tick that placed the test's blocks has already worked it out, and the client's own
     * frame settles its copy.
     */
    @Override
    public boolean lightApplied(double x, double y, double z) {
        Object level = getLevel();
        return GrugLinkArms.ifHereElse(
                GrugLinkArms.bothHere(
                        GrugLinkArms.known(level), GrugControlBeta.server().hasStarter()),
                true,
                () -> clientLightApplied(x, y, z, (World) level));
    }

    private boolean clientLightApplied(double x, double y, double z, World world) {
        long simulated =
                GrugLightSync.lightFingerprint(
                        ((int) Math.floor(x)) >> 4,
                        ((int) Math.floor(y)) >> 4,
                        ((int) Math.floor(z)) >> 4,
                        (lightX, lightY, lightZ) ->
                                world.getLight(LightType.BLOCK, lightX, lightY, lightZ),
                        (lightX, lightY, lightZ) ->
                                world.getLight(LightType.SKY, lightX, lightY, lightZ));
        return clientLight.lightApplied(x, y, z, simulated);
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

    /** This server forwards a test's client-only calls to the player who started the run. */
    @Override
    public boolean forwardsClientCalls() {
        return true;
    }

    /** Whether the joined client of the player who started the run has a screen open (#1094). */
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
     * Ready once the world around the player is loaded, the player is out of any block and the
     * player has landed. The test origin is read from the player's position, and a player still
     * falling when the first test starts gives an origin whose height differs from run to run,
     * which put one test's blocks above the world's height (#1052).
     *
     * <p>{@code onGround} alone is not enough: the server copies it from the client's movement
     * packets, and a client that fell through the terrain while its chunks were arriving reports a
     * position a fraction of a block inside the ground, which the server accepts because the box
     * its collision check tests is contracted by 0.0625. From there the client's own collision
     * never reports support, so the wait timed out with the client in the world and the run already
     * started (#1095). {@link GrugPlayerFloor#mayStart} is that rule, and every dedicated-server
     * loader asks it, so the five cannot drift apart (#1136). The ground is the shape's top, not
     * the block's top, so a player standing on a slab at 70.5 is ready rather than read as half a
     * block inside it (#1102).
     */
    @Override
    public boolean isWorldReady(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        return GrugLinkArms.ifHere(
                super.isWorldReady(playerObj),
                () ->
                        GrugPlayerFloor.mayStart(
                                solidBlocks(getLevel()),
                                player.x,
                                feetY(player),
                                player.z,
                                player.onGround));
    }

    /**
     * The collision shapes of a level's blocks, as {@link GrugPlayerFloor} reads them: the top of
     * the highest box that covers the player's own point, which is what the game's own collision
     * meets there. A slab's floor is half a block below its block top, a stair's lower step is not
     * its upper one, and a block with no collision box at all, such as a torch or a plant, is not a
     * floor (#1102).
     */
    @SuppressWarnings("rawtypes")
    public static GrugPlayerFloor.BlockSource solidBlocks(Object levelObj) {
        World world = (World) levelObj;
        return (x, y, z, pointX, pointZ) -> {
            Block block = GrugLinkArms.tableEntry(Block.BY_ID, world.getBlock(x, y, z));
            if (block == null) {
                return GrugPlayerFloor.BlockSource.NO_COLLISION;
            }
            // The game's own query, which adds every box at the position that meets the given box,
            // so a shaped block answers the box the player's own column is in rather than its full
            // cube. The box is a thin column through the block at the player's point.
            Box point =
                    Box.of(
                            pointX - POINT_EDGE,
                            y,
                            pointZ - POINT_EDGE,
                            pointX + POINT_EDGE,
                            y + 1.0,
                            pointZ + POINT_EDGE);
            ArrayList boxes = new ArrayList();
            block.addCollisions(world, x, y, z, point, boxes);
            double top = GrugPlayerFloor.BlockSource.NO_COLLISION;
            for (Object boxObj : boxes) {
                top = Math.max(top, ((Box) boxObj).maxY - y);
            }
            return top;
        };
    }

    /**
     * Keeps the block at the player's feet when it is a collision shape, because that shape's top
     * is the surface the hold puts the player on: a slab at 70 stops the feet at 70.5, so clearing
     * it would drop them onto the room's stand block at 70 by the missing half block (#1102). A
     * block with no collision shape, such as a plant, water or a wall torch, is cleared as on every
     * other loader.
     */
    @Override
    protected boolean keepsFeetBlock(PlayerEntity player) {
        return GrugPlayerFloor.hasCollisionAt(
                solidBlocks(getLevel()), player.x, feetY(player), player.z);
    }

    /**
     * Asks the client of the player who started the run whether it has drawn the server's world,
     * with the world frozen, and answers the same to the test (#1086). A server on its own is
     * settled as soon as a test asks, because no client frame or block packet is owed to anyone;
     * that is also the answer when no client has started a run.
     *
     * <p>A region packet still owed to the joined client is not settled, and neither is the poll
     * that only arms its send: the region is what marks the client's sections dirty, so a capture
     * taken before it reads a mesh baked from the light before it. While one is owed the poll asks
     * the client, because its answer is what says the client has drained the light of the block
     * changes it was sent, and only then is the region cut and sent. The poll that sends or arms it
     * answers false, and the next one asks the client again at the revision the send made (#1392,
     * #1161, #1956).
     *
     * <p>A poll is one question, not a guarantee: the client lights a block change from that change
     * alone as it arrives, and a region sent before that relight drains is replaced by the field
     * the drain computed. A test that needs the client to have a change therefore asks until it
     * answers true (#1502).
     */
    @Override
    public boolean isWorldSettled() {
        return GrugLinkArms.ifHereElse(
                GrugControlBeta.server().hasStarter(), true, this::pollClientSettled);
    }

    private boolean pollClientSettled() {
        boolean owed = lightResend.pending();
        // A client that refuses the question fails the test and settles the poll.
        boolean clientSettled =
                GrugLinkArms.callOrReport(
                        () -> GrugControlBeta.server().worldSettled(),
                        "TestTickContext.world_settled: ",
                        true,
                        ServerOrnitheAdapter::reportFailure);
        if (owed) {
            // The joined client's own settle drains the light of the changes it was sent. A region
            // sent before that drain is lit away by it, leaving the client with the field the drain
            // computed rather than the swept one, which the two never agree on (#1956). So the
            // region goes out only once the client answers settled, and the poll that arms or
            // sends it answers false.
            GrugLinkArms.runIf(clientSettled, this::resendLight);
            return GrugRenderSettle.serverSettled(clientSettled, true);
        }
        return GrugRenderSettle.serverSettled(clientSettled, false);
    }

    /**
     * The blocks a test placed, whose light the joined client lights for itself and so can light
     * differently from this server's engine (#1092). See {@link GrugLightResend}.
     */
    private final GrugLightResend lightResend = new GrugLightResend();

    /** A block placed here also owes the joined client the light around it. */
    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        super.placeBlock(levelObj, x, y, z, blockName);
        lightResend.noteBlock((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    /**
     * Sends the joined client this server's light for the blocks a test changed, once the tick that
     * changed them has been flushed to it, and answers whether it did.
     *
     * <p>This version's client lights a block-change packet from that change alone, while a chunk
     * region packet carries the server's own light, so a room that touches a chunk with few blocks
     * left that chunk's light a level off the server's, which the client-only run's golden does not
     * show. The region packet is the one carrier of light this version has, so the settle wait
     * sends it once the client has drained the light of those changes: the poll that sends it
     * answers false, and the send moves the world revision, so the next poll asks a client that has
     * the region. See {@link GrugLightResend} and #1092, #1956.
     */
    private boolean resendLight() {
        List<int[]> regions = lightResend.due();
        if (regions.isEmpty()) {
            return false;
        }
        PlayerEntity starter = GrugControlBeta.starterPlayer();
        World world = (World) getLevel();
        return GrugLinkArms.ifHereElse(
                GrugLinkArms.bothHere(GrugLinkArms.known(starter), GrugLinkArms.known(world)),
                false,
                () -> sendRegions(starter, world, regions));
    }

    private boolean sendRegions(PlayerEntity starter, World world, List<int[]> regions) {
        // The placements left the field their order made, which differs from the one the final
        // blocks define and from the client-only run's, so it is recomputed before it is sent.
        for (int[] box : lightResend.lastBoxes()) {
            relightRoom(
                    world,
                    box[0],
                    Math.max(box[1], 0),
                    box[2],
                    box[3],
                    Math.min(box[4], 127),
                    box[5]);
        }
        for (int[] region : regions) {
            // A chunk this server never loaded is an empty one with no block array, which a region
            // packet cannot be made of, and the client holds no light for it either.
            GrugLinkArms.deliverIf(
                    GrugLinkArms.known(world.getChunk(region[0] >> 4, region[2] >> 4).blocks),
                    region,
                    present -> sendRegion(starter, world, present));
        }
        // The region changed the copy of the world the client shows, so the revision a settle
        // answer belongs to moves with it: an answer the client gave before the send is not
        // reused for the world after it (#1161).
        GrugWorldRevision.bump();
        return true;
    }

    private static void sendRegion(PlayerEntity starter, World world, int[] region) {
        ((ServerPlayerEntity) starter)
                .networkHandler.sendPacket(
                        new WorldChunkPacket(
                                region[0], region[1], region[2], region[3], region[4], region[5],
                                world));
        resendSavedData(world, (ServerPlayerEntity) starter, region);
    }

    /**
     * Sends the saved data of every grug block entity the region holds, because the client drops
     * its block entities in a region a chunk region packet covers and makes empty ones on the next
     * read, and this version's region packet carries no tile entity data. Without it a number a
     * script saved before the resend is never seen by the client again (#1040).
     */
    private static void resendSavedData(World world, ServerPlayerEntity player, int[] region) {
        for (int x = region[0]; x < region[0] + region[3]; x++) {
            for (int y = region[1]; y < region[1] + region[4]; y++) {
                for (int z = region[2]; z < region[2] + region[5]; z++) {
                    BlockEntity entity = world.getBlockEntity(x, y, z);
                    if (entity instanceof GrugBlockEntity) {
                        player.networkHandler.sendPacket(
                                new GrugSavedDataPacket((GrugBlockEntity) entity, true));
                    }
                }
            }
        }
    }

    /**
     * The room's light as a dedicated server owes it: both fields swept to the one the blocks
     * define, with no renderer to rebuild, since this server's own frames are none. The joined
     * client's copy is made from the region packets this sweep's light is sent in, which the client
     * applies by marking the sections they cover. See {@link OrnitheRoomLight}.
     *
     * <p>This override is also what keeps this server off {@link OrnitheRoomRemeshClient}: the base
     * class's {@code relightRoom} is the only caller of the client's rebuild, and a virtual call
     * from this class reaches this method instead, so the client class is never loaded here and the
     * loader's refusal to define it in a server process never comes up.
     */
    @Override
    public void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        OrnitheRoomLight.settle((World) levelObj, minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * Brings the room's light to the one field its blocks define, whatever rooms were built before
     * it, before the light is sent to the joined client.
     */
    private static void relightRoom(
            World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        OrnitheRoomLight.settle(world, minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** The server has no frames, so there is nothing to forget. */
    @Override
    public void forgetSettledFrames() {}

    /**
     * Drops a give the joined client sent for the test that just ended, so the next test starts
     * with the inventory its reset cleared rather than an item that give added (#1144). The queue
     * lives in core's server, and only this loader holds that server.
     */
    @Override
    public void forgetQueuedGivesForTest() {
        GrugControlBeta.server().forgetQueuedGives();
    }

    /**
     * The feet are the bottom of the bounding box, rounded to a millionth to shed the arithmetic's
     * last bits: the server's player keeps the feet in {@code y}, so the client's eye offset built
     * the test room's floor a block and a half too low and dropped the player out of the world
     * (#163). A client's box is not used because it sits {@code ySize} above the feet for a few
     * ticks after a step-up, a respawn or a teleport.
     */
    @Override
    protected double feetY(PlayerEntity player) {
        return Math.rint(player.shape.minY * 1e6) / 1e6;
    }

    /**
     * The eye the room was built around: {@link #feetY} is the floor's anchor, and this server's
     * player keeps the feet in {@code y} while the client keeps the eye there, so reading {@code y}
     * directly named a camera one eye height below the joined client's (#1178). The room build is
     * unchanged, since this only adds the eye above the same anchor.
     */
    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        return GrugTestOrigin.eyeOfFeet(player.x, feetY(player), player.z);
    }

    /**
     * Moves this server's copy of the test player to the feet position when the server has that
     * chunk, through the teleport the run's floor hold uses, so the joined client's camera follows
     * (#1040). The move tolerance is armed first, because a client at the test speed can still have
     * moves in flight from where it was (#2407). False when there is no player, no world or the
     * chunk is not loaded, which the caller reports without moving anyone: a teleport into a chunk
     * the joined client has not received crashes this generation of the game.
     */
    @Override
    public boolean setPlayerPositionForTest(double x, double y, double z) {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (!GrugTestPlayerMove.canMoveTo(
                player,
                (World) getLevel(),
                world -> world.isChunkLoaded((int) Math.floor(x), 64, (int) Math.floor(z)))) {
            return false;
        }
        armServerTeleport(player);
        GrugServerRun.moveToFeet(player, x, y, z);
        GrugTestState.playerMovedTo(x, y, z);
        return true;
    }

    /**
     * Test only: moves this server's copy of the test player into the named dimension through the
     * game's own dimension travel, which keeps the same player object and sends the respawn packet
     * the joined client follows (#2158). Beta 1.7.3 numbers its dimensions and ships only the
     * overworld and the nether, and its travel toggles between the two, so the player's number is
     * set to the opposite first and the game's toggle then lands on the target. False for the end
     * or any other key.
     *
     * <p>A joined client replaces its player at the destination's world spawn, and the chunks it
     * needs follow in packets the server sends between ticks. The travel therefore does not answer
     * until that client holds the blocks at the player's feet, or a later test acts on a client
     * still showing the level it left (#2242). The move packets the respawn queues are answered
     * with the destination by {@link GrugServerTravelArmed} until the client reaches it, because
     * this generation's handler kicks a move that is far from the teleport target (#2273); a travel
     * that returns false or throws disarms that tolerance again.
     */
    @Override
    public boolean setDimensionForTest(String dimension) {
        return travelToDimensionForTest(dimension, "TestTickContext.set_dimension");
    }

    @Override
    public boolean setDimensionForTest(String dimension, String caller) {
        return travelToDimensionForTest(dimension, caller);
    }

    @GrugGenerated("the no-player arm: a run that switches a player has one joined")
    private boolean travelToDimensionForTest(String dimension, String caller) {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse(dimension);
        if (parsed == null
                || !parsed.numbered()
                || (parsed.number() != 0 && parsed.number() != -1)) {
            return false;
        }
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) {
            return false;
        }
        int target = parsed.number();
        if (player.dimension == target) {
            return true;
        }
        boolean travelled = false;
        try {
            armServerTeleport(player);
            player.dimension = target == 0 ? -1 : 0;
            // The game sets this cooldown to 10 before its own travel, and without it the arrival
            // portal starts its eighty-tick return countdown, because this travel was not the
            // portal's own. The countdown is refreshed on every tick the player stands in a portal,
            // so the cooldown holds for as long as a test works at the destination (#2411).
            player.portalCooldown = 10;
            MinecraftServerInstance.get()
                    .playerManager
                    .changeDimension((ServerPlayerEntity) player);
            if (player.dimension != target) {
                return false;
            }
            travelled = awaitClientDestinationInWait(player, target, false, caller);
            // A later travel that fails must not drop an earlier one's pending restore: that
            // restore's client is still where its respawn left it, and the cleanup has to wait
            // for it (#2242).
            travelRestorePending |= travelled;
            return travelled;
        } finally {
            // A travel that failed before the client reached the destination would otherwise leave
            // the handler answering far moves for a travel nothing is waiting on. The condition is
            // disarmUnless, so the successful exit leaves the tolerance armed for the burst.
            boolean arrived = travelled;
            GrugLinkArms.applyTo(
                    player,
                    ServerPlayerEntity.class,
                    joined ->
                            ((GrugServerTravelArmed) joined.networkHandler)
                                    .grug$disarmDimensionTravel(arrived));
        }
    }

    /**
     * Arms the move tolerance for one server teleport of the joined test player.
     *
     * <p>A dimension travel, the runner's snap before a test, its restore after one and a test's
     * own position move are the same situation from the handler's side: the server's position
     * changes at once while the moves the client had already sent keep arriving against the old
     * one. A joined client at the test speed has that burst in flight when the teleport lands, and
     * it is farther than the game's limit from the position the handler now knows, so the game
     * kicks (#2407). The guard answers it with the teleport's destination and disarms itself on its
     * budget and calm run, so a snap or restore needs no wait and no failure path, and a real
     * desync still kicks.
     */
    private void armServerTeleport(PlayerEntity player) {
        GrugLinkArms.applyTo(
                player,
                ServerPlayerEntity.class,
                joined -> ((GrugServerTravelArmed) joined.networkHandler).grug$armServerTeleport());
    }

    /**
     * Waits until the joined client holds the destination's blocks at the player's feet and its
     * player is there, sending the chunks under the player's box first because the server's own
     * pending-chunk send runs between ticks and this wait holds the tick (#2242).
     *
     * <p>The ask carries three blocks of each column under the player's box, through the same
     * checksum a client-only settle uses ({@link GrugBlockRegion}): an unreceived chunk answers
     * absent, so the wait ends only once the client's copy is the server's. The client's own player
     * must also be at the server's eye and stay there across two polls, each taken after the client
     * has drawn a new frame, so a client still moving through the destination does not end the wait
     * early. A server with no starter has no client to wait for. One deadline bounds both waits,
     * and the test then fails with the reason rather than skipping the arm as a host that cannot
     * travel.
     *
     * <p>The restore after a travel uses the same wait for the position it puts the player in, with
     * {@code resendTeleport}: the client lost its copy of that level with the respawn and can
     * already have fallen through it by the time the chunk arrives, so the position has to be sent
     * again after the ground is there. A travel's client can have fallen too, so there the position
     * is sent again once its camera is read below the server's eye. Not on every poll: each one
     * queues a move from the client, and a test that travels several times was kicked for them. A
     * player on a chunk edge needs both chunks: with one, the client can be pushed off the part it
     * holds and fall out of the world (#3239).
     *
     * <p>The ask carries the blocks, so it tells an answer that is still draining from one whose
     * blocks differ from this server's. The second has drawn its frames, so the chunk is sent again
     * from this server's copy rather than waited on: a block the client lost or had overwritten
     * does not repair itself, and the wait would otherwise fail at its deadline (#1664).
     *
     * <p>{@code caller} names the call the wait belongs to, so a timeout says which one did not
     * arrive.
     */
    @GrugGenerated(
            "the timeout arm: a healthy client holds the destination's blocks within a few frames")
    private boolean awaitClientDestination(
            PlayerEntity player, int target, boolean resendTeleport, String caller) {
        if (!GrugControlBeta.server().hasStarter()) {
            return true;
        }
        ServerWorld destination = MinecraftServerInstance.get().getWorld(target);
        int feet = (int) Math.floor(player.shape.minY);
        GrugBlockRegion region = new GrugBlockRegion();
        Map<Long, int[]> chunks = new LinkedHashMap<>();
        for (int[] column : GrugPlayerFloor.footprintColumns(player.x, player.z)) {
            int chunkX = column[0] >> 4;
            int chunkZ = column[1] >> 4;
            chunks.put((long) chunkX << 32 | (chunkZ & 0xffffffffL), new int[] {chunkX, chunkZ});
            region.note(column[0], feet - 1, column[1]);
            region.note(column[0], feet, column[1]);
            region.note(column[0], feet + 1, column[1]);
        }
        // A server without a chunk cannot be what the client is waiting for, and its blocks would
        // all read as air.
        for (int[] chunk : chunks.values()) {
            if (destination.getChunkAt(chunk[0], chunk[1]).blocks == null) {
                reportFailure(
                        caller + ": the destination has no blocks at the player's" + " column");
                return false;
            }
        }
        ServerPlayerEntity joined = (ServerPlayerEntity) player;
        // The respawn replaced the client's level, and the server's own chunk loads run between
        // ticks, which this wait holds. The load makes each chunk exist in the client's copy, and
        // the region packet then fills it with this server's blocks.
        for (int[] chunk : chunks.values()) {
            joined.networkHandler.sendPacket(new LoadWorldChunkPacket(chunk[0], chunk[1], true));
            sendDestinationRegion(joined, destination, chunk[0], chunk[1]);
        }
        String ask = region.ask((bx, by, bz) -> destination.getBlock(bx, by, bz), (cx, cz) -> true);
        // A respawned client starts its player at the destination's spawn point and moves it to
        // the teleport target when the game applies the move, which can land a tick or two after
        // it holds the blocks, and a respawn can replace the player once more after that. The next
        // test's room is built around the server's player, so the wait also holds the client's
        // player there, or the room is built where the client is not (#2242).
        Vec3 eye = testPlayerEye(player);
        // One deadline covers the blocks and the player: a dead client spends the wait on one of
        // them, not twenty seconds on each.
        long deadline = System.nanoTime() + DESTINATION_TIMEOUT_NANOS;
        // The chunk packet above makes the client hold this chunk's blocks, and its block entities
        // with no saved data, while this server's record of what it sent still says the client has
        // the data: the respawn replaced the client's copy of the level, and this packet is not the
        // game's own chunk send, which carries each grug block entity's data beside it. Resend the
        // chunk's data, tagged, and wait for the client's own answer that it applied the last one
        // (#2306). The resend waits for the settle answer below, because a packet that reaches the
        // client before it has built the chunk is dropped as one for a block that reads as air
        // there.
        boolean savedDataSent = false;
        long savedDataTarget = 0;
        boolean savedDataWaiting = false;
        // The camera of the previous sample. A single read can catch the client between two
        // positions, so the wait answers only after two samples agree on one. Each sample is read
        // at its own settle generation: the new revision makes the client forget the frames it
        // has counted, and a generation answers settled only after the two idle frames that follow
        // it, so the camera of a later generation is drawn after the previous sample. The polls
        // that wait for that answer keep the revision, so the count accumulates instead of being
        // forgotten again each poll, and a client drawing fewer than two frames between two polls
        // still settles (#2242).
        Vec3 previous = null;
        long previousGeneration = Long.MIN_VALUE;
        long generation = Long.MIN_VALUE;
        boolean sampleOpen = false;
        while (true) {
            // No request starts after the deadline. A client that stopped answering already spent
            // one request's timeout, and a second request would hold the server tick past it.
            if (System.nanoTime() >= deadline) {
                break;
            }
            if (resendTeleport) {
                // The restore's first teleport may have landed before the chunk did, leaving the
                // client falling through a level it does not hold; sending the position again
                // after the ground is there puts it back on it (#2242).
                joined.networkHandler.teleport(
                        player.x, player.y, player.z, player.yaw, player.pitch);
            }
            if (GrugTestCamera.opensSettleGeneration(sampleOpen)) {
                GrugWorldRevision.bump();
                generation = GrugWorldRevision.current();
                sampleOpen = true;
            }
            GrugSettleState state = askSettled(ask, caller);
            if (state == null) {
                // The refusal is reported and the client is not answering, so another ask would
                // only spend a second timeout on it.
                return false;
            }
            if (state == GrugSettleState.BLOCK_MISMATCH) {
                // The client drew this generation's frames and its copy is still not this
                // server's, which no later ask repairs. The chunks go out again from this
                // server's copy; the next poll asks at the same generation, whose frames the send
                // makes busy again (#1664). A chunk packet leaves the client's block entities
                // empty, so the data this wait resent before is resent after the next settled
                // answer.
                for (int[] chunk : chunks.values()) {
                    sendDestinationRegion(joined, destination, chunk[0], chunk[1]);
                }
                if (savedDataSent) {
                    savedDataSent = false;
                }
                continue;
            }
            if (state != GrugSettleState.SETTLED) {
                // The client has not drawn this sample's two idle frames yet, so the next poll asks
                // at the same generation and the frames it has drawn keep counting. The world did
                // not move, so the previous sample still stands.
                continue;
            }
            if (!savedDataSent) {
                // Only now: the settle answer proves the client's copy holds this chunk's blocks,
                // so its block entities exist there and the resend below passes the packet's block
                // check. A resend sent with the chunk packets reaches the client before it has
                // built the chunk, where the block reads as air, so the packet is dropped and this
                // server's record still says the client has the data.
                for (int[] chunk : chunks.values()) {
                    savedDataTarget =
                            Math.max(
                                    savedDataTarget,
                                    resendChunkSavedData(destination, chunk[0], chunk[1]));
                }
                savedDataSent = true;
            }
            if (savedDataTarget > 0) {
                Double applied = askSavedDataApplied(caller);
                if (applied == null) {
                    // The refusal is reported, as a refused settle ask is.
                    return false;
                }
                if (applied < savedDataTarget) {
                    // The delayed queue still holds the resend, or the client has not handled it
                    // yet, so the next poll asks again. The deadline still bounds the wait.
                    savedDataWaiting = true;
                    continue;
                }
                savedDataWaiting = false;
            }
            // The settled answer took the rest of the budget, so the camera reads it would start
            // are after the deadline: fail the wait rather than begin them.
            if (System.nanoTime() >= deadline) {
                break;
            }
            Vec3 clientCamera = clientCamera();
            // A camera read at this generation is from a later client update than the previous
            // sample, which was read before this generation's revision was made (#2242).
            boolean laterUpdate = GrugTestCamera.laterUpdate(generation, previousGeneration);
            if (arrived(clientCamera, eye, previous, laterUpdate)) {
                return true;
            }
            if (!resendTeleport
                    && clientCamera != null
                    && eye.y() - clientCamera.y() > DESTINATION_EYE_TOLERANCE) {
                // The client fell before the ground arrived, and nothing else puts it back.
                joined.networkHandler.teleport(
                        player.x, player.y, player.z, player.yaw, player.pitch);
            }
            previous = clientCamera;
            previousGeneration = generation;
            // The sample is read, so the next one opens a generation the server has no settled
            // answer for: its camera has to come from the client after this one.
            sampleOpen = false;
        }
        // The host can travel (the chunk is sent above), so a client that still lacks it is a
        // harness failure, not a version without the dimension: fail the test instead of letting
        // it skip the arm and pass without having travelled. A missing saved value is named
        // separately, because it is the one the wait was added for and the position can already
        // be right (#2306).
        if (savedDataWaiting) {
            reportFailure(
                    caller
                            + ": the joined client did not apply the saved data"
                            + " of the destination's block entities within 20 seconds");
            return false;
        }
        reportFailure(
                caller
                        + ": the joined client did not reach the position the"
                        + " server holds within 20 seconds (server eye "
                        + eye.x()
                        + ", "
                        + eye.y()
                        + ", "
                        + eye.z()
                        + ", last client camera "
                        + (previous == null
                                ? "none"
                                : previous.x() + ", " + previous.y() + ", " + previous.z())
                        + ")");
        return false;
    }

    /**
     * Asks the joined client for the last saved-data sequence it applied to the world it is in, or
     * null when it refused, whose refusal is reported (#2306). The answer is a measurement, so it
     * rides the same call path as {@link #askSettled}.
     */
    private static Double askSavedDataApplied(String caller) {
        return GrugLinkArms.callOrReport(
                () -> GrugControlBeta.server().savedDataApplied(),
                caller + ": ",
                (Double) null,
                ServerOrnitheAdapter::reportFailure);
    }

    /**
     * Sends the joined client the saved data of every grug block entity in the chunk the wait just
     * sent, once the wait's settle answer proves the client holds that chunk, and answers the
     * sequence number the last packet carries, or 0 when the chunk holds none (#2306).
     *
     * <p>The wait sends one chunk packet for the player's column, which makes the client's block
     * entities in that chunk but leaves them empty: this version's chunk packet carries no tile
     * entity data. The game's own chunk send follows the packet with each block entity's update, so
     * the rest of the view distance gets its data that way, but this packet does not. The server's
     * record of what it sent still says the client holds the data, so no change is sent either, and
     * a block entity that was unchanged across the travel stays empty until a script happens to
     * save something.
     *
     * <p>Only this chunk is resent because it is the one the client is known to hold: a packet for
     * a chunk the client has not received is dropped for a block that reads as air there. Each
     * packet asks for the mesh again, as a region packet's own resend does, because the client
     * built that mesh from the blocks before this data arrived.
     */
    private static long resendChunkSavedData(ServerWorld world, int chunkX, int chunkZ) {
        long last = 0;
        WorldChunk chunk = world.getChunkAt(chunkX, chunkZ);
        for (Object value : new ArrayList<>(chunk.blockEntities.values())) {
            // A chunk holds the game's own block entities beside the grug ones, and only a grug
            // block entity has saved data to send.
            if (!(value instanceof GrugBlockEntity)) {
                continue;
            }
            long sequence = GrugSavedDataPacket.nextSequence();
            GrugServerRun.sendToWorld(
                    world, new GrugSavedDataPacket((GrugBlockEntity) value, true, sequence));
            last = sequence;
        }
        return last;
    }

    /**
     * Asks the joined client whether it holds {@code ask} at the settle generation the wait has
     * open, and answers its state, or null when the client refused the ask, whose refusal is
     * reported. The answer is settled only once the client has drawn that generation's two idle
     * frames, and an ask at a revision whose handshake the server remembered as unsettled always
     * reaches the client, so no poll can be answered from the memory without the client having
     * drawn a frame (#2242). A client whose frames are idle and whose blocks differ answers {@link
     * GrugSettleState#BLOCK_MISMATCH}, which the wait repairs by resending the chunk (#1664).
     */
    private static GrugSettleState askSettled(String ask, String caller) {
        return GrugLinkArms.callOrReport(
                () -> GrugControlBeta.server().worldSettledState(ask),
                caller + ": ",
                (GrugSettleState) null,
                ServerOrnitheAdapter::reportFailure);
    }

    /**
     * Sends the joined client this server's blocks for the chunk the travel wait is about, as the
     * region packet the client fills its copy from. The load has to reach the client before the
     * region that fills it, and both ride the connection's ordinary queue, which keeps their order:
     * the delayed chunk queue is a second list the writer drains, so a region there can overtake a
     * load waiting in the first.
     *
     * <p>The wait sends it once when it starts and again on every answer whose blocks differ from
     * this server's, which is a block the client lost or had overwritten (#1664).
     */
    private static void sendDestinationRegion(
            ServerPlayerEntity joined, ServerWorld destination, int chunkX, int chunkZ) {
        WorldChunkPacket chunk =
                new WorldChunkPacket(chunkX * 16, 0, chunkZ * 16, 16, 128, 16, destination);
        chunk.shouldDelay = false;
        joined.networkHandler.sendPacket(chunk);
    }

    /**
     * The joined client's own camera, which is its player's eye, or null when the client has no
     * player to read.
     */
    private Vec3 clientCamera() {
        return camera.camera();
    }

    /**
     * Whether the joined client has arrived where the server's player is: its camera is within a
     * block of the server's eye and the previous sample found the same position, so a client still
     * moving through the level does not end a wait early. The rule is core's and its unit test
     * covers every arm; a travel only supplies its own loose destination bound, the tight bound two
     * samples must agree within, and whether this sample is from a later client update.
     */
    private static boolean arrived(Vec3 camera, Vec3 eye, Vec3 previous, boolean laterUpdate) {
        return GrugTestCamera.arrivedAt(
                camera,
                eye,
                previous,
                laterUpdate,
                DESTINATION_EYE_TOLERANCE,
                GrugTestCamera.CAPTURE_EYE_TOLERANCE);
    }

    /**
     * How far the joined client's camera may sit from the server's player and still count as having
     * followed a travel: the client can land a fraction of a block from the teleport target while
     * the server's own player is not ticked during the wait, and the level it left is many blocks
     * away (#2242). A second poll then has to find the same camera, so a client still moving
     * through the destination does not end the wait early.
     */
    private static final double DESTINATION_EYE_TOLERANCE = 1.0;

    /**
     * How long a dimension travel waits for the joined client: the destination's blocks and player
     * during the travel, and the restored player before the next test.
     */
    private static final long DESTINATION_TIMEOUT_NANOS = 20_000_000_000L;

    /**
     * Snaps this server's copy of the test player to their block centre, so the room, origin and
     * fixtures land on the grid a client-only run's snap puts them on (#1161). The teleport is the
     * one the server run's floor hold uses, so the joined client's camera and view follow it, and
     * the move tolerance is armed first in case the client still has moves in flight (#2407).
     */
    @Override
    public void sendTestFloorToClient() {
        GrugServerRun.sendFloor((PlayerEntity) testPlayer());
    }

    @Override
    public void snapPlayerForTestOnServer() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        armServerTeleport(player);
        GrugServerRun.snapToBlockCentre(player);
    }

    /**
     * Puts this server's copy of the test player back where the snap found them, through the
     * teleport that carries the joined client's camera back too. The inherited answer restores a
     * client's own player and has none here, so a dedicated server has to restore its own copy. The
     * move tolerance is armed before the teleport, because a joined client at the test speed can
     * still have moves queued from the test that just ended (#2407).
     */
    @Override
    public void restorePlayerAfterTest() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        armServerTeleport(player);
        boolean restored = GrugServerRun.restoreTestPlayer(player);
        boolean wait = GrugTestPlayerDimension.restoreWaitNeeded(travelRestorePending, restored);
        // Cleared before the wait, so a wait that times out spends this test's one message and its
        // one timeout, and the next test does not pay for it again (#2302).
        travelRestorePending = false;
        if (wait) {
            awaitRestoredClient(player);
        }
    }

    /**
     * Waits until the joined client is back at the position the restore put the server's player, so
     * the next test's room is built around a player the client already has (#2242).
     *
     * <p>A travel's respawn replaced the client's player and its copy of the level, and the
     * restore's teleport alone can leave it falling through ground it no longer holds. The wait is
     * the destination's, for the position the restore put the server's player in: it sends the
     * chunk, requires the blocks and the camera, and sends the position again on every poll after
     * the ground is there. A client that never arrives fails after one deadline, as a dead client
     * does during the travel.
     */
    @GrugGenerated("the no-player arm: a traveling test has a joined client")
    private void awaitRestoredClient(PlayerEntity player) {
        if (player == null) {
            return;
        }
        // The wait holds this server's player still while the client falls, so a player saved on a
        // block the test removed gets that block first: the stand block the next room build puts
        // under them (GrugTestBox). The player stays at the saved height, so no later test starts
        // lower.
        double feet = feetY(player);
        double rest =
                GrugPlayerFloor.restingFeet(solidBlocks(player.world), player.x, feet, player.z);
        if (feet - rest > DESTINATION_EYE_TOLERANCE) {
            double standY = Math.floor(feet + GrugPlayerFloor.TOLERANCE) - 1;
            placeBlock(player.world, player.x, standY, player.z, "minecraft:stone");
        }
        awaitClientDestinationInWait(player, player.dimension, true, "The test runner");
    }

    /**
     * Runs a destination wait with the travel guard told it is waiting. The skip that follows is
     * defensive, for a loader whose connection is ticked during the wait: this loader's server
     * thread blocks inside {@link #awaitClientDestination}, so the client's moves drain only after
     * the wait and are counted then. {@link
     * net.grug.minecraft.grug.GrugTravelMoveGuard#calmMove(boolean)}'s positionless rule is the
     * whole fix for the false calm run (#2395, #2407), and the end of the wait still starts the run
     * afresh so the burst it leaves queued is what the run begins after.
     */
    @GrugGenerated("the no-handler arm: a travel has a joined client")
    private boolean awaitClientDestinationInWait(
            PlayerEntity player, int target, boolean resendTeleport, String caller) {
        GrugServerTravelArmed[] handler = {null};
        GrugLinkArms.applyTo(
                player,
                ServerPlayerEntity.class,
                joined -> handler[0] = (GrugServerTravelArmed) joined.networkHandler);
        if (handler[0] != null) {
            handler[0].grug$beginDimensionTravelWait();
        }
        try {
            return awaitClientDestination(player, target, resendTeleport, caller);
        } finally {
            if (handler[0] != null) {
                handler[0].grug$endDimensionTravelWait();
            }
        }
    }

    /** The world's own tick, as on the other loaders, so a test need not wait for the server. */
    @Override
    public int tickLevel(Object levelObj, int ticks) {
        return GrugServerRun.advance((World) levelObj, ticks);
    }

    /** The client's cap of ticks for one frame, which the server takes as extra ticks per tick. */
    @Override
    public double maxGameSpeed() {
        return CLIENT_TICKS_PER_FRAME;
    }

    @Override
    public boolean setGameSpeed(double speed) {
        GrugServerRun.setGameSpeed(GrugGameSpeed.wholeSteps(speed));
        return true;
    }

    /**
     * The server's own full removal, {@code World.removeEntityNow}, which takes the entity out of
     * the world's lists and then reaches {@code World.notifyEntityRemoved}: {@code
     * ServerWorld.notifyEntityRemoved} clears {@code entitiesById} there, and the world's entity
     * listener passes the removal to {@code EntityMap}. The inherited hand-rolled removal and the
     * explicit tracker calls this class used to make never reached the first of those, so the
     * server's entity-ID map kept every swept entity (#3056).
     */
    @Override
    protected void removeEntity(World world, net.minecraft.entity.Entity entity) {
        world.removeEntityNow(entity);
    }

    @Override
    protected void closeScreenOf(Object player) {
        ((ServerPlayerEntity) player).closeMenu();
    }

    /**
     * Sends the whole inventory after a give. The server's right-click handler holds back slot
     * updates while it runs the click, and records them as sent, so an item a click gives to
     * another slot than the hand would never reach the client (#3189).
     */
    @Override
    public void giveItemCountToPlayer(Object playerObj, Object itemObj, int count) {
        super.giveItemCountToPlayer(playerObj, itemObj, count);
        ServerPlayerEntity player = (ServerPlayerEntity) playerObj;
        player.setMenu(player.menu);
    }
}
