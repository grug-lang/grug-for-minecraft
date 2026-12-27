package net.grug.minecraft.grug;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Runs a stack's {@code tooltip()} and {@code item_icon()} exports and keeps what they added
 * (#2439). A vanilla item, or one with no script, adds nothing.
 */
public final class GrugItemViews {
    /** What one {@code tooltip()} call added. */
    public static final class Tooltip {
        public final List<String> lines = new ArrayList<>();
        public final StringBuilder nameSuffix = new StringBuilder();

        /** The bar under the icon, from 0 to 1, or -1 for none. */
        public double bar = -1;
    }

    /** What one {@code item_icon()} call added, one line for each layer. */
    public static final class Icon {
        public final List<String> layers = new ArrayList<>();
    }

    private static Object context = null;

    private GrugItemViews() {}

    /** The context of the call that is open right now, or null between calls. */
    static Object context() {
        return context;
    }

    @GrugGenerated("needs a grug item script, which only a game run has")
    public static Tooltip tooltip(Object stack) {
        Tooltip tooltip = new Tooltip();
        run(stack, "tooltip", GrugEntityType.ItemTooltipContext, tooltip);
        return tooltip;
    }

    @GrugGenerated("needs a grug item script, which only a game run has")
    public static Icon icon(Object stack) {
        Icon icon = new Icon();
        run(stack, "item_icon", GrugEntityType.ItemIconContext, icon);
        return icon;
    }

    @GrugGenerated("needs a grug item script, which only a game run has")
    private static void run(Object stack, String export, GrugEntityType type, Object view) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        String name = adapter.itemName(adapter.getStackItem(stack));
        Long fileId = null;
        for (Map.Entry<Long, GrugItemData> entry : GrugDeclarations.itemDataByFileId.entrySet()) {
            if (entry.getValue().id.equals(name)) fileId = entry.getKey();
        }
        long exportFnId = Grug.getExportFnId("Item", export);
        if (fileId == null || exportFnId == Grug.INVALID_GRUG_EXPORT_FN_ID) return;
        long itemHandle = Grug.createEntity(fileId);
        if (itemHandle == 0) return;
        context = view;
        long contextHandle = GrugEntities.addEntity(type, view);
        long stackId = GrugEntities.addEntity(GrugEntityType.ItemStack, stack);
        try {
            Grug.callExportFn(itemHandle, exportFnId, contextHandle, stackId);
        } finally {
            GrugEntities.removeEntity(contextHandle);
            context = null;
            Grug.destroyEntity(itemHandle);
        }
    }

    /** A number as C's {@code %g} writes it for the values of a box: no trailing zeros. */
    static String number(double value) {
        return new java.math.BigDecimal(value)
                .round(new java.math.MathContext(6))
                .stripTrailingZeros()
                .toPlainString();
    }
}
