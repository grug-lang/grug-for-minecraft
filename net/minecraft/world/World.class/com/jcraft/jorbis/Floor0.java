package com.jcraft.jorbis;

import com.jcraft.jogg.Buffer;

import net.minecraft.util.math.MathHelper;

class Floor0 extends FuncFloor {
    float[] lsp = null;

    @Override
    void pack(Object object, Buffer buffer) {
        Floor0$InfoFloor0 var3 = (Floor0$InfoFloor0) object;
        buffer.write(var3.order, 8);
        buffer.write(var3.rate, 16);
        buffer.write(var3.barkmap, 16);
        buffer.write(var3.ampbits, 6);
        buffer.write(var3.ampdB, 8);
        buffer.write(var3.numbooks - 1, 4);

        for (int var4 = 0; var4 < var3.numbooks; var4++) {
            buffer.write(var3.books[var4], 8);
        }
    }

    @Override
    Object unpack(Info info, Buffer buffer) {
        Floor0$InfoFloor0 var3 = new Floor0$InfoFloor0(this);
        var3.order = buffer.read(8);
        var3.rate = buffer.read(16);
        var3.barkmap = buffer.read(16);
        var3.ampbits = buffer.read(6);
        var3.ampdB = buffer.read(8);
        var3.numbooks = buffer.read(4) + 1;
        if (var3.order >= 1 && var3.rate >= 1 && var3.barkmap >= 1 && var3.numbooks >= 1) {
            for (int var4 = 0; var4 < var3.numbooks; var4++) {
                var3.books[var4] = buffer.read(8);
                if (var3.books[var4] < 0 || var3.books[var4] >= info.books) {
                    return null;
                }
            }

            return var3;
        } else {
            return null;
        }
    }

    @Override
    Object look(DspState dspState, InfoMode infoMode, Object object) {
        Info var5 = dspState.vi;
        Floor0$InfoFloor0 var6 = (Floor0$InfoFloor0) object;
        Floor0$LookFloor0 var7 = new Floor0$LookFloor0(this);
        var7.m = var6.order;
        var7.n = var5.blocksizes[infoMode.blockflag] / 2;
        var7.ln = var6.barkmap;
        var7.vi = var6;
        var7.lpclook.init(var7.ln, var7.m);
        float var4 = var7.ln / toBARK((float) (var6.rate / 2.0));
        var7.linearmap = new int[var7.n];

        for (int var8 = 0; var8 < var7.n; var8++) {
            int var9 = MathHelper.floor(toBARK((float) (var6.rate / 2.0 / var7.n * var8)) * var4);
            if (var9 >= var7.ln) {
                var9 = var7.ln;
            }

            var7.linearmap[var8] = var9;
        }

        return var7;
    }

    static float toBARK(float f) {
        return (float)
                (13.1 * Math.atan(7.4E-4 * f) + 2.24 * Math.atan(f * f * 1.85E-8) + 1.0E-4 * f);
    }

    Object state(Object object) {
        Floor0$EchstateFloor0 var2 = new Floor0$EchstateFloor0(this);
        Floor0$InfoFloor0 var3 = (Floor0$InfoFloor0) object;
        var2.codewords = new int[var3.order];
        var2.curve = new float[var3.barkmap];
        var2.frameno = -1L;
        return var2;
    }

    @Override
    void free_info(Object object) {}

    @Override
    void free_look(Object object) {}

    @Override
    void free_state(Object object) {}

    @Override
    int forward(Block block, Object object, float[] fs, float[] gs, Object object2) {
        return 0;
    }

    int inverse(Block block, Object object, float[] fs) {
        Floor0$LookFloor0 var4 = (Floor0$LookFloor0) object;
        Floor0$InfoFloor0 var5 = var4.vi;
        int var6 = block.opb.read(var5.ampbits);
        if (var6 > 0) {
            int var7 = (1 << var5.ampbits) - 1;
            float var8 = (float) var6 / var7 * var5.ampdB;
            int var9 = block.opb.read(Util.ilog(var5.numbooks));
            if (var9 != -1 && var9 < var5.numbooks) {
                synchronized (this) {
                    if (this.lsp != null && this.lsp.length >= var4.m) {
                        for (int var11 = 0; var11 < var4.m; var11++) {
                            this.lsp[var11] = 0.0F;
                        }
                    } else {
                        this.lsp = new float[var4.m];
                    }

                    CodeBook var17 = block.vd.fullbooks[var5.books[var9]];
                    float var12 = 0.0F;

                    for (int var13 = 0; var13 < var4.m; var13++) {
                        fs[var13] = 0.0F;
                    }

                    for (int var18 = 0; var18 < var4.m; var18 += var17.dim) {
                        if (var17.decodevs(this.lsp, var18, block.opb, 1, -1) == -1) {
                            for (int var14 = 0; var14 < var4.n; var14++) {
                                fs[var14] = 0.0F;
                            }

                            return 0;
                        }
                    }

                    for (int var19 = 0; var19 < var4.m; var12 = this.lsp[var19 - 1]) {
                        for (int var20 = 0; var20 < var17.dim; var19++) {
                            this.lsp[var19] = this.lsp[var19] + var12;
                            var20++;
                        }
                    }

                    Lsp.lsp_to_curve(
                            fs,
                            var4.linearmap,
                            var4.n,
                            var4.ln,
                            this.lsp,
                            var4.m,
                            var8,
                            var5.ampdB);
                    return 1;
                }
            }
        }

        return 0;
    }

    @Override
    Object inverse1(Block block, Object object, Object object2) {
        Floor0$LookFloor0 var4 = (Floor0$LookFloor0) object;
        Floor0$InfoFloor0 var5 = var4.vi;
        float[] var6 = null;
        if (object2 instanceof float[]) {
            var6 = (float[]) object2;
        }

        int var7 = block.opb.read(var5.ampbits);
        if (var7 > 0) {
            int var8 = (1 << var5.ampbits) - 1;
            float var9 = (float) var7 / var8 * var5.ampdB;
            int var10 = block.opb.read(Util.ilog(var5.numbooks));
            if (var10 != -1 && var10 < var5.numbooks) {
                CodeBook var11 = block.vd.fullbooks[var5.books[var10]];
                float var12 = 0.0F;
                if (var6 != null && var6.length >= var4.m + 1) {
                    for (int var13 = 0; var13 < var6.length; var13++) {
                        var6[var13] = 0.0F;
                    }
                } else {
                    var6 = new float[var4.m + 1];
                }

                for (int var15 = 0; var15 < var4.m; var15 += var11.dim) {
                    if (var11.decodev_set(var6, var15, block.opb, var11.dim) == -1) {
                        return null;
                    }
                }

                for (int var16 = 0; var16 < var4.m; var12 = var6[var16 - 1]) {
                    for (int var14 = 0; var14 < var11.dim; var16++) {
                        var6[var16] += var12;
                        var14++;
                    }
                }

                var6[var4.m] = var9;
                return var6;
            }
        }

        return null;
    }

    @Override
    int inverse2(Block block, Object object, Object object2, float[] fs) {
        Floor0$LookFloor0 var5 = (Floor0$LookFloor0) object;
        Floor0$InfoFloor0 var6 = var5.vi;
        if (object2 != null) {
            float[] var9 = (float[]) object2;
            float var8 = var9[var5.m];
            Lsp.lsp_to_curve(fs, var5.linearmap, var5.n, var5.ln, var9, var5.m, var8, var6.ampdB);
            return 1;
        } else {
            for (int var7 = 0; var7 < var5.n; var7++) {
                fs[var7] = 0.0F;
            }

            return 0;
        }
    }

    static float fromdB(float f) {
        return (float) Math.exp(f * 0.11512925);
    }

    static void lsp_to_lpc(float[] fs, float[] gs, int i) {
        int var5 = i / 2;
        float[] var6 = new float[var5];
        float[] var7 = new float[var5];
        float[] var9 = new float[var5 + 1];
        float[] var10 = new float[var5 + 1];
        float[] var12 = new float[var5];
        float[] var13 = new float[var5];

        for (int var3 = 0; var3 < var5; var3++) {
            var6[var3] = (float) (-2.0 * Math.cos(fs[var3 * 2]));
            var7[var3] = (float) (-2.0 * Math.cos(fs[var3 * 2 + 1]));
        }

        int var4;
        for (var4 = 0; var4 < var5; var4++) {
            var9[var4] = 0.0F;
            var10[var4] = 1.0F;
            var12[var4] = 0.0F;
            var13[var4] = 1.0F;
        }

        var10[var4] = 1.0F;
        var9[var4] = 1.0F;

        for (int var15 = 1; var15 < i + 1; var15++) {
            float var11 = 0.0F;
            float var8 = 0.0F;

            for (var4 = 0; var4 < var5; var4++) {
                float var14 = var6[var4] * var10[var4] + var9[var4];
                var9[var4] = var10[var4];
                var10[var4] = var8;
                var8 += var14;
                var14 = var7[var4] * var13[var4] + var12[var4];
                var12[var4] = var13[var4];
                var13[var4] = var11;
                var11 += var14;
            }

            gs[var15 - 1] = (var8 + var10[var4] + var11 - var9[var4]) / 2.0F;
            var10[var4] = var8;
            var9[var4] = var11;
        }
    }

    static void lpc_to_curve(
            float[] fs, float[] gs, float f, Floor0$LookFloor0 lookFloor0, String string, int i) {
        float[] var6 = new float[Math.max(lookFloor0.ln * 2, lookFloor0.m * 2 + 2)];
        if (f == 0.0F) {
            for (int var8 = 0; var8 < lookFloor0.n; var8++) {
                fs[var8] = 0.0F;
            }
        } else {
            lookFloor0.lpclook.lpc_to_curve(var6, gs, f);

            for (int var7 = 0; var7 < lookFloor0.n; var7++) {
                fs[var7] = var6[lookFloor0.linearmap[var7]];
            }
        }
    }
}
