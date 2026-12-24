package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Fills a {@link GrugRecipeBook} from a loader's own recipe tables (#867).
 *
 * <p>Every loader reads the same three shapes: a crafting grid, a furnace's input and output, and a
 * burn time. The placement of a crafting recipe's ingredients in the reference's oversized grid is
 * {@link GrugCraftingGrid}'s, so a legacy loader writes only the reading of its game's tables and
 * this class writes the book once.
 */
public final class GrugRecipeBookBuilder {

    private final List<GrugRecipeBook.Category> categories = new ArrayList<>();
    private GrugRecipeBook.Category current;

    /**
     * Starts a category. Its recipes are the {@code crafting}, {@code cooking}, {@code smithing},
     * {@code anvilRepair}, {@code composting} and {@code fuelIfBurning} calls after this one, until
     * the next category.
     */
    public void category(String kind, String name) {
        current = new GrugRecipeBook.Category(kind, name);
        categories.add(current);
    }

    /** The book the calls above filled. */
    public GrugRecipeBook build() {
        return GrugRecipeBook.of(categories);
    }

    private static List<GrugRecipeBook.Slot> emptyGrid() {
        List<GrugRecipeBook.Slot> grid = new ArrayList<>();
        for (int cell = 0; cell < GrugCraftingGrid.INPUT_SLOTS; cell++) {
            grid.add(new GrugRecipeBook.Slot(new ArrayList<Object>(), 1));
        }
        return grid;
    }

    private static void place(List<GrugRecipeBook.Slot> grid, int cell, List<Object> alternatives) {
        if (cell >= grid.size()) {
            return;
        }
        grid.get(cell).items().addAll(alternatives);
    }

    private void addCrafting(
            Object result, int amount, List<GrugRecipeBook.Slot> grid, double shapeless) {
        List<GrugRecipeBook.Slot> slots = new ArrayList<>(grid);
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(result), amount));
        GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, GrugCraftingGrid.INPUT_SLOTS);
        made.put("shapeless", shapeless);
        current.recipes().add(made);
    }

    /**
     * A crafting recipe from the plain values a loader read. Skipped when the recipe is special,
     * has no result, or names no cell, which are the recipes the screen has nothing to draw for. A
     * recipe whose own width and height are absent is a shapeless one, and its square grid grows
     * with its cell count. Returns whether it added a recipe.
     */
    public boolean crafting(
            GrugRecipeStacks.Stack result,
            boolean special,
            int width,
            int height,
            List<List<GrugRecipeStacks.Stack>> cells) {
        if (special || missing(result) || cells.isEmpty()) {
            return false;
        }
        int wide = width;
        int high = height;
        double shapeless = 0.0;
        if (wide <= 0 || high <= 0) {
            wide = GrugCraftingGrid.shapelessSize(cells.size());
            high = wide;
            shapeless = 1.0;
        }
        List<GrugRecipeBook.Slot> grid = emptyGrid();
        for (int index = 0; index < cells.size(); index++) {
            place(
                    grid,
                    GrugCraftingGrid.index(index, wide, high),
                    GrugRecipeStacks.items(cells.get(index)));
        }
        addCrafting(result.item(), result.count(), grid, shapeless);
        return true;
    }

    /**
     * A single-input cooking recipe from the plain values a loader read: its first ingredient, its
     * result, and the numbers its category carries. Skipped when the result or the ingredient list
     * is empty. {@code experience} and {@code cookTime} are null for a category that has neither,
     * such as this version's stonecutter.
     */
    public boolean cooking(
            List<List<GrugRecipeStacks.Stack>> ingredients,
            GrugRecipeStacks.Stack result,
            Double experience,
            Integer cookTime) {
        if (missing(result) || ingredients.isEmpty() || ingredients.get(0).isEmpty()) {
            return false;
        }
        List<GrugRecipeBook.Slot> slots = new ArrayList<>();
        slots.add(GrugRecipeStacks.slot(ingredients.get(0)));
        slots.add(
                new GrugRecipeBook.Slot(Collections.singletonList(result.item()), result.count()));
        GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 1);
        if (experience != null) {
            made.put("experience", experience);
        }
        if (cookTime != null) {
            made.put("cooking_time", (double) cookTime);
        }
        current.recipes().add(made);
        return true;
    }

    /**
     * A smithing recipe from the plain values a loader read: the items each role accepts and the
     * result. A trim recipe has no result item until a base is chosen, so its output slot stays
     * empty, as the reference draws it.
     */
    public boolean smithing(
            List<List<GrugRecipeStacks.Stack>> roles, GrugRecipeStacks.Stack result) {
        List<GrugRecipeBook.Slot> slots = new ArrayList<>();
        for (List<GrugRecipeStacks.Stack> role : roles) {
            slots.add(GrugRecipeStacks.slot(role));
        }
        if (missing(result)) {
            slots.add(new GrugRecipeBook.Slot(new ArrayList<>(), 1));
        } else {
            slots.add(
                    new GrugRecipeBook.Slot(
                            Collections.singletonList(result.item()), result.count()));
        }
        current.recipes().add(new GrugRecipeBook.Entry(slots, roles.size()));
        return true;
    }

    /**
     * The anvil's repair recipe for one damageable item, skipped when the game accepts no material
     * for it.
     */
    public boolean anvilRepair(Object item, List<Object> materials) {
        if (materials.isEmpty()) {
            return false;
        }
        List<GrugRecipeBook.Slot> slots = new ArrayList<>();
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(item), 1));
        slots.add(new GrugRecipeBook.Slot(materials, 1));
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(item), 1));
        current.recipes().add(new GrugRecipeBook.Entry(slots, 2));
        return true;
    }

    /** A compostable item and the chance the composter takes it, as the reference lists them. */
    public void composting(Object item, double chance) {
        List<GrugRecipeBook.Slot> slots = new ArrayList<>();
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(item), 1));
        GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 1);
        made.put("chance", chance);
        current.recipes().add(made);
    }

    /**
     * One item the reference registers as a catalyst of the category being built, which the recipe
     * screen draws beside the recipe. The item comes from the loader's own list, so an older
     * version that names its items differently still hands the screen an item it can draw.
     */
    public void catalyst(Object item) {
        if (item == null) {
            return;
        }
        current.catalysts().add(item);
    }

    /**
     * A fuel from the plain values a loader read, skipped when the item is missing or does not
     * burn.
     */
    public boolean fuelIfBurning(Object item, int burnTime) {
        if (item == null || burnTime <= 0) {
            return false;
        }
        List<GrugRecipeBook.Slot> slots = new ArrayList<>();
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(item), 1));
        GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 1);
        made.put("burn_time", (double) burnTime);
        current.recipes().add(made);
        return true;
    }

    /** Whether a stack is one the screen has nothing to draw for. */
    private static boolean missing(GrugRecipeStacks.Stack result) {
        return result == null || result.empty() || result.item() == null;
    }
}
