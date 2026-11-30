package net.minecraft.world.gen.chunk;

import net.minecraft.block.Block;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.material.Material;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.gen.Generator;
import net.minecraft.world.gen.carver.CaveWorldCarver;
import net.minecraft.world.gen.feature.CactusFeature;
import net.minecraft.world.gen.feature.ClayPatchFeature;
import net.minecraft.world.gen.feature.DungeonFeature;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.LargeOakTreeFeature;
import net.minecraft.world.gen.feature.LiquidFallFeature;
import net.minecraft.world.gen.feature.PlantFeature;
import net.minecraft.world.gen.feature.SugarcaneFeature;
import net.minecraft.world.gen.feature.TreeFeature;
import net.minecraft.world.gen.feature.VeinFeature;
import net.minecraft.world.gen.noise.PerlinNoise;

import java.util.Random;

public class OverworldChunkGenerator implements ChunkSource {
    private Random random;
    private PerlinNoise minLimitPerlinNoise;
    private PerlinNoise maxLimitPerlinNoise;
    private PerlinNoise perlinNoise1;
    private PerlinNoise perlinNoise2;
    private PerlinNoise perlinNoise3;
    public PerlinNoise scaleNoise;
    public PerlinNoise depthNoise;
    public PerlinNoise forestNoise;
    private World world;
    private double[] heightMap;
    private double[] sandBuffer = new double[256];
    private double[] gravelBuffer = new double[256];
    private double[] depthBuffer = new double[256];
    private Generator cave = new CaveWorldCarver();
    double[] perlinNoiseBuffer;
    double[] minLimitPerlinNoiseBuffer;
    double[] maxLimitPerlinNoiseBuffer;
    double[] scaleNoiseBuffer;
    double[] depthNoiseBuffer;
    int[][] waterDepths = new int[32][32];

    public OverworldChunkGenerator(World world, long seed) {
        this.world = world;
        this.random = new Random(seed);
        this.minLimitPerlinNoise = new PerlinNoise(this.random, 16);
        this.maxLimitPerlinNoise = new PerlinNoise(this.random, 16);
        this.perlinNoise1 = new PerlinNoise(this.random, 8);
        this.perlinNoise2 = new PerlinNoise(this.random, 4);
        this.perlinNoise3 = new PerlinNoise(this.random, 4);
        this.scaleNoise = new PerlinNoise(this.random, 10);
        this.depthNoise = new PerlinNoise(this.random, 16);
        this.forestNoise = new PerlinNoise(this.random, 8);
    }

    public void buildTerrain(int chunkX, int chunkZ, byte[] blocks) {
        byte var4 = 4;
        byte var5 = 64;
        int var6 = var4 + 1;
        byte var7 = 17;
        int var8 = var4 + 1;
        this.heightMap =
                this.generateHeightMap(
                        this.heightMap, chunkX * var4, 0, chunkZ * var4, var6, var7, var8);

        for (int var9 = 0; var9 < var4; var9++) {
            for (int var10 = 0; var10 < var4; var10++) {
                for (int var11 = 0; var11 < 16; var11++) {
                    double var12 = 0.125;
                    double var14 =
                            this.heightMap[((var9 + 0) * var8 + var10 + 0) * var7 + var11 + 0];
                    double var16 =
                            this.heightMap[((var9 + 0) * var8 + var10 + 1) * var7 + var11 + 0];
                    double var18 =
                            this.heightMap[((var9 + 1) * var8 + var10 + 0) * var7 + var11 + 0];
                    double var20 =
                            this.heightMap[((var9 + 1) * var8 + var10 + 1) * var7 + var11 + 0];
                    double var22 =
                            (this.heightMap[((var9 + 0) * var8 + var10 + 0) * var7 + var11 + 1]
                                            - var14)
                                    * var12;
                    double var24 =
                            (this.heightMap[((var9 + 0) * var8 + var10 + 1) * var7 + var11 + 1]
                                            - var16)
                                    * var12;
                    double var26 =
                            (this.heightMap[((var9 + 1) * var8 + var10 + 0) * var7 + var11 + 1]
                                            - var18)
                                    * var12;
                    double var28 =
                            (this.heightMap[((var9 + 1) * var8 + var10 + 1) * var7 + var11 + 1]
                                            - var20)
                                    * var12;

                    for (int var30 = 0; var30 < 8; var30++) {
                        double var31 = 0.25;
                        double var33 = var14;
                        double var35 = var16;
                        double var37 = (var18 - var14) * var31;
                        double var39 = (var20 - var16) * var31;

                        for (int var41 = 0; var41 < 4; var41++) {
                            int var42 =
                                    var41 + var9 * 4 << 11 | 0 + var10 * 4 << 7 | var11 * 8 + var30;
                            short var43 = 128;
                            double var44 = 0.25;
                            double var46 = var33;
                            double var48 = (var35 - var33) * var44;

                            for (int var50 = 0; var50 < 4; var50++) {
                                int var51 = 0;
                                if (var11 * 8 + var30 < var5) {
                                    if (this.world.snowCovered && var11 * 8 + var30 >= var5 - 1) {
                                        var51 = Block.ICE.id;
                                    } else {
                                        var51 = Block.WATER.id;
                                    }
                                }

                                if (var46 > 0.0) {
                                    var51 = Block.STONE.id;
                                }

                                blocks[var42] = (byte) var51;
                                var42 += var43;
                                var46 += var48;
                            }

                            var33 += var37;
                            var35 += var39;
                        }

                        var14 += var22;
                        var16 += var24;
                        var18 += var26;
                        var20 += var28;
                    }
                }
            }
        }
    }

    public void buildSurfaces(int chunkX, int chunkZ, byte[] blocks) {
        byte var4 = 64;
        double var5 = 0.03125;
        this.sandBuffer =
                this.perlinNoise2.getRegion(
                        this.sandBuffer, chunkX * 16, chunkZ * 16, 0.0, 16, 16, 1, var5, var5, 1.0);
        this.gravelBuffer =
                this.perlinNoise2.getRegion(
                        this.gravelBuffer,
                        chunkZ * 16,
                        109.0134,
                        chunkX * 16,
                        16,
                        1,
                        16,
                        var5,
                        1.0,
                        var5);
        this.depthBuffer =
                this.perlinNoise3.getRegion(
                        this.depthBuffer,
                        chunkX * 16,
                        chunkZ * 16,
                        0.0,
                        16,
                        16,
                        1,
                        var5 * 2.0,
                        var5 * 2.0,
                        var5 * 2.0);

        for (int var7 = 0; var7 < 16; var7++) {
            for (int var8 = 0; var8 < 16; var8++) {
                boolean var9 =
                        this.sandBuffer[var7 + var8 * 16] + this.random.nextDouble() * 0.2 > 0.0;
                boolean var10 =
                        this.gravelBuffer[var7 + var8 * 16] + this.random.nextDouble() * 0.2 > 3.0;
                int var11 =
                        (int)
                                (this.depthBuffer[var7 + var8 * 16] / 3.0
                                        + 3.0
                                        + this.random.nextDouble() * 0.25);
                int var12 = -1;
                byte var13 = (byte) Block.GRASS.id;
                byte var14 = (byte) Block.DIRT.id;

                for (int var15 = 127; var15 >= 0; var15--) {
                    int var16 = (var7 * 16 + var8) * 128 + var15;
                    if (var15 <= 0 + this.random.nextInt(6) - 1) {
                        blocks[var16] = (byte) Block.BEDROCK.id;
                    } else {
                        byte var17 = blocks[var16];
                        if (var17 == 0) {
                            var12 = -1;
                        } else if (var17 == Block.STONE.id) {
                            if (var12 == -1) {
                                if (var11 <= 0) {
                                    var13 = 0;
                                    var14 = (byte) Block.STONE.id;
                                } else if (var15 >= var4 - 4 && var15 <= var4 + 1) {
                                    var13 = (byte) Block.GRASS.id;
                                    var14 = (byte) Block.DIRT.id;
                                    if (var10) {
                                        var13 = 0;
                                    }

                                    if (var10) {
                                        var14 = (byte) Block.GRAVEL.id;
                                    }

                                    if (var9) {
                                        var13 = (byte) Block.SAND.id;
                                    }

                                    if (var9) {
                                        var14 = (byte) Block.SAND.id;
                                    }
                                }

                                if (var15 < var4 && var13 == 0) {
                                    var13 = (byte) Block.WATER.id;
                                }

                                var12 = var11;
                                if (var15 >= var4 - 1) {
                                    blocks[var16] = var13;
                                } else {
                                    blocks[var16] = var14;
                                }
                            } else if (var12 > 0) {
                                var12--;
                                blocks[var16] = var14;
                            }
                        }
                    }
                }
            }
        }
    }

    @Override
    public WorldChunk getChunk(int chunkX, int chunkZ) {
        this.random.setSeed(chunkX * 341873128712L + chunkZ * 132897987541L);
        byte[] var3 = new byte[32768];
        WorldChunk var4 = new WorldChunk(this.world, var3, chunkX, chunkZ);
        this.buildTerrain(chunkX, chunkZ, var3);
        this.buildSurfaces(chunkX, chunkZ, var3);
        this.cave.place(this, this.world, chunkX, chunkZ, var3);
        var4.populateHeightMap();
        return var4;
    }

    private double[] generateHeightMap(
            double[] heightMap, int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
        if (heightMap == null) {
            heightMap = new double[sizeX * sizeY * sizeZ];
        }

        double var8 = 684.412;
        double var10 = 684.412;
        this.scaleNoiseBuffer =
                this.scaleNoise.getRegion(
                        this.scaleNoiseBuffer, x, y, z, sizeX, 1, sizeZ, 1.0, 0.0, 1.0);
        this.depthNoiseBuffer =
                this.depthNoise.getRegion(
                        this.depthNoiseBuffer, x, y, z, sizeX, 1, sizeZ, 100.0, 0.0, 100.0);
        this.perlinNoiseBuffer =
                this.perlinNoise1.getRegion(
                        this.perlinNoiseBuffer,
                        x,
                        y,
                        z,
                        sizeX,
                        sizeY,
                        sizeZ,
                        var8 / 80.0,
                        var10 / 160.0,
                        var8 / 80.0);
        this.minLimitPerlinNoiseBuffer =
                this.minLimitPerlinNoise.getRegion(
                        this.minLimitPerlinNoiseBuffer,
                        x,
                        y,
                        z,
                        sizeX,
                        sizeY,
                        sizeZ,
                        var8,
                        var10,
                        var8);
        this.maxLimitPerlinNoiseBuffer =
                this.maxLimitPerlinNoise.getRegion(
                        this.maxLimitPerlinNoiseBuffer,
                        x,
                        y,
                        z,
                        sizeX,
                        sizeY,
                        sizeZ,
                        var8,
                        var10,
                        var8);
        int var12 = 0;
        int var13 = 0;

        for (int var14 = 0; var14 < sizeX; var14++) {
            for (int var15 = 0; var15 < sizeZ; var15++) {
                double var16 = (this.scaleNoiseBuffer[var13] + 256.0) / 512.0;
                if (var16 > 1.0) {
                    var16 = 1.0;
                }

                double var18 = 0.0;
                double var20 = this.depthNoiseBuffer[var13] / 8000.0;
                if (var20 < 0.0) {
                    var20 = -var20;
                }

                var20 = var20 * 3.0 - 3.0;
                if (var20 < 0.0) {
                    var20 /= 2.0;
                    if (var20 < -1.0) {
                        var20 = -1.0;
                    }

                    var20 /= 1.4;
                    var20 /= 2.0;
                    var16 = 0.0;
                } else {
                    if (var20 > 1.0) {
                        var20 = 1.0;
                    }

                    var20 /= 6.0;
                }

                var16 += 0.5;
                var20 = var20 * sizeY / 16.0;
                double var22 = sizeY / 2.0 + var20 * 4.0;
                var13++;

                for (int var24 = 0; var24 < sizeY; var24++) {
                    double var25 = 0.0;
                    double var27 = (var24 - var22) * 12.0 / var16;
                    if (var27 < 0.0) {
                        var27 *= 4.0;
                    }

                    double var29 = this.minLimitPerlinNoiseBuffer[var12] / 512.0;
                    double var31 = this.maxLimitPerlinNoiseBuffer[var12] / 512.0;
                    double var33 = (this.perlinNoiseBuffer[var12] / 10.0 + 1.0) / 2.0;
                    if (var33 < 0.0) {
                        var25 = var29;
                    } else if (var33 > 1.0) {
                        var25 = var31;
                    } else {
                        var25 = var29 + (var31 - var29) * var33;
                    }

                    var25 -= var27;
                    if (var24 > sizeY - 4) {
                        double var35 = (var24 - (sizeY - 4)) / 3.0F;
                        var25 = var25 * (1.0 - var35) + -10.0 * var35;
                    }

                    if (var24 < var18) {
                        double var45 = (var18 - var24) / 4.0;
                        if (var45 < 0.0) {
                            var45 = 0.0;
                        }

                        if (var45 > 1.0) {
                            var45 = 1.0;
                        }

                        var25 = var25 * (1.0 - var45) + -10.0 * var45;
                    }

                    heightMap[var12] = var25;
                    var12++;
                }
            }
        }

        return heightMap;
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        return true;
    }

    @Override
    public void populateChunk(ChunkSource source, int chunkX, int chunkZ) {
        FallingBlock.fallImmediately = true;
        int var4 = chunkX * 16;
        int var5 = chunkZ * 16;
        this.random.setSeed(this.world.seed);
        long var6 = this.random.nextLong() / 2L * 2L + 1L;
        long var8 = this.random.nextLong() / 2L * 2L + 1L;
        this.random.setSeed(chunkX * var6 + chunkZ * var8 ^ this.world.seed);
        double var10 = 0.25;

        for (int var12 = 0; var12 < 8; var12++) {
            int var13 = var4 + this.random.nextInt(16) + 8;
            int var14 = this.random.nextInt(128);
            int var15 = var5 + this.random.nextInt(16) + 8;
            new DungeonFeature().place(this.world, this.random, var13, var14, var15);
        }

        for (int var19 = 0; var19 < 10; var19++) {
            int var28 = var4 + this.random.nextInt(16);
            int var37 = this.random.nextInt(128);
            int var55 = var5 + this.random.nextInt(16);
            new ClayPatchFeature(32).place(this.world, this.random, var28, var37, var55);
        }

        for (int var20 = 0; var20 < 20; var20++) {
            int var29 = var4 + this.random.nextInt(16);
            int var38 = this.random.nextInt(128);
            int var56 = var5 + this.random.nextInt(16);
            new VeinFeature(Block.DIRT.id, 32).place(this.world, this.random, var29, var38, var56);
        }

        for (int var21 = 0; var21 < 10; var21++) {
            int var30 = var4 + this.random.nextInt(16);
            int var39 = this.random.nextInt(128);
            int var57 = var5 + this.random.nextInt(16);
            new VeinFeature(Block.GRAVEL.id, 32)
                    .place(this.world, this.random, var30, var39, var57);
        }

        for (int var22 = 0; var22 < 20; var22++) {
            int var31 = var4 + this.random.nextInt(16);
            int var40 = this.random.nextInt(128);
            int var58 = var5 + this.random.nextInt(16);
            new VeinFeature(Block.COAL_ORE.id, 16)
                    .place(this.world, this.random, var31, var40, var58);
        }

        for (int var23 = 0; var23 < 20; var23++) {
            int var32 = var4 + this.random.nextInt(16);
            int var41 = this.random.nextInt(64);
            int var59 = var5 + this.random.nextInt(16);
            new VeinFeature(Block.IRON_ORE.id, 8)
                    .place(this.world, this.random, var32, var41, var59);
        }

        for (int var24 = 0; var24 < 2; var24++) {
            int var33 = var4 + this.random.nextInt(16);
            int var42 = this.random.nextInt(32);
            int var60 = var5 + this.random.nextInt(16);
            new VeinFeature(Block.GOLD_ORE.id, 8)
                    .place(this.world, this.random, var33, var42, var60);
        }

        for (int var25 = 0; var25 < 8; var25++) {
            int var34 = var4 + this.random.nextInt(16);
            int var43 = this.random.nextInt(16);
            int var61 = var5 + this.random.nextInt(16);
            new VeinFeature(Block.REDSTONE_ORE.id, 7)
                    .place(this.world, this.random, var34, var43, var61);
        }

        for (int var26 = 0; var26 < 1; var26++) {
            int var35 = var4 + this.random.nextInt(16);
            int var44 = this.random.nextInt(16);
            int var62 = var5 + this.random.nextInt(16);
            new VeinFeature(Block.DIAMOND_ORE.id, 7)
                    .place(this.world, this.random, var35, var44, var62);
        }

        var10 = 0.5;
        int var27 =
                (int)
                        ((this.forestNoise.getValue(var4 * var10, var5 * var10) / 8.0
                                        + this.random.nextDouble() * 4.0
                                        + 4.0)
                                / 3.0);
        if (var27 < 0) {
            var27 = 0;
        }

        if (this.random.nextInt(10) == 0) {
            var27++;
        }

        Object var36 = new TreeFeature();
        if (this.random.nextInt(10) == 0) {
            var36 = new LargeOakTreeFeature();
        }

        for (int var45 = 0; var45 < var27; var45++) {
            int var63 = var4 + this.random.nextInt(16) + 8;
            int var16 = var5 + this.random.nextInt(16) + 8;
            ((Feature) var36).prepare(1.0, 1.0, 1.0);
            ((Feature) var36)
                    .place(
                            this.world,
                            this.random,
                            var63,
                            this.world.getHeight(var63, var16),
                            var16);
        }

        for (int var46 = 0; var46 < 2; var46++) {
            int var64 = var4 + this.random.nextInt(16) + 8;
            int var73 = this.random.nextInt(128);
            int var17 = var5 + this.random.nextInt(16) + 8;
            new PlantFeature(Block.YELLOW_FLOWER.id)
                    .place(this.world, this.random, var64, var73, var17);
        }

        if (this.random.nextInt(2) == 0) {
            int var47 = var4 + this.random.nextInt(16) + 8;
            int var65 = this.random.nextInt(128);
            int var74 = var5 + this.random.nextInt(16) + 8;
            new PlantFeature(Block.RED_FLOWER.id)
                    .place(this.world, this.random, var47, var65, var74);
        }

        if (this.random.nextInt(4) == 0) {
            int var48 = var4 + this.random.nextInt(16) + 8;
            int var66 = this.random.nextInt(128);
            int var75 = var5 + this.random.nextInt(16) + 8;
            new PlantFeature(Block.BROWN_MUSHROOM.id)
                    .place(this.world, this.random, var48, var66, var75);
        }

        if (this.random.nextInt(8) == 0) {
            int var49 = var4 + this.random.nextInt(16) + 8;
            int var67 = this.random.nextInt(128);
            int var76 = var5 + this.random.nextInt(16) + 8;
            new PlantFeature(Block.RED_MUSHROOM.id)
                    .place(this.world, this.random, var49, var67, var76);
        }

        for (int var50 = 0; var50 < 10; var50++) {
            int var68 = var4 + this.random.nextInt(16) + 8;
            int var77 = this.random.nextInt(128);
            int var82 = var5 + this.random.nextInt(16) + 8;
            new SugarcaneFeature().place(this.world, this.random, var68, var77, var82);
        }

        for (int var51 = 0; var51 < 1; var51++) {
            int var69 = var4 + this.random.nextInt(16) + 8;
            int var78 = this.random.nextInt(128);
            int var83 = var5 + this.random.nextInt(16) + 8;
            new CactusFeature().place(this.world, this.random, var69, var78, var83);
        }

        for (int var52 = 0; var52 < 50; var52++) {
            int var70 = var4 + this.random.nextInt(16) + 8;
            int var79 = this.random.nextInt(this.random.nextInt(120) + 8);
            int var84 = var5 + this.random.nextInt(16) + 8;
            new LiquidFallFeature(Block.FLOWING_WATER.id)
                    .place(this.world, this.random, var70, var79, var84);
        }

        for (int var53 = 0; var53 < 20; var53++) {
            int var71 = var4 + this.random.nextInt(16) + 8;
            int var80 = this.random.nextInt(this.random.nextInt(this.random.nextInt(112) + 8) + 8);
            int var85 = var5 + this.random.nextInt(16) + 8;
            new LiquidFallFeature(Block.FLOWING_LAVA.id)
                    .place(this.world, this.random, var71, var80, var85);
        }

        for (int var54 = var4 + 8 + 0; var54 < var4 + 8 + 16; var54++) {
            for (int var72 = var5 + 8 + 0; var72 < var5 + 8 + 16; var72++) {
                int var81 = this.world.getSurfaceHeight(var54, var72);
                if (this.world.snowCovered
                        && var81 > 0
                        && var81 < 128
                        && this.world.getBlock(var54, var81, var72) == 0
                        && this.world.getMaterial(var54, var81 - 1, var72).blocksMovement()
                        && this.world.getMaterial(var54, var81 - 1, var72) != Material.ICE) {
                    this.world.setBlock(var54, var81, var72, Block.SNOW_LAYER.id);
                }
            }
        }

        FallingBlock.fallImmediately = false;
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
        return true;
    }
}
