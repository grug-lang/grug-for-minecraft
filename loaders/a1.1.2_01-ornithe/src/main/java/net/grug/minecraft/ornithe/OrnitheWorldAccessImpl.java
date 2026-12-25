package net.grug.minecraft.ornithe;

import net.minecraft.block.Block;
import net.minecraft.world.World;

/** What this version alone decides about the world operations (#2439). */
final class OrnitheWorldAccessImpl extends OrnitheWorldAccess {
    OrnitheWorldAccessImpl(OrnitheAdapter adapter) {
        super(adapter);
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
        return block.isSolid();
    }
}
