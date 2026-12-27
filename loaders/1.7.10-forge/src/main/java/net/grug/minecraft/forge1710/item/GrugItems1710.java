package net.grug.minecraft.forge1710.item;

import cpw.mods.fml.common.registry.GameRegistry;

import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemData;

import java.util.Map;
import java.util.TreeMap;

/**
 * Registers every declared grug item with 1.7.10's Forge registry, in the same window and name
 * order as {@link net.grug.minecraft.forge1710.block.GrugBlocks1710} registers the blocks.
 */
@GrugGenerated("registration glue that only runs inside a real game's boot")
public final class GrugItems1710 {
    private GrugItems1710() {}

    /** The compiled item scripts by their clean name, filled before {@link #init()} runs. */
    public static final Map<String, Long> itemFiles = new TreeMap<String, Long>();

    public static void init() {
        for (Map.Entry<String, Long> entry : itemFiles.entrySet()) {
            String cleanName = entry.getKey();
            long itemFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugItemData itemData = new GrugItemData(fullId);
            GrugDeclarations.initializeItem(itemData, itemFileId);

            GrugDeclarations.declaredItems.put(fullId, itemData);
            GrugDeclarations.itemDataByFileId.put(itemFileId, itemData);

            GrugItem1710 item = new GrugItem1710(itemFileId, fullId);
            item.setMaxStackSize(itemData.maxStack);
            item.setUnlocalizedName("grug_" + cleanName);
            GameRegistry.registerItem(item, cleanName);
        }
    }
}
