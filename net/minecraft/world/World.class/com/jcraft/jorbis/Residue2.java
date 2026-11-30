package com.jcraft.jorbis;

class Residue2 extends Residue0 {
    @Override
    int inverse(Block block, Object object, float[][] fs, int[] is, int i) {
        int var6 = 0;
        var6 = 0;

        while (var6 < i && is[var6] == 0) {
            var6++;
        }

        return var6 == i ? 0 : _2inverse(block, object, fs, i);
    }
}
