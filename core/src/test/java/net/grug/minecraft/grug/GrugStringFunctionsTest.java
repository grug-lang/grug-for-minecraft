package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The String functions a mod edits text with, such as the text of a search field (#865). */
class GrugStringFunctionsTest {
    @Test
    void concatJoinsInOrder() {
        assertEquals("abc", HostFunctions.String_concat("ab", "c"));
        assertEquals("c", HostFunctions.String_concat("", "c"));
        assertEquals("", HostFunctions.String_concat("", ""));
    }

    @Test
    void lengthCountsACharacterOutsideTheBasicPlaneOnce() {
        assertEquals(0, HostFunctions.String_length(""));
        assertEquals(3, HostFunctions.String_length("abc"));
        assertEquals(2, HostFunctions.String_length("a😀"));
    }

    @Test
    void aCharacterCodeMustBeAWholeCodePointThatIsNotASurrogate() {
        assertTrue(HostFunctions.characterProblem(0).contains("from 1 to"));
        assertNull(HostFunctions.characterProblem(97));
        assertNull(HostFunctions.characterProblem(0xD7FF));
        assertNull(HostFunctions.characterProblem(0xE000));
        assertTrue(HostFunctions.characterProblem(0xD800 + 0.5).contains("whole number"));
        assertNull(HostFunctions.characterProblem(0x1F600));
        assertNull(HostFunctions.characterProblem(Character.MAX_CODE_POINT));
        assertTrue(HostFunctions.characterProblem(-1).contains("whole number"));
        assertTrue(HostFunctions.characterProblem(0.5).contains("whole number"));
        assertTrue(HostFunctions.characterProblem(0xD800).contains("surrogate"));
        assertTrue(HostFunctions.characterProblem(0xDFFF).contains("surrogate"));
        assertTrue(HostFunctions.characterProblem(0x110000).contains("whole number"));
        assertTrue(HostFunctions.characterProblem(Double.NaN).contains("whole number"));
    }

    @Test
    void aSubstringRangeMustBeWholeAndInsideTheText() {
        assertNull(HostFunctions.substringProblem("abc", 0, 3));
        assertNull(HostFunctions.substringProblem("abc", 1, 1));
        assertNull(HostFunctions.substringProblem("", 0, 0));
        assertTrue(HostFunctions.substringProblem("abc", -1, 2).contains("0 <= start <= end <= 3"));
        assertTrue(HostFunctions.substringProblem("abc", 2, 1).contains("whole numbers"));
        assertTrue(HostFunctions.substringProblem("abc", 0, 4).contains("whole numbers"));
        assertTrue(HostFunctions.substringProblem("abc", 0.5, 2).contains("whole numbers"));
        assertTrue(HostFunctions.substringProblem("abc", 0, 2.5).contains("whole numbers"));
        assertTrue(HostFunctions.substringProblem("abc", Double.NaN, 2).contains("whole"));
    }

    @Test
    void aCasePairOutsideAsciiFoldsAsJavaFoldsIt() {
        // The smoketest folds ASCII alone, so a coverage test cannot assert this pair; the language
        // contract is Java's own fold, which matches e acute with its upper case (#2365).
        assertTrue(HostFunctions.String_equals_ignore_case("\u00e9", "\u00c9"));
        assertFalse(HostFunctions.String_equals_ignore_case("\u00e9", "\u00e8"));
    }

    @Test
    void aLegacyFormattingCodeIsDroppedWithTheCharacterAfterIt() {
        assertEquals("Red", HostFunctions.stripLegacyFormatting("\u00a7cRed"));
        assertEquals("Blue", HostFunctions.stripLegacyFormatting("\u00a7l\u00a79Blue"));
        assertEquals("plain", HostFunctions.stripLegacyFormatting("plain"));
        assertEquals("", HostFunctions.stripLegacyFormatting(""));
        assertEquals("tail", HostFunctions.stripLegacyFormatting("tail\u00a7"));
    }
}
