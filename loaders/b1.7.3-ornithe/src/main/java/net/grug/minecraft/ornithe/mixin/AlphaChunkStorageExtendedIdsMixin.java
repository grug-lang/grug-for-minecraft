package net.grug.minecraft.ornithe.mixin;

import com.llamalad7.mixinextras.sugar.Local;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.grug.minecraft.ornithe.GrugHighBlocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.storage.AlphaChunkStorage;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Saves the high bits of 12-bit ids as "Add", which only a chunk that has a block above 255 writes,
 * so every other chunk is saved as the game saves it (#3196). Region files use these methods too.
 */
@Mixin(AlphaChunkStorage.class)
public class AlphaChunkStorageExtendedIdsMixin {

    @Inject(method = "saveChunkToNbt", at = @At("TAIL"))
    private static void grug$saveHighBlocks(
            WorldChunk chunk, World world, NbtCompound nbt, CallbackInfo ci) {
        byte[] high = GrugExtendedIds.toSave(((GrugHighBlocks) chunk).grug$getHighBlocks());
        if (high != null) {
            nbt.putByteArray("Add", high);
        }
    }

    /** Before the game rebuilds a missing height map from the blocks. */
    @Inject(
            method = "loadChunkFromNbt",
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lnet/minecraft/world/chunk/WorldChunk;blockMetadata:Lnet/minecraft/world/chunk/ChunkNibbleStorage;",
                            opcode = Opcodes.PUTFIELD,
                            ordinal = 0))
    private static void grug$loadHighBlocks(
            World world,
            NbtCompound nbt,
            CallbackInfoReturnable<WorldChunk> cir,
            @Local WorldChunk chunk) {
        byte[] high = nbt.getByteArray("Add");
        if (high.length == chunk.blocks.length / 2) {
            ((GrugHighBlocks) chunk).grug$setHighBlocks(high);
        }
    }
}
