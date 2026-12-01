package net.grug.minecraft.grug;

import java.util.Collections;
import java.util.List;

/**
 * One texture an overlay's render() recorded for the loader to draw on the screen: the mod's PNG to
 * bind and the quads it is drawn as.
 *
 * <p>A plain texture is one quad showing the whole image stretched over the rectangle the script
 * asked for; a nine-sliced one is the corners, edges and tiled middle of {@link GrugNineSlice}. The
 * quads are worked out when the call is recorded, so the loader only binds the image and hands the
 * quads to its own textured-quad primitive, and the geometry is the same on every loader.
 */
public final class GrugScreenTexture {
    private final String path;
    private final double x;
    private final double y;
    private final double width;
    private final double height;
    private final List<GrugTextureQuad> quads;

    private GrugScreenTexture(
            String path,
            double x,
            double y,
            double width,
            double height,
            List<GrugTextureQuad> quads) {
        this.path = path;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.quads = quads;
    }

    /** The whole image stretched over the rectangle given. */
    public static GrugScreenTexture plain(
            String path, double x, double y, double width, double height) {
        return new GrugScreenTexture(
                path,
                x,
                y,
                width,
                height,
                Collections.singletonList(
                        new GrugTextureQuad(x, y, width, height, 0.0, 0.0, 1.0, 1.0)));
    }

    /**
     * The image nine-sliced over the rectangle given, its borders in its own pixels.
     *
     * @param textureWidth the image's own width in pixels
     * @param textureHeight the image's own height in pixels
     */
    public static GrugScreenTexture nineSlice(
            String path,
            double x,
            double y,
            double width,
            double height,
            int left,
            int right,
            int top,
            int bottom,
            int textureWidth,
            int textureHeight) {
        return new GrugScreenTexture(
                path,
                x,
                y,
                width,
                height,
                GrugNineSlice.quads(
                        x,
                        y,
                        width,
                        height,
                        textureWidth,
                        textureHeight,
                        left,
                        right,
                        top,
                        bottom));
    }

    /** The mod's PNG to bind, as the script named it. */
    public String path() {
        return path;
    }

    /** The rectangle's left edge, in screen pixels. */
    public double x() {
        return x;
    }

    /** The rectangle's top edge, in screen pixels. */
    public double y() {
        return y;
    }

    /** The rectangle's width, in screen pixels. */
    public double width() {
        return width;
    }

    /** The rectangle's height, in screen pixels. */
    public double height() {
        return height;
    }

    /** The quads to draw, in the order they are drawn. */
    public List<GrugTextureQuad> quads() {
        return quads;
    }
}
