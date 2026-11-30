package net.minecraft.world.explosion;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public class Explosion {
    public void damageEntities(
            World world, Entity source, double x, double y, double z, float power) {
        world.playSound(
                x,
                y,
                z,
                "random.explode",
                4.0F,
                (1.0F + (world.random.nextFloat() - world.random.nextFloat()) * 0.2F) * 0.7F);
        HashSet var10 = new HashSet();
        byte var12 = 16;

        for (int var13 = 0; var13 < var12; var13++) {
            for (int var14 = 0; var14 < var12; var14++) {
                for (int var15 = 0; var15 < var12; var15++) {
                    if (var13 == 0
                            || var13 == var12 - 1
                            || var14 == 0
                            || var14 == var12 - 1
                            || var15 == 0
                            || var15 == var12 - 1) {
                        double var16 = var13 / (var12 - 1.0F) * 2.0F - 1.0F;
                        double var18 = var14 / (var12 - 1.0F) * 2.0F - 1.0F;
                        double var20 = var15 / (var12 - 1.0F) * 2.0F - 1.0F;
                        double var22 = Math.sqrt(var16 * var16 + var18 * var18 + var20 * var20);
                        var16 /= var22;
                        var18 /= var22;
                        var20 /= var22;
                        float var24 = power * (0.7F + world.random.nextFloat() * 0.6F);
                        double var25 = x;
                        double var27 = y;
                        double var29 = z;

                        for (float var31 = 0.3F; var24 > 0.0F; var24 -= var31 * 0.75F) {
                            int var32 = MathHelper.floor(var25);
                            int var33 = MathHelper.floor(var27);
                            int var34 = MathHelper.floor(var29);
                            int var35 = world.getBlock(var32, var33, var34);
                            if (var35 > 0) {
                                var24 -=
                                        (Block.BY_ID[var35].getBlastResistance(source) + 0.3F)
                                                * var31;
                            }

                            if (var24 > 0.0F) {
                                var10.add(new BlockPos(var32, var33, var34));
                            }

                            var25 += var16 * var31;
                            var27 += var18 * var31;
                            var29 += var20 * var31;
                        }
                    }
                }
            }
        }

        power *= 2.0F;
        int var47 = MathHelper.floor(x - power - 1.0);
        int var48 = MathHelper.floor(x + power + 1.0);
        int var49 = MathHelper.floor(y - power - 1.0);
        int var51 = MathHelper.floor(y + power + 1.0);
        int var17 = MathHelper.floor(z - power - 1.0);
        int var53 = MathHelper.floor(z + power + 1.0);
        List var19 =
                world.getEntities(source, Box.fromPool(var47, var49, var17, var48, var51, var53));
        Vec3d var55 = Vec3d.fromPool(x, y, z);

        for (int var21 = 0; var21 < var19.size(); var21++) {
            Entity var57 = (Entity) var19.get(var21);
            double var23 = var57.distanceTo(x, y, z) / power;
            if (var23 <= 1.0) {
                double var61 = var57.x - x;
                double var64 = var57.y - y;
                double var67 = var57.z - z;
                double var70 = MathHelper.sqrt(var61 * var61 + var64 * var64 + var67 * var67);
                var61 /= var70;
                var64 /= var70;
                var67 /= var70;
                double var72 = world.getBlockDensity(var55, var57.shape);
                double var74 = (1.0 - var23) * var72;
                var57.takeDamage(source, (int) ((var74 * var74 + var74) / 2.0 * 8.0 * power + 1.0));
                var57.velocityX += var61 * var74;
                var57.velocityY += var64 * var74;
                var57.velocityZ += var67 * var74;
            }
        }

        power = power;
        ArrayList var56 = new ArrayList();
        var56.addAll(var10);

        for (int var58 = var56.size() - 1; var58 >= 0; var58--) {
            BlockPos var59 = (BlockPos) var56.get(var58);
            int var60 = var59.x;
            int var63 = var59.y;
            int var26 = var59.z;
            int var66 = world.getBlock(var60, var63, var26);

            for (int var28 = 0; var28 < 1; var28++) {
                double var69 = var60 + world.random.nextFloat();
                double var71 = var63 + world.random.nextFloat();
                double var73 = var26 + world.random.nextFloat();
                double var75 = var69 - x;
                double var37 = var71 - y;
                double var39 = var73 - z;
                double var41 = MathHelper.sqrt(var75 * var75 + var37 * var37 + var39 * var39);
                var75 /= var41;
                var37 /= var41;
                var39 /= var41;
                double var43 = 0.5 / (var41 / power + 0.1);
                var43 *= world.random.nextFloat() * world.random.nextFloat() + 0.3F;
                var75 *= var43;
                var37 *= var43;
                var39 *= var43;
                world.addParticle(
                        "explode",
                        (var69 + x * 1.0) / 2.0,
                        (var71 + y * 1.0) / 2.0,
                        (var73 + z * 1.0) / 2.0,
                        var75,
                        var37,
                        var39);
                world.addParticle("smoke", var69, var71, var73, var75, var37, var39);
            }

            if (var66 > 0) {
                Block.BY_ID[var66].dropItems(
                        world,
                        var60,
                        var63,
                        var26,
                        world.getBlockMetadata(var60, var63, var26),
                        0.3F);
                world.setBlock(var60, var63, var26, 0);
                Block.BY_ID[var66].onExploded(world, var60, var63, var26);
            }
        }
    }
}
