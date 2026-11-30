package net.minecraft.block;

import net.minecraft.block.material.Material;

public class MineralBlock extends Block {
    public MineralBlock(int id, int sprite) {
        super(id, Material.IRON);
        this.sprite = sprite;
    }

    @Override
    public int getSprite(int face) {
        if (face == 1) {
            return this.sprite - 16;
        } else {
            return face == 0 ? this.sprite + 16 : this.sprite;
        }
    }
}
