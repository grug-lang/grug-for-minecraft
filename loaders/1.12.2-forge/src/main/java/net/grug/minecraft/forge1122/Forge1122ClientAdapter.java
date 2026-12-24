package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * The 1.12.2 Forge adapter of a running client (#3168): everything that names a client-only class,
 * so the dedicated server never loads it. It answers what a run of a test that only reads the world
 * needs, against the client's own world, as 1.7.10's client does. Rendering, screens and captures
 * still throw or do nothing, and land with the test that needs them.
 */
public class Forge1122ClientAdapter extends Forge1122Adapter {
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
        throw new UnsupportedOperationException(
                "the 1.12.2 adapter is a skeleton: isWorldSettled lands with the code that needs"
                        + " it");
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
