package net.grug.minecraft.ornithe.mixin;

import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The chunk data has half a byte more per block, for the high bits of 12-bit ids (#3196). */
@Mixin(World.class)
public class WorldExtendedIdsServerMixin {

    @ModifyConstant(method = "packChunkData", constant = @Constant(intValue = 5))
    private int grug$halfBytesPerBlock(int halves) {
        return halves + 1;
    }
}
