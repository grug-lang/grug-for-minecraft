package net.grug.minecraft.core;

/**
 * The CI world-ready deadline, shared by every loader's client.
 *
 * <p>Armed when the wait begins and enforced on every tick after, so a client that never receives
 * the world fails the run inside {@link #TIMEOUT_MILLIS} instead of sitting on the title screen
 * until the job's own run cap kills it. The leg's cap is a hang detector rather than a budget, so a
 * quiet hang spends twenty minutes of a runner for no verdict (#3151).
 *
 * <p>The deadline is armed when the wait begins, not when a player appears. The hang this replaces
 * armed its deadline only inside a {@code player != null} branch, so a client that started its
 * integrated server and loaded the world but never joined it never armed the deadline and never ran
 * the timeout: the leg waited for the cap. The timeout has to run on the ticks with no player too,
 * the way {@code GrugTestRunner.checkLevelReloadDeadline} does for a world reload (#2145).
 *
 * <p>Callers pass the clock, so the decision is a pure function of the values and the time and its
 * unit test covers every branch, including the playerless ticks that used to be skipped.
 */
public final class GrugCiWorldWait {

    /** How long to wait for the client to receive the world before failing the run. */
    public static final long TIMEOUT_MILLIS = 60000L;

    /** What the CI run should do on this tick. */
    public enum Decision {
        /** The world is not ready and the deadline has not passed: keep waiting. */
        KEEP_WAITING,
        /** The client has the world: start the tests. */
        START_TESTS,
        /** The deadline passed before the world arrived: fail the run. */
        FAIL_TIMEOUT
    }

    private boolean armed;
    private long startMillis;

    private GrugCiWorldWait() {}

    /** A fresh wait. The deadline arms on the first {@link #decide} call. */
    public static GrugCiWorldWait create() {
        return new GrugCiWorldWait();
    }

    /**
     * Decides this tick's action, arming the deadline on the first call so the clock starts when
     * the wait begins rather than when a player appears.
     *
     * @param worldReady whether the client has a player and the chunks a test builds in have
     *     arrived. A loader computes this with its own player and screen checks. It is false on the
     *     ticks with no player, and those ticks are exactly the ones the code this replaces
     *     skipped, which is the hang this class fixes.
     * @param nowMillis the current time, from the caller's clock
     */
    public Decision decide(boolean worldReady, long nowMillis) {
        if (!armed) {
            armed = true;
            startMillis = nowMillis;
        }
        if (worldReady) {
            return Decision.START_TESTS;
        }
        if (nowMillis - startMillis >= TIMEOUT_MILLIS) {
            return Decision.FAIL_TIMEOUT;
        }
        return Decision.KEEP_WAITING;
    }

    /** Milliseconds since the deadline armed, or 0 before the first {@link #decide} call. */
    public long elapsedMillis(long nowMillis) {
        return armed ? nowMillis - startMillis : 0L;
    }
}
