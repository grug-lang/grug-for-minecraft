package net.minecraft.client.render.entity;

import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.decoration.PaintingEntity;
import net.minecraft.entity.decoration.PaintingEntity$Motive;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.opengl.GL11;

import java.util.Random;

public class PaintingRenderer extends EntityRenderer {
    private Random random = new Random();

    public void render(
            PaintingEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        this.random.setSeed(187L);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
        GL11.glEnable(32826);
        this.bindTexture("/art/kz.png");
        PaintingEntity$Motive var10 = entity.motive;
        float var11 = 0.0625F;
        GL11.glScalef(var11, var11, var11);
        this.renderPainting(entity, var10.width, var10.height, var10.u, var10.v);
        GL11.glDisable(32826);
        GL11.glPopMatrix();
    }

    private void renderPainting(PaintingEntity painting, int width, int height, int u, int v) {
        float var6 = -width / 2.0F;
        float var7 = -height / 2.0F;
        float var8 = -0.5F;
        float var9 = 0.5F;

        for (int var10 = 0; var10 < width / 16; var10++) {
            for (int var11 = 0; var11 < height / 16; var11++) {
                float var12 = var6 + (var10 + 1) * 16;
                float var13 = var6 + var10 * 16;
                float var14 = var7 + (var11 + 1) * 16;
                float var15 = var7 + var11 * 16;
                this.applyBrightness(painting, (var12 + var13) / 2.0F, (var14 + var15) / 2.0F);
                float var16 = (u + width - var10 * 16) / 256.0F;
                float var17 = (u + width - (var10 + 1) * 16) / 256.0F;
                float var18 = (v + height - var11 * 16) / 256.0F;
                float var19 = (v + height - (var11 + 1) * 16) / 256.0F;
                float var20 = 0.75F;
                float var21 = 0.8125F;
                float var22 = 0.0F;
                float var23 = 0.0625F;
                float var24 = 0.75F;
                float var25 = 0.8125F;
                float var26 = 0.001953125F;
                float var27 = 0.001953125F;
                float var28 = 0.7519531F;
                float var29 = 0.7519531F;
                float var30 = 0.0F;
                float var31 = 0.0625F;
                Tesselator var32 = Tesselator.INSTANCE;
                var32.begin();
                var32.normal(0.0F, 0.0F, -1.0F);
                var32.vertex(var12, var15, var8, var17, var18);
                var32.vertex(var13, var15, var8, var16, var18);
                var32.vertex(var13, var14, var8, var16, var19);
                var32.vertex(var12, var14, var8, var17, var19);
                var32.normal(0.0F, 0.0F, 1.0F);
                var32.vertex(var12, var14, var9, var20, var22);
                var32.vertex(var13, var14, var9, var21, var22);
                var32.vertex(var13, var15, var9, var21, var23);
                var32.vertex(var12, var15, var9, var20, var23);
                var32.normal(0.0F, -1.0F, 0.0F);
                var32.vertex(var12, var14, var8, var24, var26);
                var32.vertex(var13, var14, var8, var25, var26);
                var32.vertex(var13, var14, var9, var25, var27);
                var32.vertex(var12, var14, var9, var24, var27);
                var32.normal(0.0F, 1.0F, 0.0F);
                var32.vertex(var12, var15, var9, var24, var26);
                var32.vertex(var13, var15, var9, var25, var26);
                var32.vertex(var13, var15, var8, var25, var27);
                var32.vertex(var12, var15, var8, var24, var27);
                var32.normal(-1.0F, 0.0F, 0.0F);
                var32.vertex(var12, var14, var9, var29, var30);
                var32.vertex(var12, var15, var9, var29, var31);
                var32.vertex(var12, var15, var8, var28, var31);
                var32.vertex(var12, var14, var8, var28, var30);
                var32.normal(1.0F, 0.0F, 0.0F);
                var32.vertex(var13, var14, var8, var29, var30);
                var32.vertex(var13, var15, var8, var29, var31);
                var32.vertex(var13, var15, var9, var28, var31);
                var32.vertex(var13, var14, var9, var28, var30);
                var32.end();
            }
        }
    }

    private void applyBrightness(PaintingEntity painting, float u, float v) {
        int var4 = MathHelper.floor(painting.x);
        int var5 = MathHelper.floor(painting.y + v / 16.0F);
        int var6 = MathHelper.floor(painting.z);
        if (painting.dir == 0) {
            var4 = MathHelper.floor(painting.x + u / 16.0F);
        }

        if (painting.dir == 1) {
            var6 = MathHelper.floor(painting.z - u / 16.0F);
        }

        if (painting.dir == 2) {
            var4 = MathHelper.floor(painting.x - u / 16.0F);
        }

        if (painting.dir == 3) {
            var6 = MathHelper.floor(painting.z + u / 16.0F);
        }

        float var7 = this.dispatcher.world.getBrightness(var4, var5, var6);
        GL11.glColor3f(var7, var7, var7);
    }
}
