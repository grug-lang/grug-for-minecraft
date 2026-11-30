package paulscode.sound.codecs;

import java.io.InputStream;

public class CodecMus extends CodecJOrbis {
    @Override
    protected InputStream openInputStream() {
        return new CodecMus$MusInputStream(this, this.url, this.urlConnection.getInputStream());
    }
}
