package net.minecraft.world.chunk;

import net.minecraft.util.ProgressListener;

public interface ChunkSource {
    boolean hasChunk(int chunkX, int chunkZ);

    WorldChunk getChunk(int chunkX, int chunkZ);

    void populateChunk(ChunkSource source, int chunkX, int chunkZ);

    boolean save(boolean saveEntities, ProgressListener listener);

    boolean tick();

    boolean shouldSave();
}
