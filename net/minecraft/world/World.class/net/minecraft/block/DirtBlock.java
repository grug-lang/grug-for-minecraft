package net.minecraft.block;

import net.minecraft.block.material.Material;

public class DirtBlock extends Block {
    protected DirtBlock(int id, int sprite) {
        super(id, sprite, Material.GRASS);
    }
}
