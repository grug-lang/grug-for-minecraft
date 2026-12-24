package net.grug.minecraft.ornithe.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.block.Block;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game tells a block's item from any other by an id below 256, which a block above 255 passes
 * too (#3196).
 */
@Mixin(FurnaceBlockEntity.class)
public class FurnaceBlockEntityExtendedIdsMixin {

    @ModifyExpressionValue(
            method = "getFuelTime",
            at = @At(value = "CONSTANT", args = "intValue=256"))
    private int grug$blockLimit(int limit, @Local(argsOnly = true) ItemStack stack) {
        return GrugExtendedIds.blockIdLimit(Block.BY_ID, stack.id, limit);
    }
}
