package net.minecraft.world.gen.noise;

import java.util.Random;

public class ImprovedNoise extends Noise {
    private int[] permutations = new int[512];
    public double offsetX;
    public double offsetY;
    public double offsetZ;

    public ImprovedNoise() {
        this(new Random());
    }

    public ImprovedNoise(Random random) {
        this.offsetX = random.nextDouble() * 256.0;
        this.offsetY = random.nextDouble() * 256.0;
        this.offsetZ = random.nextDouble() * 256.0;
        int var2 = 0;

        while (var2 < 256) {
            this.permutations[var2] = var2++;
        }

        for (int var5 = 0; var5 < 256; var5++) {
            int var3 = random.nextInt(256 - var5) + var5;
            int var4 = this.permutations[var5];
            this.permutations[var5] = this.permutations[var3];
            this.permutations[var3] = var4;
            this.permutations[var5 + 256] = this.permutations[var5];
        }
    }

    public double noise(double x, double y, double z) {
        double var7 = x + this.offsetX;
        double var9 = y + this.offsetY;
        double var11 = z + this.offsetZ;
        int var13 = (int) var7;
        int var14 = (int) var9;
        int var15 = (int) var11;
        if (var7 < var13) {
            var13--;
        }

        if (var9 < var14) {
            var14--;
        }

        if (var11 < var15) {
            var15--;
        }

        int var16 = var13 & 0xFF;
        int var17 = var14 & 0xFF;
        int var18 = var15 & 0xFF;
        var7 -= var13;
        var9 -= var14;
        var11 -= var15;
        double var19 = var7 * var7 * var7 * (var7 * (var7 * 6.0 - 15.0) + 10.0);
        double var21 = var9 * var9 * var9 * (var9 * (var9 * 6.0 - 15.0) + 10.0);
        double var23 = var11 * var11 * var11 * (var11 * (var11 * 6.0 - 15.0) + 10.0);
        int var25 = this.permutations[var16] + var17;
        int var26 = this.permutations[var25] + var18;
        int var27 = this.permutations[var25 + 1] + var18;
        int var28 = this.permutations[var16 + 1] + var17;
        int var29 = this.permutations[var28] + var18;
        int var30 = this.permutations[var28 + 1] + var18;
        return this.lerp(
                var23,
                this.lerp(
                        var21,
                        this.lerp(
                                var19,
                                this.gradientDot(this.permutations[var26], var7, var9, var11),
                                this.gradientDot(
                                        this.permutations[var29], var7 - 1.0, var9, var11)),
                        this.lerp(
                                var19,
                                this.gradientDot(this.permutations[var27], var7, var9 - 1.0, var11),
                                this.gradientDot(
                                        this.permutations[var30], var7 - 1.0, var9 - 1.0, var11))),
                this.lerp(
                        var21,
                        this.lerp(
                                var19,
                                this.gradientDot(
                                        this.permutations[var26 + 1], var7, var9, var11 - 1.0),
                                this.gradientDot(
                                        this.permutations[var29 + 1],
                                        var7 - 1.0,
                                        var9,
                                        var11 - 1.0)),
                        this.lerp(
                                var19,
                                this.gradientDot(
                                        this.permutations[var27 + 1],
                                        var7,
                                        var9 - 1.0,
                                        var11 - 1.0),
                                this.gradientDot(
                                        this.permutations[var30 + 1],
                                        var7 - 1.0,
                                        var9 - 1.0,
                                        var11 - 1.0))));
    }

    public double lerp(double delta, double min, double max) {
        return min + delta * (max - min);
    }

    public double gradientDot(int hash, double x, double y, double z) {
        int var8 = hash & 15;
        double var9 = var8 < 8 ? x : y;
        double var11 = var8 < 4 ? y : (var8 != 12 && var8 != 14 ? z : x);
        return ((var8 & 1) == 0 ? var9 : -var9) + ((var8 & 2) == 0 ? var11 : -var11);
    }

    public double getValue(double x, double y) {
        return this.noise(x, y, 0.0);
    }

    public void add(
            double[] values,
            double x,
            double y,
            double z,
            int sizeX,
            int sizeY,
            int sizeZ,
            double scaleX,
            double scaleY,
            double scaleZ,
            double noiseScale) {
        int var19 = 0;
        double var20 = 1.0 / noiseScale;
        int var22 = -1;
        int var23 = 0;
        int var24 = 0;
        int var25 = 0;
        int var26 = 0;
        int var27 = 0;
        int var28 = 0;
        double var29 = 0.0;
        double var31 = 0.0;
        double var33 = 0.0;
        double var35 = 0.0;

        for (int var37 = 0; var37 < sizeX; var37++) {
            double var38 = (x + var37) * scaleX + this.offsetX;
            int var40 = (int) var38;
            if (var38 < var40) {
                var40--;
            }

            int var41 = var40 & 0xFF;
            var38 -= var40;
            double var42 = var38 * var38 * var38 * (var38 * (var38 * 6.0 - 15.0) + 10.0);

            for (int var44 = 0; var44 < sizeZ; var44++) {
                double var45 = (z + var44) * scaleZ + this.offsetZ;
                int var47 = (int) var45;
                if (var45 < var47) {
                    var47--;
                }

                int var48 = var47 & 0xFF;
                var45 -= var47;
                double var49 = var45 * var45 * var45 * (var45 * (var45 * 6.0 - 15.0) + 10.0);

                for (int var51 = 0; var51 < sizeY; var51++) {
                    double var52 = (y + var51) * scaleY + this.offsetY;
                    int var54 = (int) var52;
                    if (var52 < var54) {
                        var54--;
                    }

                    int var55 = var54 & 0xFF;
                    var52 -= var54;
                    double var56 = var52 * var52 * var52 * (var52 * (var52 * 6.0 - 15.0) + 10.0);
                    if (var51 == 0 || var55 != var22) {
                        var22 = var55;
                        var23 = this.permutations[var41] + var55;
                        var24 = this.permutations[var23] + var48;
                        var25 = this.permutations[var23 + 1] + var48;
                        var26 = this.permutations[var41 + 1] + var55;
                        var27 = this.permutations[var26] + var48;
                        var28 = this.permutations[var26 + 1] + var48;
                        var29 =
                                this.lerp(
                                        var42,
                                        this.gradientDot(
                                                this.permutations[var24], var38, var52, var45),
                                        this.gradientDot(
                                                this.permutations[var27],
                                                var38 - 1.0,
                                                var52,
                                                var45));
                        var31 =
                                this.lerp(
                                        var42,
                                        this.gradientDot(
                                                this.permutations[var25],
                                                var38,
                                                var52 - 1.0,
                                                var45),
                                        this.gradientDot(
                                                this.permutations[var28],
                                                var38 - 1.0,
                                                var52 - 1.0,
                                                var45));
                        var33 =
                                this.lerp(
                                        var42,
                                        this.gradientDot(
                                                this.permutations[var24 + 1],
                                                var38,
                                                var52,
                                                var45 - 1.0),
                                        this.gradientDot(
                                                this.permutations[var27 + 1],
                                                var38 - 1.0,
                                                var52,
                                                var45 - 1.0));
                        var35 =
                                this.lerp(
                                        var42,
                                        this.gradientDot(
                                                this.permutations[var25 + 1],
                                                var38,
                                                var52 - 1.0,
                                                var45 - 1.0),
                                        this.gradientDot(
                                                this.permutations[var28 + 1],
                                                var38 - 1.0,
                                                var52 - 1.0,
                                                var45 - 1.0));
                    }

                    double var58 = this.lerp(var56, var29, var31);
                    double var60 = this.lerp(var56, var33, var35);
                    double var62 = this.lerp(var49, var58, var60);
                    values[var19++] += var62 * var20;
                }
            }
        }
    }
}
