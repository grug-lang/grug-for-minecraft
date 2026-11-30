package net.minecraft.client.render.entity;

import net.minecraft.block.Block;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.entity.MinecartModel;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import org.lwjgl.opengl.GL11;

public class MinecartRenderer extends EntityRenderer {
    protected Model model;

    public MinecartRenderer() {
        this.shadowSize = 0.5F;
        this.model = new MinecartModel();
    }

    public void render(
            MinecartEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        GL11.glPushMatrix();
        double var10 = entity.prevX + (entity.x - entity.prevX) * tickDelta;
        double var12 = entity.prevY + (entity.y - entity.prevY) * tickDelta;
        double var14 = entity.prevZ + (entity.z - entity.prevZ) * tickDelta;
        double var16 = 0.3F;
        Vec3d var18 = entity.snapPositionToRail(var10, var12, var14);
        float var19 = entity.lastPitch + (entity.pitch - entity.lastPitch) * tickDelta;
        if (var18 != null) {
            Vec3d var20 = entity.snapPositionToRailWithOffset(var10, var12, var14, var16);
            Vec3d var21 = entity.snapPositionToRailWithOffset(var10, var12, var14, -var16);
            if (var20 == null) {
                var20 = var18;
            }

            if (var21 == null) {
                var21 = var18;
            }

            dx += var18.x - var10;
            dy += (var20.y + var21.y) / 2.0 - var12;
            dz += var18.z - var14;
            Vec3d var22 = var21.add(-var20.x, -var20.y, -var20.z);
            if (var22.length() != 0.0) {
                var22 = var22.normalize();
                yaw = (float) (Math.atan2(var22.z, var22.x) * 180.0 / Math.PI);
                var19 = (float) (Math.atan(var22.y) * 73.0);
            }
        }

        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-var19, 0.0F, 0.0F, 1.0F);
        float var23 = entity.damagedTimer - tickDelta;
        float var24 = entity.damage - tickDelta;
        if (var24 < 0.0F) {
            var24 = 0.0F;
        }

        if (var23 > 0.0F) {
            GL11.glRotatef(
                    MathHelper.sin(var23) * var23 * var24 / 10.0F * entity.damagedSwingDir,
                    1.0F,
                    0.0F,
                    0.0F);
        }

        if (entity.type != 0) {
            this.bindTexture("/terrain.png");
            float var26 = 0.75F;
            GL11.glScalef(var26, var26, var26);
            GL11.glTranslatef(0.0F, 0.3125F, 0.0F);
            GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
            if (entity.type == 1) {
                new BlockRenderer().renderAsItem(Block.CHEST);
            } else if (entity.type == 2) {
                new BlockRenderer().renderAsItem(Block.FURNACE);
            }

            GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, -0.3125F, 0.0F);
            GL11.glScalef(1.0F / var26, 1.0F / var26, 1.0F / var26);
        }

        this.bindTexture("/item/cart.png");
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        this.model.render(0.0F, 0.0F, -0.1F, 0.0F, 0.0F, 0.0625F);
        GL11.glPopMatrix();
    }
}
