package net.minecraft.client.entity.particle;

import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.world.World;

public class ExplosionParticle extends Particle {
    public ExplosionParticle(
            World world, double d, double e, double f, double g, double h, double i) {
        super(world, d, e, f, g, h, i);
        this.velocityX = g + (float) (Math.random() * 2.0 - 1.0) * 0.05F;
        this.velocityY = h + (float) (Math.random() * 2.0 - 1.0) * 0.05F;
        this.velocityZ = i + (float) (Math.random() * 2.0 - 1.0) * 0.05F;
        this.red = this.green = this.blue = this.random.nextFloat() * 0.3F + 0.7F;
        this.size = this.random.nextFloat() * this.random.nextFloat() * 6.0F + 1.0F;
        this.lifetime = (int) (16.0 / (this.random.nextFloat() * 0.8 + 0.2)) + 2;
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
        this.velocityY += 0.004;
        this.move(this.velocityX, this.velocityY, this.velocityZ);
        this.velocityX *= 0.9F;
        this.velocityY *= 0.9F;
        this.velocityZ *= 0.9F;
        if (this.onGround) {
            this.velocityX *= 0.7F;
            this.velocityZ *= 0.7F;
        }
    }
}
