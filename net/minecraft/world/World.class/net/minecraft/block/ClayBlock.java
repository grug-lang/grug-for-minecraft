package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.item.Item;

import java.util.Random;

public class ClayBlock extends Block {
    public ClayBlock(int id, int sprite) {
        super(id, sprite, Material.CLAY);
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Item.CLAY.id;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 4;
    }
}
