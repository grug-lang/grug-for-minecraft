package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugLightSweep;
import net.minecraft.block.Block;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

/**
 * The light of a test's room on this version, brought to the one field its blocks define. A
 * client's rebuild of the sections that field changed is {@link OrnitheRoomRemeshClient}.
 *
 * <p>This engine lights the world one change at a time, so the field a room ends with depends on
 * the order the changes that led to it arrived in, and on both a client and a server that order
 * differs between runs: the same room has held a wall one or two levels darker in one run than in
 * the next, which is the scatter of #1580. A cell recomputed from its neighbours is exact, so
 * recomputing the room's whole box, both fields, ends at the field the blocks define whatever
 * history the engine started from.
 *
 * <p>The sky field is swept as well as the block one because the renderer bakes a face's brightness
 * from the larger of the two: a room put up where the sky was open keeps the sky's 15 inside its
 * walls if only the block field is swept, and every face of it draws at full brightness (#1368).
 *
 * <p>The sweep computes each cell from the blocks and the light its neighbours hold, and writes the
 * result to the world's own light storage, rather than asking the engine to recompute the cell: the
 * engine's own recompute floods the neighbourhood of every cell it is asked about, so a room built
 * over untouched terrain left it queueing and draining the whole room, which is the minutes #1956
 * measured. See {@link GrugLightSweep}.
 *
 * <p>A client also owes the rebuild of the sections the sweep touched, which is {@link
 * OrnitheRoomRemeshClient}: it is a class of its own so that this one, which a dedicated server
 * runs too, names nothing the server cannot load.
 */
final class OrnitheRoomLight {
    private OrnitheRoomLight() {}

    /** Recomputes both light fields of the box from the blocks that define them. */
    static void settle(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        GrugLightSweep.sweep(new WorldLight(world), minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * This version's blocks and light storage, as {@link GrugLightSweep} reads and writes them.
     *
     * <p>Both fields are this version's own: the sky starts at 15 where the column is open to it, a
     * block emits what its light table says, and a cell takes one level from its neighbours for
     * every level of its opacity (at least one). The engine applies the same rule to a cell, so the
     * field the sweep ends at is the one the engine converges to, only without its queue.
     *
     * <p>A cell outside the world has no blocks, and this version's light reads answer for it: the
     * sky is 15 above the top and 0 below it, and the block field is 0. The sweep never writes
     * outside the box it is given, which is inside the world.
     */
    private static final class WorldLight implements GrugLightSweep.Field {
        private final World world;

        WorldLight(World world) {
            this.world = world;
        }

        @Override
        public int opacity(int x, int y, int z) {
            return Block.OPACITIES[this.world.getBlock(x, y, z)];
        }

        @Override
        public int emission(int x, int y, int z) {
            return Block.LIGHT[this.world.getBlock(x, y, z)];
        }

        @Override
        public boolean seesSky(int x, int y, int z) {
            return this.world.hasSkyLight(x, y, z);
        }

        @Override
        public int sky(int x, int y, int z) {
            return this.world.getLight(LightType.SKY, x, y, z);
        }

        @Override
        public int block(int x, int y, int z) {
            return this.world.getLight(LightType.BLOCK, x, y, z);
        }

        @Override
        public void setSky(int x, int y, int z, int value) {
            this.world.setLight(LightType.SKY, x, y, z, value);
        }

        @Override
        public void setBlock(int x, int y, int z, int value) {
            this.world.setLight(LightType.BLOCK, x, y, z, value);
        }

        @Override
        public int topY() {
            return 127;
        }
    }
}
