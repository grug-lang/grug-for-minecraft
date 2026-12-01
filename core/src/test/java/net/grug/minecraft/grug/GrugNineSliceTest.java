package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Pins the geometry a nine-sliced texture is drawn as, which is the reference's {@code
 * DrawableNineSliceTexture}: the four corners at their own pixel size, the four edges and the
 * middle tiled, with a partial tile clipped to the tile's own left columns and bottom rows.
 *
 * <p>No game call is involved, so the expected quads are written out here. The texture sizes and
 * borders are the ones the reference's own chrome uses: 20 by 20 with a 6 pixel border for the
 * search field and the page buttons, and 18 by 18 with a 4 pixel border for the ingredient slots.
 */
class GrugNineSliceTest {

    private static void assertQuad(
            GrugTextureQuad quad,
            double x,
            double y,
            double width,
            double height,
            double u0,
            double v0,
            double u1,
            double v1) {
        String actual = quad.toString();
        assertEquals(x, quad.x(), 1e-9, actual);
        assertEquals(y, quad.y(), 1e-9, actual);
        assertEquals(width, quad.width(), 1e-9, actual);
        assertEquals(height, quad.height(), 1e-9, actual);
        assertEquals(u0, quad.u0(), 1e-9, actual);
        assertEquals(v0, quad.v0(), 1e-9, actual);
        assertEquals(u1, quad.u1(), 1e-9, actual);
        assertEquals(v1, quad.v1(), 1e-9, actual);
    }

    @Test
    void aMiddleThatIsAMultipleOfItsTileDrawsCornersFourBandsAndWholeTiles() {
        // A 20 by 20 image with a 6 pixel border has an 8 by 8 middle, so a 20 by 20 rectangle
        // tiles it once and draws no partial tile.
        List<GrugTextureQuad> quads = GrugNineSlice.quads(5, 7, 20, 20, 20, 20, 6, 6, 6, 6);

        assertEquals(9, quads.size(), quads.toString());
        assertQuad(quads.get(0), 5, 7, 6, 6, 0.0, 0.0, 0.3, 0.3);
        assertQuad(quads.get(1), 5, 21, 6, 6, 0.0, 0.7, 0.3, 1.0);
        assertQuad(quads.get(2), 19, 7, 6, 6, 0.7, 0.0, 1.0, 0.3);
        assertQuad(quads.get(3), 19, 21, 6, 6, 0.7, 0.7, 1.0, 1.0);
        assertQuad(quads.get(4), 11, 7, 8, 6, 0.3, 0.0, 0.7, 0.3);
        assertQuad(quads.get(5), 11, 21, 8, 6, 0.3, 0.7, 0.7, 1.0);
        assertQuad(quads.get(6), 5, 13, 6, 8, 0.0, 0.3, 0.3, 0.7);
        assertQuad(quads.get(7), 19, 13, 6, 8, 0.7, 0.3, 1.0, 0.7);
        assertQuad(quads.get(8), 11, 13, 8, 8, 0.3, 0.3, 0.7, 0.7);
    }

    @Test
    void aPartialTileShowsTheTilesLeftColumnsAndBottomRows() {
        // 26 by 22 leaves 14 by 10 past the borders: one whole 8 by 8 tile and a 6 by 2 remainder
        // in each direction, which shows the tile's left six columns and bottom two rows.
        List<GrugTextureQuad> quads = GrugNineSlice.quads(0, 0, 26, 22, 20, 20, 6, 6, 6, 6);

        assertEquals(16, quads.size(), quads.toString());
        // The top band's remainder tile: six columns wide, two of the tile's eight masked off.
        assertQuad(quads.get(5), 14, 0, 6, 6, 0.3, 0.0, 0.6, 0.3);
        // The left band's whole tile, then its remainder tile anchored at the band's bottom, which
        // shows the tile's bottom two rows.
        assertQuad(quads.get(8), 0, 8, 6, 8, 0.0, 0.3, 0.3, 0.7);
        assertQuad(quads.get(9), 0, 6, 6, 2, 0.0, 0.6, 0.3, 0.7);
        // The middle's four tiles: whole, bottom remainder, right remainder, both remainders.
        assertQuad(quads.get(12), 6, 8, 8, 8, 0.3, 0.3, 0.7, 0.7);
        assertQuad(quads.get(13), 6, 6, 8, 2, 0.3, 0.6, 0.7, 0.7);
        assertQuad(quads.get(14), 14, 8, 6, 8, 0.3, 0.3, 0.6, 0.7);
        assertQuad(quads.get(15), 14, 6, 6, 2, 0.3, 0.6, 0.6, 0.7);
    }

    @Test
    void aRectangleSmallerThanItsBordersDrawsOverlappingCornersAndNeverFails() {
        // The reference draws the corners and skips the middle when there is no room for it, so the
        // corners overlap rather than the drawing being refused.
        List<GrugTextureQuad> quads = GrugNineSlice.quads(0, 0, 8, 8, 20, 20, 6, 6, 6, 6);

        assertEquals(4, quads.size(), quads.toString());
        assertQuad(quads.get(0), 0, 0, 6, 6, 0.0, 0.0, 0.3, 0.3);
        assertQuad(quads.get(1), 0, 2, 6, 6, 0.0, 0.7, 0.3, 1.0);
        assertQuad(quads.get(2), 2, 0, 6, 6, 0.7, 0.0, 1.0, 0.3);
        assertQuad(quads.get(3), 2, 2, 6, 6, 0.7, 0.7, 1.0, 1.0);
    }

    @Test
    void aTextureWithNoBorderIsOneStretchedQuad() {
        List<GrugTextureQuad> quads = GrugNineSlice.quads(0, 0, 20, 20, 20, 20, 0, 0, 0, 0);

        assertEquals(1, quads.size(), quads.toString());
        assertQuad(quads.get(0), 0, 0, 20, 20, 0.0, 0.0, 1.0, 1.0);
    }

    @Test
    void bordersThatLeaveNoMiddleDrawNothing() {
        assertTrue(GrugNineSlice.quads(0, 0, 20, 20, 20, 20, 10, 10, 6, 6).isEmpty());
        assertTrue(GrugNineSlice.quads(0, 0, 20, 20, 20, 20, 6, 6, 10, 10).isEmpty());
    }

    @Test
    void aSizelessImageDrawsNothing() {
        assertTrue(GrugNineSlice.quads(0, 0, 20, 20, 0, 20, 6, 6, 6, 6).isEmpty());
        assertTrue(GrugNineSlice.quads(0, 0, 20, 20, 20, 0, 6, 6, 6, 6).isEmpty());
    }

    @Test
    void bordersWhoseSumWrappedTheImageDrawNothing() {
        // Two borders of Integer.MAX_VALUE each sum to -2 in int arithmetic, which leaves an 18
        // pixel middle of a 16 pixel image and corner quads 2147483647 pixels wide. The host
        // refuses such a call (#2096), and a direct call records nothing rather than that.
        assertTrue(
                GrugNineSlice.quads(
                                0, 0, 20, 20, 16, 16, Integer.MAX_VALUE, Integer.MAX_VALUE, 1, 1)
                        .isEmpty());
        assertTrue(
                GrugNineSlice.quads(
                                0, 0, 20, 20, 16, 16, 1, 1, Integer.MAX_VALUE, Integer.MAX_VALUE)
                        .isEmpty());
    }

    @Test
    void aBorderOfNoPixelsDrawsNoQuadForThatSide() {
        // A 20 by 20 image with no bottom border: the two bottom corners would be zero pixels
        // high, so they are skipped rather than drawn as a line, and the bands that would tile
        // that border are skipped too. The top half is unchanged.
        List<GrugTextureQuad> quads = GrugNineSlice.quads(0, 0, 20, 20, 20, 20, 6, 6, 6, 0);

        assertEquals(6, quads.size(), quads.toString());
        assertQuad(quads.get(0), 0, 0, 6, 6, 0.0, 0.0, 0.3, 0.3);
        for (GrugTextureQuad quad : quads) {
            assertTrue(quad.width() > 0 && quad.height() > 0, quad.toString());
        }
    }

    @Test
    void aShortRectangleHasNoMiddleBandToTile() {
        // The rectangle is exactly the top border tall, so its middle is no pixels: the two side
        // bands and the middle band are skipped, and the top border still tiles across it.
        List<GrugTextureQuad> quads = GrugNineSlice.quads(0, 0, 20, 6, 20, 20, 6, 6, 6, 0);

        assertEquals(3, quads.size(), quads.toString());
        assertQuad(quads.get(0), 0, 0, 6, 6, 0.0, 0.0, 0.3, 0.3);
        assertQuad(quads.get(1), 14, 0, 6, 6, 0.7, 0.0, 1.0, 0.3);
        assertQuad(quads.get(2), 6, 0, 8, 6, 0.3, 0.0, 0.7, 0.3);
    }

    @Test
    void aPlainTextureIsOneQuadShowingTheWholeImage() {
        GrugScreenTexture texture =
                GrugScreenTexture.plain("assets/grug/textures/gui/x.png", 4, 6, 20, 9);

        assertEquals("assets/grug/textures/gui/x.png", texture.path());
        assertEquals(1, texture.quads().size());
        assertQuad(texture.quads().get(0), 4, 6, 20, 9, 0.0, 0.0, 1.0, 1.0);
    }
}
