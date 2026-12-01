package net.grug.minecraft.core;

/**
 * The world revision and screen revision a client last answered settled for, and the world revision
 * whose queued block changes were last flushed to it (#1086).
 *
 * <p>Every forwarded settle ask is a round trip that freezes the world for every player, and a test
 * that waits for the client to draw its edits asks once per tick. A settled answer therefore holds
 * until the world moves again, which is what {@link GrugWorldRevision} counts: the server answers
 * from here while its revision is the one the client answered, and asks the client again only after
 * a host function has changed the world.
 *
 * <p>The answer also holds only for the screen the client had when it answered, which is what the
 * control server's screen revision counts: opening, closing or replacing a screen changes what the
 * client's frames draw without moving the world, and a frame that drew a screen says nothing about
 * the world behind it, so the same world revision is a new question after any screen move (#2071).
 *
 * <p>The block changes are flushed once per revision too. A repeat ask at a revision whose changes
 * were already sent must not broadcast them again: a wait of N ticks would otherwise send every
 * queued change N times, and an early send is what a later test's client saw (#1078).
 *
 * <p>An unsettled answer is recorded too, so the next ask at the same revision is a fresh question
 * rather than a remembered "no": the client may have finished drawing between the two asks.
 */
final class GrugSettledRevision {
    private long revision = Long.MIN_VALUE;
    private long screen = Long.MIN_VALUE;
    private boolean settled;
    private long flushedRevision = Long.MIN_VALUE;

    /** Whether the client already answered settled at {@code revision} with {@code screen}. */
    boolean answeredSettled(long revision, long screen) {
        return settled && this.revision == revision && this.screen == screen;
    }

    /** Whether {@code revision}'s queued block changes have not been flushed yet. */
    boolean needsFlush(long revision) {
        return revision != flushedRevision;
    }

    /** Records that {@code revision}'s queued block changes were flushed. */
    void flushed(long revision) {
        flushedRevision = revision;
    }

    /**
     * Records the client's answer for {@code revision} and {@code screen}, which is what the next
     * ask compares.
     */
    void record(long revision, long screen, boolean settled) {
        this.revision = revision;
        this.screen = screen;
        this.settled = settled;
    }

    /** Forgets the answer and the flush, so a run that follows this one asks and sends again. */
    void forget() {
        settled = false;
        screen = Long.MIN_VALUE;
        flushedRevision = Long.MIN_VALUE;
    }
}
