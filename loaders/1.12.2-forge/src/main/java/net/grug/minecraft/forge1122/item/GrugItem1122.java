package net.grug.minecraft.forge1122.item;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.item.Item;

/** An item a grug file declares. */
@GrugGenerated("an item of the game's registry, built only inside a real game's boot")
public class GrugItem1122 extends Item {
    public final long itemFileId;

    public GrugItem1122(long itemFileId) {
        this.itemFileId = itemFileId;
    }
}
