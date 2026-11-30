package paulscode.sound;

import java.net.URL;

import javax.sound.sampled.AudioFormat;

public interface ICodec {
    void reverseByteOrder(boolean bl);

    boolean initialize(URL uRL);

    boolean initialized();

    SoundBuffer read();

    SoundBuffer readAll();

    boolean endOfStream();

    void cleanup();

    AudioFormat getAudioFormat();
}
