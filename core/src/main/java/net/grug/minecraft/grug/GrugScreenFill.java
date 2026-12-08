package net.grug.minecraft.grug;

/**
 * One flat rectangle an overlay's render() recorded for the loader to fill on the screen: the dim a
 * recipe screen lays over the whole window, or a strip of a part of it.
 *
 * <p>The colour is the script's, alpha included, so a fill at 255 hides what is under it and a
 * lower alpha shades it. The corners are screen pixels from the window's top-left, the first of
 * each pair no greater than the second, like a box.
 */
public final class GrugScreenFill implements GrugOverlayElement {
    private final double x1;
    private final double y1;
    private final double x2;
    private final double y2;
    private final int argb;

    /**
     * @param x1 the nearer corner's screen pixel, from the window's top-left
     * @param y1 the nearer corner's screen pixel, from the window's top-left
     * @param x2 the far corner's screen pixel, from the window's top-left
     * @param y2 the far corner's screen pixel, from the window's top-left
     * @param argb the fill's colour, its alpha in the top byte
     */
    public GrugScreenFill(double x1, double y1, double x2, double y2, int argb) {
        this.x1 = x1;
        this.y1 = y1;
        this.x2 = x2;
        this.y2 = y2;
        this.argb = argb;
    }

    /** The nearer corner's screen pixel, from the window's top-left. */
    public double x1() {
        return x1;
    }

    /** The nearer corner's screen pixel, from the window's top-left. */
    public double y1() {
        return y1;
    }

    /** The far corner's screen pixel, from the window's top-left. */
    public double x2() {
        return x2;
    }

    /** The far corner's screen pixel, from the window's top-left. */
    public double y2() {
        return y2;
    }

    /** The fill's colour, its alpha in the top byte. */
    public int argb() {
        return argb;
    }
}
