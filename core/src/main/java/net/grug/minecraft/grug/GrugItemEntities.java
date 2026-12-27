package net.grug.minecraft.grug;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import java.util.Map;

/**
 * Runs the item exports of dropped item entities: {@code entity_tick} and {@code entity_exploded}.
 */
public final class GrugItemEntities {
    private GrugItemEntities() {}

    /**
     * Whether the dropped stack's item ran the export. An item that ran {@code entity_exploded}
     * keeps its entity undamaged.
     */
    @GrugGenerated("needs a grug item script, which only a game run has")
    public static boolean run(String export, Object level, Object itemEntity, Object stack) {
        long exportFnId = Grug.getExportFnId("Item", export);
        if (exportFnId == Grug.INVALID_GRUG_EXPORT_FN_ID) return false;
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        String name = adapter.itemName(adapter.getStackItem(stack));
        for (Map.Entry<Long, GrugItemData> entry : GrugDeclarations.itemDataByFileId.entrySet()) {
            if (!entry.getValue().id.equals(name)) continue;
            long itemHandle = Grug.createEntity(entry.getKey());
            if (itemHandle == 0) return false;
            try {
                return Grug.callExportFn(
                        itemHandle,
                        exportFnId,
                        GrugEntities.addEntity(GrugEntityType.Level, level),
                        GrugEntities.addEntity(GrugEntityType.ItemEntity, itemEntity));
            } finally {
                Grug.destroyEntity(itemHandle);
            }
        }
        return false;
    }
}
