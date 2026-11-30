package net.minecraft.client.render.entity;

import net.minecraft.block.Block;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.opengl.GL11;

import java.util.Random;

public class ItemRenderer extends EntityRenderer {
    private BlockRenderer blockRenderer = new BlockRenderer();
    private Random random = new Random();

    public ItemRenderer() {
        this.shadowSize = 0.15F;
        this.shadowDarkness = 0.75F;
    }

    public void render(
            ItemEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        this.random.setSeed(187L);
        ItemStack var10 = entity.item;
        GL11.glPushMatrix();
        float var11 =
                MathHelper.sin((entity.age + tickDelta) / 10.0F + entity.bobOffset) * 0.1F + 0.1F;
        float var12 =
                ((entity.age + tickDelta) / 20.0F + entity.bobOffset) * (180.0F / (float) Math.PI);
        byte var13 = 1;
        if (entity.item.size > 1) {
            var13 = 2;
        }

        if (entity.item.size > 5) {
            var13 = 3;
        }

        if (entity.item.size > 20) {
            var13 = 4;
        }

        GL11.glTranslatef((float) dx, (float) dy + var11, (float) dz);
        GL11.glEnable(32826);
        if (var10.id < 256 && BlockRenderer.isItem3d(Block.BY_ID[var10.id].getRenderType())) {
            GL11.glRotatef(var12, 0.0F, 1.0F, 0.0F);
            this.bindTexture("/terrain.png");
            float var27 = 0.25F;
            if (!Block.BY_ID[var10.id].isCube() && var10.id != Block.STONE_SLAB.id) {
                var27 = 0.5F;
            }

            GL11.glScalef(var27, var27, var27);

            for (int var28 = 0; var28 < var13; var28++) {
                GL11.glPushMatrix();
                if (var28 > 0) {
                    float var29 = (this.random.nextFloat() * 2.0F - 1.0F) * 0.2F / var27;
                    float var30 = (this.random.nextFloat() * 2.0F - 1.0F) * 0.2F / var27;
                    float var31 = (this.random.nextFloat() * 2.0F - 1.0F) * 0.2F / var27;
                    GL11.glTranslatef(var29, var30, var31);
                }

                this.blockRenderer.renderAsItem(Block.BY_ID[var10.id]);
                GL11.glPopMatrix();
            }
        } else {
            GL11.glScalef(0.5F, 0.5F, 0.5F);
            int var14 = var10.getSprite();
            if (var10.id < 256) {
                this.bindTexture("/terrain.png");
            } else {
                this.bindTexture("/gui/items.png");
            }

            Tesselator var15 = Tesselator.INSTANCE;
            float var16 = (var14 % 16 * 16 + 0) / 256.0F;
            float var17 = (var14 % 16 * 16 + 16) / 256.0F;
            float var18 = (var14 / 16 * 16 + 0) / 256.0F;
            float var19 = (var14 / 16 * 16 + 16) / 256.0F;
            float var20 = 1.0F;
            float var21 = 0.5F;
            float var22 = 0.25F;

            for (int var23 = 0; var23 < var13; var23++) {
                GL11.glPushMatrix();
                if (var23 > 0) {
                    float var24 = (this.random.nextFloat() * 2.0F - 1.0F) * 0.3F;
                    float var25 = (this.random.nextFloat() * 2.0F - 1.0F) * 0.3F;
                    float var26 = (this.random.nextFloat() * 2.0F - 1.0F) * 0.3F;
                    GL11.glTranslatef(var24, var25, var26);
                }

                GL11.glRotatef(180.0F - this.dispatcher.cameraYaw, 0.0F, 1.0F, 0.0F);
                var15.begin();
                var15.normal(0.0F, 1.0F, 0.0F);
                var15.vertex(0.0F - var21, 0.0F - var22, 0.0, var16, var19);
                var15.vertex(var20 - var21, 0.0F - var22, 0.0, var17, var19);
                var15.vertex(var20 - var21, 1.0F - var22, 0.0, var17, var18);
                var15.vertex(0.0F - var21, 1.0F - var22, 0.0, var16, var18);
                var15.end();
                GL11.glPopMatrix();
            }
        }

        GL11.glDisable(32826);
        GL11.glPopMatrix();
    }

    public void renderGuiItem(
            TextRenderer textRenderer,
            TextureManager textureManager,
            ItemStack item,
            int x,
            int y) {
        if (item != null) {
            if (item.id < 256 && BlockRenderer.isItem3d(Block.BY_ID[item.id].getRenderType())) {
                int var6 = item.id;
                textureManager.bind(textureManager.load("/terrain.png"));
                Block var7 = Block.BY_ID[var6];
                GL11.glPushMatrix();
                GL11.glTranslatef(x - 2, y + 3, 0.0F);
                GL11.glScalef(10.0F, 10.0F, 10.0F);
                GL11.glTranslatef(1.0F, 0.5F, 8.0F);
                GL11.glRotatef(210.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glScalef(1.0F, 1.0F, 1.0F);
                this.blockRenderer.renderAsItem(var7);
                GL11.glPopMatrix();
            } else if (item.getSprite() >= 0) {
                GL11.glDisable(2896);
                if (item.id < 256) {
                    textureManager.bind(textureManager.load("/terrain.png"));
                } else {
                    textureManager.bind(textureManager.load("/gui/items.png"));
                }

                this.drawTexture(
                        x, y, item.getSprite() % 16 * 16, item.getSprite() / 16 * 16, 16, 16);
                GL11.glEnable(2896);
            }

            GL11.glEnable(2884);
        }
    }

    public void renderGuiItemDecoration(
            TextRenderer textRenderer,
            TextureManager textureManager,
            ItemStack item,
            int x,
            int y) {
        if (item != null) {
            if (item.size > 1) {
                String var6 = "" + item.size;
                GL11.glDisable(2896);
                GL11.glDisable(2929);
                textRenderer.drawWithShadow(
                        var6, x + 19 - 2 - textRenderer.getWidth(var6), y + 6 + 3, 16777215);
                GL11.glEnable(2896);
                GL11.glEnable(2929);
            }

            if (item.metadata > 0) {
                int var11 = 13 - item.metadata * 13 / item.getMaxDamage();
                int var7 = 255 - item.metadata * 255 / item.getMaxDamage();
                GL11.glDisable(2896);
                GL11.glDisable(2929);
                GL11.glDisable(3553);
                Tesselator var8 = Tesselator.INSTANCE;
                int var9 = 255 - var7 << 16 | var7 << 8;
                int var10 = (255 - var7) / 4 << 16 | 16128;
                this.fillRect(var8, x + 2, y + 13, 13, 2, 0);
                this.fillRect(var8, x + 2, y + 13, 12, 1, var10);
                this.fillRect(var8, x + 2, y + 13, var11, 1, var9);
                GL11.glEnable(3553);
                GL11.glEnable(2896);
                GL11.glEnable(2929);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
    }

    private void fillRect(Tesselator tesselator, int x, int y, int width, int height, int color) {
        tesselator.begin();
        tesselator.color(color);
        tesselator.vertex(x + 0, y + 0, 0.0);
        tesselator.vertex(x + 0, y + height, 0.0);
        tesselator.vertex(x + width, y + height, 0.0);
        tesselator.vertex(x + width, y + 0, 0.0);
        tesselator.end();
    }

    public void drawTexture(int x, int y, int u, int v, int width, int height) {
        float var7 = 0.0F;
        float var8 = 0.00390625F;
        float var9 = 0.00390625F;
        Tesselator var10 = Tesselator.INSTANCE;
        var10.begin();
        var10.vertex(x + 0, y + height, var7, (u + 0) * var8, (v + height) * var9);
        var10.vertex(x + width, y + height, var7, (u + width) * var8, (v + height) * var9);
        var10.vertex(x + width, y + 0, var7, (u + width) * var8, (v + 0) * var9);
        var10.vertex(x + 0, y + 0, var7, (u + 0) * var8, (v + 0) * var9);
        var10.end();
    }
}
