package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugPrimedBlocks;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.grug.GrugBlockEvents;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugItemUse;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.item.GrugItem;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/** The primed blocks, dispenser and arrow of Alpha, which has no dispenser of its own (#2439). */
@GrugGenerated("needs a grug block script, which only a game run has")
final class OrnithePrimedBlocks implements GrugPrimedBlocks {
    private final OrnitheAdapter adapter;

    OrnithePrimedBlocks(OrnitheAdapter adapter) {
        this.adapter = adapter;
    }

    @Override
    public Object create(Object level, String blockName, double x, double y, double z, int fuse) {
        int id = adapter.swapBlockId(blockName);
        Block block = id > 0 ? Block.BY_ID[id] : null;
        if (!(block instanceof GrugBlock)) return null;
        return new GrugPrimedEntity((World) level, (GrugBlock) block, x, y, z, fuse);
    }

    @Override
    public boolean spawn(Object primed) {
        GrugPrimedEntity entity = (GrugPrimedEntity) primed;
        if (entity.spawned || entity.discarded) return false;
        entity.spawned = true;
        entity.level().addEntity(entity);
        return true;
    }

    @Override
    public Vec3 position(Object primed) {
        Entity entity = (Entity) primed;
        return new Vec3(entity.x, entity.y, entity.z);
    }

    @Override
    public boolean discard(Object primed) {
        GrugPrimedEntity entity = (GrugPrimedEntity) primed;
        if (entity.discarded) return false;
        entity.discarded = true;
        entity.remove();
        return true;
    }

    @Override
    public double count(
            Object level, String blockName, double x, double y, double z, double radius) {
        int id = adapter.swapBlockId(blockName);
        int count = 0;
        Box box = Box.of(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        // The server has no World.getEntities(), so the primed blocks are asked for by type.
        for (Object each : ((World) level).getEntitiesOfType(PrimedTntEntity.class, box)) {
            Entity entity = (Entity) each;
            int primed =
                    entity instanceof GrugPrimedEntity
                            ? ((GrugPrimedEntity) entity).block.id
                            : Block.TNT.id;
            double dx = entity.x - x;
            double dy = entity.y - y;
            double dz = entity.z - z;
            if (!entity.removed && primed == id && dx * dx + dy * dy + dz * dz <= radius * radius) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void dispense(Object level, double x, double y, double z, int face) {
        PlayerEntity player = (PlayerEntity) adapter.testPlayer();
        if (player == null) return;
        ItemStack held = player.inventory.getSelectedItem();
        if (held == null) return;
        int[] step = OrnitheAdapter.FACE_STEPS[face];
        int frontX = (int) Math.floor(x) + step[0];
        int frontY = (int) Math.floor(y) + step[1];
        int frontZ = (int) Math.floor(z) + step[2];
        if (useInFront(player, level, held, frontX, frontY, frontZ, face)) return;
        Block block = held.id < Block.BY_ID.length ? Block.BY_ID[held.id] : null;
        boolean handled =
                block instanceof GrugBlock
                        && GrugBlockEvents.dispensed(
                                ((GrugBlock) block).blockFileId, level, frontX, frontY, frontZ);
        if (!handled) {
            World world = (World) level;
            ItemStack one = held.copy();
            one.size = 1;
            world.addEntity(new ItemEntity(world, frontX + 0.5, frontY + 0.5, frontZ + 0.5, one));
        }
        if (--held.size <= 0) {
            player.inventory.setItem(player.inventory.selectedSlot, null);
        }
    }

    /**
     * An item that declared set_dispenser_use is used rather than ejected: the test player stands
     * in as the dispenser's player, with their eyes in the cell in front, looking the way it faces.
     */
    private boolean useInFront(
            PlayerEntity player,
            Object level,
            ItemStack held,
            int frontX,
            int frontY,
            int frontZ,
            int face) {
        if (!(held.getItem() instanceof GrugItem)) return false;
        long fileId = ((GrugItem) held.getItem()).itemFileId;
        GrugItemData data = GrugDeclarations.itemDataByFileId.get(fileId);
        if (data == null || !data.dispenserUse) return false;

        double oldX = player.x;
        double oldFeet = GrugTestOrigin.feetOfEye(player.y);
        double oldZ = player.z;
        float oldYaw = player.yaw;
        float oldPitch = player.pitch;
        float yaw = face == 4 ? 90.0F : face == 2 ? 180.0F : face == 5 ? -90.0F : 0.0F;
        float pitch = face == 0 ? 90.0F : face == 1 ? -90.0F : 0.0F;
        player.setPositionAndAngles(
                frontX + 0.5, GrugTestOrigin.feetOfEye(frontY + 0.5), frontZ + 0.5, yaw, pitch);
        try {
            GrugItemUse.useOnBlock(fileId, level, player, held, frontX, frontY, frontZ, face);
        } finally {
            player.setPositionAndAngles(oldX, oldFeet, oldZ, oldYaw, oldPitch);
        }
        if (held.size <= 0) {
            player.inventory.setItem(player.inventory.selectedSlot, null);
        }
        return true;
    }

    @Override
    public void shootArrow(Object level, double x, double y, double z, boolean burning) {
        GrugBlock.grugShot(
                (World) level,
                (int) Math.floor(x),
                (int) Math.floor(y),
                (int) Math.floor(z),
                burning);
    }
}
