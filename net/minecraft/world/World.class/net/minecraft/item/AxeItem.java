package net.minecraft.item;

import net.minecraft.block.Block;

public class AxeItem extends ToolItem {
    private static Block[] EFFECTIVE_BLOCKS =
            new Block[] {Block.PLANKS, Block.BOOKSHELF, Block.LOG, Block.CHEST};

    public AxeItem(int id, int tier) {
        super(id, 3, tier, EFFECTIVE_BLOCKS);
    }
}
