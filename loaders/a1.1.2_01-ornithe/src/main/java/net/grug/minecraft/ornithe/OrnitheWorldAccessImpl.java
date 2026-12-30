package net.grug.minecraft.ornithe;

import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/** What this version alone decides about the world operations (#2439). */
final class OrnitheWorldAccessImpl extends OrnitheWorldAccess {
    OrnitheWorldAccessImpl(OrnitheAdapter adapter) {
        super(adapter);
    }

    /**
     * Alpha's chest and furnace read their block entity while their block is removed, so a vanilla
     * container is emptied and left in place rather than removed first, which would crash them.
     */
    @Override
    public boolean swapInBlock(Object level, double x, double y, double z, String name) {
        World world = (World) level;
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        BlockEntity entity = world.getBlockEntity(bx, by, bz);
        if (entity instanceof Inventory && !(entity instanceof GrugBlockEntity)) {
            int id = adapter.swapBlockId(name);
            if (id >= 0 && id != blockId(world, bx, by, bz)) {
                Inventory inventory = (Inventory) entity;
                for (int slot = 0; slot < inventory.getSize(); slot++) {
                    GrugInventoryAccess.setItem(inventory, slot, null);
                }
                world.setBlock(bx, by, bz, id);
                adapter.oweBlock(world, bx, by, bz);
                return true;
            }
        }
        return super.swapInBlock(level, x, y, z, name);
    }

    @Override
    protected int blockId(World world, int x, int y, int z) {
        return GrugWorldAccess.blockId(world, x, y, z);
    }

    @Override
    protected int metadata(World world, int x, int y, int z) {
        return GrugWorldAccess.metadata(world, x, y, z);
    }

    @Override
    protected void writeMetadata(World world, int x, int y, int z, int metadata) {
        world.setBlockMetadata(x, y, z, metadata);
        world.notifyBlockChanged(x, y, z);
        world.updateNeighbors(x, y, z, blockId(world, x, y, z));
    }

    /** Alpha's names for the modern sound events a mod asks for; other names pass through. */
    private static String alphaSound(String path) {
        switch (path) {
            case "block.chest.open":
                return "random.door_open";
            case "block.chest.close":
                return "random.door_close";
            case "block.gravel.step":
                return "step.gravel";
            case "block.stone.place":
                return "step.stone";
            case "entity.generic.explode":
                return "random.explode";
            case "entity.tnt.primed":
                return "random.fuse";
            case "item.flintandsteel.use":
                return "fire.ignite";
            default:
                return path;
        }
    }

    @Override
    public boolean playSound(
            Object level, double x, double y, double z, String path, float volume, float pitch) {
        ((World) level).playSound(x, y, z, alphaSound(path), volume, pitch);
        return true;
    }

    @Override
    protected boolean opaque(Block block) {
        // The table a block clears for itself, which a see-through grug block does.
        return Block.IS_SOLID[block.id];
    }

    @Override
    public int light(Object level, double x, double y, double z) {
        return ((World) level).getRawBrightness(floor(x), floor(y), floor(z));
    }

    @Override
    public int lightOpacity(Object level, double x, double y, double z) {
        return Block.OPACITIES[blockId((World) level, floor(x), floor(y), floor(z))];
    }

    /** Alpha has no rain. */
    @Override
    public boolean rainingAt(Object level, double x, double y, double z) {
        return false;
    }

    @Override
    public int entityCountInChunk(Object level, double x, double z) {
        int count = 0;
        for (Entity entity : ((World) level).entities) {
            if (!entity.removed
                    && floor(entity.x) >> 4 == floor(x) >> 4
                    && floor(entity.z) >> 4 == floor(z) >> 4) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void damageEntities(
            Object level, double x, double y, double z, double radius, double amount) {
        Box box = Box.of(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        for (MobEntity mob : ((World) level).getEntitiesOfType(MobEntity.class, box)) {
            mob.takeDamage(null, (int) amount);
        }
    }

    @Override
    public boolean primeTnt(Object level, double x, double y, double z, int fuse) {
        World world = (World) level;
        int blockX = floor(x);
        int blockY = floor(y);
        int blockZ = floor(z);
        if (blockId(world, blockX, blockY, blockZ) != Block.TNT.id) {
            return false;
        }
        world.setBlock(blockX, blockY, blockZ, 0);
        PrimedTntEntity tnt =
                new PrimedTntEntity(world, blockX + 0.5F, blockY + 0.5F, blockZ + 0.5F);
        tnt.fuseTimer = fuse;
        world.addEntity(tnt);
        return true;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
