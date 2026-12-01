package net.grug.minecraft.grug;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The quads a nine-sliced texture is drawn as, which is the reference's {@code
 * DrawableNineSliceTexture} geometry: the four corners at their own pixel size, the four edges and
 * the middle tiled, so a border keeps its shape while the area stretches.
 *
 * <p>The reference tiles a middle area from the bottom up and from the left rightwards, and a tile
 * that does not fit whole is clipped to the tile's own left columns and bottom rows, which is why a
 * partial tile draws the texture's bottom-right corner rather than a squashed copy. Its {@code
 * middleHeight} is computed from the texture's width instead of its height. Every texture the
 * reference ships is square, where the two agree; this helper uses the height, so a non-square
 * image would tile its middle bands by its real height rather than by its width.
 *
 * <p>The arithmetic is in doubles so a rectangle can sit on a half pixel, but every whole-number
 * input divides into the same tiles the reference's integer arithmetic does, and a whole-number
 * rectangle yields the same pixel quads. This class holds no game call, so a unit test pins the
 * geometry without a running game.
 */
public final class GrugNineSlice {
    private GrugNineSlice() {}

    /**
     * The quads of one nine-sliced texture over the rectangle given.
     *
     * @param x the rectangle's left edge, in screen pixels
     * @param y the rectangle's top edge, in screen pixels
     * @param width the rectangle's width, in screen pixels, positive
     * @param height the rectangle's height, in screen pixels, positive
     * @param textureWidth the image's own width in pixels, which the middle tile is as wide as
     * @param textureHeight the image's own height in pixels, which the middle tile is as high as
     * @param left the width of the image's left border, in its own pixels
     * @param right the width of the image's right border, in its own pixels
     * @param top the height of the image's top border, in its own pixels
     * @param bottom the height of the image's bottom border, in its own pixels
     */
    public static List<GrugTextureQuad> quads(
            double x,
            double y,
            double width,
            double height,
            int textureWidth,
            int textureHeight,
            int left,
            int right,
            int top,
            int bottom) {
        if (textureWidth <= 0 || textureHeight <= 0) {
            return Collections.emptyList();
        }
        int middleWidth = textureWidth - left - right;
        int middleHeight = textureHeight - top - bottom;
        // A border larger than the image wraps the subtraction above, which leaves a middle wider
        // than the image it is cut from and quads of that wrapped border's own size. The host
        // refuses such a call before it is recorded (#2096), so this only guards a direct caller,
        // which draws nothing rather than a size nothing asked for.
        if (middleWidth > textureWidth || middleHeight > textureHeight) {
            return Collections.emptyList();
        }
        if (middleWidth <= 0 || middleHeight <= 0) {
            return Collections.emptyList();
        }
        // The image's own coordinates as the fraction of it each border edge sits at.
        double uLeft = (double) left / textureWidth;
        double uRight = 1.0 - (double) right / textureWidth;
        double vTop = (double) top / textureHeight;
        double vBottom = 1.0 - (double) bottom / textureHeight;
        List<GrugTextureQuad> quads = new ArrayList<>();
        // The four corners, which never scale.
        add(quads, 0.0, 0.0, uLeft, vTop, x, y, left, top);
        add(quads, 0.0, vBottom, uLeft, 1.0, x, y + height - bottom, left, bottom);
        add(quads, uRight, 0.0, 1.0, vTop, x + width - right, y, right, top);
        add(
                quads,
                uRight,
                vBottom,
                1.0,
                1.0,
                x + width - right,
                y + height - bottom,
                right,
                bottom);
        double tiledWidth = width - left - right;
        double tiledHeight = height - top - bottom;
        if (tiledWidth > 0) {
            tile(quads, uLeft, 0.0, uRight, vTop, x + left, y, tiledWidth, top, middleWidth, top);
            tile(
                    quads,
                    uLeft,
                    vBottom,
                    uRight,
                    1.0,
                    x + left,
                    y + height - bottom,
                    tiledWidth,
                    bottom,
                    middleWidth,
                    bottom);
        }
        if (tiledHeight > 0) {
            tile(
                    quads,
                    0.0,
                    vTop,
                    uLeft,
                    vBottom,
                    x,
                    y + top,
                    left,
                    tiledHeight,
                    left,
                    middleHeight);
            tile(
                    quads,
                    uRight,
                    vTop,
                    1.0,
                    vBottom,
                    x + width - right,
                    y + top,
                    right,
                    tiledHeight,
                    right,
                    middleHeight);
        }
        if (tiledWidth > 0 && tiledHeight > 0) {
            tile(
                    quads,
                    uLeft,
                    vTop,
                    uRight,
                    vBottom,
                    x + left,
                    y + top,
                    tiledWidth,
                    tiledHeight,
                    middleWidth,
                    middleHeight);
        }
        return Collections.unmodifiableList(quads);
    }

    /**
     * One part of the image tiled over the area given, the reference's {@code drawTiled}.
     *
     * @param uMin the left edge of the part of the image, as a fraction of its width
     * @param vMin the top edge of the part of the image, as a fraction of its height
     * @param uMax the right edge of the part of the image, as a fraction of its width
     * @param vMax the bottom edge of the part of the image, as a fraction of its height
     * @param xOffset the area's left edge, in screen pixels
     * @param yOffset the area's top edge, in screen pixels
     * @param tiledWidth the area's width, in screen pixels
     * @param tiledHeight the area's height, in screen pixels
     * @param tileWidth one tile's width, in pixels of the image
     * @param tileHeight one tile's height, in pixels of the image
     */
    private static void tile(
            List<GrugTextureQuad> quads,
            double uMin,
            double vMin,
            double uMax,
            double vMax,
            double xOffset,
            double yOffset,
            double tiledWidth,
            double tiledHeight,
            int tileWidth,
            int tileHeight) {
        if (tileWidth <= 0 || tileHeight <= 0) {
            return;
        }
        int xTileCount = (int) (tiledWidth / tileWidth);
        double xRemainder = tiledWidth - xTileCount * (double) tileWidth;
        int yTileCount = (int) (tiledHeight / tileHeight);
        double yRemainder = tiledHeight - yTileCount * (double) tileHeight;
        // Tiles are laid from the area's bottom up, so a remainder tile ends at the area's edge.
        double yStart = yOffset + tiledHeight;
        double uSize = uMax - uMin;
        double vSize = vMax - vMin;
        for (int xTile = 0; xTile <= xTileCount; xTile++) {
            for (int yTile = 0; yTile <= yTileCount; yTile++) {
                double width = xTile == xTileCount ? xRemainder : tileWidth;
                double height = yTile == yTileCount ? yRemainder : tileHeight;
                double tileX = xOffset + xTile * (double) tileWidth;
                double tileY = yStart - (yTile + 1) * (double) tileHeight;
                if (width <= 0 || height <= 0) {
                    continue;
                }
                // A clipped tile shows the image's left columns and bottom rows.
                double maskRight = tileWidth - width;
                double maskTop = tileHeight - height;
                double uOffset = maskRight / tileWidth * uSize;
                double vOffset = maskTop / tileHeight * vSize;
                add(
                        quads,
                        uMin,
                        vMin + vOffset,
                        uMax - uOffset,
                        vMax,
                        tileX,
                        tileY + maskTop,
                        width,
                        height);
            }
        }
    }

    private static void add(
            List<GrugTextureQuad> quads,
            double u0,
            double v0,
            double u1,
            double v1,
            double x,
            double y,
            double width,
            double height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        quads.add(new GrugTextureQuad(x, y, width, height, u0, v0, u1, v1));
    }
}
