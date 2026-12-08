package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

/**
 * Pins that a sprite reaches a grug sheet texel for texel, including the texels a draw would
 * change.
 *
 * <p>The values are the coverage item's own PNG, which is what caught the defect this guards: the
 * game draws a flat item icon with the colour it reads and ignores the alpha, so a texel that only
 * the copy path keeps can be seen in a capture.
 */
class GrugSheetTileTest {

    /** The coverage item's one half-transparent texel, {@code (150,136,114)} at alpha 34. */
    private static final int HALF_TRANSPARENT = 0x2296_8872;

    /** One of its fully transparent texels, {@code (107,63,127)} at alpha 0. */
    private static final int TRANSPARENT = 0x006B_3F7F;

    /** One of its opaque texels, {@code (140,85,18)}. */
    private static final int OPAQUE = 0xFF8C_5512;

    @Test
    void aHalfTransparentTexelArrivesWithItsOwnColour() {
        BufferedImage sprite = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        sprite.setRGB(0, 0, TRANSPARENT);
        sprite.setRGB(11, 0, HALF_TRANSPARENT);
        sprite.setRGB(6, 0, OPAQUE);

        int x = 32;
        int y = 48;
        BufferedImage sheet = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        GrugSheetTile.copy(sprite, sheet, x, y);

        // A draw composites the sprite onto the tile's transparency, so this texel came back
        // (150,135,113) instead of the (150,136,114) the mod shipped: alpha times the sprite plus
        // one minus alpha times the empty tile, rounded. The copy must not do that.
        assertEquals(HALF_TRANSPARENT, sheet.getRGB(x + 11, y), "the half-transparent texel");

        // Alpha 0 stays alpha 0, and the colour under it survives a copy where a draw clears it.
        assertEquals(0, sheet.getRGB(x, y) >>> 24, "the transparent texel's alpha");
        assertEquals(TRANSPARENT, sheet.getRGB(x, y), "the transparent texel");

        // An opaque texel is the same through either path. It is here so a failure above is about
        // compositing rather than about the sprite landing somewhere else in the sheet.
        assertEquals(OPAQUE, sheet.getRGB(x + 6, y), "the opaque texel");

        for (int row = 0; row < 16; row++) {
            for (int column = 0; column < 16; column++) {
                assertEquals(
                        sprite.getRGB(column, row),
                        sheet.getRGB(x + column, y + row),
                        "texel " + column + ", " + row);
            }
        }
    }

    @Test
    void aSpriteSmallerThanTheTileLeavesTheRestOfTheTileAlone() {
        // A hot reload of a texture that got smaller must not blank the texels the smaller file
        // does not reach: they keep what the previous reload put there.
        int x = 16;
        int y = 32;
        BufferedImage sheet = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        sheet.setRGB(x + 12, y + 12, OPAQUE);

        BufferedImage sprite = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        sprite.setRGB(0, 0, HALF_TRANSPARENT);
        GrugSheetTile.copy(sprite, sheet, x, y);

        assertEquals(HALF_TRANSPARENT, sheet.getRGB(x, y), "the copied texel");
        assertEquals(OPAQUE, sheet.getRGB(x + 12, y + 12), "the texel past the smaller sprite");
    }
}
