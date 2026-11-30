package net.minecraft.client.render.entity;

import net.minecraft.block.Block;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

public class FallingBlockRenderer extends EntityRenderer {
    private BlockRenderer blockRenderer = new BlockRenderer();

    public FallingBlockRenderer() {
        this.shadowSize = 0.5F;
    }

    public void render(
            FallingBlockEntity entity,
            double dx,
            double dy,
            double dz,
            float yaw,
            float tickDelta) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        this.bindTexture("/terrain.png");
        Block var10 = Block.BY_ID[entity.block];
        World var11 = entity.getWorld();
        GL11.glDisable(2896);
        this.blockRenderer.tesselateFallingBlock(
                var10,
                var11,
                MathHelper.floor(entity.x),
                MathHelper.floor(entity.y),
                MathHelper.floor(entity.z));
        GL11.glEnable(2896);
        GL11.glPopMatrix();
    }
}
