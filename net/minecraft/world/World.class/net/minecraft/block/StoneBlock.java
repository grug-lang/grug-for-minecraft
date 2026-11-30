package net.minecraft.block;

import net.minecraft.block.material.Material;

import java.util.Random;

public class StoneBlock extends Block {
    public StoneBlock(int id, int sprite) {
        super(id, sprite, Material.STONE);
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.COBBLESTONE.id;
    }
}
