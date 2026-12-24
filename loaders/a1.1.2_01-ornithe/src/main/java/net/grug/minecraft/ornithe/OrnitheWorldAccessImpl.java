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

    @Override
    protected boolean opaque(Block block) {
        return block.isSolid();
    }
}
