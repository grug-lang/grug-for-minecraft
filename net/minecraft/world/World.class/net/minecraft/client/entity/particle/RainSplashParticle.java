package net.minecraft.client.entity.particle;

import net.minecraft.block.LiquidBlock;
import net.minecraft.block.material.Material;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class RainSplashParticle extends Particle {
    public RainSplashParticle(World world, double x, double y, double z) {
        super(world, x, y, z, 0.0, 0.0, 0.0);
        this.velocityX *= 0.3F;
        this.velocityY = (float) Math.random() * 0.2F + 0.1F;
        this.velocityZ *= 0.3F;
        this.red = 1.0F;
        this.green = 1.0F;
        this.blue = 1.0F;
        this.sprite = 19 + this.random.nextInt(4);
        this.setSize(0.01F, 0.01F);
        this.gravity = 0.06F;
        this.lifetime = (int) (8.0 / (Math.random() * 0.8 + 0.2));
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
        this.velocityY = this.velocityY - this.gravity;
        this.move(this.velocityX, this.velocityY, this.velocityZ);
        this.velocityX *= 0.98F;
        this.velocityY *= 0.98F;
        this.velocityZ *= 0.98F;
        if (this.lifetime-- <= 0) {
            this.remove();
        }

        if (this.onGround) {
            if (Math.random() < 0.5) {
                this.remove();
            }

            this.velocityX *= 0.7F;
            this.velocityZ *= 0.7F;
        }

        Material var1 =
                this.world.getMaterial(
                        MathHelper.floor(this.x),
                        MathHelper.floor(this.y),
                        MathHelper.floor(this.z));
        if (var1.isLiquid() || var1.isSolid()) {
            double var2 =
                    MathHelper.floor(this.y)
                            + 1
                            - LiquidBlock.getHeightLoss(
                                    this.world.getBlockMetadata(
                                            MathHelper.floor(this.x),
                                            MathHelper.floor(this.y),
                                            MathHelper.floor(this.z)));
            if (this.y < var2) {
                this.remove();
            }
        }
    }
}
