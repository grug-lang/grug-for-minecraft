package com.jcraft.jorbis;

import com.jcraft.jogg.Buffer;

class Residue0 extends FuncResidue {
    private static int[][][] _01inverse_partword = new int[2][][];
    static int[][] _2inverse_partword = (int[][]) null;

    @Override
    void pack(Object object, Buffer buffer) {
        Residue0$InfoResidue0 var3 = (Residue0$InfoResidue0) object;
        int var4 = 0;
        buffer.write(var3.begin, 24);
        buffer.write(var3.end, 24);
        buffer.write(var3.grouping - 1, 24);
        buffer.write(var3.partitions - 1, 6);
        buffer.write(var3.groupbook, 8);

        for (int var5 = 0; var5 < var3.partitions; var5++) {
            int var6 = var3.secondstages[var5];
            if (Util.ilog(var6) > 3) {
                buffer.write(var6, 3);
                buffer.write(1, 1);
                buffer.write(var6 >>> 3, 5);
            } else {
                buffer.write(var6, 4);
            }

            var4 += Util.icount(var6);
        }

        for (int var7 = 0; var7 < var4; var7++) {
            buffer.write(var3.booklist[var7], 8);
        }
    }

    @Override
    Object unpack(Info info, Buffer buffer) {
        int var3 = 0;
        Residue0$InfoResidue0 var4 = new Residue0$InfoResidue0(this);
        var4.begin = buffer.read(24);
        var4.end = buffer.read(24);
        var4.grouping = buffer.read(24) + 1;
        var4.partitions = buffer.read(6) + 1;
        var4.groupbook = buffer.read(8);

        for (int var5 = 0; var5 < var4.partitions; var5++) {
            int var6 = buffer.read(3);
            if (buffer.read(1) != 0) {
                var6 |= buffer.read(5) << 3;
            }

            var4.secondstages[var5] = var6;
            var3 += Util.icount(var6);
        }

        for (int var7 = 0; var7 < var3; var7++) {
            var4.booklist[var7] = buffer.read(8);
        }

        if (var4.groupbook >= info.books) {
            this.free_info(var4);
            return null;
        } else {
            for (int var8 = 0; var8 < var3; var8++) {
                if (var4.booklist[var8] >= info.books) {
                    this.free_info(var4);
                    return null;
                }
            }

            return var4;
        }
    }

    @Override
    Object look(DspState dspState, InfoMode infoMode, Object object) {
        Residue0$InfoResidue0 var4 = (Residue0$InfoResidue0) object;
        Residue0$LookResidue0 var5 = new Residue0$LookResidue0(this);
        int var6 = 0;
        int var8 = 0;
        var5.info = var4;
        var5.map = infoMode.mapping;
        var5.parts = var4.partitions;
        var5.fullbooks = dspState.fullbooks;
        var5.phrasebook = dspState.fullbooks[var4.groupbook];
        int var7 = var5.phrasebook.dim;
        var5.partbooks = new int[var5.parts][];

        for (int var9 = 0; var9 < var5.parts; var9++) {
            int var10 = var4.secondstages[var9];
            int var11 = Util.ilog(var10);
            if (var11 != 0) {
                if (var11 > var8) {
                    var8 = var11;
                }

                var5.partbooks[var9] = new int[var11];

                for (int var12 = 0; var12 < var11; var12++) {
                    if ((var10 & 1 << var12) != 0) {
                        var5.partbooks[var9][var12] = var4.booklist[var6++];
                    }
                }
            }
        }

        var5.partvals = (int) Math.rint(Math.pow(var5.parts, var7));
        var5.stages = var8;
        var5.decodemap = new int[var5.partvals][];

        for (int var14 = 0; var14 < var5.partvals; var14++) {
            int var15 = var14;
            int var16 = var5.partvals / var5.parts;
            var5.decodemap[var14] = new int[var7];

            for (int var17 = 0; var17 < var7; var17++) {
                int var13 = var15 / var16;
                var15 -= var13 * var16;
                var16 /= var5.parts;
                var5.decodemap[var14][var17] = var13;
            }
        }

        return var5;
    }

    @Override
    void free_info(Object object) {}

    @Override
    void free_look(Object object) {}

    static synchronized int _01inverse(Block block, Object object, float[][] fs, int i, int j) {
        Residue0$LookResidue0 var10 = (Residue0$LookResidue0) object;
        Residue0$InfoResidue0 var11 = var10.info;
        int var12 = var11.grouping;
        int var13 = var10.phrasebook.dim;
        int var14 = var11.end - var11.begin;
        int var15 = var14 / var12;
        int var16 = (var15 + var13 - 1) / var13;
        if (_01inverse_partword.length < i) {
            _01inverse_partword = new int[i][][];
        }

        for (int var6 = 0; var6 < i; var6++) {
            if (_01inverse_partword[var6] == null || _01inverse_partword[var6].length < var16) {
                _01inverse_partword[var6] = new int[var16][];
            }
        }

        for (int var9 = 0; var9 < var10.stages; var9++) {
            int var5 = 0;

            for (int var8 = 0; var5 < var15; var8++) {
                if (var9 == 0) {
                    for (int var20 = 0; var20 < i; var20++) {
                        int var17 = var10.phrasebook.decode(block.opb);
                        if (var17 == -1) {
                            return 0;
                        }

                        _01inverse_partword[var20][var8] = var10.decodemap[var17];
                        if (_01inverse_partword[var20][var8] == null) {
                            return 0;
                        }
                    }
                }

                for (int var7 = 0; var7 < var13 && var5 < var15; var5++) {
                    for (int var21 = 0; var21 < i; var21++) {
                        int var22 = var11.begin + var5 * var12;
                        int var18 = _01inverse_partword[var21][var8][var7];
                        if ((var11.secondstages[var18] & 1 << var9) != 0) {
                            CodeBook var19 = var10.fullbooks[var10.partbooks[var18][var9]];
                            if (var19 != null) {
                                if (j == 0) {
                                    if (var19.decodevs_add(fs[var21], var22, block.opb, var12)
                                            == -1) {
                                        return 0;
                                    }
                                } else if (j == 1
                                        && var19.decodev_add(fs[var21], var22, block.opb, var12)
                                                == -1) {
                                    return 0;
                                }
                            }
                        }
                    }

                    var7++;
                }
            }
        }

        return 0;
    }

    static synchronized int _2inverse(Block block, Object object, float[][] fs, int i) {
        Residue0$LookResidue0 var8 = (Residue0$LookResidue0) object;
        Residue0$InfoResidue0 var9 = var8.info;
        int var10 = var9.grouping;
        int var11 = var8.phrasebook.dim;
        int var12 = var9.end - var9.begin;
        int var13 = var12 / var10;
        int var14 = (var13 + var11 - 1) / var11;
        if (_2inverse_partword == null || _2inverse_partword.length < var14) {
            _2inverse_partword = new int[var14][];
        }

        for (int var7 = 0; var7 < var8.stages; var7++) {
            int var4 = 0;

            for (int var6 = 0; var4 < var13; var6++) {
                if (var7 == 0) {
                    int var15 = var8.phrasebook.decode(block.opb);
                    if (var15 == -1) {
                        return 0;
                    }

                    _2inverse_partword[var6] = var8.decodemap[var15];
                    if (_2inverse_partword[var6] == null) {
                        return 0;
                    }
                }

                for (int var5 = 0; var5 < var11 && var4 < var13; var4++) {
                    int var18 = var9.begin + var4 * var10;
                    int var16 = _2inverse_partword[var6][var5];
                    if ((var9.secondstages[var16] & 1 << var7) != 0) {
                        CodeBook var17 = var8.fullbooks[var8.partbooks[var16][var7]];
                        if (var17 != null
                                && var17.decodevv_add(fs, var18, i, block.opb, var10) == -1) {
                            return 0;
                        }
                    }

                    var5++;
                }
            }
        }

        return 0;
    }

    @Override
    int inverse(Block block, Object object, float[][] fs, int[] is, int i) {
        int var6 = 0;

        for (int var7 = 0; var7 < i; var7++) {
            if (is[var7] != 0) {
                fs[var6++] = fs[var7];
            }
        }

        return var6 != 0 ? _01inverse(block, object, fs, var6, 0) : 0;
    }
}
