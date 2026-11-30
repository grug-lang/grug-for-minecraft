package net.minecraft.client.sound;

import java.io.File;
import java.net.MalformedURLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class Sounds {
    private Random random = new Random();
    private Map soundsByPath = new HashMap();
    private List sounds = new ArrayList();
    public int soundCount = 0;
    public boolean trimTrailingDigits = true;

    public Sound load(String path, File file) {
        try {
            path = path.substring(0, path.indexOf("."));
            if (this.trimTrailingDigits) {
                while (Character.isDigit(path.charAt(path.length() - 1))) {
                    path = path.substring(0, path.length() - 1);
                }
            }

            path = path.replaceAll("/", ".");
            if (!this.soundsByPath.containsKey(path)) {
                this.soundsByPath.put(path, new ArrayList());
            }

            Sound var4 = new Sound(path, file.toURI().toURL());
            ((List) this.soundsByPath.get(path)).add(var4);
            this.sounds.add(var4);
            this.soundCount++;
            return var4;
        } catch (MalformedURLException var5) {
            var5.printStackTrace();
            throw new RuntimeException(var5);
        }
    }

    public Sound getRandom(String path) {
        List var2 = (List) this.soundsByPath.get(path);
        return var2 == null ? null : (Sound) var2.get(this.random.nextInt(var2.size()));
    }

    public Sound getRandom() {
        return this.sounds.size() == 0
                ? null
                : (Sound) this.sounds.get(this.random.nextInt(this.sounds.size()));
    }
}
