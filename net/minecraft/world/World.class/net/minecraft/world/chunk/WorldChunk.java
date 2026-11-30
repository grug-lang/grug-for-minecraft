package net.minecraft.world.chunk;

import net.minecraft.block.Block;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class WorldChunk {
    public static boolean hasSkyLight;
    public byte[] blocks;
    public boolean loaded;
    public World world;
    public ChunkNibbleStorage blockMetadata;
    public ChunkNibbleStorage skyLight;
    public ChunkNibbleStorage blockLight;
    public byte[] heightMap;
    public int lowestHeight;
    public final int chunkX;
    public final int chunkZ;
    public Map blockEntities = new HashMap();
    public List[] entities = new List[8];
    public boolean terrainPopulated = false;
    public boolean dirty = false;
    public boolean empty;
    public boolean dummy = false;
    public boolean lastSaveHadEntities = false;
    public long lastSaveTime = 0L;

    public WorldChunk(World world, int chunkX, int chunkZ) {
        this.world = world;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.heightMap = new byte[256];

        for (int var4 = 0; var4 < this.entities.length; var4++) {
            this.entities[var4] = new ArrayList();
        }
    }

    public WorldChunk(World world, byte[] blocks, int chunkX, int chunkZ) {
        this(world, chunkX, chunkZ);
        this.blocks = blocks;
        this.blockMetadata = new ChunkNibbleStorage(blocks.length);
        this.skyLight = new ChunkNibbleStorage(blocks.length);
        this.blockLight = new ChunkNibbleStorage(blocks.length);
    }

    public boolean isAt(int chunkX, int chunkZ) {
        return chunkX == this.chunkX && chunkZ == this.chunkZ;
    }

    public int getHeight(int localX, int localZ) {
        return this.heightMap[localZ << 4 | localX] & 0xFF;
    }

    public void populateLight() {}

    public void populateHeightMapOnly() {
        int var1 = 127;

        for (int var2 = 0; var2 < 16; var2++) {
            for (int var3 = 0; var3 < 16; var3++) {
                int var4 = 127;
                int var5 = var2 << 11 | var3 << 7;

                while (var4 > 0 && Block.OPACITIES[this.blocks[var5 + var4 - 1]] == 0) {
                    var4--;
                }

                this.heightMap[var3 << 4 | var2] = (byte) var4;
                if (var4 < var1) {
                    var1 = var4;
                }
            }
        }

        this.lowestHeight = var1;
        this.dirty = true;
    }

    public void populateHeightMap() {
        int var1 = 127;

        for (int var2 = 0; var2 < 16; var2++) {
            for (int var3 = 0; var3 < 16; var3++) {
                this.heightMap[var3 << 4 | var2] = -128;
                this.updateHeightMap(var2, 127, var3);
                if ((this.heightMap[var3 << 4 | var2] & 255) < var1) {
                    var1 = this.heightMap[var3 << 4 | var2] & 255;
                }
            }
        }

        this.lowestHeight = var1;

        for (int var4 = 0; var4 < 16; var4++) {
            for (int var5 = 0; var5 < 16; var5++) {
                this.lightGaps(var4, var5);
            }
        }

        this.dirty = true;
    }

    private void lightGaps(int localX, int localZ) {
        int var3 = this.getHeight(localX, localZ);
        int var4 = this.chunkX * 16 + localX;
        int var5 = this.chunkZ * 16 + localZ;
        this.lightGap(var4 - 1, var5, var3);
        this.lightGap(var4 + 1, var5, var3);
        this.lightGap(var4, var5 - 1, var3);
        this.lightGap(var4, var5 + 1, var3);
    }

    private void lightGap(int x, int z, int y) {
        int var4 = this.world.getHeight(x, z);
        if (var4 > y) {
            this.world.updateLight(LightType.SKY, x, y, z, x, var4, z);
        } else if (var4 < y) {
            this.world.updateLight(LightType.SKY, x, var4, z, x, y, z);
        }

        this.dirty = true;
    }

    private void updateHeightMap(int localX, int y, int localZ) {
        int var4 = this.heightMap[localZ << 4 | localX] & 255;
        int var5 = var4;
        if (y > var4) {
            var5 = y;
        }

        int var6 = localX << 11 | localZ << 7;

        while (var5 > 0 && Block.OPACITIES[this.blocks[var6 + var5 - 1]] == 0) {
            var5--;
        }

        if (var5 != var4) {
            this.world.onHeightMapChanged(localX, localZ, var5, var4);
            this.heightMap[localZ << 4 | localX] = (byte) var5;
            if (var5 < this.lowestHeight) {
                this.lowestHeight = var5;
            } else {
                int var7 = 127;

                for (int var8 = 0; var8 < 16; var8++) {
                    for (int var9 = 0; var9 < 16; var9++) {
                        if ((this.heightMap[var9 << 4 | var8] & 255) < var7) {
                            var7 = this.heightMap[var9 << 4 | var8] & 255;
                        }
                    }
                }

                this.lowestHeight = var7;
            }

            int var12 = this.chunkX * 16 + localX;
            int var13 = this.chunkZ * 16 + localZ;
            if (var5 < var4) {
                for (int var14 = var5; var14 < var4; var14++) {
                    this.skyLight.set(localX, var14, localZ, 15);
                }
            } else {
                this.world.updateLight(LightType.SKY, var12, var4, var13, var12, var5, var13);

                for (int var15 = var4; var15 < var5; var15++) {
                    this.skyLight.set(localX, var15, localZ, 0);
                }
            }

            int var16 = 15;

            int var10;
            for (var10 = var5;
                    var5 > 0 && var16 > 0;
                    this.skyLight.set(localX, var5, localZ, var16)) {
                int var11 = Block.OPACITIES[this.getBlockAt(localX, --var5, localZ)];
                if (var11 == 0) {
                    var11 = 1;
                }

                var16 -= var11;
                if (var16 < 0) {
                    var16 = 0;
                }
            }

            while (var5 > 0 && Block.OPACITIES[this.getBlockAt(localX, var5 - 1, localZ)] == 0) {
                var5--;
            }

            if (var5 != var10) {
                this.world.updateLight(
                        LightType.SKY, var12 - 1, var5, var13 - 1, var12 + 1, var10, var13 + 1);
            }

            this.dirty = true;
        }
    }

    public int getBlockAt(int localX, int y, int localZ) {
        return this.blocks[localX << 11 | localZ << 7 | y];
    }

    public boolean setBlockWithMetadataAt(int localX, int y, int localZ, int block, int metadata) {
        byte var6 = (byte) block;
        int var7 = this.heightMap[localZ << 4 | localX] & 255;
        int var8 = this.blocks[localX << 11 | localZ << 7 | y] & 255;
        if (var8 == block && this.blockMetadata.get(localX, y, localZ) == metadata) {
            return false;
        } else {
            int var9 = this.chunkX * 16 + localX;
            int var10 = this.chunkZ * 16 + localZ;
            this.blocks[localX << 11 | localZ << 7 | y] = var6;
            if (var8 != 0 && !this.world.isMultiplayer) {
                Block.BY_ID[var8].onRemoved(this.world, var9, y, var10);
            }

            this.blockMetadata.set(localX, y, localZ, metadata);
            if (Block.OPACITIES[var6] != 0) {
                if (y >= var7) {
                    this.updateHeightMap(localX, y + 1, localZ);
                }
            } else if (y == var7 - 1) {
                this.updateHeightMap(localX, y, localZ);
            }

            this.world.updateLight(LightType.SKY, var9, y, var10, var9, y, var10);
            this.world.updateLight(LightType.BLOCK, var9, y, var10, var9, y, var10);
            this.lightGaps(localX, localZ);
            if (block != 0) {
                Block.BY_ID[block].onAdded(this.world, var9, y, var10);
            }

            this.dirty = true;
            return true;
        }
    }

    public boolean setBlockAt(int localX, int y, int localZ, int block) {
        byte var5 = (byte) block;
        int var6 = this.heightMap[localZ << 4 | localX] & 255;
        int var7 = this.blocks[localX << 11 | localZ << 7 | y] & 255;
        if (var7 == block) {
            return false;
        } else {
            int var8 = this.chunkX * 16 + localX;
            int var9 = this.chunkZ * 16 + localZ;
            this.blocks[localX << 11 | localZ << 7 | y] = var5;
            if (var7 != 0) {
                Block.BY_ID[var7].onRemoved(this.world, var8, y, var9);
            }

            this.blockMetadata.set(localX, y, localZ, 0);
            if (Block.OPACITIES[var5] != 0) {
                if (y >= var6) {
                    this.updateHeightMap(localX, y + 1, localZ);
                }
            } else if (y == var6 - 1) {
                this.updateHeightMap(localX, y, localZ);
            }

            this.world.updateLight(LightType.SKY, var8, y, var9, var8, y, var9);
            this.world.updateLight(LightType.BLOCK, var8, y, var9, var8, y, var9);
            this.lightGaps(localX, localZ);
            if (block != 0 && !this.world.isMultiplayer) {
                Block.BY_ID[block].onAdded(this.world, var8, y, var9);
            }

            this.dirty = true;
            return true;
        }
    }

    public int getBlockMetadataAt(int localX, int y, int localZ) {
        return this.blockMetadata.get(localX, y, localZ);
    }

    public void setBlockMetadataAt(int localX, int y, int localZ, int metadata) {
        this.dirty = true;
        this.blockMetadata.set(localX, y, localZ, metadata);
    }

    public int getLightAt(LightType type, int localX, int y, int localZ) {
        if (type == LightType.SKY) {
            return this.skyLight.get(localX, y, localZ);
        } else {
            return type == LightType.BLOCK ? this.blockLight.get(localX, y, localZ) : 0;
        }
    }

    public void setLightAt(LightType type, int localX, int y, int localZ, int light) {
        this.dirty = true;
        if (type == LightType.SKY) {
            this.skyLight.set(localX, y, localZ, light);
        } else {
            if (type != LightType.BLOCK) {
                return;
            }

            this.blockLight.set(localX, y, localZ, light);
        }
    }

    public int getActualLightAt(int localX, int y, int localZ, int ambientDarkness) {
        int var5 = this.skyLight.get(localX, y, localZ);
        if (var5 > 0) {
            hasSkyLight = true;
        }

        var5 -= ambientDarkness;
        int var6 = this.blockLight.get(localX, y, localZ);
        if (var6 > var5) {
            var5 = var6;
        }

        return var5;
    }

    public void addEntity(Entity entity) {
        if (!this.dummy) {
            this.lastSaveHadEntities = true;
            int var2 = MathHelper.floor(entity.x / 16.0);
            int var3 = MathHelper.floor(entity.z / 16.0);
            if (var2 != this.chunkX || var3 != this.chunkZ) {
                System.out.println("Wrong location! " + entity);
            }

            int var4 = MathHelper.floor(entity.y / 16.0);
            if (var4 < 0) {
                var4 = 0;
            }

            if (var4 >= this.entities.length) {
                var4 = this.entities.length - 1;
            }

            entity.inChunk = true;
            entity.chunkX = this.chunkX;
            entity.chunkY = var4;
            entity.chunkZ = this.chunkZ;
            this.entities[var4].add(entity);
        }
    }

    public void removeEntity(Entity entity) {
        this.removeEntity(entity, entity.chunkY);
    }

    public void removeEntity(Entity entity, int chunkY) {
        if (chunkY < 0) {
            chunkY = 0;
        }

        if (chunkY >= this.entities.length) {
            chunkY = this.entities.length - 1;
        }

        this.entities[chunkY].remove(entity);
    }

    public boolean hasSkyAccessAt(int localX, int y, int localZ) {
        return y >= (this.heightMap[localZ << 4 | localX] & 255);
    }

    public BlockEntity getBlockEntityAt(int localX, int y, int localZ) {
        BlockPos var4 = new BlockPos(localX, y, localZ);
        BlockEntity var5 = (BlockEntity) this.blockEntities.get(var4);
        if (var5 == null) {
            int var6 = this.getBlockAt(localX, y, localZ);
            if (!Block.HAS_BLOCK_ENTITY[var6]) {
                return null;
            }

            BlockWithBlockEntity var7 = (BlockWithBlockEntity) Block.BY_ID[var6];
            var7.onAdded(this.world, this.chunkX * 16 + localX, y, this.chunkZ * 16 + localZ);
            var5 = (BlockEntity) this.blockEntities.get(var4);
        }

        return var5;
    }

    public void addBlockEntity(BlockEntity blockEntity) {
        int var2 = blockEntity.x - this.chunkX * 16;
        int var3 = blockEntity.y;
        int var4 = blockEntity.z - this.chunkZ * 16;
        this.setBlockEntityAt(var2, var3, var4, blockEntity);
    }

    public void setBlockEntityAt(int localX, int y, int localZ, BlockEntity blockEntity) {
        BlockPos var5 = new BlockPos(localX, y, localZ);
        blockEntity.world = this.world;
        blockEntity.x = this.chunkX * 16 + localX;
        blockEntity.y = y;
        blockEntity.z = this.chunkZ * 16 + localZ;
        if (this.getBlockAt(localX, y, localZ) != 0
                && Block.BY_ID[this.getBlockAt(localX, y, localZ)]
                        instanceof BlockWithBlockEntity) {
            if (this.loaded) {
                if (this.blockEntities.get(var5) != null) {
                    this.world.blockEntities.remove(this.blockEntities.get(var5));
                }

                this.world.blockEntities.add(blockEntity);
            }

            this.blockEntities.put(var5, blockEntity);
        } else {
            System.out.println("Attempted to place a tile entity where there was no entity tile!");
        }
    }

    public void removeBlockEntityAt(int localX, int y, int localZ) {
        BlockPos var4 = new BlockPos(localX, y, localZ);
        if (this.loaded) {
            this.world.blockEntities.remove(this.blockEntities.remove(var4));
        }
    }

    public void load() {
        this.loaded = true;
        this.world.blockEntities.addAll(this.blockEntities.values());

        for (int var1 = 0; var1 < this.entities.length; var1++) {
            this.world.loadEntities(this.entities[var1]);
        }
    }

    public void unload() {
        this.loaded = false;
        this.world.blockEntities.removeAll(this.blockEntities.values());

        for (int var1 = 0; var1 < this.entities.length; var1++) {
            this.world.unloadEntities(this.entities[var1]);
        }
    }

    public void markDirty() {
        this.dirty = true;
    }

    public void getEntities(Entity exclude, Box bounds, List entities) {
        int var4 = MathHelper.floor((bounds.minY - 2.0) / 16.0);
        int var5 = MathHelper.floor((bounds.maxY + 2.0) / 16.0);
        if (var4 < 0) {
            var4 = 0;
        }

        if (var5 >= this.entities.length) {
            var5 = this.entities.length - 1;
        }

        for (int var6 = var4; var6 <= var5; var6++) {
            List var7 = this.entities[var6];

            for (int var8 = 0; var8 < var7.size(); var8++) {
                Entity var9 = (Entity) var7.get(var8);
                if (var9 != exclude && var9.shape.intersects(bounds)) {
                    entities.add(var9);
                }
            }
        }
    }

    public void getEntitiesOfType(Class type, Box bounds, List entities) {
        int var4 = MathHelper.floor((bounds.minY - 2.0) / 16.0);
        int var5 = MathHelper.floor((bounds.maxY + 2.0) / 16.0);
        if (var4 < 0) {
            var4 = 0;
        }

        if (var5 >= this.entities.length) {
            var5 = this.entities.length - 1;
        }

        for (int var6 = var4; var6 <= var5; var6++) {
            List var7 = this.entities[var6];

            for (int var8 = 0; var8 < var7.size(); var8++) {
                Entity var9 = (Entity) var7.get(var8);
                if (type.isAssignableFrom(var9.getClass()) && var9.shape.intersects(bounds)) {
                    entities.add(var9);
                }
            }
        }
    }

    public boolean shouldSave(boolean saveEntities) {
        if (this.empty) {
            return false;
        } else {
            return this.lastSaveHadEntities && this.world.ticks != this.lastSaveTime
                    ? true
                    : this.dirty;
        }
    }

    public int unpackChunkData(
            byte[] data, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int size) {
        for (int var9 = minX; var9 < maxX; var9++) {
            for (int var10 = minZ; var10 < maxZ; var10++) {
                int var11 = var9 << 11 | var10 << 7 | minY;
                int var12 = maxY - minY;
                System.arraycopy(data, size, this.blocks, var11, var12);
                size += var12;
            }
        }

        this.populateHeightMapOnly();

        for (int var13 = minX; var13 < maxX; var13++) {
            for (int var16 = minZ; var16 < maxZ; var16++) {
                int var19 = (var13 << 11 | var16 << 7 | minY) >> 1;
                int var22 = (maxY - minY) / 2;
                System.arraycopy(data, size, this.blockMetadata.data, var19, var22);
                size += var22;
            }
        }

        for (int var14 = minX; var14 < maxX; var14++) {
            for (int var17 = minZ; var17 < maxZ; var17++) {
                int var20 = (var14 << 11 | var17 << 7 | minY) >> 1;
                int var23 = (maxY - minY) / 2;
                System.arraycopy(data, size, this.blockLight.data, var20, var23);
                size += var23;
            }
        }

        for (int var15 = minX; var15 < maxX; var15++) {
            for (int var18 = minZ; var18 < maxZ; var18++) {
                int var21 = (var15 << 11 | var18 << 7 | minY) >> 1;
                int var24 = (maxY - minY) / 2;
                System.arraycopy(data, size, this.skyLight.data, var21, var24);
                size += var24;
            }
        }

        return size;
    }

    public Random getRandomForSlime(long seed) {
        return new Random(
                this.world.seed
                                + this.chunkX * this.chunkX * 4987142
                                + this.chunkX * 5947611
                                + this.chunkZ * this.chunkZ * 4392871L
                                + this.chunkZ * 389711
                        ^ seed);
    }
}
