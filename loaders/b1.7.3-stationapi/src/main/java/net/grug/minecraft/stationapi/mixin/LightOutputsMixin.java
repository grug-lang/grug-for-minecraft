package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.stationapi.block.entity.GrugBlockEntity;
import net.minecraft.world.World;
import net.minecraft.world.chunk.light.LightUpdate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Lets one position emit the light BlockEntity.set_light gave it (#2439). The emission local is
 * raised where it is read rather than where it is stored, because StationAPI replaces the stored
 * value with the block state's own, and the order of two changes to one store is not ours to pick.
 */
@Mixin(LightUpdate.class)
public abstract class LightOutputsMixin {
    /** The light the block at the position read last was given. */
    @Unique private int grug$light;

    @Redirect(
            method = "updateLight(Lnet/minecraft/world/World;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getBlockId(III)I"))
    private int grug$position(World world, int x, int y, int z) {
        int id = world.getBlockId(x, y, z);
        grug$light = GrugBlockEntity.lightAt(world, x, y, z, id);
        return id;
    }

    @ModifyVariable(
            method = "updateLight(Lnet/minecraft/world/World;)V",
            at = @At("LOAD"),
            index = 20)
    private int grug$emitted(int emitted) {
        return Math.max(emitted, grug$light);
    }
}
