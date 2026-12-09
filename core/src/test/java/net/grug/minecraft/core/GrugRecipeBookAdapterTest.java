package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Drives the recipe book's host methods from a book a test builds, so the shared bounds and focus
 * lookup of every loader's recipe index are measured once (#867).
 */
class GrugRecipeBookAdapterTest {

    private static final Object STICK = new Object();
    private static final Object LOG = new Object();
    private static final Object PLANKS = new Object();

    private static GrugRecipeBook book() {
        List<GrugRecipeBook.Category> categories = new ArrayList<>();

        GrugRecipeBook.Category crafting = new GrugRecipeBook.Category("crafting", "Crafting");
        List<GrugRecipeBook.Slot> grid = new ArrayList<>();
        for (int cell = 0; cell < 9; cell++) {
            grid.add(new GrugRecipeBook.Slot(new ArrayList<>(), 1));
        }
        grid.get(3).items().add(LOG);
        grid.get(4).items().add(LOG);
        grid.add(new GrugRecipeBook.Slot(Collections.singletonList(STICK), 4));
        GrugRecipeBook.Entry sticks = new GrugRecipeBook.Entry(grid, 9);
        sticks.put("shapeless", 0.0);
        crafting.recipes().add(sticks);

        List<GrugRecipeBook.Slot> shapelessSlots = new ArrayList<>();
        shapelessSlots.add(new GrugRecipeBook.Slot(Arrays.asList(PLANKS, LOG), 1));
        shapelessSlots.add(new GrugRecipeBook.Slot(Collections.singletonList(STICK), 1));
        GrugRecipeBook.Entry shapeless = new GrugRecipeBook.Entry(shapelessSlots, 1);
        shapeless.put("shapeless", 1.0);
        crafting.recipes().add(shapeless);

        categories.add(crafting);

        GrugRecipeBook.Category fuel = new GrugRecipeBook.Category("fuel", "Fuel");
        List<GrugRecipeBook.Slot> fuelSlot = new ArrayList<>();
        fuelSlot.add(new GrugRecipeBook.Slot(Collections.singletonList(LOG), 1));
        GrugRecipeBook.Entry logFuel = new GrugRecipeBook.Entry(fuelSlot, 1);
        logFuel.put("burn_time", 1600.0);
        fuel.recipes().add(logFuel);
        categories.add(fuel);

        return GrugRecipeBook.of(categories);
    }

    private static GrugRecipeBookAdapter adapter(GrugRecipeBook book) {
        return new GrugRecipeBookAdapter() {
            @Override
            protected GrugRecipeBook recipeBook() {
                return book;
            }
        };
    }

    @Test
    void categoriesKeepTheirOrderKindAndTitle() {
        GrugRecipeBookAdapter adapter = adapter(book());
        assertEquals(2, adapter.recipeCategoryCount());
        assertEquals("crafting", adapter.recipeCategoryKind(0));
        assertEquals("Crafting", adapter.recipeCategoryName(0));
        assertEquals("fuel", adapter.recipeCategoryKind(1));
        assertEquals("Fuel", adapter.recipeCategoryName(1));
    }

    @Test
    void recipesAreCountedByCategory() {
        GrugRecipeBookAdapter adapter = adapter(book());
        assertEquals(2, adapter.recipeCount(0));
        assertEquals(1, adapter.recipeCount(1));
    }

    @Test
    void aFocusCountsARecipeOnceHoweverManySlotsHoldTheItem() {
        GrugRecipeBookAdapter adapter = adapter(book());
        assertEquals(2, adapter.recipeCountFor(0, LOG, true));
        assertEquals(2, adapter.recipeCountFor(0, STICK, false));
        assertEquals(0, adapter.recipeCountFor(0, STICK, true));
        assertEquals(1, adapter.recipeCountFor(1, LOG, true));
    }

    @Test
    void aFocusAnswersTheRecipeInTheCategorysOwnOrder() {
        GrugRecipeBookAdapter adapter = adapter(book());
        assertEquals(0, adapter.recipeIndexFor(0, STICK, 0, false));
        assertEquals(1, adapter.recipeIndexFor(0, STICK, 1, false));
        assertEquals(0, adapter.recipeIndexFor(0, LOG, 0, true));
        assertEquals(1, adapter.recipeIndexFor(0, LOG, 1, true));
        assertEquals(1, adapter.recipeIndexFor(0, PLANKS, 0, true));
        assertEquals(-1, adapter.recipeIndexFor(0, PLANKS, 1, true));
    }

    @Test
    void aSlotAnswersItsAlternativeItemsAndItsAmount() {
        GrugRecipeBookAdapter adapter = adapter(book());
        assertEquals(10, adapter.recipeSlotCount(0, 0));
        assertEquals(0, adapter.recipeSlotItemCount(0, 0, 0));
        assertEquals(1, adapter.recipeSlotItemCount(0, 0, 4));
        assertEquals(LOG, adapter.recipeSlotItem(0, 0, 4, 0));
        assertEquals(LOG, adapter.recipeSlotItem(0, 0, 3, 0));
        assertEquals(2, adapter.recipeSlotItemCount(0, 1, 0));
        assertEquals(PLANKS, adapter.recipeSlotItem(0, 1, 0, 0));
        assertEquals(LOG, adapter.recipeSlotItem(0, 1, 0, 1));
        assertEquals(1, adapter.recipeSlotAmount(0, 1, 0));
        assertEquals(4, adapter.recipeSlotAmount(0, 0, 9));
    }

    @Test
    void aNumberTheRecipeHasIsAnsweredAndAnotherIsZero() {
        GrugRecipeBookAdapter adapter = adapter(book());
        assertEquals(0.0, adapter.recipeValue(0, 0, "shapeless"));
        assertEquals(1.0, adapter.recipeValue(0, 1, "shapeless"));
        assertEquals(1600.0, adapter.recipeValue(1, 0, "burn_time"));
        assertEquals(0.0, adapter.recipeValue(1, 0, "chance"));
    }

    @Test
    void aCategoryAnswersItsReferenceTypeAndItsCatalysts() {
        GrugRecipeBook book = book();
        book.categories().get(0).catalysts().add(LOG);
        GrugRecipeBookAdapter adapter = adapter(book);
        assertEquals("crafting", adapter.recipeCategoryReference(0));
        assertEquals("fuel", adapter.recipeCategoryReference(1));
        assertEquals(1, adapter.recipeCatalystCount(0));
        assertEquals(LOG, adapter.recipeCatalystItem(0, 0));
        assertEquals(0, adapter.recipeCatalystCount(1));
    }

    @Test
    void anEmptyBookHasNoCategory() {
        GrugRecipeBookAdapter adapter = adapter(GrugRecipeBook.of(Collections.emptyList()));
        assertEquals(0, adapter.recipeCategoryCount());
    }
}
