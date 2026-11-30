package com.jcraft.jorbis;

class Mdct {
    int n;
    int log2n;
    float[] trig;
    int[] bitrev;
    float scale;
    float[] _x = new float[1024];
    float[] _w = new float[1024];

    void init(int i) {
        this.bitrev = new int[i / 4];
        this.trig = new float[i + i / 4];
        this.log2n = (int) Math.rint(Math.log(i) / Math.log(2.0));
        this.n = i;
        byte var2 = 0;
        byte var3 = 1;
        int var4 = var2 + i / 2;
        int var5 = var4 + 1;
        int var6 = var4 + i / 2;
        int var7 = var6 + 1;

        for (int var8 = 0; var8 < i / 4; var8++) {
            this.trig[var2 + var8 * 2] = (float) Math.cos(Math.PI / i * (4 * var8));
            this.trig[var3 + var8 * 2] = (float) (-Math.sin(Math.PI / i * (4 * var8)));
            this.trig[var4 + var8 * 2] = (float) Math.cos(Math.PI / (2 * i) * (2 * var8 + 1));
            this.trig[var5 + var8 * 2] = (float) Math.sin(Math.PI / (2 * i) * (2 * var8 + 1));
        }

        for (int var13 = 0; var13 < i / 8; var13++) {
            this.trig[var6 + var13 * 2] = (float) Math.cos(Math.PI / i * (4 * var13 + 2));
            this.trig[var7 + var13 * 2] = (float) (-Math.sin(Math.PI / i * (4 * var13 + 2)));
        }

        int var14 = (1 << this.log2n - 1) - 1;
        int var9 = 1 << this.log2n - 2;

        for (int var10 = 0; var10 < i / 8; var10++) {
            int var11 = 0;

            for (int var12 = 0; var9 >>> var12 != 0; var12++) {
                if ((var9 >>> var12 & var10) != 0) {
                    var11 |= 1 << var12;
                }
            }

            this.bitrev[var10 * 2] = ~var11 & var14;
            this.bitrev[var10 * 2 + 1] = var11;
        }

        this.scale = 4.0F / i;
    }

    void clear() {}

    void forward(float[] fs, float[] gs) {}

    synchronized void backward(float[] fs, float[] gs) {
        if (this._x.length < this.n / 2) {
            this._x = new float[this.n / 2];
        }

        if (this._w.length < this.n / 2) {
            this._w = new float[this.n / 2];
        }

        float[] var3 = this._x;
        float[] var4 = this._w;
        int var5 = this.n >>> 1;
        int var6 = this.n >>> 2;
        int var7 = this.n >>> 3;
        int var8 = 1;
        int var9 = 0;
        int var10 = var5;

        for (int var11 = 0; var11 < var7; var11++) {
            var10 -= 2;
            var3[var9++] = -fs[var8 + 2] * this.trig[var10 + 1] - fs[var8] * this.trig[var10];
            var3[var9++] = fs[var8] * this.trig[var10 + 1] - fs[var8 + 2] * this.trig[var10];
            var8 += 4;
        }

        var8 = var5 - 4;

        for (int var24 = 0; var24 < var7; var24++) {
            var10 -= 2;
            var3[var9++] = fs[var8] * this.trig[var10 + 1] + fs[var8 + 2] * this.trig[var10];
            var3[var9++] = fs[var8] * this.trig[var10] - fs[var8 + 2] * this.trig[var10 + 1];
            var8 -= 4;
        }

        float[] var19 = this.mdct_kernel(var3, var4, this.n, var5, var6, var7);
        byte var22 = 0;
        var10 = var5;
        int var25 = var6;
        int var12 = var6 - 1;
        int var13 = var6 + var5;
        int var14 = var13 - 1;

        for (int var15 = 0; var15 < var6; var15++) {
            float var16 = var19[var22] * this.trig[var10 + 1] - var19[var22 + 1] * this.trig[var10];
            float var17 =
                    -(var19[var22] * this.trig[var10] + var19[var22 + 1] * this.trig[var10 + 1]);
            gs[var25] = -var16;
            gs[var12] = var16;
            gs[var13] = var17;
            gs[var14] = var17;
            var25++;
            var12--;
            var13++;
            var14--;
            var22 += 2;
            var10 += 2;
        }
    }

    private float[] mdct_kernel(float[] fs, float[] gs, int i, int j, int k, int l) {
        int var7 = k;
        int var8 = 0;
        int var9 = k;
        int var10 = j;

        for (int var11 = 0; var11 < k; var11++) {
            float var12 = fs[var7] - fs[var8];
            gs[var9 + var11] = fs[var7++] + fs[var8++];
            float var13 = fs[var7] - fs[var8];
            var10 -= 4;
            gs[var11++] = var12 * this.trig[var10] + var13 * this.trig[var10 + 1];
            gs[var11] = var13 * this.trig[var10] - var12 * this.trig[var10 + 1];
            gs[var9 + var11] = fs[var7++] + fs[var8++];
        }

        for (int var32 = 0; var32 < this.log2n - 3; var32++) {
            int var35 = i >>> var32 + 2;
            int var39 = 1 << var32 + 3;
            int var14 = j - 2;
            var10 = 0;

            for (int var16 = 0; var16 < var35 >>> 2; var16++) {
                int var17 = var14;
                var9 = var14 - (var35 >> 1);
                float var18 = this.trig[var10];
                float var20 = this.trig[var10 + 1];
                var14 -= 2;
                var35++;

                for (int var22 = 0; var22 < 2 << var32; var22++) {
                    float var21 = gs[var17] - gs[var9];
                    fs[var17] = gs[var17] + gs[var9];
                    float var10000 = gs[++var17];
                    var9++;
                    float var19 = var10000 - gs[var9];
                    fs[var17] = gs[var17] + gs[var9];
                    fs[var9] = var19 * var18 - var21 * var20;
                    fs[var9 - 1] = var21 * var18 + var19 * var20;
                    var17 -= var35;
                    var9 -= var35;
                }

                var35--;
                var10 += var39;
            }

            float[] var15 = gs;
            gs = fs;
            fs = var15;
        }

        int var33 = i;
        int var37 = 0;
        int var40 = 0;
        int var42 = j - 1;

        for (int var44 = 0; var44 < l; var44++) {
            int var45 = this.bitrev[var37++];
            int var47 = this.bitrev[var37++];
            float var48 = gs[var45] - gs[var47 + 1];
            float var49 = gs[var45 - 1] + gs[var47];
            float var50 = gs[var45] + gs[var47 + 1];
            float var51 = gs[var45 - 1] - gs[var47];
            float var52 = var48 * this.trig[var33];
            float var23 = var49 * this.trig[var33++];
            float var24 = var48 * this.trig[var33];
            float var25 = var49 * this.trig[var33++];
            fs[var40++] = (var50 + var24 + var23) * 0.5F;
            fs[var42--] = (-var51 + var25 - var52) * 0.5F;
            fs[var40++] = (var51 + var25 - var52) * 0.5F;
            fs[var42--] = (var50 - var24 - var23) * 0.5F;
        }

        return fs;
    }
}
