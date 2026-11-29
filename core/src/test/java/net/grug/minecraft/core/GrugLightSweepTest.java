package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Covers {@link GrugLightSweep}'s field: the rule it applies has one fixed point, so a settled box
 * has to hold the same values as a full relaxation of the same world. Every test relaxes the world
 * first, changes a block, then settles the box that change reaches and compares it with a world
 * that was relaxed again from scratch.
 */
class GrugLightSweepTest {

    /** A block's opacity: higher than any light level, as 1.2.5's stone is at 255. */
    private static final int STONE = 255;

    @Test
    void aSealedRoomKeepsTheSkyOutAndTheTorchIn() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(10, 21, 10, 29, 30, 29);
        world.shell(10, 21, 10, 29, 30, 29);
        world.torch(20, 22, 20);
        world.recomputeSkyAccess();
        world.relaxAll();

        assertSettlesTo(world, 9, 20, 9, 30, 31, 30);
    }

    @Test
    void aShaftThroughStoneKeepsTheSkyOpenAirHas() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(18, 10, 18, 21, 20, 21);
        world.recomputeSkyAccess();
        world.relaxAll();

        assertSettlesTo(world, 18, 10, 18, 21, 20, 21);
        assertEquals(15, world.sky[world.index(19, 10, 19)]);
        assertEquals(0, world.sky[world.index(19, 9, 19)]);
    }

    @Test
    void aTorchLightsNeighboursOneLevelDimmerEachStep() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(5, 21, 5, 34, 34, 34);
        // A roof well above the torch, so only the torch lights these cells.
        world.fillStone(5, 30, 5, 34, 30, 34);
        world.recomputeSkyAccess();
        world.torch(20, 22, 20);
        world.relaxAll();

        assertSettlesTo(world, 18, 21, 18, 25, 23, 23);
        assertEquals(14, world.block[world.index(20, 22, 20)]);
        assertEquals(13, world.block[world.index(21, 22, 20)]);
        assertEquals(12, world.block[world.index(22, 22, 20)]);
        assertEquals(11, world.block[world.index(23, 22, 20)]);
        assertEquals(4, world.block[world.index(10, 22, 20)]);
    }

    @Test
    void aBlockWithOpacityAboveTheHighestLevelBlocksTheLightWhole() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(5, 21, 5, 34, 34, 34);
        world.fillStone(15, 21, 10, 15, 27, 30);
        world.recomputeSkyAccess();
        world.torch(13, 22, 20);
        world.relaxAll();

        assertSettlesTo(world, 10, 21, 10, 20, 27, 30);
        assertTrue(world.block[world.index(16, 22, 20)] == 0);
        assertTrue(world.block[world.index(14, 22, 20)] > 0);
    }

    @Test
    void aBlockThatPassesALevelStillLosesOne() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(5, 21, 5, 34, 34, 34);
        world.recomputeSkyAccess();
        world.torch(20, 21, 20);
        // Glass passes light at the price of one level.
        world.opacity[world.index(21, 21, 20)] = 1;
        world.opacity[world.index(22, 21, 20)] = 1;
        world.relaxAll();

        assertSettlesTo(world, 18, 21, 18, 25, 23, 23);
        assertEquals(14, world.block[world.index(20, 21, 20)]);
        assertEquals(13, world.block[world.index(21, 21, 20)]);
        assertEquals(12, world.block[world.index(22, 21, 20)]);
        assertEquals(11, world.block[world.index(23, 21, 20)]);
    }

    @Test
    void lightTheWorldHoldsOutsideTheBoxReachesIn() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(5, 21, 5, 34, 34, 34);
        world.recomputeSkyAccess();
        // The torch is outside the box the sweep is given, but close enough to reach into it.
        world.torch(12, 21, 20);
        world.relaxAll();

        assertSettlesTo(world, 16, 21, 17, 24, 23, 23);
        assertTrue(world.block[world.index(16, 21, 20)] > 0);
    }

    @Test
    void aBoxSealedByANewCeilingDropsTheLightThatWasThere() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 30, 39);
        world.air(10, 21, 10, 29, 30, 29);
        world.recomputeSkyAccess();
        // The field as it was while the room was open to the sky.
        world.relaxAll();
        assertEquals(15, world.sky[world.index(20, 25, 20)]);

        // The ceiling goes on afterwards, with the old sky still inside.
        world.fillStone(10, 31, 10, 29, 31, 29);
        world.recomputeSkyAccess();

        assertSettlesTo(world, 9, 20, 9, 30, 32, 30);
        assertEquals(0, world.sky[world.index(20, 25, 20)]);
    }

    @Test
    void aSettledBoxKeepsItsFieldWhenItIsSweptAgain() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(9, 21, 9, 30, 30, 30);
        world.shell(9, 21, 9, 30, 30, 30);
        world.torch(20, 22, 20);
        world.torch(14, 22, 26);
        world.recomputeSkyAccess();
        world.relaxAll();

        assertSweepSettles(world, 9, 20, 9, 30, 31, 30);
    }

    @Test
    void aBlockEmittingAboveTheHighestLevelHoldsTheHighestLevel() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(10, 21, 10, 29, 30, 29);
        world.shell(10, 21, 10, 29, 30, 29);
        world.torch(20, 22, 20);
        // No version emits more than the highest level, and a block that did would still hold the
        // highest level rather than a value the neighbours' walk could never reach.
        world.emission[world.index(20, 22, 20)] = (byte) 20;
        world.recomputeSkyAccess();

        settle(world, 19, 21, 19, 21, 23, 21);
        assertEquals(15, world.block[world.index(20, 22, 20)]);
    }

    @Test
    void aRoomAsTallAsTheTestAreaSettlesWithinTheSweepLimit() {
        // The room the runner builds: a 27-wide shell over a clear 56 blocks tall, with a torch
        // floor. The column of sky above it is the depth a sweep may have to carry a level down.
        World world = new World(50, 90, 50);
        world.fillStone(0, 0, 0, 49, 20, 49);
        world.air(10, 21, 10, 36, 76, 36);
        world.shell(10, 21, 10, 36, 76, 36);
        for (int z = 11; z <= 35; z++) {
            for (int x = 11; x <= 35; x++) {
                if (x != 23 || z != 23) {
                    world.torch(x, 22, z);
                }
            }
        }
        world.recomputeSkyAccess();
        world.relaxAll();

        assertSettlesTo(world, 9, 20, 9, 37, 77, 37);
    }

    @Test
    void aTallRoomOverTerrainSettlesFromTheOpenSkysField() {
        // The room the runner builds, swept from the field the terrain had before it went up: every
        // cell of the box held the open sky's 15, so the sweep has to walk every level down before
        // the room's own field holds. This is the start #1956 is about, and the one that decides
        // how
        // many sweeps the loader's limit has to allow.
        World world = new World(50, 90, 50);
        world.fillStone(0, 0, 0, 49, 20, 49);
        world.air(10, 21, 10, 36, 76, 36);
        world.shell(10, 21, 10, 36, 76, 36);
        for (int z = 11; z <= 35; z++) {
            for (int x = 11; x <= 35; x++) {
                if (x != 23 || z != 23) {
                    world.torch(x, 22, z);
                }
            }
        }
        world.recomputeSkyAccess();
        java.util.Arrays.fill(world.sky, (byte) 15);

        assertSettlesTo(world, 9, 20, 9, 37, 77, 37);
    }

    @Test
    void aCellAtTheTopOfTheWorldTakesTheSkyAboveIt() {
        // The row at the world's height is the one layer no rim can hold, and a block there that
        // passes light but does not see the sky is lit by the open sky above it, which this
        // version's own light read answers 15 for.
        World world = new World(10, 20, 10);
        world.fillStone(0, 19, 0, 9, 19, 9);
        world.opacity[world.index(5, 19, 5)] = 3;
        world.recomputeSkyAccess();
        assertTrue(!world.skyAccess[world.index(5, 19, 5)]);

        settle(world, 5, 19, 5, 5, 19, 5);
        assertEquals(12, world.sky[world.index(5, 19, 5)]);
    }

    @Test
    void aBoxThatTouchesTheBottomOfTheWorldSettles() {
        World world = new World(40, 40, 40);
        world.fillStone(0, 0, 0, 39, 20, 39);
        world.air(10, 0, 10, 29, 20, 29);
        world.recomputeSkyAccess();
        world.relaxAll();

        assertSettlesTo(world, 10, 0, 10, 29, 20, 29);
    }

    /**
     * Settles the box and checks every cell the sweep reaches against a world relaxed again from
     * scratch: the box itself and the fifteen blocks around it, which is how far a change inside
     * can move light.
     */
    private static void assertSettlesTo(
            World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        World reference = world.copy();
        reference.relaxAll();
        settle(world, minX, minY, minZ, maxX, maxY, maxZ);
        int lowX = Math.max(0, minX - 15);
        int lowY = Math.max(0, minY - 15);
        int lowZ = Math.max(0, minZ - 15);
        int highX = Math.min(world.width - 1, maxX + 15);
        int highY = Math.min(world.height - 1, maxY + 15);
        int highZ = Math.min(world.depth - 1, maxZ + 15);
        for (int y = lowY; y <= highY; y++) {
            for (int z = lowZ; z <= highZ; z++) {
                for (int x = lowX; x <= highX; x++) {
                    int cell = world.index(x, y, z);
                    assertEquals(
                            reference.sky[cell],
                            world.sky[cell],
                            "sky at " + x + ", " + y + ", " + z);
                    assertEquals(
                            reference.block[cell],
                            world.block[cell],
                            "block at " + x + ", " + y + ", " + z);
                }
            }
        }
    }

    /** Settles the box the way every loader does. */
    private static void settle(
            World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        GrugLightSweep.sweep(world, minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** Settles the box again and checks that the second sweep changed no cell of the world. */
    private static void assertSweepSettles(
            World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        settle(world, minX, minY, minZ, maxX, maxY, maxZ);
        World before = world.copy();
        settle(world, minX, minY, minZ, maxX, maxY, maxZ);
        assertArrayEquals(before.sky, world.sky, "sky of a settled box");
        assertArrayEquals(before.block, world.block, "block light of a settled box");
    }

    /**
     * A test world with the two fields, the blocks' opacity and emission, and whether each cell
     * sees the sky. The relaxation is the engine's own rule applied cell by cell until nothing
     * moves, which is what a settled box converges to.
     */
    private static final class World implements GrugLightSweep.Field {
        private final int width;
        private final int height;
        private final int depth;
        private final short[] opacity;
        private final byte[] emission;
        private final boolean[] skyAccess;
        private final byte[] sky;
        private final byte[] block;

        World(int width, int height, int depth) {
            this.width = width;
            this.height = height;
            this.depth = depth;
            this.opacity = new short[width * height * depth];
            this.emission = new byte[width * height * depth];
            this.skyAccess = new boolean[width * height * depth];
            this.sky = new byte[width * height * depth];
            this.block = new byte[width * height * depth];
        }

        World copy() {
            World copy = new World(this.width, this.height, this.depth);
            System.arraycopy(this.opacity, 0, copy.opacity, 0, this.opacity.length);
            System.arraycopy(this.emission, 0, copy.emission, 0, this.emission.length);
            System.arraycopy(this.skyAccess, 0, copy.skyAccess, 0, this.skyAccess.length);
            System.arraycopy(this.sky, 0, copy.sky, 0, this.sky.length);
            System.arraycopy(this.block, 0, copy.block, 0, this.block.length);
            return copy;
        }

        int index(int x, int y, int z) {
            return (y * this.depth + z) * this.width + x;
        }

        void fillStone(int x1, int y1, int z1, int x2, int y2, int z2) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    for (int x = x1; x <= x2; x++) {
                        this.opacity[index(x, y, z)] = (short) STONE;
                    }
                }
            }
        }

        void air(int x1, int y1, int z1, int x2, int y2, int z2) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    for (int x = x1; x <= x2; x++) {
                        this.opacity[index(x, y, z)] = 0;
                    }
                }
            }
        }

        /**
         * A stone box wall around the given inside, one block thick, floor and ceiling included.
         */
        void shell(int x1, int y1, int z1, int x2, int y2, int z2) {
            this.fillStone(x1 - 1, y1 - 1, z1 - 1, x2 + 1, y2 + 1, z2 + 1);
            this.air(x1, y1, z1, x1, y2, z2);
            this.air(x2, y1, z1, x2, y2, z2);
            this.air(x1, y1, z1, x2, y2, z1);
            this.air(x1, y1, z2, x2, y2, z2);
        }

        void torch(int x, int y, int z) {
            this.opacity[index(x, y, z)] = 0;
            this.emission[index(x, y, z)] = 14;
        }

        /** Marks every cell the sky reaches, from the highest opaque block of its column up. */
        void recomputeSkyAccess() {
            for (int z = 0; z < this.depth; z++) {
                for (int x = 0; x < this.width; x++) {
                    int top = 0;
                    for (int y = 0; y < this.height; y++) {
                        if (this.opacity[index(x, y, z)] > 0) {
                            top = y + 1;
                        }
                    }
                    for (int y = 0; y < this.height; y++) {
                        this.skyAccess[index(x, y, z)] = y >= top;
                    }
                }
            }
        }

        /** The engine's rule, applied to every cell until a whole pass changes nothing. */
        void relaxAll() {
            for (int pass = 0; pass < 512; pass++) {
                boolean changed = false;
                for (int y = 0; y < this.height; y++) {
                    for (int z = 0; z < this.depth; z++) {
                        for (int x = 0; x < this.width; x++) {
                            changed |= relax(x, y, z, true);
                        }
                    }
                }
                for (int y = 0; y < this.height; y++) {
                    for (int z = 0; z < this.depth; z++) {
                        for (int x = 0; x < this.width; x++) {
                            changed |= relax(x, y, z, false);
                        }
                    }
                }
                if (!changed) {
                    return;
                }
            }
            throw new IllegalStateException("the test world's light did not settle");
        }

        private boolean relax(int x, int y, int z, boolean skyChannel) {
            int cell = index(x, y, z);
            int decay = this.opacity[cell];
            if (decay < 1) {
                decay = 1;
            }
            if (decay > 15) {
                decay = 15;
            }
            int value = skyChannel ? (this.skyAccess[cell] ? 15 : 0) : this.emission[cell];
            value = Math.max(value, neighbour(x - 1, y, z, skyChannel) - decay);
            value = Math.max(value, neighbour(x + 1, y, z, skyChannel) - decay);
            value = Math.max(value, neighbour(x, y - 1, z, skyChannel) - decay);
            value = Math.max(value, neighbour(x, y + 1, z, skyChannel) - decay);
            value = Math.max(value, neighbour(x, y, z - 1, skyChannel) - decay);
            value = Math.max(value, neighbour(x, y, z + 1, skyChannel) - decay);
            byte[] field = skyChannel ? this.sky : this.block;
            if (field[cell] == value) {
                return false;
            }
            field[cell] = (byte) value;
            return true;
        }

        private int neighbour(int x, int y, int z, boolean skyChannel) {
            if (x < 0 || z < 0 || x >= this.width || z >= this.depth || y < 0) {
                return 0;
            }
            // The sky above the world is open, as the game's own light read answers for a cell
            // above the height limit.
            if (y >= this.height) {
                return skyChannel ? 15 : 0;
            }
            return skyChannel ? this.sky[index(x, y, z)] : this.block[index(x, y, z)];
        }

        @Override
        public int opacity(int x, int y, int z) {
            if (y < 0 || y >= this.height || outside(x, z)) {
                return STONE;
            }
            return this.opacity[index(x, y, z)];
        }

        @Override
        public int emission(int x, int y, int z) {
            if (y < 0 || y >= this.height || outside(x, z)) {
                return 0;
            }
            return this.emission[index(x, y, z)];
        }

        @Override
        public boolean seesSky(int x, int y, int z) {
            if (y >= this.height) {
                return true;
            }
            return y >= 0 && !outside(x, z) && this.skyAccess[index(x, y, z)];
        }

        @Override
        public int sky(int x, int y, int z) {
            if (y < 0) {
                return 0;
            }
            if (y >= this.height) {
                return 15;
            }
            if (outside(x, z)) {
                return 0;
            }
            return this.sky[index(x, y, z)];
        }

        @Override
        public int block(int x, int y, int z) {
            if (y < 0 || y >= this.height || outside(x, z)) {
                return 0;
            }
            return this.block[index(x, y, z)];
        }

        @Override
        public void setSky(int x, int y, int z, int value) {
            if (y >= 0 && y < this.height && !outside(x, z)) {
                this.sky[index(x, y, z)] = (byte) value;
            }
        }

        @Override
        public void setBlock(int x, int y, int z, int value) {
            if (y >= 0 && y < this.height && !outside(x, z)) {
                this.block[index(x, y, z)] = (byte) value;
            }
        }

        @Override
        public int topY() {
            return this.height - 1;
        }

        private boolean outside(int x, int z) {
            return x < 0 || z < 0 || x >= this.width || z >= this.depth;
        }
    }
}
