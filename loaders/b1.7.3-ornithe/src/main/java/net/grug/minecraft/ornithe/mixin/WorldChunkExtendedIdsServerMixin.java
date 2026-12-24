package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.grug.minecraft.ornithe.GrugHighBlocks;
import net.minecraft.world.chunk.WorldChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The server's half of the chunk data of 12-bit ids (#3196). */
@Mixin(WorldChunk.class)
public class WorldChunkExtendedIdsServerMixin {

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
        cir.setReturnValue(
                GrugExtendedIds.pack(
                        ((GrugHighBlocks) this).grug$getHighBlocks(),
                        data,
                        cir.getReturnValue(),
                        minX,
                        minY,
                        minZ,
                        maxX,
                        maxY,
                        maxZ));
    }
}
