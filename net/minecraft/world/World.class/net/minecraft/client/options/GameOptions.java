package net.minecraft.client.options;

import net.minecraft.client.Minecraft;

import org.lwjgl.input.Keyboard;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintWriter;

public class GameOptions {
    private static final String[] RENDER_DISTANCE_SETTINGS =
            new String[] {"FAR", "NORMAL", "SHORT", "TINY"};
    private static final String[] DIFFICULTY_SETTINGS =
            new String[] {"Peaceful", "Easy", "Normal", "Hard"};
    public float musicVolume = 1.0F;
    public float soundVolume = 1.0F;
    public float mouseSensitivity = 0.5F;
    public boolean invertMouseY = false;
    public int viewDistance = 0;
    public boolean viewBobbing = true;
    public boolean anaglyph = false;
    public boolean fpsLimit = false;
    public boolean fancyGraphics = true;
    public KeyBinding forwardKey = new KeyBinding("Forward", 17);
    public KeyBinding leftKey = new KeyBinding("Left", 30);
    public KeyBinding backKey = new KeyBinding("Back", 31);
    public KeyBinding rightKey = new KeyBinding("Right", 32);
    public KeyBinding jumpKey = new KeyBinding("Jump", 57);
    public KeyBinding inventoryKey = new KeyBinding("Inventory", 23);
    public KeyBinding dropKey = new KeyBinding("Drop", 16);
    public KeyBinding chatKey = new KeyBinding("Chat", 20);
    public KeyBinding fogKey = new KeyBinding("Toggle fog", 33);
    public KeyBinding sneakKey = new KeyBinding("Sneak", 42);
    public KeyBinding[] keyBindings =
            new KeyBinding[] {
                this.forwardKey,
                this.leftKey,
                this.backKey,
                this.rightKey,
                this.jumpKey,
                this.sneakKey,
                this.dropKey,
                this.inventoryKey,
                this.chatKey,
                this.fogKey
            };
    protected Minecraft minecraft;
    private File file;
    public int count = 10;
    public int difficulty = 2;
    public boolean perspective = false;

    public GameOptions(Minecraft minecraft, File dir) {
        this.minecraft = minecraft;
        this.file = new File(dir, "options.txt");
        this.load();
    }

    public GameOptions() {}

    public String getBoundKeyName(int keyBinding) {
        return this.keyBindings[keyBinding].name
                + ": "
                + Keyboard.getKeyName(this.keyBindings[keyBinding].keyCode);
    }

    public void bindKey(int keyBinding, int keyCode) {
        this.keyBindings[keyBinding].keyCode = keyCode;
        this.save();
    }

    public void set(int option, float value) {
        if (option == 0) {
            this.musicVolume = value;
            this.minecraft.soundEngine.volumeChanged();
        }

        if (option == 1) {
            this.soundVolume = value;
            this.minecraft.soundEngine.volumeChanged();
        }

        if (option == 3) {
            this.mouseSensitivity = value;
        }
    }

    public void set(int option, int value) {
        if (option == 2) {
            this.invertMouseY = !this.invertMouseY;
        }

        if (option == 4) {
            this.viewDistance = this.viewDistance + value & 3;
        }

        if (option == 5) {
            this.viewBobbing = !this.viewBobbing;
        }

        if (option == 6) {
            this.anaglyph = !this.anaglyph;
            this.minecraft.textureManager.reload();
        }

        if (option == 7) {
            this.fpsLimit = !this.fpsLimit;
        }

        if (option == 8) {
            this.difficulty = this.difficulty + value & 3;
        }

        if (option == 9) {
            this.fancyGraphics = !this.fancyGraphics;
            this.minecraft.worldRenderer.reload();
        }

        this.save();
    }

    public int getInt(int option) {
        if (option == 0) {
            return 1;
        } else if (option == 1) {
            return 1;
        } else {
            return option == 3 ? 1 : 0;
        }
    }

    public float getFloat(int option) {
        if (option == 0) {
            return this.musicVolume;
        } else if (option == 1) {
            return this.soundVolume;
        } else {
            return option == 3 ? this.mouseSensitivity : 0.0F;
        }
    }

    public String getAsString(int option) {
        if (option == 0) {
            return "Music: "
                    + (this.musicVolume > 0.0F ? (int) (this.musicVolume * 100.0F) + "%" : "OFF");
        } else if (option == 1) {
            return "Sound: "
                    + (this.soundVolume > 0.0F ? (int) (this.soundVolume * 100.0F) + "%" : "OFF");
        } else if (option == 2) {
            return "Invert mouse: " + (this.invertMouseY ? "ON" : "OFF");
        } else if (option == 3) {
            if (this.mouseSensitivity == 0.0F) {
                return "Sensitivity: *yawn*";
            } else {
                return this.mouseSensitivity == 1.0F
                        ? "Sensitivity: HYPERSPEED!!!"
                        : "Sensitivity: " + (int) (this.mouseSensitivity * 200.0F) + "%";
            }
        } else if (option == 4) {
            return "Render distance: " + RENDER_DISTANCE_SETTINGS[this.viewDistance];
        } else if (option == 5) {
            return "View bobbing: " + (this.viewBobbing ? "ON" : "OFF");
        } else if (option == 6) {
            return "3d anaglyph: " + (this.anaglyph ? "ON" : "OFF");
        } else if (option == 7) {
            return "Limit framerate: " + (this.fpsLimit ? "ON" : "OFF");
        } else if (option == 8) {
            return "Difficulty: " + DIFFICULTY_SETTINGS[this.difficulty];
        } else {
            return option == 9 ? "Graphics: " + (this.fancyGraphics ? "FANCY" : "FAST") : "";
        }
    }

    public void load() {
        try {
            if (!this.file.exists()) {
                return;
            }

            BufferedReader var1 = new BufferedReader(new FileReader(this.file));
            String var2 = "";

            while ((var2 = var1.readLine()) != null) {
                String[] var3 = var2.split(":");
                if (var3[0].equals("music")) {
                    this.musicVolume = this.parseFloat(var3[1]);
                }

                if (var3[0].equals("sound")) {
                    this.soundVolume = this.parseFloat(var3[1]);
                }

                if (var3[0].equals("mouseSensitivity")) {
                    this.mouseSensitivity = this.parseFloat(var3[1]);
                }

                if (var3[0].equals("invertYMouse")) {
                    this.invertMouseY = var3[1].equals("true");
                }

                if (var3[0].equals("viewDistance")) {
                    this.viewDistance = Integer.parseInt(var3[1]);
                }

                if (var3[0].equals("bobView")) {
                    this.viewBobbing = var3[1].equals("true");
                }

                if (var3[0].equals("anaglyph3d")) {
                    this.anaglyph = var3[1].equals("true");
                }

                if (var3[0].equals("limitFramerate")) {
                    this.fpsLimit = var3[1].equals("true");
                }

                if (var3[0].equals("difficulty")) {
                    this.difficulty = Integer.parseInt(var3[1]);
                }

                if (var3[0].equals("fancyGraphics")) {
                    this.fancyGraphics = var3[1].equals("true");
                }

                for (int var4 = 0; var4 < this.keyBindings.length; var4++) {
                    if (var3[0].equals("key_" + this.keyBindings[var4].name)) {
                        this.keyBindings[var4].keyCode = Integer.parseInt(var3[1]);
                    }
                }
            }

            var1.close();
        } catch (Exception var5) {
            System.out.println("Failed to load options");
            var5.printStackTrace();
        }
    }

    private float parseFloat(String s) {
        if (s.equals("true")) {
            return 1.0F;
        } else {
            return s.equals("false") ? 0.0F : Float.parseFloat(s);
        }
    }

    public void save() {
        try {
            PrintWriter var1 = new PrintWriter(new FileWriter(this.file));
            var1.println("music:" + this.musicVolume);
            var1.println("sound:" + this.soundVolume);
            var1.println("invertYMouse:" + this.invertMouseY);
            var1.println("mouseSensitivity:" + this.mouseSensitivity);
            var1.println("viewDistance:" + this.viewDistance);
            var1.println("bobView:" + this.viewBobbing);
            var1.println("anaglyph3d:" + this.anaglyph);
            var1.println("limitFramerate:" + this.fpsLimit);
            var1.println("difficulty:" + this.difficulty);
            var1.println("fancyGraphics:" + this.fancyGraphics);

            for (int var2 = 0; var2 < this.keyBindings.length; var2++) {
                var1.println(
                        "key_"
                                + this.keyBindings[var2].name
                                + ":"
                                + this.keyBindings[var2].keyCode);
            }

            var1.close();
        } catch (Exception var3) {
            System.out.println("Failed to save options");
            var3.printStackTrace();
        }
    }
}
