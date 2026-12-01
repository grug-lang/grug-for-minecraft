package net.grug.minecraft.grug;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * The pixel size of a mod's PNG, read from its header, so a nine-slice knows how large the image
 * its borders are cut from is.
 *
 * <p>The size is read once per file and kept, because an overlay records its textures on every
 * frame, and a frame must not open the image file again. A file whose length or modification time
 * changed is read again, so a mod reloaded with a replaced texture answers its new size.
 */
final class GrugPngSize {
    private GrugPngSize() {}

    private static final Map<String, Entry> CACHE = new HashMap<>();

    private static final class Entry {
        private final long length;
        private final long modified;
        private final int[] size;

        private Entry(long length, long modified, int[] size) {
            this.length = length;
            this.modified = modified;
            this.size = size;
        }
    }

    /**
     * The image's width and height in pixels, or null when the file is not a PNG this JDK reads.
     *
     * @param file the mod's image file
     */
    static int[] of(File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        String key = file.getAbsolutePath();
        long length = file.length();
        long modified = file.lastModified();
        synchronized (CACHE) {
            Entry cached = CACHE.get(key);
            if (cached != null && cached.length == length && cached.modified == modified) {
                return cached.size;
            }
        }
        int[] size = read(file);
        synchronized (CACHE) {
            CACHE.put(key, new Entry(length, modified, size));
        }
        return size;
    }

    private static int[] read(File file) {
        try (ImageInputStream input = ImageIO.createImageInputStream(file)) {
            if (input == null) {
                return null;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                return new int[] {reader.getWidth(0), reader.getHeight(0)};
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            // A truncated or empty PNG is a file this game cannot read, not a crash: a reader with
            // no image throws rather than answering a size.
            return null;
        }
    }

    /** Forgets every size read, which a test that writes and rewrites its own image asks for. */
    static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }
}
