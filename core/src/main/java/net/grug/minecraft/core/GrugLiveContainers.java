package net.grug.minecraft.core;

import net.grug.minecraft.grug.GrugGenerated;

import java.util.function.Supplier;

/**
 * The container a screen or menu reads at the moment it draws a bar, which is the block entity that
 * stands at the screen's position now, or the container it opened on when that position holds
 * nothing of the expected kind (#3037).
 *
 * <p>The decision lives here, as a pure function of the lookup, so every loader's screen asks the
 * same question and the answer is measured without a game. A loader therefore has no branch of its
 * own: it looks the position up, hands over what it found, and draws whatever comes back.
 */
public final class GrugLiveContainers {

    @GrugGenerated("utility class: never instantiated")
    private GrugLiveContainers() {}

    /**
     * {@code lookup}'s answer when it is a {@code type}, else {@code fallback}.
     *
     * <p>{@code world} is the world the lookup reads through, or null when the screen was built
     * without one, as a loader's own unit test does: there is no position to look up then, and the
     * fallback is the only thing the screen can draw.
     *
     * <p>The fallback also covers the two moments the position has nothing of the expected kind:
     * the open packet can reach a client before the block update that places the block, and a block
     * a screen was opened on can be broken. In both the screen keeps drawing the container it
     * opened on, which is what that container's slots are filled from.
     */
    public static <T> T liveOr(Object world, Supplier<?> lookup, Class<T> type, T fallback) {
        if (world == null) {
            return fallback;
        }
        Object live = lookup.get();
        return type.isInstance(live) ? type.cast(live) : fallback;
    }
}
