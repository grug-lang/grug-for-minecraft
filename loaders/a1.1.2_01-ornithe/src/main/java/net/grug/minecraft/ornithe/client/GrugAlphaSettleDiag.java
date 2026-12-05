package net.grug.minecraft.ornithe.client;

/**
 * The counters a settle diagnostic for #2203 reads, filled by the frame hook and by the force pass.
 *
 * <p>The a1 installed leg fails a settle wait that never comes true, and the answer to which arm of
 * {@code GrugRenderSettle.settledNow} stays false is decided by what the frames saw. The force pass
 * runs inside a mixin, which cannot reach the adapter instance, so its counters live here and the
 * adapter reads them once a second while a wait is unresolved. This class is diagnostic only and
 * goes away with the branch.
 */
public final class GrugAlphaSettleDiag {
    /** How many frames ran the force pass since the adapter last logged. */
    public static long forceRuns;

    /** How many dirty chunks those passes compiled, summed. */
    public static long forceCompiled;

    /** The dirty chunk list's size before the last force pass. */
    public static int lastForceBefore;

    /** The dirty chunk list's size after the last force pass. */
    public static int lastForceAfter;

    private GrugAlphaSettleDiag() {}

    /** One force pass over the renderer's dirty chunk list. */
    public static void forcePass(int dirtyBefore, int dirtyAfter) {
        forceRuns++;
        forceCompiled += Math.max(0, dirtyBefore - dirtyAfter);
        lastForceBefore = dirtyBefore;
        lastForceAfter = dirtyAfter;
    }

    /** Forgets every count, so one log line describes the frames since the line before it. */
    public static void resetCounters() {
        forceRuns = 0;
        forceCompiled = 0;
    }
}
