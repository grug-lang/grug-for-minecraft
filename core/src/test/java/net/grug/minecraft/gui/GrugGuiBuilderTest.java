package net.grug.minecraft.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/** Covers the GUI layout's slot-bounds validation. */
class GrugGuiBuilderTest {

    @Test
    void anEmptyLayoutHasNoOutOfBoundsSlot() {
        assertFalse(new GrugGuiBuilder("texture").firstSlotOutsideInventory(9).isPresent());
    }

    @Test
    void aGridInsideTheInventoryIsAccepted() {
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(0, 0, 0));
        assertFalse(builder.firstSlotOutsideInventory(9).isPresent());
    }

    @Test
    void aGridStartingBelowZeroIsReported() {
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(-1, 0, 0));
        assertEquals(-1, builder.firstSlotOutsideInventory(9).getAsInt());
    }

    @Test
    void aGridRunningPastTheInventoryIsReported() {
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(5, 0, 0));
        assertEquals(9, builder.firstSlotOutsideInventory(9).getAsInt());
    }

    @Test
    void aResultIsNotCheckedAgainstTheInventory() {
        // A result has no slot at all, so it cannot be out of bounds no matter how small the
        // inventory is.
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.craftingResults.add(new GrugGuiBuilder.CraftingResultDef(0, 0));
        assertFalse(builder.firstSlotOutsideInventory(0).isPresent());
    }

    @Test
    void theFirstOutOfBoundsGridWins() {
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(0, 0, 0));
        builder.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(8, 0, 0));
        assertEquals(9, builder.firstSlotOutsideInventory(9).getAsInt());
    }

    @Test
    void aResultDoesNotHideABadGrid() {
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(9, 0, 0));
        builder.craftingResults.add(new GrugGuiBuilder.CraftingResultDef(0, 0));
        assertEquals(9, builder.firstSlotOutsideInventory(9).getAsInt());
    }

    @Test
    void aPlainSlotInsideTheInventoryIsAccepted() {
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.slots.add(new GrugGuiBuilder.SlotDef(8, 80, 41));
        assertFalse(builder.firstSlotOutsideInventory(9).isPresent());
    }

    @Test
    void aPlainSlotPastTheInventoryIsReported() {
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.slots.add(new GrugGuiBuilder.SlotDef(9, 80, 41));
        assertEquals(9, builder.firstSlotOutsideInventory(9).getAsInt());
        // A slot naming a negative index is reported the same way, because no inventory has one.
        builder.slots.clear();
        builder.slots.add(new GrugGuiBuilder.SlotDef(-1, 80, 41));
        assertEquals(-1, builder.firstSlotOutsideInventory(9).getAsInt());
    }

    @Test
    void aBadSlotIsReportedOnceTheGridsAreClean() {
        GrugGuiBuilder builder = new GrugGuiBuilder("texture");
        builder.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(0, 0, 0));
        builder.slots.add(new GrugGuiBuilder.SlotDef(12, 0, 0));
        builder.slots.add(new GrugGuiBuilder.SlotDef(0, 0, 0));
        assertEquals(12, builder.firstSlotOutsideInventory(9).getAsInt());
    }

    @Test
    void negativeHeightsCountFromTheBottomEdge() {
        GrugGuiBuilder layout = new GrugGuiBuilder("t");
        layout.height = 200;
        layout.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(0, 1, -155));
        layout.slots.add(new GrugGuiBuilder.SlotDef(0, 2, -20));
        layout.slots.add(new GrugGuiBuilder.SlotDef(1, 3, 20));
        layout.rects.add(new GrugGuiBuilder.RectDef(1, -10, 2, 3, 4));
        layout.labels.add(new GrugGuiBuilder.LabelDef("a", 1, -5, 2, 0F, 1F, 0));
        layout.playerInvY = -94;
        layout.hotbarY = -36;

        layout.resolveBottomEdge();

        assertEquals(45, layout.craftingGrids.get(0).y());
        assertEquals(180, layout.slots.get(0).y());
        assertEquals(20, layout.slots.get(1).y());
        assertEquals(190, layout.rects.get(0).y());
        assertEquals(195, layout.labels.get(0).y());
        assertEquals(106, layout.playerInvY);
        assertEquals(164, layout.hotbarY);
    }

    @Test
    void aLabelIsTrimmedToItsWidthAndAlignedByItsDrawnWidth() {
        GrugGuiBuilder.LabelDef trimmed =
                new GrugGuiBuilder.LabelDef("abcdef", 10, 0, 0, 0F, 1F, 12);
        assertEquals("ab", trimmed.shown(text -> text.length() * 6));
        assertEquals("", trimmed.shown(text -> 100));
        GrugGuiBuilder.LabelDef whole =
                new GrugGuiBuilder.LabelDef("abcdef", 100, 0, 0, 1F, 0.5F, 0);
        assertEquals("abcdef", whole.shown(text -> 1000));
        assertEquals(80F, whole.left(40));
    }
}
