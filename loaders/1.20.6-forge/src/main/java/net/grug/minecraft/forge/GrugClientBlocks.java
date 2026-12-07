package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugBlockRegion;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * The joined client's block ids, as {@link GrugBlockRegion.Ids}, for the server's settle ask
 * (#2302).
 *
 * <p>A chunk the client has not received answers {@link GrugBlockRegion#ABSENT} rather than a
 * checksum that could agree with the server's, because the client's empty chunk reads as air. A
 * client has no level before it joins one, and holds nothing then. Block state ids are the
 * registry's, which a client and a server of the same version share, so both ends hash the same
 * number for the same block.
 */
@GrugGenerated(
        "only a joined client reads its own world for a settle ask that carries a region (#2302),"
                + " and the coverage gate counts no joined client's run: a client-only run never"
                + " receives one, so no test the gate counts can reach it")
final class GrugClientBlocks implements GrugBlockRegion.Ids {
    private final Level level;

    GrugClientBlocks(Level level) {
        this.level = level;
    }

    @Override
    public int idAt(int x, int y, int z) {
        if (!level.getChunkSource().hasChunk(x >> 4, z >> 4)) {
            return GrugBlockRegion.ABSENT;
        }
        return Block.getId(level.getBlockState(new BlockPos(x, y, z)));
    }
}
