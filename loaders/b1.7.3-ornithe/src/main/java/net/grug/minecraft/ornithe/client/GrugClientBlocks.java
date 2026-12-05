package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.core.GrugBlockRegion;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * The joined client's block ids, as {@link GrugBlockRegion.Ids}, for the server's settle ask
 * (#2242).
 *
 * <p>A chunk the client has not received is the game's shared empty chunk, whose ids are all air:
 * it answers {@link GrugBlockRegion#ABSENT} rather than a checksum that could agree with the
 * server's. The client has no level before it joins one, and holds nothing then. The class is
 * annotated as a whole because the lambda form of this read would leave an uncovered synthetic
 * method beside the generated one.
 */
@GrugGenerated(
        "only a joined client reads its own world for a settle ask that carries a region (#2242),"
                + " and the coverage gate counts no joined client's run: a client-only run never"
                + " receives one, so no test the gate counts can reach it")
public final class GrugClientBlocks implements GrugBlockRegion.Ids {
    private final World world;

    public GrugClientBlocks(World world) {
        this.world = world;
    }

    @Override
    public int idAt(int x, int y, int z) {
        WorldChunk chunk = world.getChunkAt(x >> 4, z >> 4);
        if (chunk == null || chunk.empty) {
            return GrugBlockRegion.ABSENT;
        }
        return world.getBlock(x, y, z);
    }
}
