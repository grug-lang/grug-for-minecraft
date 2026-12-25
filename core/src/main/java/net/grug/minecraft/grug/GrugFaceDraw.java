package net.grug.minecraft.grug;

/**
 * A stack's icon or a line of text lying flat on one face of a block for one frame (#2439).
 *
 * <p>A loader moves to {@link #point}, turns by {@link #turns} and then draws with x to the right,
 * y up and z out of the face, which reads upright from outside, north being the top of the top and
 * bottom faces.
 */
public final class GrugFaceDraw implements GrugFrameDraw {
    /** How far outside the face the draw lies, so the block's own face does not cover it. */
    private static final double LIFT = 0.02;

    private static final float[][][] TURNS = {
        {{90, 1, 0, 0}, {180, 0, 0, 1}},
        {{-90, 1, 0, 0}},
        {{180, 0, 1, 0}},
        {},
        {{-90, 0, 1, 0}},
        {{90, 0, 1, 0}}
    };

    private final Object item;
    private final int damage;
    private final String text;
    private final int color;
    private final int face;
    private final double u;
    private final double v;
    private final double size;

    private GrugFaceDraw(
            Object item,
            int damage,
            String text,
            int color,
            int face,
            double u,
            double v,
            double size) {
        this.item = item;
        this.damage = damage;
        this.text = text;
        this.color = color;
        this.face = face;
        this.u = u;
        this.v = v;
        this.size = size;
    }

    public static GrugFaceDraw icon(
            Object item, int damage, int face, double u, double v, double size) {
        return new GrugFaceDraw(item, damage, null, 0, face, u, v, size);
    }

    public static GrugFaceDraw line(
            String text, int color, int face, double u, double v, double height) {
        return new GrugFaceDraw(null, 0, text, color, face, u, v, height);
    }

    /** What is wrong with a face draw's arguments, or null where nothing is. */
    static String problem(double face, double u, double v, double size) {
        if (!(face >= 0 && face <= 5 && face == Math.floor(face))) {
            return "The face has to be a whole number from 0 to 5.";
        }
        if (Double.isNaN(u - u) || Double.isNaN(v - v) || Double.isNaN(size - size)) {
            return "The position and size have to be finite.";
        }
        if (size <= 0) {
            return "The size has to be above 0.";
        }
        return null;
    }

    /** The game's item object, or null for a line of text. */
    public Object item() {
        return item;
    }

    public int damage() {
        return damage;
    }

    /** The line, or null for an icon. */
    public String text() {
        return text;
    }

    public int color() {
        return color;
    }

    /** The icon's edge or the font line's height, in blocks. */
    public double size() {
        return size;
    }

    /** The middle of the draw, in blocks from the block's minimum corner. */
    public double[] point() {
        double near = -LIFT;
        double far = 1 + LIFT;
        switch (face) {
            case 0:
                return new double[] {u, near, v};
            case 1:
                return new double[] {u, far, v};
            case 2:
                return new double[] {u, v, near};
            case 3:
                return new double[] {u, v, far};
            case 4:
                return new double[] {near, v, u};
            default:
                return new double[] {far, v, u};
        }
    }

    /** The rotations to apply in order, each as degrees and an axis. */
    public float[][] turns() {
        return TURNS[face];
    }
}
