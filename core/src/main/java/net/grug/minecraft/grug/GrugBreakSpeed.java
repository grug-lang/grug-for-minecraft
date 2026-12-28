package net.grug.minecraft.grug;

/** Runs a block's {@code break_speed} export on the speed the game worked out (#2439). */
public final class GrugBreakSpeed {
    /** The {@code BreakSpeedContext}, which is only valid while the export runs. */
    public static final class Context {
        double speed;
        final int harvestLevel;

        public Context(double speed, int harvestLevel) {
            this.speed = speed;
            this.harvestLevel = harvestLevel;
        }
    }

    private GrugBreakSpeed() {}

    /** The speed the export leaves, which is {@code speed} for a block without one. */
    @GrugGenerated("needs a grug block script, which only a game run has")
    public static double run(long blockFileId, Object player, double speed, int harvestLevel) {
        long exportFnId = Grug.getExportFnId("Block", "break_speed");
        if (exportFnId == Grug.INVALID_GRUG_EXPORT_FN_ID) return speed;
        Context context = new Context(speed, harvestLevel);
        GrugEntities.runBlockExport(
                blockFileId,
                blockHandle -> {
                    long contextId =
                            GrugEntities.addEntity(GrugEntityType.BreakSpeedContext, context);
                    try {
                        Grug.callExportFn(
                                blockHandle,
                                exportFnId,
                                contextId,
                                GrugEntities.addEntity(GrugEntityType.Player, player));
                    } finally {
                        GrugEntities.removeEntity(contextId);
                    }
                });
        return context.speed;
    }
}
