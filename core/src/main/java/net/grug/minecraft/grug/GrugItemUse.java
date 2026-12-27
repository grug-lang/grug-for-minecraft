package net.grug.minecraft.grug;

/**
 * Runs an item's {@code use} export for a loader and says whether the item had one, which is what
 * makes the click the item's own rather than the game's (#2439).
 */
public final class GrugItemUse {
    /** The context one open {@code use()} call was passed. */
    public static final class Context {
        private final Object level;
        private final Object player;
        private final BlockPos pos;
        private final int face;

        private Context(Object level, Object player, BlockPos pos, int face) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.face = face;
        }

        Object level() {
            return level;
        }

        Object player() {
            return player;
        }

        /** The block the click hit, or null for a click at the air. */
        BlockPos pos() {
            return pos;
        }

        /** The face of that block, or -1 for a click at the air. */
        int face() {
            return face;
        }
    }

    private static Context context = null;

    private GrugItemUse() {}

    /** The context of the {@code use()} call that is open right now, or null between calls. */
    static Context context() {
        return context;
    }

    static Context openContext(Object level, Object player, BlockPos pos, int face) {
        context = new Context(level, player, pos, face);
        return context;
    }

    static void closeContext() {
        context = null;
    }

    /** A right-click on a block with the item in hand. */
    @GrugGenerated("needs a grug item script, which only a game run has")
    public static boolean useOnBlock(
            long itemFileId,
            Object level,
            Object player,
            Object stack,
            int x,
            int y,
            int z,
            int face) {
        return run(itemFileId, level, player, stack, new BlockPos(x, y, z), face);
    }

    /** A right-click at the air with the item in hand. */
    @GrugGenerated("needs a grug item script, which only a game run has")
    public static boolean useInAir(long itemFileId, Object level, Object player, Object stack) {
        return run(itemFileId, level, player, stack, null, -1);
    }

    /** Runs the item's {@code hit_entity} export, after the hit's own damage. */
    @GrugGenerated("needs a grug item script, which only a game run has")
    public static void hit(
            long itemFileId, Object level, Object target, Object player, Object stack) {
        long itemHandle = Grug.createEntity(itemFileId);
        if (itemHandle == 0) return;
        try {
            ExportFns.Item_hit_entity(
                    itemHandle,
                    GrugEntities.addEntity(GrugEntityType.Level, level),
                    GrugEntities.addEntity(GrugEntityType.Entity, target),
                    GrugEntities.addEntity(GrugEntityType.Player, player),
                    GrugEntities.addEntity(GrugEntityType.ItemStack, stack));
        } finally {
            Grug.destroyEntity(itemHandle);
        }
    }

    @GrugGenerated("needs a grug item script, which only a game run has")
    private static boolean run(
            long itemFileId, Object level, Object player, Object stack, BlockPos pos, int face) {
        long itemHandle = Grug.createEntity(itemFileId);
        if (itemHandle == 0) return false;
        long contextHandle =
                GrugEntities.addEntity(
                        GrugEntityType.ItemUseContext, openContext(level, player, pos, face));
        long playerId = GrugEntities.addEntity(GrugEntityType.Player, player);
        long stackId = GrugEntities.addEntity(GrugEntityType.ItemStack, stack);
        try {
            return ExportFns.Item_use(itemHandle, contextHandle, playerId, stackId);
        } finally {
            GrugEntities.removeEntity(contextHandle);
            closeContext();
            Grug.destroyEntity(itemHandle);
        }
    }
}
