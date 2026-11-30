package net.minecraft.world.gen.feature;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.Random;

public class ClayPatchFeature extends Feature {
    private int clay = Block.CLAY.id;
    private int size;

    public ClayPatchFeature(int size) {
        this.size = size;
    }

    @Override
    public boolean place(World world, Random random, int x, int y, int z) {
        if (world.getMaterial(x, y, z) != Material.WATER) {
            return false;
        } else {
            float var6 = random.nextFloat() * (float) Math.PI;
            double var7 = x + 8 + MathHelper.sin(var6) * this.size / 8.0F;
            double var9 = x + 8 - MathHelper.sin(var6) * this.size / 8.0F;
            double var11 = z + 8 + MathHelper.cos(var6) * this.size / 8.0F;
            double var13 = z + 8 - MathHelper.cos(var6) * this.size / 8.0F;
            double var15 = y + random.nextInt(3) + 2;
            double var17 = y + random.nextInt(3) + 2;

            for (int var19 = 0; var19 <= this.size; var19++) {
                double var20 = var7 + (var9 - var7) * var19 / this.size;
                double var22 = var15 + (var17 - var15) * var19 / this.size;
                double var24 = var11 + (var13 - var11) * var19 / this.size;
                double var26 = random.nextDouble() * this.size / 16.0;
                double var28 =
                        (MathHelper.sin(var19 * (float) Math.PI / this.size) + 1.0F) * var26 + 1.0;
                double var30 =
                        (MathHelper.sin(var19 * (float) Math.PI / this.size) + 1.0F) * var26 + 1.0;

                for (int var32 = (int) (var20 - var28 / 2.0);
                        var32 <= (int) (var20 + var28 / 2.0);
                        var32++) {
                    for (int var33 = (int) (var22 - var30 / 2.0);
                            var33 <= (int) (var22 + var30 / 2.0);
                            var33++) {
                        for (int var34 = (int) (var24 - var28 / 2.0);
                                var34 <= (int) (var24 + var28 / 2.0);
                                var34++) {
                            double var35 = (var32 + 0.5 - var20) / (var28 / 2.0);
                            double var37 = (var33 + 0.5 - var22) / (var30 / 2.0);
                            double var39 = (var34 + 0.5 - var24) / (var28 / 2.0);
                            if (var35 * var35 + var37 * var37 + var39 * var39 < 1.0) {
                                int var41 = world.getBlock(var32, var33, var34);
                                if (var41 == Block.SAND.id) {
                                    world.setBlockQuietly(var32, var33, var34, this.clay);
                                }
                            }
                        }
                    }
                }
            }

            return true;
        }
    }
}
