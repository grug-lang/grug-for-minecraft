package net.minecraft.client.entity.particle;

import net.minecraft.world.World;

public class WaterSplashParticle extends RainSplashParticle {
    public WaterSplashParticle(
            World world, double d, double e, double f, double g, double h, double i) {
        super(world, d, e, f);
        this.gravity = 0.04F;
        this.sprite++;
        if (h == 0.0 && (g != 0.0 || i != 0.0)) {
            this.velocityX = g;
            this.velocityY = h + 0.1;
            this.velocityZ = i;
        }
    }
}
