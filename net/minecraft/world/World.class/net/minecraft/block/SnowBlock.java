package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.Random;

public class SnowBlock extends Block {
    protected SnowBlock(int id, int sprite) {
        super(id, sprite, Material.SNOW);
        this.setTicksRandomly(true);
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Item.SNOWBALL.id;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 4;
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (world.getLight(LightType.BLOCK, x, y, z) > 11) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
        }
    }
}
