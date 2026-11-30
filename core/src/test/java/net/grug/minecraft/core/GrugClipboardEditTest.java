package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugClipboardEdit.Write;

import org.junit.jupiter.api.Test;

/**
 * Covers {@link GrugClipboardEdit}: every combination of a copy or a cut with the three answers the
 * clipboard can give, none of which needs a game or a clipboard, which is why the rule is a pure
 * function and not a branch inside four hosts (#1968).
 */
class GrugClipboardEditTest {

    @Test
    void aCutWithoutAClipboardStillRemovesTheSelection() {
        assertTrue(
                GrugClipboardEdit.deletesSelection(true, Write.NO_CLIPBOARD),
                "A headless client's cut still removes the text the player selected.");
    }

    @Test
    void aCutWhoseWriteSucceededRemovesTheSelection() {
        assertTrue(
                GrugClipboardEdit.deletesSelection(true, Write.WRITTEN),
                "A cut writes the text and then removes it.");
    }

    @Test
    void aCutWhoseWriteFailedKeepsTheSelection() {
        assertFalse(
                GrugClipboardEdit.deletesSelection(true, Write.FAILED),
                "A clipboard that kept its older contents must not see the text cut away,"
                        + " because the paste that follows would insert those instead.");
    }

    @Test
    void aCopyWithoutAClipboardKeepsTheSelection() {
        assertFalse(
                GrugClipboardEdit.deletesSelection(false, Write.NO_CLIPBOARD),
                "A copy never removes the selection.");
    }

    @Test
    void aCopyWhoseWriteSucceededKeepsTheSelection() {
        assertFalse(
                GrugClipboardEdit.deletesSelection(false, Write.WRITTEN),
                "A copy never removes the selection.");
    }

    @Test
    void aCopyWhoseWriteFailedKeepsTheSelection() {
        assertFalse(
                GrugClipboardEdit.deletesSelection(false, Write.FAILED),
                "A copy never removes the selection.");
    }
}
