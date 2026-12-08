package net.grug.minecraft.core;

import java.util.Arrays;

/**
 * Recomputes a box's light from the blocks around it, writing the field through the loader's own
 * light storage instead of through its update queue.
 *
 * <p>The loaders whose light engine is incremental recompute a changed cell by queueing it and
 * letting the engine drain the queue. Every queued cell queues its neighbours, a queued box merges
 * with the one beside it, and the merged box is recomputed whole, so a room built over untouched
 * terrain changes tens of thousands of cells at once and the engine recomputes the room over and
 * over: that is the minutes #1956 measured.
 *
 * <p>The rule the engine applies to one cell is simple: it holds the larger of the light its block
 * emits and its brightest neighbour less its own opacity, with the sky at 15 in a cell the sky
 * reaches. This class applies that rule by flooding outwards from the cells that are a source of
 * light and from the box's own rim, which is the one order that reaches the field without walking
 * the box once per light level: a pass in a fixed direction carries light one way only, so a room
 * built out of open sky, whose every cell still holds the sky's 15, would take as many passes as it
 * is tall to darken.
 *
 * <p>The sweep works on a box grown by {@link #REACH} blocks, and the outermost layer of that box
 * is left as it is and only seeds the flood: a change inside the box moves light at most fifteen
 * blocks, so the layer sixteen blocks out holds the value the blocks define either way. Without the
 * growth a room's own shadow would stop at the box the caller named, and the cells the blocks
 * darkened just outside it would keep the light they had. See #1956.
 */
public final class GrugLightSweep {
    /** The light a cell may hold, which is also the highest level a source emits. */
    private static final int MAX_LEVEL = 15;

    /**
     * How far past the box a change inside it can move light, which is one light level per block,
     * plus the one layer beyond that which holds the value both fields already agree on.
     *
     * <p>A caller that draws the swept light has to mesh that whole box again and not only the one
     * it named, because a cell outside the named box can still move and the face that reads it is
     * drawn from it.
     */
    public static final int REACH = MAX_LEVEL + 1;

    private GrugLightSweep() {}

    /**
     * The world a sweep reads blocks and the light it holds now from, and stores the new light in.
     * Each loader answers these from its own classes, so the sweep names no game class.
     */
    public interface Field {
        /** The light the cell's block takes from its neighbours: 0 is air, 255 blocks it whole. */
        int opacity(int x, int y, int z);

        /** The light the block at the cell emits, 0 for a block that emits none. */
        int emission(int x, int y, int z);

        /** Whether the sky reaches the cell, which is where its sky field starts at 15. */
        boolean seesSky(int x, int y, int z);

        /** The sky light the cell holds now. */
        int sky(int x, int y, int z);

        /** The block light the cell holds now. */
        int block(int x, int y, int z);

        /** Stores the cell's sky light. */
        void setSky(int x, int y, int z, int value);

        /** Stores the cell's block light. */
        void setBlock(int x, int y, int z, int value);

        /** The highest y a cell of this world can hold light, so the sweep walks no higher. */
        int topY();
    }

    /**
     * Settles both fields of the box. A second call on the settled box writes no cell, which is how
     * a test tells that the first one reached the field. Both corners are inclusive.
     */
    public static void sweep(
            Field field, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        new Region(field, minX, minY, minZ, maxX, maxY, maxZ).settle();
    }

    /**
     * The level a cell takes from a neighbour: its own opacity, with anything that passes a level
     * at all taking one, and anything above the highest level blocking it whole.
     */
    static int decay(int opacity) {
        if (opacity < 1) {
            return 1;
        }
        return opacity > MAX_LEVEL ? MAX_LEVEL : opacity;
    }

    /** A block cannot emit more than the highest level, and the loaders never report less. */
    private static int clamp(int emission) {
        return emission > MAX_LEVEL ? MAX_LEVEL : emission;
    }

    /** The six cells a level reaches, in the order the sides are applied. */
    private static final int[] SIDE_X = {-1, 1, 0, 0, 0, 0};

    private static final int[] SIDE_Y = {0, 0, -1, 1, 0, 0};

    private static final int[] SIDE_Z = {0, 0, 0, 0, -1, 1};

    /**
     * One sweep's box, held in arrays of its own so the flood reads each cell's block and stored
     * light once rather than once per neighbour, and so only the cells whose value actually moved
     * are written back to the world.
     */
    private static final class Region {
        private final Field field;
        private final int topY;
        private final int lowX;
        private final int lowY;
        private final int lowZ;
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;

        /**
         * The light each cell held before the sweep, which is what the write-back compares with.
         */
        private final byte[] wasSky;

        private final byte[] wasBlock;

        /** The light each cell holds during and after the sweep. */
        private final byte[] sky;

        private final byte[] block;

        private final short[] opacity;
        private final byte[] emission;
        private final boolean[] seesSky;

        /** The recomputed part of the box, in box-relative cells, both corners inclusive. */
        private final int innerMinX;

        private final int innerMaxX;
        private final int innerMinY;
        private final int innerMaxY;
        private final int innerMinZ;
        private final int innerMaxZ;

        private int[] queue;
        private int queueHead;
        private int queueTail;

        Region(Field field, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            this.field = field;
            this.topY = field.topY();
            this.lowX = minX - REACH;
            this.lowY = Math.max(0, minY - REACH);
            this.lowZ = minZ - REACH;
            int highY = Math.min(this.topY, maxY + REACH);
            this.sizeX = maxX + REACH - this.lowX + 1;
            this.sizeY = highY - this.lowY + 1;
            this.sizeZ = maxZ + REACH - this.lowZ + 1;
            this.innerMinX = 1;
            this.innerMaxX = this.sizeX - 2;
            this.innerMinZ = 1;
            this.innerMaxZ = this.sizeZ - 2;
            // A side of the box that the world itself cuts off has no rim of its own to keep: its
            // edge cells are recomputed like the rest, since nothing outside them can feed them.
            this.innerMinY = this.lowY > 0 ? 1 : 0;
            this.innerMaxY = highY < this.topY ? this.sizeY - 2 : this.sizeY - 1;

            int cells = this.sizeX * this.sizeY * this.sizeZ;
            this.wasSky = new byte[cells];
            this.wasBlock = new byte[cells];
            this.sky = new byte[cells];
            this.block = new byte[cells];
            this.opacity = new short[cells];
            this.emission = new byte[cells];
            this.seesSky = new boolean[cells];
            this.queue = new int[Math.min(cells, 1 << 16)];
        }

        void settle() {
            this.read();
            this.settleField(true);
            this.settleField(false);
            this.writeBack();
        }

        /** Reads every cell once, into the arrays the flood works on. */
        private void read() {
            for (int y = 0; y < this.sizeY; y++) {
                int worldY = this.lowY + y;
                for (int z = 0; z < this.sizeZ; z++) {
                    int worldZ = this.lowZ + z;
                    for (int x = 0; x < this.sizeX; x++) {
                        int cell = index(x, y, z);
                        int worldX = this.lowX + x;
                        this.wasSky[cell] = (byte) this.field.sky(worldX, worldY, worldZ);
                        this.wasBlock[cell] = (byte) this.field.block(worldX, worldY, worldZ);
                        if (inner(x, y, z)) {
                            this.opacity[cell] = (short) this.field.opacity(worldX, worldY, worldZ);
                            this.emission[cell] =
                                    (byte) clamp(this.field.emission(worldX, worldY, worldZ));
                            this.seesSky[cell] = this.field.seesSky(worldX, worldY, worldZ);
                        } else {
                            // The rim keeps the value it holds, which is what seeds the flood.
                            this.sky[cell] = this.wasSky[cell];
                            this.block[cell] = this.wasBlock[cell];
                        }
                    }
                }
            }
        }

        /**
         * Floods one of the two fields outwards from its sources and from the rim, until no cell
         * takes anything more from a neighbour.
         */
        private void settleField(boolean skyChannel) {
            byte[] value = skyChannel ? this.sky : this.block;
            this.queueHead = 0;
            this.queueTail = 0;
            for (int y = 0; y < this.sizeY; y++) {
                for (int z = 0; z < this.sizeZ; z++) {
                    for (int x = 0; x < this.sizeX; x++) {
                        int cell = index(x, y, z);
                        if (!inner(x, y, z)) {
                            if (value[cell] > 0) {
                                this.push(cell);
                            }
                            continue;
                        }
                        if (skyChannel ? this.seesSky[cell] : this.emission[cell] > 0) {
                            value[cell] = (byte) (skyChannel ? MAX_LEVEL : this.emission[cell]);
                        }
                        // The top row of a box that reaches the top of the world has the open sky
                        // above it, which this version's light read answers 15 for. The rim cannot
                        // hold that row, so the sky above it is applied here instead.
                        if (skyChannel && this.lowY + y == this.topY) {
                            int above = MAX_LEVEL - decay(this.opacity[cell]);
                            if (above > value[cell]) {
                                value[cell] = (byte) above;
                            }
                        }
                        if (value[cell] > 0) {
                            this.push(cell);
                        }
                    }
                }
            }
            while (this.queueHead < this.queueTail) {
                int cell = this.queue[this.queueHead++];
                int x = cell % this.sizeX;
                int rest = cell / this.sizeX;
                int z = rest % this.sizeZ;
                int y = rest / this.sizeZ;
                int level = value[cell];
                for (int side = 0; side < 6; side++) {
                    int nextX = x + SIDE_X[side];
                    int nextY = y + SIDE_Y[side];
                    int nextZ = z + SIDE_Z[side];
                    if (nextX < 0
                            || nextX >= this.sizeX
                            || nextY < 0
                            || nextY >= this.sizeY
                            || nextZ < 0
                            || nextZ >= this.sizeZ
                            || !inner(nextX, nextY, nextZ)) {
                        continue;
                    }
                    int next = index(nextX, nextY, nextZ);
                    int reached = level - decay(this.opacity[next]);
                    if (reached > value[next]) {
                        value[next] = (byte) reached;
                        this.push(next);
                    }
                }
            }
        }

        /** Stores every cell whose value moved, and leaves the rest of the world alone. */
        private void writeBack() {
            for (int y = this.innerMinY; y <= this.innerMaxY; y++) {
                int worldY = this.lowY + y;
                for (int z = this.innerMinZ; z <= this.innerMaxZ; z++) {
                    int worldZ = this.lowZ + z;
                    for (int x = this.innerMinX; x <= this.innerMaxX; x++) {
                        int cell = index(x, y, z);
                        int worldX = this.lowX + x;
                        if (this.sky[cell] != this.wasSky[cell]) {
                            this.field.setSky(worldX, worldY, worldZ, this.sky[cell]);
                        }
                        if (this.block[cell] != this.wasBlock[cell]) {
                            this.field.setBlock(worldX, worldY, worldZ, this.block[cell]);
                        }
                    }
                }
            }
        }

        private void push(int cell) {
            if (this.queueTail == this.queue.length) {
                this.queue = Arrays.copyOf(this.queue, this.queue.length * 2);
            }
            this.queue[this.queueTail++] = cell;
        }

        private boolean inner(int x, int y, int z) {
            return x >= this.innerMinX
                    && x <= this.innerMaxX
                    && y >= this.innerMinY
                    && y <= this.innerMaxY
                    && z >= this.innerMinZ
                    && z <= this.innerMaxZ;
        }

        private int index(int x, int y, int z) {
            return (y * this.sizeZ + z) * this.sizeX + x;
        }
    }
}
