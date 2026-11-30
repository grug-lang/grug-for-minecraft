package paulscode.sound;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

import javax.sound.sampled.AudioFormat;

public class Library {
    private SoundSystemLogger logger;
    protected ListenerData listener;
    protected HashMap bufferMap = null;
    protected HashMap sourceMap;
    private MidiChannel midiChannel;
    protected List streamingChannels;
    protected List normalChannels;
    private String[] streamingChannelSourceNames;
    private String[] normalChannelSourceNames;
    private int nextStreamingChannel = 0;
    private int nextNormalChannel = 0;
    protected StreamThread streamThread;

    public Library() {
        this.logger = SoundSystemConfig.getLogger();
        this.bufferMap = new HashMap();
        this.sourceMap = new HashMap();
        this.listener =
                new ListenerData(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 0.0F, 1.0F, 0.0F, 0.0F);
        this.streamingChannels = new LinkedList();
        this.normalChannels = new LinkedList();
        this.streamingChannelSourceNames =
                new String[SoundSystemConfig.getNumberStreamingChannels()];
        this.normalChannelSourceNames = new String[SoundSystemConfig.getNumberNormalChannels()];
        this.streamThread = new StreamThread();
        this.streamThread.start();
    }

    public void cleanup() {
        this.streamThread.kill();
        this.streamThread.interrupt();

        for (int var1 = 0; var1 < 50 && this.streamThread.alive(); var1++) {
            try {
                Thread.sleep(100L);
            } catch (Exception var6) {
            }
        }

        if (this.streamThread.alive()) {
            this.errorMessage("Stream thread did not die!");
            this.message("Ignoring errors... continuing clean-up.");
        }

        if (this.midiChannel != null) {
            this.midiChannel.cleanup();
            this.midiChannel = null;
        }

        Channel var7 = null;
        if (this.streamingChannels != null) {
            while (!this.streamingChannels.isEmpty()) {
                var7 = (Channel) this.streamingChannels.remove(0);
                var7.close();
                var7.cleanup();
                var7 = null;
            }

            this.streamingChannels.clear();
            this.streamingChannels = null;
        }

        if (this.normalChannels != null) {
            while (!this.normalChannels.isEmpty()) {
                var7 = (Channel) this.normalChannels.remove(0);
                var7.close();
                var7.cleanup();
                var7 = null;
            }

            this.normalChannels.clear();
            this.normalChannels = null;
        }

        for (String var4 : this.sourceMap.keySet()) {
            Source var5 = (Source) this.sourceMap.get(var4);
            if (var5 != null) {
                var5.cleanup();
            }
        }

        this.sourceMap.clear();
        this.sourceMap = null;
        this.listener = null;
        this.streamThread = null;
    }

    public void init() {
        Object var1 = null;

        for (int var2 = 0; var2 < SoundSystemConfig.getNumberStreamingChannels(); var2++) {
            var1 = this.createChannel(1);
            if (var1 == null) {
                break;
            }

            this.streamingChannels.add(var1);
        }

        for (int var5 = 0; var5 < SoundSystemConfig.getNumberNormalChannels(); var5++) {
            var1 = this.createChannel(0);
            if (var1 == null) {
                break;
            }

            this.normalChannels.add(var1);
        }
    }

    public static boolean libraryCompatible() {
        return true;
    }

    protected Channel createChannel(int i) {
        return null;
    }

    public boolean loadSound(FilenameURL filenameURL) {
        return true;
    }

    public void unloadSound(String string) {
        this.bufferMap.remove(string);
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
        this.sourceMap.put(string, new Source(audioFormat, bl, string, f, g, h, i, j));
    }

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
        this.sourceMap.put(
                string, new Source(bl, bl2, bl3, string, filenameURL, null, f, g, h, i, j, false));
    }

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
        this.sourceMap.put(
                string, new Source(bl, bl2, bl3, string, filenameURL, null, f, g, h, i, j, bl4));
    }

    public void setTemporary(String string, boolean bl) {
        Source var3 = (Source) this.sourceMap.get(string);
        if (var3 != null) {
            var3.setTemporary(bl);
        }
    }

    public void setPosition(String string, float f, float g, float h) {
        Source var5 = (Source) this.sourceMap.get(string);
        if (var5 != null) {
            var5.setPosition(f, g, h);
        }
    }

    public void setPriority(String string, boolean bl) {
        Source var3 = (Source) this.sourceMap.get(string);
        if (var3 != null) {
            var3.setPriority(bl);
        }
    }

    public void setLooping(String string, boolean bl) {
        Source var3 = (Source) this.sourceMap.get(string);
        if (var3 != null) {
            var3.setLooping(bl);
        }
    }

    public void setAttenuation(String string, int i) {
        Source var3 = (Source) this.sourceMap.get(string);
        if (var3 != null) {
            var3.setAttenuation(i);
        }
    }

    public void setDistOrRoll(String string, float f) {
        Source var3 = (Source) this.sourceMap.get(string);
        if (var3 != null) {
            var3.setDistOrRoll(f);
        }
    }

    public int feedRawAudioData(String string, byte[] bs) {
        if (string == null || string.equals("")) {
            this.errorMessage("Sourcename not specified in method 'feedRawAudioData'");
            return -1;
        } else if (this.midiSourcename(string)) {
            this.errorMessage("Raw audio data can not be fed to the MIDI channel.");
            return -1;
        } else {
            Source var3 = (Source) this.sourceMap.get(string);
            if (var3 == null) {
                this.errorMessage(
                        "Source '" + string + "' not found in " + "method 'feedRawAudioData'");
            }

            return this.feedRawAudioData(var3, bs);
        }
    }

    public int feedRawAudioData(Source source, byte[] bs) {
        if (source == null) {
            this.errorMessage("Source parameter null in method 'feedRawAudioData'");
            return -1;
        } else if (!source.toStream) {
            this.errorMessage(
                    "Only a streaming source may be specified in method 'feedRawAudioData'");
            return -1;
        } else if (!source.rawDataStream) {
            this.errorMessage(
                    "Streaming source already associated with a file or URL in"
                            + " method'feedRawAudioData'");
            return -1;
        } else if (source.playing() && source.channel != null) {
            return source.feedRawAudioData(source.channel, bs);
        } else {
            Channel var3;
            if (source.channel != null && source.channel.attachedSource == source) {
                var3 = source.channel;
            } else {
                var3 = this.getNextChannel(source);
            }

            int var4 = source.feedRawAudioData(var3, bs);
            var3.attachedSource = source;
            this.streamThread.watch(source);
            this.streamThread.interrupt();
            return var4;
        }
    }

    public void play(String string) {
        if (string != null && !string.equals("")) {
            if (this.midiSourcename(string)) {
                this.midiChannel.play();
            } else {
                Source var2 = (Source) this.sourceMap.get(string);
                if (var2 == null) {
                    this.errorMessage("Source '" + string + "' not found in " + "method 'play'");
                }

                this.play(var2);
            }
        } else {
            this.errorMessage("Sourcename not specified in method 'play'");
        }
    }

    public void play(Source source) {
        if (source != null) {
            if (!source.rawDataStream) {
                if (source.active()) {
                    if (!source.playing()) {
                        Channel var2 = this.getNextChannel(source);
                        if (source != null && var2 != null) {
                            if (source.channel != null && source.channel.attachedSource != source) {
                                source.channel = null;
                            }

                            var2.attachedSource = source;
                            source.play(var2);
                            if (source.toStream) {
                                this.streamThread.watch(source);
                                this.streamThread.interrupt();
                            }
                        }
                    }
                }
            }
        }
    }

    public void stop(String string) {
        if (string != null && !string.equals("")) {
            if (this.midiSourcename(string)) {
                this.midiChannel.stop();
            } else {
                Source var2 = (Source) this.sourceMap.get(string);
                if (var2 != null) {
                    var2.stop();
                }
            }
        } else {
            this.errorMessage("Sourcename not specified in method 'stop'");
        }
    }

    public void pause(String string) {
        if (string != null && !string.equals("")) {
            if (this.midiSourcename(string)) {
                this.midiChannel.pause();
            } else {
                Source var2 = (Source) this.sourceMap.get(string);
                if (var2 != null) {
                    var2.pause();
                }
            }
        } else {
            this.errorMessage("Sourcename not specified in method 'stop'");
        }
    }

    public void rewind(String string) {
        if (this.midiSourcename(string)) {
            this.midiChannel.rewind();
        } else {
            Source var2 = (Source) this.sourceMap.get(string);
            if (var2 != null) {
                var2.rewind();
            }
        }
    }

    public void flush(String string) {
        if (this.midiSourcename(string)) {
            this.errorMessage("You can not flush the MIDI channel");
        } else {
            Source var2 = (Source) this.sourceMap.get(string);
            if (var2 != null) {
                var2.flush();
            }
        }
    }

    public void cull(String string) {
        Source var2 = (Source) this.sourceMap.get(string);
        if (var2 != null) {
            var2.cull();
        }
    }

    public void activate(String string) {
        Source var2 = (Source) this.sourceMap.get(string);
        if (var2 != null) {
            var2.activate();
            if (var2.toPlay) {
                this.play(var2);
            }
        }
    }

    public void setMasterVolume(float f) {
        SoundSystemConfig.setMasterGain(f);
        if (this.midiChannel != null) {
            this.midiChannel.resetGain();
        }
    }

    public void setVolume(String string, float f) {
        if (this.midiSourcename(string)) {
            this.midiChannel.setVolume(f);
        } else {
            Source var3 = (Source) this.sourceMap.get(string);
            if (var3 != null) {
                float var4 = f;
                if (f < 0.0F) {
                    var4 = 0.0F;
                } else if (f > 1.0F) {
                    var4 = 1.0F;
                }

                var3.sourceVolume = var4;
                var3.positionChanged();
            }
        }
    }

    public float getVolume(String string) {
        if (this.midiSourcename(string)) {
            return this.midiChannel.getVolume();
        } else {
            Source var2 = (Source) this.sourceMap.get(string);
            return var2 != null ? var2.sourceVolume : 0.0F;
        }
    }

    public void setPitch(String string, float f) {
        if (!this.midiSourcename(string)) {
            Source var3 = (Source) this.sourceMap.get(string);
            if (var3 != null) {
                float var4 = f;
                if (f < 0.5F) {
                    var4 = 0.5F;
                } else if (f > 2.0F) {
                    var4 = 2.0F;
                }

                var3.setPitch(var4);
                var3.positionChanged();
            }
        }
    }

    public float getPitch(String string) {
        if (!this.midiSourcename(string)) {
            Source var2 = (Source) this.sourceMap.get(string);
            if (var2 != null) {
                return var2.getPitch();
            }
        }

        return 1.0F;
    }

    public void moveListener(float f, float g, float h) {
        this.setListenerPosition(
                this.listener.position.x + f,
                this.listener.position.y + g,
                this.listener.position.z + h);
    }

    public void setListenerPosition(float f, float g, float h) {
        this.listener.setPosition(f, g, h);

        for (String var6 : this.sourceMap.keySet()) {
            Source var7 = (Source) this.sourceMap.get(var6);
            if (var7 != null) {
                var7.positionChanged();
            }
        }
    }

    public void turnListener(float f) {
        this.setListenerAngle(this.listener.angle + f);
    }

    public void setListenerAngle(float f) {
        this.listener.setAngle(f);

        for (String var4 : this.sourceMap.keySet()) {
            Source var5 = (Source) this.sourceMap.get(var4);
            if (var5 != null) {
                var5.positionChanged();
            }
        }
    }

    public void setListenerOrientation(float f, float g, float h, float i, float j, float k) {
        this.listener.setOrientation(f, g, h, i, j, k);

        for (String var9 : this.sourceMap.keySet()) {
            Source var10 = (Source) this.sourceMap.get(var9);
            if (var10 != null) {
                var10.positionChanged();
            }
        }
    }

    public void setListenerData(ListenerData listenerData) {
        this.listener.setData(listenerData);
    }

    public void copySources(HashMap hashMap) {
        if (hashMap != null) {
            Set var2 = hashMap.keySet();
            Iterator var3 = var2.iterator();
            this.sourceMap.clear();

            while (var3.hasNext()) {
                String var4 = (String) var3.next();
                Source var5 = (Source) hashMap.get(var4);
                if (var5 != null) {
                    this.loadSound(var5.filenameURL);
                    this.sourceMap.put(var4, new Source(var5, null));
                }
            }
        }
    }

    public void removeSource(String string) {
        Source var2 = (Source) this.sourceMap.get(string);
        if (var2 != null) {
            var2.cleanup();
        }

        this.sourceMap.remove(string);
    }

    public void removeTemporarySources() {
        Set var1 = this.sourceMap.keySet();
        Iterator var2 = var1.iterator();

        while (var2.hasNext()) {
            String var3 = (String) var2.next();
            Source var4 = (Source) this.sourceMap.get(var3);
            if (var4 != null && var4.temporary && !var4.playing()) {
                var4.cleanup();
                var2.remove();
            }
        }
    }

    private Channel getNextChannel(Source source) {
        if (source == null) {
            return null;
        } else {
            String var2 = source.sourcename;
            if (var2 == null) {
                return null;
            } else {
                int var5;
                List var6;
                String[] var7;
                if (source.toStream) {
                    var5 = this.nextStreamingChannel;
                    var6 = this.streamingChannels;
                    var7 = this.streamingChannelSourceNames;
                } else {
                    var5 = this.nextNormalChannel;
                    var6 = this.normalChannels;
                    var7 = this.normalChannelSourceNames;
                }

                int var4 = var6.size();

                for (int var3 = 0; var3 < var4; var3++) {
                    if (var2.equals(var7[var3])) {
                        return (Channel) var6.get(var3);
                    }
                }

                int var9 = var5;

                for (int var11 = 0; var11 < var4; var11++) {
                    String var13 = var7[var9];
                    Source var15;
                    if (var13 == null) {
                        var15 = null;
                    } else {
                        var15 = (Source) this.sourceMap.get(var13);
                    }

                    if (var15 == null || !var15.playing()) {
                        if (source.toStream) {
                            this.nextStreamingChannel = var9 + 1;
                            if (this.nextStreamingChannel >= var4) {
                                this.nextStreamingChannel = 0;
                            }
                        } else {
                            this.nextNormalChannel = var9 + 1;
                            if (this.nextNormalChannel >= var4) {
                                this.nextNormalChannel = 0;
                            }
                        }

                        var7[var9] = var2;
                        return (Channel) var6.get(var9);
                    }

                    if (++var9 >= var4) {
                        var9 = 0;
                    }
                }

                var9 = var5;

                for (int var12 = 0; var12 < var4; var12++) {
                    String var8 = var7[var9];
                    Source var10;
                    if (var8 == null) {
                        var10 = null;
                    } else {
                        var10 = (Source) this.sourceMap.get(var8);
                    }

                    if (var10 == null || !var10.playing() || !var10.priority) {
                        if (source.toStream) {
                            this.nextStreamingChannel = var9 + 1;
                            if (this.nextStreamingChannel >= var4) {
                                this.nextStreamingChannel = 0;
                            }
                        } else {
                            this.nextNormalChannel = var9 + 1;
                            if (this.nextNormalChannel >= var4) {
                                this.nextNormalChannel = 0;
                            }
                        }

                        var7[var9] = var2;
                        return (Channel) var6.get(var9);
                    }

                    if (++var9 >= var4) {
                        var9 = 0;
                    }
                }

                return null;
            }
        }
    }

    public void replaySources() {
        for (String var3 : this.sourceMap.keySet()) {
            Source var4 = (Source) this.sourceMap.get(var3);
            if (var4 != null && var4.toPlay && !var4.playing()) {
                this.play(var3);
                var4.toPlay = false;
            }
        }
    }

    public void queueSound(String string, FilenameURL filenameURL) {
        if (this.midiSourcename(string)) {
            this.midiChannel.queueSound(filenameURL);
        } else {
            Source var3 = (Source) this.sourceMap.get(string);
            if (var3 != null) {
                var3.queueSound(filenameURL);
            }
        }
    }

    public void dequeueSound(String string, String string2) {
        if (this.midiSourcename(string)) {
            this.midiChannel.dequeueSound(string2);
        } else {
            Source var3 = (Source) this.sourceMap.get(string);
            if (var3 != null) {
                var3.dequeueSound(string2);
            }
        }
    }

    public void fadeOut(String string, FilenameURL filenameURL, long l) {
        if (this.midiSourcename(string)) {
            this.midiChannel.fadeOut(filenameURL, l);
        } else {
            Source var5 = (Source) this.sourceMap.get(string);
            if (var5 != null) {
                var5.fadeOut(filenameURL, l);
            }
        }
    }

    public void fadeOutIn(String string, FilenameURL filenameURL, long l, long m) {
        if (this.midiSourcename(string)) {
            this.midiChannel.fadeOutIn(filenameURL, l, m);
        } else {
            Source var7 = (Source) this.sourceMap.get(string);
            if (var7 != null) {
                var7.fadeOutIn(filenameURL, l, m);
            }
        }
    }

    public void checkFadeVolumes() {
        if (this.midiChannel != null) {
            this.midiChannel.resetGain();
        }

        for (int var3 = 0; var3 < this.streamingChannels.size(); var3++) {
            Channel var1 = (Channel) this.streamingChannels.get(var3);
            if (var1 != null) {
                Source var2 = var1.attachedSource;
                if (var2 != null) {
                    var2.checkFadeOut();
                }
            }
        }

        Object var4 = null;
        Object var5 = null;
    }

    public void loadMidi(boolean bl, String string, FilenameURL filenameURL) {
        if (filenameURL == null) {
            this.errorMessage("Filename/URL not specified in method 'loadMidi'.");
        } else if (!filenameURL.getFilename().matches(".*[mM][iI][dD][iI]?$")) {
            this.errorMessage(
                    "Filename/identifier doesn't end in '.mid' or'.midi' in method loadMidi.");
        } else {
            if (this.midiChannel == null) {
                this.midiChannel = new MidiChannel(bl, string, filenameURL);
            } else {
                this.midiChannel.switchSource(bl, string, filenameURL);
            }
        }
    }

    public void unloadMidi() {
        if (this.midiChannel != null) {
            this.midiChannel.cleanup();
        }

        this.midiChannel = null;
    }

    public boolean midiSourcename(String string) {
        if (this.midiChannel == null || string == null) {
            return false;
        } else {
            return this.midiChannel.getSourcename() == null || string.equals("")
                    ? false
                    : string.equals(this.midiChannel.getSourcename());
        }
    }

    public Source getSource(String string) {
        return (Source) this.sourceMap.get(string);
    }

    public MidiChannel getMidiChannel() {
        return this.midiChannel;
    }

    public void setMidiChannel(MidiChannel midiChannel) {
        if (this.midiChannel != null && this.midiChannel != midiChannel) {
            this.midiChannel.cleanup();
        }

        this.midiChannel = midiChannel;
    }

    public void listenerMoved() {
        for (String var3 : this.sourceMap.keySet()) {
            Source var4 = (Source) this.sourceMap.get(var3);
            if (var4 != null) {
                var4.listenerMoved();
            }
        }
    }

    public HashMap getSources() {
        return this.sourceMap;
    }

    public ListenerData getListenerData() {
        return this.listener;
    }

    public static String getTitle() {
        return "No Sound";
    }

    public static String getDescription() {
        return "Silent Mode";
    }

    public String getClassName() {
        return "Library";
    }

    protected void message(String string) {
        this.logger.message(string, 0);
    }

    protected void importantMessage(String string) {
        this.logger.importantMessage(string, 0);
    }

    protected boolean errorCheck(boolean bl, String string) {
        return this.logger.errorCheck(bl, this.getClassName(), string, 0);
    }

    protected void errorMessage(String string) {
        this.logger.errorMessage(this.getClassName(), string, 0);
    }

    protected void printStackTrace(Exception exception) {
        this.logger.printStackTrace(exception, 1);
    }
}
