package net.minecraft.client.render;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.PlayerRenderer;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.opengl.GL11;

public class ItemInHandRenderer {
    private Minecraft minecraft;
    private ItemStack itemInHand = null;
    private float handHeight = 0.0F;
    private float lastHandHeight = 0.0F;
    private BlockRenderer blockRenderer = new BlockRenderer();

    public ItemInHandRenderer(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    public void render(ItemStack item) {
        GL11.glPushMatrix();
        if (item.id < 256 && BlockRenderer.isItem3d(Block.BY_ID[item.id].getRenderType())) {
            GL11.glBindTexture(3553, this.minecraft.textureManager.load("/terrain.png"));
            this.blockRenderer.renderAsItem(Block.BY_ID[item.id]);
        } else {
            if (item.id < 256) {
                GL11.glBindTexture(3553, this.minecraft.textureManager.load("/terrain.png"));
            } else {
                GL11.glBindTexture(3553, this.minecraft.textureManager.load("/gui/items.png"));
            }

            Tesselator var2 = Tesselator.INSTANCE;
            float var3 = (item.getSprite() % 16 * 16 + 0) / 256.0F;
            float var4 = (item.getSprite() % 16 * 16 + 16) / 256.0F;
            float var5 = (item.getSprite() / 16 * 16 + 0) / 256.0F;
            float var6 = (item.getSprite() / 16 * 16 + 16) / 256.0F;
            float var7 = 1.0F;
            float var8 = 0.0F;
            float var9 = 0.3F;
            GL11.glEnable(32826);
            GL11.glTranslatef(-var8, -var9, 0.0F);
            float var10 = 1.5F;
            GL11.glScalef(var10, var10, var10);
            GL11.glRotatef(50.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(335.0F, 0.0F, 0.0F, 1.0F);
            GL11.glTranslatef(-0.9375F, -0.0625F, 0.0F);
            float var11 = 0.0625F;
            var2.begin();
            var2.normal(0.0F, 0.0F, 1.0F);
            var2.vertex(0.0, 0.0, 0.0, var4, var6);
            var2.vertex(var7, 0.0, 0.0, var3, var6);
            var2.vertex(var7, 1.0, 0.0, var3, var5);
            var2.vertex(0.0, 1.0, 0.0, var4, var5);
            var2.end();
            var2.begin();
            var2.normal(0.0F, 0.0F, -1.0F);
            var2.vertex(0.0, 1.0, 0.0F - var11, var4, var5);
            var2.vertex(var7, 1.0, 0.0F - var11, var3, var5);
            var2.vertex(var7, 0.0, 0.0F - var11, var3, var6);
            var2.vertex(0.0, 0.0, 0.0F - var11, var4, var6);
            var2.end();
            var2.begin();
            var2.normal(-1.0F, 0.0F, 0.0F);

            for (int var12 = 0; var12 < 16; var12++) {
                float var13 = var12 / 16.0F;
                float var14 = var4 + (var3 - var4) * var13 - 0.001953125F;
                float var15 = var7 * var13;
                var2.vertex(var15, 0.0, 0.0F - var11, var14, var6);
                var2.vertex(var15, 0.0, 0.0, var14, var6);
                var2.vertex(var15, 1.0, 0.0, var14, var5);
                var2.vertex(var15, 1.0, 0.0F - var11, var14, var5);
            }

            var2.end();
            var2.begin();
            var2.normal(1.0F, 0.0F, 0.0F);

            for (int var16 = 0; var16 < 16; var16++) {
                float var19 = var16 / 16.0F;
                float var22 = var4 + (var3 - var4) * var19 - 0.001953125F;
                float var25 = var7 * var19 + 0.0625F;
                var2.vertex(var25, 1.0, 0.0F - var11, var22, var5);
                var2.vertex(var25, 1.0, 0.0, var22, var5);
                var2.vertex(var25, 0.0, 0.0, var22, var6);
                var2.vertex(var25, 0.0, 0.0F - var11, var22, var6);
            }

            var2.end();
            var2.begin();
            var2.normal(0.0F, 1.0F, 0.0F);

            for (int var17 = 0; var17 < 16; var17++) {
                float var20 = var17 / 16.0F;
                float var23 = var6 + (var5 - var6) * var20 - 0.001953125F;
                float var26 = var7 * var20 + 0.0625F;
                var2.vertex(0.0, var26, 0.0, var4, var23);
                var2.vertex(var7, var26, 0.0, var3, var23);
                var2.vertex(var7, var26, 0.0F - var11, var3, var23);
                var2.vertex(0.0, var26, 0.0F - var11, var4, var23);
            }

            var2.end();
            var2.begin();
            var2.normal(0.0F, -1.0F, 0.0F);

            for (int var18 = 0; var18 < 16; var18++) {
                float var21 = var18 / 16.0F;
                float var24 = var6 + (var5 - var6) * var21 - 0.001953125F;
                float var27 = var7 * var21;
                var2.vertex(var7, var27, 0.0, var3, var24);
                var2.vertex(0.0, var27, 0.0, var4, var24);
                var2.vertex(0.0, var27, 0.0F - var11, var4, var24);
                var2.vertex(var7, var27, 0.0F - var11, var3, var24);
            }

            var2.end();
            GL11.glDisable(32826);
        }

        GL11.glPopMatrix();
    }

    public void renderHand(float tickDelta) {
        float var2 = this.lastHandHeight + (this.handHeight - this.lastHandHeight) * tickDelta;
        ClientPlayerEntity var3 = this.minecraft.player;
        GL11.glPushMatrix();
        GL11.glRotatef(
                var3.lastPitch + (var3.pitch - var3.lastPitch) * tickDelta, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(var3.lastYaw + (var3.yaw - var3.lastYaw) * tickDelta, 0.0F, 1.0F, 0.0F);
        Lighting.turnOn();
        GL11.glPopMatrix();
        float var4 =
                this.minecraft.world.getBrightness(
                        MathHelper.floor(var3.x),
                        MathHelper.floor(var3.y),
                        MathHelper.floor(var3.z));
        GL11.glColor4f(var4, var4, var4, 1.0F);
        if (this.itemInHand != null) {
            GL11.glPushMatrix();
            float var5 = 0.8F;
            float var6 = var3.getAttackAnimationProgress(tickDelta);
            float var7 = MathHelper.sin(var6 * (float) Math.PI);
            float var8 = MathHelper.sin(MathHelper.sqrt(var6) * (float) Math.PI);
            GL11.glTranslatef(
                    -var8 * 0.4F,
                    MathHelper.sin(MathHelper.sqrt(var6) * (float) Math.PI * 2.0F) * 0.2F,
                    -var7 * 0.2F);
            GL11.glTranslatef(0.7F * var5, -0.65F * var5 - (1.0F - var2) * 0.6F, -0.9F * var5);
            GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
            GL11.glEnable(32826);
            var6 = var3.getAttackAnimationProgress(tickDelta);
            var7 = MathHelper.sin(var6 * var6 * (float) Math.PI);
            var8 = MathHelper.sin(MathHelper.sqrt(var6) * (float) Math.PI);
            GL11.glRotatef(-var7 * 20.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-var8 * 20.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(-var8 * 80.0F, 1.0F, 0.0F, 0.0F);
            var6 = 0.4F;
            GL11.glScalef(var6, var6, var6);
            this.render(this.itemInHand);
            GL11.glPopMatrix();
        } else {
            GL11.glPushMatrix();
            float var9 = 0.8F;
            float var12 = var3.getAttackAnimationProgress(tickDelta);
            float var16 = MathHelper.sin(var12 * (float) Math.PI);
            float var20 = MathHelper.sin(MathHelper.sqrt(var12) * (float) Math.PI);
            GL11.glTranslatef(
                    -var20 * 0.3F,
                    MathHelper.sin(MathHelper.sqrt(var12) * (float) Math.PI * 2.0F) * 0.4F,
                    -var16 * 0.4F);
            GL11.glTranslatef(0.8F * var9, -0.75F * var9 - (1.0F - var2) * 0.6F, -0.9F * var9);
            GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
            GL11.glEnable(32826);
            var12 = var3.getAttackAnimationProgress(tickDelta);
            var16 = MathHelper.sin(var12 * var12 * (float) Math.PI);
            var20 = MathHelper.sin(MathHelper.sqrt(var12) * (float) Math.PI);
            GL11.glRotatef(var20 * 70.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-var16 * 20.0F, 0.0F, 0.0F, 1.0F);
            GL11.glBindTexture(
                    3553,
                    this.minecraft.textureManager.loadHttpTexture(
                            this.minecraft.player.skin, this.minecraft.player.getTexture()));
            GL11.glTranslatef(-1.0F, 3.6F, 3.5F);
            GL11.glRotatef(120.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(200.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(-135.0F, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(1.0F, 1.0F, 1.0F);
            GL11.glTranslatef(5.6F, 0.0F, 0.0F);
            EntityRenderer var14 =
                    EntityRenderDispatcher.INSTANCE.getRenderer(this.minecraft.player);
            PlayerRenderer var18 = (PlayerRenderer) var14;
            var20 = 1.0F;
            GL11.glScalef(var20, var20, var20);
            var18.renderRightHand();
            GL11.glPopMatrix();
        }

        GL11.glDisable(32826);
        Lighting.turnOff();
    }

    public void renderScreenEffects(float tickDelta) {
        GL11.glDisable(3008);
        if (this.minecraft.player.onFireTimer > 0) {
            int var2 = this.minecraft.textureManager.load("/terrain.png");
            GL11.glBindTexture(3553, var2);
            this.renderOnFireEffect(tickDelta);
        }

        if (this.minecraft.player.isInWall()) {
            int var7 = MathHelper.floor(this.minecraft.player.x);
            int var3 = MathHelper.floor(this.minecraft.player.y);
            int var4 = MathHelper.floor(this.minecraft.player.z);
            int var5 = this.minecraft.textureManager.load("/terrain.png");
            GL11.glBindTexture(3553, var5);
            int var6 = this.minecraft.world.getBlock(var7, var3, var4);
            if (Block.BY_ID[var6] != null) {
                this.renderInWallEffect(tickDelta, Block.BY_ID[var6].getSprite(2));
            }
        }

        if (this.minecraft.player.isSubmergedIn(Material.WATER)) {
            int var8 = this.minecraft.textureManager.load("/water.png");
            GL11.glBindTexture(3553, var8);
            this.renderInWaterEffect(tickDelta);
        }

        GL11.glEnable(3008);
    }

    private void renderInWallEffect(float tickDelta, int sprite) {
        Tesselator var3 = Tesselator.INSTANCE;
        float var4 = this.minecraft.player.getBrightness(tickDelta);
        var4 = 0.1F;
        GL11.glColor4f(var4, var4, var4, 0.5F);
        GL11.glPushMatrix();
        float var5 = -1.0F;
        float var6 = 1.0F;
        float var7 = -1.0F;
        float var8 = 1.0F;
        float var9 = -0.5F;
        float var10 = 0.0078125F;
        float var11 = sprite % 16 / 256.0F - var10;
        float var12 = (sprite % 16 + 15.99F) / 256.0F + var10;
        float var13 = sprite / 16 / 256.0F - var10;
        float var14 = (sprite / 16 + 15.99F) / 256.0F + var10;
        var3.begin();
        var3.vertex(var5, var7, var9, var12, var14);
        var3.vertex(var6, var7, var9, var11, var14);
        var3.vertex(var6, var8, var9, var11, var13);
        var3.vertex(var5, var8, var9, var12, var13);
        var3.end();
        GL11.glPopMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void renderInWaterEffect(float tickDelta) {
        Tesselator var2 = Tesselator.INSTANCE;
        float var3 = this.minecraft.player.getBrightness(tickDelta);
        GL11.glColor4f(var3, var3, var3, 0.5F);
        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        GL11.glPushMatrix();
        float var4 = 4.0F;
        float var5 = -1.0F;
        float var6 = 1.0F;
        float var7 = -1.0F;
        float var8 = 1.0F;
        float var9 = -0.5F;
        float var10 = -this.minecraft.player.yaw / 64.0F;
        float var11 = this.minecraft.player.pitch / 64.0F;
        var2.begin();
        var2.vertex(var5, var7, var9, var4 + var10, var4 + var11);
        var2.vertex(var6, var7, var9, 0.0F + var10, var4 + var11);
        var2.vertex(var6, var8, var9, 0.0F + var10, 0.0F + var11);
        var2.vertex(var5, var8, var9, var4 + var10, 0.0F + var11);
        var2.end();
        GL11.glPopMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3042);
    }

    private void renderOnFireEffect(float tickDelta) {
        Tesselator var2 = Tesselator.INSTANCE;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.9F);
        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        float var3 = 1.0F;

        for (int var4 = 0; var4 < 2; var4++) {
            GL11.glPushMatrix();
            int var5 = Block.FIRE.sprite + var4 * 16;
            int var6 = (var5 & 15) << 4;
            int var7 = var5 & 240;
            float var8 = var6 / 256.0F;
            float var9 = (var6 + 15.99F) / 256.0F;
            float var10 = var7 / 256.0F;
            float var11 = (var7 + 15.99F) / 256.0F;
            float var12 = (0.0F - var3) / 2.0F;
            float var13 = var12 + var3;
            float var14 = 0.0F - var3 / 2.0F;
            float var15 = var14 + var3;
            float var16 = -0.5F;
            GL11.glTranslatef(-(var4 * 2 - 1) * 0.24F, -0.3F, 0.0F);
            GL11.glRotatef((var4 * 2 - 1) * 10.0F, 0.0F, 1.0F, 0.0F);
            var2.begin();
            var2.vertex(var12, var14, var16, var9, var11);
            var2.vertex(var13, var14, var16, var8, var11);
            var2.vertex(var13, var15, var16, var8, var10);
            var2.vertex(var12, var15, var16, var9, var10);
            var2.end();
            GL11.glPopMatrix();
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3042);
    }

    public void tick() {
        this.lastHandHeight = this.handHeight;
        ClientPlayerEntity var1 = this.minecraft.player;
        ItemStack var2 = var1.inventory.getSelectedItem();
        float var4 = 0.4F;
        float var5 = var2 == this.itemInHand ? 1.0F : 0.0F;
        float var6 = var5 - this.handHeight;
        if (var6 < -var4) {
            var6 = -var4;
        }

        if (var6 > var4) {
            var6 = var4;
        }

        this.handHeight += var6;
        if (this.handHeight < 0.1F) {
            this.itemInHand = var2;
        }
    }

    public void onBlockUsed() {
        this.handHeight = 0.0F;
    }

    public void onItemUsed() {
        this.handHeight = 0.0F;
    }
}
