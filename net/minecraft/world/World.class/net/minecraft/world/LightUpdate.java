package net.minecraft.world;

import net.minecraft.block.Block;

public class LightUpdate {
    public final LightType type;
    public int minX;
    public int minY;
    public int minZ;
    public int maxX;
    public int maxY;
    public int maxZ;

    public LightUpdate(LightType type, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.type = type;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public void run(World world) {
        int var2 = this.maxX - this.minX;
        int var3 = this.maxY - this.minY;
        int var4 = this.maxZ - this.minZ;
        int var5 = var2 * var3 * var4;
        if (var5 <= 32768) {
            for (int var6 = this.minX; var6 <= this.maxX; var6++) {
                for (int var7 = this.minZ; var7 <= this.maxZ; var7++) {
                    if (world.isChunkLoaded(var6, 0, var7)) {
                        for (int var8 = this.minY; var8 <= this.maxY; var8++) {
                            if (var8 >= 0 && var8 < 128) {
                                int var9 = world.getLight(this.type, var6, var8, var7);
                                int var10 = 0;
                                int var11 = world.getBlock(var6, var8, var7);
                                int var12 = Block.OPACITIES[var11];
                                if (var12 == 0) {
                                    var12 = 1;
                                }

                                int var13 = 0;
                                if (this.type == LightType.SKY) {
                                    if (world.hasSkyLight(var6, var8, var7)) {
                                        var13 = 15;
                                    }
                                } else if (this.type == LightType.BLOCK) {
                                    var13 = Block.LIGHT[var11];
                                }

                                if (var12 >= 15 && var13 == 0) {
                                    var10 = 0;
                                } else {
                                    int var14 = world.getLight(this.type, var6 - 1, var8, var7);
                                    int var15 = world.getLight(this.type, var6 + 1, var8, var7);
                                    int var16 = world.getLight(this.type, var6, var8 - 1, var7);
                                    int var17 = world.getLight(this.type, var6, var8 + 1, var7);
                                    int var18 = world.getLight(this.type, var6, var8, var7 - 1);
                                    int var19 = world.getLight(this.type, var6, var8, var7 + 1);
                                    var10 = var14;
                                    if (var15 > var14) {
                                        var10 = var15;
                                    }

                                    if (var16 > var10) {
                                        var10 = var16;
                                    }

                                    if (var17 > var10) {
                                        var10 = var17;
                                    }

                                    if (var18 > var10) {
                                        var10 = var18;
                                    }

                                    if (var19 > var10) {
                                        var10 = var19;
                                    }

                                    var10 -= var12;
                                    if (var10 < 0) {
                                        var10 = 0;
                                    }

                                    if (var13 > var10) {
                                        var10 = var13;
                                    }
                                }

                                if (var9 != var10) {
                                    world.setLight(this.type, var6, var8, var7, var10);
                                    int var22 = var10 - 1;
                                    if (var22 < 0) {
                                        var22 = 0;
                                    }

                                    world.updateLightIfOtherThan(
                                            this.type, var6 - 1, var8, var7, var22);
                                    world.updateLightIfOtherThan(
                                            this.type, var6, var8 - 1, var7, var22);
                                    world.updateLightIfOtherThan(
                                            this.type, var6, var8, var7 - 1, var22);
                                    if (var6 + 1 >= this.maxX) {
                                        world.updateLightIfOtherThan(
                                                this.type, var6 + 1, var8, var7, var22);
                                    }

                                    if (var8 + 1 >= this.maxY) {
                                        world.updateLightIfOtherThan(
                                                this.type, var6, var8 + 1, var7, var22);
                                    }

                                    if (var7 + 1 >= this.maxZ) {
                                        world.updateLightIfOtherThan(
                                                this.type, var6, var8, var7 + 1, var22);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public boolean expand(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (minX >= this.minX
                && minY >= this.minY
                && minZ >= this.minZ
                && maxX <= this.maxX
                && maxY <= this.maxY
                && maxZ <= this.maxZ) {
            return true;
        } else {
            byte var7 = 1;
            if (minX >= this.minX - var7
                    && minY >= this.minY - var7
                    && minZ >= this.minZ - var7
                    && maxX <= this.maxX + var7
                    && maxY <= this.maxY + var7
                    && maxZ <= this.maxZ + var7) {
                int var8 = this.maxX - this.minX;
                int var9 = this.maxY - this.minY;
                int var10 = this.maxZ - this.minZ;
                if (minX > this.minX) {
                    minX = this.minX;
                }

                if (minY > this.minY) {
                    minY = this.minY;
                }

                if (minZ > this.minZ) {
                    minZ = this.minZ;
                }

                if (maxX < this.maxX) {
                    maxX = this.maxX;
                }

                if (maxY < this.maxY) {
                    maxY = this.maxY;
                }

                if (maxZ < this.maxZ) {
                    maxZ = this.maxZ;
                }

                int var11 = maxX - minX;
                int var12 = maxY - minY;
                int var13 = maxZ - minZ;
                int var14 = var8 * var9 * var10;
                int var15 = var11 * var12 * var13;
                if (var15 - var14 <= 2) {
                    this.minX = minX;
                    this.minY = minY;
                    this.minZ = minZ;
                    this.maxX = maxX;
                    this.maxY = maxY;
                    this.maxZ = maxZ;
                    return true;
                }
            }

            return false;
        }
    }
}
