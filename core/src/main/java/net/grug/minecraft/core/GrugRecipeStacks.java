package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A loader's read of a game stack, reduced to the plain values the recipe book keeps, and the slots
 * those values become (#867).
 *
 * <p>A loader reads its own game's stack type, whose class a unit test cannot build, so it reduces
 * each one to a {@link Stack} as it reads it. Every decision about an empty stack, a repeated item,
 * the count an icon shows and an id that names no item then lives here, where a unit test makes
 * every arm.
 */
public final class GrugRecipeStacks {

    private GrugRecipeStacks() {}

    /** One game stack: the item, the count its icon shows, and whether the stack is empty. */
    public static final class Stack {
        private final Object item;
        private final int count;
        private final boolean empty;

        public Stack(Object item, int count, boolean empty) {
            this.item = item;
            this.count = count;
            this.empty = empty;
        }

        public Object item() {
            return item;
        }

        public int count() {
            return count;
        }

        public boolean empty() {
            return empty;
        }
    }

    /**
     * The items one cell accepts from an ingredient's matching stacks: an empty stack skipped, and
     * each item once however many stacks carry it, in the order the game lists them.
     */
    public static List<Object> items(List<Stack> stacks) {
        List<Object> items = new ArrayList<>();
        for (Stack stack : stacks) {
            if (stack == null || stack.empty() || stack.item() == null) {
                continue;
            }
            if (!items.contains(stack.item())) {
                items.add(stack.item());
            }
        }
        return items;
    }

    /**
     * One slot from an ingredient's matching stacks: {@link #items} and the count the last stack
     * that carries an item shows, which is what the icon draws.
     */
    public static GrugRecipeBook.Slot slot(List<Stack> stacks) {
        List<Object> items = items(stacks);
        int amount = 1;
        for (Stack stack : stacks) {
            if (stack != null && !stack.empty() && stack.item() != null) {
                amount = stack.count();
            }
        }
        return new GrugRecipeBook.Slot(items, amount);
    }

    /** One cell holding a single game stack, or no stack when the loader read none. */
    public static List<Stack> cell(Stack stack) {
        List<Stack> cell = new ArrayList<>();
        if (stack != null) {
            cell.add(stack);
        }
        return cell;
    }

    /**
     * The stack an id names in a loader's id-indexed array, or null when the id names no item. An
     * id outside the array and a hole both name none.
     */
    public static Stack itemAt(Object[] items, int id) {
        if (id < 0 || id >= items.length) {
            return null;
        }
        Object item = items[id];
        return item == null ? null : new Stack(item, 1, false);
    }

    /** The one ingredient an id names, as the list a cooking recipe's input slot is built from. */
    public static List<List<Stack>> ingredient(Object[] items, int id) {
        List<List<Stack>> ingredients = new ArrayList<>();
        Stack stack = itemAt(items, id);
        if (stack != null) {
            ingredients.add(Collections.singletonList(stack));
        }
        return ingredients;
    }
}
