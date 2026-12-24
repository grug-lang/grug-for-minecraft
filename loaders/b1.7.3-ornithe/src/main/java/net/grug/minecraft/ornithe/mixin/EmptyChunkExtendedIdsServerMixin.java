package net.grug.minecraft.ornithe.mixin;

import net.minecraft.world.chunk.EmptyChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An empty chunk sends zeros for the high block bits of 12-bit ids (#3196). */
@Mixin(EmptyChunk.class)
public class EmptyChunkExtendedIdsServerMixin {

    @Inject(method = "packChunkData", at = @At("RETURN"), cancellable = true)
    private void grug$packHighBlocks(
            byte[] data,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ,
            int size,
            CallbackInfoReturnable<Integer> cir) {
        int length = (maxX - minX) * (maxY - minY) * (maxZ - minZ) / 2;
        int offset = size + cir.getReturnValue();
        java.util.Arrays.fill(data, offset, offset + length, (byte) 0);
        cir.setReturnValue(cir.getReturnValue() + length);
    }
}
