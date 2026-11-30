package com.jcraft.jorbis;

class Lpc {
    Drft fft = new Drft();
    int ln;
    int m;

    static float lpc_from_data(float[] fs, float[] gs, int i, int j) {
        float[] var4 = new float[j + 1];
        int var7 = j + 1;

        while (var7-- != 0) {
            float var8 = 0.0F;

            for (int var6 = var7; var6 < i; var6++) {
                var8 += fs[var6] * fs[var6 - var7];
            }

            var4[var7] = var8;
        }

        float var5 = var4[0];

        for (int var10 = 0; var10 < j; var10++) {
            float var13 = -var4[var10 + 1];
            if (var5 == 0.0F) {
                for (int var15 = 0; var15 < j; var15++) {
                    gs[var15] = 0.0F;
                }

                return 0.0F;
            }

            for (int var11 = 0; var11 < var10; var11++) {
                var13 -= gs[var11] * var4[var10 - var11];
            }

            var13 /= var5;
            gs[var10] = var13;

            for (var7 = 0; var7 < var10 / 2; var7++) {
                float var9 = gs[var7];
                gs[var7] += var13 * gs[var10 - 1 - var7];
                gs[var10 - 1 - var7] = gs[var10 - 1 - var7] + var13 * var9;
            }

            if (var10 % 2 != 0) {
                gs[var7] += gs[var7] * var13;
            }

            var5 = (float) (var5 * (1.0 - var13 * var13));
        }

        return var5;
    }

    float lpc_from_curve(float[] fs, float[] gs) {
        int var3 = this.ln;
        float[] var4 = new float[var3 + var3];
        float var5 = (float) (0.5 / var3);

        for (int var6 = 0; var6 < var3; var6++) {
            var4[var6 * 2] = fs[var6] * var5;
            var4[var6 * 2 + 1] = 0.0F;
        }

        var4[var3 * 2 - 1] = fs[var3 - 1] * var5;
        var3 *= 2;
        this.fft.backward(var4);
        int var10 = 0;
        int var7 = var3 / 2;

        while (var10 < var3 / 2) {
            float var8 = var4[var10];
            var4[var10++] = var4[var7];
            var4[var7++] = var8;
        }

        return lpc_from_data(var4, gs, var3, this.m);
    }

    void init(int i, int j) {
        this.ln = i;
        this.m = j;
        this.fft.init(i * 2);
    }

    void clear() {
        this.fft.clear();
    }

    static float FAST_HYPOT(float f, float g) {
        return (float) Math.sqrt(f * f + g * g);
    }

    void lpc_to_curve(float[] fs, float[] gs, float f) {
        for (int var4 = 0; var4 < this.ln * 2; var4++) {
            fs[var4] = 0.0F;
        }

        if (f != 0.0F) {
            for (int var10 = 0; var10 < this.m; var10++) {
                fs[var10 * 2 + 1] = gs[var10] / (4.0F * f);
                fs[var10 * 2 + 2] = -gs[var10] / (4.0F * f);
            }

            this.fft.backward(fs);
            int var11 = this.ln * 2;
            float var5 = (float) (1.0 / f);
            fs[0] = (float) (1.0 / (fs[0] * 2.0F + var5));

            for (int var6 = 1; var6 < this.ln; var6++) {
                float var7 = fs[var6] + fs[var11 - var6];
                float var8 = fs[var6] - fs[var11 - var6];
                float var9 = var7 + var5;
                fs[var6] = (float) (1.0 / FAST_HYPOT(var9, var8));
            }
        }
    }
}
