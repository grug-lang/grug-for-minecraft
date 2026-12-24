package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.grug.minecraft.ornithe.GrugHighBlocks;
import net.minecraft.block.Block;
import net.minecraft.world.chunk.WorldChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The client's half of the chunk data of 12-bit ids (#3196). */
@Mixin(WorldChunk.class)
public abstract class WorldChunkExtendedIdsClientMixin {
    @Shadow public byte[] blocks;
    @Shadow public byte[] heightMap;
    @Shadow public int lowestHeight;
    @Shadow public boolean dirty;

    /**
     * @reason ids above 255 (#3196) @author grug
     */
    @Overwrite
    public void populateHeightMapOnly() {
        byte[] high = ((GrugHighBlocks) this).grug$getHighBlocks();
        int lowest = 127;

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int height = 127;
                int column = x << 11 | z << 7;

                while (height > 0
                        && Block.OPACITIES[GrugExtendedIds.id(blocks, high, column + height - 1)]
                                == 0) {
                    height--;
                }

                heightMap[z << 4 | x] = (byte) height;
                if (height < lowest) {
                    lowest = height;
                }
            }
        }

        lowestHeight = lowest;
        dirty = true;
    }

    /** Reads the high bits, which the server's chunk data carries after the sky light. */
    @Inject(method = "unpackChunkData", at = @At("RETURN"), cancellable = true)
    private void grug$unpackHighBlocks(
            byte[] data,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ,
            int size,
            CallbackInfoReturnable<Integer> cir) {
        int offset = cir.getReturnValue();
        GrugHighBlocks chunk = (GrugHighBlocks) this;
        chunk.grug$setHighBlocks(
                GrugExtendedIds.unpack(
                        chunk.grug$getHighBlocks(),
                        blocks.length,
                        data,
                        offset,
                        minX,
                        minY,
                        minZ,
                        maxX,
                        maxY,
                        maxZ));
        // The game built the height map before the high bits were there.
        populateHeightMapOnly();
        cir.setReturnValue(offset + (maxX - minX) * (maxZ - minZ) * ((maxY - minY) / 2));
    }
}
