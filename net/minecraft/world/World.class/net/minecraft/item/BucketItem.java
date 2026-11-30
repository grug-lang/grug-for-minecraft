package net.minecraft.item;

import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.animal.CowEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

public class BucketItem extends Item {
    private int liquid;

    public BucketItem(int id, int liquid) {
        super(id);
        this.maxStackSize = 1;
        this.maxDamage = 64;
        this.liquid = liquid;
    }

    @Override
    public ItemStack startUsing(ItemStack stack, World world, PlayerEntity player) {
        float var4 = 1.0F;
        float var5 = player.lastPitch + (player.pitch - player.lastPitch) * var4;
        float var6 = player.lastYaw + (player.yaw - player.lastYaw) * var4;
        double var7 = player.lastX + (player.x - player.lastX) * var4;
        double var9 = player.lastY + (player.y - player.lastY) * var4;
        double var11 = player.lastZ + (player.z - player.lastZ) * var4;
        Vec3d var13 = Vec3d.fromPool(var7, var9, var11);
        float var14 = MathHelper.cos(-var6 * (float) (Math.PI / 180.0) - (float) Math.PI);
        float var15 = MathHelper.sin(-var6 * (float) (Math.PI / 180.0) - (float) Math.PI);
        float var16 = -MathHelper.cos(-var5 * (float) (Math.PI / 180.0));
        float var17 = MathHelper.sin(-var5 * (float) (Math.PI / 180.0));
        float var18 = var15 * var16;
        float var20 = var14 * var16;
        double var21 = 5.0;
        Vec3d var23 = var13.add(var18 * var21, var17 * var21, var20 * var21);
        HitResult var24 = world.rayTrace(var13, var23, this.liquid == 0);
        if (var24 == null) {
            return stack;
        } else {
            if (var24.type == 0) {
                int var25 = var24.x;
                int var26 = var24.y;
                int var27 = var24.z;
                if (this.liquid == 0) {
                    if (world.getMaterial(var25, var26, var27) == Material.WATER
                            && world.getBlockMetadata(var25, var26, var27) == 0) {
                        world.setBlock(var25, var26, var27, 0);
                        return new ItemStack(Item.WATER_BUCKET);
                    }

                    if (world.getMaterial(var25, var26, var27) == Material.LAVA
                            && world.getBlockMetadata(var25, var26, var27) == 0) {
                        world.setBlock(var25, var26, var27, 0);
                        return new ItemStack(Item.LAVA_BUCKET);
                    }
                } else {
                    if (this.liquid < 0) {
                        return new ItemStack(Item.BUCKET);
                    }

                    if (var24.face == 0) {
                        var26--;
                    }

                    if (var24.face == 1) {
                        var26++;
                    }

                    if (var24.face == 2) {
                        var27--;
                    }

                    if (var24.face == 3) {
                        var27++;
                    }

                    if (var24.face == 4) {
                        var25--;
                    }

                    if (var24.face == 5) {
                        var25++;
                    }

                    if (world.getBlock(var25, var26, var27) == 0
                            || !world.getMaterial(var25, var26, var27).isSolid()) {
                        world.setBlockWithMetadata(var25, var26, var27, this.liquid, 0);
                        return new ItemStack(Item.BUCKET);
                    }
                }
            } else if (this.liquid == 0 && var24.entity instanceof CowEntity) {
                return new ItemStack(Item.MILK_BUCKET);
            }

            return stack;
        }
    }
}
