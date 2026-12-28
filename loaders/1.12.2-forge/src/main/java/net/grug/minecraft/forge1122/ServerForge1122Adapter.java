package net.grug.minecraft.forge1122;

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
import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.client.GrugContainer1122;
import net.grug.minecraft.forge1122.control.GrugChannel1122;
import net.grug.minecraft.forge1122.control.GrugControl1122;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugTestState;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiLayoutCodec;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The adapter of a 1.12.2 dedicated server, whose test player is a joined client (#2438). The
 * server owns the world, the inventories and the containers. Whatever only a client has (its
 * screen, its frames, its sounds) is forwarded to the client of the player who started the run.
 */
public class ServerForge1122Adapter extends Forge1122Adapter {

    /** How thin the column is that asks which collision boxes cover the player's own point. */
    private static final double POINT_EDGE = 1e-9;

    private static final GrugTestPlayerSnap.ServerSave SNAP =
            new GrugTestPlayerSnap.ServerSave(Forge1122Adapter.START_X, Forge1122Adapter.START_Z);

    private final GrugScreenCalls.Forwarded screens =
            new GrugScreenCalls.Forwarded(
                    GrugControl1122::server, ServerForge1122Adapter::forwardedCallFailed);

    private final GrugTestCamera.Forwarded camera =
            new GrugTestCamera.Forwarded(
                    GrugControl1122::server, ServerForge1122Adapter::forwardedCallFailed);

    private final GrugClientSavedNumbers.Forwarded savedNumbers =
            new GrugClientSavedNumbers.Forwarded(
                    GrugControl1122::server, ServerForge1122Adapter::forwardedCallFailed);

    private final GrugOverlayCalls.Forwarded overlays =
            new GrugOverlayCalls.Forwarded(
                    GrugControl1122::server, ServerForge1122Adapter::forwardedCallFailed);

    private final GrugClientTestCalls.Forwarded clientTestCalls =
            new GrugClientTestCalls.Forwarded(
                    GrugControl1122::server, ServerForge1122Adapter::forwardedCallFailed);

    /** The id of the last container opened, which the server and its client name a window by. */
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
        return GrugControl1122.server()
                .runPlayer(GrugControl1122::playerOf, ServerForge1122Adapter::firstJoinedPlayer);
    }

    private static Object firstJoinedPlayer() {
        List<?> players = server().getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.get(0);
    }

    /** A server keeps a player's {@code posY} at the feet, so the eye is above it. */
    private static MinecraftServer server() {
        return FMLCommonHandler.instance().getMinecraftServerInstance();
    }

    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        return new Vec3(player.posX, player.posY + player.getEyeHeight(), player.posZ);
    }

    @Override
    public Vec3 getTestOrigin() {
        Object player = testPlayer();
        return player == null ? null : GrugTestOrigin.of(testPlayerEye(player));
    }

    @Override
    public String testPlayerDimension() {
        return GrugLevelKey.ofNumber(((EntityPlayer) testPlayer()).dimension);
    }

    /** The world around the player has arrived, and the player is on its floor. */
    @Override
    public boolean isWorldReady(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        if (player == null) {
            return false;
        }
        World world = player.world;
        return net.grug.minecraft.core.GrugWorldReady.isReady(
                        (x, y, z) -> isAir(world, x, y, z), player.posX, player.posY, player.posZ)
                && GrugPlayerFloor.mayStart(
                        solidBlocks(world), player.posX, player.posY, player.posZ, player.onGround);
    }

    /** The top of the collision box that covers the player's own point in a block, or none. */
    static GrugPlayerFloor.BlockSource solidBlocks(World world) {
        return (x, y, z, pointX, pointZ) -> {
            List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
            AxisAlignedBB column =
                    new AxisAlignedBB(
                            pointX - POINT_EDGE,
                            y - 1,
                            pointZ - POINT_EDGE,
                            pointX + POINT_EDGE,
                            y + 2,
                            pointZ + POINT_EDGE);
            net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos(x, y, z);
            world.getBlockState(pos).addCollisionBoxToList(world, pos, column, boxes, null, false);
            double top = GrugPlayerFloor.BlockSource.NO_COLLISION;
            for (AxisAlignedBB box : boxes) {
                top = Math.max(top, box.maxY - y);
            }
            return top;
        };
    }

    @Override
    public double getHeldCount(Object playerObj) {
        return ((EntityPlayer) playerObj).inventory.getCurrentItem().getCount();
    }

    // --- Moving the player ---

    /** Moves the server's copy of a player, which the joined client follows. */
    static void teleport(
            EntityPlayerMP player, double x, double feetY, double z, float yaw, float pitch) {
        player.connection.setPlayerLocation(x, feetY, z, yaw, pitch);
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
                player.posY,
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
        boolean loaded =
                hasWorld
                        && player.world.isBlockLoaded(
                                new net.minecraft.util.math.BlockPos(x, 64, z), false);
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
            player.changeDimension(parsed.number(), (world, entity, yaw) -> {});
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
        net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos(x, y, z);
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (player == null || block == Blocks.AIR) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block: There is no block at "
                            + pos.getX()
                            + ", "
                            + pos.getY()
                            + ", "
                            + pos.getZ()
                            + " to right-click, or no player to click it.");
            return;
        }
        if (block instanceof GrugBlock
                ? ((GrugBlock) block).use(world, pos, player, false)
                : block.onBlockActivated(
                        world,
                        pos,
                        state,
                        player,
                        EnumHand.MAIN_HAND,
                        EnumFacing.UP,
                        0.5F,
                        0.5F,
                        0.5F)) {
            return;
        }
        ItemStack held = player.getHeldItemMainhand();
        if (held.isEmpty()) return;
        // A declined click places the held block against the face the eye sees.
        EnumFacing face =
                EnumFacing.values()[
                        GrugUseBlockFace.face(
                                testPlayerEye(player), pos.getX(), pos.getY(), pos.getZ())];
        net.minecraft.util.math.BlockPos target = pos.offset(face);
        if (held.getItem() instanceof ItemBlock) {
            Block placedBlock = ((ItemBlock) held.getItem()).getBlock();
            world.setBlockState(target, placedBlock.getDefaultState(), 3);
            if (placedBlock instanceof GrugBlock) {
                ((GrugBlock) placedBlock).placed(world, target, player);
            }
        }
    }

    @Override
    @GrugGenerated("the failed-write arm: a payload is written to memory")
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        EntityPlayerMP player = (EntityPlayerMP) playerObj;
        TileEntity tile = (TileEntity) blockEntityObj;
        net.minecraft.util.math.BlockPos pos = tile.getPos();
        GrugGuiBuilder layout = (GrugGuiBuilder) guiBuilderObj;
        closeServerContainer(player);
        // The game sends a tick's block changes at its end, and the client has to hold the block
        // the screen is over.
        GrugControl1122.flushWorld();
        GrugContainer1122 container =
                new GrugContainer1122(
                        player,
                        (IInventory) tile,
                        layout,
                        player.world,
                        pos.getX(),
                        pos.getY(),
                        pos.getZ());
        player.getNextWindowId();
        int windowId = player.currentWindowId;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(pos.getX());
            out.writeInt(pos.getY());
            out.writeInt(pos.getZ());
            out.writeInt(windowId);
            GrugGuiLayoutCodec.write(out, layout);
        } catch (IOException e) {
            throw Grug.fatal("cannot write a screen payload", e);
        }
        player.connection.sendPacket(
                new SPacketCustomPayload(
                        GrugChannel1122.SCREEN,
                        new PacketBuffer(Unpooled.wrappedBuffer(bytes.toByteArray()))));
        container.windowId = windowId;
        player.openContainer = container;
        // Sends the client every slot, once its screen is there to hold them.
        container.addListener(player);
        // A number saved while no screen was open was never sent (#3133).
        GrugSavedDataSync.opened(tile);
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
        return stack.isEmpty() ? null : stack.getItem();
    }

    @Override
    public void setCarriedItem(Object itemObj) {
        setCursor(itemObj == null ? ItemStack.EMPTY : new ItemStack((Item) itemObj));
    }

    @Override
    public void deleteCarriedItem() {
        setCursor(ItemStack.EMPTY);
    }

    private void setCursor(ItemStack stack) {
        EntityPlayerMP player = (EntityPlayerMP) testPlayer();
        player.inventory.setItemStack(stack);
        player.connection.sendPacket(new SPacketSetSlot(-1, -1, stack));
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
            return GrugControl1122.server()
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
            return GrugControl1122.server().hasSound(path);
        } catch (GrugControlServer.ControlException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "has_sound: " + e.getMessage());
            return false;
        }
    }

    @Override
    @GrugGenerated("a forwarded sound fails only when the joined client cannot answer it")
    public void playUiSound(String path, double volume, double pitch) {
        try {
            GrugControl1122.server().playUiSound(path, volume, pitch);
        } catch (GrugControlServer.ControlException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "play_ui_sound: " + e.getMessage());
        }
    }

    @Override
    @GrugGenerated("a forwarded check fails only when the joined client cannot answer it")
    public boolean isWorldSettled() {
        if (!GrugControl1122.server().hasStarter()) {
            return true;
        }
        try {
            return GrugControl1122.server().worldSettled();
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
    public boolean placedSupportedForTest() {
        return true;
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
        GrugControl1122.server().forgetQueuedGives();
    }
}
