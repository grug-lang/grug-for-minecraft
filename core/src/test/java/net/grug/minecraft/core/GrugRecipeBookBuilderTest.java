package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    private static GrugRecipeStacks.Stack stack(Object item, int count) {
        return new GrugRecipeStacks.Stack(item, count, false);
    }

    @Test
    void aCellWithTwoAlternativesAcceptsBoth() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.crafting(
                stack(STICK, 1),
                false,
                1,
                1,
                cells(Arrays.asList(stack(LOG, 1), stack(PLANKS, 1))));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(2, recipe.slots().get(4).items().size());
        assertTrue(recipe.inputs().contains(LOG));
        assertTrue(recipe.inputs().contains(PLANKS));
    }

    @Test
    void aMissingAlternativeIsSkippedAndARepeatedOneIsAddedOnce() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.crafting(
                stack(STICK, 1),
                false,
                1,
                1,
                cells(Arrays.asList(null, stack(LOG, 1), stack(LOG, 1))));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(1, recipe.slots().get(4).items().size());
        assertEquals(LOG, recipe.slots().get(4).items().get(0));
    }

    @Test
    void aCellOutsideTheGridIsDroppedRatherThanBreakingTheRecipe() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.crafting(
                stack(STICK, 1),
                false,
                3,
                3,
                cells(
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.singletonList(stack(PLANKS, 1))));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertTrue(recipe.inputs().isEmpty());
        assertEquals(10, recipe.slots().size());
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

    private static GrugRecipeStacks.Stack emptyStack() {
        return new GrugRecipeStacks.Stack(null, 0, true);
    }

    @SafeVarargs
    private static List<List<GrugRecipeStacks.Stack>> cells(List<GrugRecipeStacks.Stack>... each) {
        return Arrays.asList(each);
    }

    @Test
    void aCraftingRecipeFromPlainValuesKeepsTheGridAndTheResult() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.crafting(
                stack(STICK, 4),
                false,
                1,
                2,
                cells(
                        Collections.singletonList(stack(PLANKS, 1)),
                        Collections.singletonList(stack(PLANKS, 1))));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(10, recipe.slots().size());
        assertEquals(PLANKS, recipe.slots().get(1).items().get(0));
        assertEquals(PLANKS, recipe.slots().get(4).items().get(0));
        assertEquals(STICK, recipe.slots().get(9).items().get(0));
        assertEquals(4, recipe.slots().get(9).amount());
        assertEquals(0.0, recipe.value("shapeless"));
    }

    @Test
    void aCraftingRecipeWithoutAWidthIsShapelessAndGrowsWithItsCells() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.crafting(
                stack(STICK, 4),
                false,
                0,
                0,
                cells(
                        Collections.singletonList(stack(PLANKS, 1)),
                        Collections.singletonList(stack(PLANKS, 1))));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(1.0, recipe.value("shapeless"));
        assertEquals(PLANKS, recipe.slots().get(0).items().get(0));
    }

    @Test
    void aCraftingRecipeWithOnlyAWidthIsShapelessToo() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        builder.crafting(
                stack(STICK, 1), false, 2, 0, cells(Collections.singletonList(stack(PLANKS, 1))));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(1.0, recipe.value("shapeless"));
    }

    @Test
    void aSpecialRecipeIsNotAdded() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        assertFalse(
                builder.crafting(
                        stack(STICK, 1),
                        true,
                        1,
                        1,
                        cells(Collections.singletonList(stack(PLANKS, 1)))));
        assertTrue(builder.build().categories().get(0).recipes().isEmpty());
    }

    @Test
    void aCraftingRecipeWithNoResultOrNoCellsIsNotAdded() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("crafting", "Crafting");
        assertFalse(
                builder.crafting(
                        null, false, 1, 1, cells(Collections.singletonList(stack(PLANKS, 1)))));
        assertFalse(
                builder.crafting(
                        emptyStack(),
                        false,
                        1,
                        1,
                        cells(Collections.singletonList(stack(PLANKS, 1)))));
        assertFalse(
                builder.crafting(
                        stack(null, 1),
                        false,
                        1,
                        1,
                        cells(Collections.singletonList(stack(PLANKS, 1)))));
        assertFalse(builder.crafting(stack(STICK, 1), false, 1, 1, cells()));
        assertTrue(builder.build().categories().get(0).recipes().isEmpty());
    }

    @Test
    void aCookingRecipeFromPlainValuesCarriesWhatItHas() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("cooking", "Smelting");
        builder.cooking(
                cells(Collections.singletonList(stack(LOG, 1))), stack(PLANKS, 1), 0.5, 200);

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(2, recipe.slots().size());
        assertEquals(LOG, recipe.slots().get(0).items().get(0));
        assertEquals(PLANKS, recipe.slots().get(1).items().get(0));
        assertEquals(0.5, recipe.value("experience"));
        assertEquals(200.0, recipe.value("cooking_time"));
    }

    @Test
    void aCookingRecipeWithOnlyATimeCarriesOnlyIt() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("cooking", "Smelting");
        builder.cooking(
                cells(Collections.singletonList(stack(LOG, 1))), stack(PLANKS, 1), null, 200);

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(0.0, recipe.value("experience"));
        assertEquals(200.0, recipe.value("cooking_time"));
    }

    @Test
    void aCookingRecipeWithNoNumbersCarriesNoneAndOneWithNoIngredientOrResultIsNotAdded() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("cooking", "Stonecutting");
        assertTrue(
                builder.cooking(
                        cells(Collections.singletonList(stack(LOG, 1))),
                        stack(PLANKS, 1),
                        null,
                        null));
        assertFalse(builder.cooking(cells(), stack(PLANKS, 1), null, 200));
        assertFalse(
                builder.cooking(
                        cells(Collections.<GrugRecipeStacks.Stack>emptyList()),
                        stack(PLANKS, 1),
                        null,
                        200));
        assertFalse(
                builder.cooking(cells(Collections.singletonList(stack(LOG, 1))), null, null, 200));
        assertFalse(
                builder.cooking(
                        cells(Collections.singletonList(stack(LOG, 1))), emptyStack(), null, 200));
        assertFalse(
                builder.cooking(
                        cells(Collections.singletonList(stack(LOG, 1))),
                        stack(null, 1),
                        null,
                        200));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(0.0, recipe.value("cooking_time"));
        assertEquals(0.0, recipe.value("experience"));
    }

    @Test
    void aSmithingRecipeHasItsRolesAndResult() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("smithing", "Smithing");
        builder.smithing(
                Arrays.asList(
                        Collections.singletonList(stack(LOG, 1)),
                        Collections.singletonList(stack(PLANKS, 1)),
                        Collections.singletonList(emptyStack())),
                stack(STICK, 1));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(4, recipe.slots().size());
        assertEquals(LOG, recipe.slots().get(0).items().get(0));
        assertTrue(recipe.slots().get(2).items().isEmpty());
        assertEquals(STICK, recipe.slots().get(3).items().get(0));
    }

    @Test
    void aTrimRecipeHasAnEmptyOutput() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("smithing", "Smithing");
        builder.smithing(Collections.emptyList(), null);

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(1, recipe.slots().size());
        assertTrue(recipe.slots().get(0).items().isEmpty());
    }

    @Test
    void anAnvilRecipeListsTheItemAndItsMaterials() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("anvil", "Anvil");
        assertTrue(builder.anvilRepair(STICK, Arrays.asList(LOG, PLANKS)));

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(3, recipe.slots().size());
        assertEquals(STICK, recipe.slots().get(0).items().get(0));
        assertEquals(Arrays.asList(LOG, PLANKS), recipe.slots().get(1).items());
    }

    @Test
    void anAnvilRecipeWithNoMaterialIsNotAdded() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("anvil", "Anvil");
        assertFalse(builder.anvilRepair(STICK, Collections.emptyList()));
        assertTrue(builder.build().categories().get(0).recipes().isEmpty());
    }

    @Test
    void aCompostableCarriesItsChance() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("composting", "Composting");
        builder.composting(LOG, 0.3);

        GrugRecipeBook.Entry recipe = builder.build().categories().get(0).recipes().get(0);
        assertEquals(1, recipe.slots().size());
        assertEquals(LOG, recipe.slots().get(0).items().get(0));
        assertEquals(0.3, recipe.value("chance"));
    }

    @Test
    void aFuelIsSkippedWhenItHasNoItemOrDoesNotBurn() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("fuel", "Fuel");
        assertTrue(builder.fuelIfBurning(LOG, 300));
        assertFalse(builder.fuelIfBurning(null, 300));
        assertFalse(builder.fuelIfBurning(LOG, 0));

        GrugRecipeBook.Category fuel = builder.build().categories().get(0);
        assertEquals(1, fuel.recipes().size());
        assertEquals(300.0, fuel.recipes().get(0).value("burn_time"));
    }

    @Test
    void aCatalystIsKeptInOrderAndAMissingOneIsSkipped() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        builder.category("campfire", "Campfire");
        builder.catalyst(LOG);
        builder.catalyst(null);
        builder.catalyst(PLANKS);

        GrugRecipeBook.Category campfire = builder.build().categories().get(0);
        assertEquals(Arrays.asList(LOG, PLANKS), campfire.catalysts());
    }
}
