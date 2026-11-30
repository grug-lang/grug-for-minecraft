package com.jcraft.jorbis;

import com.jcraft.jogg.Buffer;
import com.jcraft.jogg.Packet;

public class Info {
    private static final int OV_EBADPACKET = -136;
    private static final int OV_ENOTAUDIO = -135;
    private static byte[] _vorbis = "vorbis".getBytes();
    private static final int VI_TIMEB = 1;
    private static final int VI_FLOORB = 2;
    private static final int VI_RESB = 3;
    private static final int VI_MAPB = 1;
    private static final int VI_WINDOWB = 1;
    public int version;
    public int channels;
    public int rate;
    int bitrate_upper;
    int bitrate_nominal;
    int bitrate_lower;
    int[] blocksizes = new int[2];
    int modes;
    int maps;
    int times;
    int floors;
    int residues;
    int books;
    int psys;
    InfoMode[] mode_param = null;
    int[] map_type = null;
    Object[] map_param = null;
    int[] time_type = null;
    Object[] time_param = null;
    int[] floor_type = null;
    Object[] floor_param = null;
    int[] residue_type = null;
    Object[] residue_param = null;
    StaticCodeBook[] book_param = null;
    PsyInfo[] psy_param = new PsyInfo[64];
    int envelopesa;
    float preecho_thresh;
    float preecho_clamp;

    public void init() {
        this.rate = 0;
    }

    public void clear() {
        for (int var1 = 0; var1 < this.modes; var1++) {
            this.mode_param[var1] = null;
        }

        this.mode_param = null;

        for (int var2 = 0; var2 < this.maps; var2++) {
            FuncMapping.mapping_P[this.map_type[var2]].free_info(this.map_param[var2]);
        }

        this.map_param = null;

        for (int var3 = 0; var3 < this.times; var3++) {
            FuncTime.time_P[this.time_type[var3]].free_info(this.time_param[var3]);
        }

        this.time_param = null;

        for (int var4 = 0; var4 < this.floors; var4++) {
            FuncFloor.floor_P[this.floor_type[var4]].free_info(this.floor_param[var4]);
        }

        this.floor_param = null;

        for (int var5 = 0; var5 < this.residues; var5++) {
            FuncResidue.residue_P[this.residue_type[var5]].free_info(this.residue_param[var5]);
        }

        this.residue_param = null;

        for (int var6 = 0; var6 < this.books; var6++) {
            if (this.book_param[var6] != null) {
                this.book_param[var6].clear();
                this.book_param[var6] = null;
            }
        }

        this.book_param = null;

        for (int var7 = 0; var7 < this.psys; var7++) {
            this.psy_param[var7].free();
        }
    }

    int unpack_info(Buffer buffer) {
        this.version = buffer.read(32);
        if (this.version != 0) {
            return -1;
        } else {
            this.channels = buffer.read(8);
            this.rate = buffer.read(32);
            this.bitrate_upper = buffer.read(32);
            this.bitrate_nominal = buffer.read(32);
            this.bitrate_lower = buffer.read(32);
            this.blocksizes[0] = 1 << buffer.read(4);
            this.blocksizes[1] = 1 << buffer.read(4);
            if (this.rate >= 1
                    && this.channels >= 1
                    && this.blocksizes[0] >= 8
                    && this.blocksizes[1] >= this.blocksizes[0]
                    && buffer.read(1) == 1) {
                return 0;
            } else {
                this.clear();
                return -1;
            }
        }
    }

    int unpack_books(Buffer buffer) {
        this.books = buffer.read(8) + 1;
        if (this.book_param == null || this.book_param.length != this.books) {
            this.book_param = new StaticCodeBook[this.books];
        }

        for (int var2 = 0; var2 < this.books; var2++) {
            this.book_param[var2] = new StaticCodeBook();
            if (this.book_param[var2].unpack(buffer) != 0) {
                this.clear();
                return -1;
            }
        }

        this.times = buffer.read(6) + 1;
        if (this.time_type == null || this.time_type.length != this.times) {
            this.time_type = new int[this.times];
        }

        if (this.time_param == null || this.time_param.length != this.times) {
            this.time_param = new Object[this.times];
        }

        for (int var3 = 0; var3 < this.times; var3++) {
            this.time_type[var3] = buffer.read(16);
            if (this.time_type[var3] < 0 || this.time_type[var3] >= 1) {
                this.clear();
                return -1;
            }

            this.time_param[var3] = FuncTime.time_P[this.time_type[var3]].unpack(this, buffer);
            if (this.time_param[var3] == null) {
                this.clear();
                return -1;
            }
        }

        this.floors = buffer.read(6) + 1;
        if (this.floor_type == null || this.floor_type.length != this.floors) {
            this.floor_type = new int[this.floors];
        }

        if (this.floor_param == null || this.floor_param.length != this.floors) {
            this.floor_param = new Object[this.floors];
        }

        for (int var4 = 0; var4 < this.floors; var4++) {
            this.floor_type[var4] = buffer.read(16);
            if (this.floor_type[var4] < 0 || this.floor_type[var4] >= 2) {
                this.clear();
                return -1;
            }

            this.floor_param[var4] = FuncFloor.floor_P[this.floor_type[var4]].unpack(this, buffer);
            if (this.floor_param[var4] == null) {
                this.clear();
                return -1;
            }
        }

        this.residues = buffer.read(6) + 1;
        if (this.residue_type == null || this.residue_type.length != this.residues) {
            this.residue_type = new int[this.residues];
        }

        if (this.residue_param == null || this.residue_param.length != this.residues) {
            this.residue_param = new Object[this.residues];
        }

        for (int var5 = 0; var5 < this.residues; var5++) {
            this.residue_type[var5] = buffer.read(16);
            if (this.residue_type[var5] < 0 || this.residue_type[var5] >= 3) {
                this.clear();
                return -1;
            }

            this.residue_param[var5] =
                    FuncResidue.residue_P[this.residue_type[var5]].unpack(this, buffer);
            if (this.residue_param[var5] == null) {
                this.clear();
                return -1;
            }
        }

        this.maps = buffer.read(6) + 1;
        if (this.map_type == null || this.map_type.length != this.maps) {
            this.map_type = new int[this.maps];
        }

        if (this.map_param == null || this.map_param.length != this.maps) {
            this.map_param = new Object[this.maps];
        }

        for (int var6 = 0; var6 < this.maps; var6++) {
            this.map_type[var6] = buffer.read(16);
            if (this.map_type[var6] < 0 || this.map_type[var6] >= 1) {
                this.clear();
                return -1;
            }

            this.map_param[var6] = FuncMapping.mapping_P[this.map_type[var6]].unpack(this, buffer);
            if (this.map_param[var6] == null) {
                this.clear();
                return -1;
            }
        }

        this.modes = buffer.read(6) + 1;
        if (this.mode_param == null || this.mode_param.length != this.modes) {
            this.mode_param = new InfoMode[this.modes];
        }

        for (int var7 = 0; var7 < this.modes; var7++) {
            this.mode_param[var7] = new InfoMode();
            this.mode_param[var7].blockflag = buffer.read(1);
            this.mode_param[var7].windowtype = buffer.read(16);
            this.mode_param[var7].transformtype = buffer.read(16);
            this.mode_param[var7].mapping = buffer.read(8);
            if (this.mode_param[var7].windowtype >= 1
                    || this.mode_param[var7].transformtype >= 1
                    || this.mode_param[var7].mapping >= this.maps) {
                this.clear();
                return -1;
            }
        }

        if (buffer.read(1) != 1) {
            this.clear();
            return -1;
        } else {
            return 0;
        }
    }

    public int synthesis_headerin(Comment comment, Packet packet) {
        Buffer var3 = new Buffer();
        if (packet != null) {
            var3.readinit(packet.packet_base, packet.packet, packet.bytes);
            byte[] var4 = new byte[6];
            int var5 = var3.read(8);
            var3.read(var4, 6);
            if (var4[0] != 118
                    || var4[1] != 111
                    || var4[2] != 114
                    || var4[3] != 98
                    || var4[4] != 105
                    || var4[5] != 115) {
                return -1;
            }

            switch (var5) {
                case 1:
                    if (packet.b_o_s == 0) {
                        return -1;
                    }

                    if (this.rate != 0) {
                        return -1;
                    }

                    return this.unpack_info(var3);
                case 2:
                case 4:
                default:
                    break;
                case 3:
                    if (this.rate == 0) {
                        return -1;
                    }

                    return comment.unpack(var3);
                case 5:
                    if (this.rate != 0 && comment.vendor != null) {
                        return this.unpack_books(var3);
                    }

                    return -1;
            }
        }

        return -1;
    }

    int pack_info(Buffer buffer) {
        buffer.write(1, 8);
        buffer.write(_vorbis);
        buffer.write(0, 32);
        buffer.write(this.channels, 8);
        buffer.write(this.rate, 32);
        buffer.write(this.bitrate_upper, 32);
        buffer.write(this.bitrate_nominal, 32);
        buffer.write(this.bitrate_lower, 32);
        buffer.write(Util.ilog2(this.blocksizes[0]), 4);
        buffer.write(Util.ilog2(this.blocksizes[1]), 4);
        buffer.write(1, 1);
        return 0;
    }

    int pack_books(Buffer buffer) {
        buffer.write(5, 8);
        buffer.write(_vorbis);
        buffer.write(this.books - 1, 8);

        for (int var2 = 0; var2 < this.books; var2++) {
            if (this.book_param[var2].pack(buffer) != 0) {
                return -1;
            }
        }

        buffer.write(this.times - 1, 6);

        for (int var3 = 0; var3 < this.times; var3++) {
            buffer.write(this.time_type[var3], 16);
            FuncTime.time_P[this.time_type[var3]].pack(this.time_param[var3], buffer);
        }

        buffer.write(this.floors - 1, 6);

        for (int var4 = 0; var4 < this.floors; var4++) {
            buffer.write(this.floor_type[var4], 16);
            FuncFloor.floor_P[this.floor_type[var4]].pack(this.floor_param[var4], buffer);
        }

        buffer.write(this.residues - 1, 6);

        for (int var5 = 0; var5 < this.residues; var5++) {
            buffer.write(this.residue_type[var5], 16);
            FuncResidue.residue_P[this.residue_type[var5]].pack(this.residue_param[var5], buffer);
        }

        buffer.write(this.maps - 1, 6);

        for (int var6 = 0; var6 < this.maps; var6++) {
            buffer.write(this.map_type[var6], 16);
            FuncMapping.mapping_P[this.map_type[var6]].pack(this, this.map_param[var6], buffer);
        }

        buffer.write(this.modes - 1, 6);

        for (int var7 = 0; var7 < this.modes; var7++) {
            buffer.write(this.mode_param[var7].blockflag, 1);
            buffer.write(this.mode_param[var7].windowtype, 16);
            buffer.write(this.mode_param[var7].transformtype, 16);
            buffer.write(this.mode_param[var7].mapping, 8);
        }

        buffer.write(1, 1);
        return 0;
    }

    public int blocksize(Packet packet) {
        Buffer var2 = new Buffer();
        var2.readinit(packet.packet_base, packet.packet, packet.bytes);
        if (var2.read(1) != 0) {
            return -135;
        } else {
            int var4 = 0;

            for (int var5 = this.modes; var5 > 1; var5 >>>= 1) {
                var4++;
            }

            int var3 = var2.read(var4);
            return var3 == -1 ? -136 : this.blocksizes[this.mode_param[var3].blockflag];
        }
    }

    @Override
    public String toString() {
        return "version:"
                + new Integer(this.version)
                + ", channels:"
                + new Integer(this.channels)
                + ", rate:"
                + new Integer(this.rate)
                + ", bitrate:"
                + new Integer(this.bitrate_upper)
                + ","
                + new Integer(this.bitrate_nominal)
                + ","
                + new Integer(this.bitrate_lower);
    }
}
