package net.minecraft.client.entity.particle;

import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.world.World;

public class FlameParticle extends Particle {
    private float initialSize;

    public FlameParticle(World world, double d, double e, double f, double g, double h, double i) {
        super(world, d, e, f, g, h, i);
        this.velocityX = this.velocityX * 0.01F + g;
        this.velocityY = this.velocityY * 0.01F + h;
        this.velocityZ = this.velocityZ * 0.01F + i;
        d += (this.random.nextFloat() - this.random.nextFloat()) * 0.05F;
        e += (this.random.nextFloat() - this.random.nextFloat()) * 0.05F;
        f += (this.random.nextFloat() - this.random.nextFloat()) * 0.05F;
        this.initialSize = this.size;
        this.red = this.green = this.blue = 1.0F;
        this.lifetime = (int) (8.0 / (Math.random() * 0.8 + 0.2)) + 4;
        this.noClip = true;
        this.sprite = 48;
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
        float var8 = (this.age + tickDelta) / this.lifetime;
        this.size = this.initialSize * (1.0F - var8 * var8 * 0.5F);
        super.render(tesselator, tickDelta, dx, dy, dz, forwards, sideways);
    }

    @Override
    public float getBrightness(float tickDelta) {
        float var2 = (this.age + tickDelta) / this.lifetime;
        if (var2 < 0.0F) {
            var2 = 0.0F;
        }

        if (var2 > 1.0F) {
            var2 = 1.0F;
        }

        float var3 = super.getBrightness(tickDelta);
        return var3 * var2 + (1.0F - var2);
    }

    @Override
    public void tick() {
        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;
        if (this.age++ >= this.lifetime) {
            this.remove();
        }

        this.move(this.velocityX, this.velocityY, this.velocityZ);
        this.velocityX *= 0.96F;
        this.velocityY *= 0.96F;
        this.velocityZ *= 0.96F;
        if (this.onGround) {
            this.velocityX *= 0.7F;
            this.velocityZ *= 0.7F;
        }
    }
}
