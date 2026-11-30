package net.minecraft.isom;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;

import javax.imageio.ImageIO;

public class IsomChunkRenderer {
    private float[] colors = new float[768];
    private int[] pixels = new int[5120];
    private int[] height = new int[5120];
    private int[] waterHeight = new int[5120];
    private int[] waterBrightness = new int[5120];
    private int[] depth = new int[34];
    private int[] sprites = new int[768];

    public IsomChunkRenderer() {
        try {
            BufferedImage var1 = ImageIO.read(IsomChunkRenderer.class.getResource("/terrain.png"));
            int[] var2 = new int[65536];
            var1.getRGB(0, 0, 256, 256, var2, 0, 256);

            for (int var3 = 0; var3 < 256; var3++) {
                int var4 = 0;
                int var5 = 0;
                int var6 = 0;
                int var7 = var3 % 16 * 16;
                int var8 = var3 / 16 * 16;
                int var9 = 0;

                for (int var10 = 0; var10 < 16; var10++) {
                    for (int var11 = 0; var11 < 16; var11++) {
                        int var12 = var2[var11 + var7 + (var10 + var8) * 256];
                        int var13 = var12 >> 24 & 0xFF;
                        if (var13 > 128) {
                            var4 += var12 >> 16 & 0xFF;
                            var5 += var12 >> 8 & 0xFF;
                            var6 += var12 & 0xFF;
                            var9++;
                        }
                    }

                    if (var9 == 0) {
                        var9++;
                    }

                    this.colors[var3 * 3 + 0] = var4 / var9;
                    this.colors[var3 * 3 + 1] = var5 / var9;
                    this.colors[var3 * 3 + 2] = var6 / var9;
                }
            }
        } catch (IOException var14) {
            var14.printStackTrace();
        }

        for (int var15 = 0; var15 < 256; var15++) {
            if (Block.BY_ID[var15] != null) {
                this.sprites[var15 * 3 + 0] = Block.BY_ID[var15].getSprite(1);
                this.sprites[var15 * 3 + 1] = Block.BY_ID[var15].getSprite(2);
                this.sprites[var15 * 3 + 2] = Block.BY_ID[var15].getSprite(3);
            }
        }
    }

    public void render(IsomRenderChunk chunk) {
        World var2 = chunk.world;
        if (var2 == null) {
            chunk.empty = true;
            chunk.rendered = true;
        } else {
            int var3 = chunk.chunkX * 16;
            int var4 = chunk.chunkZ * 16;
            int var5 = var3 + 16;
            int var6 = var4 + 16;
            WorldChunk var7 = var2.getChunkAt(chunk.chunkX, chunk.chunkZ);
            if (var7.dummy) {
                chunk.empty = true;
                chunk.rendered = true;
            } else {
                chunk.empty = false;
                Arrays.fill(this.height, 0);
                Arrays.fill(this.waterHeight, 0);
                Arrays.fill(this.depth, 160);

                for (int var8 = var6 - 1; var8 >= var4; var8--) {
                    for (int var9 = var5 - 1; var9 >= var3; var9--) {
                        int var10 = var9 - var3;
                        int var11 = var8 - var4;
                        int var12 = var10 + var11;
                        boolean var13 = true;

                        for (int var14 = 0; var14 < 128; var14++) {
                            int var15 = var11 - var10 - var14 + 160 - 16;
                            if (var15 < this.depth[var12] || var15 < this.depth[var12 + 1]) {
                                Block var16 = Block.BY_ID[var2.getBlock(var9, var14, var8)];
                                if (var16 == null) {
                                    var13 = false;
                                } else if (var16.material == Material.WATER) {
                                    int var17 = var2.getBlock(var9, var14 + 1, var8);
                                    if (var17 == 0
                                            || Block.BY_ID[var17].material != Material.WATER) {
                                        float var18 = var14 / 127.0F * 0.6F + 0.4F;
                                        float var19 =
                                                var2.getBrightness(var9, var14 + 1, var8) * var18;
                                        if (var15 >= 0 && var15 < 160) {
                                            int var20 = var12 + var15 * 32;
                                            if (var12 >= 0
                                                    && var12 <= 32
                                                    && this.waterHeight[var20] <= var14) {
                                                this.waterHeight[var20] = var14;
                                                this.waterBrightness[var20] =
                                                        (int) (var19 * 127.0F);
                                            }

                                            if (var12 >= -1
                                                    && var12 <= 31
                                                    && this.waterHeight[var20 + 1] <= var14) {
                                                this.waterHeight[var20 + 1] = var14;
                                                this.waterBrightness[var20 + 1] =
                                                        (int) (var19 * 127.0F);
                                            }

                                            var13 = false;
                                        }
                                    }
                                } else {
                                    if (var13) {
                                        if (var15 < this.depth[var12]) {
                                            this.depth[var12] = var15;
                                        }

                                        if (var15 < this.depth[var12 + 1]) {
                                            this.depth[var12 + 1] = var15;
                                        }
                                    }

                                    float var24 = var14 / 127.0F * 0.6F + 0.4F;
                                    if (var15 >= 0 && var15 < 160) {
                                        int var25 = var12 + var15 * 32;
                                        int var27 = this.sprites[var16.id * 3 + 0];
                                        float var29 =
                                                (var2.getBrightness(var9, var14 + 1, var8) * 0.8F
                                                                + 0.2F)
                                                        * var24;
                                        if (var12 >= 0 && this.height[var25] <= var14) {
                                            this.height[var25] = var14;
                                            this.pixels[var25] =
                                                    0xFF000000
                                                            | (int)
                                                                            (this.colors[
                                                                                            var27
                                                                                                            * 3
                                                                                                    + 0]
                                                                                    * var29)
                                                                    << 16
                                                            | (int)
                                                                            (this.colors[
                                                                                            var27
                                                                                                            * 3
                                                                                                    + 1]
                                                                                    * var29)
                                                                    << 8
                                                            | (int)
                                                                    (this.colors[var27 * 3 + 2]
                                                                            * var29);
                                        }

                                        if (var12 < 31) {
                                            float var22 = var29 * 0.9F;
                                            if (this.height[var25 + 1] <= var14) {
                                                this.height[var25 + 1] = var14;
                                                this.pixels[var25 + 1] =
                                                        0xFF000000
                                                                | (int)
                                                                                (this.colors[
                                                                                                var27
                                                                                                                * 3
                                                                                                        + 0]
                                                                                        * var22)
                                                                        << 16
                                                                | (int)
                                                                                (this.colors[
                                                                                                var27
                                                                                                                * 3
                                                                                                        + 1]
                                                                                        * var22)
                                                                        << 8
                                                                | (int)
                                                                        (this.colors[var27 * 3 + 2]
                                                                                * var22);
                                            }
                                        }
                                    }

                                    if (var15 >= -1 && var15 < 159) {
                                        int var26 = var12 + (var15 + 1) * 32;
                                        int var28 = this.sprites[var16.id * 3 + 1];
                                        float var30 =
                                                var2.getBrightness(var9 - 1, var14, var8) * 0.8F
                                                        + 0.2F;
                                        int var21 = this.sprites[var16.id * 3 + 2];
                                        float var31 =
                                                var2.getBrightness(var9, var14, var8 + 1) * 0.8F
                                                        + 0.2F;
                                        if (var12 >= 0) {
                                            float var23 = var30 * var24 * 0.6F;
                                            if (this.height[var26] <= var14 - 1) {
                                                this.height[var26] = var14 - 1;
                                                this.pixels[var26] =
                                                        0xFF000000
                                                                | (int)
                                                                                (this.colors[
                                                                                                var28
                                                                                                                * 3
                                                                                                        + 0]
                                                                                        * var23)
                                                                        << 16
                                                                | (int)
                                                                                (this.colors[
                                                                                                var28
                                                                                                                * 3
                                                                                                        + 1]
                                                                                        * var23)
                                                                        << 8
                                                                | (int)
                                                                        (this.colors[var28 * 3 + 2]
                                                                                * var23);
                                            }
                                        }

                                        if (var12 < 31) {
                                            float var32 = var31 * 0.9F * var24 * 0.4F;
                                            if (this.height[var26 + 1] <= var14 - 1) {
                                                this.height[var26 + 1] = var14 - 1;
                                                this.pixels[var26 + 1] =
                                                        0xFF000000
                                                                | (int)
                                                                                (this.colors[
                                                                                                var21
                                                                                                                * 3
                                                                                                        + 0]
                                                                                        * var32)
                                                                        << 16
                                                                | (int)
                                                                                (this.colors[
                                                                                                var21
                                                                                                                * 3
                                                                                                        + 1]
                                                                                        * var32)
                                                                        << 8
                                                                | (int)
                                                                        (this.colors[var21 * 3 + 2]
                                                                                * var32);
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                this.postProcess();
                if (chunk.image == null) {
                    chunk.image = new BufferedImage(32, 160, 2);
                }

                chunk.image.setRGB(0, 0, 32, 160, this.pixels, 0, 32);
                chunk.rendered = true;
            }
        }
    }

    private void postProcess() {
        for (int var1 = 0; var1 < 32; var1++) {
            for (int var2 = 0; var2 < 160; var2++) {
                int var3 = var1 + var2 * 32;
                if (this.height[var3] == 0) {
                    this.pixels[var3] = 0;
                }

                if (this.waterHeight[var3] > this.height[var3]) {
                    int var4 = this.pixels[var3] >> 24 & 0xFF;
                    this.pixels[var3] =
                            ((this.pixels[var3] & 16711422) >> 1) + this.waterBrightness[var3];
                    if (var4 < 128) {
                        this.pixels[var3] = Integer.MIN_VALUE + this.waterBrightness[var3] * 2;
                    } else {
                        this.pixels[var3] = this.pixels[var3] | 0xFF000000;
                    }
                }
            }
        }
    }
}
