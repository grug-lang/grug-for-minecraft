package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.core.GrugStaleBlockEntity;
import net.grug.minecraft.stationapi.block.GrugBlock;
import net.grug.minecraft.stationapi.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.modificationstation.stationapi.api.block.BlockState;
import net.modificationstation.stationapi.impl.world.chunk.FlattenedChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Drops the tile of a block a joined client's world replaced, together with the data this client
 * last received for the position (#2086). A remote world skips the gone block's own removal, so the
 * tile outlives its block and the game hands it, its grug entity and the data that entity holds to
 * whatever is placed there next: a later test's pipe inherited an earlier pipe's travelling item
 * that way and drew it. A change of the block's metadata alone keeps the tile, because it is still
 * the same block.
 *
 * <p>StationAPI replaces every chunk with its own {@code FlattenedChunk}, which overrides {@code
 * setBlock} and never calls the vanilla method that removes a block's tile; its client also turns a
 * block update into {@code setBlockState} rather than {@code setBlock}. Both overloads of {@code
 * setBlockState} are hooked, because a change reaches one of them whichever path it took.
 *
 * <p>The hook sits at the section write, not at the method's head, because the change it describes
 * is not the one the call asked for until then: a {@code BlockSetEvent} listener can cancel the
 * change or replace its state, the section lookup can answer null, and a {@code BeforeRemoved}
 * listener can cancel it. Dropping the tile before those decisions would forget the data of a tile
 * that stays, and would drop the arriving block's own tile when a later listener rewrites the
 * change to another block. At the section write the old block is still the one the chunk reports,
 * and the state this mixin reads is the one the call writes, override included, so the guard sees
 * the pair the change actually replaces.
 *
 * <p>The chunk's own fields are read through a {@code Chunk} cast rather than shadowed: this
 * mixin's target is not a game class, so in a jar without a refmap a shadow of a field that the
 * target inherits is not resolved, and the mixin fails to apply.
 */
@Mixin(FlattenedChunk.class)
public abstract class FlattenedChunkMixin {

    @Inject(
            method =
                    "setBlockState(IIILnet/modificationstation/stationapi/api/block/BlockState;I)"
                            + "Lnet/modificationstation/stationapi/api/block/BlockState;",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/modificationstation/stationapi/impl/world/chunk/"
                                        + "ChunkSection;setBlockState(IIILnet/modificationstation/"
                                        + "stationapi/api/block/BlockState;)"
                                        + "Lnet/modificationstation/stationapi/api/block/BlockState;",
                            shift = At.Shift.BEFORE))
    private void grug$forgetTheBlockThatWent(
            int localX,
            int y,
            int localZ,
            BlockState state,
            int flags,
            CallbackInfoReturnable<BlockState> cir) {
        grug$dropTheTileOfTheGoneBlock(localX, y, localZ, state.getBlock());
    }

    @Inject(
            method =
                    "setBlockState(IIILnet/modificationstation/stationapi/api/block/BlockState;)"
                            + "Lnet/modificationstation/stationapi/api/block/BlockState;",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/modificationstation/stationapi/impl/world/chunk/"
                                        + "ChunkSection;setBlockState(IIILnet/modificationstation/"
                                        + "stationapi/api/block/BlockState;)"
                                        + "Lnet/modificationstation/stationapi/api/block/BlockState;",
                            shift = At.Shift.BEFORE))
    private void grug$forgetTheBlockThatWentWithoutFlags(
            int localX,
            int y,
            int localZ,
            BlockState state,
            CallbackInfoReturnable<BlockState> cir) {
        grug$dropTheTileOfTheGoneBlock(localX, y, localZ, state.getBlock());
    }

    private void grug$dropTheTileOfTheGoneBlock(int localX, int y, int localZ, Block arriving) {
        Chunk self = (Chunk) (Object) this;
        World world = self.world;
        if (world == null) return;
        int went = self.getBlockId(localX, y, localZ);
        if (went <= 0 || went >= Block.BLOCKS.length) return;
        boolean wentIsGrugBlock = Block.BLOCKS[went] instanceof GrugBlock;
        if (!GrugStaleBlockEntity.shouldForgetOnBlockChange(
                world.isRemote, wentIsGrugBlock, Block.BLOCKS[went] == arriving)) {
            return;
        }
        GrugBlockEntity.forgetReceivedData(world, self.x * 16 + localX, y, self.z * 16 + localZ);
        BlockEntity tile = (BlockEntity) self.blockEntities.get(new BlockPos(localX, y, localZ));
        if (tile instanceof GrugBlockEntity grugBlockEntity) {
            grugBlockEntity.destroyGrugEntity();
        }
        self.removeBlockEntityAt(localX, y, localZ);
    }
}
