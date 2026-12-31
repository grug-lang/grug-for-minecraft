package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GrugHarvestTest {
    private static GrugBlockData block(String tool, int level) {
        GrugBlockData block = new GrugBlockData("grug:ore");
        block.harvestTool = tool;
        block.harvestLevel = level;
        return block;
    }

    @Test
    void aBlockWithoutADeclarationDropsForAnyHand() {
        assertTrue(GrugHarvest.allows(block(null, 0), null, level -> false));
    }

    @Test
    void theClassAndThenTheLevelDecide() {
        assertFalse(GrugHarvest.allows(block("pickaxe", 0), null, level -> true));
        assertFalse(GrugHarvest.allows(block("pickaxe", 0), "axe", level -> true));
        assertTrue(GrugHarvest.allows(block("pickaxe", 0), "pickaxe", level -> false));
        assertFalse(GrugHarvest.allows(block("pickaxe", 3), "pickaxe", level -> level < 3));
        assertTrue(GrugHarvest.allows(block("pickaxe", 3), "pickaxe", level -> level == 3));
    }
}
