package net.grug.minecraft.core;

/**
 * Where the reference's {@code CraftingGridHelper} puts a crafting recipe's ingredients in the
 * recipe screen's three by three grid, shared by every loader's recipe index (#867).
 *
 * <p>A shaped recipe names its own width and height. A shapeless one does not, and the reference
 * grows a square grid from the number of ingredients: one cell for one ingredient, two by two for
 * two to four, and three by three for more. The placement is the reference's, so a one cell recipe
 * sits in the middle of the grid, a one row recipe runs along the middle row, and a two by two sits
 * in its top left corner, which is what the reference's own screens draw.
 */
public final class GrugCraftingGrid {

    /** The port's three by three grid, whose output slot follows the nine input cells. */
    public static final int INPUT_SLOTS = 9;

    private GrugCraftingGrid() {}

    /**
     * The reference's {@code getShapelessSize}: the width a shapeless recipe's square grid takes.
     */
    public static int shapelessSize(int total) {
        if (total > 4) {
            return 3;
        }
        return total > 1 ? 2 : 1;
    }

    /**
     * The reference's {@code getCraftingIndex}: the cell of the oversized three by three grid that
     * the {@code index}-th ingredient of a recipe that wide and high fills.
     */
    public static int index(int index, int width, int height) {
        if (width == 1) {
            if (height == 3) {
                return index * 3 + 1;
            }
            if (height == 2) {
                return index * 3 + 1;
            }
            return 4;
        }
        if (height == 1) {
            return index + 3;
        }
        if (width == 2) {
            int placed = index;
            if (index > 1) {
                placed = index + 1;
                if (index > 3) {
                    placed++;
                }
            }
            return placed;
        }
        if (height == 2) {
            return index + 3;
        }
        return index;
    }
}
