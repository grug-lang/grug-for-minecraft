package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Covers {@link GrugInsertSlots}, the reference's slot rule for an item arriving at an inventory
 * from one side: its two vanilla sided tiles, a two-slot inventory, a three-slot one, and every
 * other size.
 */
class GrugInsertSlotsTest {

    @Test
    void aFurnaceTakesSlotTwoHorizontallyTheInputAboveAndTheFuelBelow() {
        for (int side = 2; side <= 5; side++) {
            GrugInsertSlots horizontal =
                    GrugInsertSlots.forTile(GrugInsertSlots.VanillaTile.FURNACE, side);
            assertEquals(2, horizontal.first(), "the result slot from side " + side);
            assertEquals(1, horizontal.count(), "the result slot from side " + side);
        }

        GrugInsertSlots above = GrugInsertSlots.forTile(GrugInsertSlots.VanillaTile.FURNACE, 1);
        assertEquals(0, above.first(), "the input slot from above");
        assertEquals(1, above.count(), "the input slot from above");

        GrugInsertSlots below = GrugInsertSlots.forTile(GrugInsertSlots.VanillaTile.FURNACE, 0);
        assertEquals(1, below.first(), "the fuel slot from below");
        assertEquals(1, below.count(), "the fuel slot from below");
    }

    @Test
    void aBrewingStandTakesSlotThreeAboveAndSlotsZeroToTwoOtherwise() {
        GrugInsertSlots above =
                GrugInsertSlots.forTile(GrugInsertSlots.VanillaTile.BREWING_STAND, 1);
        assertEquals(3, above.first(), "the ingredient slot from above");
        assertEquals(1, above.count(), "the ingredient slot from above");

        int[] otherSides = {0, 2, 3, 4, 5};
        for (int side : otherSides) {
            GrugInsertSlots bottles =
                    GrugInsertSlots.forTile(GrugInsertSlots.VanillaTile.BREWING_STAND, side);
            assertEquals(0, bottles.first(), "the bottle slots from side " + side);
            assertEquals(3, bottles.count(), "the bottle slots from side " + side);
        }
    }

    @Test
    void aTwoSlotInventoryTakesSlotOneFromASideAndSlotZeroVertically() {
        GrugInsertSlots side = GrugInsertSlots.forSide(2, 2);
        assertEquals(1, side.first());
        assertEquals(1, side.count());

        GrugInsertSlots unknown = GrugInsertSlots.forSide(2, 6);
        assertEquals(1, unknown.first(), "an unknown side is not vertical, so it is horizontal");
        assertEquals(1, unknown.count());

        GrugInsertSlots above = GrugInsertSlots.forSide(2, 1);
        assertEquals(0, above.first());
        assertEquals(1, above.count());

        GrugInsertSlots below = GrugInsertSlots.forSide(2, 0);
        assertEquals(0, below.first());
        assertEquals(1, below.count());
    }

    @Test
    void aThreeSlotInventoryTakesTheInputFromAboveAndTheFuelSlotFromBelow() {
        GrugInsertSlots above = GrugInsertSlots.forSide(3, 1);
        assertEquals(0, above.first());
        assertEquals(1, above.count());

        GrugInsertSlots below = GrugInsertSlots.forSide(3, 0);
        assertEquals(1, below.first());
        assertEquals(1, below.count());

        for (int side = 2; side <= 6; side++) {
            GrugInsertSlots horizontal = GrugInsertSlots.forSide(3, side);
            assertEquals(0, horizontal.count(), "a horizontal side is refused, side " + side);
        }
    }

    @Test
    void everyOtherInventoryTakesEverySlot() {
        for (int size : new int[] {0, 1, 4, 5, 9, 27}) {
            for (int side = 0; side <= 6; side++) {
                GrugInsertSlots slots = GrugInsertSlots.forSide(size, side);
                assertEquals(0, slots.first(), "size " + size + " from side " + side);
                assertEquals(size, slots.count(), "size " + size + " from side " + side);
            }
        }
    }
}
