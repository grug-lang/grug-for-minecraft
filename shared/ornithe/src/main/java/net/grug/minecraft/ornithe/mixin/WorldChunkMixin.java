package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Map;

/**
 * Creates a grug block entity's grug entity the moment the game registers it with a world and sets
 * its position, which is what 1.20.6's {@code onLoad} means. Beta and Alpha have no callback on the
 * block entity itself, so this reaches the two places the game assigns the world and the
 * coordinates: {@code setBlockEntityAt} for a block that is placed into a loaded chunk, and {@code
 * load} for one that comes back with its chunk.
 *
 * <p>The two are split because {@code setBlockEntityAt} also runs while a chunk is being read from
 * disk, before that chunk is in the world, and the grug entity cannot be created then: it resolves
 * its own block through the world, which would load the chunk again. {@code loaded} is false during
 * that read and true once the chunk is in the world, so the placement path is the one that inits,
 * and the chunk path inits at the end of {@code load}, by which point the chunk is reachable.
 *
 * <p>A chunk unload destroys the entity, so it does not outlive the block entity it was created
 * for: Alpha's unload does not remove its block entities, so without this a chunk that unloads
 * leaves a grug entity pointing at a block entity the game has dropped, which the next hot reload
 * reads members from and crashes on.
 *
 * <p>A joined client is told only that a block changed, and this chunk skips the gone block's own
 * removal for a remote world, so the block's tile outlives it and the game hands it to whatever is
 * placed at the position next. A block placed where another stood therefore takes the gone one's
 * tile, its grug entity and the data that entity holds, so a later test's pipe inherited an earlier
 * pipe's travelling item and drew it (#2086). The tile is dropped here, at the change to another
 * block, together with the data this client last received for the position, so the next block
 * starts from nothing. A change of the block's metadata alone keeps the tile, because it is still
 * the same block.
 */
@Mixin(WorldChunk.class)
public abstract class WorldChunkMixin {

    @Shadow public boolean loaded;

    @Shadow public World world;

    @Shadow @Final public int chunkX;

    @Shadow @Final public int chunkZ;

    @Shadow public Map<?, ?> blockEntities;

    @Shadow
    public abstract int getBlockAt(int x, int y, int z);

    @Shadow
    public abstract void removeBlockEntityAt(int x, int y, int z);

    @Inject(method = "setBlockWithMetadataAt", at = @At("HEAD"))
    private void grug$forgetTheBlockThatWent(
            int x, int y, int z, int block, int metadata, CallbackInfoReturnable<Boolean> cir) {
        if (world == null || !world.isMultiplayer) {
            return;
        }
        int went = getBlockAt(x, y, z);
        if (went == 0 || went == block || !(Block.BY_ID[went] instanceof GrugBlock)) {
            return;
        }
        GrugBlockEntity.forgetReceivedData(world, chunkX * 16 + x, y, chunkZ * 16 + z);
        BlockEntity tile = (BlockEntity) blockEntities.get(new BlockPos(x, y, z));
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).destroyGrugEntity();
        }
        removeBlockEntityAt(x, y, z);
    }

    @Inject(method = "setBlockEntityAt", at = @At("RETURN"))
    private void grug$initOnPlacement(
            int x, int y, int z, BlockEntity blockEntity, CallbackInfo ci) {
        if (loaded && blockEntity instanceof GrugBlockEntity) {
            GrugBlockEntity grugBlockEntity = (GrugBlockEntity) blockEntity;
            grugBlockEntity.onRegistered();
        }
    }

    @Inject(method = "load", at = @At("RETURN"))
    private void grug$initOnChunkLoad(CallbackInfo ci) {
        // A snapshot, because an init() that places a block in this chunk adds to the map.
        for (Object blockEntity : new ArrayList<>(blockEntities.values())) {
            if (blockEntity instanceof GrugBlockEntity) {
                GrugBlockEntity grugBlockEntity = (GrugBlockEntity) blockEntity;
                grugBlockEntity.onRegistered();
            }
        }
    }

    @Inject(method = "unload", at = @At("RETURN"))
    private void grug$destroyOnChunkUnload(CallbackInfo ci) {
        for (Object blockEntity : blockEntities.values()) {
            if (blockEntity instanceof GrugBlockEntity) {
                GrugBlockEntity grugBlockEntity = (GrugBlockEntity) blockEntity;
                grugBlockEntity.destroyGrugEntity();
            }
        }
    }
}
