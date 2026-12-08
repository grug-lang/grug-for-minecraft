package net.grug.minecraft.core;

/**
 * The layer a column's sky starts at: one above its highest block that blocks the sky, and 0 when
 * it holds none, over the layers the version's own height map scan reads.
 *
 * <p>A chunk's height map holds this same number, and the engine answers whether a cell sees the
 * sky by comparing the cell's height against it ({@code y >= heightMap}). The game finds it by
 * walking a column down from the layer below the world's top, and it never reads the top layer
 * itself, so a block placed there leaves the map at the 0 a chunk is built with and the whole
 * column open to the sky (#3054). A column the map's scan finds no block in keeps that 0 as well,
 * which is why an all-air column sees the sky at every height rather than in none of them.
 *
 * <p>A joined 1.2.5 client's light sweep seeds its sky field from the column's blocks instead of
 * from the chunk's map, which can be stale, and then stores the same answer back into that map.
 * Both read this function, so the field the sweep writes and the field the version's own engine
 * recomputes from the repaired map cannot disagree. The rule is a pure function of the opacity at
 * each layer, so {@code GrugColumnSkyTest} covers the empty column, a block in the top layer, one
 * between the ends, and both layers the scan bounds touch, without a game.
 */
public final class GrugColumnSky {
    /** Reads one layer of a column: 0 passes the sky, and any other opacity blocks it. */
    public interface Blocks {
        /**
         * The light opacity of the block at {@code y}, where 0 is air or another block the sky
         * passes and every other value is a block the sky does not pass.
         */
        int opacity(int y);
    }

    private GrugColumnSky() {}

    /**
     * The y the column's sky starts at, which is also what the version's height map holds for it.
     *
     * @param topY the world's highest layer that can hold a block, which the scan starts below so
     *     that a block in that layer is left out, as the game's own scan leaves it out
     * @param blocks the opacity of each of the column's layers, from 0 at the world's bottom
     * @return one above the column's highest layer whose block blocks the sky, or 0 when no layer
     *     does, which opens the height map to the sky at every height of the column
     */
    public static int start(int topY, Blocks blocks) {
        for (int y = topY - 1; y >= 0; y--) {
            if (blocks.opacity(y) != 0) {
                return y + 1;
            }
        }
        return 0;
    }
}
