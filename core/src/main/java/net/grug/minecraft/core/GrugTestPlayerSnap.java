package net.grug.minecraft.core;

/**
 * Where the test runner puts the player before every test.
 *
 * <p>The runner snaps the player to the centre of the block they stand in and levels their view
 * before the room is built, so every test starts with its player in a known place and looking the
 * same way, whatever the previous test left behind. The snap stays inside the player's own block,
 * and therefore inside the chunk already loaded and lit around them, because moving into a chunk
 * that is not lit yet crashes Alpha. See #609.
 *
 * <p>Both sides snap, but not the same player: a client moves its own local player, while a
 * dedicated server moves its copy of the joined player and lets the teleport packet carry the
 * joined client's camera and view with it. The levelling therefore reaches a joined client as a
 * rotation in that packet rather than as a local write. A server that skipped its half built its
 * room from wherever the client happened to stand, off the block grid a capture is framed against
 * (#1161).
 *
 * <p>Each side saves what it found before it moves the player and puts it back when the test ends,
 * so a test that moved the player, including one that failed, leaves the next test the same player
 * it inherited. A client keeps that state in its adapter, beside its own player; a dedicated server
 * keeps it in {@link ServerSave}, because the adapter's half of the restore has no player object to
 * save into when the snap runs.
 *
 * <p>The arithmetic and the server's saved state live here rather than in each loader so the five
 * adapters cannot drift apart, and so a unit test can reach them without a game.
 */
public final class GrugTestPlayerSnap {
    private GrugTestPlayerSnap() {}

    /**
     * The coordinate the player is snapped to on one horizontal axis: the middle of the block they
     * stand in, so the room, the origin and a capture agree on where the player is.
     */
    public static double blockCentre(double coordinate) {
        return Math.floor(coordinate) + 0.5;
    }

    /**
     * Where a run's first test found a singleplayer client's player, which every later test of the
     * run starts from. The game can leave the player a block away after a test has put them back,
     * and the same room drawn at another absolute position differs by a pixel from its golden
     * (#3288).
     */
    public static final class RunStart {
        private boolean known;
        private double x;
        private double y;
        private double z;

        /**
         * The position to save, snap to and restore, as x, y and z: the first one this run was
         * given. A later position that is not that one is reported, because the test before this
         * one is what moved the player.
         */
        public double[] pin(double foundX, double foundY, double foundZ) {
            if (!known) {
                known = true;
                x = foundX;
                y = foundY;
                z = foundZ;
            } else if (foundX != x || foundY != y || foundZ != z) {
                System.out.println(
                        "[GRUG CI] the test player was at "
                                + foundX
                                + ", "
                                + foundY
                                + ", "
                                + foundZ
                                + ", starting the test at "
                                + x
                                + ", "
                                + y
                                + ", "
                                + z);
            }
            return new double[] {x, y, z};
        }

        /** Forgets the start, so the next run begins where its player then stands. */
        public void forget() {
            known = false;
        }
    }

    /**
     * A dedicated server's copy of the test player as they were before the snap, so the server can
     * put them back after the test.
     *
     * <p>It holds what the snap writes as well as what it found, so every loader's server half asks
     * the same object for both and the values cannot drift apart: the centre of the saved block on
     * x and z, the saved or held height, a level view, and the dimension the player was in. The
     * dimension is kept because a test that ends outside the one it started in would otherwise be
     * put back at the start's coordinates inside the wrong level, and the next test's room would be
     * built there (#2302).
     */
    public static final class ServerSave {
        private final boolean fixedStart;
        private final double startX;
        private final double startZ;
        private boolean saved;
        private Object owner;
        private double x;
        private double y;
        private double z;
        private float yaw;
        private float pitch;
        private String dimension;
        private boolean heightHeld;
        private double heldY;

        /** A save whose snap goes to the centre of the block the player was found in. */
        public ServerSave() {
            this.fixedStart = false;
            this.startX = 0;
            this.startZ = 0;
        }

        /**
         * A save whose snap always goes to the save's start, {@code startX} and {@code startZ}, the
         * block centre the singleplayer client's runs begin at. A joined client reports its own
         * position, which drifts by a block or more between tests, and the renderer's single
         * precision arithmetic draws the same room differently at another absolute position, so a
         * dedicated leg's captures differed from a singleplayer golden in one to seven pixels
         * (#1550).
         */
        public ServerSave(double startX, double startZ) {
            this.fixedStart = true;
            this.startX = blockCentre(startX);
            this.startZ = blockCentre(startZ);
        }

        /**
         * Makes every later {@link #save} keep {@code feetY}, rounded to a millionth, as the
         * player's height, so both the snap and the restore put the player there. A server that
         * does not hold its player's height every tick calls this as its run starts: a player who
         * dropped onto a lower floor during one test would otherwise start every later test there,
         * and the same room drawn at another absolute height differs by a pixel from its golden
         * (#3216).
         */
        public void holdHeight(double feetY) {
            this.heightHeld = true;
            this.heldY = GrugServerRunArms.roundedHeight(feetY);
            System.out.println("[GRUG CI] every test starts at feet " + heldY);
        }

        /**
         * Saves the player as the game reports them, before the snap moves them. {@code owner} is
         * the player object the values belong to, compared by reference in {@link #claimRestore},
         * so the saved position is never put on another player (#1308). {@code dimension} is the
         * key {@link net.grug.minecraft.grug.GrugLevelKey} gives the level the player is in, which
         * the restore travels back to before it puts the position back (#2302). Once {@link
         * #holdHeight} was called, the held height is saved instead of {@code y}, and a height that
         * was off it is reported, because the test before this one is what moved the player.
         */
        public void save(
                Object owner,
                double x,
                double y,
                double z,
                float yaw,
                float pitch,
                String dimension) {
            this.owner = owner;
            this.x = x;
            if (heightHeld && Math.abs(y - heldY) > GrugPlayerFloor.TOLERANCE) {
                System.out.println(
                        "[GRUG CI] the test player was at feet "
                                + y
                                + ", starting the test at "
                                + heldY);
            }
            this.y = heightHeld ? heldY : y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.dimension = dimension;
            this.saved = true;
        }

        /**
         * Whether a snap happened since the last restore, so a restore before any snap is a no-op.
         */
        public boolean isSaved() {
            return saved;
        }

        /**
         * Whether {@code player} may take the saved state back. A restore with nothing saved is
         * refused and changes nothing. A restore for any other player than the one saved, or for
         * none because the owner just left, is refused and discards the snapshot, so the owner's
         * position and view are never applied to a player who fell in as the fallback (#1308).
         */
        public boolean claimRestore(Object player) {
            if (!saved) {
                return false;
            }
            if (player == null || player != owner) {
                clear();
                return false;
            }
            return true;
        }

        /**
         * The x the snap writes: the start's, or the centre of the block the player was saved in.
         */
        public double snappedX() {
            return fixedStart ? startX : blockCentre(x);
        }

        /**
         * The y the snap writes: the saved height, which is the held one after {@link #holdHeight}.
         */
        public double snappedY() {
            return y;
        }

        /** The z the snap writes: the centre of the block the player was saved in. */
        public double snappedZ() {
            return fixedStart ? startZ : blockCentre(z);
        }

        /**
         * The yaw the snap writes, level like a client's half, so every loader frames a fixture
         * alike.
         */
        public float snappedYaw() {
            return 0.0F;
        }

        /**
         * The pitch the snap writes, level like a client's half, so every loader frames a fixture
         * alike.
         */
        public float snappedPitch() {
            return 0.0F;
        }

        /** The x the restore writes: exactly where the player stood before the snap. */
        public double savedX() {
            return x;
        }

        /**
         * The y the restore writes: the height the player stood at before the snap, or the held
         * one.
         */
        public double savedY() {
            return y;
        }

        /** The z the restore writes: exactly where the player stood before the snap. */
        public double savedZ() {
            return z;
        }

        /** The yaw the restore writes: exactly the view the player had before the snap. */
        public float savedYaw() {
            return yaw;
        }

        /** The pitch the restore writes: exactly the view the player had before the snap. */
        public float savedPitch() {
            return pitch;
        }

        /**
         * The dimension key the restore travels back to before it writes the position, or null when
         * the snapshot holds none. A test that ends in another dimension is put back in the one it
         * started in, which is what the next test's room is built in (#2302).
         */
        public String savedDimension() {
            return dimension;
        }

        /** Forgets the saved state, so the next restore is a no-op until another snap saves it. */
        public void clear() {
            this.saved = false;
            this.owner = null;
            this.dimension = null;
        }
    }
}
