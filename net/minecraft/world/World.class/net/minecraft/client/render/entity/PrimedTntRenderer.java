package net.minecraft.client.render.entity;

import net.minecraft.block.Block;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.entity.PrimedTntEntity;

import org.lwjgl.opengl.GL11;

public class PrimedTntRenderer extends EntityRenderer {
    private BlockRenderer blockRenderer = new BlockRenderer();

    public PrimedTntRenderer() {
        this.shadowSize = 0.5F;
    }

    public void render(
            PrimedTntEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        if (entity.fuseTimer - tickDelta + 1.0F < 10.0F) {
            float var10 = 1.0F - (entity.fuseTimer - tickDelta + 1.0F) / 10.0F;
            if (var10 < 0.0F) {
                var10 = 0.0F;
            }

            if (var10 > 1.0F) {
                var10 = 1.0F;
            }

            var10 *= var10;
            var10 *= var10;
            float var11 = 1.0F + var10 * 0.3F;
            GL11.glScalef(var11, var11, var11);
        }

        float var14 = (1.0F - (entity.fuseTimer - tickDelta + 1.0F) / 100.0F) * 0.8F;
        this.bindTexture("/terrain.png");
        this.blockRenderer.renderAsItem(Block.TNT);
        if (entity.fuseTimer / 5 % 2 == 0) {
            GL11.glDisable(3553);
            GL11.glDisable(2896);
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 772);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, var14);
            this.blockRenderer.renderAsItem(Block.TNT);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDisable(3042);
            GL11.glEnable(2896);
            GL11.glEnable(3553);
        }

        GL11.glPopMatrix();
    }
}
