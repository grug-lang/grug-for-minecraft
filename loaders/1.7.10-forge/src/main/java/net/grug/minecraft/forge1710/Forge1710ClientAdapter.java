package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;

import net.grug.minecraft.core.GrugForcedNormalization;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugScreenHandoff;
import net.grug.minecraft.core.GrugServerPark;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerMove;
import net.grug.minecraft.core.GrugTestPlayerPin;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.core.GrugUseBlockFace;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.forge1710.client.GrugBoxRenderer;
import net.grug.minecraft.forge1710.client.GrugContainer1710;
import net.grug.minecraft.forge1710.client.GrugOverlayHost;
import net.grug.minecraft.forge1710.client.GrugOwnedScreenHost;
import net.grug.minecraft.forge1710.client.GrugScreen1710;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemView;
import net.grug.minecraft.grug.GrugJoinedLevel;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugOwnedScreen;
import net.grug.minecraft.grug.GrugReference;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.multiplayer.ServerAddress;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.AchievementList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Timer;
import net.minecraft.world.World;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * The 1.7.10 Forge adapter of a running client: everything that names a client-only class.
 *
 * <p>The rest of the adapter lives in {@link Forge1710Adapter}, which a dedicated server loads too;
 * the game's dedicated server has no client classes on its classpath, so nothing in that class may
 * name one. The split is the shape 1.2.5 already uses, and it is what lets the client leg run the
 * suite while the dedicated leg keeps starting the server (#2438, #3039).
 *
 * <p>The runner ticks on the client thread while the integrated server is parked between two of its
 * ticks ({@link #SERVER_PARK}), so one call can act on both sides: the test's level, blocks and
 * inventories are the server's, and screens, frames and the test player's pose are the client's. A
 * client joined to a remote server has only its own.
 */
public class Forge1710ClientAdapter extends Forge1710Adapter {

    /** Parks the integrated server while the runner's tick runs on the client thread. */
    static final GrugServerPark SERVER_PARK = new GrugServerPark();

    /**
     * Earns every achievement in the client's stat file and drops the toasts, so neither the "Press
     * 'E' to open your inventory" hint nor an award's popup is drawn over a capture. The player
     * queues the hint only while the file lacks "Taking Inventory", and a server's statistics
     * packet pops an award only for one the file lacks. The server's file is left alone, because
     * unlocking there announces each achievement in chat.
     */
    @Override
    public Object meshViewer() {
        return Minecraft.getMinecraft().thePlayer;
    }

    @Override
    public void markAchievementsEarnedForTest() {
        Minecraft mc = minecraft();
        for (Object achievement : AchievementList.achievementList) {
            mc.thePlayer
                    .getStatFileWriter()
                    .func_150873_a(mc.thePlayer, (Achievement) achievement, 1);
        }
        mc.guiAchievement.clearAchievements();
    }

    // --- Level and player ---

    /** The server's world of the player's dimension, or the client's own on a remote server. */
    @Override
    public Object getLevel() {
        Minecraft mc = minecraft();
        MinecraftServer server = integratedServer();
        if (server == null || mc.theWorld == null) {
            return mc.theWorld;
        }
        return server.worldServerForDimension(mc.theWorld.provider.dimensionId);
    }

    /**
     * A client's own world is named by the server that simulates it, not by the placeholder, and a
     * world joined on another server by the address the join dialled.
     */
    @Override
    public String levelName(Object levelObj) {
        MinecraftServer server = integratedServer();
        World world = (World) levelObj;
        if (!world.isRemote) {
            return super.levelName(levelObj);
        }
        if (server == null) {
            return joinedLevelName(super.levelName(levelObj));
        }
        return super.levelName(server.worldServerForDimension(world.provider.dimensionId));
    }

    @GrugGenerated("a client with no integrated server joined a remote one: only the joined leg")
    private static String joinedLevelName(String placeholder) {
        ServerData data = minecraft().getCurrentServerData();
        String address = "";
        if (data != null) {
            // A bare host name is the game's default port, so it is written as the launch dials it.
            ServerAddress dialled = ServerAddress.func_78860_a(data.serverIP);
            address = GrugLevelKey.address(dialled.getIP(), dialled.getPort());
        }
        String name = GrugLevelKey.name(address, placeholder);
        GrugJoinedLevel.observe(name, address);
        return name;
    }

    @Override
    public Object clientLevel() {
        return minecraft().theWorld;
    }

    @GrugGenerated("a client with no integrated server joined a remote one: only the joined leg")
    private static MinecraftServer integratedServer() {
        return minecraft().isIntegratedServerRunning() ? MinecraftServer.getServer() : null;
    }

    /**
     * The server's copy of a player: the one whose inventory the game's rules read and write. A
     * client with no server of its own has only the player it was handed, and so does a click's
     * client prediction, which must leave the server's copy to the server's own run of the click.
     */
    @GrugGenerated("the no-server and no-such-player arms: a test's player is on its server")
    private static EntityPlayer serverSide(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        MinecraftServer server = integratedServer();
        if (player instanceof EntityPlayerMP
                || server == null
                || GrugBlockUse.inClientPrediction()) {
            return player;
        }
        EntityPlayerMP found =
                server.getConfigurationManager().getPlayerByUsername(player.getCommandSenderName());
        return found == null ? player : found;
    }

    /**
     * The client's copy of a player that a write to {@code server} has to be mirrored to, or null.
     * Only the client thread mirrors: a write made on the server's thread reaches the client by the
     * game's own inventory sync. Another player on a LAN world has no copy here.
     */
    @GrugGenerated(
            "the other-player and no-client-player arms: a test's player is the client's own")
    private static EntityPlayer clientCopy(Object playerObj, EntityPlayer server) {
        Minecraft mc = minecraft();
        if (!onClientThread()) {
            return null;
        }
        EntityPlayer client = (EntityPlayer) playerObj;
        if (client instanceof EntityPlayerMP) {
            client =
                    mc.thePlayer != null
                                    && mc.thePlayer
                                            .getCommandSenderName()
                                            .equals(client.getCommandSenderName())
                            ? mc.thePlayer
                            : null;
        }
        return client == server ? null : client;
    }

    /**
     * Writes both copies of a player's inventory, so a read in the same tick sees the write on
     * either side and the next sync has nothing to undo.
     */
    private static void onBothSides(Object playerObj, Consumer<EntityPlayer> write) {
        EntityPlayer server = serverSide(playerObj);
        write.accept(server);
        EntityPlayer client = clientCopy(playerObj, server);
        if (client != null) {
            write.accept(client);
        }
    }

    @GrugGenerated("asked only for a remote world's block entity: only the joined leg")
    @Override
    public boolean joinedRemoteServer() {
        return !minecraft().isIntegratedServerRunning();
    }

    @Override
    public Object testPlayer() {
        return minecraft().thePlayer;
    }

    /**
     * This generation keeps the player's {@code posY} at the eye and computes the feet from the
     * collision box, so the eye a capture is drawn from is the raw position.
     */
    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        return new Vec3(player.posX, player.posY, player.posZ);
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
    public boolean isWorldReady(Object playerObj) {
        Minecraft mc = minecraft();
        World world = mc.theWorld;
        EntityPlayer player = (EntityPlayer) (playerObj != null ? playerObj : mc.thePlayer);
        if (world == null || player == null) {
            return false;
        }
        return GrugWorldReady.isReady(
                (x, y, z) -> isAir(world, x, y, z),
                player.posX,
                player.boundingBox.minY,
                player.posZ);
    }

    // --- Held item and inventory ---

    @Override
    public Object getHeldItem(Object playerObj) {
        ItemStack stack = serverSide(playerObj).inventory.getCurrentItem();
        return stack != null ? stack.getItem() : null;
    }

    @Override
    public void setHeldItem(Object playerObj, Object itemObj) {
        onBothSides(
                playerObj,
                player ->
                        player.inventory.setInventorySlotContents(
                                player.inventory.currentItem,
                                itemObj == null ? null : new ItemStack((Item) itemObj)));
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        onBothSides(
                playerObj,
                player -> {
                    ItemStack stack = player.inventory.getCurrentItem();
                    if (stack != null) {
                        stack.stackSize = count;
                    }
                });
    }

    @Override
    public double getHeldCount(Object playerObj) {
        ItemStack stack = serverSide(playerObj).inventory.getCurrentItem();
        return stack == null ? 0.0 : stack.stackSize;
    }

    @Override
    public void giveItemCountToPlayer(Object playerObj, Object itemObj, int count) {
        EntityPlayer server = serverSide(playerObj);
        // What does not fit is dropped once, in the simulated world. A client's copy only takes
        // what fits, or it would hold an item entity the server does not have.
        if (server instanceof EntityPlayerMP || integratedServer() == null) {
            super.giveItemCountToPlayer(server, itemObj, count);
        } else {
            server.inventory.addItemStackToInventory(new ItemStack((Item) itemObj, count));
        }
        EntityPlayer client = clientCopy(playerObj, server);
        if (client != null) {
            client.inventory.addItemStackToInventory(new ItemStack((Item) itemObj, count));
        }
    }

    @Override
    public double countInventoryItem(Object playerObj, Object itemObj) {
        return super.countInventoryItem(serverSide(playerObj), itemObj);
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        onBothSides(playerObj, player -> super.clearInventoryOf(player));
    }

    @Override
    public void healOf(Object playerObj) {
        onBothSides(playerObj, player -> super.healOf(player));
    }

    // --- Screens ---

    @Override
    public void openInventory(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        if (player == null) {
            return;
        }
        // The player's own inventory is window 0, so the container a click belongs to is the
        // player's own rather than whatever this client had open before (#1094).
        onBothSides(player, Forge1710ClientAdapter::dropContainer);
        minecraft().displayGuiScreen(new GuiInventory(minecraft().thePlayer));
    }

    @Override
    public void closeOpenScreenForTest() {
        EntityPlayer player = minecraft().thePlayer;
        if (player != null) {
            closeServerWindow(player);
            onBothSides(player, Forge1710ClientAdapter::dropContainer);
        }
        // Not null: a headless client is never the active window, so 1.7.10's focus check would put
        // its in-game menu up over the next frame and pause the world behind it. See
        // GrugEmptyScreen1710.
        minecraft().displayGuiScreen(new GrugEmptyScreen1710());
    }

    /**
     * Closes on the server what a container screen's own close would, the player's own inventory
     * included, so a carried stack is dropped in the server's world.
     */
    @GrugGenerated("the no-server arm: only the joined leg, which the gate does not count")
    private static void closeServerWindow(EntityPlayer player) {
        EntityPlayer server = serverSide(player);
        if (server != player && minecraft().currentScreen instanceof GuiContainer) {
            server.openContainer.onContainerClosed(server);
            server.openContainer = server.inventoryContainer;
        }
    }

    /**
     * Leaves a player with no open block screen. No packet is sent: one would reach the client
     * after the screen that replaces this one and close that.
     */
    private static void dropContainer(EntityPlayer player) {
        if (player.openContainer != player.inventoryContainer) {
            player.openContainer.onContainerClosed(player);
            player.openContainer = player.inventoryContainer;
        }
    }

    @Override
    public boolean isScreenOpenForTest() {
        return GrugTestScreens.isOpen(minecraft().currentScreen, GrugEmptyScreen1710.class);
    }

    @Override
    public long screenIdentityForTest() {
        return isScreenOpenForTest() ? GrugTestScreens.identityOf(minecraft().currentScreen) : 0;
    }

    @Override
    public void setGuiScale(int scale) {
        Minecraft mc = minecraft();
        mc.gameSettings.guiScale = scale;
        GuiScreen screen = mc.currentScreen;
        if (!GrugTestScreens.isOpen(screen, GrugEmptyScreen1710.class)) {
            return;
        }
        ScaledResolution scaled = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        screen.setWorldAndResolution(mc, scaled.getScaledWidth(), scaled.getScaledHeight());
    }

    @Override
    public void clearChatForTest() {
        minecraft().ingameGUI.getChatGUI().clearChatMessages();
    }

    // --- Clock ---

    @Override
    public double maxGameSpeed() {
        // The integrated server's clock cannot be raised here, and the runner ticks with it.
        return integratedServer() != null ? 1 : CLIENT_TICKS_PER_FRAME;
    }

    @Override
    public boolean setGameSpeed(double speed) {
        ((Timer) readTimer(minecraft())).timerSpeed = (float) speed;
        return true;
    }

    private static final Field TIMER = timerField();

    private static Field timerField() {
        for (Field field : Minecraft.class.getDeclaredFields()) {
            if (field.getType() == Timer.class) {
                field.setAccessible(true);
                return field;
            }
        }
        throw Grug.fatal("Minecraft has no Timer field");
    }

    @GrugGenerated(
            "reflection: the field is found by type and made accessible, so its catch cannot fire")
    private static Object readTimer(Minecraft minecraft) {
        try {
            return TIMER.get(minecraft);
        } catch (IllegalAccessException e) {
            throw Grug.fatal("Minecraft's Timer field cannot be read", e);
        }
    }

    /** The capabilities the force found, so the restore puts back exactly that. */
    private boolean normalizeWasOn;

    private boolean rescaleNormalWasOn;

    /** This version's item draw uses the game's fixed-function lighting. */
    @Override
    public boolean canForceNormalizationForTest() {
        return true;
    }

    @Override
    public boolean forceNormalizationForTest() {
        normalizeWasOn = GL11.glIsEnabled(GL11.GL_NORMALIZE);
        rescaleNormalWasOn = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_NORMALIZE);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        return GL11.glIsEnabled(GL11.GL_NORMALIZE) & GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
    }

    @Override
    public boolean restoreNormalizationAfterTest() {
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
    }

    @Override
    public boolean normalizationEnabledForTest() {
        return GL11.glIsEnabled(GL11.GL_NORMALIZE) & GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
    }

    /**
     * One pass of the game's own mining overlay over the block, at the middle of the break, drawn
     * from the client's world, which is what a frame draws.
     */
    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public boolean miningCrackForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.mining_crack")) return false;
        Minecraft mc = minecraft();
        int blockX = floor(x);
        int blockY = floor(y);
        int blockZ = floor(z);
        if (mc.thePlayer == null || mc.theWorld.getBlock(blockX, blockY, blockZ) == Blocks.air) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.mining_crack: There is no block or no player to mine "
                            + blockX
                            + ", "
                            + blockY
                            + ", "
                            + blockZ
                            + " with.");
            return false;
        }
        // Any breaker id no entity has: the entry is taken out again below.
        int breaker = -1;
        GrugBoxRenderer.resetOverlayProbe();
        mc.renderGlobal.destroyBlockPartially(breaker, blockX, blockY, blockZ, 5);
        mc.renderGlobal.drawBlockDamageTexture(Tessellator.instance, mc.thePlayer, 0.0F);
        mc.renderGlobal.destroyBlockPartially(breaker, blockX, blockY, blockZ, -1);
        return GrugBoxRenderer.overlayDrew();
    }

    // --- Settling and frames ---

    @Override
    public boolean isWorldSettled() {
        Minecraft mc = minecraft();
        World world = mc.theWorld;
        if (world == null) {
            return false;
        }
        MinecraftServer server = integratedServer();
        if (server != null && server.getTickCounter() < sentByServerTick) {
            return false;
        }
        // What the client is owed is what the simulated world holds now, not the client's copy.
        World simulated = (World) getLevel();
        boolean blocksArrived = blockSync.settled((x, y, z) -> getBlock(simulated, x, y, z));
        if (GrugRenderSettle.relightDue(pendingClientRelight != null, blocksArrived)) {
            // The client computes its own light, and only now holds the blocks it follows from.
            GrugRoomLight1710.sweep(world, pendingClientRelight);
            pendingClientRelight = null;
            renderSettle.noteBusy();
        }
        boolean diagnosed =
                renderSettle.settledNow(handMovedNow(mc), blocksArrived, screenIdentityForTest());
        if (!diagnosed && System.nanoTime() - lastDiagnosis > 3_000_000_000L) {
            lastDiagnosis = System.nanoTime();
            System.out.println(String.format(
                    "[DIAG] blocks=%s hand=%s pending=%s chunks=%s screen=%s settled=%s",
                    blocksArrived,
                    handMovedNow(mc),
                    frameHadPendingWork(mc),
                    chunkPending(mc),
                    screenIdentityForTest(),
                    renderSettle.settled()));
        }
        return diagnosed;
    }

    @Override
    public void onFrameRendered() {
        Minecraft mc = minecraft();
        World world = mc.theWorld;
        boolean blocksPending =
                world != null && blockSync.onFrame((x, y, z) -> getBlock(world, x, y, z));
        renderSettle.onFrame(
                GrugTestCamera.frameBusy(
                        frameHadPendingWork(mc), testPlayerSnapped, mc.thePlayer, CAMERA_VIEW),
                blocksPending,
                screenIdentityForTest());
    }

    private static final GrugTestCamera.View CAMERA_VIEW =
            new GrugTestCamera.View() {
                @Override
                public float yaw(Object player) {
                    return ((EntityPlayer) player).rotationYaw;
                }

                @Override
                public float pitch(Object player) {
                    return ((EntityPlayer) player).rotationPitch;
                }

                @Override
                public float previousYaw(Object player) {
                    return ((EntityPlayer) player).prevRotationYaw;
                }

                @Override
                public float previousPitch(Object player) {
                    return ((EntityPlayer) player).prevRotationPitch;
                }

                @Override
                public float armYaw(Object player) {
                    return ((EntityPlayerSP) player).renderArmYaw;
                }

                @Override
                public float armPitch(Object player) {
                    return ((EntityPlayerSP) player).renderArmPitch;
                }

                @Override
                public float previousArmYaw(Object player) {
                    return ((EntityPlayerSP) player).prevRenderArmYaw;
                }

                @Override
                public float previousArmPitch(Object player) {
                    return ((EntityPlayerSP) player).prevRenderArmPitch;
                }

                @Override
                public void level(Object player) {
                    EntityPlayerSP target = (EntityPlayerSP) player;
                    target.rotationYaw = 0.0F;
                    target.rotationPitch = 0.0F;
                    target.prevRotationYaw = 0.0F;
                    target.prevRotationPitch = 0.0F;
                    target.renderArmYaw = 0.0F;
                    target.renderArmPitch = 0.0F;
                    target.prevRenderArmYaw = 0.0F;
                    target.prevRenderArmPitch = 0.0F;
                }
            };

    private boolean frameHadPendingWork(Minecraft mc) {
        EntityPlayer player = mc.thePlayer;
        return GrugRenderSettle.frameHadPendingWork(
                        mc.displayWidth,
                        mc.displayHeight,
                        mc.renderGlobal,
                        player,
                        chunkPending(mc))
                || handMoved(mc, player);
    }

    @GrugGenerated(
            "the no-renderer and no-player arms: a settle wait runs in a world with a player")
    private boolean handMovedNow(Minecraft mc) {
        EntityPlayer player = mc.thePlayer;
        if (mc.renderGlobal == null || player == null) {
            return true;
        }
        return handMoved(mc, player);
    }

    private boolean handMoved(Minecraft mc, EntityPlayer player) {
        return GrugRenderSettle.handMoved(
                GrugHandAccess1710.equippedProgress(mc.entityRenderer.itemRenderer),
                GrugHandAccess1710.prevEquippedProgress(mc.entityRenderer.itemRenderer),
                0.0F,
                0.0F,
                player.getSwingProgress(1.0F),
                player.getSwingProgress(0.0F));
    }

    private boolean chunkPending(Minecraft mc) {
        EntityPlayer player = mc.thePlayer;
        if (player == null || mc.renderGlobal == null) {
            return false;
        }
        for (Object entry : pendingRenderers(mc.renderGlobal)) {
            WorldRenderer chunk = (WorldRenderer) entry;
            if (GrugRenderSettle.chunkPending(
                    chunk.isInFrustum, chunk.distanceToEntitySquared(player))) {
                return true;
            }
        }
        return false;
    }

    @GrugGenerated(
            "reflection: the field is looked up once and made accessible, so its catch cannot fire")
    private static List<?> pendingRenderers(RenderGlobal renderGlobal) {
        return (List<?>) readRenderers(renderGlobal);
    }

    @GrugGenerated("reflection: the field is accessible, so its catch cannot fire")
    private static Object readRenderers(RenderGlobal renderGlobal) {
        try {
            return RENDERERS_TO_UPDATE.get(renderGlobal);
        } catch (IllegalAccessException e) {
            throw Grug.fatal("Could not read RenderGlobal.worldRenderersToUpdate", e);
        }
    }

    /**
     * {@code RenderGlobal}'s pending chunk rebuilds. Its MCP name exists only while this class is
     * compiled, because the launched game carries the SRG name the loader jar is reobfuscated to,
     * so the lookup is by the SRG name at runtime.
     */
    private static final Field RENDERERS_TO_UPDATE = renderersToUpdateField();

    private static Field renderersToUpdateField() {
        Field field = fieldOrNull(RenderGlobal.class, "worldRenderersToUpdate");
        if (field == null) {
            field = fieldOrNull(RenderGlobal.class, "field_72767_j");
        }
        if (field == null) {
            throw Grug.fatal("RenderGlobal has no worldRenderersToUpdate field");
        }
        field.setAccessible(true);
        return field;
    }

    private static Field fieldOrNull(Class<?> owner, String name) {
        try {
            return owner.getDeclaredField(name);
        } catch (NoSuchFieldException missing) {
            return null;
        }
    }

    // --- Player snap and hold ---

    boolean testPlayerSnapped = false;
    private double savedX, savedY, savedZ;
    private float savedYaw, savedPitch;

    @Override
    public void snapPlayerForTestOnClient() {
        EntityPlayer player = minecraft().thePlayer;
        if (player == null) {
            throw Grug.fatal(
                    "The test runner: there is no local player to snap to their block centre.");
        }
        savedX = player.posX;
        savedY = player.posY;
        savedZ = player.posZ;
        savedYaw = player.rotationYaw;
        savedPitch = player.rotationPitch;
        testPlayerSnapped = true;
        player.setPositionAndRotation(
                GrugTestPlayerSnap.blockCentre(savedX),
                savedY,
                GrugTestPlayerSnap.blockCentre(savedZ),
                0.0F,
                0.0F);
        GrugTestPlayerPin.hold(
                GrugTestPlayerSnap.blockCentre(savedX),
                GrugTestOrigin.feetOfEye(savedY),
                GrugTestPlayerSnap.blockCentre(savedZ));
    }

    @Override
    public void restorePlayerAfterTest() {
        if (!testPlayerSnapped) {
            return;
        }
        testPlayerSnapped = false;
        GrugTestPlayerPin.release();
        EntityPlayer player = minecraft().thePlayer;
        if (player != null) {
            player.setPositionAndRotation(savedX, savedY, savedZ, savedYaw, savedPitch);
            // Told to the server too, or it judges the way back from a far move as too fast and
            // pulls the client to where the test left it.
            EntityPlayer server = serverSide(player);
            if (server instanceof EntityPlayerMP) {
                ((EntityPlayerMP) server)
                        .playerNetServerHandler.setPlayerLocation(
                                savedX,
                                savedY - GrugTestOrigin.EYE_HEIGHT,
                                savedZ,
                                savedYaw,
                                savedPitch);
            }
        }
    }

    /**
     * Holds the player at the pose the snap wrote, once per client tick at its head. This version's
     * {@code posY} is the eye, so the feet the pose names are lifted by the game's eye height
     * before they are written.
     */
    @GrugGenerated(
            "the no-player arm: a tick that runs before the world has a player is not reached in"
                    + " this loader's counted runs")
    public static void holdPlayerForTest(EntityPlayer player) {
        GrugTestPlayerPin.Pose pose = GrugTestPlayerPin.poseFor(player != null);
        if (pose == null) {
            return;
        }
        player.setPosition(pose.x, GrugTestOrigin.clientEye(pose.y), pose.z);
        player.prevPosX = pose.x;
        player.prevPosZ = pose.z;
        player.lastTickPosX = pose.x;
        player.lastTickPosZ = pose.z;
        player.motionX = 0.0;
        player.motionY = 0.0;
        player.motionZ = 0.0;
    }

    /**
     * Levels the held player's view, at the tail of the client tick. The hold zeroes the velocity
     * at the head of the tick and the physics then applies gravity, so the player ends the tick
     * airborne and the game tilts the camera toward {@code atan(-velocityY * 0.2) * 15}, 0.235
     * degrees, which draws the world 2 px off the level view (#2415).
     */
    public static void levelHeldPlayer(EntityPlayer player, boolean joinedCapturePending) {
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

    // --- Captures ---

    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        Minecraft mc = minecraft();
        String bad = checkCoordinate("x1", x1, GrugScreenshots.WIDTH);
        if (bad == null) bad = checkCoordinate("y1", y1, GrugScreenshots.HEIGHT);
        if (bad == null) bad = checkCoordinate("x2", x2, GrugScreenshots.WIDTH);
        if (bad == null) bad = checkCoordinate("y2", y2, GrugScreenshots.HEIGHT);
        if (bad == null
                && (mc.displayWidth != GrugScreenshots.WIDTH
                        || mc.displayHeight != GrugScreenshots.HEIGHT)) {
            bad =
                    "the window is "
                            + mc.displayWidth
                            + "x"
                            + mc.displayHeight
                            + ", but screenshot tests are captured at "
                            + GrugScreenshots.WIDTH
                            + "x"
                            + GrugScreenshots.HEIGHT;
        }
        if (bad != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.capture: " + bad);
            return null;
        }
        int left = (int) x1;
        int top = (int) y1;
        int right = (int) x2;
        int bottom = (int) y2;
        if (right <= left || bottom <= top) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Screenshot.capture: the rectangle is empty, since ("
                            + right
                            + ","
                            + bottom
                            + ") is not below and right of ("
                            + left
                            + ","
                            + top
                            + ")");
            return null;
        }
        try {
            return captureRectangle(left, top, right, bottom, mc.displayHeight);
        } catch (RuntimeException e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "Screenshot.capture: the pixel readback failed: " + e);
            return null;
        }
    }

    private static String checkCoordinate(String name, double value, int limit) {
        if (value < 0 || value > limit) {
            return name
                    + " is "
                    + (int) value
                    + ", which is outside the "
                    + GrugScreenshots.WIDTH
                    + "x"
                    + GrugScreenshots.HEIGHT
                    + " frame (0 to "
                    + limit
                    + ")";
        }
        return null;
    }

    /**
     * Reads back a rectangle of the frame currently on screen. This runs from the client tick,
     * after the previous frame was drawn and before the next one, so the frame of interest is the
     * most recent one, which LWJGL 2 leaves in the back buffer.
     */
    private static BufferedImage captureRectangle(
            int x1, int y1, int x2, int y2, int windowHeight) {
        int width = x2 - x1;
        int height = y2 - y1;
        int glY = windowHeight - y2;
        ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4);
        GL11.glReadPixels(x1, glY, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        int glError = GL11.glGetError();
        if (glError != GL11.GL_NO_ERROR) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Screenshot.capture: glReadPixels failed with GL error 0x"
                            + Integer.toHexString(glError)
                            + ", so the capture cannot be trusted.");
            return null;
        }
        return buildImage(pixels, width, height);
    }

    /** Builds the image from a readback, top row first. */
    private static BufferedImage buildImage(ByteBuffer pixels, int width, int height) {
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

    // --- Capabilities this slice does not wire yet ---

    /** The id of the last container opened, which the server and its client name a window by. */
    private int windowId = 0;

    /**
     * Opens a mod's screen on the client over a container the server holds, so a click moves the
     * server's items and takes its crafted output.
     */
    @Override
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        TileEntity tile = (TileEntity) blockEntityObj;
        GrugGuiBuilder layout = (GrugGuiBuilder) guiBuilderObj;
        Minecraft mc = minecraft();
        int x = tile.xCoord;
        int y = tile.yCoord;
        int z = tile.zCoord;
        // A click's prediction leaves the screen to the server's run of the same click.
        if (GrugBlockUse.inClientPrediction()) {
            return;
        }
        EntityPlayer player = serverSide(playerObj);
        if (!(player instanceof EntityPlayerMP)) {
            GrugScreen1710.open(player, (IInventory) tile, layout, x, y, z, 0);
            return;
        }
        EntityPlayerMP server = (EntityPlayerMP) player;
        if (mc.thePlayer == null
                || !mc.thePlayer.getCommandSenderName().equals(server.getCommandSenderName())) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "GUI.open: Opening a GUI for a player other than the local one is not"
                            + " supported yet.");
            return;
        }
        IInventory serverInventory = (IInventory) server.worldObj.getTileEntity(x, y, z);
        // A redraw keeps the carried stack, which the closing container would otherwise drop.
        ItemStack carried = null;
        if (server.openContainer instanceof GrugContainer1710) {
            carried = server.inventory.getItemStack();
            server.inventory.setItemStack(null);
        }
        dropContainer(server);
        GrugContainer1710 container =
                new GrugContainer1710(server, serverInventory, layout, server.worldObj, x, y, z);
        windowId = windowId % 100 + 1;
        container.windowId = windowId;
        server.openContainer = container;
        server.inventory.setItemStack(carried);
        SCREENS.request(
                new PendingScreen(server, container, serverInventory, layout, tile, windowId));
        // A test's call is on the client thread with the server parked, so it does both halves now.
        // A real click is on the server's thread, which must not touch the client's screen.
        if (onClientThread()) {
            openPendingScreen();
            sendPendingScreen();
        }
    }

    /** Opens an item's own screen, which has no block entity on either side. */
    @Override
    public void openItemGui(Object playerObj, Object guiBuilderObj) {
        GrugGuiBuilder layout = (GrugGuiBuilder) guiBuilderObj;
        if (GrugBlockUse.inClientPrediction()) {
            return;
        }
        EntityPlayer player = serverSide(playerObj);
        if (!(player instanceof EntityPlayerMP)) {
            GrugScreen1710.openItem(player, layout, 0, false);
            return;
        }
        EntityPlayerMP server = (EntityPlayerMP) player;
        ItemStack carried = null;
        if (server.openContainer instanceof GrugContainer1710) {
            ((GrugContainer1710) server.openContainer).redrawn = true;
            carried = server.inventory.getItemStack();
            server.inventory.setItemStack(null);
        }
        dropContainer(server);
        GrugContainer1710 container =
                new GrugContainer1710(
                        server,
                        new InventoryBasic("Item", false, 0),
                        layout,
                        server.worldObj,
                        0,
                        0,
                        0);
        windowId = windowId % 100 + 1;
        container.windowId = windowId;
        server.openContainer = container;
        server.inventory.setItemStack(carried);
        SCREENS.request(new PendingScreen(server, container, null, layout, null, windowId));
        if (onClientThread()) {
            openPendingScreen();
            sendPendingScreen();
        }
    }

    @Override
    public double screenHeightForTest() {
        GuiScreen screen = minecraft().currentScreen;
        return screen == null ? 0.0 : screen.height;
    }

    @Override
    public double terminalRowsForTest() {
        GuiScreen screen = minecraft().currentScreen;
        return screen instanceof GrugScreen1710 ? ((GrugScreen1710) screen).terminalRows() : 0.0;
    }

    @Override
    public List<GrugItemView> openItemViews() {
        GuiScreen screen = minecraft().currentScreen;
        return screen instanceof GrugScreen1710
                ? ((GrugScreen1710) screen).itemViews()
                : Collections.<GrugItemView>emptyList();
    }

    /** A container the server has opened, on its way to the client's screen. */
    private static final class PendingScreen {
        final EntityPlayerMP player;
        final GrugContainer1710 container;
        final IInventory serverInventory;
        final GrugGuiBuilder layout;
        final TileEntity tile;
        final int windowId;

        PendingScreen(
                EntityPlayerMP player,
                GrugContainer1710 container,
                IInventory serverInventory,
                GrugGuiBuilder layout,
                TileEntity tile,
                int windowId) {
            this.player = player;
            this.container = container;
            this.serverInventory = serverInventory;
            this.layout = layout;
            this.tile = tile;
            this.windowId = windowId;
        }
    }

    private static final GrugScreenHandoff<PendingScreen> SCREENS =
            new GrugScreenHandoff<PendingScreen>();

    /** Opens the screen of a container the server opened. Called on the client thread. */
    static void openPendingScreen() {
        // A click made as the world was left has no screen to open.
        if (minecraft().theWorld != null) {
            SCREENS.openOnClient(Forge1710ClientAdapter::showScreen);
        }
    }

    private static void showScreen(PendingScreen screen) {
        Minecraft mc = minecraft();
        if (screen.tile == null) {
            GrugScreen1710.openItem(mc.thePlayer, screen.layout, screen.windowId, false);
            return;
        }
        int x = screen.tile.xCoord;
        int y = screen.tile.yCoord;
        int z = screen.tile.zCoord;
        TileEntity clientTile = mc.theWorld.getTileEntity(x, y, z);
        GrugScreen1710.open(
                mc.thePlayer,
                clientTile instanceof IInventory ? (IInventory) clientTile : screen.serverInventory,
                screen.layout,
                x,
                y,
                z,
                screen.windowId);
    }

    /**
     * Sends a container's contents once the client has its screen, which drops contents that come
     * before it. Called on the thread that owns the server.
     */
    static void sendPendingScreen() {
        SCREENS.sendOnServer(
                screen -> {
                    if (screen.player.openContainer == screen.container) {
                        screen.container.onCraftGuiOpened(screen.player);
                        // A number saved while nothing drew and no screen was open was never sent
                        // (#3133).
                        if (screen.tile != null) GrugSavedDataSync.opened(screen.tile);
                    }
                });
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.use_block")) return;
        World world = (World) levelObj;
        EntityPlayer viewer = minecraft().thePlayer;
        MinecraftServer server = integratedServer();
        // A right-click is the player's whichever copy of the level the test named.
        if (server != null && world.isRemote) {
            world = server.worldServerForDimension(world.provider.dimensionId);
        }
        EntityPlayer player = viewer == null || world.isRemote ? viewer : serverSide(viewer);
        int blockX = floor(x);
        int blockY = floor(y);
        int blockZ = floor(z);
        Block block = world.getBlock(blockX, blockY, blockZ);
        if (player == null || block == Blocks.air) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block: There is no block or no player to right-click "
                            + blockX
                            + ", "
                            + blockY
                            + ", "
                            + blockZ
                            + " with.");
            return;
        }
        renderSettle.noteBusy();
        // Called on the block itself, on the world the caller named.
        int side = GrugUseBlockFace.face(testPlayerEye(viewer), blockX, blockY, blockZ);
        // The two runs of a real click, in its order: the client's prediction on its own copy,
        // then the server's.
        World client = minecraft().theWorld;
        if (block instanceof GrugBlock
                && client != world
                && client.provider.dimensionId == world.provider.dimensionId
                && client.getBlock(blockX, blockY, blockZ) == block) {
            block.onBlockActivated(client, blockX, blockY, blockZ, viewer, side, 0.5F, 0.5F, 0.5F);
        }
        boolean handled =
                block.onBlockActivated(
                        world, blockX, blockY, blockZ, player, side, 0.5F, 0.5F, 0.5F);
        ItemStack stack = player.inventory.getCurrentItem();
        if (GrugBlockUse.heldItemUseFollows(!handled, stack != null)) {
            stack.tryPlaceItemIntoWorld(
                    player, world, blockX, blockY, blockZ, side, 0.5F, 0.5F, 0.5F);
            // The game's own click empties the hand a use spent the last item of.
            if (stack.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
    }

    @Override
    public double textWidth(String text) {
        return minecraft().fontRendererObj.getStringWidth(text);
    }

    @Override
    public String languageCode() {
        return minecraft().gameSettings.language.toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    @GrugGenerated("reads the client's own tooltip: a unit test has no game")
    @SuppressWarnings("unchecked")
    public List<String> itemTooltipLines(Object itemObj) {
        ItemStack stack = new ItemStack((Item) itemObj);
        List<Object> raw =
                stack.getTooltip(
                        minecraft().thePlayer, minecraft().gameSettings.advancedItemTooltips);
        List<String> lines = new ArrayList<String>(raw.size());
        for (int index = 0; index < raw.size(); index++) {
            Object line = raw.get(index);
            String colour = index == 0 ? stack.getRarity().rarityColor.toString() : "\u00a77";
            lines.add(colour + (line == null ? "" : line.toString()));
        }
        return lines;
    }

    @Override
    public Object carriedItem() {
        ItemStack stack = serverSide(minecraft().thePlayer).inventory.getItemStack();
        return stack == null ? null : stack.getItem();
    }

    @Override
    public void setCarriedItem(Object itemObj) {
        onBothSides(
                minecraft().thePlayer,
                player ->
                        player.inventory.setItemStack(
                                itemObj == null ? null : new ItemStack((Item) itemObj)));
    }

    @Override
    public void deleteCarriedItem() {
        setCarriedItem(null);
    }

    @Override
    public void chatSend(String text) {
        if (GrugReference.isCiChatSilenced()) {
            logInfo(text);
            return;
        }
        minecraft().ingameGUI.getChatGUI().printChatMessage(new ChatComponentText(text));
    }

    @Override
    public boolean hasSound(String path) {
        return minecraft().getSoundHandler().getSound(new ResourceLocation(path)) != null;
    }

    @Override
    public void playUiSound(String path, double volume, double pitch) {
        minecraft()
                .getSoundHandler()
                .playSound(
                        new PositionedSoundRecord(
                                new ResourceLocation(path),
                                (float) volume,
                                (float) pitch,
                                0.0F,
                                0.0F,
                                0.0F));
    }

    @Override
    public boolean ownedScreensSupported() {
        return true;
    }

    @Override
    public void showOwnedScreen(GrugOwnedScreen screen) {
        minecraft().displayGuiScreen(new GrugOwnedScreenHost(screen));
    }

    @Override
    public void hideOwnedScreen(GrugOwnedScreen screen) {
        GrugOwnedScreenHost.hideIfShowing(screen);
    }

    @Override
    public void pressWorldKey(int key, boolean ctrl) {
        GrugOverlayHost.pressWorldKey(key, ctrl);
    }

    @Override
    public void pressGameKey(int key) {
        int code = GrugOverlayHost.keyIndex(key);
        KeyBinding.setKeyBindState(code, true);
        KeyBinding.onTick(code);
        KeyBinding.setKeyBindState(code, false);
    }

    @Override
    public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
        GuiScreen screen = openScreenFor("press_screen_key", "press");
        return screen != null && GrugOverlayHost.pressKey(screen, key, ctrl, shift, false, release);
    }

    @Override
    public boolean pressScreenKeyAltgr(int key) {
        GuiScreen screen = openScreenFor("press_screen_key_altgr", "press");
        return screen != null && GrugOverlayHost.pressKeyAltgr(screen, key);
    }

    @Override
    public boolean scrollScreen(double x, double y, double delta) {
        GuiScreen screen = openScreenFor("scroll_screen", "scroll");
        if (screen != null) prepareScreenInput(screen);
        return screen != null
                && GrugOverlayHost.scrollThroughScreen(screen, (int) x, (int) y, delta);
    }

    @Override
    public boolean clickScreen(double x, double y, double button) {
        GuiScreen screen = openScreenFor("click_screen", "click");
        if (screen == null) {
            return false;
        }
        prepareScreenInput(screen);
        boolean taken = GrugOverlayHost.clickThroughScreen(screen, (int) x, (int) y, (int) button);
        MinecraftServer server = integratedServer();
        if (server != null) {
            lastClickServerTick = server.getTickCounter();
        }
        return taken;
    }

    @Override
    public void releaseScreen(double x, double y, double button) {
        GuiScreen screen = openScreenFor("release_screen", "release on");
        if (screen != null) {
            GrugOverlayHost.releaseThroughScreen(screen, (int) x, (int) y, (int) button);
        }
    }

    private GuiScreen openScreenFor(String call, String verb) {
        if (!isScreenOpenForTest()) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext." + call + ": There is no screen open to " + verb + ".");
            return null;
        }
        return minecraft().currentScreen;
    }

    /** The integrated server's tick a screen was last clicked in. */
    private int lastClickServerTick = -1;

    /**
     * Gives the client's open container what the server's holds, so a click is predicted from the
     * slots a test just wrote rather than from the last sync: a click the server resolves
     * differently is refused, and so is every click after it until the client has answered. A click
     * still on its way to the server keeps the client's own slots. A test's click is also never the
     * second half of a double click, however soon after the last one it is made.
     */
    @GrugGenerated("the no-server and not-a-container arms: the screen's own shape")
    private void prepareScreenInput(GuiScreen screen) {
        if (!(screen instanceof GuiContainer)) return;
        forgetLastClick((GuiContainer) screen);
        MinecraftServer server = integratedServer();
        if (server == null || server.getTickCounter() == lastClickServerTick) return;
        EntityPlayer client = minecraft().thePlayer;
        EntityPlayer owner = serverSide(client);
        Container held = owner.openContainer;
        Container shown = client.openContainer;
        if (owner == client || held.windowId != shown.windowId) return;
        for (int slot = 0; slot < held.inventorySlots.size(); slot++) {
            ItemStack stack = ((Slot) held.inventorySlots.get(slot)).getStack();
            shown.putStackInSlot(slot, stack == null ? null : stack.copy());
        }
        ItemStack carried = owner.inventory.getItemStack();
        client.inventory.setItemStack(carried == null ? null : carried.copy());
    }

    private static final Field LAST_CLICK_SLOT = lastClickSlotField();

    @GrugGenerated("which of the two names the runtime has is fixed by how it was launched")
    private static Field lastClickSlotField() {
        try {
            Field found;
            try {
                found = GuiContainer.class.getDeclaredField("lastClickSlot");
            } catch (NoSuchFieldException missing) {
                found = GuiContainer.class.getDeclaredField("field_146998_K");
            }
            found.setAccessible(true);
            return found;
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @GrugGenerated("the field is made accessible before it is written, so its catch cannot fire")
    private static void forgetLastClick(GuiContainer screen) {
        try {
            LAST_CLICK_SLOT.set(screen, null);
        } catch (IllegalAccessException e) {
            throw Grug.fatal("GuiContainer's last clicked slot cannot be written", e);
        }
    }

    /** A room the client has yet to relight, once it has the room's blocks, or null. */
    private int[] pendingClientRelight;

    @Override
    public void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        super.relightRoom(levelObj, minX, minY, minZ, maxX, maxY, maxZ);
        pendingClientRelight = new int[] {minX, minY, minZ, maxX, maxY, maxZ};
        noteBlockEntityLoaded();
    }

    /** The integrated server's tick after which a client has what the server wrote. */
    private int sentByServerTick = 0;

    private long lastDiagnosis;

    // The client's own count of mobs, which an overlay draws, changes only when it has read what
    // the server sent about a spawn or a removal.

    @Override
    public boolean spawnMob(Object levelObj, String id, double x, double y, double z) {
        boolean spawned = super.spawnMob(levelObj, id, x, y, z);
        noteServerWrite();
        return spawned;
    }

    @Override
    public boolean spawnWorldMob(Object levelObj, String id, double x, double y, double z) {
        boolean spawned = super.spawnWorldMob(levelObj, id, x, y, z);
        noteServerWrite();
        return spawned;
    }

    @Override
    public void removeEntities(Object levelObj, String kind) {
        super.removeEntities(levelObj, kind);
        noteServerWrite();
    }

    @Override
    public void noteBlockEntityLoaded() {
        noteServerWrite();
    }

    /**
     * A load, a room build, a spawn or a removal writes the server's copy, which the client has
     * only once the server has ticked and the client has read what it sent, so the world is not
     * settled before that.
     */
    private void noteServerWrite() {
        MinecraftServer server = integratedServer();
        if (server != null) {
            sentByServerTick = server.getTickCounter() + 2;
        }
    }

    @Override
    public void rebuildScreen() {
        GuiScreen screen = minecraft().currentScreen;
        if (!(screen instanceof GrugOwnedScreenHost)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.rebuild_screen: There is no mod screen open to rebuild.");
            return;
        }
        ((GrugOwnedScreenHost) screen).rebuild();
    }

    @Override
    public double screenWidthForTest() {
        GuiScreen screen = minecraft().currentScreen;
        return screen == null ? 0.0 : screen.width;
    }

    @Override
    public double guiLeftForTest() {
        GuiScreen screen = minecraft().currentScreen;
        return screen instanceof GuiContainer ? GrugGuiAccess.guiLeft((GuiContainer) screen) : 0.0;
    }

    @Override
    public double guiTopForTest() {
        GuiScreen screen = minecraft().currentScreen;
        return screen instanceof GuiContainer ? GrugGuiAccess.guiTop((GuiContainer) screen) : 0.0;
    }

    @Override
    public double guiWidthForTest() {
        GuiScreen screen = minecraft().currentScreen;
        if (screen instanceof GrugOwnedScreenHost) return screen.width;
        return screen instanceof GuiContainer ? GrugGuiAccess.xSize((GuiContainer) screen) : 0.0;
    }

    @Override
    public double guiHeightForTest() {
        GuiScreen screen = minecraft().currentScreen;
        if (screen instanceof GrugOwnedScreenHost) return screen.height;
        return screen instanceof GuiContainer ? GrugGuiAccess.ySize((GuiContainer) screen) : 0.0;
    }

    @Override
    public boolean repeatEventsEnabled() {
        return Keyboard.areRepeatEventsEnabled();
    }

    @Override
    @GrugGenerated("the no-player arm: a run that moves a player has one and a world to move it in")
    public boolean setPlayerPositionForTest(double x, double y, double z) {
        Minecraft mc = minecraft();
        EntityPlayer player = mc.thePlayer;
        boolean hasWorld = mc.theWorld != null;
        boolean chunkLoaded =
                hasWorld
                        && mc.theWorld.getChunkFromChunkCoords(floor(x) >> 4, floor(z) >> 4)
                                .isChunkLoaded;
        if (!GrugTestPlayerMove.canMove(player != null, hasWorld, chunkLoaded)) {
            return false;
        }
        player.setPositionAndRotation(
                x, y + GrugTestOrigin.EYE_HEIGHT, z, player.rotationYaw, player.rotationPitch);
        GrugTestPlayerPin.retarget(x, y, z);
        return true;
    }

    @Override
    public boolean setDimensionForTest(String dimension) {
        return setDimensionForTest(dimension, "TestTickContext.set_dimension");
    }

    /**
     * Moves the server's player to the same position in another of the game's dimensions, without
     * building a portal there, and waits for the client to arrive.
     */
    @Override
    @GrugGenerated(
            "the arms of a travel that cannot happen: no player, no server, a client that never"
                    + " arrives")
    public boolean setDimensionForTest(String dimension, String caller) {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse(dimension);
        MinecraftServer server = integratedServer();
        if (parsed == null
                || !parsed.numbered()
                || parsed.number() < -1
                || parsed.number() > 1
                || server == null
                || minecraft().thePlayer == null) {
            return false;
        }
        int target = parsed.number();
        EntityPlayer player = serverSide(minecraft().thePlayer);
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        if (player.dimension != target) {
            GrugDimensionTravel1710.move(server, (EntityPlayerMP) player, target);
        }
        blockSync.forgetAll();
        renderSettle.noteBusy();
        return awaitDimension(target, caller);
    }

    private static final long DESTINATION_TIMEOUT_NANOS = 20_000_000_000L;

    /**
     * Ticks the server and reads its packets until the client is in the dimension with the ground
     * around its player loaded. The runner's tick is what holds the server parked, so it is let go
     * here and taken again for each of the server's ticks.
     */
    @GrugGenerated("the timeout and the not-parked arms: a healthy travel takes neither")
    private boolean awaitDimension(int target, String caller) {
        Minecraft mc = minecraft();
        long deadline = System.nanoTime() + DESTINATION_TIMEOUT_NANOS;
        while (System.nanoTime() < deadline) {
            // The server cannot finish its tick while this thread holds grug's state lock: a
            // ticking grug block entity would wait for it.
            boolean[] taken = {false};
            Grug.runWithStateLockReleased(
                    () -> {
                        SERVER_PARK.release();
                        while (!(taken[0] = SERVER_PARK.take()) && System.nanoTime() < deadline) {}
                    });
            if (!taken[0]) {
                // The rest of this tick would run beside a moving server.
                throw Grug.fatal(caller + ": the integrated server did not finish a tick.");
            }
            mc.playerController.updateController();
            if (mc.theWorld != null
                    && mc.theWorld.provider.dimensionId == target
                    && !(mc.currentScreen instanceof GuiDownloadTerrain)
                    && isWorldReady(mc.thePlayer)) {
                return true;
            }
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, caller + ": the client did not arrive in the destination.");
        return false;
    }

    /** Whether the calling thread is the client's: FML tells the server's apart by its group. */
    private static boolean onClientThread() {
        return FMLCommonHandler.instance().getEffectiveSide() == Side.CLIENT;
    }

    private static Minecraft minecraft() {
        return Minecraft.getMinecraft();
    }
}
