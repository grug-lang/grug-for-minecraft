package net.grug.minecraft.grug;

/**
 * The forward and up directions of a grug block entity (#2439), numbered as the game numbers a
 * block's faces: 0 down, 1 up, 2 north, 3 south, 4 west, 5 east. Both are saved as one number, with
 * 0 for a block entity that was never oriented, which faces south with its top up.
 */
final class GrugOrientation {
    /** The saved number the orientation is kept under. */
    static final String KEY = "grug:orientation";

    private static final int DOWN = 0;
    private static final int UP = 1;
    private static final int SOUTH = 3;

    /** The side a horizontal look of 0 (south), 1, 2 and 3 quarter turns faces away from. */
    private static final int[] TOWARDS_PLAYER = {2, 5, 3, 4};

    @GrugGenerated("utility class: never instantiated")
    private GrugOrientation() {}

    static double pack(int forward, int up) {
        return forward * 6 + up + 1;
    }

    static int forward(double saved) {
        return saved == 0 ? SOUTH : ((int) saved - 1) / 6;
    }

    static int up(double saved) {
        return saved == 0 ? UP : ((int) saved - 1) % 6;
    }

    /** Why the two cannot be a front and a top, or null when they can. */
    static String problem(double forward, double up) {
        if (!isDirection(forward) || !isDirection(up) || (int) forward / 2 == (int) up / 2) {
            return "forward and up have to be two directions from 0 to 5 on different axes, and"
                    + " were "
                    + forward
                    + " and "
                    + up
                    + ".";
        }
        return null;
    }

    static boolean isDirection(double value) {
        return value >= 0 && value <= 5 && value == Math.floor(value);
    }

    /**
     * The saved number of a block entity placed by a player: it faces the player, and a look past
     * 65 degrees up or down tips it over.
     */
    static double facingPlayer(double yaw, double pitch) {
        int forward = TOWARDS_PLAYER[(int) Math.floor(yaw * 4.0 / 360.0 + 0.5) & 3];
        if (pitch > 65) {
            return pack(UP, forward ^ 1);
        }
        if (pitch < -65) {
            return pack(DOWN, forward ^ 1);
        }
        return pack(forward, UP);
    }

    /** The direction after a quarter turn about {@code axis}, counter-clockwise from its end. */
    static int turned(int direction, int axis) {
        if (direction / 2 == axis / 2) {
            return direction;
        }
        int[] a = GrugQuad.normal(axis);
        int[] v = GrugQuad.normal(direction);
        int[] cross = {
            a[1] * v[2] - a[2] * v[1], a[2] * v[0] - a[0] * v[2], a[0] * v[1] - a[1] * v[0]
        };
        return GrugQuad.sideOf(cross);
    }

    /**
     * The quarter turns about x, y and z that carry a model whose front is south and top is up to
     * the given front and top, as {@link GrugQuad#turned} takes them.
     */
    static int[] quarterTurns(int forward, int up) {
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                for (int z = 0; z < 4; z++) {
                    if (GrugQuad.turnedSide(SOUTH, x, y, z) == forward
                            && GrugQuad.turnedSide(UP, x, y, z) == up) {
                        return new int[] {x, y, z};
                    }
                }
            }
        }
        throw new IllegalArgumentException("No turn carries south to " + forward + " with " + up);
    }
}
