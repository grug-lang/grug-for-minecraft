package net.minecraft.world.gen.feature;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import java.util.Random;

public class SugarcaneFeature extends Feature {
    @Override
    public boolean place(World world, Random random, int x, int y, int z) {
        for (int var6 = 0; var6 < 20; var6++) {
            int var7 = x + random.nextInt(4) - random.nextInt(4);
            int var8 = y;
            int var9 = z + random.nextInt(4) - random.nextInt(4);
            if (world.getBlock(var7, y, var9) == 0
                    && (world.getMaterial(var7 - 1, y - 1, var9) == Material.WATER
                            || world.getMaterial(var7 + 1, y - 1, var9) == Material.WATER
                            || world.getMaterial(var7, y - 1, var9 - 1) == Material.WATER
                            || world.getMaterial(var7, y - 1, var9 + 1) == Material.WATER)) {
                int var10 = 2 + random.nextInt(random.nextInt(3) + 1);

                for (int var11 = 0; var11 < var10; var11++) {
                    if (Block.REEDS.canSurvive(world, var7, var8 + var11, var9)) {
                        world.setBlockQuietly(var7, var8 + var11, var9, Block.REEDS.id);
                    }
                }
            }
        }

        return true;
    }
}
