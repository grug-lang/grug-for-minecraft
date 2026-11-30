package net.minecraft.item;

import net.minecraft.block.Block;

public class ShovelItem extends ToolItem {
    private static Block[] EFFECTIVE_BLOCKS =
            new Block[] {
                Block.GRASS,
                Block.DIRT,
                Block.SAND,
                Block.GRAVEL,
                Block.SNOW_LAYER,
                Block.SNOW,
                Block.CLAY
            };

    public ShovelItem(int id, int tier) {
        super(id, 1, tier, EFFECTIVE_BLOCKS);
    }

    @Override
    public boolean canMineBlock(Block block) {
        return block == Block.SNOW_LAYER ? true : block == Block.SNOW;
    }
}
