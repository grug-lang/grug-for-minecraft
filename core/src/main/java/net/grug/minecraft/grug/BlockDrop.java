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
}
