package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The legacy {@code §} filter a version's font needs: a code its font has no meaning for has to go
 * rather than draw as the white a colour code it does not know maps to, which is what turned JEI's
 * blue italic mod line into a white one on Beta 1.7.3 and Alpha.
 */
class GrugLegacyTextTest {

    @Test
    void textWithoutACodeIsUnchanged() {
        assertEquals("Stone", GrugLegacyText.supported("Stone", GrugLegacyText.COLOURS));
        assertEquals("", GrugLegacyText.supported("", GrugLegacyText.COLOURS));
    }

    @Test
    void theCodesTheFontHasAreKept() {
        assertEquals(
                "§9Dirt",
                GrugLegacyText.supported("§9Dirt", GrugLegacyText.COLOURS),
                "a colour the older font reads stays a colour");
        assertEquals(
                "§ASticks",
                GrugLegacyText.supported("§ASticks", GrugLegacyText.COLOURS),
                "the fonts match the code without case, so the capitals stay too");
        assertEquals(
                "§l§9Iron",
                GrugLegacyText.supported("§l§9Iron", GrugLegacyText.COLOURS_AND_STYLES),
                "1.2.5's font reads the styles, so a bold code is kept there");
    }

    @Test
    void aCodeTheFontCannotExpressIsDropped() {
        assertEquals(
                "§9Dirt",
                GrugLegacyText.supported("§9§oDirt", GrugLegacyText.COLOURS),
                "the italic goes and the blue before it stays, which is the mod line's fix");
        assertEquals(
                "Dirt",
                GrugLegacyText.supported("§rDirt", GrugLegacyText.COLOURS),
                "a reset is a code the older font cannot express too");
        assertEquals(
                "§9Dirt",
                GrugLegacyText.supported("§z§9Dirt", GrugLegacyText.COLOURS),
                "an unknown colour is dropped rather than drawn as white");
        assertEquals(
                "§9Dirt",
                GrugLegacyText.supported("§9§xDirt", GrugLegacyText.COLOURS_AND_STYLES),
                "a code outside even 1.2.5's set is dropped there too");
    }

    @Test
    void aTrailingCodeNamesNothingAndIsDropped() {
        assertEquals("Dirt", GrugLegacyText.supported("Dirt§", GrugLegacyText.COLOURS));
        assertEquals("§9", GrugLegacyText.supported("§9§", GrugLegacyText.COLOURS));
    }
}
