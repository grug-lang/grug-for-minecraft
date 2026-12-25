package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;
import net.minecraft.client.entity.particle.RedstoneParticle;
import net.minecraft.world.World;

/** Redstone dust of a mod's own colour, which the game's "reddust" name cannot ask for. */
@GrugGenerated("a CI client drops the particle, so no test reaches it")
public final class GrugDustParticle extends RedstoneParticle {
    private GrugDustParticle(World world, double x, double y, double z, int rgb) {
        super(world, x, y, z);
        red = ((rgb >> 16) & 0xFF) / 255.0F;
        green = ((rgb >> 8) & 0xFF) / 255.0F;
        blue = (rgb & 0xFF) / 255.0F;
    }

    public static void spawn(World world, double x, double y, double z, int rgb) {
        MinecraftInstance.get().particleManager.add(new GrugDustParticle(world, x, y, z, rgb));
    }
}
