package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;

/**
 * The 1.12.2 Forge adapter of a running client (#3168): everything that names a client-only class,
 * so the dedicated server never loads it. It answers what a run of a test that only reads the world
 * needs and of {@code inventory_reset}, against the client's own world, as 1.7.10's client does:
 * the hand, the inventory screen, the settle wait and the captures. The block rendering lands with
 * the test that needs it.
 */
public class Forge1122ClientAdapter extends Forge1122Adapter {
    private final GrugRenderSettle renderSettle = new GrugRenderSettle();
    private boolean snapped = false;
    private double savedX, savedY, savedZ;
    private float savedYaw, savedPitch;

    @Override
    public Object getLevel() {
        return minecraft().world;
    }

    /** The runner records it before each test, so the restore can travel the player back. */
    @Override
    public String levelDimension(Object levelObj) {
        return GrugLevelKey.ofNumber(((World) levelObj).provider.getDimension());
    }

    @Override
    public Object testPlayer() {
        return minecraft().player;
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
        // No test on this loader places a block and captures it yet, so no edit is owed.
        return renderSettle.settledNow(handMoved(minecraft), true, screenIdentityForTest());
    }

    @Override
    public void onFrameRendered() {
        Minecraft minecraft = minecraft();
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
        EntityPlayer player = (EntityPlayer) playerObj;
        // A click belongs to the player's own container rather than to whatever was open before.
        player.openContainer = player.inventoryContainer;
        minecraft().displayGuiScreen(new GuiInventory(player));
    }

    @Override
    public boolean isScreenOpenForTest() {
        return minecraft().currentScreen != null;
    }

    @Override
    public long screenIdentityForTest() {
        GuiScreen screen = minecraft().currentScreen;
        return screen == null ? 0 : GrugTestScreens.identityOf(screen);
    }

    @Override
    public void setGuiScale(int scale) {
        Minecraft minecraft = minecraft();
        minecraft.gameSettings.guiScale = scale;
        GuiScreen screen = minecraft.currentScreen;
        if (screen == null) {
            return;
        }
        ScaledResolution scaled = new ScaledResolution(minecraft);
        screen.setWorldAndResolution(minecraft, scaled.getScaledWidth(), scaled.getScaledHeight());
    }

    @Override
    public void clearChatForTest() {
        minecraft().ingameGUI.getChatGUI().clearChatMessages(true);
    }

    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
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
        if (x1 < 0
                || y1 < 0
                || x2 > GrugScreenshots.WIDTH
                || y2 > GrugScreenshots.HEIGHT
                || right <= left
                || bottom <= top) {
            return captureFailed(
                    "the rectangle ("
                            + left
                            + ","
                            + top
                            + ") to ("
                            + right
                            + ","
                            + bottom
                            + ") is empty or outside the frame");
        }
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
    }

    @Override
    public void healOf(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        // heal adds and clamps at the maximum, so asking for the maximum fills it.
        player.heal(player.getMaxHealth());
    }

    @Override
    public void closeOpenScreenForTest() {
        minecraft().displayGuiScreen(null);
    }

    /**
     * Moves the player to the centre of their block with a level view. Nothing holds them there
     * yet, which the first capture test will need.
     */
    @Override
    public void snapPlayerForTestOnClient() {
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
        player.setPositionAndRotation(
                GrugTestPlayerSnap.blockCentre(savedX),
                savedY,
                GrugTestPlayerSnap.blockCentre(savedZ),
                0.0F,
                0.0F);
    }

    @Override
    public void restorePlayerAfterTest() {
        if (!snapped) {
            return;
        }
        snapped = false;
        EntityPlayer player = minecraft().player;
        if (player != null) {
            player.setPositionAndRotation(savedX, savedY, savedZ, savedYaw, savedPitch);
        }
    }

    private static Minecraft minecraft() {
        return Minecraft.getMinecraft();
    }
}
