package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Pins the reference's CraftingGridHelper placement against the cells its own screens draw: a one
 * cell recipe in the middle, a one row recipe in the middle row, a one column recipe in the middle
 * column, a two by two in the top left, and a full grid row-major (#867).
 */
class GrugCraftingGridTest {

    @Test
    void aShapelessGridGrowsByItsIngredientCount() {
        assertEquals(1, GrugCraftingGrid.shapelessSize(1));
        assertEquals(2, GrugCraftingGrid.shapelessSize(2));
        assertEquals(2, GrugCraftingGrid.shapelessSize(4));
        assertEquals(3, GrugCraftingGrid.shapelessSize(5));
        assertEquals(3, GrugCraftingGrid.shapelessSize(9));
    }

    @Test
    void oneCellSitsInTheMiddle() {
        assertEquals(4, GrugCraftingGrid.index(0, 1, 1));
    }

    @Test
    void aOneColumnRecipeRunsDownTheMiddleColumn() {
        assertEquals(1, GrugCraftingGrid.index(0, 1, 2));
        assertEquals(4, GrugCraftingGrid.index(1, 1, 2));
        assertEquals(1, GrugCraftingGrid.index(0, 1, 3));
        assertEquals(7, GrugCraftingGrid.index(2, 1, 3));
    }

    @Test
    void aOneRowRecipeRunsAlongTheMiddleRow() {
        assertEquals(3, GrugCraftingGrid.index(0, 3, 1));
        assertEquals(5, GrugCraftingGrid.index(2, 3, 1));
    }

    @Test
    void aTwoByTwoSitsInTheTopLeft() {
        assertEquals(0, GrugCraftingGrid.index(0, 2, 2));
        assertEquals(1, GrugCraftingGrid.index(1, 2, 2));
        assertEquals(3, GrugCraftingGrid.index(2, 2, 2));
        assertEquals(4, GrugCraftingGrid.index(3, 2, 2));
    }

    @Test
    void aTwoWideOneHighRecipeRunsAlongTheMiddleRow() {
        assertEquals(3, GrugCraftingGrid.index(0, 2, 1));
        assertEquals(6, GrugCraftingGrid.index(3, 2, 1));
    }

    @Test
    void aTwoWideRecipeWithMoreIngredientsThanAColumnSkipsTheGapColumn() {
        assertEquals(6, GrugCraftingGrid.index(4, 2, 2));
        assertEquals(7, GrugCraftingGrid.index(5, 2, 2));
    }

    @Test
    void aFullGridIsRowMajor() {
        for (int index = 0; index < 9; index++) {
            assertEquals(index, GrugCraftingGrid.index(index, 3, 3));
        }
    }

    @Test
    void aThreeWideTwoHighRecipeFillsTheTopRowsBelowTheFirst() {
        assertEquals(3, GrugCraftingGrid.index(0, 3, 2));
        assertEquals(8, GrugCraftingGrid.index(5, 3, 2));
    }
}
