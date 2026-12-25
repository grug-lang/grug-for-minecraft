package net.grug.minecraft.grug;

import java.util.function.IntPredicate;

/**
 * Whether a held tool may take a block that declared set_harvest_tool (#2439), for the loaders
 * whose game has no tool classes of its own.
 */
public final class GrugHarvest {
    @GrugGenerated("utility class: never instantiated")
    private GrugHarvest() {}

    /**
     * Whether the block drops for a player holding a tool of {@code heldClass}, or nothing that is
     * a tool when it is null. {@code reaches} answers whether that tool's tier reaches a harvest
     * level above 0, and is asked only for the right class.
     */
    public static boolean allows(GrugBlockData block, String heldClass, IntPredicate reaches) {
        if (block.harvestTool == null) return true;
        return block.harvestTool.equals(heldClass)
                && (block.harvestLevel <= 0 || reaches.test(block.harvestLevel));
    }
}
