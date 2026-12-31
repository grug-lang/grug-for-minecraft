package net.grug.minecraft.forge1710;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.core.GrugClientSavedNumbers;
import net.grug.minecraft.core.GrugClientTestCalls;
import net.grug.minecraft.core.GrugControlServer;
import net.grug.minecraft.core.GrugOverlayCalls;
import net.grug.minecraft.core.GrugPlayerFloor;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugScreenCalls;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerDimension;
import net.grug.minecraft.core.GrugTestPlayerMove;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugUseBlockFace;
import net.grug.minecraft.forge1710.client.GrugContainer1710;
import net.grug.minecraft.forge1710.client.GrugScreenMessages1710;
import net.grug.minecraft.forge1710.control.GrugChannel1710;
import net.grug.minecraft.forge1710.control.GrugControl1710;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemView;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugTestState;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiLayoutCodec;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The adapter of a 1.7.10 dedicated server, whose test player is a joined client (#2438). The
 * server owns the world, the inventories and the containers. Whatever only a client has (its
 * screen, its frames, its sounds) is forwarded to the client of the player who started the run.
 */
public class ServerForge1710Adapter extends Forge1710Adapter {

    /** How thin the column is that asks which collision boxes cover the player's own point. */
    private static final double POINT_EDGE = 1e-9;

    private static final GrugTestPlayerSnap.ServerSave SNAP =
            new GrugTestPlayerSnap.ServerSave(Forge1710Adapter.START_X, Forge1710Adapter.START_Z);

    private final GrugScreenCalls.Forwarded screens =
            new GrugScreenCalls.Forwarded(
                    GrugControl1710::server, ServerForge1710Adapter::forwardedCallFailed);

    private final GrugTestCamera.Forwarded camera =
            new GrugTestCamera.Forwarded(
                    GrugControl1710::server, ServerForge1710Adapter::forwardedCallFailed);

    private final GrugClientSavedNumbers.Forwarded savedNumbers =
            new GrugClientSavedNumbers.Forwarded(
                    GrugControl1710::server, ServerForge1710Adapter::forwardedCallFailed);

    private final GrugOverlayCalls.Forwarded overlays =
            new GrugOverlayCalls.Forwarded(
                    GrugControl1710::server, ServerForge1710Adapter::forwardedCallFailed);

    private final GrugClientTestCalls.Forwarded clientTestCalls =
            new GrugClientTestCalls.Forwarded(
                    GrugControl1710::server, ServerForge1710Adapter::forwardedCallFailed);

    /** The id of the last container opened, which the server and its client name a window by. */
    private int windowId = 0;

    @GrugGenerated("a forwarded call fails only when the joined client cannot answer it")
    private static void forwardedCallFailed(String message) {
        Grug.hostFunctionErrorHappened(Grug.statePtr, message);
    }

    @Override
    public GrugClientTestCalls.Forwarded forwardedClientTestCalls() {
        return clientTestCalls;
    }

    @Override
    public boolean forwardsClientCalls() {
        return true;
    }

    /** The server jar's Block has no getSelectedBoundingBoxFromPool: only the client's does. */
    @Override
    public boolean blockSelectionIsClientOnly() {
        return true;
    }

    @Override
    @GrugGenerated("a defect in the caller: the runner reads the client level only on a client")
    public Object clientLevel() {
        throw Grug.fatal("A dedicated server has no client level: the read is forwarded instead.");
    }

    // --- The test player ---

    /**
     * The player who started the run, and the first one who joined before a run started. Once a run
     * started there is no other answer, so a run cannot move to a player who never started it.
     */
    @Override
    public Object testPlayer() {
        return GrugControl1710.server()
                .runPlayer(GrugControl1710::playerOf, ServerForge1710Adapter::firstJoinedPlayer);
    }

    private static Object firstJoinedPlayer() {
        List<?> players = MinecraftServer.getServer().getConfigurationManager().playerEntityList;
        return players.isEmpty() ? null : players.get(0);
    }

    /** A server keeps a player's {@code posY} at the feet, so the eye is above it. */
    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        return GrugTestOrigin.eyeOfFeet(player.posX, player.boundingBox.minY, player.posZ);
    }

    @Override
    public Vec3 playerPosition(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        return new Vec3(player.posX, player.boundingBox.minY, player.posZ);
    }

    @Override
    public Vec3 getTestOrigin() {
        Object player = testPlayer();
        return player == null ? null : GrugTestOrigin.of(testPlayerEye(player));
    }

    @Override
    public String testPlayerDimension() {
        return levelDimension(((EntityPlayer) testPlayer()).worldObj);
    }

    /** The world around the player has arrived, and the player is on its floor. */
    @Override
    public boolean isWorldReady(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        if (player == null) {
            return false;
        }
        World world = player.worldObj;
        return net.grug.minecraft.core.GrugWorldReady.isReady(
                        (x, y, z) -> isAir(world, x, y, z),
                        player.posX,
                        player.boundingBox.minY,
                        player.posZ)
                && GrugPlayerFloor.mayStart(
                        solidBlocks(world),
                        player.posX,
                        player.boundingBox.minY,
                        player.posZ,
                        player.onGround);
    }

    /** The top of the collision box that covers the player's own point in a block, or none. */
    static GrugPlayerFloor.BlockSource solidBlocks(World world) {
        return (x, y, z, pointX, pointZ) -> {
            List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
            AxisAlignedBB column =
                    AxisAlignedBB.getBoundingBox(
                            pointX - POINT_EDGE,
                            y - 1,
                            pointZ - POINT_EDGE,
                            pointX + POINT_EDGE,
                            y + 2,
                            pointZ + POINT_EDGE);
            world.getBlock(x, y, z).addCollisionBoxesToList(world, x, y, z, column, boxes, null);
            double top = GrugPlayerFloor.BlockSource.NO_COLLISION;
            for (AxisAlignedBB box : boxes) {
                top = Math.max(top, box.maxY - y);
            }
            return top;
        };
    }

    @Override
    public double getHeldCount(Object playerObj) {
        ItemStack stack = ((EntityPlayer) playerObj).inventory.getCurrentItem();
        return stack == null ? 0.0 : stack.stackSize;
    }

    // --- Moving the player ---

    /** Moves the server's copy of a player, which the joined client follows. */
    static void teleport(
            EntityPlayerMP player, double x, double feetY, double z, float yaw, float pitch) {
        player.playerNetServerHandler.setPlayerLocation(x, feetY, z, yaw, pitch);
        player.motionY = 0.0;
        player.fallDistance = 0.0F;
    }

    @Override
    public void snapPlayerForTestOnServer() {
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        if (player == null) {
            return;
        }
        SNAP.save(
                player,
                player.posX,
                player.boundingBox.minY,
                player.posZ,
                player.rotationYaw,
                player.rotationPitch,
                GrugLevelKey.ofNumber(player.dimension));
        teleport(
                player,
                SNAP.snappedX(),
                SNAP.snappedY(),
                SNAP.snappedZ(),
                SNAP.snappedYaw(),
                SNAP.snappedPitch());
    }

    /** Keeps every test at the height the run started at. */
    static void holdHeight(double feetY) {
        SNAP.holdHeight(feetY);
    }

    @Override
    @GrugGenerated("a defect in the caller: the runner snaps a server's player on the server")
    public void snapPlayerForTestOnClient() {
        throw Grug.fatal("A dedicated server snaps its player on the server, not on a client.");
    }

    @Override
    public void restorePlayerAfterTest() {
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        if (!SNAP.claimRestore(player)) {
            return;
        }
        GrugTestPlayerDimension.travelBack(this, SNAP.savedDimension());
        teleport(
                player,
                SNAP.savedX(),
                SNAP.savedY(),
                SNAP.savedZ(),
                SNAP.savedYaw(),
                SNAP.savedPitch());
        SNAP.clear();
    }

    @Override
    @GrugGenerated("the no-player arm: a run that moves a player has one")
    public boolean setPlayerPositionForTest(double x, double y, double z) {
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        boolean hasWorld = player != null;
        boolean loaded = hasWorld && player.worldObj.blockExists(floor(x), 64, floor(z));
        if (!GrugTestPlayerMove.canMove(player != null, hasWorld, loaded)) {
            return false;
        }
        teleport(player, x, y, z, player.rotationYaw, player.rotationPitch);
        GrugTestState.playerMovedTo(x, y, z);
        return true;
    }

    @Override
    public boolean setDimensionForTest(String dimension) {
        return setDimensionForTest(dimension, "TestTickContext.set_dimension");
    }

    @Override
    @GrugGenerated("the arms of a travel that cannot happen: no player or no such dimension")
    public boolean setDimensionForTest(String dimension, String caller) {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse(dimension);
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        if (parsed == null
                || !parsed.numbered()
                || parsed.number() < -1
                || parsed.number() > 1
                || player == null) {
            return false;
        }
        if (player.dimension != parsed.number()) {
            GrugDimensionTravel1710.move(MinecraftServer.getServer(), player, parsed.number());
        }
        return true;
    }

    // --- Clicks and screens ---

    /**
     * Right-clicks on the server's own world. The client cannot do it: the server thread is inside
     * this call, so it would never read the client's use packet.
     */
    @Override
    @GrugGenerated("the no-block and no-player arms: a test clicks a block it placed")
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        EntityPlayer player = (EntityPlayer) testPlayer();
        int blockX = floor(x);
        int blockY = floor(y);
        int blockZ = floor(z);
        Block block = world.getBlock(blockX, blockY, blockZ);
        if (player == null || block == Blocks.air) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block: There is no block at "
                            + blockX
                            + ", "
                            + blockY
                            + ", "
                            + blockZ
                            + " to right-click, or no player to click it.");
            return;
        }
        int side = GrugUseBlockFace.face(testPlayerEye(player), blockX, blockY, blockZ);
        boolean handled =
                block.onBlockActivated(
                        world, blockX, blockY, blockZ, player, side, 0.5F, 0.5F, 0.5F);
        ItemStack stack = player.inventory.getCurrentItem();
        if (GrugBlockUse.heldItemUseFollows(!handled, stack != null)) {
            stack.tryPlaceItemIntoWorld(
                    player, world, blockX, blockY, blockZ, side, 0.5F, 0.5F, 0.5F);
            if (stack.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
    }

    /**
     * Opens a mod's screen on a player's client over a container this server holds. The screen's
     * payload goes first, since a client drops contents that come before its screen.
     */
    @Override
    @GrugGenerated("the failed-write arm: a payload is written to memory")
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        EntityPlayerMP player = (EntityPlayerMP) playerObj;
        TileEntity tile = (TileEntity) blockEntityObj;
        showScreen(
                player,
                (IInventory) tile,
                (GrugGuiBuilder) guiBuilderObj,
                tile.xCoord,
                tile.yCoord,
                tile.zCoord,
                GrugScreenMessages1710.BLOCK);
        // A number saved while no screen was open was never sent (#3133).
        GrugSavedDataSync.opened(tile);
    }

    @Override
    public void openItemGui(Object playerObj, Object guiBuilderObj) {
        showScreen(
                (EntityPlayerMP) playerObj,
                new InventoryBasic("Item", false, 0),
                (GrugGuiBuilder) guiBuilderObj,
                0,
                0,
                0,
                GrugScreenMessages1710.ITEM);
    }

    private void showScreen(
            EntityPlayerMP player,
            IInventory inventory,
            GrugGuiBuilder layout,
            int x,
            int y,
            int z,
            int kind) {
        // A redraw keeps the carried stack, which the closing container would otherwise drop.
        ItemStack carried = null;
        if (player.openContainer instanceof GrugContainer1710) {
            ((GrugContainer1710) player.openContainer).redrawn = layout.itemStack != null;
            carried = player.inventory.getItemStack();
            player.inventory.setItemStack(null);
        }
        closeServerContainer(player);
        // The game sends a tick's block changes at its end, and the client has to hold the block
        // the screen is over.
        GrugControl1710.flushWorld();
        GrugContainer1710 container =
                new GrugContainer1710(player, inventory, layout, player.worldObj, x, y, z);
        windowId = windowId % 100 + 1;
        container.windowId = windowId;
        player.openContainer = container;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(kind);
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
            out.writeInt(windowId);
            GrugGuiLayoutCodec.write(out, layout);
        } catch (IOException e) {
            throw Grug.fatal("cannot write a screen payload", e);
        }
        player.playerNetServerHandler.sendPacket(
                new S3FPacketCustomPayload(
                        GrugChannel1710.SCREEN, Unpooled.wrappedBuffer(bytes.toByteArray())));
        player.inventory.setItemStack(carried);
        container.onCraftGuiOpened(player);
    }

    @Override
    public List<GrugItemView> openItemViews() {
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        if (player == null || !(player.openContainer instanceof GrugContainer1710)) {
            return Collections.<GrugItemView>emptyList();
        }
        GrugContainer1710 container = (GrugContainer1710) player.openContainer;
        container.refreshViews();
        return container.views();
    }

    @Override
    public double screenHeightForTest() {
        return screens.read(GrugScreenCalls.SCREEN_HEIGHT);
    }

    @Override
    public double terminalRowsForTest() {
        return screens.read(GrugScreenCalls.TERMINAL_ROWS);
    }

    private static void closeServerContainer(EntityPlayerMP player) {
        if (player.openContainer != player.inventoryContainer) {
            player.closeContainer();
        }
    }

    @Override
    public void closeOpenScreenForTest() {
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        if (player != null && player.openContainer != player.inventoryContainer) {
            player.closeScreen();
        }
        screens.closeScreen();
    }

    @Override
    public void openInventory(Object playerObj) {
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        if (player != null) {
            closeServerContainer(player);
        }
        screens.openInventory();
    }

    @Override
    public boolean isScreenOpenForTest() {
        return screens.screenOpen();
    }

    @Override
    public long screenIdentityForTest() {
        return isScreenOpenForTest() ? 1 : 0;
    }

    @Override
    public double screenWidthForTest() {
        return screens.read(GrugScreenCalls.SCREEN_WIDTH);
    }

    @Override
    public double guiLeftForTest() {
        return screens.read(GrugScreenCalls.GUI_LEFT);
    }

    @Override
    public double guiTopForTest() {
        return screens.read(GrugScreenCalls.GUI_TOP);
    }

    @Override
    public double guiWidthForTest() {
        return screens.read(GrugScreenCalls.GUI_WIDTH);
    }

    @Override
    public double guiHeightForTest() {
        return screens.read(GrugScreenCalls.GUI_HEIGHT);
    }

    @Override
    public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
        return screens.pressScreenKey(key, ctrl, shift, release);
    }

    @Override
    public boolean pressScreenKeyAltgr(int key) {
        return screens.pressScreenKeyAltgr(key);
    }

    @Override
    public boolean scrollScreen(double x, double y, double delta) {
        return screens.scrollScreen(x, y, delta);
    }

    @Override
    public boolean clickScreen(double x, double y, double button) {
        return screens.clickScreen(x, y, (int) button);
    }

    // --- The cursor ---

    @Override
    public Object carriedItem() {
        ItemStack stack = ((EntityPlayer) testPlayer()).inventory.getItemStack();
        return stack == null ? null : stack.getItem();
    }

    @Override
    public void setCarriedItem(Object itemObj) {
        setCursor(itemObj == null ? null : new ItemStack((Item) itemObj));
    }

    @Override
    public void deleteCarriedItem() {
        setCursor(null);
    }

    /** The cursor is no slot of a container's own update, so it is sent as window -1. */
    private void setCursor(ItemStack stack) {
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        player.inventory.setItemStack(stack);
        player.playerNetServerHandler.sendPacket(new S2FPacketSetSlot(-1, -1, stack));
    }

    // --- What only the client has ---

    @Override
    @GrugGenerated("a forwarded capture fails only when the joined client cannot answer it")
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        String bad = GrugScreenshots.rectangleProblem(x1, y1, x2, y2);
        if (bad != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.capture: " + bad);
            return null;
        }
        try {
            return GrugControl1710.server()
                    .capture(
                            GrugTestState.captureEye(this::getTestOrigin),
                            (int) x1,
                            (int) y1,
                            (int) x2,
                            (int) y2);
        } catch (GrugControlServer.ControlException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.capture: " + e.getMessage());
            return null;
        }
    }

    @Override
    @GrugGenerated("a forwarded probe fails only when the joined client cannot answer it")
    public boolean hasSound(String path) {
        try {
            return GrugControl1710.server().hasSound(path);
        } catch (GrugControlServer.ControlException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "has_sound: " + e.getMessage());
            return false;
        }
    }

    @Override
    @GrugGenerated("a forwarded sound fails only when the joined client cannot answer it")
    public void playUiSound(String path, double volume, double pitch) {
        try {
            GrugControl1710.server().playUiSound(path, volume, pitch);
        } catch (GrugControlServer.ControlException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "play_ui_sound: " + e.getMessage());
        }
    }

    @Override
    @GrugGenerated("a forwarded check fails only when the joined client cannot answer it")
    public boolean isWorldSettled() {
        if (!GrugControl1710.server().hasStarter()) {
            return true;
        }
        try {
            return GrugControl1710.server().worldSettled();
        } catch (GrugControlServer.ControlException e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "TestTickContext.world_settled: " + e.getMessage());
            return true;
        }
    }

    @Override
    public Vec3 testCamera() {
        return camera.camera();
    }

    @Override
    public boolean miningCrackForTest(Object levelObj, double x, double y, double z) {
        return clientTestCalls.miningCrack(x, y, z);
    }

    @Override
    public double savedNumberOnClient(double x, double y, double z, String name) {
        return savedNumbers.savedNumber(x, y, z, name);
    }

    @Override
    public boolean clientBlockEntityPresent(double x, double y, double z) {
        return clientTestCalls.clientBlockEntityPresent(x, y, z);
    }

    @Override
    public boolean overlaySupportedForTest() {
        return overlays.supported();
    }

    @Override
    public boolean overlayDrawnForTest(String mod) {
        return overlays.drawn(mod);
    }

    @Override
    public boolean overlayFirstFrameClearedForTest(String mod) {
        return overlays.firstFrameCleared(mod);
    }

    @Override
    public boolean worldOverlaySupportedForTest() {
        return overlays.worldSupported();
    }

    @Override
    public boolean worldOverlayDrawnForTest() {
        return overlays.worldDrawn(GrugTestState.currentTestMod);
    }

    @Override
    public void pressWorldKey(int key, boolean ctrl) {
        overlays.pressWorldKey(GrugTestState.currentTestMod, key, ctrl);
    }

    @Override
    public void forgetQueuedGivesForTest() {
        super.forgetQueuedGivesForTest();
        GrugControl1710.server().forgetQueuedGives();
    }
}
