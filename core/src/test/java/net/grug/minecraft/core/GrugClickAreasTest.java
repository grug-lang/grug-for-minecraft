package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pins the reference's click areas and their containment rule, and the recipe type names its tab
 * lookup answers (#867).
 */
class GrugClickAreasTest {

    @Test
    void theCraftingArrowOpensCrafting() {
        assertEquals("crafting", GrugClickAreas.recipeTypesAt("crafting", 88, 32));
        assertEquals("crafting", GrugClickAreas.recipeTypesAt("crafting", 115, 54));
        assertEquals("", GrugClickAreas.recipeTypesAt("crafting", 87, 32));
        assertEquals("", GrugClickAreas.recipeTypesAt("crafting", 88, 31));
        assertEquals("", GrugClickAreas.recipeTypesAt("crafting", 116, 32));
        assertEquals("", GrugClickAreas.recipeTypesAt("crafting", 88, 55));
    }

    @Test
    void theFurnacesOpenTheirCookingTypeAndFuel() {
        assertEquals("smelting,fuel", GrugClickAreas.recipeTypesAt("furnace", 78, 32));
        assertEquals("smoking,fuel", GrugClickAreas.recipeTypesAt("smoker", 78, 32));
        assertEquals("blasting,fuel", GrugClickAreas.recipeTypesAt("blast_furnace", 78, 32));
    }

    @Test
    void theOtherScreensOpenTheirOwnCategory() {
        assertEquals("crafting", GrugClickAreas.recipeTypesAt("inventory", 137, 29));
        assertEquals("brewing", GrugClickAreas.recipeTypesAt("brewing_stand", 97, 16));
        assertEquals("anvil", GrugClickAreas.recipeTypesAt("anvil", 102, 48));
        assertEquals("smithing", GrugClickAreas.recipeTypesAt("smithing", 68, 49));
    }

    @Test
    void aPointOutsideEveryAreaOpensNothing() {
        assertEquals("", GrugClickAreas.recipeTypesAt("crafting", 0, 0));
        assertEquals("", GrugClickAreas.recipeTypesAt(null, 88, 32));
        assertEquals("", GrugClickAreas.recipeTypesAt("chest", 88, 32));
    }

    @Test
    void aPointThatIsNotAFiniteNumberOpensNothing() {
        assertEquals("", GrugClickAreas.recipeTypesAt("crafting", Double.NaN, 32));
        assertEquals("", GrugClickAreas.recipeTypesAt("crafting", 88, Double.POSITIVE_INFINITY));
        assertFalse(GrugClickAreas.isPosition(Double.NaN, 0));
        assertTrue(GrugClickAreas.isPosition(1, 2));
    }

    @Test
    void everyScreenTheTableNamesIsListed() {
        assertEquals(8, GrugClickAreas.screenKinds().size());
        assertTrue(GrugClickAreas.screenKinds().contains("crafting"));
        assertTrue(GrugClickAreas.screenKinds().contains("smithing"));
    }
}
