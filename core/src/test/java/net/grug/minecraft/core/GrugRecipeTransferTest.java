package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Pins the reference's recipe transfer, its errors and its order, against a menu held in arrays:
 * {@code BasicRecipeTransferHandler}, {@code PlayerRecipeTransferHandler} and {@code
 * BasicRecipeTransferHandlerServer} (#867).
 */
class GrugRecipeTransferTest {

    private static final String A = "A";
    private static final String B = "B";
    private static final String C = "C";

    /** A menu whose slots are plain arrays, with an item's stack size set per slot. */
    private static class Fake implements GrugRecipeTransfer.Slots {
        final Object[] items;
        final int[] counts;
        final int[] maxStacks;
        final boolean[] locked;
        final List<Object[]> dropped = new ArrayList<Object[]>();
        boolean changed;

        Fake(int slots) {
            items = new Object[slots];
            counts = new int[slots];
            maxStacks = new int[slots];
            locked = new boolean[slots];
            Arrays.fill(maxStacks, 64);
        }

        Fake put(int slot, Object item, int count) {
            items[slot] = item;
            counts[slot] = count;
            return this;
        }

        Fake max(int slot, int max) {
            maxStacks[slot] = max;
            return this;
        }

        Fake lock(int slot) {
            locked[slot] = true;
            return this;
        }

        @Override
        public int slotCount() {
            return items.length;
        }

        @Override
        public Object item(int slot) {
            return items[slot];
        }

        @Override
        public int count(int slot) {
            return counts[slot];
        }

        @Override
        public int maxStack(int slot, Object item) {
            return maxStacks[slot];
        }

        @Override
        public boolean mayPickup(int slot) {
            return !locked[slot];
        }

        @Override
        public boolean mayPlace(int slot, Object item) {
            return !locked[slot];
        }

        @Override
        public int insert(int slot, Object item, int count, int limit) {
            if (items[slot] != null && !items[slot].equals(item)) {
                return 0;
            }
            int room = Math.min(limit, maxStacks[slot]) - counts[slot];
            int inserted = Math.max(0, Math.min(count, room));
            items[slot] = item;
            counts[slot] += inserted;
            return inserted;
        }

        @Override
        public int remove(int slot, int count) {
            int taken = Math.min(count, counts[slot]);
            counts[slot] -= taken;
            if (taken > 0 && counts[slot] == 0) {
                items[slot] = null;
            }
            return taken;
        }

        @Override
        public void set(int slot, Object item, int count) {
            items[slot] = item;
            counts[slot] = count;
        }

        @Override
        public void drop(Object item, int count) {
            dropped.add(new Object[] {item, count});
        }

        @Override
        public void changed() {
            changed = true;
        }
    }

    private static GrugRecipeBook.Slot empty() {
        return new GrugRecipeBook.Slot(new ArrayList<Object>(), 1);
    }

    private static GrugRecipeBook.Slot accepts(Object... items) {
        return new GrugRecipeBook.Slot(new ArrayList<Object>(Arrays.asList(items)), 1);
    }

    /** A crafting recipe with the named ingredient per 3 by 3 cell, and a result. */
    private static GrugRecipeBook.Entry crafting(GrugRecipeBook.Slot... cells) {
        List<GrugRecipeBook.Slot> slots = new ArrayList<GrugRecipeBook.Slot>(Arrays.asList(cells));
        while (slots.size() < 9) {
            slots.add(empty());
        }
        slots.add(accepts("result"));
        return new GrugRecipeBook.Entry(slots, 9);
    }

    private static GrugRecipeBook.Entry furnace(Object... accepted) {
        List<GrugRecipeBook.Slot> slots = new ArrayList<GrugRecipeBook.Slot>();
        slots.add(accepts(accepted));
        slots.add(accepts("result"));
        return new GrugRecipeBook.Entry(slots, 1);
    }

    private static List<Integer> list(int... values) {
        List<Integer> list = new ArrayList<Integer>();
        for (int value : values) {
            list.add(value);
        }
        return list;
    }

    @Test
    void theHandlersUseTheReferenceSlotRanges() {
        GrugRecipeTransfer.Info crafting = GrugRecipeTransfer.info("crafting", "crafting");
        assertEquals(1, crafting.recipeStart);
        assertEquals(9, crafting.recipeCount);
        assertEquals(10, crafting.inventoryStart);
        assertEquals(36, crafting.inventoryCount);
        assertFalse(crafting.playerGrid);

        GrugRecipeTransfer.Info inventory = GrugRecipeTransfer.info("inventory", "crafting");
        assertEquals(1, inventory.recipeStart);
        assertEquals(4, inventory.recipeCount);
        assertEquals(9, inventory.inventoryStart);
        assertTrue(inventory.playerGrid);

        GrugRecipeTransfer.Info fueling = GrugRecipeTransfer.info("furnace", "fuel");
        assertEquals(1, fueling.recipeStart);
        assertEquals(1, fueling.recipeCount);
        assertEquals(3, fueling.inventoryStart);

        assertEquals(1, GrugRecipeTransfer.info("smoker", "fuel").recipeStart);
        assertEquals(1, GrugRecipeTransfer.info("blast_furnace", "fuel").recipeStart);
        assertEquals(0, GrugRecipeTransfer.info("brewing_stand", "brewing").recipeStart);
        assertEquals(4, GrugRecipeTransfer.info("brewing_stand", "brewing").recipeCount);
        assertEquals(2, GrugRecipeTransfer.info("anvil", "anvil").recipeCount);
        assertEquals(3, GrugRecipeTransfer.info("smithing", "smithing").recipeCount);
        // Past the result slot 3, so the inventory's last hotbar slot, 39, is inside it.
        assertEquals(4, GrugRecipeTransfer.info("smithing", "smithing").inventoryStart);
        assertEquals(36, GrugRecipeTransfer.info("smithing", "smithing").inventoryCount);
    }

    @Test
    void theSlotsDecideWhetherAnIngredientIsTheirItem() {
        // A loader's slot values are not the recipe book's items, so only the slots can say which
        // ingredient a held one is.
        Fake menu =
                new Fake(46) {
                    @Override
                    public boolean accepts(Object ingredient, Object item) {
                        return ("held " + ingredient).equals(item);
                    }
                };
        menu.put(10, "held " + A, 1);

        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        crafting(accepts(A)),
                        menu,
                        GrugRecipeTransfer.info("crafting", "crafting"),
                        true);

        assertEquals(GrugRecipeTransfer.AVAILABLE, plan.state);
    }

    @Test
    void groupingManyStacksSortsAgainstTheStacksAsTheyWere() {
        // A sort whose comparator reads the list being sorted breaks its contract, which some
        // of these inventories make the sort notice by throwing.
        for (int seed = 0; seed < 200; seed++) {
            Random random = new Random(seed);
            Fake menu = new Fake(46);
            for (int slot = 10; slot < 42; slot++) {
                String item = new String[] {A, B, "other"}[random.nextInt(3)];
                menu.put(slot, item, 1 + random.nextInt(64));
            }

            GrugRecipeTransfer.Plan plan =
                    GrugRecipeTransfer.plan(
                            crafting(accepts(A)),
                            menu,
                            GrugRecipeTransfer.info("crafting", "crafting"),
                            true);

            assertEquals(GrugRecipeTransfer.AVAILABLE, plan.state);
        }
    }

    @Test
    void aHandlerOnlyAnswersItsOwnScreens() {
        assertNull(GrugRecipeTransfer.info("furnace", "smoking"));
        assertNull(GrugRecipeTransfer.info("furnace", "blasting"));
        assertNull(GrugRecipeTransfer.info("inventory", "fuel"));
        assertNull(GrugRecipeTransfer.info("inventory", "brewing"));
        assertNull(GrugRecipeTransfer.info("inventory", "anvil"));
        assertNull(GrugRecipeTransfer.info("inventory", "smithing"));
        assertEquals(0, GrugRecipeTransfer.info("smoker", "smoking").recipeStart);
        assertEquals(0, GrugRecipeTransfer.info("blast_furnace", "blasting").recipeStart);
    }

    @Test
    void aScreenWithNoRegisteredHandlerHasNoInfo() {
        assertNull(GrugRecipeTransfer.info("crafting", "smelting"));
        assertNull(GrugRecipeTransfer.info("inventory", "anvil"));
        assertNull(GrugRecipeTransfer.info("chest", "crafting"));
    }

    @Test
    void aCraftingPlanFindsEachInputInTheInventory() {
        Fake slots = new Fake(46).put(10, A, 2).put(11, B, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A), empty(), empty(), empty(), accepts(B));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), true);
        assertEquals(GrugRecipeTransfer.AVAILABLE, plan.state);
        assertEquals(2, plan.ops.size());
        assertEquals(1, plan.ops.get(0).destination);
        assertEquals(10, plan.ops.get(0).source);
        assertEquals(5, plan.ops.get(1).destination);
        assertEquals(11, plan.ops.get(1).source);
        assertTrue(plan.missing.isEmpty());
    }

    @Test
    void anEmptyCellAsksForNothing() {
        Fake slots = new Fake(46).put(10, A, 1);
        GrugRecipeBook.Entry recipe = crafting(empty(), accepts(A));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), true);
        assertEquals(GrugRecipeTransfer.AVAILABLE, plan.state);
        assertEquals(1, plan.ops.size());
        assertEquals(2, plan.ops.get(0).destination);
    }

    @Test
    void aMissingInputIsReportedByItsLayoutCell() {
        Fake slots = new Fake(46).put(10, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A), empty(), empty(), empty(), accepts(B));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), true);
        assertEquals(GrugRecipeTransfer.MISSING, plan.state);
        assertTrue(plan.ops.isEmpty());
        assertEquals(list(4), plan.missing);
    }

    @Test
    void noServerRefusesTheTransferBeforeAnythingElse() {
        Fake slots = new Fake(46);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), false);
        assertEquals(GrugRecipeTransfer.NO_SERVER, plan.state);
    }

    @Test
    void anInputTakenFromTheGridComesFromTheGridBeforeTheInventory() {
        Fake slots = new Fake(46).put(1, A, 1).put(10, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), true);
        assertEquals(GrugRecipeTransfer.AVAILABLE, plan.state);
        assertEquals(1, plan.ops.get(0).source);
        assertTrue(
                GrugRecipeTransfer.apply(
                        plan.ops, slots, GrugRecipeTransfer.info("crafting", "crafting"), false));
        assertEquals(A, slots.items[1]);
        assertEquals(1, slots.counts[1]);
    }

    @Test
    void theLargerItemGroupWinsWhenAnInputAcceptsBoth() {
        Fake slots = new Fake(46).put(10, A, 1).put(11, B, 3);
        GrugRecipeBook.Entry recipe = crafting(accepts(A, B));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), true);
        assertEquals(11, plan.ops.get(0).source);
    }

    @Test
    void aTieGoesToTheSmallerSlotIndex() {
        Fake slots = new Fake(46).put(10, A, 2).put(11, B, 2);
        GrugRecipeBook.Entry recipe = crafting(accepts(A, B));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), true);
        assertEquals(10, plan.ops.get(0).source);
    }

    @Test
    void aPlayerGridRecipeFillsTheFourGridSlots() {
        Fake slots = new Fake(45).put(9, A, 1).put(10, B, 1).put(11, C, 1);
        GrugRecipeBook.Entry recipe =
                crafting(accepts(A), accepts(B), empty(), empty(), accepts(C));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("inventory", "crafting"), true);
        assertEquals(GrugRecipeTransfer.AVAILABLE, plan.state);
        assertEquals(3, plan.ops.size());
        assertEquals(1, plan.ops.get(0).destination);
        assertEquals(2, plan.ops.get(1).destination);
        assertEquals(4, plan.ops.get(2).destination);
    }

    @Test
    void anInputOutsideThePlayerGridIsTooLarge() {
        Fake slots = new Fake(45).put(9, A, 1);
        GrugRecipeBook.Entry recipe = crafting(empty(), empty(), accepts(A));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("inventory", "crafting"), true);
        assertEquals(GrugRecipeTransfer.TOO_LARGE, plan.state);
    }

    @Test
    void oneSetMovesAndStowsWhatTheGridHeld() {
        Fake slots = new Fake(46).put(1, C, 2).put(10, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertTrue(GrugRecipeTransfer.apply(plan.ops, slots, info, false));
        assertEquals(A, slots.items[1]);
        assertEquals(1, slots.counts[1]);
        assertEquals(C, slots.items[10]);
        assertEquals(2, slots.counts[10]);
        assertTrue(slots.changed);
    }

    @Test
    void shiftStopsAtTheDestinationStackSize() {
        Fake slots = new Fake(39).put(3, A, 40).max(0, 16);
        GrugRecipeBook.Entry recipe = furnace(A);
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("furnace", "smelting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertTrue(GrugRecipeTransfer.apply(plan.ops, slots, info, true));
        assertEquals(A, slots.items[0]);
        assertEquals(16, slots.counts[0]);
        assertEquals(A, slots.items[3]);
        assertEquals(24, slots.counts[3]);
    }

    @Test
    void anIncompleteSetIsPutBack() {
        Fake slots = new Fake(46).put(10, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A), accepts(A));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        List<GrugRecipeTransfer.Op> ops = new ArrayList<GrugRecipeTransfer.Op>();
        ops.add(new GrugRecipeTransfer.Op(1, 10));
        ops.add(new GrugRecipeTransfer.Op(2, 10));
        assertFalse(GrugRecipeTransfer.apply(ops, slots, info, false));
        assertEquals(A, slots.items[10]);
        assertEquals(1, slots.counts[10]);
        assertNull(slots.items[1]);
        assertFalse(slots.changed);
    }

    @Test
    void whatTheInventoryRefusesIsDropped() {
        Fake slots = new Fake(46);
        for (int slot = 10; slot < 46; slot++) {
            slots.put(slot, "X", 64);
        }
        slots.put(1, C, 2).put(10, A, 4);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertTrue(GrugRecipeTransfer.apply(plan.ops, slots, info, false));
        assertEquals(1, slots.dropped.size());
        assertEquals(C, slots.dropped.get(0)[0]);
        assertEquals(2, slots.dropped.get(0)[1]);
    }

    @Test
    void aRecipeWithNoInputMovesNothing() {
        Fake slots = new Fake(46);
        GrugRecipeBook.Entry recipe = crafting();
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertEquals(GrugRecipeTransfer.AVAILABLE, plan.state);
        assertTrue(plan.ops.isEmpty());
        assertFalse(GrugRecipeTransfer.apply(plan.ops, slots, info, false));
    }

    @Test
    void anUnknownReferenceTypeHasNoHandler() {
        assertNull(GrugRecipeTransfer.info("crafting", "composting"));
        assertNull(GrugRecipeTransfer.info("crafting", "information"));
    }

    @Test
    void aMenuTheHandlerCannotFitIsInternal() {
        Fake slots = new Fake(46);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        assertEquals(
                GrugRecipeTransfer.INTERNAL,
                GrugRecipeTransfer.plan(recipe, slots, null, true).state);
        GrugRecipeTransfer.Info shortMenu = new GrugRecipeTransfer.Info(0, 1, 10, 36, false);
        assertEquals(
                GrugRecipeTransfer.INTERNAL,
                GrugRecipeTransfer.plan(recipe, new Fake(10), shortMenu, true).state);
    }

    @Test
    void aLockedFilledGridSlotIsInternal() {
        Fake slots = new Fake(46).put(1, A, 1).lock(1);
        GrugRecipeBook.Entry recipe = crafting(empty());
        assertEquals(
                GrugRecipeTransfer.INTERNAL,
                GrugRecipeTransfer.plan(
                                recipe,
                                slots,
                                GrugRecipeTransfer.info("crafting", "crafting"),
                                true)
                        .state);
    }

    @Test
    void aLockedFilledInventorySlotIsInternal() {
        Fake slots = new Fake(46).put(10, A, 1).lock(10);
        GrugRecipeBook.Entry recipe = crafting(empty());
        assertEquals(
                GrugRecipeTransfer.INTERNAL,
                GrugRecipeTransfer.plan(
                                recipe,
                                slots,
                                GrugRecipeTransfer.info("crafting", "crafting"),
                                true)
                        .state);
    }

    @Test
    void aSplitStackIsTakenFromTheSmallerStackFirst() {
        Fake slots = new Fake(46).put(10, A, 2).put(11, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), true);
        assertEquals(11, plan.ops.get(0).source);
    }

    @Test
    void aRecipeShorterThanItsLayoutHasEmptyInputCells() {
        GrugRecipeBook.Entry recipe =
                new GrugRecipeBook.Entry(Arrays.asList(accepts(A), accepts("result")), 1);
        List<GrugRecipeBook.Slot> inputs =
                GrugRecipeTransfer.inputs(recipe, GrugRecipeTransfer.info("crafting", "crafting"));
        assertEquals(9, inputs.size());
        assertEquals(listOf(A), inputs.get(0).items());
        assertTrue(inputs.get(8).items().isEmpty());
    }

    @Test
    void aMissingPlayerGridInputReportsItsLayoutCell() {
        Fake slots = new Fake(45);
        GrugRecipeBook.Entry recipe = crafting(empty(), empty(), empty(), empty(), accepts(A));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("inventory", "crafting"), true);
        assertEquals(GrugRecipeTransfer.MISSING, plan.state);
        assertEquals(list(4), plan.missing);
    }

    @Test
    void applyRefusesAMenuOrOperationThatDoesNotFit() {
        Fake slots = new Fake(46);
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        assertFalse(GrugRecipeTransfer.apply(null, slots, info, false));
        assertFalse(
                GrugRecipeTransfer.apply(
                        new ArrayList<GrugRecipeTransfer.Op>(), new Fake(2), info, false));
        List<GrugRecipeTransfer.Op> outsideRecipe = new ArrayList<GrugRecipeTransfer.Op>();
        outsideRecipe.add(new GrugRecipeTransfer.Op(99, 10));
        assertFalse(GrugRecipeTransfer.apply(outsideRecipe, slots, info, false));
        List<GrugRecipeTransfer.Op> outsideInventory = new ArrayList<GrugRecipeTransfer.Op>();
        outsideInventory.add(new GrugRecipeTransfer.Op(1, 99));
        assertFalse(GrugRecipeTransfer.apply(outsideInventory, slots, info, false));
    }

    @Test
    void applyRefusesALockedSlot() {
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        List<GrugRecipeTransfer.Op> ops = new ArrayList<GrugRecipeTransfer.Op>();
        ops.add(new GrugRecipeTransfer.Op(1, 10));
        assertFalse(
                GrugRecipeTransfer.apply(
                        ops, new Fake(46).put(1, A, 1).put(10, A, 1).lock(1), info, false));
        assertFalse(
                GrugRecipeTransfer.apply(
                        ops, new Fake(46).put(1, A, 1).put(10, A, 1).lock(10), info, false));
    }

    @Test
    void applyRefusesASourceThatIsEmptyOrLocked() {
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        List<GrugRecipeTransfer.Op> ops = new ArrayList<GrugRecipeTransfer.Op>();
        ops.add(new GrugRecipeTransfer.Op(1, 10));
        assertFalse(GrugRecipeTransfer.apply(ops, new Fake(46).lock(10), info, false));
        assertFalse(GrugRecipeTransfer.apply(ops, new Fake(46), info, false));
    }

    @Test
    void theFirstFailedSetLeavesNothingToMove() {
        Fake slots = new Fake(46).put(10, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A), accepts(A));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        List<GrugRecipeTransfer.Op> ops = new ArrayList<GrugRecipeTransfer.Op>();
        ops.add(new GrugRecipeTransfer.Op(1, 10));
        ops.add(new GrugRecipeTransfer.Op(2, 10));
        assertFalse(GrugRecipeTransfer.apply(ops, slots, info, true));
        assertEquals(A, slots.items[10]);
        assertEquals(1, slots.counts[10]);
        assertFalse(slots.changed);
    }

    @Test
    void aRemainderOverTheSharedLimitIsStowed() {
        Fake slots = new Fake(46).put(10, A, 64).put(11, B, 16);
        slots.max(1, 64).max(2, 16).max(10, 64).max(11, 16);
        GrugRecipeBook.Entry recipe = crafting(accepts(A), accepts(B));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertTrue(GrugRecipeTransfer.apply(plan.ops, slots, info, true));
        assertEquals(16, slots.counts[1]);
        assertEquals(16, slots.counts[2]);
        assertEquals(A, slots.items[10]);
        assertEquals(48, slots.counts[10]);
    }

    @Test
    void aDestinationThatRefusesItemsIsStowed() {
        Fake slots = new Fake(46).put(10, A, 1);
        slots.lock(1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertTrue(GrugRecipeTransfer.apply(plan.ops, slots, info, false));
        assertNull(slots.items[1]);
        assertEquals(A, slots.items[10]);
    }

    @Test
    void aClearedItemMergesOntoItsOwnStack() {
        Fake slots = new Fake(46).put(1, C, 2).put(10, A, 1).put(12, C, 5);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertTrue(GrugRecipeTransfer.apply(plan.ops, slots, info, false));
        assertEquals(C, slots.items[12]);
        assertEquals(7, slots.counts[12]);
    }

    @Test
    void aSecondSetFallsThroughToTheInventory() {
        Fake slots = new Fake(46).put(10, A, 1).put(11, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertTrue(GrugRecipeTransfer.apply(plan.ops, slots, info, true));
        assertEquals(A, slots.items[1]);
        assertEquals(2, slots.counts[1]);
    }

    @Test
    void aMenuWithANegativeOrOverflowingRangeIsInternal() {
        Fake slots = new Fake(46);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        assertInternal(recipe, slots, new GrugRecipeTransfer.Info(-1, 1, 10, 36, false));
        assertInternal(recipe, slots, new GrugRecipeTransfer.Info(0, 1, -1, 36, false));
        assertInternal(recipe, slots, new GrugRecipeTransfer.Info(0, 47, 10, 36, false));
        assertInternal(recipe, slots, new GrugRecipeTransfer.Info(0, 1, 11, 36, false));
    }

    private static void assertInternal(
            GrugRecipeBook.Entry recipe, Fake slots, GrugRecipeTransfer.Info info) {
        assertEquals(
                GrugRecipeTransfer.INTERNAL,
                GrugRecipeTransfer.plan(recipe, slots, info, true).state);
    }

    @Test
    void applyRefusesANullInfoAndAnOperationOutsideTheRanges() {
        Fake slots = new Fake(46).put(10, A, 1);
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        List<GrugRecipeTransfer.Op> ops = new ArrayList<GrugRecipeTransfer.Op>();
        ops.add(new GrugRecipeTransfer.Op(1, 10));
        assertFalse(GrugRecipeTransfer.apply(ops, slots, null, false));
        List<GrugRecipeTransfer.Op> belowRecipe = new ArrayList<GrugRecipeTransfer.Op>();
        belowRecipe.add(new GrugRecipeTransfer.Op(0, 10));
        assertFalse(GrugRecipeTransfer.apply(belowRecipe, slots, info, false));
        List<GrugRecipeTransfer.Op> belowInventory = new ArrayList<GrugRecipeTransfer.Op>();
        belowInventory.add(new GrugRecipeTransfer.Op(1, 0));
        assertFalse(GrugRecipeTransfer.apply(belowInventory, slots, info, false));
    }

    @Test
    void aSourceWithNoCountIsRefused() {
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        List<GrugRecipeTransfer.Op> ops = new ArrayList<GrugRecipeTransfer.Op>();
        ops.add(new GrugRecipeTransfer.Op(1, 10));
        assertFalse(GrugRecipeTransfer.apply(ops, new Fake(46).put(10, A, 0), info, false));
    }

    @Test
    void twoDestinationsMayTakeFromOneStack() {
        Fake slots = new Fake(46).put(10, A, 2);
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        List<GrugRecipeTransfer.Op> ops = new ArrayList<GrugRecipeTransfer.Op>();
        ops.add(new GrugRecipeTransfer.Op(1, 10));
        ops.add(new GrugRecipeTransfer.Op(2, 10));
        assertTrue(GrugRecipeTransfer.apply(ops, slots, info, false));
        assertEquals(A, slots.items[1]);
        assertEquals(A, slots.items[2]);
        assertNull(slots.items[10]);
    }

    @Test
    void anEmptyCountInTheGridIsNotCleared() {
        Fake slots = new Fake(46).put(1, A, 0).put(10, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Info info = GrugRecipeTransfer.info("crafting", "crafting");
        GrugRecipeTransfer.Plan plan = GrugRecipeTransfer.plan(recipe, slots, info, true);
        assertTrue(GrugRecipeTransfer.apply(plan.ops, slots, info, false));
        assertEquals(A, slots.items[1]);
        assertEquals(0, slots.counts[1]);
        assertEquals(A, slots.items[10]);
    }

    @Test
    void aTieBreaksOnTheSlotIndex() {
        Fake slots = new Fake(46).put(10, A, 1).put(11, A, 1);
        GrugRecipeBook.Entry recipe = crafting(accepts(A));
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(
                        recipe, slots, GrugRecipeTransfer.info("crafting", "crafting"), true);
        assertEquals(10, plan.ops.get(0).source);
    }

    private static List<Object> listOf(Object... values) {
        return new ArrayList<Object>(Arrays.asList(values));
    }
}
