package net.minecraft.block;

import java.util.Random;

public class ObsidianBlock extends StoneBlock {
    public ObsidianBlock(int i, int j) {
        super(i, j);
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 1;
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.OBSIDIAN.id;
    }
}
