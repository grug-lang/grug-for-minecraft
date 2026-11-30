package com.jcraft.jogg;

public class Buffer {
    private static final int BUFFER_INCREMENT = 256;
    private static final int[] mask =
            new int[] {
                0,
                1,
                3,
                7,
                15,
                31,
                63,
                127,
                255,
                511,
                1023,
                2047,
                4095,
                8191,
                16383,
                32767,
                65535,
                131071,
                262143,
                524287,
                1048575,
                2097151,
                4194303,
                8388607,
                16777215,
                33554431,
                67108863,
                134217727,
                268435455,
                536870911,
                1073741823,
                Integer.MAX_VALUE,
                -1
            };
    int ptr = 0;
    byte[] buffer = null;
    int endbit = 0;
    int endbyte = 0;
    int storage = 0;

    public void writeinit() {
        this.buffer = new byte[256];
        this.ptr = 0;
        this.buffer[0] = 0;
        this.storage = 256;
    }

    public void write(byte[] bs) {
        for (int var2 = 0; var2 < bs.length && bs[var2] != 0; var2++) {
            this.write(bs[var2], 8);
        }
    }

    public void read(byte[] bs, int i) {
        int var3 = 0;

        while (i-- != 0) {
            bs[var3++] = (byte) this.read(8);
        }
    }

    void reset() {
        this.ptr = 0;
        this.buffer[0] = 0;
        this.endbit = this.endbyte = 0;
    }

    public void writeclear() {
        this.buffer = null;
    }

    public void readinit(byte[] bs, int i) {
        this.readinit(bs, 0, i);
    }

    public void readinit(byte[] bs, int i, int j) {
        this.ptr = i;
        this.buffer = bs;
        this.endbit = this.endbyte = 0;
        this.storage = j;
    }

    public void write(int i, int j) {
        if (this.endbyte + 4 >= this.storage) {
            byte[] var3 = new byte[this.storage + 256];
            System.arraycopy(this.buffer, 0, var3, 0, this.storage);
            this.buffer = var3;
            this.storage += 256;
        }

        i &= mask[j];
        j += this.endbit;
        this.buffer[this.ptr] = (byte) (this.buffer[this.ptr] | (byte) (i << this.endbit));
        if (j >= 8) {
            this.buffer[this.ptr + 1] = (byte) (i >>> 8 - this.endbit);
            if (j >= 16) {
                this.buffer[this.ptr + 2] = (byte) (i >>> 16 - this.endbit);
                if (j >= 24) {
                    this.buffer[this.ptr + 3] = (byte) (i >>> 24 - this.endbit);
                    if (j >= 32) {
                        if (this.endbit > 0) {
                            this.buffer[this.ptr + 4] = (byte) (i >>> 32 - this.endbit);
                        } else {
                            this.buffer[this.ptr + 4] = 0;
                        }
                    }
                }
            }
        }

        this.endbyte += j / 8;
        this.ptr += j / 8;
        this.endbit = j & 7;
    }

    public int look(int i) {
        int var3 = mask[i];
        i += this.endbit;
        if (this.endbyte + 4 >= this.storage && this.endbyte + (i - 1) / 8 >= this.storage) {
            return -1;
        } else {
            int var2 = (this.buffer[this.ptr] & 255) >>> this.endbit;
            if (i > 8) {
                var2 |= (this.buffer[this.ptr + 1] & 255) << 8 - this.endbit;
                if (i > 16) {
                    var2 |= (this.buffer[this.ptr + 2] & 255) << 16 - this.endbit;
                    if (i > 24) {
                        var2 |= (this.buffer[this.ptr + 3] & 255) << 24 - this.endbit;
                        if (i > 32 && this.endbit != 0) {
                            var2 |= (this.buffer[this.ptr + 4] & 255) << 32 - this.endbit;
                        }
                    }
                }
            }

            return var3 & var2;
        }
    }

    public int look1() {
        return this.endbyte >= this.storage ? -1 : this.buffer[this.ptr] >> this.endbit & 1;
    }

    public void adv(int i) {
        i += this.endbit;
        this.ptr += i / 8;
        this.endbyte += i / 8;
        this.endbit = i & 7;
    }

    public void adv1() {
        this.endbit++;
        if (this.endbit > 7) {
            this.endbit = 0;
            this.ptr++;
            this.endbyte++;
        }
    }

    public int read(int i) {
        int var3 = mask[i];
        i += this.endbit;
        if (this.endbyte + 4 >= this.storage) {
            byte var2 = -1;
            if (this.endbyte + (i - 1) / 8 >= this.storage) {
                this.ptr += i / 8;
                this.endbyte += i / 8;
                this.endbit = i & 7;
                return var2;
            }
        }

        int var5 = (this.buffer[this.ptr] & 255) >>> this.endbit;
        if (i > 8) {
            var5 |= (this.buffer[this.ptr + 1] & 255) << 8 - this.endbit;
            if (i > 16) {
                var5 |= (this.buffer[this.ptr + 2] & 255) << 16 - this.endbit;
                if (i > 24) {
                    var5 |= (this.buffer[this.ptr + 3] & 255) << 24 - this.endbit;
                    if (i > 32 && this.endbit != 0) {
                        var5 |= (this.buffer[this.ptr + 4] & 255) << 32 - this.endbit;
                    }
                }
            }
        }

        var5 &= var3;
        this.ptr += i / 8;
        this.endbyte += i / 8;
        this.endbit = i & 7;
        return var5;
    }

    public int readB(int i) {
        int var3 = 32 - i;
        i += this.endbit;
        if (this.endbyte + 4 >= this.storage) {
            byte var2 = -1;
            if (this.endbyte * 8 + i > this.storage * 8) {
                this.ptr += i / 8;
                this.endbyte += i / 8;
                this.endbit = i & 7;
                return var2;
            }
        }

        int var5 = (this.buffer[this.ptr] & 255) << 24 + this.endbit;
        if (i > 8) {
            var5 |= (this.buffer[this.ptr + 1] & 255) << 16 + this.endbit;
            if (i > 16) {
                var5 |= (this.buffer[this.ptr + 2] & 255) << 8 + this.endbit;
                if (i > 24) {
                    var5 |= (this.buffer[this.ptr + 3] & 255) << this.endbit;
                    if (i > 32 && this.endbit != 0) {
                        var5 |= (this.buffer[this.ptr + 4] & 255) >> 8 - this.endbit;
                    }
                }
            }
        }

        var5 = var5 >>> (var3 >> 1) >>> (var3 + 1 >> 1);
        this.ptr += i / 8;
        this.endbyte += i / 8;
        this.endbit = i & 7;
        return var5;
    }

    public int read1() {
        if (this.endbyte >= this.storage) {
            byte var2 = -1;
            this.endbit++;
            if (this.endbit > 7) {
                this.endbit = 0;
                this.ptr++;
                this.endbyte++;
            }

            return var2;
        } else {
            int var1 = this.buffer[this.ptr] >> this.endbit & 1;
            this.endbit++;
            if (this.endbit > 7) {
                this.endbit = 0;
                this.ptr++;
                this.endbyte++;
            }

            return var1;
        }
    }

    public int bytes() {
        return this.endbyte + (this.endbit + 7) / 8;
    }

    public int bits() {
        return this.endbyte * 8 + this.endbit;
    }

    public byte[] buffer() {
        return this.buffer;
    }

    public static int ilog(int i) {
        int var1 = 0;

        while (i > 0) {
            var1++;
            i >>>= 1;
        }

        return var1;
    }

    public static void report(String string) {
        System.err.println(string);
        System.exit(1);
    }
}
