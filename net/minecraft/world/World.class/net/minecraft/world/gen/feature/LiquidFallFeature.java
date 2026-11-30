package net.minecraft.world.gen.feature;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import java.util.Random;

public class LiquidFallFeature extends Feature {
    private int liquid;

    public LiquidFallFeature(int liquid) {
        this.liquid = liquid;
    }

    @Override
    public boolean place(World world, Random random, int x, int y, int z) {
        if (world.getBlock(x, y + 1, z) != Block.STONE.id) {
            return false;
        } else if (world.getBlock(x, y - 1, z) != Block.STONE.id) {
            return false;
        } else if (world.getBlock(x, y, z) != 0 && world.getBlock(x, y, z) != Block.STONE.id) {
            return false;
        } else {
            int var6 = 0;
            if (world.getBlock(x - 1, y, z) == Block.STONE.id) {
                var6++;
            }

            if (world.getBlock(x + 1, y, z) == Block.STONE.id) {
                var6++;
            }

            if (world.getBlock(x, y, z - 1) == Block.STONE.id) {
                var6++;
            }

            if (world.getBlock(x, y, z + 1) == Block.STONE.id) {
                var6++;
            }

            int var7 = 0;
            if (world.getBlock(x - 1, y, z) == 0) {
                var7++;
            }

            if (world.getBlock(x + 1, y, z) == 0) {
                var7++;
            }

            if (world.getBlock(x, y, z - 1) == 0) {
                var7++;
            }

            if (world.getBlock(x, y, z + 1) == 0) {
                var7++;
            }

            if (var6 == 3 && var7 == 1) {
                world.setBlock(x, y, z, this.liquid);
            }

            return true;
        }
    }
}
