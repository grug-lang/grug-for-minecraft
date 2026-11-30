package net.minecraft.world.gen.noise;

import java.util.Random;

public class PerlinNoise extends Noise {
    private ImprovedNoise[] noiseLevels;
    private int levels;

    public PerlinNoise(Random random, int levels) {
        this.levels = levels;
        this.noiseLevels = new ImprovedNoise[levels];

        for (int var3 = 0; var3 < levels; var3++) {
            this.noiseLevels[var3] = new ImprovedNoise(random);
        }
    }

    public double getValue(double x, double y) {
        double var5 = 0.0;
        double var7 = 1.0;

        for (int var9 = 0; var9 < this.levels; var9++) {
            var5 += this.noiseLevels[var9].getValue(x * var7, y * var7) / var7;
            var7 /= 2.0;
        }

        return var5;
    }

    public double[] getRegion(
            double[] values,
            double x,
            double y,
            double z,
            int sizeX,
            int sizeY,
            int sizeZ,
            double scaleX,
            double scaleY,
            double scaleZ) {
        if (values == null) {
            values = new double[sizeX * sizeY * sizeZ];
        } else {
            for (int var17 = 0; var17 < values.length; var17++) {
                values[var17] = 0.0;
            }
        }

        double var20 = 1.0;

        for (int var19 = 0; var19 < this.levels; var19++) {
            this.noiseLevels[var19].add(
                    values,
                    x,
                    y,
                    z,
                    sizeX,
                    sizeY,
                    sizeZ,
                    scaleX * var20,
                    scaleY * var20,
                    scaleZ * var20,
                    var20);
            var20 /= 2.0;
        }

        return values;
    }
}
