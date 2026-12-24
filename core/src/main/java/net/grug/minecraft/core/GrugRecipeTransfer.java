package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The reference's recipe transfer, once, over a small view of a menu (#867).
 *
 * <p>The reference matches a recipe's inputs against the open menu on the client, says whether the
 * transfer can happen, and the server moves the items with the same rules. Here {@link #plan} is
 * the client's half and {@link #apply} is the server's, so the button's state and the move cannot
 * disagree, and a unit test drives both through a {@link Slots} that is an array.
 *
 * <p>The rules are the reference's {@code BasicRecipeTransferHandler}, {@code
 * PlayerRecipeTransferHandler} and {@code BasicRecipeTransferHandlerServer}, including their order:
 * the server check comes first, then the player grid's size, then the room check before the missing
 * check, a crafting grid may itself be a source, a complete set is required, and the grid is
 * cleared and refilled only once every item has been found. The item each input slot asks for is
 * chosen once, on the client, and the server moves that item, which is what the reference's
 * transfer operations carry.
 */
public final class GrugRecipeTransfer {
    /** The transfer can happen; the reference draws its button enabled. */
    public static final int AVAILABLE = 0;

    /** An input is not in the inventory; the reference shows "Missing Items". */
    public static final int MISSING = 1;

    /** No grug server answers, so the move cannot be asked of the side that owns it. */
    public static final int NO_SERVER = 2;

    /** The recipe does not fit the player's 2 by 2 grid; the reference's own message. */
    public static final int TOO_LARGE = 3;

    /** The reference hides the button: no handler, or one that sees a broken menu. */
    public static final int INTERNAL = 4;

    /** The cells of the player's 2 by 2 grid within a 3 by 3 crafting layout. */
    private static final int[] PLAYER_GRID = {0, 1, 3, 4};

    @net.grug.minecraft.grug.GrugGenerated("utility class: never instantiated")
    private GrugRecipeTransfer() {}

    /**
     * The slots of a menu, as both the client's check and the server's move read and change them,
     * indexed by the menu's own slot number. A slot that holds no item answers null and a count of
     * 0, and the menu's own rules decide whether an item may be taken from it or put into it.
     */
    public interface Slots {
        int slotCount();

        /**
         * The item in the slot, or null when it holds none. Two slots holding the same item answer
         * values that are {@code equals}, which is how stacks are grouped and merged.
         */
        Object item(int slot);

        /**
         * Whether a slot's item, as {@link #item} answers it, is one a recipe's input accepts. The
         * ingredient is the item the recipe book keeps, which a loader whose slot values are not
         * that item compares here.
         */
        default boolean accepts(Object ingredient, Object item) {
            return same(ingredient, item);
        }

        int count(int slot);

        /** The most of {@code item} the slot holds, which a crafting slot's own rule bounds. */
        int maxStack(int slot, Object item);

        boolean mayPickup(int slot);

        boolean mayPlace(int slot, Object item);

        /**
         * Puts up to {@code count} of the item into the slot, bounded by {@code limit} and by the
         * slot's own stack size, answering how many went in. It only puts an item into an empty
         * slot or onto the same item, which is the reference's {@code safeInsert}.
         */
        int insert(int slot, Object item, int count, int limit);

        /** Takes up to {@code count} of the slot's item out, answering how many were taken. */
        int remove(int slot, int count);

        /** Puts a slot back to exactly what it held, which a failed set restores. */
        void set(int slot, Object item, int count);

        /** Drops what no inventory slot can hold, the way the reference drops a remainder. */
        void drop(Object item, int count);

        /** Tells the menu that its slots changed, so the game sends them again. */
        void changed();
    }

    /** Where a screen keeps a recipe's slots and the player's own inventory. */
    public static final class Info {
        public final int recipeStart;
        public final int recipeCount;
        public final int inventoryStart;
        public final int inventoryCount;
        public final boolean playerGrid;

        Info(
                int recipeStart,
                int recipeCount,
                int inventoryStart,
                int inventoryCount,
                boolean playerGrid) {
            this.recipeStart = recipeStart;
            this.recipeCount = recipeCount;
            this.inventoryStart = inventoryStart;
            this.inventoryCount = inventoryCount;
            this.playerGrid = playerGrid;
        }
    }

    private static final Info CRAFTING = new Info(1, 9, 10, 36, false);
    private static final Info PLAYER_CRAFTING = new Info(1, 4, 9, 36, true);
    private static final Info FURNACE = new Info(0, 1, 3, 36, false);
    private static final Info FURNACE_FUEL = new Info(1, 1, 3, 36, false);
    private static final Info BREWING = new Info(0, 4, 5, 36, false);
    private static final Info ANVIL = new Info(0, 2, 3, 36, false);
    // The reference starts the smithing table's inventory at slot 3, which is its result slot and
    // leaves the last hotbar slot out; the player's slots start at 4.
    private static final Info SMITHING = new Info(0, 3, 4, 36, false);

    /**
     * The reference's handler for a screen kind and recipe type, or null when it registers none.
     * The screen kinds are the port's, the ones {@link GrugClickAreas} names.
     */
    public static Info info(String screenKind, String referenceType) {
        if (GrugRecipeTypes.CRAFTING.equals(referenceType)) {
            if ("crafting".equals(screenKind)) {
                return CRAFTING;
            }
            if ("inventory".equals(screenKind)) {
                return PLAYER_CRAFTING;
            }
            return null;
        }
        if (GrugRecipeTypes.SMELTING.equals(referenceType)) {
            return "furnace".equals(screenKind) ? FURNACE : null;
        }
        if (GrugRecipeTypes.SMOKING.equals(referenceType)) {
            return "smoker".equals(screenKind) ? FURNACE : null;
        }
        if (GrugRecipeTypes.BLASTING.equals(referenceType)) {
            return "blast_furnace".equals(screenKind) ? FURNACE : null;
        }
        if (GrugRecipeTypes.FUEL.equals(referenceType)) {
            return isFurnace(screenKind) ? FURNACE_FUEL : null;
        }
        if (GrugRecipeTypes.BREWING.equals(referenceType)) {
            return "brewing_stand".equals(screenKind) ? BREWING : null;
        }
        if (GrugRecipeTypes.ANVIL.equals(referenceType)) {
            return "anvil".equals(screenKind) ? ANVIL : null;
        }
        if (GrugRecipeTypes.SMITHING.equals(referenceType)) {
            return "smithing".equals(screenKind) ? SMITHING : null;
        }
        return null;
    }

    private static boolean isFurnace(String screenKind) {
        return "furnace".equals(screenKind)
                || "smoker".equals(screenKind)
                || "blast_furnace".equals(screenKind);
    }

    /**
     * One item moved into one recipe slot: the menu slot the recipe's input fills, and the menu
     * slot the client found the item in. The pair is the reference's {@code TransferOperation}, and
     * it is what a joined client sends its server.
     */
    public static final class Op {
        public final int destination;
        public final int source;

        public Op(int destination, int source) {
            this.destination = destination;
            this.source = source;
        }
    }

    /**
     * The client's answer: the state, and for an available transfer the operations to carry out.
     * {@link #missing} holds the recipe's own input slot numbers that no item matched, in drawing
     * order, which the reference highlights while its button is hovered.
     */
    public static final class Plan {
        public final int state;
        public final List<Op> ops;
        public final List<Integer> missing;

        Plan(int state, List<Op> ops, List<Integer> missing) {
            this.state = state;
            this.ops = ops;
            this.missing = missing;
        }
    }

    private static Plan refused(int state) {
        return new Plan(state, new ArrayList<Op>(), new ArrayList<Integer>());
    }

    /**
     * The reference's transfer error for this recipe and menu, and the operations an available
     * transfer carries. {@code serverAvailable} is the reference's {@code isJeiOnServer}: false
     * when no side of the connection can carry out the move.
     */
    public static Plan plan(
            GrugRecipeBook.Entry recipe, Slots slots, Info info, boolean serverAvailable) {
        if (!serverAvailable) {
            return refused(NO_SERVER);
        }
        if (info == null || !fits(slots, info)) {
            return refused(INTERNAL);
        }
        List<GrugRecipeBook.Slot> inputs = inputs(recipe, info);
        if (inputs == null) {
            return refused(TOO_LARGE);
        }
        // The reference's InventoryState.hasRoom cannot refuse for the handlers it registers: a
        // grid holds no more filled slots than the layout has input slots, so the port does not
        // carry an error its own screens can never show.
        List<Available> available = new ArrayList<Available>();
        for (int index = 0; index < info.recipeCount; index++) {
            int slot = info.recipeStart + index;
            Object item = slots.item(slot);
            if (item == null) {
                continue;
            }
            if (!slots.mayPickup(slot)) {
                return refused(INTERNAL);
            }
            available.add(new Available(slot, item, slots.count(slot)));
        }
        for (int index = 0; index < info.inventoryCount; index++) {
            int slot = info.inventoryStart + index;
            Object item = slots.item(slot);
            if (item == null) {
                continue;
            }
            if (!slots.mayPickup(slot)) {
                return refused(INTERNAL);
            }
            available.add(new Available(slot, item, slots.count(slot)));
        }
        order(available);
        List<Op> ops = new ArrayList<Op>();
        List<Integer> missing = new ArrayList<Integer>();
        for (int index = 0; index < inputs.size(); index++) {
            GrugRecipeBook.Slot input = inputs.get(index);
            if (input.items().isEmpty()) {
                continue;
            }
            Available found = match(input.items(), available, slots);
            if (found == null) {
                missing.add(inputSlot(info, index));
                continue;
            }
            found.count--;
            ops.add(new Op(info.recipeStart + index, found.slot));
        }
        if (!missing.isEmpty()) {
            return new Plan(MISSING, new ArrayList<Op>(), missing);
        }
        return new Plan(AVAILABLE, ops, missing);
    }

    /** One slot's item and count as the client's check reads it, with a count it may shrink. */
    private static final class Available {
        final int slot;
        final Object item;
        int count;

        Available(int slot, Object item, int count) {
            this.slot = slot;
            this.item = item;
            this.count = count;
        }
    }

    /**
     * The reference's group order, computed once from the counts before anything is taken: an
     * item's whole count across the slots that hold it, largest first, then the smallest slot index
     * to break a tie, then the slots themselves by count and index.
     */
    private static void order(List<Available> available) {
        // A copy, because the sort rearranges the list while the comparator totals it.
        final List<Available> all = new ArrayList<Available>(available);
        available.sort(
                (left, right) -> {
                    int leftTotal = total(all, left.item);
                    int rightTotal = total(all, right.item);
                    if (leftTotal != rightTotal) {
                        return Integer.compare(rightTotal, leftTotal);
                    }
                    int leftMin = minSlot(all, left.item);
                    int rightMin = minSlot(all, right.item);
                    if (leftMin != rightMin) {
                        return Integer.compare(leftMin, rightMin);
                    }
                    if (left.count != right.count) {
                        return Integer.compare(left.count, right.count);
                    }
                    return Integer.compare(left.slot, right.slot);
                });
    }

    private static int total(List<Available> available, Object item) {
        int sum = 0;
        for (Available candidate : available) {
            if (same(candidate.item, item)) {
                sum += candidate.count;
            }
        }
        return sum;
    }

    private static int minSlot(List<Available> available, Object item) {
        int min = Integer.MAX_VALUE;
        for (Available candidate : available) {
            if (same(candidate.item, item) && candidate.slot < min) {
                min = candidate.slot;
            }
        }
        return min;
    }

    /** The first item an input slot accepts that still has one left, in the reference's order. */
    private static Available match(List<Object> accepted, List<Available> available, Slots slots) {
        for (Available candidate : available) {
            if (candidate.count > 0 && contains(accepted, candidate.item, slots)) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean contains(List<Object> items, Object item, Slots slots) {
        for (Object candidate : items) {
            if (slots.accepts(candidate, item)) {
                return true;
            }
        }
        return false;
    }

    private static boolean same(Object left, Object right) {
        return java.util.Objects.equals(left, right);
    }

    /**
     * The recipe's input slots, in the order the transfer fills them, or null when an input lies
     * outside the player's 2 by 2 grid. The player's grid takes only the four cells it holds, so
     * its inputs are the first, second, fourth and fifth cells of the 3 by 3 layout.
     */
    static List<GrugRecipeBook.Slot> inputs(GrugRecipeBook.Entry recipe, Info info) {
        List<GrugRecipeBook.Slot> slots = recipe.slots();
        if (!info.playerGrid) {
            List<GrugRecipeBook.Slot> inputs = new ArrayList<GrugRecipeBook.Slot>();
            for (int index = 0; index < info.recipeCount; index++) {
                inputs.add(slotAt(slots, index));
            }
            return inputs;
        }
        for (int index = 0; index < recipe.inputSlots(); index++) {
            if (!inPlayerGrid(index) && !slotAt(slots, index).items().isEmpty()) {
                return null;
            }
        }
        List<GrugRecipeBook.Slot> inputs = new ArrayList<GrugRecipeBook.Slot>();
        for (int cell : PLAYER_GRID) {
            inputs.add(slotAt(slots, cell));
        }
        return inputs;
    }

    private static boolean inPlayerGrid(int index) {
        for (int cell : PLAYER_GRID) {
            if (cell == index) {
                return true;
            }
        }
        return false;
    }

    /** A recipe slot, or an empty one when the recipe has no such slot. */
    private static GrugRecipeBook.Slot slotAt(List<GrugRecipeBook.Slot> slots, int index) {
        if (index < slots.size()) {
            return slots.get(index);
        }
        return new GrugRecipeBook.Slot(new ArrayList<Object>(), 1);
    }

    /** The recipe's own input slot number an input's position fills, for the missing highlight. */
    private static int inputSlot(Info info, int position) {
        if (info.playerGrid) {
            return PLAYER_GRID[position];
        }
        return position;
    }

    private static boolean fits(Slots slots, Info info) {
        return info.recipeStart >= 0
                && info.inventoryStart >= 0
                && info.recipeStart + info.recipeCount <= slots.slotCount()
                && info.inventoryStart + info.inventoryCount <= slots.slotCount();
    }

    /**
     * Moves the planned items into the menu and stows what it displaced, answering whether it moved
     * anything. {@code max} moves as many complete sets as fit, which is the reference's
     * shift-click; otherwise it moves one set. A transfer that finds nothing is refused whole,
     * leaving the menu as it was, which is the reference's complete-set rule.
     */
    public static boolean apply(List<Op> ops, Slots slots, Info info, boolean max) {
        if (ops == null || info == null || !fits(slots, info) || !valid(ops, slots, info)) {
            return false;
        }
        Map<Integer, Needed> needed = calculate(ops, slots, info);
        if (needed == null) {
            return false;
        }
        Map<Integer, Taken> taken = new LinkedHashMap<Integer, Taken>();
        if (!max) {
            Map<Integer, Taken> found = takeOneSet(needed, slots, info);
            if (found.isEmpty()) {
                return false;
            }
            taken.putAll(found);
        } else {
            while (!needed.isEmpty()) {
                Map<Integer, Taken> found = takeOneSet(needed, slots, info);
                if (found.isEmpty()) {
                    break;
                }
                merge(taken, found, slots, needed);
            }
        }
        if (taken.isEmpty()) {
            return false;
        }
        List<Cleared> cleared = clearGrid(slots, info);
        List<Cleared> remainder = place(taken, slots);
        for (Cleared item : cleared) {
            stow(item, slots, info);
        }
        for (Cleared item : remainder) {
            stow(item, slots, info);
        }
        slots.changed();
        return true;
    }

    /** The reference's validateSlots: the two ranges, and every filled slot's own rules. */
    private static boolean valid(List<Op> ops, Slots slots, Info info) {
        for (Op op : ops) {
            if (!inRecipe(op.destination, info)) {
                return false;
            }
            if (!inInventory(op.source, info) && !inRecipe(op.source, info)) {
                return false;
            }
        }
        for (int index = 0; index < info.recipeCount; index++) {
            int slot = info.recipeStart + index;
            if (slots.item(slot) != null && !slots.mayPickup(slot)) {
                return false;
            }
        }
        for (int index = 0; index < info.inventoryCount; index++) {
            int slot = info.inventoryStart + index;
            if (slots.item(slot) != null && !slots.mayPickup(slot)) {
                return false;
            }
        }
        return true;
    }

    private static boolean inRecipe(int slot, Info info) {
        return slot >= info.recipeStart && slot < info.recipeStart + info.recipeCount;
    }

    private static boolean inInventory(int slot, Info info) {
        return slot >= info.inventoryStart && slot < info.inventoryStart + info.inventoryCount;
    }

    /** One destination, the item it needs, and the slot the client saw that item in. */
    private static final class Needed {
        final int source;
        final Object item;

        Needed(int source, Object item) {
            this.source = source;
            this.item = item;
        }
    }

    /**
     * The reference's calculateRequiredStacks: every operation's source must still hold an item the
     * player may take, and the destination needs one of it. A stale operation refuses the whole
     * transfer.
     */
    private static Map<Integer, Needed> calculate(List<Op> ops, Slots slots, Info info) {
        Map<Integer, Needed> needed = new LinkedHashMap<Integer, Needed>();
        for (Op op : ops) {
            if (!slots.mayPickup(op.source)) {
                return null;
            }
            Object item = slots.item(op.source);
            if (item == null || slots.count(op.source) <= 0) {
                return null;
            }
            needed.put(op.destination, new Needed(op.source, item));
        }
        return needed;
    }

    /** One item that was taken: its item and its count. */
    private static final class Taken {
        final Object item;
        int count;

        Taken(Object item, int count) {
            this.item = item;
            this.count = count;
        }
    }

    /** A slot as it was before a set took from it, put back when the set cannot complete. */
    private static final class Original {
        final Object item;
        final int count;

        Original(Object item, int count) {
            this.item = item;
            this.count = count;
        }
    }

    /**
     * The reference's removeOneSetOfItemsFromInventory: one item for each destination, from the
     * recipe's own slots first, then the client's hint, then the inventory. When a destination
     * finds nothing, every removal this set made is put back and the set is empty. A complete set
     * is always required, which every reference registration asks for.
     */
    private static Map<Integer, Taken> takeOneSet(
            Map<Integer, Needed> needed, Slots slots, Info info) {
        Map<Integer, Original> originals = new LinkedHashMap<Integer, Original>();
        Map<Integer, Taken> found = new LinkedHashMap<Integer, Taken>();
        for (Map.Entry<Integer, Needed> entry : needed.entrySet()) {
            int destination = entry.getKey();
            Needed need = entry.getValue();
            int source = source(need, slots, info);
            if (source < 0) {
                restore(originals, slots);
                return new LinkedHashMap<Integer, Taken>();
            }
            if (!originals.containsKey(source)) {
                originals.put(source, new Original(slots.item(source), slots.count(source)));
            }
            slots.remove(source, 1);
            found.put(destination, new Taken(need.item, 1));
        }
        return found;
    }

    private static void restore(Map<Integer, Original> originals, Slots slots) {
        for (Map.Entry<Integer, Original> entry : originals.entrySet()) {
            Original original = entry.getValue();
            slots.set(entry.getKey(), original.item, original.count);
        }
    }

    private static int source(Needed need, Slots slots, Info info) {
        for (int index = 0; index < info.recipeCount; index++) {
            int slot = info.recipeStart + index;
            if (holds(slot, need.item, slots)) {
                return slot;
            }
        }
        if (holds(need.source, need.item, slots)) {
            return need.source;
        }
        for (int index = 0; index < info.inventoryCount; index++) {
            int slot = info.inventoryStart + index;
            if (holds(slot, need.item, slots)) {
                return slot;
            }
        }
        return -1;
    }

    private static boolean holds(int slot, Object item, Slots slots) {
        return same(slots.item(slot), item) && slots.count(slot) > 0;
    }

    /**
     * The reference's merge: a destination that now holds a full stack is dropped from what the
     * next set asks for, so a shift-click stops at the destination's own limit.
     */
    private static void merge(
            Map<Integer, Taken> taken,
            Map<Integer, Taken> found,
            Slots slots,
            Map<Integer, Needed> needed) {
        for (Map.Entry<Integer, Taken> entry : found.entrySet()) {
            int destination = entry.getKey();
            Taken added = entry.getValue();
            Taken existing = taken.get(destination);
            if (existing == null) {
                existing = new Taken(added.item, 0);
                taken.put(destination, existing);
            }
            existing.count += added.count;
            if (existing.count == slots.maxStack(destination, existing.item)) {
                needed.remove(destination);
            }
        }
    }

    private static final class Cleared {
        final Object item;
        final int count;

        Cleared(Object item, int count) {
            this.item = item;
            this.count = count;
        }
    }

    /**
     * The reference's clearCraftingGrid: every item in the recipe range is taken out. The reference
     * also asks whether the player may take from each slot, which its validateSlots has already
     * proved for every filled slot, so nothing is lost by reading the item alone.
     */
    private static List<Cleared> clearGrid(Slots slots, Info info) {
        List<Cleared> cleared = new ArrayList<Cleared>();
        for (int index = 0; index < info.recipeCount; index++) {
            int slot = info.recipeStart + index;
            Object item = slots.item(slot);
            if (item != null) {
                int count = slots.remove(slot, Integer.MAX_VALUE);
                if (count > 0) {
                    cleared.add(new Cleared(item, count));
                }
            }
        }
        return cleared;
    }

    /**
     * The reference's putItemsIntoCraftingGrid: each destination takes as many of its item as the
     * smallest destination stack allows, and what does not fit is stowed afterwards.
     */
    private static List<Cleared> place(Map<Integer, Taken> taken, Slots slots) {
        int limit = Integer.MAX_VALUE;
        for (Map.Entry<Integer, Taken> entry : taken.entrySet()) {
            int destination = entry.getKey();
            Taken item = entry.getValue();
            if (slots.mayPlace(destination, item.item)) {
                limit = Math.min(limit, slots.maxStack(destination, item.item));
            }
        }
        List<Cleared> remainder = new ArrayList<Cleared>();
        for (Map.Entry<Integer, Taken> entry : taken.entrySet()) {
            int destination = entry.getKey();
            Taken item = entry.getValue();
            if (slots.item(destination) == null && slots.mayPlace(destination, item.item)) {
                int inserted = slots.insert(destination, item.item, item.count, limit);
                if (inserted < item.count) {
                    remainder.add(new Cleared(item.item, item.count - inserted));
                }
            } else {
                remainder.add(new Cleared(item.item, item.count));
            }
        }
        return remainder;
    }

    /**
     * The reference's stowItems: onto a slot of the same item first, then into an empty slot, and
     * what the whole inventory refuses is dropped. The menu's inventory slots are the player's
     * whole inventory, so the reference's last try at the player's inventory finds nothing more.
     */
    private static void stow(Cleared item, Slots slots, Info info) {
        int remaining = item.count;
        for (int index = 0; index < info.inventoryCount && remaining > 0; index++) {
            int slot = info.inventoryStart + index;
            if (same(slots.item(slot), item.item)) {
                remaining -= slots.insert(slot, item.item, remaining, Integer.MAX_VALUE);
            }
        }
        for (int index = 0; index < info.inventoryCount && remaining > 0; index++) {
            int slot = info.inventoryStart + index;
            if (slots.item(slot) == null) {
                remaining -= slots.insert(slot, item.item, remaining, Integer.MAX_VALUE);
            }
        }
        if (remaining > 0) {
            slots.drop(item.item, remaining);
        }
    }
}
