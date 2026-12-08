package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Measures the plain values a loader reduces its game stacks to: the items a cell accepts, the
 * count an icon shows, the stack an id names and the one ingredient a cooking recipe reads (#867).
 */
class GrugRecipeStacksTest {

    private static final Object LOG = new Object();
    private static final Object PLANKS = new Object();

    private static GrugRecipeStacks.Stack stack(Object item, int count, boolean empty) {
        return new GrugRecipeStacks.Stack(item, count, empty);
    }

    @Test
    void anEmptyStackAndARepeatedItemAreSkippedAndTheOrderIsKept() {
        List<Object> items =
                GrugRecipeStacks.items(
                        Arrays.asList(
                                stack(LOG, 1, false),
                                stack(PLANKS, 1, false),
                                stack(PLANKS, 1, false),
                                stack(LOG, 1, true)));

        assertEquals(Arrays.asList(LOG, PLANKS), items);
    }

    @Test
    void aStackWithNoItemIsSkipped() {
        assertTrue(
                GrugRecipeStacks.items(Collections.singletonList(stack(null, 1, false))).isEmpty());
    }

    @Test
    void aNullStackIsSkippedEverywhere() {
        assertEquals(
                Collections.singletonList(LOG),
                GrugRecipeStacks.items(Arrays.asList(null, stack(LOG, 1, false))));
        assertEquals(5, GrugRecipeStacks.slot(Arrays.asList(null, stack(LOG, 5, false))).amount());
    }

    @Test
    void aSlotTakesTheCountOfTheLastStackThatCarriesAnItem() {
        GrugRecipeBook.Slot slot =
                GrugRecipeStacks.slot(
                        Arrays.asList(
                                stack(LOG, 2, false),
                                stack(PLANKS, 5, false),
                                stack(null, 9, false),
                                stack(LOG, 7, true)));

        assertEquals(Arrays.asList(LOG, PLANKS), slot.items());
        assertEquals(5, slot.amount());
    }

    @Test
    void aSlotOfEmptyStacksShowsOne() {
        GrugRecipeBook.Slot slot =
                GrugRecipeStacks.slot(Collections.singletonList(stack(null, 4, true)));

        assertTrue(slot.items().isEmpty());
        assertEquals(1, slot.amount());
    }

    @Test
    void aCellHoldsItsOneStack() {
        List<GrugRecipeStacks.Stack> cell = GrugRecipeStacks.cell(stack(LOG, 1, false));

        assertEquals(1, cell.size());
        assertEquals(LOG, cell.get(0).item());
    }

    @Test
    void aCellWithNoStackHoldsNothing() {
        assertTrue(GrugRecipeStacks.cell(null).isEmpty());
    }

    @Test
    void anIdOutsideTheArrayOrAholeNamesNoStack() {
        Object[] items = new Object[] {null, LOG};

        assertNull(GrugRecipeStacks.itemAt(items, -1));
        assertNull(GrugRecipeStacks.itemAt(items, 2));
        assertNull(GrugRecipeStacks.itemAt(items, 0));
        assertEquals(LOG, GrugRecipeStacks.itemAt(items, 1).item());
    }

    @Test
    void anIngredientIsTheOneStackItsIdNames() {
        Object[] items = new Object[] {null, LOG};

        assertEquals(1, GrugRecipeStacks.ingredient(items, 1).size());
        assertEquals(LOG, GrugRecipeStacks.ingredient(items, 1).get(0).get(0).item());
        assertTrue(GrugRecipeStacks.ingredient(items, 0).isEmpty());
        assertTrue(GrugRecipeStacks.ingredient(items, -1).isEmpty());
    }

    @Test
    void theStackAccessorsAnswerWhatTheLoaderRead() {
        GrugRecipeStacks.Stack stack = stack(PLANKS, 3, false);

        assertEquals(PLANKS, stack.item());
        assertEquals(3, stack.count());
        assertEquals(false, stack.empty());
    }
}
