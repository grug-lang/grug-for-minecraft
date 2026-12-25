package net.grug.minecraft.grug;

/**
 * Runs a block's {@code use} export for a loader and says whether the block consumed the click, and
 * decides whether the held item's own use follows a click the block passed on.
 *
 * <p>A {@code use} export returns nothing, so a block that has the export has handled the click
 * unless it calls {@code ctx.decline_use()}, which leaves the click to the game as if the block had
 * no {@code use} export, so the held item is used or placed as usual.
 */
public final class GrugBlockUse {
    /**
     * The context the open {@code use()} call was passed, which is what the context's methods check
     * before they act. A new one is made for every call and cleared when it returns, so a context
     * saved in a member variable and used in a later click is refused.
     */
    public static final class Context {
        private final Object player;

        private final BlockPos pos;

        @GrugGenerated("marker: only a use call makes one")
        private Context(Object player, BlockPos pos) {
            this.player = player;
            this.pos = pos;
        }

        /** The clicked block. */
        BlockPos pos() {
            return pos;
        }

        /** The player the click was made by, whose hand the context may change. */
        Object player() {
            return player;
        }
    }

    private static boolean declined = false;
    private static Context context = null;
    private static boolean clientPrediction = false;

    private static int forcedFace = -1;

    private GrugBlockUse() {}

    /** The face a part placement gives the call it makes, or -1 to read it from the crosshair. */
    static int forcedFace() {
        return forcedFace;
    }

    /** Sets the face of the next calls, and -1 afterwards. */
    public static void forceFace(int face) {
        forcedFace = face;
    }

    /** The context of the {@code use()} call that is open right now, or null between calls. */
    public static Context context() {
        return context;
    }

    /** Opens the context of one {@code use()} call, which is whose hand the click may change. */
    static Context openContext(Object player) {
        return openContext(player, null);
    }

    static Context openContext(Object player, BlockPos pos) {
        context = new Context(player, pos);
        return context;
    }

    /** Closes it again, so a saved context no longer matches. */
    static void closeContext() {
        context = null;
    }

    /** Called by the {@code BlockUseContext.decline_use} host function. */
    static void decline() {
        declined = true;
    }

    /**
     * Whether the open {@code use()} call is the client's prediction of a click it is about to
     * send, rather than the server's own run of that click. A loader that answers a test's hand
     * read from its integrated server's copy must not do so here: the prediction changes only the
     * client's own copy, exactly as the loaders that never mapped it did (#1919).
     */
    public static boolean inClientPrediction() {
        return clientPrediction;
    }

    /**
     * Whether the held item's own use follows a right-click on a block, which is the second half of
     * the game's click: the item is used only when the block passed the click on, and only when the
     * hand still holds something (#1919).
     *
     * <p>The two facts are passed in rather than combined by the loader, so the rule is unit-tested
     * across every combination and no loader carries a branch that only a click with an empty hand
     * meets.
     */
    public static boolean heldItemUseFollows(boolean blockPassed, boolean holdingItem) {
        return blockPassed && holdingItem;
    }

    /** Whether the block consumed the click: it has a {@code use} export and did not decline. */
    public static boolean use(
            long blockHandle, long worldId, double x, double y, double z, long playerId) {
        return run(blockHandle, worldId, x, y, z, playerId, false);
    }

    /**
     * Runs one {@code use()} export as the client's prediction of the click it is about to send,
     * which is what the client calls before it hands the click to the game.
     */
    public static boolean useAsClientPrediction(
            long blockHandle, long worldId, double x, double y, double z, long playerId) {
        return run(blockHandle, worldId, x, y, z, playerId, true);
    }

    private static boolean run(
            long blockHandle,
            long worldId,
            double x,
            double y,
            double z,
            long playerId,
            boolean prediction) {
        declined = false;
        clientPrediction = prediction;
        // The loaders add the player the click was made by just before the call, so the id roots
        // the object the context answers a held-item change with.
        GrugObject playerObject = GrugEntities.entityData.get(playerId);
        Object player = playerObject == null ? null : playerObject.object;
        long contextHandle =
                GrugEntities.addEntity(
                        GrugEntityType.BlockUseContext,
                        openContext(
                                player,
                                new BlockPos(
                                        (int) Math.floor(x),
                                        (int) Math.floor(y),
                                        (int) Math.floor(z))));
        try {
            boolean handled =
                    ExportFns.Block_use(blockHandle, contextHandle, worldId, x, y, z, playerId);
            return handled && !declined;
        } finally {
            GrugEntities.removeEntity(contextHandle);
            closeContext();
            clientPrediction = false;
        }
    }
}
