package net.minecraft.block;

import net.minecraft.block.material.Material;

import java.util.Random;

public class BookshelfBlock extends Block {
    public BookshelfBlock(int id, int sprite) {
        super(id, sprite, Material.WOOD);
    }

    @Override
    public int getSprite(int face) {
        return face <= 1 ? 4 : this.sprite;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 0;
    }
}
