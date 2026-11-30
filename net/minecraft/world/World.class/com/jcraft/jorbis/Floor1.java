package com.jcraft.jorbis;

import com.jcraft.jogg.Buffer;

class Floor1 extends FuncFloor {
    static final int floor1_rangedb = 140;
    static final int VIF_POSIT = 63;
    private static float[] FLOOR_fromdB_LOOKUP =
            new float[] {
                1.0649863E-7F,
                1.1341951E-7F,
                1.2079015E-7F,
                1.2863978E-7F,
                1.369995E-7F,
                1.459025E-7F,
                1.5538409E-7F,
                1.6548181E-7F,
                1.7623574E-7F,
                1.8768856E-7F,
                1.998856E-7F,
                2.128753E-7F,
                2.2670913E-7F,
                2.4144197E-7F,
                2.5713223E-7F,
                2.7384212E-7F,
                2.9163792E-7F,
                3.1059022E-7F,
                3.307741E-7F,
                3.5226967E-7F,
                3.7516213E-7F,
                3.995423E-7F,
                4.255068E-7F,
                4.5315863E-7F,
                4.8260745E-7F,
                5.1397E-7F,
                5.4737063E-7F,
                5.829419E-7F,
                6.208247E-7F,
                6.611694E-7F,
                7.041359E-7F,
                7.4989464E-7F,
                7.98627E-7F,
                8.505263E-7F,
                9.057983E-7F,
                9.646621E-7F,
                1.0273513E-6F,
                1.0941144E-6F,
                1.1652161E-6F,
                1.2409384E-6F,
                1.3215816E-6F,
                1.4074654E-6F,
                1.4989305E-6F,
                1.5963394E-6F,
                1.7000785E-6F,
                1.8105592E-6F,
                1.9282195E-6F,
                2.053526E-6F,
                2.1869757E-6F,
                2.3290977E-6F,
                2.4804558E-6F,
                2.6416496E-6F,
                2.813319E-6F,
                2.9961443E-6F,
                3.1908505E-6F,
                3.39821E-6F,
                3.619045E-6F,
                3.8542307E-6F,
                4.1047006E-6F,
                4.371447E-6F,
                4.6555283E-6F,
                4.958071E-6F,
                5.280274E-6F,
                5.623416E-6F,
                5.988857E-6F,
                6.3780467E-6F,
                6.7925284E-6F,
                7.2339453E-6F,
                7.704048E-6F,
                8.2047E-6F,
                8.737888E-6F,
                9.305725E-6F,
                9.910464E-6F,
                1.0554501E-5F,
                1.1240392E-5F,
                1.1970856E-5F,
                1.2748789E-5F,
                1.3577278E-5F,
                1.4459606E-5F,
                1.5399271E-5F,
                1.6400005E-5F,
                1.7465769E-5F,
                1.8600793E-5F,
                1.9809577E-5F,
                2.1096914E-5F,
                2.2467912E-5F,
                2.3928002E-5F,
                2.5482977E-5F,
                2.7139005E-5F,
                2.890265E-5F,
                3.078091E-5F,
                3.2781227E-5F,
                3.4911533E-5F,
                3.718028E-5F,
                3.9596467E-5F,
                4.2169668E-5F,
                4.491009E-5F,
                4.7828602E-5F,
                5.0936775E-5F,
                5.424693E-5F,
                5.7772202E-5F,
                6.152657E-5F,
                6.552491E-5F,
                6.9783084E-5F,
                7.4317984E-5F,
                7.914758E-5F,
                8.429104E-5F,
                8.976875E-5F,
                9.560242E-5F,
                1.0181521E-4F,
                1.0843174E-4F,
                1.1547824E-4F,
                1.2298267E-4F,
                1.3097477E-4F,
                1.3948625E-4F,
                1.4855085E-4F,
                1.5820454E-4F,
                1.6848555E-4F,
                1.7943469E-4F,
                1.9109536E-4F,
                2.0351382E-4F,
                2.167393E-4F,
                2.3082423E-4F,
                2.4582449E-4F,
                2.6179955E-4F,
                2.7881275E-4F,
                2.9693157E-4F,
                3.1622787E-4F,
                3.3677815E-4F,
                3.5866388E-4F,
                3.8197188E-4F,
                4.0679457E-4F,
                4.3323037E-4F,
                4.613841E-4F,
                4.913675E-4F,
                5.2329927E-4F,
                5.573062E-4F,
                5.935231E-4F,
                6.320936E-4F,
                6.731706E-4F,
                7.16917E-4F,
                7.635063E-4F,
                8.1312325E-4F,
                8.6596457E-4F,
                9.2223985E-4F,
                9.821722E-4F,
                0.0010459992F,
                0.0011139743F,
                0.0011863665F,
                0.0012634633F,
                0.0013455702F,
                0.0014330129F,
                0.0015261382F,
                0.0016253153F,
                0.0017309374F,
                0.0018434235F,
                0.0019632196F,
                0.0020908006F,
                0.0022266726F,
                0.0023713743F,
                0.0025254795F,
                0.0026895993F,
                0.0028643848F,
                0.0030505287F,
                0.003248769F,
                0.0034598925F,
                0.0036847359F,
                0.0039241905F,
                0.0041792067F,
                0.004450795F,
                0.004740033F,
                0.005048067F,
                0.0053761187F,
                0.005725489F,
                0.0060975635F,
                0.0064938175F,
                0.0069158226F,
                0.0073652514F,
                0.007843887F,
                0.008353627F,
                0.008896492F,
                0.009474637F,
                0.010090352F,
                0.01074608F,
                0.011444421F,
                0.012188144F,
                0.012980198F,
                0.013823725F,
                0.014722068F,
                0.015678791F,
                0.016697686F,
                0.017782796F,
                0.018938422F,
                0.020169148F,
                0.021479854F,
                0.022875736F,
                0.02436233F,
                0.025945531F,
                0.027631618F,
                0.029427277F,
                0.031339627F,
                0.03337625F,
                0.035545226F,
                0.037855156F,
                0.0403152F,
                0.042935107F,
                0.045725275F,
                0.048696756F,
                0.05186135F,
                0.05523159F,
                0.05882085F,
                0.062643364F,
                0.06671428F,
                0.07104975F,
                0.075666964F,
                0.08058423F,
                0.08582105F,
                0.09139818F,
                0.097337745F,
                0.1036633F,
                0.11039993F,
                0.11757434F,
                0.12521498F,
                0.13335215F,
                0.14201812F,
                0.15124726F,
                0.16107617F,
                0.1715438F,
                0.18269168F,
                0.19456401F,
                0.20720787F,
                0.22067343F,
                0.23501402F,
                0.25028655F,
                0.26655158F,
                0.28387362F,
                0.3023213F,
                0.32196787F,
                0.34289113F,
                0.36517414F,
                0.3889052F,
                0.41417846F,
                0.44109413F,
                0.4697589F,
                0.50028646F,
                0.53279793F,
                0.5674221F,
                0.6042964F,
                0.64356697F,
                0.6853896F,
                0.72993004F,
                0.777365F,
                0.8278826F,
                0.88168305F,
                0.9389798F,
                1.0F
            };

    @Override
    void pack(Object object, Buffer buffer) {
        Floor1$InfoFloor1 var3 = (Floor1$InfoFloor1) object;
        int var4 = 0;
        int var6 = var3.postlist[1];
        int var7 = -1;
        buffer.write(var3.partitions, 5);

        for (int var8 = 0; var8 < var3.partitions; var8++) {
            buffer.write(var3.partitionclass[var8], 4);
            if (var7 < var3.partitionclass[var8]) {
                var7 = var3.partitionclass[var8];
            }
        }

        for (int var10 = 0; var10 < var7 + 1; var10++) {
            buffer.write(var3.class_dim[var10] - 1, 3);
            buffer.write(var3.class_subs[var10], 2);
            if (var3.class_subs[var10] != 0) {
                buffer.write(var3.class_book[var10], 8);
            }

            for (int var9 = 0; var9 < 1 << var3.class_subs[var10]; var9++) {
                buffer.write(var3.class_subbook[var10][var9] + 1, 8);
            }
        }

        buffer.write(var3.mult - 1, 2);
        buffer.write(Util.ilog2(var6), 4);
        int var5 = Util.ilog2(var6);
        int var11 = 0;

        for (int var12 = 0; var11 < var3.partitions; var11++) {
            for (var4 += var3.class_dim[var3.partitionclass[var11]]; var12 < var4; var12++) {
                buffer.write(var3.postlist[var12 + 2], var5);
            }
        }
    }

    @Override
    Object unpack(Info info, Buffer buffer) {
        int var3 = 0;
        int var4 = -1;
        Floor1$InfoFloor1 var6 = new Floor1$InfoFloor1(this);
        var6.partitions = buffer.read(5);

        for (int var7 = 0; var7 < var6.partitions; var7++) {
            var6.partitionclass[var7] = buffer.read(4);
            if (var4 < var6.partitionclass[var7]) {
                var4 = var6.partitionclass[var7];
            }
        }

        for (int var10 = 0; var10 < var4 + 1; var10++) {
            var6.class_dim[var10] = buffer.read(3) + 1;
            var6.class_subs[var10] = buffer.read(2);
            if (var6.class_subs[var10] < 0) {
                var6.free();
                return null;
            }

            if (var6.class_subs[var10] != 0) {
                var6.class_book[var10] = buffer.read(8);
            }

            if (var6.class_book[var10] < 0 || var6.class_book[var10] >= info.books) {
                var6.free();
                return null;
            }

            for (int var8 = 0; var8 < 1 << var6.class_subs[var10]; var8++) {
                var6.class_subbook[var10][var8] = buffer.read(8) - 1;
                if (var6.class_subbook[var10][var8] < -1
                        || var6.class_subbook[var10][var8] >= info.books) {
                    var6.free();
                    return null;
                }
            }
        }

        var6.mult = buffer.read(2) + 1;
        int var5 = buffer.read(4);
        int var11 = 0;

        for (int var12 = 0; var11 < var6.partitions; var11++) {
            for (var3 += var6.class_dim[var6.partitionclass[var11]]; var12 < var3; var12++) {
                int var9 = var6.postlist[var12 + 2] = buffer.read(var5);
                if (var9 < 0 || var9 >= 1 << var5) {
                    var6.free();
                    return null;
                }
            }
        }

        var6.postlist[0] = 0;
        var6.postlist[1] = 1 << var5;
        return var6;
    }

    @Override
    Object look(DspState dspState, InfoMode infoMode, Object object) {
        int var4 = 0;
        int[] var5 = new int[65];
        Floor1$InfoFloor1 var6 = (Floor1$InfoFloor1) object;
        Floor1$LookFloor1 var7 = new Floor1$LookFloor1(this);
        var7.vi = var6;
        var7.n = var6.postlist[1];

        for (int var8 = 0; var8 < var6.partitions; var8++) {
            var4 += var6.class_dim[var6.partitionclass[var8]];
        }

        var4 += 2;
        var7.posts = var4;
        int var18 = 0;

        while (var18 < var4) {
            var5[var18] = var18++;
        }

        for (int var9 = 0; var9 < var4 - 1; var9++) {
            for (int var10 = var9; var10 < var4; var10++) {
                if (var6.postlist[var5[var9]] > var6.postlist[var5[var10]]) {
                    var18 = var5[var10];
                    var5[var10] = var5[var9];
                    var5[var9] = var18;
                }
            }
        }

        for (int var20 = 0; var20 < var4; var20++) {
            var7.forward_index[var20] = var5[var20];
        }

        int var21 = 0;

        while (var21 < var4) {
            var7.reverse_index[var7.forward_index[var21]] = var21++;
        }

        for (int var22 = 0; var22 < var4; var22++) {
            var7.sorted_index[var22] = var6.postlist[var7.forward_index[var22]];
        }

        switch (var6.mult) {
            case 1:
                var7.quant_q = 256;
                break;
            case 2:
                var7.quant_q = 128;
                break;
            case 3:
                var7.quant_q = 86;
                break;
            case 4:
                var7.quant_q = 64;
                break;
            default:
                var7.quant_q = -1;
        }

        for (int var23 = 0; var23 < var4 - 2; var23++) {
            int var24 = 0;
            int var11 = 1;
            int var12 = 0;
            int var13 = var7.n;
            int var14 = var6.postlist[var23 + 2];

            for (int var15 = 0; var15 < var23 + 2; var15++) {
                int var16 = var6.postlist[var15];
                if (var16 > var12 && var16 < var14) {
                    var24 = var15;
                    var12 = var16;
                }

                if (var16 < var13 && var16 > var14) {
                    var11 = var15;
                    var13 = var16;
                }
            }

            var7.loneighbor[var23] = var24;
            var7.hineighbor[var23] = var11;
        }

        return var7;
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

    @Override
    Object inverse1(Block block, Object object, Object object2) {
        Floor1$LookFloor1 var4 = (Floor1$LookFloor1) object;
        Floor1$InfoFloor1 var5 = var4.vi;
        CodeBook[] var6 = block.vd.fullbooks;
        if (block.opb.read(1) == 1) {
            int[] var7 = null;
            if (object2 instanceof int[]) {
                var7 = (int[]) object2;
            }

            if (var7 != null && var7.length >= var4.posts) {
                for (int var8 = 0; var8 < var7.length; var8++) {
                    var7[var8] = 0;
                }
            } else {
                var7 = new int[var4.posts];
            }

            var7[0] = block.opb.read(Util.ilog(var4.quant_q - 1));
            var7[1] = block.opb.read(Util.ilog(var4.quant_q - 1));
            int var17 = 0;

            for (int var9 = 2; var17 < var5.partitions; var17++) {
                int var10 = var5.partitionclass[var17];
                int var11 = var5.class_dim[var10];
                int var12 = var5.class_subs[var10];
                int var13 = 1 << var12;
                int var14 = 0;
                if (var12 != 0) {
                    var14 = var6[var5.class_book[var10]].decode(block.opb);
                    if (var14 == -1) {
                        return null;
                    }
                }

                for (int var15 = 0; var15 < var11; var15++) {
                    int var16 = var5.class_subbook[var10][var14 & var13 - 1];
                    var14 >>>= var12;
                    if (var16 >= 0) {
                        if ((var7[var9 + var15] = var6[var16].decode(block.opb)) == -1) {
                            return null;
                        }
                    } else {
                        var7[var9 + var15] = 0;
                    }
                }

                var9 += var11;
            }

            for (int var18 = 2; var18 < var4.posts; var18++) {
                int var19 =
                        render_point(
                                var5.postlist[var4.loneighbor[var18 - 2]],
                                var5.postlist[var4.hineighbor[var18 - 2]],
                                var7[var4.loneighbor[var18 - 2]],
                                var7[var4.hineighbor[var18 - 2]],
                                var5.postlist[var18]);
                int var20 = var4.quant_q - var19;
                int var21 = (var20 < var19 ? var20 : var19) << 1;
                int var22 = var7[var18];
                if (var22 != 0) {
                    if (var22 >= var21) {
                        if (var20 > var19) {
                            var22 -= var19;
                        } else {
                            var22 = -1 - (var22 - var20);
                        }
                    } else if ((var22 & 1) != 0) {
                        var22 = -(var22 + 1 >>> 1);
                    } else {
                        var22 >>= 1;
                    }

                    var7[var18] = var22 + var19;
                    var7[var4.loneighbor[var18 - 2]] = var7[var4.loneighbor[var18 - 2]] & 32767;
                    var7[var4.hineighbor[var18 - 2]] = var7[var4.hineighbor[var18 - 2]] & 32767;
                } else {
                    var7[var18] = var19 | 32768;
                }
            }

            return var7;
        } else {
            return null;
        }
    }

    private static int render_point(int i, int j, int k, int l, int m) {
        k &= 32767;
        l &= 32767;
        int var5 = l - k;
        int var6 = j - i;
        int var7 = Math.abs(var5);
        int var8 = var7 * (m - i);
        int var9 = var8 / var6;
        return var5 < 0 ? k - var9 : k + var9;
    }

    @Override
    int inverse2(Block block, Object object, Object object2, float[] fs) {
        Floor1$LookFloor1 var5 = (Floor1$LookFloor1) object;
        Floor1$InfoFloor1 var6 = var5.vi;
        int var7 = block.vd.vi.blocksizes[block.mode] / 2;
        if (object2 != null) {
            int[] var15 = (int[]) object2;
            int var9 = 0;
            int var10 = 0;
            int var11 = var15[0] * var6.mult;

            for (int var12 = 1; var12 < var5.posts; var12++) {
                int var13 = var5.forward_index[var12];
                int var14 = var15[var13] & 32767;
                if (var14 == var15[var13]) {
                    var14 *= var6.mult;
                    var9 = var6.postlist[var13];
                    render_line(var10, var9, var11, var14, fs);
                    var10 = var9;
                    var11 = var14;
                }
            }

            for (int var16 = var9; var16 < var7; var16++) {
                fs[var16] *= fs[var16 - 1];
            }

            return 1;
        } else {
            for (int var8 = 0; var8 < var7; var8++) {
                fs[var8] = 0.0F;
            }

            return 0;
        }
    }

    private static void render_line(int i, int j, int k, int l, float[] fs) {
        int var5 = l - k;
        int var6 = j - i;
        int var7 = Math.abs(var5);
        int var8 = var5 / var6;
        int var9 = var5 < 0 ? var8 - 1 : var8 + 1;
        int var10 = i;
        int var11 = k;
        int var12 = 0;
        var7 -= Math.abs(var8 * var6);

        for (fs[i] *= FLOOR_fromdB_LOOKUP[k];
                ++var10 < j;
                fs[var10] *= FLOOR_fromdB_LOOKUP[var11]) {
            var12 += var7;
            if (var12 >= var6) {
                var12 -= var6;
                var11 += var9;
            } else {
                var11 += var8;
            }
        }
    }
}
