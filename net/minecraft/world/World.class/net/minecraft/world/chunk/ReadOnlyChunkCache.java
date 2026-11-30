package net.minecraft.world.chunk;

import net.minecraft.util.ProgressListener;
import net.minecraft.world.World;
import net.minecraft.world.chunk.storage.ChunkStorage;

import java.io.IOException;

public class ReadOnlyChunkCache implements ChunkSource {
    private WorldChunk[] chunks = new WorldChunk[256];
    private World world;
    private ChunkStorage storage;
    byte[] blocksForNewChunks = new byte[32768];

    public ReadOnlyChunkCache(World world, ChunkStorage storage) {
        this.world = world;
        this.storage = storage;
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        int var3 = chunkX & 15 | (chunkZ & 15) * 16;
        return this.chunks[var3] != null && this.chunks[var3].isAt(chunkX, chunkZ);
    }

    @Override
    public WorldChunk getChunk(int chunkX, int chunkZ) {
        int var3 = chunkX & 15 | (chunkZ & 15) * 16;

        try {
            if (!this.hasChunk(chunkX, chunkZ)) {
                WorldChunk var4 = this.loadChunkFromStorage(chunkX, chunkZ);
                if (var4 == null) {
                    var4 = new WorldChunk(this.world, this.blocksForNewChunks, chunkX, chunkZ);
                    var4.dummy = true;
                    var4.empty = true;
                }

                this.chunks[var3] = var4;
            }

            return this.chunks[var3];
        } catch (Exception var5) {
            var5.printStackTrace();
            return null;
        }
    }

    private synchronized WorldChunk loadChunkFromStorage(int chunkX, int chunkZ) {
        try {
            return this.storage.loadChunk(this.world, chunkX, chunkZ);
        } catch (IOException var4) {
            var4.printStackTrace();
            return null;
        }
    }

    @Override
    public void populateChunk(ChunkSource source, int chunkX, int chunkZ) {}

    @Override
    public boolean save(boolean saveEntities, ProgressListener listener) {
        return true;
    }

    @Override
    public boolean tick() {
        return false;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
