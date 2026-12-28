package net.grug.minecraft.grug;

import java.util.ArrayList;
import java.util.List;

/**
 * The game-independent half of set_slab and set_stairs (#2439): the metadata a placement leaves and
 * the boxes a slab or stair occupies, numbered and shaped as the game's own BlockSlab and
 * BlockStairs do it. A loader turns the boxes into its collision, targeting and rendering.
 *
 * <p>A slab's metadata is 0 for the bottom half, 1 for the top and 2 for a doubled slab. A stair's
 * is 0 east, 1 west, 2 south or 3 north, the side its full height is on, plus 4 when upside down.
 */
public final class GrugSlabStairs {
    /** The metadata of two slabs joined into a full block. */
    public static final int DOUBLE_SLAB = 2;

    /** The bit of a stair's metadata that hangs it upside down. */
    public static final int UPSIDE_DOWN = 4;

    /** The step towards each facing, indexed by a stair's metadata without the upside down bit. */
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Answers the metadata of the stair beside a stair, or -1 when that block is not a stair. */
    public interface Neighbors {
        int stairMetadata(int dx, int dz);
    }

    @GrugGenerated("utility class: never instantiated")
    private GrugSlabStairs() {}

    /** Whether a click on {@code side} at height {@code hitY} places in the upper half. */
    private static boolean upperHalf(int side, float hitY) {
        return side == 0 || (side != 1 && hitY > 0.5F);
    }

    /** The metadata of a slab placed by a click on {@code side} at height {@code hitY}. */
    public static int slabPlacement(int side, float hitY) {
        return upperHalf(side, hitY) ? 1 : 0;
    }

    /** The upside down bit of a stair placed by a click on {@code side} at height {@code hitY}. */
    public static int upsideDownBit(int side, float hitY) {
        return upperHalf(side, hitY) ? UPSIDE_DOWN : 0;
    }

    /** The facing of a stair placed by a player looking along {@code yaw} degrees. */
    public static int stairFacing(float yaw) {
        int[] byQuarter = {2, 1, 3, 0};
        return byQuarter[(int) Math.floor(yaw * 4.0F / 360.0F + 0.5) & 3];
    }

    /**
     * Whether a click on {@code side} of a slab with this metadata joins a second slab onto it: the
     * click was on the face of its half that looks at the free half.
     */
    public static boolean joinsClickedSlab(int metadata, int side) {
        return (metadata == 0 && side == 1) || (metadata == 1 && side == 0);
    }

    /**
     * Whether {@code side} is a full solid square: a half slab only on the face away from its free
     * half, and a stair only on its flat side.
     */
    public static boolean slabSideSolid(int metadata, int side) {
        return metadata == DOUBLE_SLAB || side == metadata;
    }

    /** See {@link #slabSideSolid}. */
    public static boolean stairSideSolid(int metadata, int side) {
        return side == ((metadata & UPSIDE_DOWN) == 0 ? 0 : 1);
    }

    /** The box of a slab. */
    public static GrugBox slabBox(int metadata) {
        double bottom = metadata == 1 ? 0.5 : 0.0;
        double top = metadata == 0 ? 0.5 : 1.0;
        return new GrugBox(0.0, bottom, 0.0, 1.0, top, 1.0);
    }

    /**
     * The boxes of a stair: its half block, then the step on top of it (below it when upside down),
     * which is shortened to a quarter at an outer corner and joined by a quarter at an inner one.
     */
    public static List<GrugBox> stairBoxes(int metadata, Neighbors neighbors) {
        boolean down = (metadata & UPSIDE_DOWN) != 0;
        int facing = metadata & 3;
        double baseBottom = down ? 0.5 : 0.0;
        double stepBottom = down ? 0.0 : 0.5;

        List<GrugBox> boxes = new ArrayList<>(3);
        boxes.add(new GrugBox(0.0, baseBottom, 0.0, 1.0, baseBottom + 0.5, 1.0));

        int behind = turn(metadata, facing, neighbors);
        // An outer corner: the stair behind turns across this one, and no stair beside continues
        // it.
        if (behind >= 0 && !continuedBy(metadata, behind ^ 1, neighbors)) {
            boxes.add(quarter(facing, behind, stepBottom));
            return boxes;
        }

        boxes.add(half(facing, stepBottom));
        int front = turn(metadata, facing ^ 1, neighbors);
        // An inner corner: the stair in front turns across this one.
        if (front >= 0 && !continuedBy(metadata, front, neighbors)) {
            boxes.add(quarter(facing ^ 1, front, stepBottom));
        }
        return boxes;
    }

    /**
     * The facing of the stair in direction {@code towards}, when it hangs the same way and faces
     * across the stair with {@code metadata}, else -1.
     */
    private static int turn(int metadata, int towards, Neighbors neighbors) {
        int other = neighbors.stairMetadata(STEPS[towards][0], STEPS[towards][1]);
        if (other < 0 || (other & UPSIDE_DOWN) != (metadata & UPSIDE_DOWN)) return -1;
        // Facings 0 and 1 run along x, 2 and 3 along z.
        return (other & 3) / 2 == (metadata & 3) / 2 ? -1 : other & 3;
    }

    private static boolean continuedBy(int metadata, int towards, Neighbors neighbors) {
        return neighbors.stairMetadata(STEPS[towards][0], STEPS[towards][1]) == metadata;
    }

    /** The half of the block on the {@code facing} side, half a block high from {@code bottom}. */
    private static GrugBox half(int facing, double bottom) {
        return new GrugBox(
                facing == 0 ? 0.5 : 0.0,
                bottom,
                facing == 2 ? 0.5 : 0.0,
                facing == 1 ? 0.5 : 1.0,
                bottom + 0.5,
                facing == 3 ? 0.5 : 1.0);
    }

    /** The quarter that the halves of two facings on different axes share. */
    private static GrugBox quarter(int first, int second, double bottom) {
        GrugBox a = half(first, bottom);
        GrugBox b = half(second, bottom);
        return new GrugBox(
                Math.max(a.x1(), b.x1()),
                bottom,
                Math.max(a.z1(), b.z1()),
                Math.min(a.x2(), b.x2()),
                bottom + 0.5,
                Math.min(a.z2(), b.z2()));
    }
}
