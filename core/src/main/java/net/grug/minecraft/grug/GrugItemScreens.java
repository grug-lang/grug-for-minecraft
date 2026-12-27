package net.grug.minecraft.grug;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.gui.GrugShiftKey;

import java.util.Map;

/** Runs the {@code gui_button} and {@code gui_closed} exports of an item's own screen (#2439). */
public final class GrugItemScreens {
    private GrugItemScreens() {}

    @GrugGenerated("needs a grug item script, which only a game run has")
    public static void press(
            Object level, Object player, Object stack, String button, boolean shift) {
        GrugShiftKey.heldAtPress = shift;
        try {
            run(level, player, stack, button);
        } finally {
            GrugShiftKey.heldAtPress = false;
        }
    }

    @GrugGenerated("needs a grug item script, which only a game run has")
    public static void closed(Object level, Object player, Object stack) {
        run(level, player, stack, null);
    }

    /** A null button is the screen closing. */
    @GrugGenerated("needs a grug item script, which only a game run has")
    private static void run(Object level, Object player, Object stack, String button) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        String name = adapter.itemName(adapter.getStackItem(stack));
        String export = button == null ? "gui_closed" : "gui_button";
        long exportFnId = Grug.getExportFnId("Item", export);
        Long fileId = null;
        for (Map.Entry<Long, GrugItemData> entry : GrugDeclarations.itemDataByFileId.entrySet()) {
            if (entry.getValue().id.equals(name)) fileId = entry.getKey();
        }
        if (fileId == null || exportFnId == Grug.INVALID_GRUG_EXPORT_FN_ID) return;
        long itemHandle = Grug.createEntity(fileId);
        if (itemHandle == 0) return;
        long contextHandle =
                GrugEntities.addEntity(
                        GrugEntityType.ItemUseContext,
                        GrugItemUse.openContext(level, player, null, -1));
        long playerId = GrugEntities.addEntity(GrugEntityType.Player, player);
        long stackId = GrugEntities.addEntity(GrugEntityType.ItemStack, stack);
        try {
            if (button == null) {
                ExportFns.Item_gui_closed(itemHandle, contextHandle, playerId, stackId);
            } else {
                ExportFns.Item_gui_button(itemHandle, contextHandle, playerId, stackId, button);
            }
        } finally {
            GrugEntities.removeEntity(contextHandle);
            GrugItemUse.closeContext();
            Grug.destroyEntity(itemHandle);
        }
    }
}
