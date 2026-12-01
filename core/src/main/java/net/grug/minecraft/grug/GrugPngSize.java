package net.grug.minecraft.grug;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * The pixel size of a mod's PNG, read from the header it starts with, so a nine-slice knows how
 * large the image its borders are cut from is.
 *
 * <p>Only the first 24 bytes are read: the 8 byte signature and a header chunk that carries the
 * width and height as two big-endian ints. The chunk has to be the IHDR chunk a PNG starts with,
 * length 13 and type IHDR, because a file whose first chunk is anything else is not an image any
 * decoder here can read, however plausible the bytes after it look. A PNG always puts IHDR first,
 * so nothing else in the image matters here, and the whole file is not decoded just to learn its
 * tile size.
 *
 * <p>The size is read once per file and kept, because an overlay records its textures on every
 * frame, and a frame must not open the image file again. A file whose length or modification time
 * changed is read again, so a mod reloaded with a replaced texture answers its new size.
 */
final class GrugPngSize {
    private GrugPngSize() {}

    /** The 8 bytes every PNG starts with. */
    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    /** The 4 bytes that name the header chunk, at the offset its type sits at in every PNG. */
    private static final byte[] HEADER_TYPE = {'I', 'H', 'D', 'R'};

    /** Where the first chunk's length and type start inside the signature and the chunk. */
    private static final int CHUNK_LENGTH_OFFSET = 8;

    private static final int CHUNK_TYPE_OFFSET = 12;

    /** The length the header chunk always declares: its own width, height and five more bytes. */
    private static final int HEADER_LENGTH = 13;

    /**
     * The bytes up to the end of the IHDR size: the signature, the chunk's own length, its type
     * name, then the width and the height, 4 bytes each.
     */
    private static final int HEADER_BYTES = 24;

    /** Where the width and height start inside those bytes. */
    private static final int SIZE_OFFSET = 16;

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
     * The image's width and height in pixels, or null when the file is not a PNG this game reads.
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

    /** The header's first bytes read from the file, or null when they are not a readable header. */
    private static int[] read(File file) {
        byte[] header = new byte[HEADER_BYTES];
        try (InputStream input = new FileInputStream(file)) {
            int offset = 0;
            while (offset < header.length) {
                int count = input.read(header, offset, header.length - offset);
                if (count < 0) {
                    break;
                }
                offset += count;
            }
        } catch (IOException e) {
            // A file this game may not read answers no size, which the draw reports as the
            // mod-tree defect it is. A frame has no way to carry on mid-texture, and it must not
            // crash over one mod's broken file.
            return null;
        }
        return sizeOf(header);
    }

    /**
     * The size a header holds, or null when those bytes are not a PNG header that names one.
     *
     * @param header the first bytes of a file, up to {@link #HEADER_BYTES} of them
     */
    static int[] sizeOf(byte[] header) {
        if (header.length < HEADER_BYTES) {
            return null;
        }
        for (int i = 0; i < SIGNATURE.length; i++) {
            if (header[i] != SIGNATURE[i]) {
                return null;
            }
        }
        if (sizeAt(header, CHUNK_LENGTH_OFFSET) != HEADER_LENGTH) {
            return null;
        }
        for (int i = 0; i < HEADER_TYPE.length; i++) {
            if (header[CHUNK_TYPE_OFFSET + i] != HEADER_TYPE[i]) {
                return null;
            }
        }
        int width = sizeAt(header, SIZE_OFFSET);
        int height = sizeAt(header, SIZE_OFFSET + 4);
        if (width <= 0 || height <= 0) {
            return null;
        }
        return new int[] {width, height};
    }

    /** One big-endian int of the header, as the width or the height it holds. */
    private static int sizeAt(byte[] header, int offset) {
        return ((header[offset] & 0xFF) << 24)
                | ((header[offset + 1] & 0xFF) << 16)
                | ((header[offset + 2] & 0xFF) << 8)
                | (header[offset + 3] & 0xFF);
    }

    /** Forgets every size read, which a test that writes and rewrites its own image asks for. */
    static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }
}
