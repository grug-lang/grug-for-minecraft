package net.grug.minecraft.ornithe.item;

import net.minecraft.item.Item;

public class GrugItem extends Item {
    public final long itemFileId;

    /** The grug item sheet {@link #sprite} lives on, which the renderer binds (#3035). */
    public int sheet;

    public GrugItem(int id, long itemFileId) {
        super(id);
        this.itemFileId = itemFileId;
    }

    /** Sets the most items one stack holds, which the item's {@code init()} declared. */
    public void setStackSize(int size) {
        maxStackSize = size;
    }
}
