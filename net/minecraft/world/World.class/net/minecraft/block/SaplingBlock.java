package net.minecraft.block;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.LargeOakTreeFeature;
import net.minecraft.world.gen.feature.TreeFeature;

import java.util.Random;

public class SaplingBlock extends PlantBlock {
    protected SaplingBlock(int i, int j) {
        super(i, j);
        float var3 = 0.4F;
        this.setShape(0.5F - var3, 0.0F, 0.5F - var3, 0.5F + var3, var3 * 2.0F, 0.5F + var3);
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        super.tick(world, x, y, z, random);
        if (world.getRawBrightness(x, y + 1, z) >= 9 && random.nextInt(5) == 0) {
            int var6 = world.getBlockMetadata(x, y, z);
            if (var6 < 15) {
                world.setBlockMetadata(x, y, z, var6 + 1);
            } else {
                world.setBlockQuietly(x, y, z, 0);
                Object var7 = new TreeFeature();
                if (random.nextInt(10) == 0) {
                    var7 = new LargeOakTreeFeature();
                }

                if (!((Feature) var7).place(world, random, x, y, z)) {
                    world.setBlockQuietly(x, y, z, this.id);
                }
            }
        }
    }
}
