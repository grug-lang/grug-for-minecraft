package net.grug.minecraft.core;

/**
 * The recipe screen's transfer button, once, so the state it shows and the move it makes read the
 * same menu through the same rules (#867).
 *
 * <p>The client answers the button's state from its own copy of the menu, which is the mirror the
 * reference checks, and the move itself is made where the menu belongs: the server's own copy. In
 * singleplayer that is the integrated server, on a dedicated server the test player's menu, and on
 * a client joined to a grug server the message the server applies. A loader says which of those
 * applies through {@link ModLoaderAdapter#containerTransferPossible} and performs it through {@link
 * ModLoaderAdapter#containerTransfer}, so this class holds only the rules both sides share.
 */
public final class GrugRecipeTransferCalls {

    @net.grug.minecraft.grug.GrugGenerated("utility class: never instantiated")
    private GrugRecipeTransferCalls() {}

    /**
     * The reference's transfer error for the category's recipe and the menu open now, or {@link
     * GrugRecipeTransfer#NO_SERVER} when this loader cannot move it at all.
     */
    public static int state(ModLoaderAdapter adapter, int category, int recipe) {
        if (!adapter.containerTransferPossible()) {
            return GrugRecipeTransfer.NO_SERVER;
        }
        GrugRecipeTransfer.Info info = info(adapter, null, category);
        GrugRecipeTransfer.Slots slots = adapter.containerSlots(null);
        if (info == null || slots == null) {
            return GrugRecipeTransfer.INTERNAL;
        }
        return GrugRecipeTransfer.plan(adapter.recipeEntry(category, recipe), slots, info, true)
                .state;
    }

    /**
     * Moves the recipe into the menu of {@code player}, on the side that owns it, answering whether
     * the reference would have closed its recipe screen for it. The state is computed again from
     * that side's own menu, so a request whose inventory moved in between moves nothing rather than
     * moving a stale plan.
     */
    public static boolean performOnServer(
            ModLoaderAdapter adapter, Object player, int category, int recipe, boolean max) {
        // A joined client names both indices, so a pair the book does not hold moves nothing
        // rather than throwing on the server's thread.
        if (category < 0
                || category >= adapter.recipeCategoryCount()
                || recipe < 0
                || recipe >= adapter.recipeCount(category)) {
            return false;
        }
        // The handler is the one for the menu the slots come from, whatever screen a client
        // still shows.
        GrugRecipeTransfer.Info info =
                GrugRecipeTransfer.info(
                        adapter.containerMenuKind(player),
                        adapter.recipeCategoryReference(category));
        GrugRecipeTransfer.Slots slots = adapter.containerSlots(player);
        if (info == null || slots == null) {
            return false;
        }
        GrugRecipeTransfer.Plan plan =
                GrugRecipeTransfer.plan(adapter.recipeEntry(category, recipe), slots, info, true);
        if (plan.state != GrugRecipeTransfer.AVAILABLE) {
            return false;
        }
        // The slots are about to change and items may drop, so a settled answer is stale.
        GrugWorldRevision.bump();
        return GrugRecipeTransfer.apply(plan.ops, slots, info, max);
    }

    /**
     * The reference's handler for the category and the screen the player has open, or the menu when
     * the side has no screen to ask (a dedicated server): both name the same kind.
     */
    private static GrugRecipeTransfer.Info info(
            ModLoaderAdapter adapter, Object player, int category) {
        String kind = adapter.containerScreenKind();
        if (kind == null) {
            kind = adapter.containerMenuKind(player);
        }
        return GrugRecipeTransfer.info(kind, adapter.recipeCategoryReference(category));
    }
}
