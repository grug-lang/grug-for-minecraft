package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.world.LightUpdate;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Lets one position emit the light BlockEntity.set_light gave it (#2439): the game reads a block's
 * light from a table by id, so the read is raised to the position's own.
 */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(LightUpdate.class)
public abstract class LightUpdateOutputsMixin {
    /** The light the block at the position read last was given. */
    @Unique private int grug$light;

    @Redirect(
            method = "run",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getBlock(III)I"))
    private int grug$position(World world, int x, int y, int z) {
        int id = world.getBlock(x, y, z);
        grug$light = GrugBlockEntity.lightAt(world, x, y, z, id);
        return id;
    }

    @Redirect(
            method = "run",
            at =
                    @At(
                            value = "FIELD",
                            target = "Lnet/minecraft/block/Block;LIGHT:[I",
                            args = "array=get"))
    private int grug$emitted(int[] light, int id) {
        return Math.max(light[id], grug$light);
    }
}
