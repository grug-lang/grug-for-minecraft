package net.grug.minecraft.grug;

import java.awt.image.BufferedImage;

/**
 * Copies a mod's sprite into one tile of a grug sheet, texel for texel.
 *
 * <p>This is a pixel copy and not a draw, and it has to stay one. Drawing the sprite onto the tile
 * composites it with the tile's transparency: the result is {@code source * alpha + tile * (1 -
 * alpha)}, so any texel that is only partly transparent comes back a different colour. The coverage
 * item's one such texel, {@code (150,136,114)} at alpha 34, came back {@code (150,135,113)} when
 * the copy was a draw, and the game draws a flat item icon with the colour it reads and ignores the
 * alpha, so that part in 255 showed in a capture (#3035).
 *
 * <p>Alpha is copied too, and a fully transparent texel keeps whatever colour it has under its
 * zero, which is what lets the pixels compare equal to the file the mod ships. {@link
 * GrugSpritePadding} is the same kind of decision over plain texels: it is here, and unit-tested,
 * so a loader cannot quietly turn it back into a draw.
 */
public final class GrugSheetTile {

    /** The side of one sheet tile in texels: a quarter of a 256 by 256 sheet is 16 of them. */
    public static final int TILE = 16;

    private GrugSheetTile() {}

    /**
     * Copies the top left 16 by 16 texels of {@code sprite}, or as many as it has, into {@code
     * sheet} at the tile whose top left corner is {@code (x, y)}.
     *
     * <p>A texture that is taller than a tile is an animated sprite stack in these versions, and
     * only its first frame is copied: a grug sheet does not animate the frames today (#3064). The
     * clip is bounded to this first frame and pinned by {@link GrugSheetTileTest}, rather than
     * being a draw that runs off the tile, so a mod with an animated texture sees one still frame
     * and the issue records the next step.
     *
     * <p>A texel of the sheet outside the copied area is left alone, so a tile in a sheet that was
     * already given a sprite is overwritten only where the new sprite reaches, which is how a hot
     * reload of a smaller texture reaches it.
     *
     * @param sprite the mod's texture, read into an image
     * @param sheet the sheet being built, which has to be at least {@code x + 16} by {@code y + 16}
     * @param x the tile's left column in the sheet
     * @param y the tile's top row in the sheet
     */
    public static void copy(BufferedImage sprite, BufferedImage sheet, int x, int y) {
        int width = Math.min(TILE, sprite.getWidth());
        int height = Math.min(TILE, sprite.getHeight());
        int[] pixels = sprite.getRGB(0, 0, width, height, null, 0, width);
        sheet.setRGB(x, y, width, height, pixels, 0, width);
    }
}
