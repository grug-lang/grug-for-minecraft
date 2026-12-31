package net.grug.minecraft.grug;

/** The grid {@code Server.craft_result} is asked about, and the answer it gives. */
public final class GrugCraftingContext {

    /** The stacks of the nine cells, row by row, with null for an empty one. */
    final Object[] cells;

    /** The stack {@code set_result} gave, or null while there is none. */
    Object result;

    GrugCraftingContext(Object[] cells) {
        this.cells = cells;
    }
}
