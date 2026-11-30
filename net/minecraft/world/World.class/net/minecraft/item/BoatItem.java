package net.minecraft.item;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

public class BoatItem extends Item {
    public BoatItem(int i) {
        super(i);
        this.maxStackSize = 1;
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
        HitResult var24 = world.rayTrace(var13, var23, true);
        if (var24 == null) {
            return stack;
        } else {
            if (var24.type == 0) {
                int var25 = var24.x;
                int var26 = var24.y;
                int var27 = var24.z;
                world.addEntity(new BoatEntity(world, var25 + 0.5F, var26 + 1.5F, var27 + 0.5F));
                stack.size--;
            }

            return stack;
        }
    }
}
