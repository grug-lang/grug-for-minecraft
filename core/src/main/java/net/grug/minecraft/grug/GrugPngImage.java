package net.grug.minecraft.grug;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * A mod's PNG decoded in full, which is the check its header cannot make.
 *
 * <p>{@link GrugPngSize} reads the first 24 bytes to learn an image's tile size without opening the
 * whole file. A PNG with an intact header can still have its image data truncated, and a decoder
 * then fails on it. A loader that reached that failure inside a render pass aborted the frame, so
 * one broken asset could crash the client instead of leaving its box or faces out. This is the
 * shared check: {@link #readable} answers whether the whole image decodes, and {@link #decode}
 * hands the image to a loader or answers null so the caller reports the mod-tree defect and draws
 * nothing.
 *
 * <p>Readability is kept per file, keyed by the path, byte length and modification time, so a
 * texture a draw asks about every frame is decoded once and a replaced file is read again. That key
 * keeps the collision #2168 describes, since two images of one byte length written in the same
 * timestamp tick share an answer, so this cache is a separate follow-up. A file that cannot be read
 * is answered like one whose image does not decode: the caller's report is the same defect.
 */
public final class GrugPngImage {
    private GrugPngImage() {}

    private static final Map<String, Entry> READABLE = new HashMap<>();

    private static final class Entry {
        private final long length;
        private final long modified;
        private final boolean readable;

        private Entry(long length, long modified, boolean readable) {
            this.length = length;
            this.modified = modified;
            this.readable = readable;
        }
    }

    /**
     * Whether the whole image decodes, which a PNG header alone does not prove.
     *
     * @param file the mod's image file
     */
    public static boolean readable(File file) {
        if (file == null || !file.isFile()) {
            return false;
        }
        String key = file.getAbsolutePath();
        long length = file.length();
        long modified = file.lastModified();
        synchronized (READABLE) {
            Entry cached = READABLE.get(key);
            if (cached != null && cached.length == length && cached.modified == modified) {
                return cached.readable;
            }
        }
        boolean readable = decode(file) != null;
        synchronized (READABLE) {
            READABLE.put(key, new Entry(length, modified, readable));
        }
        return readable;
    }

    /** The decoded image, or null when the file is missing or not a PNG this game can decode. */
    public static BufferedImage decode(File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        try {
            return ImageIO.read(file);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Forgets every readability answer, which a test that writes and rewrites its own image asks.
     */
    static void clear() {
        synchronized (READABLE) {
            READABLE.clear();
        }
    }
}
