package net.grug.minecraft.ornithe.mixin;

import net.minecraft.world.chunk.EmptyChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An empty chunk skips the high block bits of 12-bit ids with the rest of its data (#3196). */
@Mixin(EmptyChunk.class)
public class EmptyChunkExtendedIdsClientMixin {

    @Inject(method = "unpackChunkData", at = @At("RETURN"), cancellable = true)
    private void grug$skipHighBlocks(
            byte[] data,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ,
            int size,
            CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(
                cir.getReturnValue() + (maxX - minX) * (maxY - minY) * (maxZ - minZ) / 2);
    }
}
