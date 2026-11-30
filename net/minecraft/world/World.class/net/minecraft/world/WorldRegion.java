package net.minecraft.world;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.world.chunk.WorldChunk;

public class WorldRegion implements WorldView {
    private int chunkX;
    private int chunkZ;
    private WorldChunk[][] chunks;
    private World world;

    public WorldRegion(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.world = world;
        this.chunkX = minX >> 4;
        this.chunkZ = minZ >> 4;
        int var8 = maxX >> 4;
        int var9 = maxZ >> 4;
        this.chunks = new WorldChunk[var8 - this.chunkX + 1][var9 - this.chunkZ + 1];

        for (int var10 = this.chunkX; var10 <= var8; var10++) {
            for (int var11 = this.chunkZ; var11 <= var9; var11++) {
                this.chunks[var10 - this.chunkX][var11 - this.chunkZ] =
                        world.getChunkAt(var10, var11);
            }
        }
    }

    @Override
    public int getBlock(int x, int y, int z) {
        if (y < 0) {
            return 0;
        } else if (y >= 128) {
            return 0;
        } else {
            int var4 = (x >> 4) - this.chunkX;
            int var5 = (z >> 4) - this.chunkZ;
            return this.chunks[var4][var5].getBlockAt(x & 15, y, z & 15);
        }
    }

    @Override
    public BlockEntity getBlockEntity(int x, int y, int z) {
        int var4 = (x >> 4) - this.chunkX;
        int var5 = (z >> 4) - this.chunkZ;
        return this.chunks[var4][var5].getBlockEntityAt(x & 15, y, z & 15);
    }

    @Override
    public float getBrightness(int x, int y, int z) {
        return World.brightnessTable[this.getRawBrightness(x, y, z)];
    }

    public int getRawBrightness(int x, int y, int z) {
        return this.getRawBrightness(x, y, z, true);
    }

    public int getRawBrightness(int x, int y, int z, boolean useNeighborLight) {
        if (x >= -32000000 && z >= -32000000 && x < 32000000 && z <= 32000000) {
            if (useNeighborLight) {
                int var5 = this.getBlock(x, y, z);
                if (var5 == Block.STONE_SLAB.id || var5 == Block.FARMLAND.id) {
                    int var13 = this.getRawBrightness(x, y + 1, z, false);
                    int var7 = this.getRawBrightness(x + 1, y, z, false);
                    int var8 = this.getRawBrightness(x - 1, y, z, false);
                    int var9 = this.getRawBrightness(x, y, z + 1, false);
                    int var10 = this.getRawBrightness(x, y, z - 1, false);
                    if (var7 > var13) {
                        var13 = var7;
                    }

                    if (var8 > var13) {
                        var13 = var8;
                    }

                    if (var9 > var13) {
                        var13 = var9;
                    }

                    if (var10 > var13) {
                        var13 = var10;
                    }

                    return var13;
                }
            }

            if (y < 0) {
                return 0;
            } else if (y >= 128) {
                int var12 = 15 - this.world.ambientDarkness;
                if (var12 < 0) {
                    var12 = 0;
                }

                return var12;
            } else {
                int var11 = (x >> 4) - this.chunkX;
                int var6 = (z >> 4) - this.chunkZ;
                return this.chunks[var11][var6].getActualLightAt(
                        x & 15, y, z & 15, this.world.ambientDarkness);
            }
        } else {
            return 15;
        }
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        if (y < 0) {
            return 0;
        } else if (y >= 128) {
            return 0;
        } else {
            int var4 = (x >> 4) - this.chunkX;
            int var5 = (z >> 4) - this.chunkZ;
            return this.chunks[var4][var5].getBlockMetadataAt(x & 15, y, z & 15);
        }
    }

    @Override
    public Material getMaterial(int x, int y, int z) {
        int var4 = this.getBlock(x, y, z);
        return var4 == 0 ? Material.AIR : Block.BY_ID[var4].material;
    }

    @Override
    public boolean isSolidBlock(int x, int y, int z) {
        Block var4 = Block.BY_ID[this.getBlock(x, y, z)];
        return var4 == null ? false : var4.isSolid();
    }
}
