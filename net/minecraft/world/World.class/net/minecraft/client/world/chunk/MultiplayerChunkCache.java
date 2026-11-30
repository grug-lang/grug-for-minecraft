package net.minecraft.client.world.chunk;

import net.minecraft.util.ProgressListener;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MultiplayerChunkCache implements ChunkSource {
    private WorldChunk empty;
    private Map chunksByPos = new HashMap();
    private List chunks = new ArrayList();
    private World world;

    public MultiplayerChunkCache(World world) {
        this.empty = new WorldChunk(world, new byte[32768], 0, 0);
        this.empty.dummy = true;
        this.empty.empty = true;
        this.world = world;
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        MultiplayerChunkCache$ChunkPos var3 = new MultiplayerChunkCache$ChunkPos(chunkX, chunkZ);
        return this.chunksByPos.containsKey(var3);
    }

    public void unloadChunk(int chunkX, int chunkZ) {
        WorldChunk var3 = this.getChunk(chunkX, chunkZ);
        if (!var3.dummy) {
            var3.unload();
        }

        this.chunksByPos.remove(new MultiplayerChunkCache$ChunkPos(chunkX, chunkZ));
        this.chunks.remove(var3);
    }

    public WorldChunk loadChunk(int chunkX, int chunkZ) {
        MultiplayerChunkCache$ChunkPos var3 = new MultiplayerChunkCache$ChunkPos(chunkX, chunkZ);
        byte[] var4 = new byte[32768];
        WorldChunk var5 = new WorldChunk(this.world, var4, chunkX, chunkZ);
        Arrays.fill(var5.skyLight.data, (byte) -1);
        this.chunksByPos.put(var3, var5);
        var5.loaded = true;
        return var5;
    }

    @Override
    public WorldChunk getChunk(int chunkX, int chunkZ) {
        MultiplayerChunkCache$ChunkPos var3 = new MultiplayerChunkCache$ChunkPos(chunkX, chunkZ);
        WorldChunk var4 = (WorldChunk) this.chunksByPos.get(var3);
        return var4 == null ? this.empty : var4;
    }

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

    @Override
    public void populateChunk(ChunkSource source, int chunkX, int chunkZ) {}
}
