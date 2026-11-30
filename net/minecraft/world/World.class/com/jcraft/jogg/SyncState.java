package com.jcraft.jogg;

public class SyncState {
    public byte[] data;
    int storage;
    int fill;
    int returned;
    int unsynced;
    int headerbytes;
    int bodybytes;
    private Page pageseek = new Page();
    private byte[] chksum = new byte[4];

    public int clear() {
        this.data = null;
        return 0;
    }

    public int buffer(int i) {
        if (this.returned != 0) {
            this.fill = this.fill - this.returned;
            if (this.fill > 0) {
                System.arraycopy(this.data, this.returned, this.data, 0, this.fill);
            }

            this.returned = 0;
        }

        if (i > this.storage - this.fill) {
            int var2 = i + this.fill + 4096;
            if (this.data != null) {
                byte[] var3 = new byte[var2];
                System.arraycopy(this.data, 0, var3, 0, this.data.length);
                this.data = var3;
            } else {
                this.data = new byte[var2];
            }

            this.storage = var2;
        }

        return this.fill;
    }

    public int wrote(int i) {
        if (this.fill + i > this.storage) {
            return -1;
        } else {
            this.fill += i;
            return 0;
        }
    }

    public int pageseek(Page page) {
        int var2 = this.returned;
        int var4 = this.fill - this.returned;
        if (this.headerbytes == 0) {
            if (var4 < 27) {
                return 0;
            }

            if (this.data[var2] != 79
                    || this.data[var2 + 1] != 103
                    || this.data[var2 + 2] != 103
                    || this.data[var2 + 3] != 83) {
                this.headerbytes = 0;
                this.bodybytes = 0;
                int var11 = 0;

                for (int var15 = 0; var15 < var4 - 1; var15++) {
                    if (this.data[var2 + 1 + var15] == 79) {
                        var11 = var2 + 1 + var15;
                        break;
                    }
                }

                if (var11 == 0) {
                    var11 = this.fill;
                }

                this.returned = var11;
                return -(var11 - var2);
            }

            int var5 = (this.data[var2 + 26] & 255) + 27;
            if (var4 < var5) {
                return 0;
            }

            for (int var6 = 0; var6 < (this.data[var2 + 26] & 255); var6++) {
                this.bodybytes = this.bodybytes + (this.data[var2 + 27 + var6] & 255);
            }

            this.headerbytes = var5;
        }

        if (this.bodybytes + this.headerbytes > var4) {
            return 0;
        } else {
            synchronized (this.chksum) {
                System.arraycopy(this.data, var2 + 22, this.chksum, 0, 4);
                this.data[var2 + 22] = 0;
                this.data[var2 + 23] = 0;
                this.data[var2 + 24] = 0;
                this.data[var2 + 25] = 0;
                Page var14 = this.pageseek;
                var14.header_base = this.data;
                var14.header = var2;
                var14.header_len = this.headerbytes;
                var14.body_base = this.data;
                var14.body = var2 + this.headerbytes;
                var14.body_len = this.bodybytes;
                var14.checksum();
                if (this.chksum[0] != this.data[var2 + 22]
                        || this.chksum[1] != this.data[var2 + 23]
                        || this.chksum[2] != this.data[var2 + 24]
                        || this.chksum[3] != this.data[var2 + 25]) {
                    System.arraycopy(this.chksum, 0, this.data, var2 + 22, 4);
                    this.headerbytes = 0;
                    this.bodybytes = 0;
                    int var3 = 0;

                    for (int var7 = 0; var7 < var4 - 1; var7++) {
                        if (this.data[var2 + 1 + var7] == 79) {
                            var3 = var2 + 1 + var7;
                            break;
                        }
                    }

                    if (var3 == 0) {
                        var3 = this.fill;
                    }

                    this.returned = var3;
                    return -(var3 - var2);
                }
            }

            var2 = this.returned;
            if (page != null) {
                page.header_base = this.data;
                page.header = var2;
                page.header_len = this.headerbytes;
                page.body_base = this.data;
                page.body = var2 + this.headerbytes;
                page.body_len = this.bodybytes;
            }

            this.unsynced = 0;
            this.returned = this.returned + (var4 = this.headerbytes + this.bodybytes);
            this.headerbytes = 0;
            this.bodybytes = 0;
            return var4;
        }
    }

    public int pageout(Page page) {
        do {
            int var2 = this.pageseek(page);
            if (var2 > 0) {
                return 1;
            }

            if (var2 == 0) {
                return 0;
            }
        } while (this.unsynced != 0);

        this.unsynced = 1;
        return -1;
    }

    public int reset() {
        this.fill = 0;
        this.returned = 0;
        this.unsynced = 0;
        this.headerbytes = 0;
        this.bodybytes = 0;
        return 0;
    }

    public void init() {}

    public int getDataOffset() {
        return this.returned;
    }

    public int getBufferOffset() {
        return this.fill;
    }
}
