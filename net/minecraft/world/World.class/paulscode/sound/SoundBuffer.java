package paulscode.sound;

import javax.sound.sampled.AudioFormat;

public class SoundBuffer {
    public byte[] audioData;
    public AudioFormat audioFormat;

    public SoundBuffer(byte[] bs, AudioFormat audioFormat) {
        this.audioData = bs;
        this.audioFormat = audioFormat;
    }

    public void cleanup() {
        this.audioData = null;
        this.audioFormat = null;
    }

    public void trimData(int i) {
        if (this.audioData != null && i != 0) {
            if (this.audioData.length > i) {
                byte[] var2 = new byte[i];
                System.arraycopy(this.audioData, 0, var2, 0, i);
                this.audioData = var2;
            }
        } else {
            this.audioData = null;
        }
    }
}
