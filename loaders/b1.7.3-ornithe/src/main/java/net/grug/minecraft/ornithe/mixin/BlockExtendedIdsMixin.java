package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.block.Block;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Sizes the game's per-id block tables for 12-bit ids (#3196). The chunk, save and packet mixins
 * store the bits above the game's one byte.
 */
@Mixin(Block.class)
public class BlockExtendedIdsMixin {

    @ModifyConstant(
            method = "<clinit>",
            constant = @Constant(intValue = 256),
            slice =
                    @Slice(
                            to =
                                    @At(
                                            value = "FIELD",
                                            target =
                                                    "Lnet/minecraft/block/Block;STONE:Lnet/minecraft/block/Block;")),
            require = 8)
    private static int grug$tableSize(int size) {
        return GrugExtendedIds.CAPACITY;
    }
}
