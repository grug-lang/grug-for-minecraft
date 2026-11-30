package paulscode.sound.libraries;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;

import paulscode.sound.Channel;
import paulscode.sound.FilenameURL;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.Source;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.LinkedList;

import javax.sound.sampled.AudioFormat;

public class SourceLWJGLOpenAL extends Source {
    private ChannelLWJGLOpenAL channelOpenAL = (ChannelLWJGLOpenAL) this.channel;
    private IntBuffer myBuffer;
    private FloatBuffer listenerPosition;
    private FloatBuffer sourcePosition;
    private FloatBuffer sourceVelocity;

    public SourceLWJGLOpenAL(
            FloatBuffer floatBuffer,
            IntBuffer intBuffer,
            boolean bl,
            boolean bl2,
            boolean bl3,
            String string,
            FilenameURL filenameURL,
            SoundBuffer soundBuffer,
            float f,
            float g,
            float h,
            int i,
            float j,
            boolean bl4) {
        super(bl, bl2, bl3, string, filenameURL, soundBuffer, f, g, h, i, j, bl4);
        this.reverseByteOrder = true;
        if (this.codec != null) {
            this.codec.reverseByteOrder(true);
        }

        this.listenerPosition = floatBuffer;
        this.myBuffer = intBuffer;
        this.libraryType = LibraryLWJGLOpenAL.class;
        this.pitch = 1.0F;
        this.resetALInformation();
    }

    public SourceLWJGLOpenAL(
            FloatBuffer floatBuffer, IntBuffer intBuffer, Source source, SoundBuffer soundBuffer) {
        super(source, soundBuffer);
        this.reverseByteOrder = true;
        if (this.codec != null) {
            this.codec.reverseByteOrder(true);
        }

        this.listenerPosition = floatBuffer;
        this.myBuffer = intBuffer;
        this.libraryType = LibraryLWJGLOpenAL.class;
        this.pitch = 1.0F;
        this.resetALInformation();
    }

    public SourceLWJGLOpenAL(
            FloatBuffer floatBuffer,
            AudioFormat audioFormat,
            boolean bl,
            String string,
            float f,
            float g,
            float h,
            int i,
            float j) {
        super(audioFormat, bl, string, f, g, h, i, j);
        this.reverseByteOrder = true;
        this.listenerPosition = floatBuffer;
        this.libraryType = LibraryLWJGLOpenAL.class;
        this.pitch = 1.0F;
        this.resetALInformation();
    }

    @Override
    public void cleanup() {
        super.cleanup();
    }

    public void changeSource(
            FloatBuffer floatBuffer,
            IntBuffer intBuffer,
            boolean bl,
            boolean bl2,
            boolean bl3,
            String string,
            FilenameURL filenameURL,
            SoundBuffer soundBuffer,
            float f,
            float g,
            float h,
            int i,
            float j,
            boolean bl4) {
        super.changeSource(bl, bl2, bl3, string, filenameURL, soundBuffer, f, g, h, i, j, bl4);
        this.reverseByteOrder = true;
        this.listenerPosition = floatBuffer;
        this.myBuffer = intBuffer;
        this.pitch = 1.0F;
        this.resetALInformation();
    }

    @Override
    public boolean incrementSoundSequence() {
        if (!this.toStream) {
            this.errorMessage(
                    "Method 'incrementSoundSequence' may only be used for streaming sources.");
            return false;
        } else {
            synchronized (this.soundSequenceLock) {
                if (this.soundSequenceQueue != null && this.soundSequenceQueue.size() > 0) {
                    this.filenameURL = (FilenameURL) this.soundSequenceQueue.remove(0);
                    if (this.codec != null) {
                        this.codec.cleanup();
                    }

                    this.codec = SoundSystemConfig.getCodec(this.filenameURL.getFilename());
                    if (this.codec != null) {
                        this.codec.reverseByteOrder(true);
                        if (this.codec.getAudioFormat() == null) {
                            this.codec.initialize(this.filenameURL.getURL());
                        }

                        AudioFormat var2 = this.codec.getAudioFormat();
                        if (var2 == null) {
                            this.errorMessage(
                                    "Audio Format null in method 'incrementSoundSequence'");
                            return false;
                        }

                        short var3 = 0;
                        if (var2.getChannels() == 1) {
                            if (var2.getSampleSizeInBits() == 8) {
                                var3 = 4352;
                            } else {
                                if (var2.getSampleSizeInBits() != 16) {
                                    this.errorMessage(
                                            "Illegal sample size in method"
                                                    + " 'incrementSoundSequence'");
                                    return false;
                                }

                                var3 = 4353;
                            }
                        } else {
                            if (var2.getChannels() != 2) {
                                this.errorMessage(
                                        "Audio data neither mono nor stereo in method"
                                                + " 'incrementSoundSequence'");
                                return false;
                            }

                            if (var2.getSampleSizeInBits() == 8) {
                                var3 = 4354;
                            } else {
                                if (var2.getSampleSizeInBits() != 16) {
                                    this.errorMessage(
                                            "Illegal sample size in method"
                                                    + " 'incrementSoundSequence'");
                                    return false;
                                }

                                var3 = 4355;
                            }
                        }

                        this.channelOpenAL.setFormat(var3, (int) var2.getSampleRate());
                        this.preLoad = true;
                    }

                    return true;
                } else {
                    return false;
                }
            }
        }
    }

    @Override
    public void listenerMoved() {
        this.positionChanged();
    }

    @Override
    public void setPosition(float f, float g, float h) {
        super.setPosition(f, g, h);
        if (this.sourcePosition == null) {
            this.resetALInformation();
        } else {
            this.positionChanged();
        }

        this.sourcePosition.put(0, f);
        this.sourcePosition.put(1, g);
        this.sourcePosition.put(2, h);
        if (this.channel != null
                && this.channel.attachedSource == this
                && this.channelOpenAL != null
                && this.channelOpenAL.ALSource != null) {
            AL10.alSource(this.channelOpenAL.ALSource.get(0), 4100, this.sourcePosition);
            this.checkALError();
        }
    }

    @Override
    public void positionChanged() {
        this.calculateDistance();
        this.calculateGain();
        if (this.channel != null
                && this.channel.attachedSource == this
                && this.channelOpenAL != null
                && this.channelOpenAL.ALSource != null) {
            AL10.alSourcef(
                    this.channelOpenAL.ALSource.get(0),
                    4106,
                    this.gain * this.sourceVolume * Math.abs(this.fadeOutGain) * this.fadeInGain);
            this.checkALError();
        }

        this.checkPitch();
    }

    private void checkPitch() {
        if (this.channel != null
                && this.channel.attachedSource == this
                && LibraryLWJGLOpenAL.alPitchSupported()
                && this.channelOpenAL != null
                && this.channelOpenAL.ALSource != null) {
            AL10.alSourcef(this.channelOpenAL.ALSource.get(0), 4099, this.pitch);
            this.checkALError();
        }
    }

    @Override
    public void setLooping(boolean bl) {
        super.setLooping(bl);
        if (this.channel != null
                && this.channel.attachedSource == this
                && this.channelOpenAL != null
                && this.channelOpenAL.ALSource != null) {
            if (bl) {
                AL10.alSourcei(this.channelOpenAL.ALSource.get(0), 4103, 1);
            } else {
                AL10.alSourcei(this.channelOpenAL.ALSource.get(0), 4103, 0);
            }

            this.checkALError();
        }
    }

    @Override
    public void setAttenuation(int i) {
        super.setAttenuation(i);
        if (this.channel != null
                && this.channel.attachedSource == this
                && this.channelOpenAL != null
                && this.channelOpenAL.ALSource != null) {
            if (i == 1) {
                AL10.alSourcef(this.channelOpenAL.ALSource.get(0), 4129, this.distOrRoll);
            } else {
                AL10.alSourcef(this.channelOpenAL.ALSource.get(0), 4129, 0.0F);
            }

            this.checkALError();
        }
    }

    @Override
    public void setDistOrRoll(float f) {
        super.setDistOrRoll(f);
        if (this.channel != null
                && this.channel.attachedSource == this
                && this.channelOpenAL != null
                && this.channelOpenAL.ALSource != null) {
            if (this.attModel == 1) {
                AL10.alSourcef(this.channelOpenAL.ALSource.get(0), 4129, f);
            } else {
                AL10.alSourcef(this.channelOpenAL.ALSource.get(0), 4129, 0.0F);
            }

            this.checkALError();
        }
    }

    @Override
    public void setPitch(float f) {
        super.setPitch(f);
        this.checkPitch();
    }

    @Override
    public void play(Channel channel) {
        if (!this.active()) {
            if (this.toLoop) {
                this.toPlay = true;
            }
        } else if (channel == null) {
            this.errorMessage("Unable to play source, because channel was null");
        } else {
            boolean var2 = this.channel != channel;
            if (this.channel != null && this.channel.attachedSource != this) {
                var2 = true;
            }

            boolean var3 = this.paused();
            super.play(channel);
            this.channelOpenAL = (ChannelLWJGLOpenAL) this.channel;
            if (var2) {
                this.setPosition(this.position.x, this.position.y, this.position.z);
                this.checkPitch();
                if (this.channelOpenAL != null && this.channelOpenAL.ALSource != null) {
                    if (LibraryLWJGLOpenAL.alPitchSupported()) {
                        AL10.alSourcef(this.channelOpenAL.ALSource.get(0), 4099, this.pitch);
                        this.checkALError();
                    }

                    AL10.alSource(this.channelOpenAL.ALSource.get(0), 4100, this.sourcePosition);
                    this.checkALError();
                    AL10.alSource(this.channelOpenAL.ALSource.get(0), 4102, this.sourceVelocity);
                    this.checkALError();
                    if (this.attModel == 1) {
                        AL10.alSourcef(this.channelOpenAL.ALSource.get(0), 4129, this.distOrRoll);
                    } else {
                        AL10.alSourcef(this.channelOpenAL.ALSource.get(0), 4129, 0.0F);
                    }

                    this.checkALError();
                    if (this.toLoop && !this.toStream) {
                        AL10.alSourcei(this.channelOpenAL.ALSource.get(0), 4103, 1);
                    } else {
                        AL10.alSourcei(this.channelOpenAL.ALSource.get(0), 4103, 0);
                    }

                    this.checkALError();
                }

                if (!this.toStream) {
                    if (this.myBuffer == null) {
                        this.errorMessage("No sound buffer to play");
                        return;
                    }

                    this.channelOpenAL.attachBuffer(this.myBuffer);
                }
            }

            if (!this.playing()) {
                if (this.toStream && !var3) {
                    if (this.codec == null) {
                        this.errorMessage("Decoder null in method 'play'");
                        return;
                    }

                    if (this.codec.getAudioFormat() == null) {
                        this.codec.initialize(this.filenameURL.getURL());
                    }

                    AudioFormat var4 = this.codec.getAudioFormat();
                    if (var4 == null) {
                        this.errorMessage("Audio Format null in method 'play'");
                        return;
                    }

                    short var5 = 0;
                    if (var4.getChannels() == 1) {
                        if (var4.getSampleSizeInBits() == 8) {
                            var5 = 4352;
                        } else {
                            if (var4.getSampleSizeInBits() != 16) {
                                this.errorMessage("Illegal sample size in method 'play'");
                                return;
                            }

                            var5 = 4353;
                        }
                    } else {
                        if (var4.getChannels() != 2) {
                            this.errorMessage(
                                    "Audio data neither mono nor stereo in method 'play'");
                            return;
                        }

                        if (var4.getSampleSizeInBits() == 8) {
                            var5 = 4354;
                        } else {
                            if (var4.getSampleSizeInBits() != 16) {
                                this.errorMessage("Illegal sample size in method 'play'");
                                return;
                            }

                            var5 = 4355;
                        }
                    }

                    this.channelOpenAL.setFormat(var5, (int) var4.getSampleRate());
                    this.preLoad = true;
                }

                this.channel.play();
                if (this.pitch != 1.0F) {
                    this.checkPitch();
                }
            }
        }
    }

    @Override
    public boolean preLoad() {
        if (this.codec == null) {
            return false;
        } else {
            this.codec.initialize(this.filenameURL.getURL());
            LinkedList var1 = new LinkedList();

            for (int var2 = 0; var2 < SoundSystemConfig.getNumberStreamingBuffers(); var2++) {
                this.soundBuffer = this.codec.read();
                if (this.soundBuffer == null || this.soundBuffer.audioData == null) {
                    break;
                }

                var1.add(this.soundBuffer.audioData);
            }

            this.positionChanged();
            this.channel.preLoadBuffers(var1);
            this.preLoad = false;
            return true;
        }
    }

    private void resetALInformation() {
        this.sourcePosition =
                BufferUtils.createFloatBuffer(3)
                        .put(new float[] {this.position.x, this.position.y, this.position.z});
        this.sourceVelocity = BufferUtils.createFloatBuffer(3).put(new float[] {0.0F, 0.0F, 0.0F});
        ((Buffer) this.sourcePosition).flip();
        ((Buffer) this.sourceVelocity).flip();
        this.positionChanged();
    }

    private void calculateDistance() {
        if (this.listenerPosition != null) {
            double var1 = this.position.x - this.listenerPosition.get(0);
            double var3 = this.position.y - this.listenerPosition.get(1);
            double var5 = this.position.z - this.listenerPosition.get(2);
            this.distanceFromListener = (float) Math.sqrt(var1 * var1 + var3 * var3 + var5 * var5);
        }
    }

    private void calculateGain() {
        if (this.attModel == 2) {
            if (this.distanceFromListener <= 0.0F) {
                this.gain = 1.0F;
            } else if (this.distanceFromListener >= this.distOrRoll) {
                this.gain = 0.0F;
            } else {
                this.gain = 1.0F - this.distanceFromListener / this.distOrRoll;
            }

            if (this.gain > 1.0F) {
                this.gain = 1.0F;
            }

            if (this.gain < 0.0F) {
                this.gain = 0.0F;
            }
        } else {
            this.gain = 1.0F;
        }
    }

    private boolean checkALError() {
        switch (AL10.alGetError()) {
            case 0:
                return false;
            case 40961:
                this.errorMessage("Invalid name parameter.");
                return true;
            case 40962:
                this.errorMessage("Invalid parameter.");
                return true;
            case 40963:
                this.errorMessage("Invalid enumerated parameter value.");
                return true;
            case 40964:
                this.errorMessage("Illegal call.");
                return true;
            case 40965:
                this.errorMessage("Unable to allocate memory.");
                return true;
            default:
                this.errorMessage("An unrecognized error occurred.");
                return true;
        }
    }
}
