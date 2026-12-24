package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.block.Block;
import net.minecraft.stat.Stats;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keeps the statistics right with the longer block table (#3196): a mined block above 255 is
 * counted, and the game's "block ids end here" stays 256, so the items from 256 up keep their
 * statistics.
 */
@Mixin(Stats.class)
public class StatsExtendedIdsMixin {

    @ModifyConstant(
            method = "initBlocksMinedStats",
            constant = @Constant(intValue = 256),
            require = 2)
    private static int grug$minedSize(int size) {
        return GrugExtendedIds.CAPACITY;
    }

    @Redirect(
            method = {"initBlockStats", "initItemStats", "initItemsUsedStats"},
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lnet/minecraft/block/Block;BY_ID:[Lnet/minecraft/block/Block;",
                            args = "array=length"))
    private static int grug$firstItemId(Block[] blocks) {
        return 256;
    }
}
