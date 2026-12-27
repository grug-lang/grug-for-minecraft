package net.grug.minecraft.grug;

/** Runs the block exports the world calls: explosions, arrows, dispensers, fuses and placing. */
public final class GrugBlockEvents {
    /** The {@code BlockPlaceContext}, which is only valid while {@code can_place} runs. */
    public static final class PlaceContext {
        boolean refused;
    }

    private interface Call {
        boolean run(long blockHandle, long levelId);
    }

    private GrugBlockEvents() {}

    /** Whether any block has the export, which spares the work when none does. */
    @GrugGenerated("needs a grug block script, which only a game run has")
    public static boolean declared(String export) {
        return Grug.getExportFnId("Block", export) != Grug.INVALID_GRUG_EXPORT_FN_ID;
    }

    @GrugGenerated("needs a grug block script, which only a game run has")
    private static boolean call(long blockFileId, String export, Object level, Call call) {
        if (!declared(export)) return false;
        long blockHandle = Grug.createEntity(blockFileId);
        if (blockHandle == 0) return false;
        try {
            return call.run(blockHandle, GrugEntities.addEntity(GrugEntityType.Level, level));
        } finally {
            Grug.destroyEntity(blockHandle);
        }
    }

    /** Whether the block ran its {@code exploded} export, and so drops nothing of its own. */
    @GrugGenerated("needs a grug block script, which only a game run has")
    public static boolean exploded(long blockFileId, Object level, int x, int y, int z) {
        return call(
                blockFileId,
                "exploded",
                level,
                (block, levelId) -> ExportFns.Block_exploded(block, levelId, x, y, z));
    }

    @GrugGenerated("needs a grug block script, which only a game run has")
    public static void projectileHit(
            long blockFileId, Object level, int x, int y, int z, boolean burning) {
        call(
                blockFileId,
                "projectile_hit",
                level,
                (block, levelId) ->
                        ExportFns.Block_projectile_hit(block, levelId, x, y, z, burning));
    }

    /** Whether the block ran its {@code dispensed} export for the cell ahead of a dispenser. */
    @GrugGenerated("needs a grug block script, which only a game run has")
    public static boolean dispensed(long blockFileId, Object level, int x, int y, int z) {
        return call(
                blockFileId,
                "dispensed",
                level,
                (block, levelId) -> ExportFns.Block_dispensed(block, levelId, x, y, z));
    }

    @GrugGenerated("needs a grug block script, which only a game run has")
    public static void primedTick(long blockFileId, Object level, Object primed) {
        call(
                blockFileId,
                "primed_tick",
                level,
                (block, levelId) ->
                        ExportFns.Block_primed_tick(
                                block,
                                levelId,
                                GrugEntities.addEntity(GrugEntityType.PrimedBlock, primed)));
    }

    @GrugGenerated("needs a grug block script, which only a game run has")
    public static void primedExpired(long blockFileId, Object level, Object primed) {
        call(
                blockFileId,
                "primed_expired",
                level,
                (block, levelId) ->
                        ExportFns.Block_primed_expired(
                                block,
                                levelId,
                                GrugEntities.addEntity(GrugEntityType.PrimedBlock, primed)));
    }

    /** Whether the block may be placed at the cell against the face. */
    @GrugGenerated("needs a grug block script, which only a game run has")
    public static boolean canPlace(long blockFileId, Object level, int x, int y, int z, int face) {
        PlaceContext context = new PlaceContext();
        call(
                blockFileId,
                "can_place",
                level,
                (block, levelId) -> {
                    long contextId =
                            GrugEntities.addEntity(GrugEntityType.BlockPlaceContext, context);
                    try {
                        return ExportFns.Block_can_place(block, contextId, levelId, x, y, z, face);
                    } finally {
                        GrugEntities.removeEntity(contextId);
                    }
                });
        return !context.refused;
    }
}
