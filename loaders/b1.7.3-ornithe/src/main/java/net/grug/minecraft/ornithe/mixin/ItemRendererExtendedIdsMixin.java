package net.grug.minecraft.ornithe.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.block.Block;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game tells a block's item from any other by an id below 256, which a block above 255 passes
 * too (#3196).
 */
@Mixin(ItemRenderer.class)
public class ItemRendererExtendedIdsMixin {

    @ModifyExpressionValue(
            method = "render(Lnet/minecraft/entity/ItemEntity;DDDFF)V",
            at = @At(value = "CONSTANT", args = "intValue=256"),
            require = 2)
    private int grug$droppedLimit(int limit, @Local ItemStack stack) {
        return GrugExtendedIds.blockIdLimit(Block.BY_ID, stack.id, limit);
    }

    @ModifyExpressionValue(
            method = "renderGuiItem",
            at = @At(value = "CONSTANT", args = "intValue=256"),
            require = 2)
    private int grug$guiLimit(int limit, @Local(argsOnly = true, ordinal = 0) int item) {
        return GrugExtendedIds.blockIdLimit(Block.BY_ID, item, limit);
    }
}
