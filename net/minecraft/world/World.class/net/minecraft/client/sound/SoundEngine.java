package net.minecraft.client.sound;

import net.minecraft.client.options.GameOptions;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.MathHelper;

import paulscode.sound.SoundSystem;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.codecs.CodecJOrbis;
import paulscode.sound.codecs.CodecMus;
import paulscode.sound.codecs.CodecWav;
import paulscode.sound.libraries.LibraryLWJGLOpenAL;

import java.io.File;
import java.util.Random;

public class SoundEngine {
    private static SoundSystem system;
    private Sounds sounds = new Sounds();
    private Sounds records = new Sounds();
    private Sounds music = new Sounds();
    private int nextSoundEventIndex = 0;
    private GameOptions options;
    private static boolean started = false;
    private Random random = new Random();
    private int musicCooldown = this.random.nextInt(12000);

    public void load(GameOptions options) {
        this.records.trimTrailingDigits = false;
        this.options = options;
        if (!started
                && (options == null
                        || options.soundVolume != 0.0F
                        || options.musicVolume != 0.0F)) {
            this.start();
        }
    }

    private void start() {
        try {
            float var1 = this.options.soundVolume;
            float var2 = this.options.musicVolume;
            this.options.soundVolume = 0.0F;
            this.options.musicVolume = 0.0F;
            this.options.save();
            SoundSystemConfig.addLibrary(LibraryLWJGLOpenAL.class);
            SoundSystemConfig.setCodec("ogg", CodecJOrbis.class);
            SoundSystemConfig.setCodec("mus", CodecMus.class);
            SoundSystemConfig.setCodec("wav", CodecWav.class);
            system = new SoundSystem();
            this.options.soundVolume = var1;
            this.options.musicVolume = var2;
            this.options.save();
        } catch (Throwable var3) {
            var3.printStackTrace();
            System.err.println("error linking with the LibraryJavaSound plug-in");
        }

        started = true;
    }

    public void volumeChanged() {
        if (!started && (this.options.soundVolume != 0.0F || this.options.musicVolume != 0.0F)) {
            this.start();
        }

        if (this.options.musicVolume == 0.0F) {
            system.stop("BgMusic");
        } else {
            system.setVolume("BgMusic", this.options.musicVolume);
        }
    }

    public void close() {
        if (started) {
            system.cleanup();
        }
    }

    public void loadSound(String path, File dir) {
        this.sounds.load(path, dir);
    }

    public void loadRecord(String path, File fil) {
        this.records.load(path, fil);
    }

    public void loadMusic(String path, File file) {
        this.music.load(path, file);
    }

    public void tickMusic() {
        if (started && this.options.musicVolume != 0.0F) {
            if (!system.playing("BgMusic") && !system.playing("streaming")) {
                if (this.musicCooldown > 0) {
                    this.musicCooldown--;
                    return;
                }

                Sound var1 = this.music.getRandom();
                if (var1 != null) {
                    this.musicCooldown = this.random.nextInt(24000) + 24000;
                    system.backgroundMusic("BgMusic", var1.url, var1.path, false);
                    system.setVolume("BgMusic", this.options.musicVolume);
                    system.play("BgMusic");
                }
            }
        }
    }

    public void update(MobEntity listener, float tickDelta) {
        if (started && this.options.soundVolume != 0.0F) {
            if (listener != null) {
                float var3 = listener.lastYaw + (listener.yaw - listener.lastYaw) * tickDelta;
                double var4 = listener.lastX + (listener.x - listener.lastX) * tickDelta;
                double var6 = listener.lastY + (listener.y - listener.lastY) * tickDelta;
                double var8 = listener.lastZ + (listener.z - listener.lastZ) * tickDelta;
                float var10 = MathHelper.cos(-var3 * (float) (Math.PI / 180.0) - (float) Math.PI);
                float var11 = MathHelper.sin(-var3 * (float) (Math.PI / 180.0) - (float) Math.PI);
                float var12 = -var11;
                float var13 = 0.0F;
                float var14 = -var10;
                float var15 = 0.0F;
                float var16 = 1.0F;
                float var17 = 0.0F;
                system.setListenerPosition((float) var4, (float) var6, (float) var8);
                system.setListenerOrientation(var12, var13, var14, var15, var16, var17);
            }
        }
    }

    public void playRecord(String name, float x, float y, float z, float volume, float pitch) {
        if (started && this.options.soundVolume != 0.0F) {
            String var7 = "streaming";
            if (system.playing("streaming")) {
                system.stop("streaming");
            }

            if (name != null) {
                Sound var8 = this.records.getRandom(name);
                if (var8 != null && volume > 0.0F) {
                    if (system.playing("BgMusic")) {
                        system.stop("BgMusic");
                    }

                    float var9 = 16.0F;
                    system.newStreamingSource(
                            true, var7, var8.url, var8.path, false, x, y, z, 2, var9 * 4.0F);
                    system.setVolume(var7, 0.5F * this.options.soundVolume);
                    system.play(var7);
                }
            }
        }
    }

    public void play(String id, float x, float y, float z, float volume, float pitch) {
        if (started && this.options.soundVolume != 0.0F) {
            Sound var7 = this.sounds.getRandom(id);
            if (var7 != null && volume > 0.0F) {
                this.nextSoundEventIndex = (this.nextSoundEventIndex + 1) % 256;
                String var8 = "sound_" + this.nextSoundEventIndex;
                float var9 = 16.0F;
                if (volume > 1.0F) {
                    var9 *= volume;
                }

                system.newSource(volume > 1.0F, var8, var7.url, var7.path, false, x, y, z, 2, var9);
                system.setPitch(var8, pitch);
                if (volume > 1.0F) {
                    volume = 1.0F;
                }

                system.setVolume(var8, volume * this.options.soundVolume);
                system.play(var8);
            }
        }
    }

    public void play(String id, float volume, float pitch) {
        if (started && this.options.soundVolume != 0.0F) {
            Sound var4 = this.sounds.getRandom(id);
            if (var4 != null) {
                this.nextSoundEventIndex = (this.nextSoundEventIndex + 1) % 256;
                String var5 = "sound_" + this.nextSoundEventIndex;
                system.newSource(
                        false, var5, var4.url, var4.path, false, 0.0F, 0.0F, 0.0F, 0, 0.0F);
                if (volume > 1.0F) {
                    volume = 1.0F;
                }

                volume *= 0.25F;
                system.setPitch(var5, pitch);
                system.setVolume(var5, volume * this.options.soundVolume);
                system.play(var5);
            }
        }
    }
}
