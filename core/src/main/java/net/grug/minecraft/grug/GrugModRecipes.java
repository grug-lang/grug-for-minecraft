package net.grug.minecraft.grug;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * The recipe index the recipe screen reads: the running version's categories, which the adapter
 * answers, followed by the categories mods add (#2439). A mod's category lives here alone, so every
 * loader lists it, including one whose own recipe list is empty.
 *
 * <p>A mod's declarations hold for as long as the game's process, and declaring a category's name
 * again answers the category it has.
 */
final class GrugModRecipes {
    /** The layouts a mod category can have, each with its slot count, the output last. */
    private static final List<String> KINDS =
            Arrays.asList("crafting", "stonecutting", "anvil", "information");

    private static final int[] SLOTS = {10, 2, 3, 1};

    private static final class Slot {
        Object item;
        int amount;
    }

    private static final class Recipe {
        final Slot[] slots;
        String text = "";

        Recipe(int count) {
            slots = new Slot[count];
            for (int i = 0; i < count; i++) slots[i] = new Slot();
        }

        /** Whether an input, or the output when not {@code uses}, is the item. */
        boolean holds(Object item, boolean uses) {
            int from = uses ? 0 : slots.length - 1;
            int to = uses ? slots.length - 1 : slots.length;
            for (int i = from; i < to; i++) {
                // Alpha has a block and its item as two objects, and a slot holds the item while
                // a looked up vanilla block is the block, so both are compared as the canonical
                // one.
                if (slots[i].item != null
                        && Objects.equals(
                                adapter().canonicalItem(slots[i].item),
                                adapter().canonicalItem(item))) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class Category {
        final int kind;
        final String name;
        final List<Recipe> recipes = new ArrayList<>();

        Category(int kind, String name) {
            this.kind = kind;
            this.name = name;
        }
    }

    private static final List<Category> CATEGORIES = new ArrayList<>();

    @GrugGenerated("utility class: never instantiated")
    private GrugModRecipes() {}

    /** Forgets every mod category, for a unit test. */
    static void clear() {
        CATEGORIES.clear();
    }

    private static ModLoaderAdapter adapter() {
        return GrugCore.getAdapter();
    }

    /** The number of the adapter's categories, which the mod categories are numbered after. */
    private static int base() {
        return Math.max(adapter().recipeCategoryCount(), 0);
    }

    static int categoryCount() {
        return base() + CATEGORIES.size();
    }

    private static boolean isModCategory(int category) {
        return category >= base();
    }

    private static Category mod(int category) {
        return CATEGORIES.get(category - base());
    }

    private static Recipe mod(int category, int recipe) {
        return mod(category).recipes.get(recipe);
    }

    static String kind(int category) {
        return isModCategory(category)
                ? KINDS.get(mod(category).kind)
                : adapter().recipeCategoryKind(category);
    }

    /** A mod category is no reference recipe type, so it names none. */
    static String reference(int category) {
        return isModCategory(category) ? "" : adapter().recipeCategoryReference(category);
    }

    /** A mod category lists no catalyst. */
    static int catalystCount(int category) {
        return isModCategory(category) ? 0 : adapter().recipeCatalystCount(category);
    }

    static String name(int category) {
        return isModCategory(category)
                ? mod(category).name
                : adapter().recipeCategoryName(category);
    }

    static int count(int category) {
        return isModCategory(category)
                ? mod(category).recipes.size()
                : adapter().recipeCount(category);
    }

    static int countFor(int category, Object item, boolean uses) {
        if (!isModCategory(category)) return adapter().recipeCountFor(category, item, uses);
        int count = 0;
        for (Recipe recipe : mod(category).recipes) {
            if (recipe.holds(item, uses)) count++;
        }
        return count;
    }

    /** The index of the position-th recipe holding the item; the caller has checked the count. */
    static int indexFor(int category, Object item, int position, boolean uses) {
        if (!isModCategory(category)) {
            return adapter().recipeIndexFor(category, item, position, uses);
        }
        List<Recipe> recipes = mod(category).recipes;
        int seen = 0;
        int i = 0;
        while (!recipes.get(i).holds(item, uses) || seen++ < position) i++;
        return i;
    }

    static int slotCount(int category, int recipe) {
        return isModCategory(category)
                ? mod(category, recipe).slots.length
                : adapter().recipeSlotCount(category, recipe);
    }

    static int slotItemCount(int category, int recipe, int slot) {
        if (!isModCategory(category)) {
            return adapter().recipeSlotItemCount(category, recipe, slot);
        }
        return mod(category, recipe).slots[slot].item == null ? 0 : 1;
    }

    static Object slotItem(int category, int recipe, int slot, int alternative) {
        return isModCategory(category)
                ? mod(category, recipe).slots[slot].item
                : adapter().recipeSlotItem(category, recipe, slot, alternative);
    }

    static int slotAmount(int category, int recipe, int slot) {
        return isModCategory(category)
                ? mod(category, recipe).slots[slot].amount
                : adapter().recipeSlotAmount(category, recipe, slot);
    }

    static double value(int category, int recipe, String name) {
        // A mod's recipe declares no experience, time or chance.
        return isModCategory(category) ? 0.0 : adapter().recipeValue(category, recipe, name);
    }

    static String text(int category, int recipe) {
        return isModCategory(category) ? mod(category, recipe).text : "";
    }

    /** How many recipes each category holds, which {@link #truncate} goes back to. */
    static int[] sizes() {
        int[] sizes = new int[CATEGORIES.size()];
        for (int i = 0; i < sizes.length; i++) sizes[i] = CATEGORIES.get(i).recipes.size();
        return sizes;
    }

    /** Forgets the categories and recipes added since {@code sizes} was taken. */
    static void truncate(int[] sizes) {
        CATEGORIES.subList(sizes.length, CATEGORIES.size()).clear();
        for (int i = 0; i < sizes.length; i++) {
            List<Recipe> recipes = CATEGORIES.get(i).recipes;
            recipes.subList(sizes[i], recipes.size()).clear();
        }
    }

    /** Adds a category, or answers the one of this name; -1 when the kind is none of the four. */
    static int addCategory(String kind, String name) {
        int layout = KINDS.indexOf(kind);
        if (layout < 0) return -1;
        for (int i = 0; i < CATEGORIES.size(); i++) {
            if (CATEGORIES.get(i).name.equals(name)) return base() + i;
        }
        CATEGORIES.add(new Category(layout, name));
        return base() + CATEGORIES.size() - 1;
    }

    /** Why a mod cannot write to this category, or null when a mod added it. */
    static String writeProblem(double category) {
        String problem = HostFunctions.indexIntoProblem(category, categoryCount(), "category");
        if (problem != null || isModCategory((int) category)) return problem;
        return "Category " + (int) category + " is the game's own, which a mod does not write to.";
    }

    static int addRecipe(int category) {
        Category added = mod(category);
        added.recipes.add(new Recipe(SLOTS[added.kind]));
        return added.recipes.size() - 1;
    }

    static void setSlot(int category, int recipe, int slot, Object item, int amount) {
        Slot written = mod(category, recipe).slots[slot];
        written.item = item;
        written.amount = amount;
    }

    static void setText(int category, int recipe, String text) {
        mod(category, recipe).text = text;
    }
}
