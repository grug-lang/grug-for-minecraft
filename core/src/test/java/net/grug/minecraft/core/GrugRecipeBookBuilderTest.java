package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Measures the book a loader fills from its own recipe tables: the placement of a shaped and a
 * shapeless grid, the slots and numbers a furnace recipe and a fuel carry, and the order the
 * categories keep (#867).
 */
class GrugRecipeBookBuilderTest {

    private static final Object LOG = new Object();
    private static final Object STICK = new Object();
    private static final Object PLANKS = new Object();

    private static List<Object> one(Object item) {
        return Collections.singletonList(item);
    }

    private static List<Object> empty() {
        return Collections.emptyList();
    }

    @Test
    void aShapedGridKeepsTheReferenceLayoutAndTheResult() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.shaped(STICK, 4, 1, 2, Arrays.asList(one(PLANKS), one(PLANKS)));

        GrugRecipeBook book = builder.build();
        GrugRecipeBook.Entry recipe = book.categories().get(0).recipes().get(0);
        assertEquals(10, recipe.slots().size());
        assertEquals(PLANKS, recipe.slots().get(1).items().get(0));
        assertEquals(PLANKS, recipe.slots().get(4).items().get(0));
        assertEquals(STICK, recipe.slots().get(9).items().get(0));
        assertEquals(4, recipe.slots().get(9).amount());
        assertEquals(0.0, recipe.value("shapeless"));
        assertEquals(PLANKS, recipe.inputs().get(0));
        assertEquals(STICK, recipe.outputs().get(0));
    }

    @Test
    void aCellWithTwoAlternativesAcceptsBoth() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.shaped(STICK, 1, 1, 1, Collections.singletonList(Arrays.asList(LOG, PLANKS)));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(2, recipe.slots().get(4).items().size());
        assertTrue(recipe.inputs().contains(LOG));
        assertTrue(recipe.inputs().contains(PLANKS));
    }

    @Test
    void aShapelessGridGrowsWithItsCountAndSaysItIsShapeless() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.shapeless(STICK, 4, Arrays.asList(one(PLANKS), one(PLANKS)));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(PLANKS, recipe.slots().get(0).items().get(0));
        assertEquals(PLANKS, recipe.slots().get(1).items().get(0));
        assertEquals(0, recipe.slots().get(2).items().size());
        assertEquals(1.0, recipe.value("shapeless"));
    }

    @Test
    void aFurnaceRecipeHasAnInputAnOutputAndItsTime() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("cooking", "Smelting");
        builder.cooking(LOG, PLANKS, 1, 200);

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(2, recipe.slots().size());
        assertEquals(LOG, recipe.slots().get(0).items().get(0));
        assertEquals(PLANKS, recipe.slots().get(1).items().get(0));
        assertEquals(200.0, recipe.value("cooking_time"));
        assertEquals(0.0, recipe.value("experience"));
        assertEquals(LOG, recipe.inputs().get(0));
        assertEquals(PLANKS, recipe.outputs().get(0));
    }

    @Test
    void aFuelCarriesItsBurnTime() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("fuel", "Fuel");
        builder.fuel(LOG, 300);

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(1, recipe.slots().size());
        assertEquals(LOG, recipe.slots().get(0).items().get(0));
        assertEquals(300.0, recipe.value("burn_time"));
    }

    @Test
    void categoriesKeepTheOrderTheyWereStartedIn() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.category("cooking", "Smelting");
        builder.category("fuel", "Fuel");

        GrugRecipeBook book = builder.build();
        assertEquals(3, book.categories().size());
        assertEquals("crafting", book.categories().get(0).kind());
        assertEquals("cooking", book.categories().get(1).kind());
        assertEquals("fuel", book.categories().get(2).kind());
    }

    @Test
    void aMissingAlternativeIsSkippedAndARepeatedOneIsAddedOnce() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.shaped(STICK, 1, 1, 1, Collections.singletonList(Arrays.asList(null, LOG, LOG)));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(1, recipe.slots().get(4).items().size());
        assertEquals(LOG, recipe.slots().get(4).items().get(0));
    }

    @Test
    void aCellOutsideTheGridIsDroppedRatherThanBreakingTheRecipe() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.shaped(
                STICK,
                1,
                3,
                3,
                Arrays.asList(
                        empty(),
                        empty(),
                        empty(),
                        empty(),
                        empty(),
                        empty(),
                        empty(),
                        empty(),
                        empty(),
                        one(PLANKS)));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertTrue(recipe.inputs().isEmpty());
        assertEquals(10, recipe.slots().size());
    }
}
