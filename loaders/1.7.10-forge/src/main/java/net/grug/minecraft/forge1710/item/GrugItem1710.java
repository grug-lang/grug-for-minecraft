package net.grug.minecraft.forge1710.item;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.item.Item;

/** An item backed by a grug item script, identified by the grug file id it was built from. */
@GrugGenerated("an item of the game's registry, built only inside a real game's boot")
public class GrugItem1710 extends Item {
    public final long itemFileId;

    /** {@code textureName} is stitched from the mods tree by GrugResourcePack on a client. */
    public GrugItem1710(long itemFileId, String textureName) {
        this.itemFileId = itemFileId;
        setTextureName(textureName);
    }
}
