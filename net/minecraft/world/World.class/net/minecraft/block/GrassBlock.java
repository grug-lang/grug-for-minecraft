package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class GrassBlock extends Block {
    protected GrassBlock(int id) {
        super(id, Material.GRASS);
        this.sprite = 3;
        this.setTicksRandomly(true);
    }

    @Override
    public int getSprite(WorldView world, int x, int y, int z, int face) {
        if (face == 1) {
            return 0;
        } else if (face == 0) {
            return 2;
        } else {
            Material var6 = world.getMaterial(x, y + 1, z);
            return var6 != Material.SNOW_LAYER && var6 != Material.SNOW ? 3 : 68;
        }
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (world.getRawBrightness(x, y + 1, z) < 4 && world.getMaterial(x, y + 1, z).isOpaque()) {
            if (random.nextInt(4) != 0) {
                return;
            }

            world.setBlock(x, y, z, Block.DIRT.id);
        } else if (world.getRawBrightness(x, y + 1, z) >= 9) {
            int var6 = x + random.nextInt(3) - 1;
            int var7 = y + random.nextInt(5) - 3;
            int var8 = z + random.nextInt(3) - 1;
            if (world.getBlock(var6, var7, var8) == Block.DIRT.id
                    && world.getRawBrightness(var6, var7 + 1, var8) >= 4
                    && !world.getMaterial(var6, var7 + 1, var8).isOpaque()) {
                world.setBlock(var6, var7, var8, Block.GRASS.id);
            }
        }
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.DIRT.getDropItem(0, random);
    }
}
