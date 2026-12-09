package net.grug.minecraft.forge.mixin;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets the test-control channel walk a level's chunk holders, which vanilla keeps protected. */
@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
    @Invoker("getChunks")
    Iterable<ChunkHolder> grug$getChunks();

    /**
     * The sorter every block change's light check goes through before the light engine sees it,
     * which vanilla keeps private. See {@code GrugLightEngineState#grug$hasInboundLightChecks}.
     */
    @Accessor("queueSorter")
    ChunkTaskPriorityQueueSorter grug$queueSorter();
}
