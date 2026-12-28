package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The world's side of BlockEntity.set_redstone_output (#2439). */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(World.class)
public abstract class WorldOutputsMixin {
    /** A block with a signal of its own is read directly, even when it is a full cube. */
    @Inject(method = "isSolidBlock", at = @At("HEAD"), cancellable = true)
    private void grug$emitting(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (GrugBlockEntity.emitsAt((World) (Object) this, x, y, z)) {
            cir.setReturnValue(false);
        }
    }
}
