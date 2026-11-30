package net.minecraft.world.gen.feature;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import java.util.Random;

public class CactusFeature extends Feature {
    @Override
    public boolean place(World world, Random random, int x, int y, int z) {
        for (int var6 = 0; var6 < 10; var6++) {
            int var7 = x + random.nextInt(8) - random.nextInt(8);
            int var8 = y + random.nextInt(4) - random.nextInt(4);
            int var9 = z + random.nextInt(8) - random.nextInt(8);
            if (world.getBlock(var7, var8, var9) == 0) {
                int var10 = 1 + random.nextInt(random.nextInt(3) + 1);

                for (int var11 = 0; var11 < var10; var11++) {
                    if (Block.CACTUS.canSurvive(world, var7, var8 + var11, var9)) {
                        world.setBlockQuietly(var7, var8 + var11, var9, Block.CACTUS.id);
                    }
                }
            }
        }

        return true;
    }
}
