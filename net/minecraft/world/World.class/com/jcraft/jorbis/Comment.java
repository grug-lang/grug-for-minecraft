package com.jcraft.jorbis;

import com.jcraft.jogg.Buffer;
import com.jcraft.jogg.Packet;

public class Comment {
    private static byte[] _vorbis = "vorbis".getBytes();
    private static byte[] _vendor = "Xiphophorus libVorbis I 20000508".getBytes();
    private static final int OV_EIMPL = -130;
    public byte[][] user_comments;
    public int[] comment_lengths;
    public int comments;
    public byte[] vendor;

    public void init() {
        this.user_comments = (byte[][]) null;
        this.comments = 0;
        this.vendor = null;
    }

    public void add(String string) {
        this.add(string.getBytes());
    }

    private void add(byte[] bs) {
        byte[][] var2 = new byte[this.comments + 2][];
        if (this.user_comments != null) {
            System.arraycopy(this.user_comments, 0, var2, 0, this.comments);
        }

        this.user_comments = var2;
        int[] var3 = new int[this.comments + 2];
        if (this.comment_lengths != null) {
            System.arraycopy(this.comment_lengths, 0, var3, 0, this.comments);
        }

        this.comment_lengths = var3;
        byte[] var4 = new byte[bs.length + 1];
        System.arraycopy(bs, 0, var4, 0, bs.length);
        this.user_comments[this.comments] = var4;
        this.comment_lengths[this.comments] = bs.length;
        this.comments++;
        this.user_comments[this.comments] = null;
    }

    public void add_tag(String string, String string2) {
        if (string2 == null) {
            string2 = "";
        }

        this.add(string + "=" + string2);
    }

    static boolean tagcompare(byte[] bs, byte[] cs, int i) {
        for (int var3 = 0; var3 < i; var3++) {
            byte var4 = bs[var3];
            byte var5 = cs[var3];
            if (90 >= var4 && var4 >= 65) {
                var4 = (byte) (var4 - 65 + 97);
            }

            if (90 >= var5 && var5 >= 65) {
                var5 = (byte) (var5 - 65 + 97);
            }

            if (var4 != var5) {
                return false;
            }
        }

        return true;
    }

    public String query(String string) {
        return this.query(string, 0);
    }

    public String query(String string, int i) {
        int var3 = this.query(string.getBytes(), i);
        if (var3 == -1) {
            return null;
        } else {
            byte[] var4 = this.user_comments[var3];

            for (int var5 = 0; var5 < this.comment_lengths[var3]; var5++) {
                if (var4[var5] == 61) {
                    return new String(var4, var5 + 1, this.comment_lengths[var3] - (var5 + 1));
                }
            }

            return null;
        }
    }

    private int query(byte[] bs, int i) {
        boolean var3 = false;
        int var4 = 0;
        int var5 = bs.length + 1;
        byte[] var6 = new byte[var5];
        System.arraycopy(bs, 0, var6, 0, bs.length);
        var6[bs.length] = 61;

        for (int var7 = 0; var7 < this.comments; var7++) {
            if (tagcompare(this.user_comments[var7], var6, var5)) {
                if (i == var4) {
                    return var7;
                }

                var4++;
            }
        }

        return -1;
    }

    int unpack(Buffer buffer) {
        int var2 = buffer.read(32);
        if (var2 < 0) {
            this.clear();
            return -1;
        } else {
            this.vendor = new byte[var2 + 1];
            buffer.read(this.vendor, var2);
            this.comments = buffer.read(32);
            if (this.comments < 0) {
                this.clear();
                return -1;
            } else {
                this.user_comments = new byte[this.comments + 1][];
                this.comment_lengths = new int[this.comments + 1];

                for (int var3 = 0; var3 < this.comments; var3++) {
                    int var4 = buffer.read(32);
                    if (var4 < 0) {
                        this.clear();
                        return -1;
                    }

                    this.comment_lengths[var3] = var4;
                    this.user_comments[var3] = new byte[var4 + 1];
                    buffer.read(this.user_comments[var3], var4);
                }

                if (buffer.read(1) != 1) {
                    this.clear();
                    return -1;
                } else {
                    return 0;
                }
            }
        }
    }

    int pack(Buffer buffer) {
        buffer.write(3, 8);
        buffer.write(_vorbis);
        buffer.write(_vendor.length, 32);
        buffer.write(_vendor);
        buffer.write(this.comments, 32);
        if (this.comments != 0) {
            for (int var2 = 0; var2 < this.comments; var2++) {
                if (this.user_comments[var2] != null) {
                    buffer.write(this.comment_lengths[var2], 32);
                    buffer.write(this.user_comments[var2]);
                } else {
                    buffer.write(0, 32);
                }
            }
        }

        buffer.write(1, 1);
        return 0;
    }

    public int header_out(Packet packet) {
        Buffer var2 = new Buffer();
        var2.writeinit();
        if (this.pack(var2) != 0) {
            return -130;
        } else {
            packet.packet_base = new byte[var2.bytes()];
            packet.packet = 0;
            packet.bytes = var2.bytes();
            System.arraycopy(var2.buffer(), 0, packet.packet_base, 0, packet.bytes);
            packet.b_o_s = 0;
            packet.e_o_s = 0;
            packet.granulepos = 0L;
            return 0;
        }
    }

    void clear() {
        for (int var1 = 0; var1 < this.comments; var1++) {
            this.user_comments[var1] = null;
        }

        this.user_comments = (byte[][]) null;
        this.vendor = null;
    }

    public String getVendor() {
        return new String(this.vendor, 0, this.vendor.length - 1);
    }

    public String getComment(int i) {
        return this.comments <= i
                ? null
                : new String(this.user_comments[i], 0, this.user_comments[i].length - 1);
    }

    @Override
    public String toString() {
        String var1 = "Vendor: " + new String(this.vendor, 0, this.vendor.length - 1);

        for (int var2 = 0; var2 < this.comments; var2++) {
            var1 =
                    var1
                            + "\nComment: "
                            + new String(
                                    this.user_comments[var2],
                                    0,
                                    this.user_comments[var2].length - 1);
        }

        return var1 + "\n";
    }
}
