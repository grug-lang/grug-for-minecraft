package net.grug.minecraft.core;

/**
 * Where a client holds its player while a test runs, so a capture is drawn from the pose the room
 * was built around (#1580).
 *
 * <p>The snap puts the player at the centre of their block once, at the start of a test. Nothing
 * held them there afterwards, so whatever moves a player moved the camera: the mobcap test fills
 * the world with 200 mobs of a category, which crowd the player (entity pushes) and hit them
 * (knockback), and the a1 client's camera left the snap by 0.1 to 0.5 blocks and jumped in an arc
 * within a second of the fill. A texture drawn 0.5 blocks away lands on other pixels, so the dark
 * stone of a golden moved by one to three pixels from one run to the next while the text stayed
 * identical. A client that captures through a forwarded request already pins its player at the eye
 * every tick; this is the same pin for the tests that run in the client's own process.
 *
 * <p>The target is the pose the snap wrote, read back from the player rather than recomputed, so
 * the pin writes the client's own arithmetic. A test that moves the player on purpose ({@code
 * set_player_position}) moves the target with them, height included. The loader asks {@link
 * #target} on every client tick and, when it answers, writes the pose and zeroes the velocity.
 *
 * <p>The height is the feet the snap found, so gravity, a mob's push or a knockback cannot decide
 * where a capture's camera stands by the tick it is drawn. It is not the floor top under the
 * player: the dedicated run's own hold puts a player back on that floor only once they sink below
 * it and never drops a player who is above it, so the height both legs already stand at is the one
 * the player had when the snap ran, and reading the floor here moved every older loader's captures
 * two rows (run 47960405705). A move carries the feet it names, so a test that builds a platform
 * and moves the player onto it keeps the platform's top.
 *
 * <p>Volatile because the runner sets it from the thread that runs the test and a loader reads it
 * on the client tick, which may be another thread.
 */
public final class GrugTestPlayerPin {
    private static volatile Pose target = null;

    private GrugTestPlayerPin() {}

    /**
     * A held position. The {@code y} is the feet height the hold writes, so a test that moves the
     * player up or onto a platform keeps the height its move named, or NaN for {@link #holdColumn},
     * which leaves the height alone.
     */
    public static final class Pose {
        public final double x;
        public final double y;
        public final double z;

        private Pose(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** Holds the player at this feet position from the next client tick until {@link #release}. */
    public static void hold(double x, double y, double z) {
        target = new Pose(x, y, z);
    }

    /**
     * Holds x and z alone, with a {@link Pose#y} that is NaN, so the height stays with the client's
     * own physics. A joined client holds this: a mob's push is horizontal, and a test may remove
     * the block under its player and expect them to fall (#3294).
     */
    public static void holdColumn(double x, double z) {
        target = new Pose(x, Double.NaN, z);
    }

    /**
     * A test moved the player on purpose, so the held position moves with them, height included;
     * with nothing held it holds nothing.
     */
    public static void retarget(double x, double y, double z) {
        if (target != null) {
            target = new Pose(x, y, z);
        }
    }

    /**
     * What a client tick holds its player at: the held pose, or null when no test holds one or the
     * client has no player yet (the title screen, a world still loading).
     */
    public static Pose poseFor(boolean hasPlayer) {
        return hasPlayer ? target : null;
    }

    /**
     * Whether a client's tick tail zeroes the camera tilt and walk bob of the player it holds: the
     * game derives both from a falling player, and a held player is airborne by the end of a tick.
     *
     * <p>The head-of-tick write zeroes the velocity and the world's physics then applies gravity,
     * so a held player is still falling when the tick ends. Alpha and Beta set the camera's tilt to
     * {@code atan(-velocityY * 0.2) * 15}, 0.235 degrees, which draws the world two pixels lower
     * than the client-only golden's grounded player; 1.2.5 eases its camera pitch toward the same
     * value, and its walk bob is a function of the distance the falling player covers. The tilt was
     * written back to zero for a joined capture alone (#1213), and a client-only run has no pending
     * capture, so the pin's own hold is the other reason a tick tail levels the view (#2415).
     *
     * <p>An ordinary player is never touched: neither a joined capture nor a test pin holds one.
     * Pure over the two facts the loader reads and the pin's own answer, so its unit test covers
     * every combination and no loader carries a branch a run has to happen to reach.
     *
     * @param capturePinned whether this client has a joined capture pending at an eye
     * @param playerPresent whether the client has a player yet
     */
    public static boolean levelsTilt(boolean capturePinned, boolean playerPresent) {
        return playerPresent && (capturePinned || target != null);
    }

    /** The test ended, so the player is free to move and be restored. */
    public static void release() {
        target = null;
    }

    /** The pose to hold the player at this tick, or null when no test holds them. */
    public static Pose target() {
        return target;
    }
}
