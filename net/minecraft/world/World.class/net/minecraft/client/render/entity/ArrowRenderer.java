package net.minecraft.client.render.entity;

import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.opengl.GL11;

public class ArrowRenderer extends EntityRenderer {
    public void render(
            ArrowEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        this.bindTexture("/item/arrows.png");
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glRotatef(
                entity.lastYaw + (entity.yaw - entity.lastYaw) * tickDelta - 90.0F,
                0.0F,
                1.0F,
                0.0F);
        GL11.glRotatef(
                entity.lastPitch + (entity.pitch - entity.lastPitch) * tickDelta, 0.0F, 0.0F, 1.0F);
        Tesselator var10 = Tesselator.INSTANCE;
        byte var11 = 0;
        float var12 = 0.0F;
        float var13 = 0.5F;
        float var14 = (0 + var11 * 10) / 32.0F;
        float var15 = (5 + var11 * 10) / 32.0F;
        float var16 = 0.0F;
        float var17 = 0.15625F;
        float var18 = (5 + var11 * 10) / 32.0F;
        float var19 = (10 + var11 * 10) / 32.0F;
        float var20 = 0.05625F;
        GL11.glEnable(32826);
        float var21 = entity.shake - tickDelta;
        if (var21 > 0.0F) {
            float var22 = -MathHelper.sin(var21 * 3.0F) * var21;
            GL11.glRotatef(var22, 0.0F, 0.0F, 1.0F);
        }

        GL11.glRotatef(45.0F, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(var20, var20, var20);
        GL11.glTranslatef(-4.0F, 0.0F, 0.0F);
        GL11.glNormal3f(var20, 0.0F, 0.0F);
        var10.begin();
        var10.vertex(-7.0, -2.0, -2.0, var16, var18);
        var10.vertex(-7.0, -2.0, 2.0, var17, var18);
        var10.vertex(-7.0, 2.0, 2.0, var17, var19);
        var10.vertex(-7.0, 2.0, -2.0, var16, var19);
        var10.end();
        GL11.glNormal3f(-var20, 0.0F, 0.0F);
        var10.begin();
        var10.vertex(-7.0, 2.0, -2.0, var16, var18);
        var10.vertex(-7.0, 2.0, 2.0, var17, var18);
        var10.vertex(-7.0, -2.0, 2.0, var17, var19);
        var10.vertex(-7.0, -2.0, -2.0, var16, var19);
        var10.end();

        for (int var23 = 0; var23 < 4; var23++) {
            GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
            GL11.glNormal3f(0.0F, 0.0F, var20);
            var10.begin();
            var10.vertex(-8.0, -2.0, 0.0, var12, var14);
            var10.vertex(8.0, -2.0, 0.0, var13, var14);
            var10.vertex(8.0, 2.0, 0.0, var13, var15);
            var10.vertex(-8.0, 2.0, 0.0, var12, var15);
            var10.end();
        }

        GL11.glDisable(32826);
        GL11.glPopMatrix();
    }
}
