package net.grug.minecraft.grug;

/**
 * A box drawn with one of the mod's own textures for one frame, as the {@code draw_box} host
 * function recorded it.
 *
 * <p>The reference's block entities are built from boxes: BuildCraft's pump tube and its pipes are
 * an {@code EntityBlock}, which the game draws from a texture the mod ships. A grug mod cannot
 * define an entity, so its block entity draws the same box through this frame draw, and what core
 * records is the texture resource and the box, which is all a loader needs and all a test can check
 * without a renderer.
 *
 * <p>The texture is the resource string the compiler rewrote, which names the mod first, such as
 * {@code buildcraft/assets/grug/textures/block/pump_tube.png}. The box is reached from the block's
 * minimum corner, exactly as {@link GrugBox} is, so a loader adds the block's position to the
 * corners. Drawing is in the order the script called it, with the other frame draws.
 *
 * <p>What a loader draws is not one box but the unit cubes it covers, because that is how the
 * reference's box renderer draws it: each cube shows the part of the image from 0 to its fraction
 * on each axis, so a half-wide shaft shows half the tile across and repeats the whole tile once per
 * block of height. {@link #cubesX()}, {@link #cubesY()} and {@link #cubesZ()} say how many cubes
 * each axis covers, which is the loop a loader runs and the part a Java test can decide: a
 * zero-size axis covers none, so nothing is drawn, and an axis is a whole number of cubes rounded
 * up.
 */
public final class GrugBoxDraw implements GrugFrameDraw {
    /**
     * The most unit cubes one box may cover.
     *
     * <p>A loader draws one cube at a time, so the count is the work one draw call costs on every
     * frame the block entity is on screen. The reference's own boxes are a handful of cubes, and a
     * box reaching past its block is drawn unclipped by design, so the limit has to allow a large
     * structure while refusing the arithmetic that would stall a frame for millions of cubes.
     * Sixteen blocks on an axis is generous for a block entity's own shape and bounds one draw at
     * 4096.
     */
    public static final int MAX_CUBES = 4096;

    private final String texture;
    private final double x1;
    private final double y1;
    private final double z1;
    private final double x2;
    private final double y2;
    private final double z2;

    /**
     * @param texture the mod-relative PNG the box is drawn with, mod name first
     */
    public GrugBoxDraw(
            String texture, double x1, double y1, double z1, double x2, double y2, double z2) {
        this.texture = texture;
        this.x1 = x1;
        this.y1 = y1;
        this.z1 = z1;
        this.x2 = x2;
        this.y2 = y2;
        this.z2 = z2;
    }

    /** The PNG the box is drawn with, named from the mods directory. */
    public String texture() {
        return texture;
    }

    public double x1() {
        return x1;
    }

    public double y1() {
        return y1;
    }

    public double z1() {
        return z1;
    }

    public double x2() {
        return x2;
    }

    public double y2() {
        return y2;
    }

    public double z2() {
        return z2;
    }

    /** How many unit cubes the box covers along x. */
    public int cubesX() {
        return cubes(x1, x2);
    }

    /** How many unit cubes the box covers along y. */
    public int cubesY() {
        return cubes(y1, y2);
    }

    /** How many unit cubes the box covers along z. */
    public int cubesZ() {
        return cubes(z1, z2);
    }

    /**
     * How many unit cubes the box covers in all, which is the loop every loader runs for it.
     *
     * <p>Each axis is widened to a long before multiplying, and the product saturates at {@link
     * Long#MAX_VALUE} instead of wrapping. Two int-sized axes cannot overflow a long, so the
     * product of the first two is exact; a box whose axes each saturate the int cast would still
     * overflow the third multiplication to a small or negative count and pass a limit check it is
     * far past. A box with a zero axis covers no cube, so its answer is 0 however large the others
     * are.
     */
    public long cubeCount() {
        long x = cubesX();
        long y = cubesY();
        long z = cubesZ();
        if (x == 0 || y == 0 || z == 0) {
            return 0;
        }
        long xy = x * y;
        if (xy > Long.MAX_VALUE / z) {
            return Long.MAX_VALUE;
        }
        return xy * z;
    }

    /**
     * The cubes one axis covers: the reference's loop runs while its index is below the size, so a
     * fractional remainder is one more cube showing that part of the image, and an axis of no
     * extent covers none. The corners are ordered, so the size is never negative.
     */
    private static int cubes(double from, double to) {
        return (int) Math.ceil(to - from);
    }

    @Override
    public String toString() {
        return "GrugBoxDraw[" + texture + "]";
    }
}
