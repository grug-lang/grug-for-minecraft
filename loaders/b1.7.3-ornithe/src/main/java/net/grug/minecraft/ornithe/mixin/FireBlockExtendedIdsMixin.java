package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.block.FireBlock;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Fire keeps how flammable each block id is, so its tables hold 12-bit ids too (#3196). */
@Mixin(FireBlock.class)
public class FireBlockExtendedIdsMixin {

    @ModifyConstant(method = "<init>", constant = @Constant(intValue = 256), require = 2)
    private int grug$tableSize(int size) {
        return GrugExtendedIds.CAPACITY;
    }
}
