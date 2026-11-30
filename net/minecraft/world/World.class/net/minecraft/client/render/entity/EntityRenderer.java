package net.minecraft.client.render.entity;

import net.minecraft.block.Block;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

public abstract class EntityRenderer {
    protected EntityRenderDispatcher dispatcher;
    private Model model = new HumanoidModel();
    private BlockRenderer blockRenderer = new BlockRenderer();
    protected float shadowSize = 0.0F;
    protected float shadowDarkness = 1.0F;

    public abstract void render(
            Entity entity, double dx, double dy, double dz, float yaw, float tickDelta);

    protected void bindTexture(String path) {
        TextureManager var2 = this.dispatcher.textureManager;
        var2.bind(var2.load(path));
    }

    protected void bindHttpTexture(String url, String backup) {
        TextureManager var3 = this.dispatcher.textureManager;
        var3.bind(var3.loadHttpTexture(url, backup));
    }

    private void renderOnFire(Entity entity, double dx, double dy, double dz, float tickDelta) {
        GL11.glDisable(2896);
        int var9 = Block.FIRE.sprite;
        int var10 = (var9 & 15) << 4;
        int var11 = var9 & 240;
        float var12 = var10 / 256.0F;
        float var13 = (var10 + 15.99F) / 256.0F;
        float var14 = var11 / 256.0F;
        float var15 = (var11 + 15.99F) / 256.0F;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        float var16 = entity.width * 1.4F;
        GL11.glScalef(var16, var16, var16);
        this.bindTexture("/terrain.png");
        Tesselator var17 = Tesselator.INSTANCE;
        float var18 = 1.0F;
        float var19 = 0.5F;
        float var20 = 0.0F;
        float var21 = entity.height / entity.width;
        GL11.glRotatef(-this.dispatcher.cameraYaw, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(0.0F, 0.0F, 0.4F + (int) var21 * 0.02F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        var17.begin();

        while (var21 > 0.0F) {
            var17.vertex(var18 - var19, 0.0F - var20, 0.0, var13, var15);
            var17.vertex(0.0F - var19, 0.0F - var20, 0.0, var12, var15);
            var17.vertex(0.0F - var19, 1.4F - var20, 0.0, var12, var14);
            var17.vertex(var18 - var19, 1.4F - var20, 0.0, var13, var14);
            var21--;
            var20--;
            var18 *= 0.9F;
            GL11.glTranslatef(0.0F, 0.0F, -0.04F);
        }

        var17.end();
        GL11.glPopMatrix();
        GL11.glEnable(2896);
    }

    private void renderShadow(
            Entity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        TextureManager var10 = this.dispatcher.textureManager;
        var10.bind(var10.load("%%/shadow.png"));
        World var11 = this.getWorld();
        GL11.glDepthMask(false);
        float var12 = this.shadowSize;
        double var13 = entity.prevX + (entity.x - entity.prevX) * tickDelta;
        double var15 =
                entity.prevY
                        + (entity.y - entity.prevY) * tickDelta
                        + entity.getShadowHeightOffset();
        double var17 = entity.prevZ + (entity.z - entity.prevZ) * tickDelta;
        int var19 = MathHelper.floor(var13 - var12);
        int var20 = MathHelper.floor(var13 + var12);
        int var21 = MathHelper.floor(var15 - var12);
        int var22 = MathHelper.floor(var15);
        int var23 = MathHelper.floor(var17 - var12);
        int var24 = MathHelper.floor(var17 + var12);
        double var25 = dx - var13;
        double var27 = dy - var15;
        double var29 = dz - var17;
        Tesselator var31 = Tesselator.INSTANCE;
        var31.begin();

        for (int var32 = var19; var32 <= var20; var32++) {
            for (int var33 = var21; var33 <= var22; var33++) {
                for (int var34 = var23; var34 <= var24; var34++) {
                    int var35 = var11.getBlock(var32, var33 - 1, var34);
                    if (var35 > 0 && var11.getRawBrightness(var32, var33, var34) > 3) {
                        this.renderShadowOnBlock(
                                Block.BY_ID[var35],
                                dx,
                                dy + entity.getShadowHeightOffset(),
                                dz,
                                var32,
                                var33,
                                var34,
                                yaw,
                                var12,
                                var25,
                                var27 + entity.getShadowHeightOffset(),
                                var29);
                    }
                }
            }
        }

        var31.end();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3042);
        GL11.glDepthMask(true);
    }

    private World getWorld() {
        return this.dispatcher.world;
    }

    private void renderShadowOnBlock(
            Block block,
            double dx,
            double dy,
            double dz,
            int x,
            int y,
            int z,
            float yaw,
            float shadowSize,
            double cx,
            double cy,
            double cz) {
        Tesselator var19 = Tesselator.INSTANCE;
        if (block.isCube()) {
            double var20 =
                    (yaw - (dy - (y + cy)) / 2.0) * 0.5 * this.getWorld().getBrightness(x, y, z);
            if (!(var20 < 0.0)) {
                if (var20 > 1.0) {
                    var20 = 1.0;
                }

                var19.color(1.0F, 1.0F, 1.0F, (float) var20);
                double var22 = x + block.minX + cx;
                double var24 = x + block.maxX + cx;
                double var26 = y + block.minY + cy + 0.015625;
                double var28 = z + block.minZ + cz;
                double var30 = z + block.maxZ + cz;
                float var32 = (float) ((dx - var22) / 2.0 / shadowSize + 0.5);
                float var33 = (float) ((dx - var24) / 2.0 / shadowSize + 0.5);
                float var34 = (float) ((dz - var28) / 2.0 / shadowSize + 0.5);
                float var35 = (float) ((dz - var30) / 2.0 / shadowSize + 0.5);
                var19.vertex(var22, var26, var28, var32, var34);
                var19.vertex(var22, var26, var30, var32, var35);
                var19.vertex(var24, var26, var30, var33, var35);
                var19.vertex(var24, var26, var28, var33, var34);
            }
        }
    }

    public static void renderShape(Box shape, double dx, double dy, double dz) {
        GL11.glDisable(3553);
        Tesselator var7 = Tesselator.INSTANCE;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        var7.begin();
        var7.offset(dx, dy, dz);
        var7.normal(0.0F, 0.0F, -1.0F);
        var7.vertex(shape.minX, shape.maxY, shape.minZ);
        var7.vertex(shape.maxX, shape.maxY, shape.minZ);
        var7.vertex(shape.maxX, shape.minY, shape.minZ);
        var7.vertex(shape.minX, shape.minY, shape.minZ);
        var7.normal(0.0F, 0.0F, 1.0F);
        var7.vertex(shape.minX, shape.minY, shape.maxZ);
        var7.vertex(shape.maxX, shape.minY, shape.maxZ);
        var7.vertex(shape.maxX, shape.maxY, shape.maxZ);
        var7.vertex(shape.minX, shape.maxY, shape.maxZ);
        var7.normal(0.0F, -1.0F, 0.0F);
        var7.vertex(shape.minX, shape.minY, shape.minZ);
        var7.vertex(shape.maxX, shape.minY, shape.minZ);
        var7.vertex(shape.maxX, shape.minY, shape.maxZ);
        var7.vertex(shape.minX, shape.minY, shape.maxZ);
        var7.normal(0.0F, 1.0F, 0.0F);
        var7.vertex(shape.minX, shape.maxY, shape.maxZ);
        var7.vertex(shape.maxX, shape.maxY, shape.maxZ);
        var7.vertex(shape.maxX, shape.maxY, shape.minZ);
        var7.vertex(shape.minX, shape.maxY, shape.minZ);
        var7.normal(-1.0F, 0.0F, 0.0F);
        var7.vertex(shape.minX, shape.minY, shape.maxZ);
        var7.vertex(shape.minX, shape.maxY, shape.maxZ);
        var7.vertex(shape.minX, shape.maxY, shape.minZ);
        var7.vertex(shape.minX, shape.minY, shape.minZ);
        var7.normal(1.0F, 0.0F, 0.0F);
        var7.vertex(shape.maxX, shape.minY, shape.minZ);
        var7.vertex(shape.maxX, shape.maxY, shape.minZ);
        var7.vertex(shape.maxX, shape.maxY, shape.maxZ);
        var7.vertex(shape.maxX, shape.minY, shape.maxZ);
        var7.offset(0.0, 0.0, 0.0);
        var7.end();
        GL11.glEnable(3553);
    }

    public static void renderShapeFlat(Box shape) {
        Tesselator var1 = Tesselator.INSTANCE;
        var1.begin();
        var1.vertex(shape.minX, shape.maxY, shape.minZ);
        var1.vertex(shape.maxX, shape.maxY, shape.minZ);
        var1.vertex(shape.maxX, shape.minY, shape.minZ);
        var1.vertex(shape.minX, shape.minY, shape.minZ);
        var1.vertex(shape.minX, shape.minY, shape.maxZ);
        var1.vertex(shape.maxX, shape.minY, shape.maxZ);
        var1.vertex(shape.maxX, shape.maxY, shape.maxZ);
        var1.vertex(shape.minX, shape.maxY, shape.maxZ);
        var1.vertex(shape.minX, shape.minY, shape.minZ);
        var1.vertex(shape.maxX, shape.minY, shape.minZ);
        var1.vertex(shape.maxX, shape.minY, shape.maxZ);
        var1.vertex(shape.minX, shape.minY, shape.maxZ);
        var1.vertex(shape.minX, shape.maxY, shape.maxZ);
        var1.vertex(shape.maxX, shape.maxY, shape.maxZ);
        var1.vertex(shape.maxX, shape.maxY, shape.minZ);
        var1.vertex(shape.minX, shape.maxY, shape.minZ);
        var1.vertex(shape.minX, shape.minY, shape.maxZ);
        var1.vertex(shape.minX, shape.maxY, shape.maxZ);
        var1.vertex(shape.minX, shape.maxY, shape.minZ);
        var1.vertex(shape.minX, shape.minY, shape.minZ);
        var1.vertex(shape.maxX, shape.minY, shape.minZ);
        var1.vertex(shape.maxX, shape.maxY, shape.minZ);
        var1.vertex(shape.maxX, shape.maxY, shape.maxZ);
        var1.vertex(shape.maxX, shape.minY, shape.maxZ);
        var1.end();
    }

    public void init(EntityRenderDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    public void postRender(
            Entity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        if (this.dispatcher.options.fancyGraphics && this.shadowSize > 0.0F) {
            double var10 = this.dispatcher.squaredDistanceToCamera(entity.x, entity.y, entity.z);
            float var12 = (float) ((1.0 - var10 / 256.0) * this.shadowDarkness);
            if (var12 > 0.0F) {
                this.renderShadow(entity, dx, dy, dz, var12, tickDelta);
            }
        }

        if (entity.onFireTimer > 0) {
            this.renderOnFire(entity, dx, dy, dz, tickDelta);
        }
    }

    public TextRenderer getTextRenderer() {
        return this.dispatcher.getTextRenderer();
    }
}
