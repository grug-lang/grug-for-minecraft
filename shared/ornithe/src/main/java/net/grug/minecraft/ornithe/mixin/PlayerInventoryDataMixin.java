package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.GrugStackData;
import net.minecraft.entity.mob.player.PlayerInventory;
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
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(PlayerInventory.class)
public abstract class PlayerInventoryDataMixin {
    @Shadow public ItemStack[] items;

    @Inject(method = "addItem", at = @At("HEAD"), cancellable = true)
    private void grug$addData(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!GrugStackData.has(stack)) {
            return;
        }
        for (int i = 0; i < 36; i++) {
            if (items[i] == null) {
                items[i] = stack.copy();
                items[i].popAnimationTime = 5;
                stack.size = 0;
                cir.setReturnValue(true);
                return;
            }
        }
        cir.setReturnValue(false);
    }
}
