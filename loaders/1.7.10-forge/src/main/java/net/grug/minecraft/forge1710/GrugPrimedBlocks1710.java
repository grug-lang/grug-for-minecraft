package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugPrimedBlocks;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.forge1710.item.GrugItem1710;
import net.grug.minecraft.grug.GrugBlockEvents;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugItemUse;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

/** The primed blocks, and the dispenser and arrow a test stands in for (#2439). */
@GrugGenerated("a real world's entities and player: only a game reaches them")
final class GrugPrimedBlocks1710 implements GrugPrimedBlocks {
    private static final int[][] FACE_STEPS = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    private final Forge1710Adapter adapter;

    GrugPrimedBlocks1710(Forge1710Adapter adapter) {
        this.adapter = adapter;
    }

    @Override
    public Object create(Object level, String blockName, double x, double y, double z, int fuse) {
        Block block = Forge1710Adapter.resolveBlock(blockName);
        if (!(block instanceof GrugBlock)) return null;
        return new GrugPrimedEntity1710((World) level, (GrugBlock) block, x, y, z, fuse);
    }

    @Override
    public boolean spawn(Object primed) {
        GrugPrimedEntity1710 entity = (GrugPrimedEntity1710) primed;
        if (entity.spawned || entity.discarded) return false;
        entity.spawned = true;
        entity.worldObj.spawnEntityInWorld(entity);
        return true;
    }

    @Override
    public Vec3 position(Object primed) {
        GrugPrimedEntity1710 entity = (GrugPrimedEntity1710) primed;
        return new Vec3(entity.posX, entity.posY, entity.posZ);
    }

    @Override
    public boolean discard(Object primed) {
        GrugPrimedEntity1710 entity = (GrugPrimedEntity1710) primed;
        if (entity.discarded) return false;
        entity.discarded = true;
        entity.setDead();
        return true;
    }

    @Override
    public double count(
            Object level, String blockName, double x, double y, double z, double radius) {
        Block wanted = Forge1710Adapter.resolveBlock(blockName);
        int count = 0;
        AxisAlignedBB box =
                AxisAlignedBB.getBoundingBox(
                        x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        for (Object each : ((World) level).getEntitiesWithinAABB(EntityTNTPrimed.class, box)) {
            EntityTNTPrimed entity = (EntityTNTPrimed) each;
            Block primed =
                    entity instanceof GrugPrimedEntity1710
                            ? ((GrugPrimedEntity1710) entity).block
                            : Blocks.tnt;
            double dx = entity.posX - x;
            double dy = entity.posY - y;
            double dz = entity.posZ - z;
            if (!entity.isDead
                    && primed == wanted
                    && dx * dx + dy * dy + dz * dz <= radius * radius) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void dispense(Object level, double x, double y, double z, int face) {
        EntityPlayer player = (EntityPlayer) adapter.testPlayer();
        if (player == null) return;
        ItemStack held = player.inventory.getCurrentItem();
        if (held == null) return;
        int[] step = FACE_STEPS[face];
        int frontX = (int) Math.floor(x) + step[0];
        int frontY = (int) Math.floor(y) + step[1];
        int frontZ = (int) Math.floor(z) + step[2];
        if (useInFront(player, level, held, frontX, frontY, frontZ, face)) return;
        Block block = Block.getBlockFromItem(held.getItem());
        boolean handled =
                block instanceof GrugBlock
                        && GrugBlockEvents.dispensed(
                                ((GrugBlock) block).blockFileId, level, frontX, frontY, frontZ);
        if (!handled) {
            World world = (World) level;
            ItemStack one = held.copy();
            one.stackSize = 1;
            world.spawnEntityInWorld(
                    new EntityItem(world, frontX + 0.5, frontY + 0.5, frontZ + 0.5, one));
        }
        if (--held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        }
    }

    /**
     * An item that declared set_dispenser_use is used rather than ejected: the test player stands
     * in as the dispenser's player, with their eyes in the cell in front, looking the way it faces.
     */
    private boolean useInFront(
            EntityPlayer player,
            Object level,
            ItemStack held,
            int frontX,
            int frontY,
            int frontZ,
            int face) {
        if (!(held.getItem() instanceof GrugItem1710)) return false;
        long fileId = ((GrugItem1710) held.getItem()).itemFileId;
        GrugItemData data = GrugDeclarations.itemDataByFileId.get(fileId);
        if (data == null || !data.dispenserUse) return false;

        double oldX = player.posX;
        double oldFeet = player.posY - player.yOffset;
        double oldZ = player.posZ;
        float oldYaw = player.rotationYaw;
        float oldPitch = player.rotationPitch;
        float yaw = face == 4 ? 90.0F : face == 2 ? 180.0F : face == 5 ? -90.0F : 0.0F;
        float pitch = face == 0 ? 90.0F : face == 1 ? -90.0F : 0.0F;
        player.setLocationAndAngles(
                frontX + 0.5,
                frontY + 0.5 - player.yOffset - player.getEyeHeight(),
                frontZ + 0.5,
                yaw,
                pitch);
        try {
            GrugItemUse.useOnBlock(fileId, level, player, held, frontX, frontY, frontZ, face);
        } finally {
            player.setLocationAndAngles(oldX, oldFeet, oldZ, oldYaw, oldPitch);
        }
        if (held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        }
        return true;
    }

    @Override
    public void shootArrow(Object level, double x, double y, double z, boolean burning) {
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        Block block = ((World) level).getBlock(blockX, blockY, blockZ);
        if (block instanceof GrugBlock) {
            GrugBlockEvents.projectileHit(
                    ((GrugBlock) block).blockFileId, level, blockX, blockY, blockZ, burning);
        }
    }
}
