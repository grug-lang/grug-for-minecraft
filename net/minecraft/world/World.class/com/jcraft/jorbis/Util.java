package com.jcraft.jorbis;

class Util {
    static int ilog(int i) {
        int var1 = 0;

        while (i != 0) {
            var1++;
            i >>>= 1;
        }

        return var1;
    }

    static int ilog2(int i) {
        int var1 = 0;

        while (i > 1) {
            var1++;
            i >>>= 1;
        }

        return var1;
    }

    static int icount(int i) {
        int var1 = 0;

        while (i != 0) {
            var1 += i & 1;
            i >>>= 1;
        }

        return var1;
    }
}
