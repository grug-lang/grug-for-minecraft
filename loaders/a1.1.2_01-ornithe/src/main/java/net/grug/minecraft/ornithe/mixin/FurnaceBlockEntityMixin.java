package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.OrnitheStacksImpl;
import net.minecraft.block.entity.FurnaceBlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Answers the furnace's recipe lookup with what add_smelting_recipe added (#2899). */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(FurnaceBlockEntity.class)
public abstract class FurnaceBlockEntityMixin {
    @Inject(method = "getResult", at = @At("HEAD"), cancellable = true)
    private void grug$addedResult(int inputId, CallbackInfoReturnable<Integer> info) {
        Integer added = OrnitheStacksImpl.ADDED_SMELTING.get(inputId);
        if (added != null) info.setReturnValue(added);
    }
}
