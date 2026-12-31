package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells a grug block that an arrow stuck in it, which Alpha tells no block (#2439). */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(ArrowEntity.class)
public abstract class ArrowHitMixin extends Entity {
    private ArrowHitMixin(World world) {
        super(world);
    }

    @Shadow private int blockX;
    @Shadow private int blockY;
    @Shadow private int blockZ;
    @Shadow private boolean inGround;
    @Unique private boolean grug$stuck;

    @Inject(method = "tick", at = @At("HEAD"))
    private void grug$before(CallbackInfo ci) {
        grug$stuck = inGround;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void grug$after(CallbackInfo ci) {
        if (inGround && !grug$stuck) {
            GrugBlock.grugShot(world, blockX, blockY, blockZ, onFireTimer > 0);
        }
    }
}
