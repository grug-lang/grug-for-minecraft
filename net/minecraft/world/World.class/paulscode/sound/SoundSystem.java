package paulscode.sound;

import java.net.URL;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import javax.sound.sampled.AudioFormat;

public class SoundSystem {
    private static final boolean GET = false;
    private static final boolean SET = true;
    private static final boolean XXX = false;
    protected SoundSystemLogger logger;
    protected Library soundLibrary;
    protected List commandQueue;
    private List sourcePlayList;
    protected CommandThread commandThread;
    public Random randomNumberGenerator;
    protected String className = "SoundSystem";
    private static Class currentLibrary = null;
    private static boolean initialized = false;
    private static SoundSystemException lastException = null;

    public SoundSystem() {
        this.logger = SoundSystemConfig.getLogger();
        if (this.logger == null) {
            this.logger = new SoundSystemLogger();
            SoundSystemConfig.setLogger(this.logger);
        }

        this.linkDefaultLibrariesAndCodecs();
        LinkedList var1 = SoundSystemConfig.getLibraries();
        if (var1 != null) {
            for (Class var3 : var1) {
                try {
                    this.init(var3);
                    return;
                } catch (SoundSystemException var6) {
                    this.logger.printExceptionMessage(var6, 1);
                }
            }
        }

        try {
            this.init(Library.class);
        } catch (SoundSystemException var5) {
            this.logger.printExceptionMessage(var5, 1);
        }
    }

    public SoundSystem(Class class_) {
        this.logger = SoundSystemConfig.getLogger();
        if (this.logger == null) {
            this.logger = new SoundSystemLogger();
            SoundSystemConfig.setLogger(this.logger);
        }

        this.linkDefaultLibrariesAndCodecs();
        this.init(class_);
    }

    protected void linkDefaultLibrariesAndCodecs() {}

    protected void init(Class class_) {
        this.message("", 0);
        this.message("Starting up " + this.className + "...", 0);
        this.randomNumberGenerator = new Random();
        this.commandQueue = new LinkedList();
        this.sourcePlayList = new LinkedList();
        this.commandThread = new CommandThread(this);
        this.commandThread.start();
        snooze(200L);
        this.newLibrary(class_);
        this.message("", 0);
    }

    public void cleanup() {
        boolean var1 = false;
        this.message("", 0);
        this.message(this.className + " shutting down...", 0);

        try {
            this.commandThread.kill();
            this.commandThread.interrupt();
        } catch (Exception var6) {
            var1 = true;
        }

        if (!var1) {
            for (int var2 = 0; var2 < 50 && this.commandThread.alive(); var2++) {
                snooze(100L);
            }
        }

        if (var1 || this.commandThread.alive()) {
            this.errorMessage("Command thread did not die!", 0);
            this.message("Ignoring errors... continuing clean-up.", 0);
        }

        initialized(true, false);
        currentLibrary(true, null);

        try {
            if (this.soundLibrary != null) {
                this.soundLibrary.cleanup();
            }
        } catch (Exception var5) {
            this.errorMessage("Problem during Library.cleanup()!", 0);
            this.message("Ignoring errors... continuing clean-up.", 0);
        }

        try {
            if (this.commandQueue != null) {
                this.commandQueue.clear();
            }
        } catch (Exception var4) {
            this.errorMessage("Unable to clear the command queue!", 0);
            this.message("Ignoring errors... continuing clean-up.", 0);
        }

        try {
            if (this.sourcePlayList != null) {
                this.sourcePlayList.clear();
            }
        } catch (Exception var3) {
            this.errorMessage("Unable to clear the source management list!", 0);
            this.message("Ignoring errors... continuing clean-up.", 0);
        }

        this.randomNumberGenerator = null;
        this.soundLibrary = null;
        this.commandQueue = null;
        this.sourcePlayList = null;
        this.commandThread = null;
        this.importantMessage("Author: Paul Lamb, www.paulscode.com", 1);
        this.message("", 0);
    }

    public void interruptCommandThread() {
        if (this.commandThread == null) {
            this.errorMessage("Command Thread null in method 'interruptCommandThread'", 0);
        } else {
            this.commandThread.interrupt();
        }
    }

    public void loadSound(String string) {
        this.CommandQueue(new CommandObject(2, new FilenameURL(string)));
        this.commandThread.interrupt();
    }

    public void loadSound(URL uRL, String string) {
        this.CommandQueue(new CommandObject(2, new FilenameURL(uRL, string)));
        this.commandThread.interrupt();
    }

    public void unloadSound(String string) {
        this.CommandQueue(new CommandObject(4, string));
        this.commandThread.interrupt();
    }

    public void queueSound(String string, String string2) {
        this.CommandQueue(new CommandObject(5, string, new FilenameURL(string2)));
        this.commandThread.interrupt();
    }

    public void queueSound(String string, URL uRL, String string2) {
        this.CommandQueue(new CommandObject(5, string, new FilenameURL(uRL, string2)));
        this.commandThread.interrupt();
    }

    public void dequeueSound(String string, String string2) {
        this.CommandQueue(new CommandObject(6, string, string2));
        this.commandThread.interrupt();
    }

    public void fadeOut(String string, String string2, long l) {
        FilenameURL var5 = null;
        if (string2 != null) {
            var5 = new FilenameURL(string2);
        }

        this.CommandQueue(new CommandObject(7, string, var5, l));
        this.commandThread.interrupt();
    }

    public void fadeOut(String string, URL uRL, String string2, long l) {
        FilenameURL var6 = null;
        if (uRL != null && string2 != null) {
            var6 = new FilenameURL(uRL, string2);
        }

        this.CommandQueue(new CommandObject(7, string, var6, l));
        this.commandThread.interrupt();
    }

    public void fadeOutIn(String string, String string2, long l, long m) {
        this.CommandQueue(new CommandObject(8, string, new FilenameURL(string2), l, m));
        this.commandThread.interrupt();
    }

    public void fadeOutIn(String string, URL uRL, String string2, long l, long m) {
        this.CommandQueue(new CommandObject(8, string, new FilenameURL(uRL, string2), l, m));
        this.commandThread.interrupt();
    }

    public void checkFadeVolumes() {
        this.CommandQueue(new CommandObject(9));
        this.commandThread.interrupt();
    }

    public void backgroundMusic(String string, String string2, boolean bl) {
        this.CommandQueue(
                new CommandObject(
                        12,
                        true,
                        true,
                        bl,
                        string,
                        new FilenameURL(string2),
                        0.0F,
                        0.0F,
                        0.0F,
                        0,
                        0.0F,
                        false));
        this.CommandQueue(new CommandObject(21, string));
        this.commandThread.interrupt();
    }

    public void backgroundMusic(String string, URL uRL, String string2, boolean bl) {
        this.CommandQueue(
                new CommandObject(
                        12,
                        true,
                        true,
                        bl,
                        string,
                        new FilenameURL(uRL, string2),
                        0.0F,
                        0.0F,
                        0.0F,
                        0,
                        0.0F,
                        false));
        this.CommandQueue(new CommandObject(21, string));
        this.commandThread.interrupt();
    }

    public void newSource(
            boolean bl,
            String string,
            String string2,
            boolean bl2,
            float f,
            float g,
            float h,
            int i,
            float j) {
        this.CommandQueue(
                new CommandObject(
                        10, bl, false, bl2, string, new FilenameURL(string2), f, g, h, i, j));
        this.commandThread.interrupt();
    }

    public void newSource(
            boolean bl,
            String string,
            URL uRL,
            String string2,
            boolean bl2,
            float f,
            float g,
            float h,
            int i,
            float j) {
        this.CommandQueue(
                new CommandObject(
                        10, bl, false, bl2, string, new FilenameURL(uRL, string2), f, g, h, i, j));
        this.commandThread.interrupt();
    }

    public void newStreamingSource(
            boolean bl,
            String string,
            String string2,
            boolean bl2,
            float f,
            float g,
            float h,
            int i,
            float j) {
        this.CommandQueue(
                new CommandObject(
                        10, bl, true, bl2, string, new FilenameURL(string2), f, g, h, i, j));
        this.commandThread.interrupt();
    }

    public void newStreamingSource(
            boolean bl,
            String string,
            URL uRL,
            String string2,
            boolean bl2,
            float f,
            float g,
            float h,
            int i,
            float j) {
        this.CommandQueue(
                new CommandObject(
                        10, bl, true, bl2, string, new FilenameURL(uRL, string2), f, g, h, i, j));
        this.commandThread.interrupt();
    }

    public void rawDataStream(
            AudioFormat audioFormat,
            boolean bl,
            String string,
            float f,
            float g,
            float h,
            int i,
            float j) {
        this.CommandQueue(new CommandObject(11, audioFormat, bl, string, f, g, h, i, j));
        this.commandThread.interrupt();
    }

    public String quickPlay(
            boolean bl, String string, boolean bl2, float f, float g, float h, int i, float j) {
        String var9 =
                "Source_"
                        + this.randomNumberGenerator.nextInt()
                        + "_"
                        + this.randomNumberGenerator.nextInt();
        this.CommandQueue(
                new CommandObject(
                        12, bl, false, bl2, var9, new FilenameURL(string), f, g, h, i, j, true));
        this.CommandQueue(new CommandObject(21, var9));
        this.commandThread.interrupt();
        return var9;
    }

    public String quickPlay(
            boolean bl,
            URL uRL,
            String string,
            boolean bl2,
            float f,
            float g,
            float h,
            int i,
            float j) {
        String var10 =
                "Source_"
                        + this.randomNumberGenerator.nextInt()
                        + "_"
                        + this.randomNumberGenerator.nextInt();
        this.CommandQueue(
                new CommandObject(
                        12,
                        bl,
                        false,
                        bl2,
                        var10,
                        new FilenameURL(uRL, string),
                        f,
                        g,
                        h,
                        i,
                        j,
                        true));
        this.CommandQueue(new CommandObject(21, var10));
        this.commandThread.interrupt();
        return var10;
    }

    public String quickStream(
            boolean bl, String string, boolean bl2, float f, float g, float h, int i, float j) {
        String var9 =
                "Source_"
                        + this.randomNumberGenerator.nextInt()
                        + "_"
                        + this.randomNumberGenerator.nextInt();
        this.CommandQueue(
                new CommandObject(
                        12, bl, true, bl2, var9, new FilenameURL(string), f, g, h, i, j, true));
        this.CommandQueue(new CommandObject(21, var9));
        this.commandThread.interrupt();
        return var9;
    }

    public String quickStream(
            boolean bl,
            URL uRL,
            String string,
            boolean bl2,
            float f,
            float g,
            float h,
            int i,
            float j) {
        String var10 =
                "Source_"
                        + this.randomNumberGenerator.nextInt()
                        + "_"
                        + this.randomNumberGenerator.nextInt();
        this.CommandQueue(
                new CommandObject(
                        12,
                        bl,
                        true,
                        bl2,
                        var10,
                        new FilenameURL(uRL, string),
                        f,
                        g,
                        h,
                        i,
                        j,
                        true));
        this.CommandQueue(new CommandObject(21, var10));
        this.commandThread.interrupt();
        return var10;
    }

    public void setPosition(String string, float f, float g, float h) {
        this.CommandQueue(new CommandObject(13, string, f, g, h));
        this.commandThread.interrupt();
    }

    public void setVolume(String string, float f) {
        this.CommandQueue(new CommandObject(14, string, f));
        this.commandThread.interrupt();
    }

    public float getVolume(String string) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            return this.soundLibrary != null ? this.soundLibrary.getVolume(string) : 0.0F;
        }
    }

    public void setPitch(String string, float f) {
        this.CommandQueue(new CommandObject(15, string, f));
        this.commandThread.interrupt();
    }

    public float getPitch(String string) {
        return this.soundLibrary != null ? this.soundLibrary.getPitch(string) : 1.0F;
    }

    public void setPriority(String string, boolean bl) {
        this.CommandQueue(new CommandObject(16, string, bl));
        this.commandThread.interrupt();
    }

    public void setLooping(String string, boolean bl) {
        this.CommandQueue(new CommandObject(17, string, bl));
        this.commandThread.interrupt();
    }

    public void setAttenuation(String string, int i) {
        this.CommandQueue(new CommandObject(18, string, i));
        this.commandThread.interrupt();
    }

    public void setDistOrRoll(String string, float f) {
        this.CommandQueue(new CommandObject(19, string, f));
        this.commandThread.interrupt();
    }

    public void feedRawAudioData(String string, byte[] bs) {
        this.CommandQueue(new CommandObject(22, string, bs));
        this.commandThread.interrupt();
    }

    public void play(String string) {
        this.CommandQueue(new CommandObject(21, string));
        this.commandThread.interrupt();
    }

    public void pause(String string) {
        this.CommandQueue(new CommandObject(23, string));
        this.commandThread.interrupt();
    }

    public void stop(String string) {
        this.CommandQueue(new CommandObject(24, string));
        this.commandThread.interrupt();
    }

    public void rewind(String string) {
        this.CommandQueue(new CommandObject(25, string));
        this.commandThread.interrupt();
    }

    public void flush(String string) {
        this.CommandQueue(new CommandObject(26, string));
        this.commandThread.interrupt();
    }

    public void cull(String string) {
        this.CommandQueue(new CommandObject(27, string));
        this.commandThread.interrupt();
    }

    public void activate(String string) {
        this.CommandQueue(new CommandObject(28, string));
        this.commandThread.interrupt();
    }

    public void setTemporary(String string, boolean bl) {
        this.CommandQueue(new CommandObject(29, string, bl));
        this.commandThread.interrupt();
    }

    public void removeSource(String string) {
        this.CommandQueue(new CommandObject(30, string));
        this.commandThread.interrupt();
    }

    public void moveListener(float f, float g, float h) {
        this.CommandQueue(new CommandObject(31, f, g, h));
        this.commandThread.interrupt();
    }

    public void setListenerPosition(float f, float g, float h) {
        this.CommandQueue(new CommandObject(32, f, g, h));
        this.commandThread.interrupt();
    }

    public void turnListener(float f) {
        this.CommandQueue(new CommandObject(33, f));
        this.commandThread.interrupt();
    }

    public void setListenerAngle(float f) {
        this.CommandQueue(new CommandObject(34, f));
        this.commandThread.interrupt();
    }

    public void setListenerOrientation(float f, float g, float h, float i, float j, float k) {
        this.CommandQueue(new CommandObject(35, f, g, h, i, j, k));
        this.commandThread.interrupt();
    }

    public void setMasterVolume(float f) {
        this.CommandQueue(new CommandObject(36, f));
        this.commandThread.interrupt();
    }

    public float getMasterVolume() {
        return SoundSystemConfig.getMasterGain();
    }

    public ListenerData getListenerData() {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            return this.soundLibrary.getListenerData();
        }
    }

    public boolean switchLibrary(Class class_) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            initialized(true, false);
            HashMap var3 = null;
            ListenerData var4 = null;
            boolean var5 = false;
            MidiChannel var6 = null;
            FilenameURL var7 = null;
            String var8 = "";
            boolean var9 = true;
            if (this.soundLibrary != null) {
                currentLibrary(true, null);
                var3 = this.copySources(this.soundLibrary.getSources());
                var4 = this.soundLibrary.getListenerData();
                var6 = this.soundLibrary.getMidiChannel();
                if (var6 != null) {
                    var5 = true;
                    var9 = var6.getLooping();
                    var8 = var6.getSourcename();
                    var7 = var6.getFilenameURL();
                }

                this.soundLibrary.cleanup();
                this.soundLibrary = null;
            }

            this.message("", 0);
            this.message("Switching to " + SoundSystemConfig.getLibraryTitle(class_), 0);
            this.message("(" + SoundSystemConfig.getLibraryDescription(class_) + ")", 1);

            try {
                this.soundLibrary = (Library) class_.newInstance();
            } catch (InstantiationException var13) {
                this.errorMessage("The specified library did not load properly", 1);
            } catch (IllegalAccessException var14) {
                this.errorMessage("The specified library did not load properly", 1);
            } catch (ExceptionInInitializerError var15) {
                this.errorMessage("The specified library did not load properly", 1);
            } catch (SecurityException var16) {
                this.errorMessage("The specified library did not load properly", 1);
            }

            if (this.errorCheck(
                    this.soundLibrary == null,
                    "Library null after initialization in method 'switchLibrary'",
                    1)) {
                SoundSystemException var10 =
                        new SoundSystemException(
                                this.className
                                        + " did not load properly.  "
                                        + "Library was null after initialization.",
                                4);
                lastException(true, var10);
                initialized(true, true);
                throw var10;
            } else {
                try {
                    this.soundLibrary.init();
                } catch (SoundSystemException var12) {
                    lastException(true, var12);
                    initialized(true, true);
                    throw var12;
                }

                this.soundLibrary.setListenerData(var4);
                if (var5) {
                    if (var6 != null) {
                        var6.cleanup();
                    }

                    var6 = new MidiChannel(var9, var8, var7);
                    this.soundLibrary.setMidiChannel(var6);
                }

                this.soundLibrary.copySources(var3);
                this.message("", 0);
                lastException(true, null);
                initialized(true, true);
                return true;
            }
        }
    }

    public boolean newLibrary(Class class_) {
        initialized(true, false);
        this.CommandQueue(new CommandObject(37, class_));
        this.commandThread.interrupt();

        for (int var2 = 0; !initialized(false, false) && var2 < 100; var2++) {
            snooze(400L);
            this.commandThread.interrupt();
        }

        if (!initialized(false, false)) {
            SoundSystemException var4 =
                    new SoundSystemException(this.className + " did not load after 30 seconds.", 4);
            lastException(true, var4);
            throw var4;
        } else {
            SoundSystemException var3 = lastException(false, null);
            if (var3 != null) {
                throw var3;
            } else {
                return true;
            }
        }
    }

    private void CommandNewLibrary(Class class_) {
        initialized(true, false);
        String var2 = "Initializing ";
        if (this.soundLibrary != null) {
            currentLibrary(true, null);
            var2 = "Switching to ";
            this.soundLibrary.cleanup();
            this.soundLibrary = null;
        }

        this.message(var2 + SoundSystemConfig.getLibraryTitle(class_), 0);
        this.message("(" + SoundSystemConfig.getLibraryDescription(class_) + ")", 1);

        try {
            this.soundLibrary = (Library) class_.newInstance();
        } catch (InstantiationException var6) {
            this.errorMessage("The specified library did not load properly", 1);
        } catch (IllegalAccessException var7) {
            this.errorMessage("The specified library did not load properly", 1);
        } catch (ExceptionInInitializerError var8) {
            this.errorMessage("The specified library did not load properly", 1);
        } catch (SecurityException var9) {
            this.errorMessage("The specified library did not load properly", 1);
        }

        if (this.errorCheck(
                this.soundLibrary == null,
                "Library null after initialization in method 'newLibrary'",
                1)) {
            lastException(
                    true,
                    new SoundSystemException(
                            this.className
                                    + " did not load properly.  "
                                    + "Library was null after initialization.",
                            4));
            this.importantMessage("Switching to silent mode", 1);

            try {
                this.soundLibrary = new Library();
            } catch (SoundSystemException var5) {
                lastException(
                        true,
                        new SoundSystemException(
                                "Silent mode did not load properly.  Library was null after"
                                        + " initialization.",
                                4));
                initialized(true, true);
                return;
            }
        }

        try {
            this.soundLibrary.init();
        } catch (SoundSystemException var4) {
            lastException(true, var4);
            initialized(true, true);
            return;
        }

        lastException(true, null);
        initialized(true, true);
    }

    private void CommandInitialize() {
        try {
            if (this.errorCheck(
                    this.soundLibrary == null,
                    "Library null after initialization in method 'CommandInitialize'",
                    1)) {
                SoundSystemException var1 =
                        new SoundSystemException(
                                this.className
                                        + " did not load properly.  "
                                        + "Library was null after initialization.",
                                4);
                lastException(true, var1);
                throw var1;
            }

            this.soundLibrary.init();
        } catch (SoundSystemException var2) {
            lastException(true, var2);
            initialized(true, true);
        }
    }

    private void CommandLoadSound(FilenameURL filenameURL) {
        if (this.soundLibrary != null) {
            this.soundLibrary.loadSound(filenameURL);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandLoadSound'", 0);
        }
    }

    private void CommandUnloadSound(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.unloadSound(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandLoadSound'", 0);
        }
    }

    private void CommandQueueSound(String string, FilenameURL filenameURL) {
        if (this.soundLibrary != null) {
            this.soundLibrary.queueSound(string, filenameURL);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandQueueSound'", 0);
        }
    }

    private void CommandDequeueSound(String string, String string2) {
        if (this.soundLibrary != null) {
            this.soundLibrary.dequeueSound(string, string2);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandDequeueSound'", 0);
        }
    }

    private void CommandFadeOut(String string, FilenameURL filenameURL, long l) {
        if (this.soundLibrary != null) {
            this.soundLibrary.fadeOut(string, filenameURL, l);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandFadeOut'", 0);
        }
    }

    private void CommandFadeOutIn(String string, FilenameURL filenameURL, long l, long m) {
        if (this.soundLibrary != null) {
            this.soundLibrary.fadeOutIn(string, filenameURL, l, m);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandFadeOutIn'", 0);
        }
    }

    private void CommandCheckFadeVolumes() {
        if (this.soundLibrary != null) {
            this.soundLibrary.checkFadeVolumes();
        } else {
            this.errorMessage(
                    "Variable 'soundLibrary' null in method 'CommandCheckFadeVolumes'", 0);
        }
    }

    private void CommandNewSource(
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
        if (this.soundLibrary != null) {
            if (filenameURL.getFilename().matches(".*[mM][iI][dD][iI]?$")
                    && !SoundSystemConfig.midiCodec()) {
                this.soundLibrary.loadMidi(bl3, string, filenameURL);
            } else {
                this.soundLibrary.newSource(bl, bl2, bl3, string, filenameURL, f, g, h, i, j);
            }
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandNewSource'", 0);
        }
    }

    private void CommandRawDataStream(
            AudioFormat audioFormat,
            boolean bl,
            String string,
            float f,
            float g,
            float h,
            int i,
            float j) {
        if (this.soundLibrary != null) {
            this.soundLibrary.rawDataStream(audioFormat, bl, string, f, g, h, i, j);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandRawDataStream'", 0);
        }
    }

    private void CommandQuickPlay(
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
        if (this.soundLibrary != null) {
            if (filenameURL.getFilename().matches(".*[mM][iI][dD][iI]?$")
                    && !SoundSystemConfig.midiCodec()) {
                this.soundLibrary.loadMidi(bl3, string, filenameURL);
            } else {
                this.soundLibrary.quickPlay(bl, bl2, bl3, string, filenameURL, f, g, h, i, j, bl4);
            }
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandQuickPlay'", 0);
        }
    }

    private void CommandSetPosition(String string, float f, float g, float h) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setPosition(string, f, g, h);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandMoveSource'", 0);
        }
    }

    private void CommandSetVolume(String string, float f) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setVolume(string, f);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandSetVolume'", 0);
        }
    }

    private void CommandSetPitch(String string, float f) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setPitch(string, f);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandSetPitch'", 0);
        }
    }

    private void CommandSetPriority(String string, boolean bl) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setPriority(string, bl);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandSetPriority'", 0);
        }
    }

    private void CommandSetLooping(String string, boolean bl) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setLooping(string, bl);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandSetLooping'", 0);
        }
    }

    private void CommandSetAttenuation(String string, int i) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setAttenuation(string, i);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandSetAttenuation'", 0);
        }
    }

    private void CommandSetDistOrRoll(String string, float f) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setDistOrRoll(string, f);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandSetDistOrRoll'", 0);
        }
    }

    private void CommandPlay(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.play(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandPlay'", 0);
        }
    }

    private void CommandFeedRawAudioData(String string, byte[] bs) {
        if (this.soundLibrary != null) {
            this.soundLibrary.feedRawAudioData(string, bs);
        } else {
            this.errorMessage(
                    "Variable 'soundLibrary' null in method 'CommandFeedRawAudioData'", 0);
        }
    }

    private void CommandPause(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.pause(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandPause'", 0);
        }
    }

    private void CommandStop(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.stop(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandStop'", 0);
        }
    }

    private void CommandRewind(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.rewind(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandRewind'", 0);
        }
    }

    private void CommandFlush(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.flush(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandFlush'", 0);
        }
    }

    private void CommandSetTemporary(String string, boolean bl) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setTemporary(string, bl);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandSetActive'", 0);
        }
    }

    private void CommandRemoveSource(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.removeSource(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandRemoveSource'", 0);
        }
    }

    private void CommandMoveListener(float f, float g, float h) {
        if (this.soundLibrary != null) {
            this.soundLibrary.moveListener(f, g, h);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandMoveListener'", 0);
        }
    }

    private void CommandSetListenerPosition(float f, float g, float h) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setListenerPosition(f, g, h);
        } else {
            this.errorMessage(
                    "Variable 'soundLibrary' null in method 'CommandSetListenerPosition'", 0);
        }
    }

    private void CommandTurnListener(float f) {
        if (this.soundLibrary != null) {
            this.soundLibrary.turnListener(f);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandTurnListener'", 0);
        }
    }

    private void CommandSetListenerAngle(float f) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setListenerAngle(f);
        } else {
            this.errorMessage(
                    "Variable 'soundLibrary' null in method 'CommandSetListenerAngle'", 0);
        }
    }

    private void CommandSetListenerOrientation(
            float f, float g, float h, float i, float j, float k) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setListenerOrientation(f, g, h, i, j, k);
        } else {
            this.errorMessage(
                    "Variable 'soundLibrary' null in method 'CommandSetListenerOrientation'", 0);
        }
    }

    private void CommandCull(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.cull(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandCull'", 0);
        }
    }

    private void CommandActivate(String string) {
        if (this.soundLibrary != null) {
            this.soundLibrary.activate(string);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandActivate'", 0);
        }
    }

    private void CommandSetMasterVolume(float f) {
        if (this.soundLibrary != null) {
            this.soundLibrary.setMasterVolume(f);
        } else {
            this.errorMessage("Variable 'soundLibrary' null in method 'CommandSetMasterVolume'", 0);
        }
    }

    protected void ManageSources() {}

    public boolean CommandQueue(CommandObject commandObject) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            if (commandObject != null) {
                if (this.commandQueue == null) {
                    return false;
                } else {
                    this.commandQueue.add(commandObject);
                    return true;
                }
            } else {
                boolean var3 = false;

                while (this.commandQueue != null && this.commandQueue.size() > 0) {
                    CommandObject var4 = (CommandObject) this.commandQueue.remove(0);
                    if (var4 != null) {
                        switch (var4.Command) {
                            case 1:
                                this.CommandInitialize();
                                break;
                            case 2:
                                this.CommandLoadSound((FilenameURL) var4.objectArgs[0]);
                            case 3:
                            case 20:
                            default:
                                break;
                            case 4:
                                this.CommandUnloadSound(var4.stringArgs[0]);
                                break;
                            case 5:
                                this.CommandQueueSound(
                                        var4.stringArgs[0], (FilenameURL) var4.objectArgs[0]);
                                break;
                            case 6:
                                this.CommandDequeueSound(var4.stringArgs[0], var4.stringArgs[1]);
                                break;
                            case 7:
                                this.CommandFadeOut(
                                        var4.stringArgs[0],
                                        (FilenameURL) var4.objectArgs[0],
                                        var4.longArgs[0]);
                                break;
                            case 8:
                                this.CommandFadeOutIn(
                                        var4.stringArgs[0],
                                        (FilenameURL) var4.objectArgs[0],
                                        var4.longArgs[0],
                                        var4.longArgs[1]);
                                break;
                            case 9:
                                this.CommandCheckFadeVolumes();
                                break;
                            case 10:
                                this.CommandNewSource(
                                        var4.boolArgs[0],
                                        var4.boolArgs[1],
                                        var4.boolArgs[2],
                                        var4.stringArgs[0],
                                        (FilenameURL) var4.objectArgs[0],
                                        var4.floatArgs[0],
                                        var4.floatArgs[1],
                                        var4.floatArgs[2],
                                        var4.intArgs[0],
                                        var4.floatArgs[3]);
                                break;
                            case 11:
                                this.CommandRawDataStream(
                                        (AudioFormat) var4.objectArgs[0],
                                        var4.boolArgs[0],
                                        var4.stringArgs[0],
                                        var4.floatArgs[0],
                                        var4.floatArgs[1],
                                        var4.floatArgs[2],
                                        var4.intArgs[0],
                                        var4.floatArgs[3]);
                                break;
                            case 12:
                                this.CommandQuickPlay(
                                        var4.boolArgs[0],
                                        var4.boolArgs[1],
                                        var4.boolArgs[2],
                                        var4.stringArgs[0],
                                        (FilenameURL) var4.objectArgs[0],
                                        var4.floatArgs[0],
                                        var4.floatArgs[1],
                                        var4.floatArgs[2],
                                        var4.intArgs[0],
                                        var4.floatArgs[3],
                                        var4.boolArgs[3]);
                                break;
                            case 13:
                                this.CommandSetPosition(
                                        var4.stringArgs[0],
                                        var4.floatArgs[0],
                                        var4.floatArgs[1],
                                        var4.floatArgs[2]);
                                break;
                            case 14:
                                this.CommandSetVolume(var4.stringArgs[0], var4.floatArgs[0]);
                                break;
                            case 15:
                                this.CommandSetPitch(var4.stringArgs[0], var4.floatArgs[0]);
                                break;
                            case 16:
                                this.CommandSetPriority(var4.stringArgs[0], var4.boolArgs[0]);
                                break;
                            case 17:
                                this.CommandSetLooping(var4.stringArgs[0], var4.boolArgs[0]);
                                break;
                            case 18:
                                this.CommandSetAttenuation(var4.stringArgs[0], var4.intArgs[0]);
                                break;
                            case 19:
                                this.CommandSetDistOrRoll(var4.stringArgs[0], var4.floatArgs[0]);
                                break;
                            case 21:
                                this.sourcePlayList.add(var4);
                                break;
                            case 22:
                                this.sourcePlayList.add(var4);
                                break;
                            case 23:
                                this.CommandPause(var4.stringArgs[0]);
                                break;
                            case 24:
                                this.CommandStop(var4.stringArgs[0]);
                                break;
                            case 25:
                                this.CommandRewind(var4.stringArgs[0]);
                                break;
                            case 26:
                                this.CommandFlush(var4.stringArgs[0]);
                                break;
                            case 27:
                                this.CommandCull(var4.stringArgs[0]);
                                break;
                            case 28:
                                var3 = true;
                                this.CommandActivate(var4.stringArgs[0]);
                                break;
                            case 29:
                                this.CommandSetTemporary(var4.stringArgs[0], var4.boolArgs[0]);
                                break;
                            case 30:
                                this.CommandRemoveSource(var4.stringArgs[0]);
                                break;
                            case 31:
                                this.CommandMoveListener(
                                        var4.floatArgs[0], var4.floatArgs[1], var4.floatArgs[2]);
                                break;
                            case 32:
                                this.CommandSetListenerPosition(
                                        var4.floatArgs[0], var4.floatArgs[1], var4.floatArgs[2]);
                                break;
                            case 33:
                                this.CommandTurnListener(var4.floatArgs[0]);
                                break;
                            case 34:
                                this.CommandSetListenerAngle(var4.floatArgs[0]);
                                break;
                            case 35:
                                this.CommandSetListenerOrientation(
                                        var4.floatArgs[0],
                                        var4.floatArgs[1],
                                        var4.floatArgs[2],
                                        var4.floatArgs[3],
                                        var4.floatArgs[4],
                                        var4.floatArgs[5]);
                                break;
                            case 36:
                                this.CommandSetMasterVolume(var4.floatArgs[0]);
                                break;
                            case 37:
                                this.CommandNewLibrary(var4.classArgs[0]);
                        }
                    }
                }

                if (var3) {
                    this.soundLibrary.replaySources();
                }

                while (this.sourcePlayList != null && this.sourcePlayList.size() > 0) {
                    CommandObject var7 = (CommandObject) this.sourcePlayList.remove(0);
                    if (var7 != null) {
                        switch (var7.Command) {
                            case 21:
                                this.CommandPlay(var7.stringArgs[0]);
                                break;
                            case 22:
                                this.CommandFeedRawAudioData(var7.stringArgs[0], var7.buffer);
                        }
                    }
                }

                return this.commandQueue != null && this.commandQueue.size() > 0;
            }
        }
    }

    public void removeTemporarySources() {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            if (this.soundLibrary != null) {
                this.soundLibrary.removeTemporarySources();
            }
        }
    }

    public boolean playing(String string) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            if (this.soundLibrary == null) {
                return false;
            } else {
                Source var3 = (Source) this.soundLibrary.getSources().get(string);
                return var3 == null ? false : var3.playing();
            }
        }
    }

    public boolean playing() {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            if (this.soundLibrary == null) {
                return false;
            } else {
                HashMap var2 = this.soundLibrary.getSources();
                if (var2 == null) {
                    return false;
                } else {
                    for (String var5 : var2.keySet()) {
                        Source var6 = (Source) var2.get(var5);
                        if (var6 != null && var6.playing()) {
                            return true;
                        }
                    }

                    return false;
                }
            }
        }
    }

    private HashMap copySources(HashMap hashMap) {
        Set var2 = hashMap.keySet();
        Iterator var3 = var2.iterator();
        HashMap var6 = new HashMap();

        while (var3.hasNext()) {
            String var4 = (String) var3.next();
            Source var5 = (Source) hashMap.get(var4);
            if (var5 != null) {
                var6.put(var4, new Source(var5, null));
            }
        }

        return var6;
    }

    public static boolean libraryCompatible(Class class_) {
        SoundSystemLogger var1 = SoundSystemConfig.getLogger();
        if (var1 == null) {
            var1 = new SoundSystemLogger();
            SoundSystemConfig.setLogger(var1);
        }

        var1.message("", 0);
        var1.message(
                "Checking if " + SoundSystemConfig.getLibraryTitle(class_) + " is compatible...",
                0);
        boolean var2 = SoundSystemConfig.libraryCompatible(class_);
        if (var2) {
            var1.message("...yes", 1);
        } else {
            var1.message("...no", 1);
        }

        return var2;
    }

    public static Class currentLibrary() {
        return currentLibrary(false, null);
    }

    public static boolean initialized() {
        return initialized(false, false);
    }

    public static SoundSystemException getLastException() {
        return lastException(false, null);
    }

    public static void setException(SoundSystemException soundSystemException) {
        lastException(true, soundSystemException);
    }

    private static boolean initialized(boolean bl, boolean bl2) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            if (bl) {
                initialized = bl2;
            }

            return initialized;
        }
    }

    private static Class currentLibrary(boolean bl, Class class_) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            if (bl) {
                currentLibrary = class_;
            }

            return currentLibrary;
        }
    }

    private static SoundSystemException lastException(
            boolean bl, SoundSystemException soundSystemException) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            if (bl) {
                lastException = soundSystemException;
            }

            return lastException;
        }
    }

    protected static void snooze(long l) {
        try {
            Thread.sleep(l);
        } catch (InterruptedException var3) {
        }
    }

    protected void message(String string, int i) {
        this.logger.message(string, i);
    }

    protected void importantMessage(String string, int i) {
        this.logger.importantMessage(string, i);
    }

    protected boolean errorCheck(boolean bl, String string, int i) {
        return this.logger.errorCheck(bl, this.className, string, i);
    }

    protected void errorMessage(String string, int i) {
        this.logger.errorMessage(this.className, string, i);
    }
}
