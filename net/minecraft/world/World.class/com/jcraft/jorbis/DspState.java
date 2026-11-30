package com.jcraft.jorbis;

public class DspState {
    static final float M_PI = (float) Math.PI;
    static final int VI_TRANSFORMB = 1;
    static final int VI_WINDOWB = 1;
    int analysisp;
    Info vi;
    int modebits;
    float[][] pcm;
    int pcm_storage;
    int pcm_current;
    int pcm_returned;
    float[] multipliers;
    int envelope_storage;
    int envelope_current;
    int eofflag;
    int lW;
    int W;
    int nW;
    int centerW;
    long granulepos;
    long sequence;
    long glue_bits;
    long time_bits;
    long floor_bits;
    long res_bits;
    float[][][][][] window;
    Object[][] transform = new Object[2][];
    CodeBook[] fullbooks;
    Object[] mode;
    byte[] header;
    byte[] header1;
    byte[] header2;

    public DspState() {
        this.window = new float[2][][][][];
        this.window[0] = new float[2][][][];
        this.window[0][0] = new float[2][][];
        this.window[0][1] = new float[2][][];
        this.window[0][0][0] = new float[2][];
        this.window[0][0][1] = new float[2][];
        this.window[0][1][0] = new float[2][];
        this.window[0][1][1] = new float[2][];
        this.window[1] = new float[2][][][];
        this.window[1][0] = new float[2][][];
        this.window[1][1] = new float[2][][];
        this.window[1][0][0] = new float[2][];
        this.window[1][0][1] = new float[2][];
        this.window[1][1][0] = new float[2][];
        this.window[1][1][1] = new float[2][];
    }

    static float[] window(int i, int j, int k, int l) {
        float[] var4 = new float[j];
        switch (i) {
            case 0:
                int var5 = j / 4 - k / 2;
                int var6 = j - j / 4 - l / 2;

                for (int var7 = 0; var7 < k; var7++) {
                    float var8 = (float) ((var7 + 0.5) / k * (float) Math.PI / 2.0);
                    var8 = (float) Math.sin(var8);
                    var8 *= var8;
                    var8 = (float) (var8 * (float) (Math.PI / 2));
                    var8 = (float) Math.sin(var8);
                    var4[var7 + var5] = var8;
                }

                for (int var9 = var5 + k; var9 < var6; var9++) {
                    var4[var9] = 1.0F;
                }

                for (int var10 = 0; var10 < l; var10++) {
                    float var15 = (float) ((l - var10 - 0.5) / l * (float) Math.PI / 2.0);
                    var15 = (float) Math.sin(var15);
                    var15 *= var15;
                    var15 = (float) (var15 * (float) (Math.PI / 2));
                    var15 = (float) Math.sin(var15);
                    var4[var10 + var6] = var15;
                }

                return var4;
            default:
                return null;
        }
    }

    int init(Info info, boolean bl) {
        this.vi = info;
        this.modebits = Util.ilog2(info.modes);
        this.transform[0] = new Object[1];
        this.transform[1] = new Object[1];
        this.transform[0][0] = new Mdct();
        this.transform[1][0] = new Mdct();
        ((Mdct) this.transform[0][0]).init(info.blocksizes[0]);
        ((Mdct) this.transform[1][0]).init(info.blocksizes[1]);
        this.window[0][0][0] = new float[1][];
        this.window[0][0][1] = this.window[0][0][0];
        this.window[0][1][0] = this.window[0][0][0];
        this.window[0][1][1] = this.window[0][0][0];
        this.window[1][0][0] = new float[1][];
        this.window[1][0][1] = new float[1][];
        this.window[1][1][0] = new float[1][];
        this.window[1][1][1] = new float[1][];

        for (int var3 = 0; var3 < 1; var3++) {
            this.window[0][0][0][var3] =
                    window(
                            var3,
                            info.blocksizes[0],
                            info.blocksizes[0] / 2,
                            info.blocksizes[0] / 2);
            this.window[1][0][0][var3] =
                    window(
                            var3,
                            info.blocksizes[1],
                            info.blocksizes[0] / 2,
                            info.blocksizes[0] / 2);
            this.window[1][0][1][var3] =
                    window(
                            var3,
                            info.blocksizes[1],
                            info.blocksizes[0] / 2,
                            info.blocksizes[1] / 2);
            this.window[1][1][0][var3] =
                    window(
                            var3,
                            info.blocksizes[1],
                            info.blocksizes[1] / 2,
                            info.blocksizes[0] / 2);
            this.window[1][1][1][var3] =
                    window(
                            var3,
                            info.blocksizes[1],
                            info.blocksizes[1] / 2,
                            info.blocksizes[1] / 2);
        }

        this.fullbooks = new CodeBook[info.books];

        for (int var6 = 0; var6 < info.books; var6++) {
            this.fullbooks[var6] = new CodeBook();
            this.fullbooks[var6].init_decode(info.book_param[var6]);
        }

        this.pcm_storage = 8192;
        this.pcm = new float[info.channels][];

        for (int var7 = 0; var7 < info.channels; var7++) {
            this.pcm[var7] = new float[this.pcm_storage];
        }

        this.lW = 0;
        this.W = 0;
        this.centerW = info.blocksizes[1] / 2;
        this.pcm_current = this.centerW;
        this.mode = new Object[info.modes];

        for (int var8 = 0; var8 < info.modes; var8++) {
            int var4 = info.mode_param[var8].mapping;
            int var5 = info.map_type[var4];
            this.mode[var8] =
                    FuncMapping.mapping_P[var5].look(
                            this, info.mode_param[var8], info.map_param[var4]);
        }

        return 0;
    }

    public int synthesis_init(Info info) {
        this.init(info, false);
        this.pcm_returned = this.centerW;
        this.centerW = this.centerW - (info.blocksizes[this.W] / 4 + info.blocksizes[this.lW] / 4);
        this.granulepos = -1L;
        this.sequence = -1L;
        return 0;
    }

    DspState(Info info) {
        this();
        this.init(info, false);
        this.pcm_returned = this.centerW;
        this.centerW = this.centerW - (info.blocksizes[this.W] / 4 + info.blocksizes[this.lW] / 4);
        this.granulepos = -1L;
        this.sequence = -1L;
    }

    public int synthesis_blockin(Block block) {
        if (this.centerW > this.vi.blocksizes[1] / 2 && this.pcm_returned > 8192) {
            int var2 = this.centerW - this.vi.blocksizes[1] / 2;
            var2 = this.pcm_returned < var2 ? this.pcm_returned : var2;
            this.pcm_current -= var2;
            this.centerW -= var2;
            this.pcm_returned -= var2;
            if (var2 != 0) {
                for (int var3 = 0; var3 < this.vi.channels; var3++) {
                    System.arraycopy(this.pcm[var3], var2, this.pcm[var3], 0, this.pcm_current);
                }
            }
        }

        this.lW = this.W;
        this.W = block.W;
        this.nW = -1;
        this.glue_bits = this.glue_bits + block.glue_bits;
        this.time_bits = this.time_bits + block.time_bits;
        this.floor_bits = this.floor_bits + block.floor_bits;
        this.res_bits = this.res_bits + block.res_bits;
        if (this.sequence + 1L != block.sequence) {
            this.granulepos = -1L;
        }

        this.sequence = block.sequence;
        int var12 = this.vi.blocksizes[this.W];
        int var13 = this.centerW + this.vi.blocksizes[this.lW] / 4 + var12 / 4;
        int var4 = var13 - var12 / 2;
        int var5 = var4 + var12;
        int var6 = 0;
        int var7 = 0;
        if (var5 > this.pcm_storage) {
            this.pcm_storage = var5 + this.vi.blocksizes[1];

            for (int var8 = 0; var8 < this.vi.channels; var8++) {
                float[] var9 = new float[this.pcm_storage];
                System.arraycopy(this.pcm[var8], 0, var9, 0, this.pcm[var8].length);
                this.pcm[var8] = var9;
            }
        }

        switch (this.W) {
            case 0:
                var6 = 0;
                var7 = this.vi.blocksizes[0] / 2;
                break;
            case 1:
                var6 = this.vi.blocksizes[1] / 4 - this.vi.blocksizes[this.lW] / 4;
                var7 = var6 + this.vi.blocksizes[this.lW] / 2;
        }

        for (int var14 = 0; var14 < this.vi.channels; var14++) {
            int var15 = var4;
            int var10 = 0;

            for (var10 = var6; var10 < var7; var10++) {
                this.pcm[var14][var15 + var10] =
                        this.pcm[var14][var15 + var10] + block.pcm[var14][var10];
            }

            while (var10 < var12) {
                this.pcm[var14][var15 + var10] = block.pcm[var14][var10];
                var10++;
            }
        }

        if (this.granulepos == -1L) {
            this.granulepos = block.granulepos;
        } else {
            this.granulepos = this.granulepos + (var13 - this.centerW);
            if (block.granulepos != -1L && this.granulepos != block.granulepos) {
                if (this.granulepos > block.granulepos && block.eofflag != 0) {
                    var13 = (int) (var13 - (this.granulepos - block.granulepos));
                }

                this.granulepos = block.granulepos;
            }
        }

        this.centerW = var13;
        this.pcm_current = var5;
        if (block.eofflag != 0) {
            this.eofflag = 1;
        }

        return 0;
    }

    public int synthesis_pcmout(float[][][] fs, int[] is) {
        if (this.pcm_returned >= this.centerW) {
            return 0;
        } else {
            if (fs != null) {
                for (int var3 = 0; var3 < this.vi.channels; var3++) {
                    is[var3] = this.pcm_returned;
                }

                fs[0] = this.pcm;
            }

            return this.centerW - this.pcm_returned;
        }
    }

    public int synthesis_read(int i) {
        if (i != 0 && this.pcm_returned + i > this.centerW) {
            return -1;
        } else {
            this.pcm_returned += i;
            return 0;
        }
    }

    public void clear() {}
}
