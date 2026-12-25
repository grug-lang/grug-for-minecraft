package net.grug.minecraft.grug;

import java.util.function.IntPredicate;

/**
 * The high four bits of 12-bit block ids, for a game that stores a block id in one byte per cell.
 *
 * <p>A chunk keeps the game's own byte array for the low eight bits and, only once it holds a block
 * above 255, a second array with one nibble per cell for the rest. The nibble of an even cell is
 * the low half of its byte, as in the game's own block metadata arrays, so a region of the one
 * array is found at the same offsets as a region of the other. A chunk without such a block has no
 * second array (null), so it saves and behaves as it did before (#3196). A second array whose
 * nibbles have all returned to zero is kept in memory, and {@link #toSave} leaves it out of the
 * save.
 */
public final class GrugExtendedIds {
    @GrugGenerated("utility class: never instantiated")
    private GrugExtendedIds() {}

    /** One past the highest block id: twelve bits. */
    public static final int CAPACITY = 4096;

    /** The highest id that the game's one byte holds. */
    private static final int LAST_BYTE_ID = 255;

    /**
     * Whether a test arrow shot into a block of {@code id} stayed stuck in it through a save and
     * load. A refused placement leaves another block in the cell, which an arrow sticks in just as
     * well, so the cell has to hold the id too (#3233).
     *
     * @param cell the id the cell read back after the placement
     * @param saved the arrow's saved {@code inGround} before the load
     * @param loaded the loaded arrow's saved {@code inGround} after a tick
     */
    public static boolean arrowStayedStuck(int cell, int id, byte saved, byte loaded) {
        return cell == id && saved == 1 && loaded == 1;
    }

    /**
     * Where the game's rule "ids below {@code vanilla} are blocks" ends for this id: a block above
     * 255 is one too, while the ids of items stay items.
     *
     * @param blocks the game's block table, indexed by id
     */
    public static int blockIdLimit(Object[] blocks, int id, int vanilla) {
        return id >= 0 && id < blocks.length && blocks[id] != null ? blocks.length : vanilla;
    }

    /** The high bits of the cell, already shifted into place, to be or-ed with its byte. */
    public static int high(byte[] high, int cell) {
        if (high == null) return 0;
        return ((high[cell >> 1] >> ((cell & 1) << 2)) & 0xF) << 8;
    }

    /** The full id of the cell. */
    public static int id(byte[] blocks, byte[] high, int cell) {
        return (blocks[cell] & 0xFF) | high(high, cell);
    }

    /**
     * Stores the full id of the cell and returns the high array to keep, which is allocated only
     * when the first id above 255 is stored.
     */
    public static byte[] set(byte[] blocks, byte[] high, int cell, int id) {
        blocks[cell] = (byte) id;
        if (high == null) {
            if (id <= LAST_BYTE_ID) return null;
            high = new byte[blocks.length / 2];
        }
        int shift = (cell & 1) << 2;
        high[cell >> 1] = (byte) ((high[cell >> 1] & ~(0xF << shift)) | ((id >> 8) << shift));
        return high;
    }

    /**
     * The high array a chunk's save has to write: none once no cell has a high bit left, so such a
     * chunk is saved like one that never held a block above 255 (#3232).
     */
    public static byte[] toSave(byte[] high) {
        return high != null && anySet(high, 0, high.length) ? high : null;
    }

    /**
     * Empties every cell whose full id no block has, as the game does for its one-byte ids when it
     * loads a chunk that an uninstalled mod built in.
     */
    public static void clearUnknown(byte[] blocks, byte[] high, IntPredicate exists) {
        for (int cell = 0; cell < blocks.length; cell++) {
            int id = id(blocks, high, cell);
            if (id != 0 && !exists.test(id)) {
                set(blocks, high, cell, 0);
            }
        }
    }

    /**
     * Copies the high bits of a region of a chunk into {@code data} at {@code offset}, zeros for a
     * chunk without any, and returns the offset after them. The region is the one the game's chunk
     * packet sends: x and z ranges of whole columns between two even heights.
     */
    public static int pack(
            byte[] high,
            byte[] data,
            int offset,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ) {
        int length = (maxY - minY) / 2;
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                if (high != null) {
                    System.arraycopy(high, (x << 11 | z << 7 | minY) >> 1, data, offset, length);
                } else {
                    java.util.Arrays.fill(data, offset, offset + length, (byte) 0);
                }
                offset += length;
            }
        }
        return offset;
    }

    /**
     * The reverse of {@link #pack}: returns the high array to keep, which is allocated only when
     * the region holds a set bit.
     *
     * @param cells the number of cells in the chunk
     */
    public static byte[] unpack(
            byte[] high,
            int cells,
            byte[] data,
            int offset,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ) {
        int length = (maxY - minY) / 2;
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                if (high == null && anySet(data, offset, length)) {
                    high = new byte[cells / 2];
                }
                if (high != null) {
                    System.arraycopy(data, offset, high, (x << 11 | z << 7 | minY) >> 1, length);
                }
                offset += length;
            }
        }
        return high;
    }

    private static boolean anySet(byte[] data, int offset, int length) {
        for (int i = offset; i < offset + length; i++) {
            if (data[i] != 0) return true;
        }
        return false;
    }
}
