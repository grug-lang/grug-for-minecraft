package com.jcraft.jogg;

public class StreamState {
    byte[] body_data;
    int body_storage;
    int body_fill;
    private int body_returned;
    int[] lacing_vals;
    long[] granule_vals;
    int lacing_storage;
    int lacing_fill;
    int lacing_packet;
    int lacing_returned;
    byte[] header = new byte[282];
    int header_fill;
    public int e_o_s;
    int b_o_s;
    int serialno;
    int pageno;
    long packetno;
    long granulepos;

    public StreamState() {
        this.init();
    }

    StreamState(int i) {
        this();
        this.init(i);
    }

    void init() {
        this.body_storage = 16384;
        this.body_data = new byte[this.body_storage];
        this.lacing_storage = 1024;
        this.lacing_vals = new int[this.lacing_storage];
        this.granule_vals = new long[this.lacing_storage];
    }

    public void init(int i) {
        if (this.body_data == null) {
            this.init();
        } else {
            for (int var2 = 0; var2 < this.body_data.length; var2++) {
                this.body_data[var2] = 0;
            }

            for (int var3 = 0; var3 < this.lacing_vals.length; var3++) {
                this.lacing_vals[var3] = 0;
            }

            for (int var4 = 0; var4 < this.granule_vals.length; var4++) {
                this.granule_vals[var4] = 0L;
            }
        }

        this.serialno = i;
    }

    public void clear() {
        this.body_data = null;
        this.lacing_vals = null;
        this.granule_vals = null;
    }

    void destroy() {
        this.clear();
    }

    void body_expand(int i) {
        if (this.body_storage <= this.body_fill + i) {
            this.body_storage += i + 1024;
            byte[] var2 = new byte[this.body_storage];
            System.arraycopy(this.body_data, 0, var2, 0, this.body_data.length);
            this.body_data = var2;
        }
    }

    void lacing_expand(int i) {
        if (this.lacing_storage <= this.lacing_fill + i) {
            this.lacing_storage += i + 32;
            int[] var2 = new int[this.lacing_storage];
            System.arraycopy(this.lacing_vals, 0, var2, 0, this.lacing_vals.length);
            this.lacing_vals = var2;
            long[] var3 = new long[this.lacing_storage];
            System.arraycopy(this.granule_vals, 0, var3, 0, this.granule_vals.length);
            this.granule_vals = var3;
        }
    }

    public int packetin(Packet packet) {
        int var2 = packet.bytes / 255 + 1;
        if (this.body_returned != 0) {
            this.body_fill = this.body_fill - this.body_returned;
            if (this.body_fill != 0) {
                System.arraycopy(
                        this.body_data, this.body_returned, this.body_data, 0, this.body_fill);
            }

            this.body_returned = 0;
        }

        this.body_expand(packet.bytes);
        this.lacing_expand(var2);
        System.arraycopy(
                packet.packet_base, packet.packet, this.body_data, this.body_fill, packet.bytes);
        this.body_fill = this.body_fill + packet.bytes;

        int var3;
        for (var3 = 0; var3 < var2 - 1; var3++) {
            this.lacing_vals[this.lacing_fill + var3] = 255;
            this.granule_vals[this.lacing_fill + var3] = this.granulepos;
        }

        this.lacing_vals[this.lacing_fill + var3] = packet.bytes % 255;
        this.granulepos = this.granule_vals[this.lacing_fill + var3] = packet.granulepos;
        this.lacing_vals[this.lacing_fill] = this.lacing_vals[this.lacing_fill] | 256;
        this.lacing_fill += var2;
        this.packetno++;
        if (packet.e_o_s != 0) {
            this.e_o_s = 1;
        }

        return 0;
    }

    public int packetout(Packet packet) {
        int var2 = this.lacing_returned;
        if (this.lacing_packet <= var2) {
            return 0;
        } else if ((this.lacing_vals[var2] & 1024) != 0) {
            this.lacing_returned++;
            this.packetno++;
            return -1;
        } else {
            int var3 = this.lacing_vals[var2] & 0xFF;
            int var4 = 0;
            packet.packet_base = this.body_data;
            packet.packet = this.body_returned;
            packet.e_o_s = this.lacing_vals[var2] & 512;
            packet.b_o_s = this.lacing_vals[var2] & 256;

            for (var4 += var3; var3 == 255; var4 += var3) {
                int var5 = this.lacing_vals[++var2];
                var3 = var5 & 0xFF;
                if ((var5 & 512) != 0) {
                    packet.e_o_s = 512;
                }
            }

            packet.packetno = this.packetno;
            packet.granulepos = this.granule_vals[var2];
            packet.bytes = var4;
            this.body_returned += var4;
            this.lacing_returned = var2 + 1;
            this.packetno++;
            return 1;
        }
    }

    public int pagein(Page page) {
        byte[] var2 = page.header_base;
        int var3 = page.header;
        byte[] var4 = page.body_base;
        int var5 = page.body;
        int var6 = page.body_len;
        int var7 = 0;
        int var8 = page.version();
        int var9 = page.continued();
        int var10 = page.bos();
        int var11 = page.eos();
        long var12 = page.granulepos();
        int var14 = page.serialno();
        int var15 = page.pageno();
        int var16 = var2[var3 + 26] & 255;
        int var17 = this.lacing_returned;
        int var18 = this.body_returned;
        if (var18 != 0) {
            this.body_fill -= var18;
            if (this.body_fill != 0) {
                System.arraycopy(this.body_data, var18, this.body_data, 0, this.body_fill);
            }

            this.body_returned = 0;
        }

        if (var17 != 0) {
            if (this.lacing_fill - var17 != 0) {
                System.arraycopy(
                        this.lacing_vals, var17, this.lacing_vals, 0, this.lacing_fill - var17);
                System.arraycopy(
                        this.granule_vals, var17, this.granule_vals, 0, this.lacing_fill - var17);
            }

            this.lacing_fill -= var17;
            this.lacing_packet -= var17;
            this.lacing_returned = 0;
        }

        if (var14 != this.serialno) {
            return -1;
        } else if (var8 > 0) {
            return -1;
        } else {
            this.lacing_expand(var16 + 1);
            if (var15 != this.pageno) {
                for (int var19 = this.lacing_packet; var19 < this.lacing_fill; var19++) {
                    this.body_fill = this.body_fill - (this.lacing_vals[var19] & 0xFF);
                }

                this.lacing_fill = this.lacing_packet;
                if (this.pageno != -1) {
                    this.lacing_vals[this.lacing_fill++] = 1024;
                    this.lacing_packet++;
                }

                if (var9 != 0) {
                    for (var10 = 0; var7 < var16; var7++) {
                        var18 = var2[var3 + 27 + var7] & 255;
                        var5 += var18;
                        var6 -= var18;
                        if (var18 < 255) {
                            var7++;
                            break;
                        }
                    }
                }
            }

            if (var6 != 0) {
                this.body_expand(var6);
                System.arraycopy(var4, var5, this.body_data, this.body_fill, var6);
                this.body_fill += var6;
            }

            var17 = -1;

            while (var7 < var16) {
                var18 = var2[var3 + 27 + var7] & 255;
                this.lacing_vals[this.lacing_fill] = var18;
                this.granule_vals[this.lacing_fill] = -1L;
                if (var10 != 0) {
                    this.lacing_vals[this.lacing_fill] = this.lacing_vals[this.lacing_fill] | 256;
                    var10 = 0;
                }

                if (var18 < 255) {
                    var17 = this.lacing_fill;
                }

                this.lacing_fill++;
                var7++;
                if (var18 < 255) {
                    this.lacing_packet = this.lacing_fill;
                }
            }

            if (var17 != -1) {
                this.granule_vals[var17] = var12;
            }

            if (var11 != 0) {
                this.e_o_s = 1;
                if (this.lacing_fill > 0) {
                    this.lacing_vals[this.lacing_fill - 1] =
                            this.lacing_vals[this.lacing_fill - 1] | 512;
                }
            }

            this.pageno = var15 + 1;
            return 0;
        }
    }

    public int flush(Page page) {
        int var3 = 0;
        int var4 = this.lacing_fill > 255 ? 255 : this.lacing_fill;
        int var5 = 0;
        int var6 = 0;
        long var7 = this.granule_vals[0];
        if (var4 == 0) {
            return 0;
        } else {
            if (this.b_o_s == 0) {
                var7 = 0L;

                for (var3 = 0; var3 < var4; var3++) {
                    if ((this.lacing_vals[var3] & 0xFF) < 255) {
                        var3++;
                        break;
                    }
                }
            } else {
                for (var3 = 0; var3 < var4 && var6 <= 4096; var3++) {
                    var6 += this.lacing_vals[var3] & 0xFF;
                    var7 = this.granule_vals[var3];
                }
            }

            System.arraycopy("OggS".getBytes(), 0, this.header, 0, 4);
            this.header[4] = 0;
            this.header[5] = 0;
            if ((this.lacing_vals[0] & 256) == 0) {
                this.header[5] = (byte) (this.header[5] | 1);
            }

            if (this.b_o_s == 0) {
                this.header[5] = (byte) (this.header[5] | 2);
            }

            if (this.e_o_s != 0 && this.lacing_fill == var3) {
                this.header[5] = (byte) (this.header[5] | 4);
            }

            this.b_o_s = 1;

            for (int var2 = 6; var2 < 14; var2++) {
                this.header[var2] = (byte) var7;
                var7 >>>= 8;
            }

            int var9 = this.serialno;

            for (int var10 = 14; var10 < 18; var10++) {
                this.header[var10] = (byte) var9;
                var9 >>>= 8;
            }

            if (this.pageno == -1) {
                this.pageno = 0;
            }

            var9 = this.pageno++;

            for (int var11 = 18; var11 < 22; var11++) {
                this.header[var11] = (byte) var9;
                var9 >>>= 8;
            }

            this.header[22] = 0;
            this.header[23] = 0;
            this.header[24] = 0;
            this.header[25] = 0;
            this.header[26] = (byte) var3;

            for (int var12 = 0; var12 < var3; var12++) {
                this.header[var12 + 27] = (byte) this.lacing_vals[var12];
                var5 += this.header[var12 + 27] & 255;
            }

            page.header_base = this.header;
            page.header = 0;
            page.header_len = this.header_fill = var3 + 27;
            page.body_base = this.body_data;
            page.body = this.body_returned;
            page.body_len = var5;
            this.lacing_fill -= var3;
            System.arraycopy(this.lacing_vals, var3, this.lacing_vals, 0, this.lacing_fill * 4);
            System.arraycopy(this.granule_vals, var3, this.granule_vals, 0, this.lacing_fill * 8);
            this.body_returned += var5;
            page.checksum();
            return 1;
        }
    }

    public int pageout(Page page) {
        return (this.e_o_s == 0 || this.lacing_fill == 0)
                        && this.body_fill - this.body_returned <= 4096
                        && this.lacing_fill < 255
                        && (this.lacing_fill == 0 || this.b_o_s != 0)
                ? 0
                : this.flush(page);
    }

    public int eof() {
        return this.e_o_s;
    }

    public int reset() {
        this.body_fill = 0;
        this.body_returned = 0;
        this.lacing_fill = 0;
        this.lacing_packet = 0;
        this.lacing_returned = 0;
        this.header_fill = 0;
        this.e_o_s = 0;
        this.b_o_s = 0;
        this.pageno = -1;
        this.packetno = 0L;
        this.granulepos = 0L;
        return 0;
    }
}
