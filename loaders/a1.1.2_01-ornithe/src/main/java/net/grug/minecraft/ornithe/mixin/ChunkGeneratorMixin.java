package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugServerRoots;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.gen.chunk.OverworldChunkGenerator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Runs each mod's {@code generate_chunk} once the game has populated a chunk outside a test run
 * (#2439).
 */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(OverworldChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
    @Shadow private World world;

    @Inject(method = "populateChunk", at = @At("TAIL"))
    private void grug$generateChunk(ChunkSource source, int chunkX, int chunkZ, CallbackInfo info) {
        GrugServerRoots.naturalChunkGenerated(this.world, chunkX, chunkZ);
    }
}
