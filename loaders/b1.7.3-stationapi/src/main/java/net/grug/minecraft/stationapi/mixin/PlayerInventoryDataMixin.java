package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.stationapi.StationApiStacks;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Puts a picked up stack that carries data into an empty slot as it is, because the game would
 * otherwise merge it into a new stack and drop the data (#2439).
 */
@Mixin(PlayerInventory.class)
public abstract class PlayerInventoryDataMixin {
    @Shadow public ItemStack[] main;

    @Inject(method = "addStack", at = @At("HEAD"), cancellable = true)
    private void grug$addData(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!StationApiStacks.hasData(stack)) {
            return;
        }
        for (int i = 0; i < main.length; i++) {
            if (main[i] == null) {
                main[i] = stack.copy();
                main[i].bobbingAnimationTime = 5;
                stack.count = 0;
                cir.setReturnValue(true);
                return;
            }
        }
        cir.setReturnValue(false);
    }
}
