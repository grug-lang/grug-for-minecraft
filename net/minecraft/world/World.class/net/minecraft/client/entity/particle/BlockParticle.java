package net.minecraft.client.entity.particle;

import net.minecraft.block.Block;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.world.World;

public class BlockParticle extends Particle {
    public BlockParticle(
            World world,
            double x,
            double y,
            double z,
            double velocityX,
            double velocityY,
            double velocityZ,
            Block block) {
        super(world, x, y, z, velocityX, velocityY, velocityZ);
        this.sprite = block.sprite;
        this.gravity = block.gravity;
        this.red = this.green = this.blue = 0.6F;
        this.size /= 2.0F;
    }

    @Override
    public int getAtlasType() {
        return 1;
    }

    @Override
    public void render(
            Tesselator tesselator,
            float tickDelta,
            float dx,
            float dy,
            float dz,
            float forwards,
            float sideways) {
        float var8 = (this.sprite % 16 + this.offsetU / 4.0F) / 16.0F;
        float var9 = var8 + 0.015609375F;
        float var10 = (this.sprite / 16 + this.offsetV / 4.0F) / 16.0F;
        float var11 = var10 + 0.015609375F;
        float var12 = 0.1F * this.size;
        float var13 = (float) (this.lastX + (this.x - this.lastX) * tickDelta - lerpCameraX);
        float var14 = (float) (this.lastY + (this.y - this.lastY) * tickDelta - lerpCameraY);
        float var15 = (float) (this.lastZ + (this.z - this.lastZ) * tickDelta - lerpCameraZ);
        float var16 = this.getBrightness(tickDelta);
        tesselator.color(var16 * this.red, var16 * this.green, var16 * this.blue);
        tesselator.vertex(
                var13 - dx * var12 - forwards * var12,
                var14 - dy * var12,
                var15 - dz * var12 - sideways * var12,
                var8,
                var11);
        tesselator.vertex(
                var13 - dx * var12 + forwards * var12,
                var14 + dy * var12,
                var15 - dz * var12 + sideways * var12,
                var8,
                var10);
        tesselator.vertex(
                var13 + dx * var12 + forwards * var12,
                var14 + dy * var12,
                var15 + dz * var12 + sideways * var12,
                var9,
                var10);
        tesselator.vertex(
                var13 + dx * var12 - forwards * var12,
                var14 - dy * var12,
                var15 + dz * var12 - sideways * var12,
                var9,
                var11);
    }
}
