package net.grug.minecraft.grug;

/**
 * One item a block leaves when it is broken, as {@code Level.get_block_drop} reads it: the item,
 * how many of it, and the damage it carries.
 *
 * <p>It is a value the host makes for one query, not a response: no mod export answers it, and the
 * block it described may be gone by the time a mod reads it.
 */
public final class BlockDrop {
    private final Object item;
    private final int count;
    private final int damage;

    public BlockDrop(Object item, int count, int damage) {
        this.item = item;
        this.count = count;
        this.damage = damage;
    }

    /** The item the block drops, in the item type the loader hands to grug. */
    public Object item() {
        return item;
    }

    /** How many of the item the block drops, at least 1. */
    public int count() {
        return count;
    }

    /** The damage the dropped item carries, at least 0. */
    public int damage() {
        return damage;
    }

    /**
     * What a loader reports when {@code Level.get_block_drop} names a position inside the world
     * whose chunk has not loaded, so the block there is unknown.
     *
     * <p>Reading the block would load or generate the chunk named on a server, and answer air for
     * it on a client, and a query must not change the world. The message lives here rather than in
     * each of the five adapters so that a grug test can match its opening on every loader and no
     * two can drift.
     */
    public static String notLoadedMessage(int chunkX, int chunkZ) {
        return "Level.get_block_drop: the chunk at "
                + chunkX
                + ", "
                + chunkZ
                + " is not loaded, so the block there is unknown.";
    }
}
