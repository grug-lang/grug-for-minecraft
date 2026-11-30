package net.minecraft.world.chunk;

import net.minecraft.util.ProgressListener;
import net.minecraft.world.World;
import net.minecraft.world.chunk.storage.ChunkStorage;

import java.io.IOException;

public class ChunkCache implements ChunkSource {
    private WorldChunk empty;
    private ChunkSource generator;
    private ChunkStorage storage;
    private WorldChunk[] chunks = new WorldChunk[1024];
    private World world;
    int cachedChunkX = -999999999;
    int cachedChunkZ = -999999999;
    private WorldChunk cachedChunk;

    public ChunkCache(World world, ChunkStorage storage, ChunkSource generator) {
        this.empty = new WorldChunk(world, new byte[32768], 0, 0);
        this.empty.dummy = true;
        this.empty.empty = true;
        this.world = world;
        this.storage = storage;
        this.generator = generator;
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        if (chunkX == this.cachedChunkX
                && chunkZ == this.cachedChunkZ
                && this.cachedChunk != null) {
            return true;
        } else {
            int var3 = chunkX & 31;
            int var4 = chunkZ & 31;
            int var5 = var3 + var4 * 32;
            return this.chunks[var5] != null
                    && (this.chunks[var5] == this.empty || this.chunks[var5].isAt(chunkX, chunkZ));
        }
    }

    @Override
    public WorldChunk getChunk(int chunkX, int chunkZ) {
        if (chunkX == this.cachedChunkX
                && chunkZ == this.cachedChunkZ
                && this.cachedChunk != null) {
            return this.cachedChunk;
        } else {
            int var3 = chunkX & 31;
            int var4 = chunkZ & 31;
            int var5 = var3 + var4 * 32;
            if (!this.hasChunk(chunkX, chunkZ)) {
                if (this.chunks[var5] != null) {
                    this.chunks[var5].unload();
                    this.saveChunk(this.chunks[var5]);
                    this.saveEntities(this.chunks[var5]);
                }

                WorldChunk var6 = this.loadChunkFromStorage(chunkX, chunkZ);
                if (var6 == null) {
                    if (this.generator == null) {
                        var6 = this.empty;
                    } else {
                        var6 = this.generator.getChunk(chunkX, chunkZ);
                    }
                }

                this.chunks[var5] = var6;
                if (this.chunks[var5] != null) {
                    this.chunks[var5].load();
                }

                if (!this.chunks[var5].terrainPopulated
                        && this.hasChunk(chunkX + 1, chunkZ + 1)
                        && this.hasChunk(chunkX, chunkZ + 1)
                        && this.hasChunk(chunkX + 1, chunkZ)) {
                    this.populateChunk(this, chunkX, chunkZ);
                }

                if (this.hasChunk(chunkX - 1, chunkZ)
                        && !this.getChunk(chunkX - 1, chunkZ).terrainPopulated
                        && this.hasChunk(chunkX - 1, chunkZ + 1)
                        && this.hasChunk(chunkX, chunkZ + 1)
                        && this.hasChunk(chunkX - 1, chunkZ)) {
                    this.populateChunk(this, chunkX - 1, chunkZ);
                }

                if (this.hasChunk(chunkX, chunkZ - 1)
                        && !this.getChunk(chunkX, chunkZ - 1).terrainPopulated
                        && this.hasChunk(chunkX + 1, chunkZ - 1)
                        && this.hasChunk(chunkX, chunkZ - 1)
                        && this.hasChunk(chunkX + 1, chunkZ)) {
                    this.populateChunk(this, chunkX, chunkZ - 1);
                }

                if (this.hasChunk(chunkX - 1, chunkZ - 1)
                        && !this.getChunk(chunkX - 1, chunkZ - 1).terrainPopulated
                        && this.hasChunk(chunkX - 1, chunkZ - 1)
                        && this.hasChunk(chunkX, chunkZ - 1)
                        && this.hasChunk(chunkX - 1, chunkZ)) {
                    this.populateChunk(this, chunkX - 1, chunkZ - 1);
                }
            }

            this.cachedChunkX = chunkX;
            this.cachedChunkZ = chunkZ;
            this.cachedChunk = this.chunks[var5];
            return this.chunks[var5];
        }
    }

    private WorldChunk loadChunkFromStorage(int chunkX, int chunkZ) {
        if (this.storage == null) {
            return null;
        } else {
            try {
                WorldChunk var3 = this.storage.loadChunk(this.world, chunkX, chunkZ);
                if (var3 != null) {
                    var3.lastSaveTime = this.world.ticks;
                }

                return var3;
            } catch (Exception var4) {
                var4.printStackTrace();
                return null;
            }
        }
    }

    private void saveEntities(WorldChunk chunk) {
        if (this.storage != null) {
            try {
                this.storage.saveEntities(this.world, chunk);
            } catch (Exception var3) {
                var3.printStackTrace();
            }
        }
    }

    private void saveChunk(WorldChunk chunk) {
        if (this.storage != null) {
            try {
                chunk.lastSaveTime = this.world.ticks;
                this.storage.saveChunk(this.world, chunk);
            } catch (IOException var3) {
                var3.printStackTrace();
            }
        }
    }

    @Override
    public void populateChunk(ChunkSource source, int chunkX, int chunkZ) {
        WorldChunk var4 = this.getChunk(chunkX, chunkZ);
        if (!var4.terrainPopulated) {
            var4.terrainPopulated = true;
            if (this.generator != null) {
                this.generator.populateChunk(source, chunkX, chunkZ);
                var4.markDirty();
            }
        }
    }

    @Override
    public boolean save(boolean saveEntities, ProgressListener listener) {
        int var3 = 0;
        int var4 = 0;
        if (listener != null) {
            for (int var5 = 0; var5 < this.chunks.length; var5++) {
                if (this.chunks[var5] != null && this.chunks[var5].shouldSave(saveEntities)) {
                    var4++;
                }
            }
        }

        int var7 = 0;

        for (int var6 = 0; var6 < this.chunks.length; var6++) {
            if (this.chunks[var6] != null) {
                if (saveEntities && !this.chunks[var6].empty) {
                    this.saveEntities(this.chunks[var6]);
                }

                if (this.chunks[var6].shouldSave(saveEntities)) {
                    this.saveChunk(this.chunks[var6]);
                    this.chunks[var6].dirty = false;
                    if (++var3 == 2 && !saveEntities) {
                        return false;
                    }

                    if (listener != null) {
                        if (++var7 % 10 == 0) {
                            listener.progressStagePercentage(var7 * 100 / var4);
                        }
                    }
                }
            }
        }

        if (saveEntities) {
            if (this.storage == null) {
                return true;
            }

            this.storage.flush();
        }

        return true;
    }

    @Override
    public boolean tick() {
        if (this.storage != null) {
            this.storage.tick();
        }

        return this.generator.tick();
    }

    @Override
    public boolean shouldSave() {
        return true;
    }
}
