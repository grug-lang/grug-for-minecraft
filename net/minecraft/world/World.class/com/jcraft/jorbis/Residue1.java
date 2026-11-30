package com.jcraft.jorbis;

class Residue1 extends Residue0 {
    @Override
    int inverse(Block block, Object object, float[][] fs, int[] is, int i) {
        int var6 = 0;

        for (int var7 = 0; var7 < i; var7++) {
            if (is[var7] != 0) {
                fs[var6++] = fs[var7];
            }
        }

        return var6 != 0 ? _01inverse(block, object, fs, var6, 1) : 0;
    }
}
