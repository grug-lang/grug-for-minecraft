package paulscode.sound.libraries;

import org.lwjgl.BufferUtils;
import org.lwjgl.LWJGLException;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;

import paulscode.sound.Channel;
import paulscode.sound.FilenameURL;
import paulscode.sound.ICodec;
import paulscode.sound.Library;
import paulscode.sound.ListenerData;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.SoundSystemException;
import paulscode.sound.Source;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Set;

import javax.sound.sampled.AudioFormat;

public class LibraryLWJGLOpenAL extends Library {
    private static final boolean GET = false;
    private static final boolean SET = true;
    private static final boolean XXX = false;
    private FloatBuffer listenerPositionAL = null;
    private FloatBuffer listenerOrientation = null;
    private FloatBuffer listenerVelocity = null;
    private HashMap ALBufferMap = null;
    private static boolean alPitchSupported = true;

    public LibraryLWJGLOpenAL() {
        this.ALBufferMap = new HashMap();
    }

    @Override
    public void init() {
        boolean var1 = false;

        try {
            AL.create();
            var1 = this.checkALError();
        } catch (LWJGLException var5) {
            this.errorMessage(
                    "Unable to initialize OpenAL.  Probable cause: OpenAL not supported.");
            this.printStackTrace(var5);
            throw new SoundSystemException(var5.getMessage(), 6);
        }

        if (var1) {
            this.importantMessage("OpenAL did not initialize properly!");
        } else {
            this.message("OpenAL initialized.");
        }

        this.listenerPositionAL =
                BufferUtils.createFloatBuffer(3)
                        .put(
                                new float[] {
                                    this.listener.position.x,
                                    this.listener.position.y,
                                    this.listener.position.z
                                });
        this.listenerOrientation =
                BufferUtils.createFloatBuffer(6)
                        .put(
                                new float[] {
                                    this.listener.lookAt.x,
                                    this.listener.lookAt.y,
                                    this.listener.lookAt.z,
                                    this.listener.up.x,
                                    this.listener.up.y,
                                    this.listener.up.z
                                });
        this.listenerVelocity =
                BufferUtils.createFloatBuffer(3).put(new float[] {0.0F, 0.0F, 0.0F});
        ((Buffer) this.listenerPositionAL).flip();
        ((Buffer) this.listenerOrientation).flip();
        ((Buffer) this.listenerVelocity).flip();
        AL10.alListener(4100, this.listenerPositionAL);
        var1 = this.checkALError() || var1;
        AL10.alListener(4111, this.listenerOrientation);
        var1 = this.checkALError() || var1;
        AL10.alListener(4102, this.listenerVelocity);
        var1 = this.checkALError() || var1;
        if (var1) {
            this.importantMessage("OpenAL did not initialize properly!");
            throw new SoundSystemException(
                    "Problem encountered while loading OpenAL or creating the listener.  Probably"
                            + " cause:  OpenAL not supported",
                    6);
        } else {
            super.init();
            ChannelLWJGLOpenAL var2 = (ChannelLWJGLOpenAL) this.normalChannels.get(1);

            try {
                AL10.alSourcef(var2.ALSource.get(0), 4099, 1.0F);
                if (this.checkALError()) {
                    alPitchSupported(true, false);
                    throw new SoundSystemException("OpenAL: AL_PITCH not supported.", 13);
                } else {
                    alPitchSupported(true, true);
                }
            } catch (Exception var4) {
                alPitchSupported(true, false);
                throw new SoundSystemException("OpenAL: AL_PITCH not supported.", 13);
            }
        }
    }

    public static boolean libraryCompatible() {
        if (AL.isCreated()) {
            return true;
        } else {
            try {
                AL.create();
            } catch (Exception var2) {
                return false;
            }

            try {
                AL.destroy();
            } catch (Exception var1) {
            }

            return true;
        }
    }

    @Override
    protected Channel createChannel(int i) {
        IntBuffer var3 = BufferUtils.createIntBuffer(1);

        try {
            AL10.alGenSources(var3);
        } catch (Exception var5) {
            AL10.alGetError();
            return null;
        }

        return AL10.alGetError() != 0 ? null : new ChannelLWJGLOpenAL(i, var3);
    }

    @Override
    public void cleanup() {
        super.cleanup();

        for (String var3 : this.bufferMap.keySet()) {
            IntBuffer var4 = (IntBuffer) this.ALBufferMap.get(var3);
            if (var4 != null) {
                AL10.alDeleteBuffers(var4);
                this.checkALError();
                ((Buffer) var4).clear();
            }
        }

        this.bufferMap.clear();
        AL.destroy();
        this.bufferMap = null;
        this.listenerPositionAL = null;
        this.listenerOrientation = null;
        this.listenerVelocity = null;
    }

    @Override
    public boolean loadSound(FilenameURL filenameURL) {
        if (this.bufferMap == null) {
            this.bufferMap = new HashMap();
            this.importantMessage("Buffer Map was null in method 'loadSound'");
        }

        if (this.ALBufferMap == null) {
            this.ALBufferMap = new HashMap();
            this.importantMessage("Open AL Buffer Map was null in method'loadSound'");
        }

        if (this.errorCheck(
                filenameURL == null, "Filename/URL not specified in method 'loadSound'")) {
            return false;
        } else if (this.bufferMap.get(filenameURL.getFilename()) != null) {
            return true;
        } else {
            ICodec var2 = SoundSystemConfig.getCodec(filenameURL.getFilename());
            if (this.errorCheck(
                    var2 == null,
                    "No codec found for file '"
                            + filenameURL.getFilename()
                            + "' in method 'loadSound'")) {
                return false;
            } else {
                var2.initialize(filenameURL.getURL());
                SoundBuffer var3 = var2.readAll();
                var2.cleanup();
                Object var8 = null;
                if (this.errorCheck(var3 == null, "Sound buffer null in method 'loadSound'")) {
                    return false;
                } else {
                    this.bufferMap.put(filenameURL.getFilename(), var3);
                    AudioFormat var4 = var3.audioFormat;
                    short var5 = 0;
                    if (var4.getChannels() == 1) {
                        if (var4.getSampleSizeInBits() == 8) {
                            var5 = 4352;
                        } else {
                            if (var4.getSampleSizeInBits() != 16) {
                                this.errorMessage("Illegal sample size in method 'loadSound'");
                                return false;
                            }

                            var5 = 4353;
                        }
                    } else {
                        if (var4.getChannels() != 2) {
                            this.errorMessage("File neither mono nor stereo in method 'loadSound'");
                            return false;
                        }

                        if (var4.getSampleSizeInBits() == 8) {
                            var5 = 4354;
                        } else {
                            if (var4.getSampleSizeInBits() != 16) {
                                this.errorMessage("Illegal sample size in method 'loadSound'");
                                return false;
                            }

                            var5 = 4355;
                        }
                    }

                    IntBuffer var6 = BufferUtils.createIntBuffer(1);
                    AL10.alGenBuffers(var6);
                    if (this.errorCheck(
                            AL10.alGetError() != 0,
                            "alGenBuffers error when loading " + filenameURL.getFilename())) {
                        return false;
                    } else {
                        ByteBuffer var7 = BufferUtils.createByteBuffer(var3.audioData.length);
                        ((Buffer) var7).clear();
                        var7.put(var3.audioData);
                        ((Buffer) var7).flip();
                        AL10.alBufferData(var6.get(0), var5, var7, (int) var4.getSampleRate());
                        if (this.errorCheck(
                                        AL10.alGetError() != 0,
                                        "alBufferData error when loading "
                                                + filenameURL.getFilename())
                                && this.errorCheck(
                                        var6 == null,
                                        "Sound buffer was not created for "
                                                + filenameURL.getFilename())) {
                            return false;
                        } else {
                            this.ALBufferMap.put(filenameURL.getFilename(), var6);
                            return true;
                        }
                    }
                }
            }
        }
    }

    @Override
    public void unloadSound(String string) {
        this.ALBufferMap.remove(string);
        super.unloadSound(string);
    }

    @Override
    public void setMasterVolume(float f) {
        super.setMasterVolume(f);
        AL10.alListenerf(4106, f);
        this.checkALError();
    }

    @Override
    public void newSource(
            boolean bl,
            boolean bl2,
            boolean bl3,
            String string,
            FilenameURL filenameURL,
            float f,
            float g,
            float h,
            int i,
            float j) {
        IntBuffer var11 = null;
        if (!bl2) {
            var11 = (IntBuffer) this.ALBufferMap.get(filenameURL.getFilename());
            if (var11 == null && !this.loadSound(filenameURL)) {
                this.errorMessage(
                        "Source '"
                                + string
                                + "' was not created "
                                + "because an error occurred while loading "
                                + filenameURL.getFilename());
                return;
            }

            var11 = (IntBuffer) this.ALBufferMap.get(filenameURL.getFilename());
            if (var11 == null) {
                this.errorMessage(
                        "Source '"
                                + string
                                + "' was not created "
                                + "because a sound buffer was not found for "
                                + filenameURL.getFilename());
                return;
            }
        }

        SoundBuffer var12 = null;
        if (!bl2) {
            var12 = (SoundBuffer) this.bufferMap.get(filenameURL.getFilename());
            if (var12 == null && !this.loadSound(filenameURL)) {
                this.errorMessage(
                        "Source '"
                                + string
                                + "' was not created "
                                + "because an error occurred while loading "
                                + filenameURL.getFilename());
                return;
            }

            var12 = (SoundBuffer) this.bufferMap.get(filenameURL.getFilename());
            if (var12 == null) {
                this.errorMessage(
                        "Source '"
                                + string
                                + "' was not created "
                                + "because audio data was not found for "
                                + filenameURL.getFilename());
                return;
            }
        }

        this.sourceMap.put(
                string,
                new SourceLWJGLOpenAL(
                        this.listenerPositionAL,
                        var11,
                        bl,
                        bl2,
                        bl3,
                        string,
                        filenameURL,
                        var12,
                        f,
                        g,
                        h,
                        i,
                        j,
                        false));
    }

    @Override
    public void rawDataStream(
            AudioFormat audioFormat,
            boolean bl,
            String string,
            float f,
            float g,
            float h,
            int i,
            float j) {
        this.sourceMap.put(
                string,
                new SourceLWJGLOpenAL(
                        this.listenerPositionAL, audioFormat, bl, string, f, g, h, i, j));
    }

    @Override
    public void quickPlay(
            boolean bl,
            boolean bl2,
            boolean bl3,
            String string,
            FilenameURL filenameURL,
            float f,
            float g,
            float h,
            int i,
            float j,
            boolean bl4) {
        IntBuffer var12 = null;
        if (!bl2) {
            var12 = (IntBuffer) this.ALBufferMap.get(filenameURL.getFilename());
            if (var12 == null) {
                this.loadSound(filenameURL);
            }

            var12 = (IntBuffer) this.ALBufferMap.get(filenameURL.getFilename());
            if (var12 == null) {
                this.errorMessage("Sound buffer was not created for " + filenameURL.getFilename());
                return;
            }
        }

        SoundBuffer var13 = null;
        if (!bl2) {
            var13 = (SoundBuffer) this.bufferMap.get(filenameURL.getFilename());
            if (var13 == null && !this.loadSound(filenameURL)) {
                this.errorMessage(
                        "Source '"
                                + string
                                + "' was not created "
                                + "because an error occurred while loading "
                                + filenameURL.getFilename());
                return;
            }

            var13 = (SoundBuffer) this.bufferMap.get(filenameURL.getFilename());
            if (var13 == null) {
                this.errorMessage(
                        "Source '"
                                + string
                                + "' was not created "
                                + "because audio data was not found for "
                                + filenameURL.getFilename());
                return;
            }
        }

        SourceLWJGLOpenAL var14 =
                new SourceLWJGLOpenAL(
                        this.listenerPositionAL,
                        var12,
                        bl,
                        bl2,
                        bl3,
                        string,
                        filenameURL,
                        var13,
                        f,
                        g,
                        h,
                        i,
                        j,
                        false);
        this.sourceMap.put(string, var14);
        this.play(var14);
        if (bl4) {
            var14.setTemporary(true);
        }
    }

    @Override
    public void copySources(HashMap hashMap) {
        if (hashMap != null) {
            Set var2 = hashMap.keySet();
            Iterator var3 = var2.iterator();
            if (this.bufferMap == null) {
                this.bufferMap = new HashMap();
                this.importantMessage("Buffer Map was null in method 'copySources'");
            }

            if (this.ALBufferMap == null) {
                this.ALBufferMap = new HashMap();
                this.importantMessage("Open AL Buffer Map was null in method'copySources'");
            }

            this.sourceMap.clear();

            while (var3.hasNext()) {
                String var4 = (String) var3.next();
                Source var5 = (Source) hashMap.get(var4);
                if (var5 != null) {
                    SoundBuffer var6 = null;
                    if (!var5.toStream) {
                        this.loadSound(var5.filenameURL);
                        var6 = (SoundBuffer) this.bufferMap.get(var5.filenameURL.getFilename());
                    }

                    if (var5.toStream || var6 != null) {
                        this.sourceMap.put(
                                var4,
                                new SourceLWJGLOpenAL(
                                        this.listenerPositionAL,
                                        (IntBuffer)
                                                this.ALBufferMap.get(
                                                        var5.filenameURL.getFilename()),
                                        var5,
                                        var6));
                    }
                }
            }
        }
    }

    @Override
    public void setListenerPosition(float f, float g, float h) {
        super.setListenerPosition(f, g, h);
        this.listenerPositionAL.put(0, f);
        this.listenerPositionAL.put(1, g);
        this.listenerPositionAL.put(2, h);
        AL10.alListener(4100, this.listenerPositionAL);
        this.checkALError();
    }

    @Override
    public void setListenerAngle(float f) {
        super.setListenerAngle(f);
        this.listenerOrientation.put(0, this.listener.lookAt.x);
        this.listenerOrientation.put(2, this.listener.lookAt.z);
        AL10.alListener(4111, this.listenerOrientation);
        this.checkALError();
    }

    @Override
    public void setListenerOrientation(float f, float g, float h, float i, float j, float k) {
        super.setListenerOrientation(f, g, h, i, j, k);
        this.listenerOrientation.put(0, f);
        this.listenerOrientation.put(1, g);
        this.listenerOrientation.put(2, h);
        this.listenerOrientation.put(3, i);
        this.listenerOrientation.put(4, j);
        this.listenerOrientation.put(5, k);
        AL10.alListener(4111, this.listenerOrientation);
        this.checkALError();
    }

    @Override
    public void setListenerData(ListenerData listenerData) {
        super.setListenerData(listenerData);
        this.listenerPositionAL.put(0, listenerData.position.x);
        this.listenerPositionAL.put(1, listenerData.position.y);
        this.listenerPositionAL.put(2, listenerData.position.z);
        AL10.alListener(4100, this.listenerPositionAL);
        this.listenerOrientation.put(0, listenerData.lookAt.x);
        this.listenerOrientation.put(1, listenerData.lookAt.y);
        this.listenerOrientation.put(2, listenerData.lookAt.z);
        this.listenerOrientation.put(3, listenerData.up.x);
        this.listenerOrientation.put(4, listenerData.up.y);
        this.listenerOrientation.put(5, listenerData.up.z);
        AL10.alListener(4111, this.listenerOrientation);
        this.checkALError();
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

    public static boolean alPitchSupported() {
        return alPitchSupported(false, false);
    }

    private static synchronized boolean alPitchSupported(boolean bl, boolean bl2) {
        if (bl) {
            alPitchSupported = bl2;
        }

        return alPitchSupported;
    }

    public static String getTitle() {
        return "LWJGL OpenAL";
    }

    public static String getDescription() {
        return "The LWJGL binding of OpenAL.  For more information, see http://www.lwjgl.org";
    }

    @Override
    public String getClassName() {
        return "LibraryLWJGLOpenAL";
    }
}
