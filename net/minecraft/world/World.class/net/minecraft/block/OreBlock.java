package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.item.Item;

import java.util.Random;

public class OreBlock extends Block {
    public OreBlock(int id, int sprite) {
        super(id, sprite, Material.STONE);
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        if (this.id == Block.COAL_ORE.id) {
            return Item.COAL.id;
        } else {
            return this.id == Block.DIAMOND_ORE.id ? Item.DIAMOND.id : this.id;
        }
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 1;
    }
}
