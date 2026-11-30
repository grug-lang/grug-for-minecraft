package net.minecraft.client.entity.particle;

import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.world.World;

public class RedstoneParticle extends Particle {
    float initialSize;

    public RedstoneParticle(World world, double x, double y, double z) {
        this(world, x, y, z, 1.0F);
    }

    public RedstoneParticle(World world, double x, double y, double z, float scale) {
        super(world, x, y, z, 0.0, 0.0, 0.0);
        this.velocityX *= 0.1F;
        this.velocityY *= 0.1F;
        this.velocityZ *= 0.1F;
        this.red = (float) (Math.random() * 0.3F) + 0.7F;
        this.green = this.blue = (float) (Math.random() * 0.1F);
        this.size *= 0.75F;
        this.size *= scale;
        this.initialSize = this.size;
        this.lifetime = (int) (8.0 / (Math.random() * 0.8 + 0.2));
        this.lifetime = (int) (this.lifetime * scale);
        this.noClip = false;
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
        float var8 = (this.age + tickDelta) / this.lifetime * 32.0F;
        if (var8 < 0.0F) {
            var8 = 0.0F;
        }

        if (var8 > 1.0F) {
            var8 = 1.0F;
        }

        this.size = this.initialSize * var8;
        super.render(tesselator, tickDelta, dx, dy, dz, forwards, sideways);
    }

    @Override
    public void tick() {
        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;
        if (this.age++ >= this.lifetime) {
            this.remove();
        }

        this.sprite = 7 - this.age * 8 / this.lifetime;
        this.move(this.velocityX, this.velocityY, this.velocityZ);
        if (this.y == this.lastY) {
            this.velocityX *= 1.1;
            this.velocityZ *= 1.1;
        }

        this.velocityX *= 0.96F;
        this.velocityY *= 0.96F;
        this.velocityZ *= 0.96F;
        if (this.onGround) {
            this.velocityX *= 0.7F;
            this.velocityZ *= 0.7F;
        }
    }
}
