package net.minecraft.world.chunk.storage;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkNibbleStorage;
import net.minecraft.world.chunk.WorldChunk;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

public class AlphaChunkStorage implements ChunkStorage {
    private File dir;
    private boolean make;

    public AlphaChunkStorage(File dir, boolean make) {
        this.dir = dir;
        this.make = make;
    }

    private File getChunkFile(int chunkX, int chunkZ) {
        String var3 =
                "c." + Integer.toString(chunkX, 36) + "." + Integer.toString(chunkZ, 36) + ".dat";
        String var4 = Integer.toString(chunkX & 63, 36);
        String var5 = Integer.toString(chunkZ & 63, 36);
        File var6 = new File(this.dir, var4);
        if (!var6.exists()) {
            if (!this.make) {
                return null;
            }

            var6.mkdir();
        }

        var6 = new File(var6, var5);
        if (!var6.exists()) {
            if (!this.make) {
                return null;
            }

            var6.mkdir();
        }

        var6 = new File(var6, var3);
        return !var6.exists() && !this.make ? null : var6;
    }

    @Override
    public WorldChunk loadChunk(World world, int chunkX, int chunkZ) {
        File var4 = this.getChunkFile(chunkX, chunkZ);
        if (var4 != null && var4.exists()) {
            try {
                FileInputStream var5 = new FileInputStream(var4);
                NbtCompound var6 = NbtIo.readCompressed(var5);
                if (!var6.contains("Level")) {
                    System.out.println(
                            "Chunk file at "
                                    + chunkX
                                    + ","
                                    + chunkZ
                                    + " is missing level data, skipping");
                    return null;
                }

                if (!var6.getCompound("Level").contains("Blocks")) {
                    System.out.println(
                            "Chunk file at "
                                    + chunkX
                                    + ","
                                    + chunkZ
                                    + " is missing block data, skipping");
                    return null;
                }

                WorldChunk var7 = loadChunkFromNbt(world, var6.getCompound("Level"));
                if (!var7.isAt(chunkX, chunkZ)) {
                    System.out.println(
                            "Chunk file at "
                                    + chunkX
                                    + ","
                                    + chunkZ
                                    + " is in the wrong location; relocating. (Expected "
                                    + chunkX
                                    + ", "
                                    + chunkZ
                                    + ", got "
                                    + var7.chunkX
                                    + ", "
                                    + var7.chunkZ
                                    + ")");
                    var6.putInt("xPos", chunkX);
                    var6.putInt("zPos", chunkZ);
                    var7 = loadChunkFromNbt(world, var6.getCompound("Level"));
                }

                return var7;
            } catch (Exception var8) {
                var8.printStackTrace();
            }
        }

        return null;
    }

    @Override
    public void saveChunk(World world, WorldChunk chunk) {
        world.checkSessionLock();
        File var3 = this.getChunkFile(chunk.chunkX, chunk.chunkZ);
        if (var3.exists()) {
            world.sizeOnDisk = world.sizeOnDisk - var3.length();
        }

        try {
            File var4 = new File(this.dir, "tmp_chunk.dat");
            FileOutputStream var5 = new FileOutputStream(var4);
            NbtCompound var6 = new NbtCompound();
            NbtCompound var7 = new NbtCompound();
            var6.put("Level", var7);
            this.saveChunkToNbt(chunk, world, var7);
            NbtIo.writeCompressed(var6, var5);
            var5.close();
            if (var3.exists()) {
                var3.delete();
            }

            var4.renameTo(var3);
            world.sizeOnDisk = world.sizeOnDisk + var3.length();
        } catch (Exception var8) {
            var8.printStackTrace();
        }
    }

    public void saveChunkToNbt(WorldChunk chunk, World world, NbtCompound nbt) {
        world.checkSessionLock();
        nbt.putInt("xPos", chunk.chunkX);
        nbt.putInt("zPos", chunk.chunkZ);
        nbt.putLong("LastUpdate", world.ticks);
        nbt.putByteArray("Blocks", chunk.blocks);
        nbt.putByteArray("Data", chunk.blockMetadata.data);
        nbt.putByteArray("SkyLight", chunk.skyLight.data);
        nbt.putByteArray("BlockLight", chunk.blockLight.data);
        nbt.putByteArray("HeightMap", chunk.heightMap);
        nbt.putBoolean("TerrainPopulated", chunk.terrainPopulated);
        chunk.lastSaveHadEntities = false;
        NbtList var4 = new NbtList();

        for (int var5 = 0; var5 < chunk.entities.length; var5++) {
            for (Entity var7 : chunk.entities[var5]) {
                chunk.lastSaveHadEntities = true;
                NbtCompound var8 = new NbtCompound();
                if (var7.writeNbt(var8)) {
                    var4.addElement(var8);
                }
            }
        }

        nbt.put("Entities", var4);
        NbtList var9 = new NbtList();

        for (BlockEntity var11 : chunk.blockEntities.values()) {
            NbtCompound var12 = new NbtCompound();
            var11.writeNbt(var12);
            var9.addElement(var12);
        }

        nbt.put("TileEntities", var9);
    }

    public static WorldChunk loadChunkFromNbt(World world, NbtCompound nbt) {
        int var2 = nbt.getInt("xPos");
        int var3 = nbt.getInt("zPos");
        WorldChunk var4 = new WorldChunk(world, var2, var3);
        var4.blocks = nbt.getByteArray("Blocks");
        var4.blockMetadata = new ChunkNibbleStorage(nbt.getByteArray("Data"));
        var4.skyLight = new ChunkNibbleStorage(nbt.getByteArray("SkyLight"));
        var4.blockLight = new ChunkNibbleStorage(nbt.getByteArray("BlockLight"));
        var4.heightMap = nbt.getByteArray("HeightMap");
        var4.terrainPopulated = nbt.getBoolean("TerrainPopulated");
        if (!var4.blockMetadata.hasData()) {
            var4.blockMetadata = new ChunkNibbleStorage(var4.blocks.length);
        }

        if (var4.heightMap == null || !var4.skyLight.hasData()) {
            var4.heightMap = new byte[256];
            var4.skyLight = new ChunkNibbleStorage(var4.blocks.length);
            var4.populateHeightMap();
        }

        if (!var4.blockLight.hasData()) {
            var4.blockLight = new ChunkNibbleStorage(var4.blocks.length);
            var4.populateLight();
        }

        NbtList var5 = nbt.getList("Entities");
        if (var5 != null) {
            for (int var6 = 0; var6 < var5.size(); var6++) {
                NbtCompound var7 = (NbtCompound) var5.get(var6);
                Entity var8 = Entities.create(var7, world);
                var4.lastSaveHadEntities = true;
                if (var8 != null) {
                    var4.addEntity(var8);
                }
            }
        }

        NbtList var10 = nbt.getList("TileEntities");
        if (var10 != null) {
            for (int var11 = 0; var11 < var10.size(); var11++) {
                NbtCompound var12 = (NbtCompound) var10.get(var11);
                BlockEntity var9 = BlockEntity.fromNbt(var12);
                if (var9 != null) {
                    var4.addBlockEntity(var9);
                }
            }
        }

        return var4;
    }

    @Override
    public void tick() {}

    @Override
    public void flush() {}

    @Override
    public void saveEntities(World world, WorldChunk chunk) {}
}
