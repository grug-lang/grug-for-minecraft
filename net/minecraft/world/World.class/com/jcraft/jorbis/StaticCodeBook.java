package com.jcraft.jorbis;

import com.jcraft.jogg.Buffer;

import net.minecraft.util.math.MathHelper;

class StaticCodeBook {
    int dim;
    int entries;
    int[] lengthlist;
    int maptype;
    int q_min;
    int q_delta;
    int q_quant;
    int q_sequencep;
    int[] quantlist;
    static final int VQ_FEXP = 10;
    static final int VQ_FMAN = 21;
    static final int VQ_FEXP_BIAS = 768;

    int pack(Buffer buffer) {
        boolean var3 = false;
        buffer.write(5653314, 24);
        buffer.write(this.dim, 16);
        buffer.write(this.entries, 24);
        int var2 = 1;

        while (var2 < this.entries && this.lengthlist[var2] >= this.lengthlist[var2 - 1]) {
            var2++;
        }

        if (var2 == this.entries) {
            var3 = true;
        }

        if (var3) {
            int var4 = 0;
            buffer.write(1, 1);
            buffer.write(this.lengthlist[0] - 1, 5);

            for (var2 = 1; var2 < this.entries; var2++) {
                int var5 = this.lengthlist[var2];
                int var6 = this.lengthlist[var2 - 1];
                if (var5 > var6) {
                    for (int var7 = var6; var7 < var5; var7++) {
                        buffer.write(var2 - var4, Util.ilog(this.entries - var4));
                        var4 = var2;
                    }
                }
            }

            buffer.write(var2 - var4, Util.ilog(this.entries - var4));
        } else {
            buffer.write(0, 1);
            var2 = 0;

            while (var2 < this.entries && this.lengthlist[var2] != 0) {
                var2++;
            }

            if (var2 == this.entries) {
                buffer.write(0, 1);

                for (int var10 = 0; var10 < this.entries; var10++) {
                    buffer.write(this.lengthlist[var10] - 1, 5);
                }
            } else {
                buffer.write(1, 1);

                for (int var11 = 0; var11 < this.entries; var11++) {
                    if (this.lengthlist[var11] == 0) {
                        buffer.write(0, 1);
                    } else {
                        buffer.write(1, 1);
                        buffer.write(this.lengthlist[var11] - 1, 5);
                    }
                }
            }
        }

        buffer.write(this.maptype, 4);
        switch (this.maptype) {
            case 1:
            case 2:
                if (this.quantlist == null) {
                    return -1;
                } else {
                    buffer.write(this.q_min, 32);
                    buffer.write(this.q_delta, 32);
                    buffer.write(this.q_quant - 1, 4);
                    buffer.write(this.q_sequencep, 1);
                    int var13 = 0;
                    switch (this.maptype) {
                        case 1:
                            var13 = this.maptype1_quantvals();
                            break;
                        case 2:
                            var13 = this.entries * this.dim;
                    }

                    for (int var12 = 0; var12 < var13; var12++) {
                        buffer.write(Math.abs(this.quantlist[var12]), this.q_quant);
                    }
                }
            case 0:
                return 0;
            default:
                return -1;
        }
    }

    int unpack(Buffer buffer) {
        if (buffer.read(24) != 5653314) {
            this.clear();
            return -1;
        } else {
            this.dim = buffer.read(16);
            this.entries = buffer.read(24);
            if (this.entries == -1) {
                this.clear();
                return -1;
            } else {
                switch (buffer.read(1)) {
                    case 0:
                        this.lengthlist = new int[this.entries];
                        if (buffer.read(1) != 0) {
                            for (int var6 = 0; var6 < this.entries; var6++) {
                                if (buffer.read(1) != 0) {
                                    int var9 = buffer.read(5);
                                    if (var9 == -1) {
                                        this.clear();
                                        return -1;
                                    }

                                    this.lengthlist[var6] = var9 + 1;
                                } else {
                                    this.lengthlist[var6] = 0;
                                }
                            }
                        } else {
                            for (int var7 = 0; var7 < this.entries; var7++) {
                                int var10 = buffer.read(5);
                                if (var10 == -1) {
                                    this.clear();
                                    return -1;
                                }

                                this.lengthlist[var7] = var10 + 1;
                            }
                        }
                        break;
                    case 1:
                        int var3 = buffer.read(5) + 1;
                        this.lengthlist = new int[this.entries];

                        for (int var2 = 0; var2 < this.entries; var3++) {
                            int var4 = buffer.read(Util.ilog(this.entries - var2));
                            if (var4 == -1) {
                                this.clear();
                                return -1;
                            }

                            for (int var5 = 0; var5 < var4; var2++) {
                                this.lengthlist[var2] = var3;
                                var5++;
                            }
                        }
                        break;
                    default:
                        return -1;
                }

                switch (this.maptype = buffer.read(4)) {
                    case 1:
                    case 2:
                        this.q_min = buffer.read(32);
                        this.q_delta = buffer.read(32);
                        this.q_quant = buffer.read(4) + 1;
                        this.q_sequencep = buffer.read(1);
                        int var11 = 0;
                        switch (this.maptype) {
                            case 1:
                                var11 = this.maptype1_quantvals();
                                break;
                            case 2:
                                var11 = this.entries * this.dim;
                        }

                        this.quantlist = new int[var11];

                        for (int var8 = 0; var8 < var11; var8++) {
                            this.quantlist[var8] = buffer.read(this.q_quant);
                        }

                        if (this.quantlist[var11 - 1] == -1) {
                            this.clear();
                            return -1;
                        }
                    case 0:
                        return 0;
                    default:
                        this.clear();
                        return -1;
                }
            }
        }
    }

    private int maptype1_quantvals() {
        int var1 = MathHelper.floor(Math.pow(this.entries, 1.0 / this.dim));

        while (true) {
            int var2 = 1;
            int var3 = 1;

            for (int var4 = 0; var4 < this.dim; var4++) {
                var2 *= var1;
                var3 *= var1 + 1;
            }

            if (var2 <= this.entries && var3 > this.entries) {
                return var1;
            }

            if (var2 > this.entries) {
                var1--;
            } else {
                var1++;
            }
        }
    }

    void clear() {}

    float[] unquantize() {
        if (this.maptype != 1 && this.maptype != 2) {
            return null;
        } else {
            float var2 = float32_unpack(this.q_min);
            float var3 = float32_unpack(this.q_delta);
            float[] var4 = new float[this.entries * this.dim];
            switch (this.maptype) {
                case 1:
                    int var1 = this.maptype1_quantvals();

                    for (int var11 = 0; var11 < this.entries; var11++) {
                        float var12 = 0.0F;
                        int var13 = 1;

                        for (int var15 = 0; var15 < this.dim; var15++) {
                            int var9 = var11 / var13 % var1;
                            float var10 = this.quantlist[var9];
                            var10 = Math.abs(var10) * var3 + var2 + var12;
                            if (this.q_sequencep != 0) {
                                var12 = var10;
                            }

                            var4[var11 * this.dim + var15] = var10;
                            var13 *= var1;
                        }
                    }
                    break;
                case 2:
                    for (int var5 = 0; var5 < this.entries; var5++) {
                        float var6 = 0.0F;

                        for (int var7 = 0; var7 < this.dim; var7++) {
                            float var8 = this.quantlist[var5 * this.dim + var7];
                            var8 = Math.abs(var8) * var3 + var2 + var6;
                            if (this.q_sequencep != 0) {
                                var6 = var8;
                            }

                            var4[var5 * this.dim + var7] = var8;
                        }
                    }
            }

            return var4;
        }
    }

    static long float32_pack(float f) {
        int var1 = 0;
        if (f < 0.0F) {
            var1 = Integer.MIN_VALUE;
            f = -f;
        }

        int var2 = MathHelper.floor(Math.log(f) / Math.log(2.0));
        int var3 = (int) Math.rint(Math.pow(f, 20 - var2));
        var2 = var2 + 768 << 21;
        return var1 | var2 | var3;
    }

    static float float32_unpack(int i) {
        float var1 = i & 2097151;
        float var2 = (i & 2145386496) >>> 21;
        if ((i & -2147483648) != 0) {
            var1 = -var1;
        }

        return ldexp(var1, (int) var2 - 20 - 768);
    }

    static float ldexp(float f, int i) {
        return (float) (f * Math.pow(2.0, i));
    }
}
