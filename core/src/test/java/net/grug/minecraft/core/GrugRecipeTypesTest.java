package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pins the port's kind and title to the reference recipe type it stands for, which the click areas,
 * the catalysts and the transfer handlers name (#867).
 */
class GrugRecipeTypesTest {

    @Test
    void everyKindMapsToItsReferenceType() {
        assertEquals(
                "crafting",
                GrugRecipeTypes.reference("crafting", "gui.jei.category.craftingTable"));
        assertEquals(
                "stonecutting",
                GrugRecipeTypes.reference("stonecutting", "gui.jei.category.stoneCutter"));
        assertEquals(
                "campfire_cooking",
                GrugRecipeTypes.reference("campfire", "gui.jei.category.campfire"));
        assertEquals("fuel", GrugRecipeTypes.reference("fuel", "gui.jei.category.fuel"));
        assertEquals("brewing", GrugRecipeTypes.reference("brewing", "gui.jei.category.brewing"));
        assertEquals("anvil", GrugRecipeTypes.reference("anvil", "block.minecraft.anvil"));
        assertEquals(
                "smithing",
                GrugRecipeTypes.reference("smithing", "block.minecraft.smithing_table"));
        assertEquals(
                "composting",
                GrugRecipeTypes.reference("composting", "gui.jei.category.compostable"));
        assertEquals("information", GrugRecipeTypes.reference("information", "jei.information"));
    }

    @Test
    void aCookingKindIsToldApartByItsTitle() {
        assertEquals("smelting", GrugRecipeTypes.reference("cooking", "gui.jei.category.smelting"));
        assertEquals("smoking", GrugRecipeTypes.reference("cooking", "gui.jei.category.smoking"));
        assertEquals("blasting", GrugRecipeTypes.reference("cooking", "gui.jei.category.blasting"));
        assertEquals("smelting", GrugRecipeTypes.reference("cooking", "gui.jei.category.other"));
    }

    @Test
    void anUnknownKindHasNoReferenceType() {
        assertEquals("", GrugRecipeTypes.reference("chiseling", "gui.jei.category.chiseling"));
    }

    @Test
    void onlyTheRegisteredHandlerTypesAreTransferable() {
        assertTrue(GrugRecipeTypes.isTransferable("crafting"));
        assertTrue(GrugRecipeTypes.isTransferable("smelting"));
        assertTrue(GrugRecipeTypes.isTransferable("smoking"));
        assertTrue(GrugRecipeTypes.isTransferable("blasting"));
        assertTrue(GrugRecipeTypes.isTransferable("fuel"));
        assertTrue(GrugRecipeTypes.isTransferable("brewing"));
        assertTrue(GrugRecipeTypes.isTransferable("anvil"));
        assertTrue(GrugRecipeTypes.isTransferable("smithing"));
        assertFalse(GrugRecipeTypes.isTransferable("stonecutting"));
        assertFalse(GrugRecipeTypes.isTransferable("campfire_cooking"));
        assertFalse(GrugRecipeTypes.isTransferable("composting"));
        assertFalse(GrugRecipeTypes.isTransferable("information"));
        assertFalse(GrugRecipeTypes.isTransferable(""));
    }
}
