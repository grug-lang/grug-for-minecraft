package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugForcedNormalization;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerMove;
import net.grug.minecraft.core.GrugTestPlayerPin;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.core.GrugUseBlockFace;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.block.GrugChunkGeometry;
import net.grug.minecraft.forge1122.client.GrugContainer1122;
import net.grug.minecraft.forge1122.client.GrugOverlayHost;
import net.grug.minecraft.forge1122.client.GrugOwnedScreenHost;
import net.grug.minecraft.forge1122.client.GrugScreen1122;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugJoinedLevel;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugOwnedScreen;
import net.grug.minecraft.grug.GrugReference;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.multiplayer.ServerAddress;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.FMLCommonHandler;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * The 1.12.2 Forge adapter of a running client (#3168): everything that names a client-only class,
 * so the dedicated server never loads it. It answers what a run of a test that only reads the world
 * needs and of {@code inventory_reset}, against the client's own world, as 1.7.10's client does:
 * the hand, the inventory screen, the settle wait, the captures and the block tests that read the
 * client's world. A block's frame rendering is {@code GrugFrameRenderer}'s.
 */
public class Forge1122ClientAdapter extends Forge1122Adapter {
    private final GrugRenderSettle renderSettle = new GrugRenderSettle();
    private boolean snapped = false;
    // Whether set_player_position or a travel teleported the server's player since the snap.
    private boolean teleported = false;
    private double savedX, savedY, savedZ;
    private float savedYaw, savedPitch;

    /**
     * The world a test's fixture goes into: the integrated server's, which owns it and ticks its
     * block entities, or the client's own when it has joined a server.
     */
    @Override
    public Object getLevel() {
        Object level = super.getLevel();
        return level != null ? level : clientLevel();
    }

    @Override
    public Object clientLevel() {
        return minecraft().world;
    }

    /**
     * The clock of the world the game simulates. This client's copy advances its own clock and the
     * server's time packet overwrites it every 20 ticks, so it steps back when it ran ahead
     * (#3283).
     */
    @Override
    public long getWorldTime(Object levelObj) {
        return super.getWorldTime(simulated(levelObj));
    }

    /** Both copies, or the server's next time packet takes the set time back. */
    @Override
    public void setWorldTime(Object levelObj, long time) {
        super.setWorldTime(levelObj, time);
        super.setWorldTime(simulated(levelObj), time);
    }

    @GrugGenerated("a client with no integrated server has no server copy: only the joined leg")
    private static Object simulated(Object levelObj) {
        MinecraftServer server = minecraft().getIntegratedServer();
        World world = (World) levelObj;
        if (server == null || !world.isRemote) {
            return world;
        }
        return server.getWorld(world.provider.getDimension());
    }

    /** The runner records it before each test, so the restore can travel the player back. */
    @Override
    public String levelDimension(Object levelObj) {
        return GrugLevelKey.ofNumber(((World) levelObj).provider.getDimension());
    }

    /**
     * The integrated server's player, which owns the inventory and health a test reads and writes,
     * or the client's own when it has joined a server.
     */
    @Override
    public Object testPlayer() {
        EntityPlayer local = minecraft().player;
        MinecraftServer server = minecraft().getIntegratedServer();
        if (local == null || server == null) return local;

        EntityPlayer simulated = server.getPlayerList().getPlayerByUUID(local.getUniqueID());
        return simulated != null ? simulated : local;
    }

    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        return new Vec3(player.posX, player.posY + player.getEyeHeight(), player.posZ);
    }

    @Override
    public Vec3 testCamera() {
        Object player = minecraft().player;
        return player == null ? null : testPlayerEye(player);
    }

    @Override
    public Vec3 getTestOrigin() {
        // The camera is the client's, which the snap has moved before the server has heard of it.
        Object player = minecraft().player;
        return player == null ? null : GrugTestOrigin.of(testPlayerEye(player));
    }

    @Override
    public boolean isWorldReady(Object playerObj) {
        World world = minecraft().world;
        EntityPlayer player = (EntityPlayer) (playerObj != null ? playerObj : testPlayer());
        if (world == null || player == null) {
            return false;
        }
        return GrugWorldReady.isReady(
                (x, y, z) -> isAir(world, x, y, z), player.posX, player.posY, player.posZ);
    }

    @Override
    public boolean isWorldSettled() {
        Minecraft minecraft = minecraft();
        if (minecraft.world == null) {
            return false;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null && server.getTickCounter() < sentByServerTick) {
            return false;
        }
        if (pendingClientRelight != null) {
            // The client computes its own light, and only now holds the blocks it follows from.
            int[] box = pendingClientRelight;
            pendingClientRelight = null;
            onClientThread(() -> GrugRoomLight1122.sweep(minecraft().world, box));
            renderSettle.noteBusy();
        }
        return renderSettle.settledNow(
                handMoved(minecraft), blocksArrived(minecraft), screenIdentityForTest());
    }

    /** A room the client has yet to relight, once it has the room's blocks, or null. */
    private int[] pendingClientRelight;

    @Override
    public void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        super.relightRoom(levelObj, minX, minY, minZ, maxX, maxY, maxZ);
        pendingClientRelight = new int[] {minX, minY, minZ, maxX, maxY, maxZ};
        noteServerWrite();
    }

    /** The integrated server's tick after which a client has what the server wrote. */
    private int sentByServerTick = 0;

    /**
     * A room build or a click writes the server's copy, which the client has only once the server
     * has ticked and the client has read what it sent, so the world is not settled before that.
     */
    private void noteServerWrite() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null) {
            sentByServerTick = server.getTickCounter() + 2;
        }
    }

    @Override
    public void onFrameRendered() {
        Minecraft minecraft = minecraft();
        // A frame drawn while a test's call waits draws no script geometry, so a section rebuilt
        // now would be meshed empty under the call's own capture.
        boolean idle = GrugChunkGeometry.deferredThread == null;
        for (BlockPos pos = idle ? GrugChunkGeometry.DEFERRED.poll() : null;
                pos != null;
                pos = GrugChunkGeometry.DEFERRED.poll()) {
            if (minecraft.world != null) minecraft.world.markBlockRangeForRenderUpdate(pos, pos);
            // A chunk out of view is not rebuilt, so the skipped render() is run below.
            GrugChunkGeometry.RECEIVED.add(pos);
        }
        for (BlockPos pos = idle ? GrugChunkGeometry.RECEIVED.poll() : null;
                pos != null;
                pos = GrugChunkGeometry.RECEIVED.poll()) {
            if (minecraft.world == null) continue;
            IBlockState state = minecraft.world.getBlockState(pos);
            state.getBlock().getExtendedState(state, minecraft.world, pos);
        }
        // The renderer has no chunk dispatcher to ask until it has been given a world.
        boolean chunkPending =
                minecraft.world != null && !minecraft.renderGlobal.hasNoChunkUpdates();
        renderSettle.onFrame(
                GrugRenderSettle.frameHadPendingWork(
                                minecraft.displayWidth,
                                minecraft.displayHeight,
                                minecraft.renderGlobal,
                                minecraft.player,
                                chunkPending)
                        || handMoved(minecraft),
                false,
                screenIdentityForTest());
    }

    @Override
    public void forgetSettledFrames() {
        renderSettle.reset();
    }

    /** How far around the player a test's blocks reach, sideways, down and up. */
    private static final int SETTLE_REACH = 12;

    private static final int SETTLE_BELOW = 4;

    /**
     * Whether the client holds the simulated world's blocks around the player, and the item that
     * player holds. The server sends a change at the end of its tick, so a frame drawn before it
     * arrives shows the world as it was.
     */
    /** The block entity a {@code load_nbt} made whose data the client has not shown yet. */
    private TileEntity loadedUnseen;

    @Override
    void awaitLoaded(TileEntity loaded) {
        loadedUnseen = loaded;
    }

    private boolean blocksArrived(Minecraft minecraft) {
        // The player's own world, which after a travel is not the overworld getLevel() names.
        Object server = testPlayer();
        World simulated = server == null ? (World) getLevel() : ((EntityPlayer) server).world;
        World drawn = minecraft.world;
        if (simulated == drawn) return true;
        if (loadedUnseen != null) {
            TileEntity shown = drawn.getTileEntity(loadedUnseen.getPos());
            if (!loadedUnseen.isInvalid()
                    && (shown == null
                            || !shown.writeToNBT(new NBTTagCompound())
                                    .equals(loadedUnseen.writeToNBT(new NBTTagCompound())))) {
                return false;
            }
            loadedUnseen = null;
        }

        EntityPlayer player = minecraft.player;
        EntityPlayer serverPlayer = (EntityPlayer) testPlayer();
        if (player == null || serverPlayer == null) return false;

        if (!ItemStack.areItemStacksEqual(
                player.getHeldItemMainhand(), serverPlayer.getHeldItemMainhand())) {
            return false;
        }
        BlockPos centre = new BlockPos(player.posX, player.posY, player.posZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -SETTLE_REACH; dx <= SETTLE_REACH; dx++) {
            for (int dy = -SETTLE_BELOW; dy <= SETTLE_REACH; dy++) {
                for (int dz = -SETTLE_REACH; dz <= SETTLE_REACH; dz++) {
                    pos.setPos(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    if (simulated.getBlockState(pos) != drawn.getBlockState(pos)) return false;
                }
            }
        }
        return true;
    }

    private static boolean handMoved(Minecraft minecraft) {
        EntityPlayer player = minecraft.player;
        if (player == null) {
            return true;
        }
        ItemRenderer hands = minecraft.getItemRenderer();
        return GrugRenderSettle.handMoved(
                read(MAIN_HAND, hands),
                read(PREV_MAIN_HAND, hands),
                read(OFF_HAND, hands),
                read(PREV_OFF_HAND, hands),
                player.getSwingProgress(1.0F),
                player.getSwingProgress(0.0F));
    }

    /** The private equip heights, under their MCP names or the launched game's SRG ones. */
    private static final Field MAIN_HAND = handField("equippedProgressMainHand", "field_187469_f");

    private static final Field PREV_MAIN_HAND =
            handField("prevEquippedProgressMainHand", "field_187470_g");

    private static final Field OFF_HAND = handField("equippedProgressOffHand", "field_187471_h");

    private static final Field PREV_OFF_HAND =
            handField("prevEquippedProgressOffHand", "field_187472_i");

    private static Field handField(String mcpName, String srgName) {
        for (String name : new String[] {mcpName, srgName}) {
            try {
                Field field = ItemRenderer.class.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException missing) {
                // The other name is the one this launch carries.
            }
        }
        throw Grug.fatal("ItemRenderer carries neither " + mcpName + " nor " + srgName);
    }

    private static float read(Field field, ItemRenderer hands) {
        try {
            return field.getFloat(hands);
        } catch (IllegalAccessException e) {
            throw Grug.fatal("could not read ItemRenderer's equip progress", e);
        }
    }

    @Override
    public Object getHeldItem(Object playerObj) {
        ItemStack stack = ((EntityPlayer) playerObj).inventory.getCurrentItem();
        return stack.isEmpty() ? null : stack.getItem();
    }

    @Override
    public void setHeldItem(Object playerObj, Object itemObj) {
        InventoryPlayer inventory = ((EntityPlayer) playerObj).inventory;
        inventory.setInventorySlotContents(
                inventory.currentItem,
                itemObj == null ? ItemStack.EMPTY : new ItemStack((Item) itemObj));
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        ((EntityPlayer) playerObj).inventory.getCurrentItem().setCount(count);
    }

    @Override
    public double getHeldCount(Object playerObj) {
        return ((EntityPlayer) playerObj).inventory.getCurrentItem().getCount();
    }

    @Override
    public void openInventory(Object playerObj) {
        onClientThread(
                () -> {
                    EntityPlayer player = minecraft().player;
                    // A click belongs to the player's own container rather than to whatever was
                    // open before.
                    player.openContainer = player.inventoryContainer;
                    minecraft().displayGuiScreen(new GuiInventory(player));
                });
    }

    @Override
    public boolean isScreenOpenForTest() {
        return GrugTestScreens.isOpen(minecraft().currentScreen, GrugEmptyScreen1122.class);
    }

    @Override
    public long screenIdentityForTest() {
        return isScreenOpenForTest() ? GrugTestScreens.identityOf(minecraft().currentScreen) : 0;
    }

    @Override
    public void setGuiScale(int scale) {
        onClientThread(() -> applyGuiScale(scale));
    }

    private static void applyGuiScale(int scale) {
        Minecraft minecraft = minecraft();
        minecraft.gameSettings.guiScale = scale;
        GuiScreen screen = minecraft.currentScreen;
        if (!GrugTestScreens.isOpen(screen, GrugEmptyScreen1122.class)) {
            return;
        }
        ScaledResolution scaled = new ScaledResolution(minecraft);
        screen.setWorldAndResolution(minecraft, scaled.getScaledWidth(), scaled.getScaledHeight());
    }

    private boolean normalizeWasOn;

    private boolean rescaleNormalWasOn;

    /** This version's GUI item draw uses fixed-function lighting, as every one before 1.20.6. */
    @Override
    public boolean canForceNormalizationForTest() {
        return true;
    }

    /**
     * As 1.2.5's: turns on the two capabilities that normalize normals, past the state manager, as
     * a leak would, and keeps what each had.
     */
    @Override
    public boolean forceNormalizationForTest() {
        return askClientThread(
                () -> {
                    forcingNormalization = true;
                    normalizeWasOn = GL11.glIsEnabled(GL11.GL_NORMALIZE);
                    rescaleNormalWasOn = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
                    GL11.glEnable(GL11.GL_NORMALIZE);
                    GL11.glEnable(GL12.GL_RESCALE_NORMAL);
                    return GL11.glIsEnabled(GL11.GL_NORMALIZE)
                            & GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
                });
    }

    @Override
    public boolean restoreNormalizationAfterTest() {
        return askClientThread(
                () -> {
                    forcingNormalization = false;
                    for (int capability :
                            GrugForcedNormalization.capabilitiesToTurnOff(
                                    normalizeWasOn,
                                    rescaleNormalWasOn,
                                    GL11.GL_NORMALIZE,
                                    GL12.GL_RESCALE_NORMAL)) {
                        GL11.glDisable(capability);
                    }
                    return GrugForcedNormalization.matchesFound(
                            GL11.glIsEnabled(GL11.GL_NORMALIZE),
                            GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL),
                            normalizeWasOn,
                            rescaleNormalWasOn);
                });
    }

    @Override
    public boolean normalizationEnabledForTest() {
        return askClientThread(
                () -> {
                    // A frame drawn since the force turned them off, and the overlay's draw turns
                    // them on again, so what that draw sees is what is answered.
                    applyForcedNormalization();
                    return GL11.glIsEnabled(GL11.GL_NORMALIZE)
                            & GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
                });
    }

    /** Whether a test asked for the normalizing capabilities to be on while the overlay draws. */
    private static volatile boolean forcingNormalization = false;

    /** Turns the normalizing capabilities on while a test forces them. */
    public static void applyForcedNormalization() {
        if (forcingNormalization) {
            GL11.glEnable(GL11.GL_NORMALIZE);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        }
    }

    @Override
    public void clearChatForTest() {
        onClientThread(() -> minecraft().ingameGUI.getChatGUI().clearChatMessages(true));
    }

    @Override
    public boolean blockSelectionContains(
            Object levelObj,
            double x,
            double y,
            double z,
            double pointX,
            double pointY,
            double pointZ) {
        World world = (World) levelObj;
        net.minecraft.util.math.BlockPos pos =
                new net.minecraft.util.math.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        return world.getBlockState(pos)
                .getSelectedBoundingBox(world, pos)
                .contains(new Vec3d(pos).add(pointX, pointY, pointZ));
    }

    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        AtomicReference<BufferedImage> image = new AtomicReference<BufferedImage>();
        onClientThread(() -> image.set(readFrame(x1, y1, x2, y2)));
        return image.get();
    }

    private static BufferedImage readFrame(double x1, double y1, double x2, double y2) {
        Minecraft minecraft = minecraft();
        int left = (int) x1;
        int top = (int) y1;
        int right = (int) x2;
        int bottom = (int) y2;
        if (minecraft.displayWidth != GrugScreenshots.WIDTH
                || minecraft.displayHeight != GrugScreenshots.HEIGHT) {
            return captureFailed(
                    "the window is " + minecraft.displayWidth + "x" + minecraft.displayHeight);
        }
        String bad = GrugScreenshots.rectangleProblem(x1, y1, x2, y2);
        if (bad != null) return captureFailed(bad);
        // Read from the client tick, after the previous frame was drawn and before the next one,
        // so the frame of interest is the one LWJGL 2 leaves in the back buffer.
        int width = right - left;
        int height = bottom - top;
        ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4);
        GL11.glReadPixels(
                left,
                minecraft.displayHeight - bottom,
                width,
                height,
                GL11.GL_RGBA,
                GL11.GL_UNSIGNED_BYTE,
                pixels);
        int glError = GL11.glGetError();
        if (glError != GL11.GL_NO_ERROR) {
            return captureFailed("glReadPixels failed with GL error " + glError);
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                int index = (row * width + column) * 4;
                int r = pixels.get(index) & 0xFF;
                int g = pixels.get(index + 1) & 0xFF;
                int b = pixels.get(index + 2) & 0xFF;
                image.setRGB(column, height - 1 - row, (r << 16) | (g << 8) | b);
            }
        }
        return image;
    }

    private static BufferedImage captureFailed(String why) {
        Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.capture: " + why);
        return null;
    }

    @Override
    public void buildTestBox(int radius) {
        EntityPlayer player = (EntityPlayer) testPlayer();
        GrugTestBox.build(this, getLevel(), player.posX, player.posY, player.posZ, radius, false);
    }

    @Override
    public void sweepTestItems() {
        EntityPlayer player = (EntityPlayer) testPlayer();
        GrugTestBox.sweepItems(this, getLevel(), player.posX, player.posY, player.posZ);
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        InventoryPlayer inventory = ((EntityPlayer) playerObj).inventory;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            inventory.setInventorySlotContents(slot, ItemStack.EMPTY);
        }
        inventory.currentItem = 0;
        // The selected slot is the client's to choose, and it tells the server, not the reverse.
        onClientThread(() -> minecraft().player.inventory.currentItem = 0);
    }

    @Override
    public void healOf(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        // heal adds and clamps at the maximum, so asking for the maximum fills it.
        player.heal(player.getMaxHealth());
    }

    @Override
    public void closeOpenScreenForTest() {
        onClientThread(
                () -> {
                    EntityPlayer player = minecraft().player;
                    if (player != null) {
                        if (minecraft().currentScreen instanceof GuiContainer) {
                            closeContainerScreen(minecraft().player);
                        } else {
                            player.openContainer = player.inventoryContainer;
                        }
                    }
                    // Not null: a headless client is never the active window, so the game's focus
                    // check would put its in-game menu up over the next frame. See
                    // GrugEmptyScreen1122.
                    minecraft().displayGuiScreen(new GrugEmptyScreen1122());
                });
    }

    /**
     * In singleplayer this tells the server, which closes its container and drops what the cursor
     * holds. A joined client says nothing: the server's half of the call closes a block's menu
     * itself and leaves the player's own inventory, and the stack it carries, alone.
     */
    @GrugGenerated("the no-server arm: only the joined leg, which the gate does not count")
    private static void closeContainerScreen(EntityPlayerSP player) {
        if (minecraft().getIntegratedServer() != null) {
            player.closeScreen();
        } else {
            player.closeScreenAndDropStack();
        }
    }

    /** Moves the player to the centre of their block with a level view, and holds them there. */
    @Override
    public void snapPlayerForTestOnClient() {
        onClientThread(this::snapPlayer);
    }

    private void snapPlayer() {
        EntityPlayer player = minecraft().player;
        if (player == null) {
            throw Grug.fatal(
                    "The test runner: there is no local player to snap to their block centre.");
        }
        savedX = player.posX;
        savedY = player.posY;
        savedZ = player.posZ;
        savedYaw = player.rotationYaw;
        savedPitch = player.rotationPitch;
        snapped = true;
        teleported = false;
        player.setPositionAndRotation(
                GrugTestPlayerSnap.blockCentre(savedX),
                savedY,
                GrugTestPlayerSnap.blockCentre(savedZ),
                0.0F,
                0.0F);
        GrugTestPlayerPin.hold(
                GrugTestPlayerSnap.blockCentre(savedX),
                savedY,
                GrugTestPlayerSnap.blockCentre(savedZ));
    }

    @Override
    public void restorePlayerAfterTest() {
        if (!snapped) {
            return;
        }
        snapped = false;
        GrugTestPlayerPin.release();
        // A test's move teleported the server's player, and those teleports may still be on their
        // way: one sent after them is what leaves the client at the saved position (#3306). Without
        // one, only a server copy far off needs it, which the client's own movement cannot bring
        // back. The view is left alone, since the teleport may arrive after the next test's snap.
        Object server = testPlayer();
        if (server instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) server;
            if (teleported || player.getDistanceSq(savedX, savedY, savedZ) > 4.0) {
                player.connection.setPlayerLocation(
                        savedX,
                        savedY,
                        savedZ,
                        0.0F,
                        0.0F,
                        EnumSet.of(
                                SPacketPlayerPosLook.EnumFlags.Y_ROT,
                                SPacketPlayerPosLook.EnumFlags.X_ROT));
            }
        }
        onClientThread(
                () -> {
                    EntityPlayer player = minecraft().player;
                    if (player != null) {
                        player.setPositionAndRotation(savedX, savedY, savedZ, savedYaw, savedPitch);
                    }
                });
    }

    /**
     * Puts the server's copy of the player where the client was put, through the connection, which
     * then measures the client's next movement packet from here rather than refusing it as a jump
     * the server never saw.
     */
    private void moveServerPlayer(double x, double y, double z, float yaw, float pitch) {
        Object server = testPlayer();
        if (server instanceof EntityPlayerMP) {
            ((EntityPlayerMP) server).connection.setPlayerLocation(x, y, z, yaw, pitch);
        }
    }

    /** Holds the player at the pose the snap wrote, once per client tick at its head. */
    static void holdPlayerForTest(EntityPlayer player) {
        GrugTestPlayerPin.Pose pose = GrugTestPlayerPin.poseFor(player != null);
        if (pose == null) {
            return;
        }
        player.setPosition(pose.x, pose.y, pose.z);
        player.prevPosX = pose.x;
        player.prevPosY = pose.y;
        player.prevPosZ = pose.z;
        player.lastTickPosX = pose.x;
        player.lastTickPosY = pose.y;
        player.lastTickPosZ = pose.z;
        player.motionX = 0.0;
        player.motionY = 0.0;
        player.motionZ = 0.0;
    }

    /**
     * Levels the held player's view at the tail of the client tick: the physics applies gravity
     * after the hold zeroed the velocity, and the game tilts the camera with it (#2415).
     */
    static void levelHeldPlayer(EntityPlayer player, boolean joinedCapturePending) {
        if (!GrugTestPlayerPin.levelsTilt(joinedCapturePending, player != null)) {
            return;
        }
        player.cameraPitch = 0.0F;
        player.prevCameraPitch = 0.0F;
        player.cameraYaw = 0.0F;
        player.prevCameraYaw = 0.0F;
        player.distanceWalkedModified = 0.0F;
        player.prevDistanceWalkedModified = 0.0F;
    }

    /** The render thread, which the wait below lets into the grug state. */
    private static volatile Thread clientThread = null;

    static void noteClientThread() {
        clientThread = Thread.currentThread();
    }

    /**
     * Runs a task on the render thread and waits for it, because the runner advances on the
     * integrated server's thread and the screen, the camera and the frame are the client's.
     */
    private static void onClientThread(Runnable task) {
        Minecraft minecraft = minecraft();
        if (minecraft.isCallingFromMinecraftThread()) {
            task.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> thrown = new AtomicReference<Throwable>();
        AtomicReference<String> raised = new AtomicReference<String>();
        Runnable scheduled =
                () -> {
                    try {
                        raised.set(Grug.errorRaisedBy(task));
                    } catch (Throwable failure) {
                        // The game's task queue would log this and carry on.
                        thrown.set(failure);
                    } finally {
                        latch.countDown();
                    }
                };
        // Scheduling is released too: the client runs its tasks while it holds the queue's
        // monitor, and a task there may want the script lock (a chunk packet destroys a block
        // entity's grug entity), so taking that monitor with the lock held deadlocks.
        // Only the client thread may enter the state while this call waits, and a chunk rebuild
        // it does in that time must not draw with a script, whose err would stop this call
        // (#836).
        GrugChunkGeometry.deferredThread = clientThread;
        try {
            Grug.runWithStateLockReleased(
                    () -> {
                        minecraft.addScheduledTask(scheduled);
                        await(latch);
                    },
                    clientThread);
        } finally {
            GrugChunkGeometry.deferredThread = null;
        }
        if (thrown.get() != null) {
            throw new RuntimeException("A task on the client thread failed", thrown.get());
        }
        // The client has no grug call to fail, so an error there is raised again on this one.
        if (raised.get() != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, raised.get());
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw Grug.fatal("interrupted while waiting for the client thread", e);
        }
    }

    @Override
    public double textWidth(String text) {
        return minecraft().fontRenderer.getStringWidth(text);
    }

    @Override
    public String languageCode() {
        return minecraft().gameSettings.language.toLowerCase(Locale.ROOT);
    }

    @Override
    public List<String> itemTooltipLines(Object itemObj) {
        ItemStack stack = new ItemStack((Item) itemObj);
        ITooltipFlag flag =
                minecraft().gameSettings.advancedItemTooltips
                        ? ITooltipFlag.TooltipFlags.ADVANCED
                        : ITooltipFlag.TooltipFlags.NORMAL;
        List<String> raw = stack.getTooltip(minecraft().player, flag);
        List<String> lines = new ArrayList<String>(raw.size());
        for (int index = 0; index < raw.size(); index++) {
            String colour = index == 0 ? stack.getRarity().color.toString() : "\u00a77";
            lines.add(colour + raw.get(index));
        }
        return lines;
    }

    @Override
    public boolean hasSound(String path) {
        return minecraft().getSoundHandler().getAccessor(new ResourceLocation(path)) != null;
    }

    @Override
    public void playUiSound(String path, double volume, double pitch) {
        onClientThread(
                () ->
                        minecraft()
                                .getSoundHandler()
                                .playSound(
                                        new PositionedSoundRecord(
                                                new ResourceLocation(path),
                                                SoundCategory.MASTER,
                                                (float) volume,
                                                (float) pitch,
                                                false,
                                                0,
                                                ISound.AttenuationType.NONE,
                                                0.0F,
                                                0.0F,
                                                0.0F)));
    }

    @Override
    public void chatSend(String text) {
        if (GrugReference.isCiChatSilenced()) {
            logInfo(text);
            return;
        }
        onClientThread(
                () ->
                        minecraft()
                                .ingameGUI
                                .getChatGUI()
                                .printChatMessage(new TextComponentString(text)));
    }

    @Override
    public boolean setPlayerPositionForTest(double x, double y, double z) {
        AtomicReference<Boolean> moved = new AtomicReference<Boolean>(false);
        onClientThread(() -> moved.set(movePlayer(x, y, z)));
        // A test reads its player back from the server's copy, which the client's movement packet
        // only reaches on a later tick.
        Object server = testPlayer();
        if (moved.get() && server instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) server;
            moveServerPlayer(x, y, z, player.rotationYaw, player.rotationPitch);
            teleported = true;
        }
        return moved.get();
    }

    private static boolean movePlayer(double x, double y, double z) {
        Minecraft minecraft = minecraft();
        EntityPlayer player = minecraft.player;
        boolean hasWorld = minecraft.world != null;
        boolean chunkLoaded =
                hasWorld && minecraft.world.isBlockLoaded(new BlockPos(x, y, z), false);
        if (!GrugTestPlayerMove.canMove(player != null, hasWorld, chunkLoaded)) {
            return false;
        }
        player.setPositionAndRotation(x, y, z, player.rotationYaw, player.rotationPitch);
        GrugTestPlayerPin.retarget(x, y, z);
        return true;
    }

    /** {@link #onClientThread(Runnable)} for a question with an answer. */
    private static <T> T askClientThread(Supplier<T> question) {
        AtomicReference<T> answer = new AtomicReference<T>();
        onClientThread(() -> answer.set(question.get()));
        return answer.get();
    }

    /**
     * Opens a block's GUI. The server's player takes a container over the server's block entity,
     * and the client a matching one over its own copy, both under one window id, so that a click is
     * the game's own window click.
     */
    @Override
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        TileEntity blockEntity = (TileEntity) blockEntityObj;
        BlockPos pos = blockEntity.getPos();
        GrugGuiBuilder layout = (GrugGuiBuilder) guiBuilderObj;
        if (!(playerObj instanceof EntityPlayerMP)) {
            GrugScreen1122.open(
                    (EntityPlayer) playerObj,
                    (IInventory) blockEntity,
                    layout,
                    pos.getX(),
                    pos.getY(),
                    pos.getZ());
            return;
        }

        EntityPlayerMP player = (EntityPlayerMP) playerObj;
        EntityPlayer local = minecraft().player;
        if (local == null || !local.getUniqueID().equals(player.getUniqueID())) {
            // A LAN guest's screen would otherwise open on the host.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "GUI.open: Opening a GUI for a player other than the local one is not"
                            + " supported yet.");
            return;
        }
        GrugContainer1122 simulated =
                new GrugContainer1122(
                        player,
                        (IInventory) blockEntity,
                        layout,
                        player.world,
                        pos.getX(),
                        pos.getY(),
                        pos.getZ());
        player.getNextWindowId();
        int windowId = player.currentWindowId;
        onClientThread(
                () -> {
                    TileEntity shown = minecraft().world.getTileEntity(pos);
                    // Until the client has its block entity the screen shows a stand-in: a click
                    // predicted on the server's own inventory would change the server's world.
                    IInventory inventory =
                            shown instanceof IInventory
                                    ? (IInventory) shown
                                    : new InventoryBasic(
                                            "grug",
                                            false,
                                            ((IInventory) blockEntity).getSizeInventory());
                    GrugScreen1122.open(
                            minecraft().player,
                            inventory,
                            layout,
                            pos.getX(),
                            pos.getY(),
                            pos.getZ());
                    minecraft().player.openContainer.windowId = windowId;
                });
        simulated.windowId = windowId;
        player.openContainer = simulated;
        // Sends the client every slot, once its screen is there to hold them.
        simulated.addListener(player);
        GrugSavedDataSync.opened(blockEntity);
    }

    @Override
    public boolean ownedScreensSupported() {
        return true;
    }

    @Override
    public void showOwnedScreen(GrugOwnedScreen screen) {
        onClientThread(() -> minecraft().displayGuiScreen(new GrugOwnedScreenHost(screen)));
    }

    @Override
    public void hideOwnedScreen(GrugOwnedScreen screen) {
        onClientThread(() -> GrugOwnedScreenHost.hideIfShowing(screen));
    }

    @Override
    public void pressWorldKey(int key, boolean ctrl) {
        onClientThread(() -> GrugOverlayHost.pressWorldKey(key, ctrl));
    }

    @Override
    public void pressGameKey(int key) {
        onClientThread(
                () -> {
                    int code = GrugOverlayHost.keyIndex(key);
                    KeyBinding.setKeyBindState(code, true);
                    KeyBinding.onTick(code);
                    KeyBinding.setKeyBindState(code, false);
                });
    }

    @Override
    public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
        return askClientThread(
                () -> {
                    GuiScreen screen = openScreenFor("press_screen_key");
                    return screen != null
                            && GrugOverlayHost.pressKey(screen, key, ctrl, shift, false, release);
                });
    }

    @Override
    public boolean pressScreenKeyAltgr(int key) {
        return askClientThread(
                () -> {
                    GuiScreen screen = openScreenFor("press_screen_key_altgr");
                    return screen != null && GrugOverlayHost.pressKeyAltgr(screen, key);
                });
    }

    @Override
    public boolean scrollScreen(double x, double y, double delta) {
        return askClientThread(
                () -> {
                    GuiScreen screen = openScreenFor("scroll_screen");
                    return screen != null
                            && GrugOverlayHost.scrollThroughScreen(screen, (int) x, (int) y, delta);
                });
    }

    @Override
    public boolean clickScreen(double x, double y, double button) {
        // A slot the test changed reaches the client with the next tick's sync. A press predicted
        // on the old stacks is applied but refused afterwards, and the server then ignores the
        // clicks that follow until the client confirms, so the client's menu is brought up to date.
        Object server = testPlayer();
        Container menu = server == null ? null : ((EntityPlayer) server).openContainer;
        // While an earlier click of this tick is unapplied the server's menu is older than the
        // client's prediction of it, which the copy would undo.
        int windowId = menu == null || GrugClickBarrier1122.pending() ? 0 : menu.windowId;
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        ItemStack[] carried = new ItemStack[1];
        if (menu != null) {
            for (ItemStack stack : menu.getInventory()) stacks.add(stack.copy());
            carried[0] = ((EntityPlayer) server).inventory.getItemStack().copy();
        }
        boolean clicked =
                askClientThread(
                        () -> {
                            Container shown = minecraft().player.openContainer;
                            if (windowId != 0 && shown.windowId == windowId) {
                                for (int slot = 0; slot < stacks.size(); slot++) {
                                    shown.putStackInSlot(slot, stacks.get(slot));
                                }
                                minecraft().player.inventory.setItemStack(carried[0]);
                            }
                            GuiScreen screen = openScreenFor("click_screen");
                            // A test's click is never the second half of a double click, which
                            // would
                            // gather the item back to the cursor rather than place it.
                            if (screen instanceof GuiContainer)
                                forgetLastClick((GuiContainer) screen);
                            boolean taken =
                                    screen != null
                                            && GrugOverlayHost.clickThroughScreen(
                                                    screen, (int) x, (int) y, (int) button);
                            GrugClickBarrier1122.follow();
                            return taken;
                        });
        // What the click changed, a screen it closed included, is not settled by the frames drawn
        // while this tick still runs: the server thread ticks far slower than the client draws.
        noteServerWrite();
        return clicked;
    }

    @Override
    public void releaseScreen(double x, double y, double button) {
        onClientThread(
                () -> {
                    GuiScreen screen = openScreenFor("release_screen", " to release on");
                    if (screen != null) {
                        GrugOverlayHost.releaseThroughScreen(
                                screen, (int) x, (int) y, (int) button);
                        GrugClickBarrier1122.follow();
                    }
                });
    }

    private static GuiScreen openScreenFor(String call) {
        return openScreenFor(call, "");
    }

    /** As above, with what the refusal says the screen was needed for. */
    private static GuiScreen openScreenFor(String call, String purpose) {
        GuiScreen screen = minecraft().currentScreen;
        // The empty screen stands for no screen, see GrugEmptyScreen1122.
        if (screen == null || screen instanceof GrugEmptyScreen1122) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext." + call + ": There is no screen open" + purpose + ".");
            return null;
        }
        return screen;
    }

    @Override
    public void rebuildScreen() {
        onClientThread(
                () -> {
                    GuiScreen screen = minecraft().currentScreen;
                    if (!(screen instanceof GrugOwnedScreenHost)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "TestTickContext.rebuild_screen: There is no mod screen open to"
                                        + " rebuild.");
                        return;
                    }
                    ((GrugOwnedScreenHost) screen).rebuild();
                });
    }

    @Override
    public double screenWidthForTest() {
        return askClientThread(
                () -> {
                    GuiScreen screen = minecraft().currentScreen;
                    return screen == null ? 0.0 : (double) screen.width;
                });
    }

    @Override
    public double guiLeftForTest() {
        return askClientThread(
                () -> {
                    GuiScreen screen = minecraft().currentScreen;
                    return screen instanceof GuiContainer
                            ? (double) ((GuiContainer) screen).getGuiLeft()
                            : 0.0;
                });
    }

    @Override
    public double guiTopForTest() {
        return askClientThread(
                () -> {
                    GuiScreen screen = minecraft().currentScreen;
                    return screen instanceof GuiContainer
                            ? (double) ((GuiContainer) screen).getGuiTop()
                            : 0.0;
                });
    }

    @Override
    public double guiWidthForTest() {
        return askClientThread(
                () -> {
                    GuiScreen screen = minecraft().currentScreen;
                    if (screen instanceof GrugOwnedScreenHost) return (double) screen.width;
                    return screen instanceof GuiContainer
                            ? (double) ((GuiContainer) screen).getXSize()
                            : 0.0;
                });
    }

    @Override
    public double guiHeightForTest() {
        return askClientThread(
                () -> {
                    GuiScreen screen = minecraft().currentScreen;
                    if (screen instanceof GrugOwnedScreenHost) return (double) screen.height;
                    return screen instanceof GuiContainer
                            ? (double) ((GuiContainer) screen).getYSize()
                            : 0.0;
                });
    }

    @Override
    public boolean repeatEventsEnabled() {
        return Keyboard.areRepeatEventsEnabled();
    }

    /**
     * The name the server's world has, since a client's own world is named {@code MpServer} and a
     * frame pass must answer what a test on the server reads.
     */
    @Override
    public String levelName(Object levelObj) {
        World level = (World) levelObj;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (!level.isRemote) {
            return super.levelName(levelObj);
        }
        if (server == null) {
            return joinedLevelName(super.levelName(levelObj));
        }
        return super.levelName(server.getWorld(0));
    }

    /**
     * A joined client has only a placeholder name, so the name of the server it dialled is used.
     */
    @GrugGenerated("a client with no integrated server joined a remote one: only the joined leg")
    private static String joinedLevelName(String placeholder) {
        ServerData data = minecraft().getCurrentServerData();
        String address = "";
        if (data != null) {
            // A bare host name is the game's default port, so it is written as the launch dials it.
            ServerAddress dialled = ServerAddress.fromString(data.serverIP);
            address = GrugLevelKey.address(dialled.getIP(), dialled.getPort());
        }
        String name = GrugLevelKey.name(address, placeholder);
        GrugJoinedLevel.observe(name, address);
        return name;
    }

    /**
     * The server's own travel, with no portal built at the far end: a portal would pull the player
     * back once its countdown ran out.
     */
    @Override
    public boolean setDimensionForTest(String dimension) {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse(dimension);
        Object server = testPlayer();
        if (parsed == null
                || !parsed.numbered()
                || parsed.number() < -1
                || parsed.number() > 1
                || !(server instanceof EntityPlayerMP)) {
            return false;
        }
        EntityPlayerMP player = (EntityPlayerMP) server;
        if (player.dimension != parsed.number()) {
            player.changeDimension(parsed.number(), (world, entity, yaw) -> {});
            // The travel's own position packets may still be on their way at the restore, as a
            // moved player's are (#3304).
            teleported = true;
            // The pin would otherwise hold the client at the coordinates of the level it left.
            GrugTestPlayerPin.retarget(player.posX, player.posY, player.posZ);
        }
        return player.dimension == parsed.number();
    }

    @Override
    public boolean clientBlockEntityPresent(double x, double y, double z) {
        BlockPos pos = new BlockPos(floor(x), floor(y), floor(z));
        // The chunk's map, since World.getTileEntity makes the entity a block is missing.
        return askClientThread(
                () -> {
                    if (minecraft().world == null) return false;
                    Chunk chunk =
                            minecraft()
                                    .world
                                    .getChunkProvider()
                                    .getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
                    return chunk != null && chunk.getTileEntityMap().containsKey(pos);
                });
    }

    private static final Field LAST_CLICK_SLOT = lastClickSlotField();

    private static Field lastClickSlotField() {
        for (String name : new String[] {"lastClickSlot", "field_146998_K"}) {
            try {
                Field field = GuiContainer.class.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException missing) {
                // The other name is the one this launch carries.
            }
        }
        throw Grug.fatal("GuiContainer carries neither lastClickSlot nor field_146998_K");
    }

    private static void forgetLastClick(GuiContainer screen) {
        try {
            LAST_CLICK_SLOT.set(screen, null);
        } catch (IllegalAccessException e) {
            throw Grug.fatal("GuiContainer's last clicked slot cannot be written", e);
        }
    }

    /** The server's cursor, which answers a click, and which a late packet cannot overwrite. */
    @Override
    public Object carriedItem() {
        Object server = testPlayer();
        if (server == null) return null;
        ItemStack stack = ((EntityPlayer) server).inventory.getItemStack();
        return stack.isEmpty() ? null : stack.getItem();
    }

    /** The stack on the cursor is the server's to answer a click with, so both sides hold it. */
    @Override
    public void setCarriedItem(Object itemObj) {
        Object server = testPlayer();
        if (server instanceof EntityPlayerMP) {
            ((EntityPlayerMP) server).inventory.setItemStack(stackOf((Item) itemObj));
        }
        onClientThread(() -> minecraft().player.inventory.setItemStack(stackOf((Item) itemObj)));
    }

    @Override
    public void deleteCarriedItem() {
        setCarriedItem(null);
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    private static ItemStack stackOf(Item item) {
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static Minecraft minecraft() {
        return Minecraft.getMinecraft();
    }

    /** A click on the fixture, run on the server, which owns the block and the held stack. */
    @Override
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.use_block")) return;
        // A right-click is the player's whichever copy of the level the test named.
        World world = (World) simulated(levelObj);
        EntityPlayer player = (EntityPlayer) testPlayer();
        BlockPos pos = new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        Block block = world.getBlockState(pos).getBlock();
        IBlockState state = world.getBlockState(pos);
        // The two runs of a real click, in its order: the client's prediction on its own copy,
        // then the server's.
        if (block instanceof GrugBlock) {
            onClientThread(
                    () -> {
                        World client = minecraft().world;
                        if (client != world
                                && client.provider.getDimension() == world.provider.getDimension()
                                && client.getBlockState(pos).getBlock() == block) {
                            ((GrugBlock) block).use(client, pos, minecraft().player, true);
                        }
                    });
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
                        0.5f,
                        0.5f,
                        0.5f)) {
            return;
        }
        ItemStack held = player.getHeldItemMainhand();
        if (held.isEmpty()) return;

        // A declined click places the held block against the face the eye sees.
        EnumFacing face =
                EnumFacing.values()[
                        GrugUseBlockFace.face(
                                testPlayerEye(minecraft().player),
                                pos.getX(),
                                pos.getY(),
                                pos.getZ())];
        BlockPos target = pos.offset(face);
        if (held.getItem() instanceof ItemBlock) {
            Block placedBlock = ((ItemBlock) held.getItem()).getBlock();
            world.setBlockState(target, placedBlock.getDefaultState(), 3);
            if (placedBlock instanceof GrugBlock) {
                ((GrugBlock) placedBlock).placed(world, target, player);
            }
        }
    }

    /**
     * The crack is drawn from the block's model, whose quads for no one side are the ones a render
     * export drew. A plain cube keeps all of its quads on the sides.
     */
    @Override
    public boolean miningCrackForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.mining_crack")) return false;
        BlockPos pos = new BlockPos(floor(x), floor(y), floor(z));
        return askClientThread(
                () -> {
                    World world = minecraft().world;
                    IBlockState state = world.getBlockState(pos);
                    if (state.getBlock().isAir(state, world, pos)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "TestTickContext.mining_crack: There is no block at "
                                        + pos.getX()
                                        + ", "
                                        + pos.getY()
                                        + ", "
                                        + pos.getZ()
                                        + ".");
                        return false;
                    }
                    IBakedModel model =
                            minecraft().getBlockRendererDispatcher().getModelForState(state);
                    // Drawn now rather than deferred, since the answer is wanted here.
                    Thread deferred = GrugChunkGeometry.deferredThread;
                    GrugChunkGeometry.deferredThread = null;
                    try {
                        IBlockState drawn = state.getBlock().getExtendedState(state, world, pos);
                        return !model.getQuads(drawn, null, 0).isEmpty();
                    } finally {
                        GrugChunkGeometry.deferredThread = deferred;
                    }
                });
    }

    @Override
    public boolean placedSupportedForTest() {
        return true;
    }
}
