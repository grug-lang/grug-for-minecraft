package com.jcraft.jorbis;

class Drft {
    int n;
    float[] trigcache;
    int[] splitcache;
    static int[] ntryh = new int[] {4, 2, 3, 5};
    static float tpi = (float) (Math.PI * 2);
    static float hsqt2 = 0.70710677F;
    static float taui = 0.8660254F;
    static float taur = -0.5F;
    static float sqrt2 = 1.4142135F;

    void backward(float[] fs) {
        if (this.n != 1) {
            drftb1(this.n, fs, this.trigcache, this.trigcache, this.n, this.splitcache);
        }
    }

    void init(int i) {
        this.n = i;
        this.trigcache = new float[3 * i];
        this.splitcache = new int[32];
        fdrffti(i, this.trigcache, this.splitcache);
    }

    void clear() {
        if (this.trigcache != null) {
            this.trigcache = null;
        }

        if (this.splitcache != null) {
            this.splitcache = null;
        }
    }

    static void drfti1(int i, float[] fs, int j, int[] is) {
        int var8 = 0;
        int var10 = -1;
        int var24 = i;
        int var25 = 0;
        byte var26 = 101;

        while (true) {
            switch (var26) {
                case 101:
                    if (++var10 < 4) {
                        var8 = ntryh[var10];
                    } else {
                        var8 += 2;
                    }
                case 104:
                    int var19 = var24 / var8;
                    int var20 = var24 - var8 * var19;
                    if (var20 != 0) {
                        var26 = 101;
                        break;
                    } else {
                        is[++var25 + 1] = var8;
                        var24 = var19;
                        if (var8 != 2) {
                            var26 = 107;
                            break;
                        } else if (var25 == 1) {
                            var26 = 107;
                            break;
                        } else {
                            for (int var9 = 1; var9 < var25; var9++) {
                                int var14 = var25 - var9 + 1;
                                is[var14 + 1] = is[var14];
                            }

                            is[2] = 2;
                        }
                    }
                case 107:
                    if (var24 == 1) {
                        is[0] = i;
                        is[1] = var25;
                        float var5 = tpi / i;
                        int var18 = 0;
                        int var23 = var25 - 1;
                        int var12 = 1;
                        if (var23 == 0) {
                            return;
                        }

                        for (int var11 = 0; var11 < var23; var11++) {
                            int var17 = is[var11 + 2];
                            int var15 = 0;
                            int var13 = var12 * var17;
                            int var21 = i / var13;
                            int var22 = var17 - 1;

                            for (int var29 = 0; var29 < var22; var29++) {
                                var15 += var12;
                                int var27 = var18;
                                float var6 = var15 * var5;
                                float var7 = 0.0F;

                                for (byte var16 = 2; var16 < var21; var16 += 2) {
                                    float var4 = ++var7 * var6;
                                    fs[j + var27++] = (float) Math.cos(var4);
                                    fs[j + var27++] = (float) Math.sin(var4);
                                }

                                var18 += var21;
                            }

                            var12 = var13;
                        }

                        return;
                    }

                    var26 = 104;
            }
        }
    }

    static void fdrffti(int i, float[] fs, int[] is) {
        if (i != 1) {
            drfti1(i, fs, i, is);
        }
    }

    static void dradf2(int i, int j, float[] fs, float[] gs, float[] hs, int k) {
        int var11 = 0;
        int var12;
        int var10 = var12 = j * i;
        int var13 = i << 1;

        for (int var7 = 0; var7 < j; var7++) {
            gs[var11 << 1] = fs[var11] + fs[var12];
            gs[(var11 << 1) + var13 - 1] = fs[var11] - fs[var12];
            var11 += i;
            var12 += i;
        }

        if (i >= 2) {
            if (i != 2) {
                var11 = 0;
                var12 = var10;

                for (int var17 = 0; var17 < j; var17++) {
                    var13 = var12;
                    int var14 = (var11 << 1) + (i << 1);
                    int var15 = var11;
                    int var16 = var11 + var11;

                    for (byte var6 = 2; var6 < i; var6 += 2) {
                        var13 += 2;
                        var14 -= 2;
                        var15 += 2;
                        var16 += 2;
                        float var9 =
                                hs[k + var6 - 2] * fs[var13 - 1] + hs[k + var6 - 1] * fs[var13];
                        float var8 =
                                hs[k + var6 - 2] * fs[var13] - hs[k + var6 - 1] * fs[var13 - 1];
                        gs[var16] = fs[var15] + var8;
                        gs[var14] = var8 - fs[var15];
                        gs[var16 - 1] = fs[var15 - 1] + var9;
                        gs[var14 - 1] = fs[var15 - 1] - var9;
                    }

                    var11 += i;
                    var12 += i;
                }

                if (i % 2 == 1) {
                    return;
                }
            }

            var11 = i;
            var13 = var12 = i - 1;
            var12 += var10;

            for (int var18 = 0; var18 < j; var18++) {
                gs[var11] = -fs[var12];
                gs[var11 - 1] = fs[var13];
                var11 += i << 1;
                var12 += i;
                var13 += i;
            }
        }
    }

    static void dradf4(
            int i,
            int j,
            float[] fs,
            float[] gs,
            float[] hs,
            int k,
            float[] is,
            int l,
            float[] js,
            int m) {
        int var12 = j * i;
        int var13 = var12;
        int var16 = var12 << 1;
        int var14 = var12 + (var12 << 1);
        int var15 = 0;

        for (int var11 = 0; var11 < j; var11++) {
            float var29 = fs[var13] + fs[var14];
            float var30 = fs[var15] + fs[var16];
            int var17;
            gs[var17 = var15 << 2] = var29 + var30;
            gs[(i << 2) + var17 - 1] = var30 - var29;
            int var45;
            gs[(var45 = var17 + (i << 1)) - 1] = fs[var15] - fs[var16];
            gs[var45] = fs[var14] - fs[var13];
            var13 += i;
            var14 += i;
            var15 += i;
            var16 += i;
        }

        if (i >= 2) {
            if (i != 2) {
                var13 = 0;

                for (int var33 = 0; var33 < j; var33++) {
                    var14 = var13;
                    var16 = var13 << 2;
                    int var18;
                    int var46 = (var18 = i << 1) + var16;

                    for (byte var10 = 2; var10 < i; var10 += 2) {
                        var14 += 2;
                        var16 += 2;
                        var46 -= 2;
                        var15 = var14 + var12;
                        float var22 =
                                hs[k + var10 - 2] * fs[var15 - 1] + hs[k + var10 - 1] * fs[var15];
                        float var19 =
                                hs[k + var10 - 2] * fs[var15] - hs[k + var10 - 1] * fs[var15 - 1];
                        var15 += var12;
                        float var23 =
                                is[l + var10 - 2] * fs[var15 - 1] + is[l + var10 - 1] * fs[var15];
                        float var20 =
                                is[l + var10 - 2] * fs[var15] - is[l + var10 - 1] * fs[var15 - 1];
                        var15 += var12;
                        float var24 =
                                js[m + var10 - 2] * fs[var15 - 1] + js[m + var10 - 1] * fs[var15];
                        float var21 =
                                js[m + var10 - 2] * fs[var15] - js[m + var10 - 1] * fs[var15 - 1];
                        float var50 = var22 + var24;
                        float var32 = var24 - var22;
                        float var25 = var19 + var21;
                        float var28 = var19 - var21;
                        float var26 = fs[var14] + var20;
                        float var27 = fs[var14] - var20;
                        float var52 = fs[var14 - 1] + var23;
                        float var31 = fs[var14 - 1] - var23;
                        gs[var16 - 1] = var50 + var52;
                        gs[var16] = var25 + var26;
                        gs[var46 - 1] = var31 - var28;
                        gs[var46] = var32 - var27;
                        gs[var16 + var18 - 1] = var28 + var31;
                        gs[var16 + var18] = var32 + var27;
                        gs[var46 + var18 - 1] = var52 - var50;
                        gs[var46 + var18] = var25 - var26;
                    }

                    var13 += i;
                }

                if ((i & 1) != 0) {
                    return;
                }
            }

            var14 = (var13 = var12 + i - 1) + (var12 << 1);
            var15 = i << 2;
            var16 = i;
            int var47 = i << 1;
            int var48 = i;

            for (int var34 = 0; var34 < j; var34++) {
                float var49 = -hsqt2 * (fs[var13] + fs[var14]);
                float var51 = hsqt2 * (fs[var13] - fs[var14]);
                gs[var16 - 1] = var51 + fs[var48 - 1];
                gs[var16 + var47 - 1] = fs[var48 - 1] - var51;
                gs[var16] = var49 - fs[var13 + var12];
                gs[var16 + var47] = var49 + fs[var13 + var12];
                var13 += i;
                var14 += i;
                var16 += var15;
                var48 += i;
            }
        }
    }

    static void dradfg(
            int i,
            int j,
            int k,
            int l,
            float[] fs,
            float[] gs,
            float[] hs,
            float[] is,
            float[] js,
            float[] ks,
            int m) {
        int var22 = 0;
        float var38 = 0.0F;
        float var40 = 0.0F;
        float var39 = tpi / j;
        var38 = (float) Math.cos(var39);
        var40 = (float) Math.sin(var39);
        int var12 = j + 1 >> 1;
        int var44 = j;
        int var43 = i;
        int var37 = i - 1 >> 1;
        int var20 = k * i;
        int var30 = j * i;
        short var45 = 100;

        while (true) {
            switch (var45) {
                case 101:
                    if (i == 1) {
                        var45 = 119;
                        break;
                    } else {
                        for (int var18 = 0; var18 < l; var18++) {
                            js[var18] = hs[var18];
                        }

                        int var81 = 0;

                        for (int var56 = 1; var56 < j; var56++) {
                            var81 += var20;
                            var22 = var81;

                            for (int var67 = 0; var67 < k; var67++) {
                                is[var22] = gs[var22];
                                var22 += i;
                            }
                        }

                        int var19 = -i;
                        var81 = 0;
                        if (var37 > k) {
                            for (int var58 = 1; var58 < j; var58++) {
                                var81 += var20;
                                var19 += i;
                                var22 = -i + var81;

                                for (int var69 = 0; var69 < k; var69++) {
                                    int var46 = var19 - 1;
                                    var22 += i;
                                    int var97 = var22;

                                    for (byte var50 = 2; var50 < i; var50 += 2) {
                                        var46 += 2;
                                        var97 += 2;
                                        is[var97 - 1] =
                                                ks[m + var46 - 1] * gs[var97 - 1]
                                                        + ks[m + var46] * gs[var97];
                                        is[var97] =
                                                ks[m + var46 - 1] * gs[var97]
                                                        - ks[m + var46] * gs[var97 - 1];
                                    }
                                }
                            }
                        } else {
                            for (int var57 = 1; var57 < j; var57++) {
                                var19 += i;
                                int var11 = var19 - 1;
                                var81 += var20;
                                var22 = var81;

                                for (byte var49 = 2; var49 < i; var49 += 2) {
                                    var11 += 2;
                                    var22 += 2;
                                    int var96 = var22;

                                    for (int var68 = 0; var68 < k; var68++) {
                                        is[var96 - 1] =
                                                ks[m + var11 - 1] * gs[var96 - 1]
                                                        + ks[m + var11] * gs[var96];
                                        is[var96] =
                                                ks[m + var11 - 1] * gs[var96]
                                                        - ks[m + var11] * gs[var96 - 1];
                                        var96 += i;
                                    }
                                }
                            }
                        }

                        var81 = 0;
                        var22 = var44 * var20;
                        if (var37 < k) {
                            for (int var59 = 1; var59 < var12; var59++) {
                                var81 += var20;
                                var22 -= var20;
                                int var98 = var81;
                                int var105 = var22;

                                for (byte var51 = 2; var51 < i; var51 += 2) {
                                    var98 += 2;
                                    var105 += 2;
                                    int var113 = var98 - i;
                                    int var119 = var105 - i;

                                    for (int var70 = 0; var70 < k; var70++) {
                                        var113 += i;
                                        var119 += i;
                                        gs[var113 - 1] = is[var113 - 1] + is[var119 - 1];
                                        gs[var119 - 1] = is[var113] - is[var119];
                                        gs[var113] = is[var113] + is[var119];
                                        gs[var119] = is[var119 - 1] - is[var113 - 1];
                                    }
                                }
                            }
                        } else {
                            for (int var60 = 1; var60 < var12; var60++) {
                                var81 += var20;
                                var22 -= var20;
                                int var99 = var81;
                                int var106 = var22;

                                for (int var71 = 0; var71 < k; var71++) {
                                    int var114 = var99;
                                    int var120 = var106;

                                    for (byte var52 = 2; var52 < i; var52 += 2) {
                                        var114 += 2;
                                        var120 += 2;
                                        gs[var114 - 1] = is[var114 - 1] + is[var120 - 1];
                                        gs[var120 - 1] = is[var114] - is[var120];
                                        gs[var114] = is[var114] + is[var120];
                                        gs[var120] = is[var120 - 1] - is[var114 - 1];
                                    }

                                    var99 += i;
                                    var106 += i;
                                }
                            }
                        }
                    }
                case 119:
                    for (int var74 = 0; var74 < l; var74++) {
                        hs[var74] = js[var74];
                    }

                    int var84 = 0;
                    var22 = var44 * l;

                    for (int var61 = 1; var61 < var12; var61++) {
                        var84 += var20;
                        var22 -= var20;
                        int var100 = var84 - i;
                        int var107 = var22 - i;

                        for (int var72 = 0; var72 < k; var72++) {
                            var100 += i;
                            var107 += i;
                            gs[var100] = is[var100] + is[var107];
                            gs[var107] = is[var107] - is[var100];
                        }
                    }

                    float var34 = 1.0F;
                    float var32 = 0.0F;
                    var84 = 0;
                    var22 = var44 * l;
                    int var101 = (j - 1) * l;

                    for (int var16 = 1; var16 < var12; var16++) {
                        var84 += l;
                        var22 -= l;
                        float var41 = var38 * var34 - var40 * var32;
                        var32 = var38 * var32 + var40 * var34;
                        var34 = var41;
                        int var108 = var84;
                        int var115 = var22;
                        int var121 = var101;
                        int var125 = l;

                        for (int var75 = 0; var75 < l; var75++) {
                            js[var108++] = hs[var75] + var34 * hs[var125++];
                            js[var115++] = var32 * hs[var121++];
                        }

                        float var31 = var34;
                        float var36 = var32;
                        float var35 = var34;
                        float var33 = var32;
                        var108 = l;
                        var115 = (var44 - 1) * l;

                        for (int var62 = 2; var62 < var12; var62++) {
                            var108 += l;
                            var115 -= l;
                            float var42 = var31 * var35 - var36 * var33;
                            var33 = var31 * var33 + var36 * var35;
                            var35 = var42;
                            var121 = var84;
                            var125 = var22;
                            int var128 = var108;
                            int var130 = var115;

                            for (int var76 = 0; var76 < l; var76++) {
                                js[var121++] += var35 * hs[var128++];
                                js[var125++] += var33 * hs[var130++];
                            }
                        }
                    }

                    var84 = 0;

                    for (int var63 = 1; var63 < var12; var63++) {
                        var84 += l;
                        var22 = var84;

                        for (int var77 = 0; var77 < l; var77++) {
                            js[var77] += hs[var22++];
                        }
                    }

                    if (i < k) {
                        var45 = 132;
                        break;
                    }

                    var84 = 0;
                    var22 = 0;

                    for (int var73 = 0; var73 < k; var73++) {
                        var101 = var84;
                        int var110 = var22;

                        for (int var53 = 0; var53 < i; var53++) {
                            fs[var110++] = is[var101++];
                        }

                        var84 += i;
                        var22 += var30;
                    }

                    var45 = 135;
                    break;
                case 132:
                    for (int var47 = 0; var47 < i; var47++) {
                        int var78 = var47;
                        var22 = var47;

                        for (int var64 = 0; var64 < k; var64++) {
                            fs[var22] = is[var78];
                            var78 += i;
                            var22 += var30;
                        }
                    }
                case 135:
                    int var79 = 0;
                    var22 = i << 1;
                    int var94 = 0;
                    int var103 = var44 * var20;

                    for (int var54 = 1; var54 < var12; var54++) {
                        var79 += var22;
                        var94 += var20;
                        var103 -= var20;
                        int var111 = var79;
                        int var117 = var94;
                        int var123 = var103;

                        for (int var65 = 0; var65 < k; var65++) {
                            fs[var111 - 1] = is[var117];
                            fs[var111] = is[var123];
                            var111 += var30;
                            var117 += i;
                            var123 += i;
                        }
                    }

                    if (i == 1) {
                        return;
                    }

                    if (var37 >= k) {
                        var79 = -i;
                        var94 = 0;
                        var103 = 0;
                        int var112 = var44 * var20;

                        for (int var55 = 1; var55 < var12; var55++) {
                            var79 += var22;
                            var94 += var22;
                            var103 += var20;
                            var112 -= var20;
                            int var118 = var79;
                            int var124 = var94;
                            int var127 = var103;
                            int var129 = var112;

                            for (int var66 = 0; var66 < k; var66++) {
                                for (byte var48 = 2; var48 < i; var48 += 2) {
                                    int var17 = var43 - var48;
                                    fs[var48 + var124 - 1] =
                                            is[var48 + var127 - 1] + is[var48 + var129 - 1];
                                    fs[var17 + var118 - 1] =
                                            is[var48 + var127 - 1] - is[var48 + var129 - 1];
                                    fs[var48 + var124] = is[var48 + var127] + is[var48 + var129];
                                    fs[var17 + var118] = is[var48 + var129] - is[var48 + var127];
                                }

                                var118 += var30;
                                var124 += var30;
                                var127 += i;
                                var129 += i;
                            }
                        }

                        return;
                    }

                    var45 = 141;
                    break;
                case 141:
                    int var21 = -i;
                    int var23 = 0;
                    int var24 = 0;
                    int var25 = var44 * var20;

                    for (int var14 = 1; var14 < var12; var14++) {
                        var21 += var22;
                        var23 += var22;
                        var24 += var20;
                        var25 -= var20;

                        for (byte var13 = 2; var13 < i; var13 += 2) {
                            int var26 = var43 + var21 - var13;
                            int var27 = var13 + var23;
                            int var28 = var13 + var24;
                            int var29 = var13 + var25;

                            for (int var15 = 0; var15 < k; var15++) {
                                fs[var27 - 1] = is[var28 - 1] + is[var29 - 1];
                                fs[var26 - 1] = is[var28 - 1] - is[var29 - 1];
                                fs[var27] = is[var28] + is[var29];
                                fs[var26] = is[var29] - is[var28];
                                var26 += var30;
                                var27 += var30;
                                var28 += i;
                                var29 += i;
                            }
                        }
                    }

                    return;
            }
        }
    }

    static void drftf1(int i, float[] fs, float[] gs, float[] hs, int[] is) {
        int var11 = is[1];
        int var9 = 1;
        int var8 = i;
        int var13 = i;

        for (int var6 = 0; var6 < var11; var6++) {
            int var10 = var11 - var6;
            int var12 = is[var10 + 1];
            int var7 = var8 / var12;
            int var14 = i / var8;
            int var15 = var14 * var7;
            var13 -= (var12 - 1) * var14;
            var9 = 1 - var9;
            byte var18 = 100;

            label59:
            while (true) {
                switch (var18) {
                    case 100:
                        if (var12 != 4) {
                            var18 = 102;
                        } else {
                            int var16 = var13 + var14;
                            int var17 = var16 + var14;
                            if (var9 != 0) {
                                dradf4(
                                        var14, var7, gs, fs, hs, var13 - 1, hs, var16 - 1, hs,
                                        var17 - 1);
                            } else {
                                dradf4(
                                        var14, var7, fs, gs, hs, var13 - 1, hs, var16 - 1, hs,
                                        var17 - 1);
                            }

                            var18 = 110;
                        }
                    case 101:
                    case 105:
                    case 106:
                    case 107:
                    case 108:
                    default:
                        break;
                    case 102:
                        if (var12 != 2) {
                            var18 = 104;
                        } else if (var9 != 0) {
                            var18 = 103;
                        } else {
                            dradf2(var14, var7, fs, gs, hs, var13 - 1);
                            var18 = 110;
                        }
                        break;
                    case 103:
                        dradf2(var14, var7, gs, fs, hs, var13 - 1);
                    case 104:
                        if (var14 == 1) {
                            var9 = 1 - var9;
                        }

                        if (var9 != 0) {
                            var18 = 109;
                        } else {
                            dradfg(var14, var12, var7, var15, fs, fs, fs, gs, gs, hs, var13 - 1);
                            var9 = 1;
                            var18 = 110;
                        }
                        break;
                    case 109:
                        dradfg(var14, var12, var7, var15, gs, gs, gs, fs, fs, hs, var13 - 1);
                        var9 = 0;
                    case 110:
                        break label59;
                }
            }

            var8 = var7;
        }

        if (var9 != 1) {
            for (int var5 = 0; var5 < i; var5++) {
                fs[var5] = gs[var5];
            }
        }
    }

    static void dradb2(int i, int j, float[] fs, float[] gs, float[] hs, int k) {
        int var8 = j * i;
        int var9 = 0;
        int var10 = 0;
        int var11 = (i << 1) - 1;

        for (int var7 = 0; var7 < j; var7++) {
            gs[var9] = fs[var10] + fs[var11 + var10];
            gs[var9 + var8] = fs[var10] - fs[var11 + var10];
            var10 = (var9 += i) << 1;
        }

        if (i >= 2) {
            if (i != 2) {
                var9 = 0;
                var10 = 0;

                for (int var17 = 0; var17 < j; var17++) {
                    var11 = var9;
                    int var12 = var10;
                    int var13 = var10 + (i << 1);
                    int var14 = var8 + var9;

                    for (byte var6 = 2; var6 < i; var6 += 2) {
                        var11 += 2;
                        var12 += 2;
                        var13 -= 2;
                        var14 += 2;
                        gs[var11 - 1] = fs[var12 - 1] + fs[var13 - 1];
                        float var16 = fs[var12 - 1] - fs[var13 - 1];
                        gs[var11] = fs[var12] - fs[var13];
                        float var15 = fs[var12] + fs[var13];
                        gs[var14 - 1] = hs[k + var6 - 2] * var16 - hs[k + var6 - 1] * var15;
                        gs[var14] = hs[k + var6 - 2] * var15 + hs[k + var6 - 1] * var16;
                    }

                    var10 = (var9 += i) << 1;
                }

                if (i % 2 == 1) {
                    return;
                }
            }

            var9 = i - 1;
            var10 = i - 1;

            for (int var18 = 0; var18 < j; var18++) {
                gs[var9] = fs[var10] + fs[var10];
                gs[var9 + var8] = -(fs[var10 + 1] + fs[var10 + 1]);
                var9 += i;
                var10 += i << 1;
            }
        }
    }

    static void dradb3(int i, int j, float[] fs, float[] gs, float[] hs, int k, float[] is, int l) {
        int var10 = j * i;
        int var11 = 0;
        int var12 = var10 << 1;
        int var13 = i << 1;
        int var14 = i + (i << 1);
        int var15 = 0;

        for (int var9 = 0; var9 < j; var9++) {
            float var30 = fs[var13 - 1] + fs[var13 - 1];
            float var25 = fs[var15] + taur * var30;
            gs[var11] = fs[var15] + var30;
            float var22 = taui * (fs[var13] + fs[var13]);
            gs[var11 + var10] = var25 - var22;
            gs[var11 + var12] = var25 + var22;
            var11 += i;
            var13 += var14;
            var15 += var14;
        }

        if (i != 1) {
            var11 = 0;
            var13 = i << 1;

            for (int var31 = 0; var31 < j; var31++) {
                int var17 = var11 + (var11 << 1);
                int var16 = var15 = var17 + var13;
                int var18 = var11;
                int var19;
                int var20 = (var19 = var11 + var10) + var10;

                for (byte var8 = 2; var8 < i; var8 += 2) {
                    var15 += 2;
                    var16 -= 2;
                    var17 += 2;
                    var18 += 2;
                    var19 += 2;
                    var20 += 2;
                    float var37 = fs[var15 - 1] + fs[var16 - 1];
                    float var36 = fs[var17 - 1] + taur * var37;
                    gs[var18 - 1] = fs[var17 - 1] + var37;
                    float var29 = fs[var15] - fs[var16];
                    float var21 = fs[var17] + taur * var29;
                    gs[var18] = fs[var17] + var29;
                    float var26 = taui * (fs[var15 - 1] - fs[var16 - 1]);
                    float var35 = taui * (fs[var15] + fs[var16]);
                    float var27 = var36 - var35;
                    float var28 = var36 + var35;
                    float var23 = var21 + var26;
                    float var24 = var21 - var26;
                    gs[var19 - 1] = hs[k + var8 - 2] * var27 - hs[k + var8 - 1] * var23;
                    gs[var19] = hs[k + var8 - 2] * var23 + hs[k + var8 - 1] * var27;
                    gs[var20 - 1] = is[l + var8 - 2] * var28 - is[l + var8 - 1] * var24;
                    gs[var20] = is[l + var8 - 2] * var24 + is[l + var8 - 1] * var28;
                }

                var11 += i;
            }
        }
    }

    static void dradb4(
            int i,
            int j,
            float[] fs,
            float[] gs,
            float[] hs,
            int k,
            float[] is,
            int l,
            float[] js,
            int m) {
        int var12 = j * i;
        int var13 = 0;
        int var14 = i << 2;
        int var15 = 0;
        int var18 = i << 1;

        for (int var11 = 0; var11 < j; var11++) {
            int var16 = var15 + var18;
            float var33 = fs[var16 - 1] + fs[var16 - 1];
            float var34 = fs[var16] + fs[var16];
            int var43;
            float var31 = fs[var15] - fs[(var43 = var16 + var18) - 1];
            float var32 = fs[var15] + fs[var43 - 1];
            gs[var13] = var32 + var33;
            int var17;
            gs[var17 = var13 + var12] = var31 - var34;
            int var46;
            gs[var46 = var17 + var12] = var32 - var33;
            gs[var17 = var46 + var12] = var31 + var34;
            var13 += i;
            var15 += var14;
        }

        if (i >= 2) {
            if (i != 2) {
                var13 = 0;

                for (int var35 = 0; var35 < j; var35++) {
                    int var44;
                    int var48 = (var44 = var15 = (var14 = var13 << 2) + var18) + var18;
                    int var19 = var13;

                    for (byte var10 = 2; var10 < i; var10 += 2) {
                        var14 += 2;
                        var15 += 2;
                        var44 -= 2;
                        var48 -= 2;
                        var19 += 2;
                        float var27 = fs[var14] + fs[var48];
                        float var28 = fs[var14] - fs[var48];
                        float var29 = fs[var15] - fs[var44];
                        float var61 = fs[var15] + fs[var44];
                        float var56 = fs[var14 - 1] - fs[var48 - 1];
                        float var58 = fs[var14 - 1] + fs[var48 - 1];
                        float var30 = fs[var15 - 1] - fs[var44 - 1];
                        float var60 = fs[var15 - 1] + fs[var44 - 1];
                        gs[var19 - 1] = var58 + var60;
                        float var25 = var58 - var60;
                        gs[var19] = var28 + var29;
                        float var22 = var28 - var29;
                        float var24 = var56 - var61;
                        float var26 = var56 + var61;
                        float var21 = var27 + var30;
                        float var23 = var27 - var30;
                        int var20;
                        gs[(var20 = var19 + var12) - 1] =
                                hs[k + var10 - 2] * var24 - hs[k + var10 - 1] * var21;
                        gs[var20] = hs[k + var10 - 2] * var21 + hs[k + var10 - 1] * var24;
                        int var52;
                        gs[(var52 = var20 + var12) - 1] =
                                is[l + var10 - 2] * var25 - is[l + var10 - 1] * var22;
                        gs[var52] = is[l + var10 - 2] * var22 + is[l + var10 - 1] * var25;
                        gs[(var20 = var52 + var12) - 1] =
                                js[m + var10 - 2] * var26 - js[m + var10 - 1] * var23;
                        gs[var20] = js[m + var10 - 2] * var23 + js[m + var10 - 1] * var26;
                    }

                    var13 += i;
                }

                if (i % 2 == 1) {
                    return;
                }
            }

            var13 = i;
            var14 = i << 2;
            var15 = i - 1;
            int var45 = i + (i << 1);

            for (int var36 = 0; var36 < j; var36++) {
                float var54 = fs[var13] + fs[var45];
                float var55 = fs[var45] - fs[var13];
                float var57 = fs[var13 - 1] - fs[var45 - 1];
                float var59 = fs[var13 - 1] + fs[var45 - 1];
                gs[var15] = var59 + var59;
                int var49;
                gs[var49 = var15 + var12] = sqrt2 * (var57 - var54);
                int var50;
                gs[var50 = var49 + var12] = var55 + var55;
                gs[var49 = var50 + var12] = -sqrt2 * (var57 + var54);
                var15 += i;
                var13 += var14;
                var45 += var14;
            }
        }
    }

    static void dradbg(
            int i,
            int j,
            int k,
            int l,
            float[] fs,
            float[] gs,
            float[] hs,
            float[] is,
            float[] js,
            float[] ks,
            int m) {
        int var12 = 0;
        int var19 = 0;
        int var29 = 0;
        int var38 = 0;
        float var39 = 0.0F;
        float var41 = 0.0F;
        int var44 = 0;
        short var45 = 100;

        while (true) {
            switch (var45) {
                case 100:
                    var29 = j * i;
                    var19 = k * i;
                    float var40 = tpi / j;
                    var39 = (float) Math.cos(var40);
                    var41 = (float) Math.sin(var40);
                    var38 = i - 1 >>> 1;
                    var44 = j;
                    var12 = j + 1 >>> 1;
                    if (i < k) {
                        var45 = 103;
                        break;
                    }

                    int var89 = 0;
                    int var101 = 0;

                    for (int var73 = 0; var73 < k; var73++) {
                        int var111 = var89;
                        int var119 = var101;

                        for (int var53 = 0; var53 < i; var53++) {
                            is[var111] = fs[var119];
                            var111++;
                            var119++;
                        }

                        var89 += i;
                        var101 += var29;
                    }

                    var45 = 106;
                    break;
                case 103:
                    int var86 = 0;

                    for (int var51 = 0; var51 < i; var51++) {
                        int var98 = var86;
                        int var108 = var86;

                        for (int var70 = 0; var70 < k; var70++) {
                            is[var98] = fs[var108];
                            var98 += i;
                            var108 += var29;
                        }

                        var86++;
                    }
                case 106:
                    int var87 = 0;
                    int var99 = var44 * var19;
                    int var124;
                    int var134 = var124 = i << 1;

                    for (int var62 = 1; var62 < var12; var62++) {
                        var87 += var19;
                        var99 -= var19;
                        int var109 = var87;
                        int var117 = var99;
                        int var130 = var124;

                        for (int var71 = 0; var71 < k; var71++) {
                            is[var109] = fs[var130 - 1] + fs[var130 - 1];
                            is[var117] = fs[var130] + fs[var130];
                            var109 += i;
                            var117 += i;
                            var130 += var29;
                        }

                        var124 += var134;
                    }

                    if (i == 1) {
                        var45 = 116;
                    } else {
                        if (var38 < k) {
                            var45 = 112;
                            break;
                        }

                        var87 = 0;
                        var99 = var44 * var19;
                        var134 = 0;

                        for (int var63 = 1; var63 < var12; var63++) {
                            var87 += var19;
                            var99 -= var19;
                            int var110 = var87;
                            int var118 = var99;
                            var134 += i << 1;
                            int var137 = var134;

                            for (int var72 = 0; var72 < k; var72++) {
                                var124 = var110;
                                int var131 = var118;
                                int var139 = var137;
                                int var141 = var137;

                                for (byte var52 = 2; var52 < i; var52 += 2) {
                                    var124 += 2;
                                    var131 += 2;
                                    var139 += 2;
                                    var141 -= 2;
                                    is[var124 - 1] = fs[var139 - 1] + fs[var141 - 1];
                                    is[var131 - 1] = fs[var139 - 1] - fs[var141 - 1];
                                    is[var124] = fs[var139] - fs[var141];
                                    is[var131] = fs[var139] + fs[var141];
                                }

                                var110 += i;
                                var118 += i;
                                var137 += var29;
                            }
                        }

                        var45 = 116;
                    }
                    break;
                case 112:
                    int var81 = 0;
                    int var93 = var44 * var19;
                    int var26 = 0;

                    for (int var57 = 1; var57 < var12; var57++) {
                        var81 += var19;
                        var93 -= var19;
                        int var104 = var81;
                        int var112 = var93;
                        var26 += i << 1;
                        int var27 = var26;
                        int var28 = var26;

                        for (byte var49 = 2; var49 < i; var49 += 2) {
                            var104 += 2;
                            var112 += 2;
                            var27 += 2;
                            var28 -= 2;
                            int var120 = var104;
                            int var126 = var112;
                            int var30 = var27;
                            int var31 = var28;

                            for (int var67 = 0; var67 < k; var67++) {
                                is[var120 - 1] = fs[var30 - 1] + fs[var31 - 1];
                                is[var126 - 1] = fs[var30 - 1] - fs[var31 - 1];
                                is[var120] = fs[var30] - fs[var31];
                                is[var126] = fs[var30] + fs[var31];
                                var120 += i;
                                var126 += i;
                                var30 += var29;
                                var31 += var29;
                            }
                        }
                    }
                case 116:
                    float var35 = 1.0F;
                    float var33 = 0.0F;
                    int var82 = 0;
                    int var94;
                    int var138 = var94 = var44 * l;
                    int var105 = (j - 1) * l;

                    for (int var16 = 1; var16 < var12; var16++) {
                        var82 += l;
                        var94 -= l;
                        float var42 = var39 * var35 - var41 * var33;
                        var33 = var39 * var33 + var41 * var35;
                        var35 = var42;
                        int var113 = var82;
                        int var121 = var94;
                        int var127 = 0;
                        int var132 = l;
                        int var136 = var105;

                        for (int var74 = 0; var74 < l; var74++) {
                            hs[var113++] = js[var127++] + var35 * js[var132++];
                            hs[var121++] = var33 * js[var136++];
                        }

                        float var32 = var35;
                        float var37 = var33;
                        float var36 = var35;
                        float var34 = var33;
                        var127 = l;
                        var132 = var138 - l;

                        for (int var58 = 2; var58 < var12; var58++) {
                            var127 += l;
                            var132 -= l;
                            float var43 = var32 * var36 - var37 * var34;
                            var34 = var32 * var34 + var37 * var36;
                            var36 = var43;
                            var113 = var82;
                            var121 = var94;
                            int var140 = var127;
                            int var142 = var132;

                            for (int var75 = 0; var75 < l; var75++) {
                                hs[var113++] += var36 * js[var140++];
                                hs[var121++] += var34 * js[var142++];
                            }
                        }
                    }

                    var82 = 0;

                    for (int var59 = 1; var59 < var12; var59++) {
                        var82 += l;
                        var94 = var82;

                        for (int var76 = 0; var76 < l; var76++) {
                            js[var76] += js[var94++];
                        }
                    }

                    var82 = 0;
                    var94 = var44 * var19;

                    for (int var60 = 1; var60 < var12; var60++) {
                        var82 += var19;
                        var94 -= var19;
                        var105 = var82;
                        int var115 = var94;

                        for (int var68 = 0; var68 < k; var68++) {
                            is[var105] = gs[var105] - gs[var115];
                            is[var115] = gs[var105] + gs[var115];
                            var105 += i;
                            var115 += i;
                        }
                    }

                    if (i == 1) {
                        var45 = 132;
                    } else {
                        if (var38 < k) {
                            var45 = 128;
                            break;
                        }

                        var82 = 0;
                        var94 = var44 * var19;

                        for (int var61 = 1; var61 < var12; var61++) {
                            var82 += var19;
                            var94 -= var19;
                            var105 = var82;
                            int var116 = var94;

                            for (int var69 = 0; var69 < k; var69++) {
                                int var123 = var105;
                                int var129 = var116;

                                for (byte var50 = 2; var50 < i; var50 += 2) {
                                    var123 += 2;
                                    var129 += 2;
                                    is[var123 - 1] = gs[var123 - 1] - gs[var129];
                                    is[var129 - 1] = gs[var123 - 1] + gs[var129];
                                    is[var123] = gs[var123] + gs[var129 - 1];
                                    is[var129] = gs[var123] - gs[var129 - 1];
                                }

                                var105 += i;
                                var116 += i;
                            }
                        }

                        var45 = 132;
                    }
                    break;
                case 128:
                    int var78 = 0;
                    int var90 = var44 * var19;

                    for (int var54 = 1; var54 < var12; var54++) {
                        var78 += var19;
                        var90 -= var19;
                        int var102 = var78;
                        int var23 = var90;

                        for (byte var47 = 2; var47 < i; var47 += 2) {
                            var102 += 2;
                            var23 += 2;
                            int var24 = var102;
                            int var25 = var23;

                            for (int var64 = 0; var64 < k; var64++) {
                                is[var24 - 1] = gs[var24 - 1] - gs[var25];
                                is[var25 - 1] = gs[var24 - 1] + gs[var25];
                                is[var24] = gs[var24] + gs[var25 - 1];
                                is[var25] = gs[var24] - gs[var25 - 1];
                                var24 += i;
                                var25 += i;
                            }
                        }
                    }
                case 132:
                    if (i == 1) {
                        return;
                    }

                    for (int var17 = 0; var17 < l; var17++) {
                        hs[var17] = js[var17];
                    }

                    int var79 = 0;

                    for (int var55 = 1; var55 < j; var55++) {
                        int var91 = var79 += var19;

                        for (int var65 = 0; var65 < k; var65++) {
                            gs[var91] = is[var91];
                            var91 += i;
                        }
                    }

                    if (var38 <= k) {
                        int var77 = -i - 1;
                        var79 = 0;

                        for (int var56 = 1; var56 < j; var56++) {
                            var77 += i;
                            var79 += var19;
                            int var46 = var77;
                            int var92 = var79;

                            for (byte var48 = 2; var48 < i; var48 += 2) {
                                var92 += 2;
                                var46 += 2;
                                int var103 = var92;

                                for (int var66 = 0; var66 < k; var66++) {
                                    gs[var103 - 1] =
                                            ks[m + var46 - 1] * is[var103 - 1]
                                                    - ks[m + var46] * is[var103];
                                    gs[var103] =
                                            ks[m + var46 - 1] * is[var103]
                                                    + ks[m + var46] * is[var103 - 1];
                                    var103 += i;
                                }
                            }
                        }

                        return;
                    }

                    var45 = 139;
                    break;
                case 139:
                    int var18 = -i - 1;
                    int var20 = 0;

                    for (int var14 = 1; var14 < j; var14++) {
                        var18 += i;
                        var20 += var19;
                        int var21 = var20;

                        for (int var15 = 0; var15 < k; var15++) {
                            int var11 = var18;
                            int var22 = var21;

                            for (byte var13 = 2; var13 < i; var13 += 2) {
                                var11 += 2;
                                var22 += 2;
                                gs[var22 - 1] =
                                        ks[m + var11 - 1] * is[var22 - 1]
                                                - ks[m + var11] * is[var22];
                                gs[var22] =
                                        ks[m + var11 - 1] * is[var22]
                                                + ks[m + var11] * is[var22 - 1];
                            }

                            var21 += i;
                        }
                    }

                    return;
            }
        }
    }

    static void drftb1(int i, float[] fs, float[] gs, float[] hs, int j, int[] is) {
        int var9 = 0;
        int var12 = 0;
        int var16 = 0;
        int var17 = 0;
        int var11 = is[1];
        int var10 = 0;
        int var8 = 1;
        int var13 = 1;

        for (int var7 = 0; var7 < var11; var7++) {
            byte var18 = 100;

            label68:
            while (true) {
                switch (var18) {
                    case 100:
                        var12 = is[var7 + 2];
                        var9 = var12 * var8;
                        var16 = i / var9;
                        var17 = var16 * var8;
                        if (var12 != 4) {
                            var18 = 103;
                        } else {
                            int var19 = var13 + var16;
                            int var15 = var19 + var16;
                            if (var10 != 0) {
                                dradb4(
                                        var16,
                                        var8,
                                        gs,
                                        fs,
                                        hs,
                                        j + var13 - 1,
                                        hs,
                                        j + var19 - 1,
                                        hs,
                                        j + var15 - 1);
                            } else {
                                dradb4(
                                        var16,
                                        var8,
                                        fs,
                                        gs,
                                        hs,
                                        j + var13 - 1,
                                        hs,
                                        j + var19 - 1,
                                        hs,
                                        j + var15 - 1);
                            }

                            var10 = 1 - var10;
                            var18 = 115;
                        }
                        break;
                    case 103:
                        if (var12 != 2) {
                            var18 = 106;
                        } else {
                            if (var10 != 0) {
                                dradb2(var16, var8, gs, fs, hs, j + var13 - 1);
                            } else {
                                dradb2(var16, var8, fs, gs, hs, j + var13 - 1);
                            }

                            var10 = 1 - var10;
                            var18 = 115;
                        }
                        break;
                    case 106:
                        if (var12 != 3) {
                            var18 = 109;
                        } else {
                            int var14 = var13 + var16;
                            if (var10 != 0) {
                                dradb3(var16, var8, gs, fs, hs, j + var13 - 1, hs, j + var14 - 1);
                            } else {
                                dradb3(var16, var8, fs, gs, hs, j + var13 - 1, hs, j + var14 - 1);
                            }

                            var10 = 1 - var10;
                            var18 = 115;
                        }
                        break;
                    case 109:
                        if (var10 != 0) {
                            dradbg(
                                    var16,
                                    var12,
                                    var8,
                                    var17,
                                    gs,
                                    gs,
                                    gs,
                                    fs,
                                    fs,
                                    hs,
                                    j + var13 - 1);
                        } else {
                            dradbg(
                                    var16,
                                    var12,
                                    var8,
                                    var17,
                                    fs,
                                    fs,
                                    fs,
                                    gs,
                                    gs,
                                    hs,
                                    j + var13 - 1);
                        }

                        if (var16 == 1) {
                            var10 = 1 - var10;
                        }
                    case 115:
                        break label68;
                }
            }

            var8 = var9;
            var13 += (var12 - 1) * var16;
        }

        if (var10 != 0) {
            for (int var6 = 0; var6 < i; var6++) {
                fs[var6] = gs[var6];
            }
        }
    }
}
