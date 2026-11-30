package net.minecraft.block;

import net.minecraft.block.material.Material;

import java.util.Random;

public class LogBlock extends Block {
    protected LogBlock(int id) {
        super(id, Material.WOOD);
        this.sprite = 20;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 1;
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.LOG.id;
    }

    @Override
    public int getSprite(int face) {
        if (face == 1) {
            return 21;
        } else {
            return face == 0 ? 21 : 20;
        }
    }
}
