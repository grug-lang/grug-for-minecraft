package net.grug.minecraft.core;

/**
 * A batch of block writes whose light is settled once at its end, and the box of the cells the
 * batch actually changed.
 *
 * <p>A room build clears a large area and then puts the room up, and on every loader whose light
 * engine is incremental each write queues its own light update. Those updates merge into larger and
 * larger boxes and the engine drains the whole flood inside the calling tick, which took minutes
 * for a room built over untouched terrain (#1956). While a batch is open a loader's mixin makes the
 * world's light queue a no-op instead, and the loader's writes record here the cells they actually
 * changed, so {@code endBatch} can settle exactly the field those cells define with the same sweep
 * {@code relightRoom} uses.
 *
 * <p>The box is the bounding box of the changed cells, because {@code GrugTestBox} passes no box to
 * {@link ModLoaderAdapter#beginBatch}: the clear reaches past the room to the bands the tests build
 * their fixtures in, and the shaft outside the room has to keep the sky light open air has. A write
 * that changes nothing extends no box, so a room that is already whole settles nothing.
 *
 * <p>One batch at a time: {@code GrugTestBox} opens one around the area clear and another around
 * the room's placements, and each is closed in a {@code finally}. A flag rather than a counter,
 * because a batch that never ends is a defect the next {@link #begin} would hide anyway.
 */
public final class GrugLightBatch {
    private static boolean open;
    private static boolean touched;
    private static int minX;
    private static int minY;
    private static int minZ;
    private static int maxX;
    private static int maxY;
    private static int maxZ;

    private GrugLightBatch() {}

    /**
     * Opens a batch and forgets the box a previous one accumulated.
     *
     * <p>The flag goes up before the first write, since the light queue is what it mutes.
     */
    public static void begin() {
        open = true;
        touched = false;
        minX = Integer.MAX_VALUE;
        minY = Integer.MAX_VALUE;
        minZ = Integer.MAX_VALUE;
        maxX = Integer.MIN_VALUE;
        maxY = Integer.MIN_VALUE;
        maxZ = Integer.MIN_VALUE;
    }

    /**
     * Whether a batch is open, which is what a loader's light-queue mixin reads to defer an update
     * instead of running it.
     */
    public static boolean isOpen() {
        return open;
    }

    /**
     * Records one block write of the open batch, extending the box to the cell when the write
     * changed it.
     *
     * <p>The outcome is a parameter rather than a comparison here because the loader's own write
     * already answers it: {@code setBlockQuietly} and {@code setBlock} return false for a block
     * that was already the one asked for, and such a write needs no light recomputed. A write
     * outside a batch is not recorded at all, so an open batch's box holds only its own cells.
     */
    public static void wrote(boolean changed, int x, int y, int z) {
        if (!open || !changed) {
            return;
        }
        touched = true;
        if (x < minX) {
            minX = x;
        }
        if (y < minY) {
            minY = y;
        }
        if (z < minZ) {
            minZ = z;
        }
        if (x > maxX) {
            maxX = x;
        }
        if (y > maxY) {
            maxY = y;
        }
        if (z > maxZ) {
            maxZ = z;
        }
    }

    /**
     * Closes the batch, dropping the flag before anything else runs: the settle that follows queues
     * light through the very method the mixin makes a no-op, so a flag still up would swallow the
     * sweep.
     *
     * <p>The box stays readable afterwards, for the loader that settles it, until the next {@link
     * #begin}.
     */
    public static void end() {
        open = false;
    }

    /** Whether an open batch, or the one that just ended, changed a cell. */
    public static boolean touched() {
        return touched;
    }

    /** The lowest x of the changed cells, meaningful only once {@link #touched}. */
    public static int minX() {
        return minX;
    }

    /** The lowest y of the changed cells, meaningful only once {@link #touched}. */
    public static int minY() {
        return minY;
    }

    /** The lowest z of the changed cells, meaningful only once {@link #touched}. */
    public static int minZ() {
        return minZ;
    }

    /** The highest x of the changed cells, meaningful only once {@link #touched}. */
    public static int maxX() {
        return maxX;
    }

    /** The highest y of the changed cells, meaningful only once {@link #touched}. */
    public static int maxY() {
        return maxY;
    }

    /** The highest z of the changed cells, meaningful only once {@link #touched}. */
    public static int maxZ() {
        return maxZ;
    }
}
