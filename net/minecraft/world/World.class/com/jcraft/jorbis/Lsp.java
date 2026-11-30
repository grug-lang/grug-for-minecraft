package com.jcraft.jorbis;

class Lsp {
    static final float M_PI = (float) Math.PI;

    static void lsp_to_curve(
            float[] fs, int[] is, int i, int j, float[] gs, int k, float f, float g) {
        float var9 = (float) Math.PI / j;

        for (int var8 = 0; var8 < k; var8++) {
            gs[var8] = Lookup.coslook(gs[var8]);
        }

        int var10 = k / 2 * 2;
        int var18 = 0;

        while (var18 < i) {
            int var11 = is[var18];
            float var12 = 0.70710677F;
            float var13 = 0.70710677F;
            float var14 = Lookup.coslook(var9 * var11);

            for (byte var15 = 0; var15 < var10; var15 += 2) {
                var13 *= gs[var15] - var14;
                var12 *= gs[var15 + 1] - var14;
            }

            if ((k & 1) != 0) {
                var13 *= gs[k - 1] - var14;
                var13 *= var13;
                var12 *= var12 * (1.0F - var14 * var14);
            } else {
                var13 *= var13 * (1.0F + var14);
                var12 *= var12 * (1.0F - var14);
            }

            var13 = var12 + var13;
            int var25 = Float.floatToIntBits(var13);
            int var16 = 2147483647 & var25;
            int var17 = 0;
            if (var16 < 2139095040 && var16 != 0) {
                if (var16 < 8388608) {
                    var13 = (float) (var13 * 3.3554432E7);
                    var25 = Float.floatToIntBits(var13);
                    var16 = 2147483647 & var25;
                    var17 = -25;
                }

                var17 += (var16 >>> 23) - 126;
                var25 = var25 & -2139095041 | 1056964608;
                var13 = Float.intBitsToFloat(var25);
            }

            var13 =
                    Lookup.fromdBlook(
                            f * Lookup.invsqlook(var13) * Lookup.invsq2explook(var17 + k) - g);

            do {
                fs[var18++] *= var13;
            } while (var18 >= i || is[var18] != var11);
        }
    }
}
