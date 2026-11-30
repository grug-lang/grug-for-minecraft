package net.minecraft.world.gen.feature;

import net.minecraft.block.Block;
import net.minecraft.block.PlantBlock;
import net.minecraft.world.World;

import java.util.Random;

public class PlantFeature extends Feature {
    private int flower;

    public PlantFeature(int flower) {
        this.flower = flower;
    }

    @Override
    public boolean place(World world, Random random, int x, int y, int z) {
        for (int var6 = 0; var6 < 64; var6++) {
            int var7 = x + random.nextInt(8) - random.nextInt(8);
            int var8 = y + random.nextInt(4) - random.nextInt(4);
            int var9 = z + random.nextInt(8) - random.nextInt(8);
            if (world.getBlock(var7, var8, var9) == 0
                    && ((PlantBlock) Block.BY_ID[this.flower])
                            .canSurvive(world, var7, var8, var9)) {
                world.setBlockQuietly(var7, var8, var9, this.flower);
            }
        }

        return true;
    }
}
