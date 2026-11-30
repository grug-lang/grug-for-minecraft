package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The legacy {@code §} filter a version's font needs: a style code its font has no meaning for has
 * to go rather than draw as the white a colour code it does not know maps to, which is what turned
 * JEI's blue italic mod line into a white one on Beta 1.7.3 and Alpha. The reset stays, because
 * white is exactly what such a font draws for it.
 */
class GrugLegacyTextTest {

    @Test
    void textWithoutACodeIsUnchanged() {
        assertEquals("Stone", GrugLegacyText.supported("Stone", GrugLegacyText.COLOURS_AND_RESET));
        assertEquals("", GrugLegacyText.supported("", GrugLegacyText.COLOURS_AND_RESET));
    }

    @Test
    void theCodesTheFontHasAreKept() {
        assertEquals(
                "§9Dirt",
                GrugLegacyText.supported("§9Dirt", GrugLegacyText.COLOURS_AND_RESET),
                "a colour the older font reads stays a colour");
        assertEquals(
                "§ASticks",
                GrugLegacyText.supported("§ASticks", GrugLegacyText.COLOURS_AND_RESET),
                "the fonts match the code without case, so the capitals stay too");
        assertEquals(
                "§l§9Iron",
                GrugLegacyText.supported("§l§9Iron", GrugLegacyText.COLOURS_AND_STYLES),
                "1.2.5's font reads the styles, so a bold code is kept there");
    }

    @Test
    void aResetIsKeptBecauseWhiteIsWhatItMeans() {
        assertEquals(
                "§9Blue§rPlain§9Again",
                GrugLegacyText.supported("§9Blue§rPlain§9Again", GrugLegacyText.COLOURS_AND_RESET),
                "the older font draws the reset as white, which is what a reset means, so it stays"
                        + " and the colour code after it applies again");
    }

    @Test
    void aStyleTheFontCannotExpressIsDropped() {
        assertEquals(
                "§9Dirt",
                GrugLegacyText.supported("§9§oDirt", GrugLegacyText.COLOURS_AND_RESET),
                "the italic goes and the blue before it stays, which is the mod line's fix");
        assertEquals(
                "§9Dirt",
                GrugLegacyText.supported("§9§zDirt", GrugLegacyText.COLOURS_AND_RESET),
                "an unknown code is dropped rather than drawn as white");
        assertEquals(
                "§9Dirt",
                GrugLegacyText.supported("§9§xDirt", GrugLegacyText.COLOURS_AND_STYLES),
                "a code outside even 1.2.5's set is dropped there too");
    }

    @Test
    void aTrailingCodeNamesNothingAndIsDropped() {
        assertEquals("Dirt", GrugLegacyText.supported("Dirt§", GrugLegacyText.COLOURS_AND_RESET));
        assertEquals("§9", GrugLegacyText.supported("§9§", GrugLegacyText.COLOURS_AND_RESET));
    }
}
