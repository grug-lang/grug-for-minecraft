package net.grug.minecraft.grug;

/**
 * One textured quad of an overlay's drawing: where it lands on the screen and which part of the
 * texture it shows.
 *
 * <p>The coordinates are the quad's screen pixels from the window's top-left, and the texture
 * coordinates are the fraction of the image, from its top-left corner, so {@code (0, 0)} to {@code
 * (1, 1)} is the whole image. Loaders hand these to their own textured-quad primitive, which is why
 * nothing here knows about a game.
 */
public final class GrugTextureQuad {
    private final double x;
    private final double y;
    private final double width;
    private final double height;
    private final double u0;
    private final double v0;
    private final double u1;
    private final double v1;

    /**
     * @param x the quad's left edge, in screen pixels
     * @param y the quad's top edge, in screen pixels
     * @param width the quad's width, in screen pixels
     * @param height the quad's height, in screen pixels
     * @param u0 the left edge of the part of the image shown, as a fraction of its width
     * @param v0 the top edge of the part of the image shown, as a fraction of its height
     * @param u1 the right edge of the part of the image shown, as a fraction of its width
     * @param v1 the bottom edge of the part of the image shown, as a fraction of its height
     */
    public GrugTextureQuad(
            double x,
            double y,
            double width,
            double height,
            double u0,
            double v0,
            double u1,
            double v1) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.u0 = u0;
        this.v0 = v0;
        this.u1 = u1;
        this.v1 = v1;
    }

    /** The quad's left edge, in screen pixels. */
    public double x() {
        return x;
    }

    /** The quad's top edge, in screen pixels. */
    public double y() {
        return y;
    }

    /** The quad's width, in screen pixels. */
    public double width() {
        return width;
    }

    /** The quad's height, in screen pixels. */
    public double height() {
        return height;
    }

    /** The left edge of the part of the image shown, as a fraction of its width. */
    public double u0() {
        return u0;
    }

    /** The top edge of the part of the image shown, as a fraction of its height. */
    public double v0() {
        return v0;
    }

    /** The right edge of the part of the image shown, as a fraction of its width. */
    public double u1() {
        return u1;
    }

    /** The bottom edge of the part of the image shown, as a fraction of its height. */
    public double v1() {
        return v1;
    }

    @Override
    public String toString() {
        return "quad(" + x + ", " + y + ", " + width + "x" + height + " of " + u0 + "," + v0 + ".."
                + u1 + "," + v1 + ")";
    }
}
