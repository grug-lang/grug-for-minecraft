package net.grug.minecraft.ornithe.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.grug.minecraft.ornithe.GrugHighBlocks;
import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * The world's own reads of a block id as one byte (#3196): the random ticks, which read the chunk's
 * array directly, and the metadata change that masks the id.
 */
@Mixin(World.class)
public class WorldExtendedIdsMixin {

    /** Remembers the high bits of the cell the next two table reads are about. */
    @Redirect(
            method = "tickChunks",
            at =
                    @At(
                            value = "FIELD",
                            target = "Lnet/minecraft/world/chunk/WorldChunk;blocks:[B",
                            args = "array=get"))
    private byte grug$randomTickCell(
            byte[] blocks, int cell, @Local WorldChunk chunk, @Share("high") LocalIntRef high) {
        high.set(GrugExtendedIds.high(((GrugHighBlocks) chunk).grug$getHighBlocks(), cell));
        return blocks[cell];
    }

    @Redirect(
            method = "tickChunks",
            at =
                    @At(
                            value = "FIELD",
                            target = "Lnet/minecraft/block/Block;TICKS_RANDOMLY:[Z",
                            args = "array=get"))
    private boolean grug$randomTicks(boolean[] ticks, int low, @Share("high") LocalIntRef high) {
        return ticks[low | high.get()];
    }

    @Redirect(
            method = "tickChunks",
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lnet/minecraft/block/Block;BY_ID:[Lnet/minecraft/block/Block;",
                            args = "array=get"),
            slice =
                    @Slice(
                            from =
                                    @At(
                                            value = "FIELD",
                                            target =
                                                    "Lnet/minecraft/block/Block;TICKS_RANDOMLY:[Z")))
    private Block grug$randomTickBlock(Block[] byId, int low, @Share("high") LocalIntRef high) {
        return byId[low | high.get()];
    }

    @ModifyConstant(method = "setBlockMetadata", constant = @Constant(intValue = 255))
    private int grug$idMask(int mask) {
        return GrugExtendedIds.CAPACITY - 1;
    }
}
