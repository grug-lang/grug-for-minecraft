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
     * Starts a category. Its recipes are the {@code shaped}, {@code shapeless}, {@code cooking} and
     * {@code fuel} calls after this one, until the next category.
     */
    public void category(String kind, String name) {
        current = new GrugRecipeBook.Category(kind, name);
        categories.add(current);
    }

    /**
     * A shaped crafting recipe. {@code cells} holds the recipe's own cells in row-major order,
     * width times height of them, each a list of the items that cell accepts; the reference's
     * {@link GrugCraftingGrid#index} places each one in the screen's three by three grid.
     */
    public void shaped(Object result, int amount, int width, int height, List<List<Object>> cells) {
        List<GrugRecipeBook.Slot> grid = emptyGrid();
        for (int index = 0; index < cells.size(); index++) {
            place(grid, GrugCraftingGrid.index(index, width, height), cells.get(index));
        }
        addCrafting(result, amount, grid, 0.0);
    }

    /**
     * A shapeless crafting recipe, whose square grid grows with the number of ingredients as the
     * reference grows it.
     */
    public void shapeless(Object result, int amount, List<List<Object>> ingredients) {
        int size = GrugCraftingGrid.shapelessSize(ingredients.size());
        List<GrugRecipeBook.Slot> grid = emptyGrid();
        for (int index = 0; index < ingredients.size(); index++) {
            place(grid, GrugCraftingGrid.index(index, size, size), ingredients.get(index));
        }
        addCrafting(result, amount, grid, 1.0);
    }

    /** One furnace recipe: its input, its output and the ticks the furnace takes to cook it. */
    public void cooking(Object input, Object output, int amount, int cookTime) {
        List<GrugRecipeBook.Slot> slots = new ArrayList<>();
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(input), 1));
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(output), amount));
        GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 1);
        made.put("cooking_time", (double) cookTime);
        current.recipes().add(made);
    }

    /** One fuel: the item and the ticks it burns. */
    public void fuel(Object item, int burnTime) {
        List<GrugRecipeBook.Slot> slots = new ArrayList<>();
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(item), 1));
        GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 1);
        made.put("burn_time", (double) burnTime);
        current.recipes().add(made);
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
        if (cell < 0 || cell >= grid.size()) {
            return;
        }
        for (Object item : alternatives) {
            if (item == null) {
                continue;
            }
            if (!grid.get(cell).items().contains(item)) {
                grid.get(cell).items().add(item);
            }
        }
    }

    private void addCrafting(
            Object result, int amount, List<GrugRecipeBook.Slot> grid, double shapeless) {
        List<GrugRecipeBook.Slot> slots = new ArrayList<>(grid);
        slots.add(new GrugRecipeBook.Slot(Collections.singletonList(result), amount));
        GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, GrugCraftingGrid.INPUT_SLOTS);
        made.put("shapeless", shapeless);
        current.recipes().add(made);
    }
}
