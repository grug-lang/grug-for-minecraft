package net.minecraft.client.render.entity;

import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.item.Item;

import org.lwjgl.opengl.GL11;

public class SnowballRenderer extends EntityRenderer {
    public void render(
            SnowballEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glEnable(32826);
        GL11.glScalef(0.5F, 0.5F, 0.5F);
        int var10 = Item.SNOWBALL.getSprite(null);
        this.bindTexture("/gui/items.png");
        Tesselator var11 = Tesselator.INSTANCE;
        float var12 = (var10 % 16 * 16 + 0) / 256.0F;
        float var13 = (var10 % 16 * 16 + 16) / 256.0F;
        float var14 = (var10 / 16 * 16 + 0) / 256.0F;
        float var15 = (var10 / 16 * 16 + 16) / 256.0F;
        float var16 = 1.0F;
        float var17 = 0.5F;
        float var18 = 0.25F;
        GL11.glRotatef(180.0F - this.dispatcher.cameraYaw, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-this.dispatcher.cameraPitch, 1.0F, 0.0F, 0.0F);
        var11.begin();
        var11.normal(0.0F, 1.0F, 0.0F);
        var11.vertex(0.0F - var17, 0.0F - var18, 0.0, var12, var15);
        var11.vertex(var16 - var17, 0.0F - var18, 0.0, var13, var15);
        var11.vertex(var16 - var17, 1.0F - var18, 0.0, var13, var14);
        var11.vertex(0.0F - var17, 1.0F - var18, 0.0, var12, var14);
        var11.end();
        GL11.glDisable(32826);
        GL11.glPopMatrix();
    }
}
