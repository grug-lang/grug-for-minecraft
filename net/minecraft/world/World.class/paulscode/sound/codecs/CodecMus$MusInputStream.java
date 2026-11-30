package paulscode.sound.codecs;

import java.io.InputStream;
import java.net.URL;

class CodecMus$MusInputStream extends InputStream {
    private int hash;
    private InputStream inputStream;
    byte[] buffer;

    public CodecMus$MusInputStream(CodecMus codecMus, URL fileURL, InputStream inputStream) {
        this.f_55252435 = codecMus;
        this.buffer = new byte[1];
        this.inputStream = inputStream;
        String var4 = fileURL.getPath();
        var4 = var4.substring(var4.lastIndexOf("/") + 1);
        this.hash = var4.hashCode();
    }

    @Override
    public int read() {
        int var1 = this.read(this.buffer, 0, 1);
        return var1 < 0 ? var1 : this.buffer[0];
    }

    @Override
    public int read(byte[] bs, int i, int j) {
        j = this.inputStream.read(bs, i, j);

        for (int var4 = 0; var4 < j; var4++) {
            byte var5 = bs[i + var4] = (byte) (bs[i + var4] ^ this.hash >> 8);
            this.hash = this.hash * 498729871 + 85731 * var5;
        }

        return j;
    }
}
