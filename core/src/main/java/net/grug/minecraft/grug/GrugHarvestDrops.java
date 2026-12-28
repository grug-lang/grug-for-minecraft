package net.grug.minecraft.grug;

import java.util.ArrayList;
import java.util.List;

/** Runs a block's {@code harvest} export and collects what it drops (#2439). */
public final class GrugHarvestDrops {
    /** The {@code HarvestContext}, which is only valid while the export runs. */
    public static final class Context {
        final List<Object> drops = new ArrayList<>();
    }

    private GrugHarvestDrops() {}

    /** Whether the game has any block with a {@code harvest} export to run. */
    @GrugGenerated("needs a grug block script, which only a game run has")
    public static boolean declared() {
        return Grug.getExportFnId("Block", "harvest") != Grug.INVALID_GRUG_EXPORT_FN_ID;
    }

    /** The stacks the export drops for the block harvested at the position. */
    @GrugGenerated("needs a grug block script, which only a game run has")
    public static List<Object> run(long blockFileId, Object level, int x, int y, int z) {
        Context context = new Context();
        GrugEntities.runBlockExport(
                blockFileId,
                blockHandle -> {
                    long contextId = GrugEntities.addEntity(GrugEntityType.HarvestContext, context);
                    try {
                        ExportFns.Block_harvest(
                                blockHandle,
                                contextId,
                                GrugEntities.addEntity(GrugEntityType.Level, level),
                                x,
                                y,
                                z);
                    } finally {
                        GrugEntities.removeEntity(contextId);
                    }
                });
        return context.drops;
    }
}
