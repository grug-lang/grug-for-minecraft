package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.grug.minecraft.ornithe.GrugHighBlocks;
import net.minecraft.block.Block;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkNibbleStorage;
import net.minecraft.world.chunk.WorldChunk;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Reads and writes block ids of 12 bits in a chunk (#3196): the game's byte array keeps the low
 * eight, a nibble array that only a chunk with such a block has keeps the rest.
 *
 * <p>The methods below are the game's own, with every read of the byte array taking the high bits
 * too.
 */
@Mixin(WorldChunk.class)
public abstract class WorldChunkExtendedIdsMixin implements GrugHighBlocks {
    @Shadow public byte[] blocks;
    @Shadow public World world;
    @Shadow public ChunkNibbleStorage blockMetadata;
    @Shadow public ChunkNibbleStorage skyLight;
    @Shadow public byte[] heightMap;
    @Shadow public int lowestHeight;
    @Shadow @Final public int chunkX;
    @Shadow @Final public int chunkZ;
    @Shadow public boolean dirty;

    @Unique private byte[] grug$high;

    @Shadow
    private void lightGaps(int localX, int localZ) {}

    @Override
    public byte[] grug$getHighBlocks() {
        return grug$high;
    }

    @Override
    public void grug$setHighBlocks(byte[] high) {
        grug$high = high;
    }

    @Unique
    private int grug$id(int cell) {
        return GrugExtendedIds.id(blocks, grug$high, cell);
    }

    /**
     * @reason ids above 255 (#3196) @author grug
     */
    @Overwrite
    public int getBlockAt(int localX, int y, int localZ) {
        return grug$id(localX << 11 | localZ << 7 | y);
    }

    /**
     * @reason ids above 255 (#3196) @author grug
     */
    @Overwrite
    public void fill() {
        GrugExtendedIds.clearUnknown(blocks, grug$high, id -> Block.BY_ID[id] != null);
    }

    /**
     * @reason ids above 255 (#3196) @author grug
     */
    @Overwrite
    public void populateHeightMap() {
        int lowest = 127;

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int height = 127;
                int column = x << 11 | z << 7;

                while (height > 0 && Block.OPACITIES[grug$id(column + height - 1)] == 0) {
                    height--;
                }

                heightMap[z << 4 | x] = (byte) height;
                if (height < lowest) {
                    lowest = height;
                }

                if (!world.dimension.noSky) {
                    int light = 15;
                    int y = 127;

                    while (true) {
                        light -= Block.OPACITIES[grug$id(column + y)];
                        if (light > 0) {
                            skyLight.set(x, y, z, light);
                        }

                        if (--y <= 0 || light <= 0) {
                            break;
                        }
                    }
                }
            }
        }

        lowestHeight = lowest;

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                lightGaps(x, z);
            }
        }

        dirty = true;
    }

    /**
     * @reason ids above 255 (#3196) @author grug
     */
    @Overwrite
    private void updateHeightMap(int localX, int y, int localZ) {
        int old = heightMap[localZ << 4 | localX] & 255;
        int height = old;
        if (y > old) {
            height = y;
        }

        int column = localX << 11 | localZ << 7;

        while (height > 0 && Block.OPACITIES[grug$id(column + height - 1)] == 0) {
            height--;
        }

        if (height == old) return;

        world.onHeightMapChanged(localX, localZ, height, old);
        heightMap[localZ << 4 | localX] = (byte) height;
        if (height < lowestHeight) {
            lowestHeight = height;
        } else {
            int lowest = 127;

            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    if ((heightMap[z << 4 | x] & 255) < lowest) {
                        lowest = heightMap[z << 4 | x] & 255;
                    }
                }
            }

            lowestHeight = lowest;
        }

        int worldX = chunkX * 16 + localX;
        int worldZ = chunkZ * 16 + localZ;
        if (height < old) {
            for (int i = height; i < old; i++) {
                skyLight.set(localX, i, localZ, 15);
            }
        } else {
            world.updateLight(LightType.SKY, worldX, old, worldZ, worldX, height, worldZ);

            for (int i = old; i < height; i++) {
                skyLight.set(localX, i, localZ, 0);
            }
        }

        int light = 15;
        int top = height;
        while (height > 0 && light > 0) {
            int opacity = Block.OPACITIES[getBlockAt(localX, --height, localZ)];
            if (opacity == 0) {
                opacity = 1;
            }

            light -= opacity;
            if (light < 0) {
                light = 0;
            }

            skyLight.set(localX, height, localZ, light);
        }

        while (height > 0 && Block.OPACITIES[getBlockAt(localX, height - 1, localZ)] == 0) {
            height--;
        }

        if (height != top) {
            world.updateLight(
                    LightType.SKY, worldX - 1, height, worldZ - 1, worldX + 1, top, worldZ + 1);
        }

        dirty = true;
    }

    /**
     * @reason ids above 255 (#3196) @author grug
     */
    @Overwrite
    public boolean setBlockWithMetadataAt(int localX, int y, int localZ, int block, int metadata) {
        int cell = localX << 11 | localZ << 7 | y;
        int height = heightMap[localZ << 4 | localX] & 255;
        int old = grug$id(cell);
        if (old == block && blockMetadata.get(localX, y, localZ) == metadata) {
            return false;
        }

        int worldX = chunkX * 16 + localX;
        int worldZ = chunkZ * 16 + localZ;
        grug$high = GrugExtendedIds.set(blocks, grug$high, cell, block);
        if (old != 0 && !world.isMultiplayer) {
            Block.BY_ID[old].onRemoved(world, worldX, y, worldZ);
        }

        blockMetadata.set(localX, y, localZ, metadata);
        if (!world.dimension.noSky) {
            if (Block.OPACITIES[block] != 0) {
                if (y >= height) {
                    updateHeightMap(localX, y + 1, localZ);
                }
            } else if (y == height - 1) {
                updateHeightMap(localX, y, localZ);
            }

            world.updateLight(LightType.SKY, worldX, y, worldZ, worldX, y, worldZ);
        }

        world.updateLight(LightType.BLOCK, worldX, y, worldZ, worldX, y, worldZ);
        lightGaps(localX, localZ);
        blockMetadata.set(localX, y, localZ, metadata);
        if (block != 0) {
            Block.BY_ID[block].onAdded(world, worldX, y, worldZ);
        }

        dirty = true;
        return true;
    }

    /**
     * @reason ids above 255 (#3196) @author grug
     */
    @Overwrite
    public boolean setBlockAt(int localX, int y, int localZ, int block) {
        int cell = localX << 11 | localZ << 7 | y;
        int height = heightMap[localZ << 4 | localX] & 255;
        int old = grug$id(cell);
        if (old == block) {
            return false;
        }

        int worldX = chunkX * 16 + localX;
        int worldZ = chunkZ * 16 + localZ;
        grug$high = GrugExtendedIds.set(blocks, grug$high, cell, block);
        if (old != 0) {
            Block.BY_ID[old].onRemoved(world, worldX, y, worldZ);
        }

        blockMetadata.set(localX, y, localZ, 0);
        if (Block.OPACITIES[block] != 0) {
            if (y >= height) {
                updateHeightMap(localX, y + 1, localZ);
            }
        } else if (y == height - 1) {
            updateHeightMap(localX, y, localZ);
        }

        world.updateLight(LightType.SKY, worldX, y, worldZ, worldX, y, worldZ);
        world.updateLight(LightType.BLOCK, worldX, y, worldZ, worldX, y, worldZ);
        lightGaps(localX, localZ);
        if (block != 0 && !world.isMultiplayer) {
            Block.BY_ID[block].onAdded(world, worldX, y, worldZ);
        }

        dirty = true;
        return true;
    }
}
