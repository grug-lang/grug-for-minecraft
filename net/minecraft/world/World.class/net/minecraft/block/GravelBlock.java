package net.minecraft.block;

import net.minecraft.item.Item;

import java.util.Random;

public class GravelBlock extends FallingBlock {
    public GravelBlock(int i, int j) {
        super(i, j);
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return random.nextInt(10) == 0 ? Item.FLINT.id : this.id;
    }
}
