package net.grug.minecraft.ornithe.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.block.Block;
import net.minecraft.client.render.entity.PlayerRenderer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game tells a block's item from any other by an id below 256, which a block above 255 passes
 * too (#3196).
 */
@Mixin(PlayerRenderer.class)
public class PlayerRendererExtendedIdsMixin {

    /** The helmet. */
    @ModifyExpressionValue(
            method = "renderMore",
            at = @At(value = "CONSTANT", args = "intValue=256", ordinal = 0))
    private int grug$helmetLimit(int limit, @Local(index = 3) ItemStack helmet) {
        return GrugExtendedIds.blockIdLimit(Block.BY_ID, helmet.id, limit);
    }

    /** The held item. */
    @ModifyExpressionValue(
            method = "renderMore",
            at = @At(value = "CONSTANT", args = "intValue=256", ordinal = 1))
    private int grug$heldLimit(int limit, @Local(index = 4) ItemStack held) {
        return GrugExtendedIds.blockIdLimit(Block.BY_ID, held.id, limit);
    }
}
