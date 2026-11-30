package paulscode.sound;

import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;

public class StreamThread extends SimpleThread {
    private SoundSystemLogger logger;
    private List streamingSources;
    private final Object listLock = new Object();

    public StreamThread() {
        this.logger = SoundSystemConfig.getLogger();
        this.streamingSources = new LinkedList();
    }

    @Override
    protected void cleanup() {
        this.kill();
        super.cleanup();
    }

    @Override
    public void run() {
        try {
            this.snooze(3600000L);

            while (!this.dying()) {
                while (!this.dying() && !this.streamingSources.isEmpty()) {
                    synchronized (this.listLock) {
                        ListIterator var1 = this.streamingSources.listIterator();

                        while (!this.dying() && var1.hasNext()) {
                            Source var2 = (Source) var1.next();
                            if (var2 == null) {
                                var1.remove();
                            } else if (var2.stopped()) {
                                if (!var2.rawDataStream) {
                                    var1.remove();
                                }
                            } else if (!var2.active()) {
                                if (var2.toLoop || var2.rawDataStream) {
                                    var2.toPlay = true;
                                }

                                var1.remove();
                            } else if (!var2.paused()) {
                                var2.checkFadeOut();
                                if (!var2.stream()
                                        && !var2.rawDataStream
                                        && (var2.channel == null
                                                || !var2.channel.processBuffer())) {
                                    if (var2.toLoop) {
                                        if (!var2.playing()) {
                                            if (var2.checkFadeOut()) {
                                                var2.preLoad = true;
                                            } else {
                                                var2.incrementSoundSequence();
                                                var2.preLoad = true;
                                            }
                                        }
                                    } else if (!var2.playing() && !var2.checkFadeOut()) {
                                        if (var2.incrementSoundSequence()) {
                                            var2.preLoad = true;
                                        } else {
                                            var1.remove();
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!this.dying() && !this.streamingSources.isEmpty()) {
                        this.snooze(20L);
                    }
                }

                if (!this.dying() && this.streamingSources.isEmpty()) {
                    this.snooze(3600000L);
                }
            }
        } finally {
            this.cleanup();
        }
    }

    public void watch(Source source) {
        if (source != null) {
            if (!this.streamingSources.contains(source)) {
                synchronized (this.listLock) {
                    ListIterator var2 = this.streamingSources.listIterator();

                    while (var2.hasNext()) {
                        Source var3 = (Source) var2.next();
                        if (var3 == null) {
                            var2.remove();
                        } else if (source.channel == var3.channel) {
                            var3.stop();
                            var2.remove();
                        }
                    }

                    this.streamingSources.add(source);
                }
            }
        }
    }

    private void message(String string) {
        this.logger.message(string, 0);
    }

    private void importantMessage(String string) {
        this.logger.importantMessage(string, 0);
    }

    private boolean errorCheck(boolean bl, String string) {
        return this.logger.errorCheck(bl, "StreamThread", string, 0);
    }

    private void errorMessage(String string) {
        this.logger.errorMessage("StreamThread", string, 0);
    }
}
