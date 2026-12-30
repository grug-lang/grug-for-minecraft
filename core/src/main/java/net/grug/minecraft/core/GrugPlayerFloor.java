package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a dedicated server should hold a player whose own client says it is unsupported.
 *
 * <p>A server starts a run only once the joined player stands on the ground, but it learns whether
 * the player is supported from the client's movement packets, and a client can be wrong. While the
 * chunks under it are still arriving, the client falls through the terrain; the server then keeps
 * teleporting it back to a position a fraction of a block inside the ground, where the server's own
 * collision check accepts it because the box it tests is contracted by 0.0625. From there the
 * client's collision never reports support, so it never sends {@code onGround}, and the wait for a
 * joined player times out even though the client is in the world and has started the run (#1095).
 *
 * <p>The ground below the player is in the server's own world, so the server can hold the player on
 * it instead of trusting the client. The rule is a pure function of the blocks the server reads, so
 * its unit test covers the height a real run got stuck at (70.94899540560743 above ground whose top
 * is 71) as well as a landed player, one inside a two-block stack and one over the void.
 *
 * <p>The floor is the top of the block's <em>collision shape</em>, not its full cube: a slab at
 * y=70 stops a player at 70.5 and soul sand at 70.875, so reading the block's top instead would
 * lift a player standing on one by the missing part, and treating the whole block as solid would
 * reject a player whose feet are exactly on that shape (#1102).
 */
public final class GrugPlayerFloor {
    /**
     * How far from the floor the feet may be and still count as standing on it. The client's own
     * arithmetic is off by about a millionth, and the server accepts a fall of up to 0.0625 into
     * the ground, so this sits far below both and still rejects the 0.051 the run got stuck at.
     */
    public static final double TOLERANCE = 0.01;

    /**
     * The lowest and highest blocks the scan reads. Both bounds are outside every supported
     * version's build height, so a level that answers air there ends the scan rather than the
     * bound; the top one is also what stops a level that never answers air.
     */
    private static final int SCAN_BOTTOM = -256;

    /** The top of the upward scan, package-private so its unit test can name the cap. */
    static final int SCAN_TOP = 512;

    private GrugPlayerFloor() {}

    /** Reads one block position from a level, so the floor does not depend on a loader. */
    public interface BlockSource {
        /**
         * The top of the highest collision box at a block position that covers the given point,
         * measured above the block's own bottom, or {@link #NO_COLLISION} when no box there covers
         * it.
         *
         * <p>The point is the player's own column, because one block can hold more than one box: a
         * stair's lower step is half a block high and its upper one is a full block, so which of
         * them is the floor depends on where the player stands. Every collision box this answers
         * for starts at the block's bottom, so its top is all the floor needs.
         */
        double collisionTop(int x, int y, int z, double pointX, double pointZ);

        /**
         * The answer for a block with no collision box, such as air, a plant or a torch: it is not
         * a floor and a player can stand in it.
         */
        double NO_COLLISION = Double.NEGATIVE_INFINITY;
    }

    /**
     * The top of the collision column under the feet: the highest collision box at the player's
     * point in the first block at or below the feet that has one, and then the top of every block
     * directly above it that has one too, so a player inside a stack is put on top of the stack
     * rather than inside its next block.
     *
     * <p>The downward scan starts at {@link #SCAN_TOP} rather than at the feet when they are above
     * it: a grug test can set the feet a billion blocks up with {@code set_player_position}, and
     * the hold passes that height straight here, so reading every block down to the floor would
     * stall the tick for hours. Nothing above the top bound can hold the player.
     *
     * @return the top of that column, or {@link Double#NEGATIVE_INFINITY} when there is no
     *     collision box below the feet, so a player over the void is left where they are
     */
    public static double floorTop(BlockSource blocks, double x, double feetY, double z) {
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        int start = Math.min((int) Math.floor(feetY), SCAN_TOP);
        for (int y = start; y >= SCAN_BOTTOM; y--) {
            double top = blocks.collisionTop(blockX, y, blockZ, x, z);
            if (top == BlockSource.NO_COLLISION) {
                continue;
            }
            double floor = y + top;
            int above = y + 1;
            while (above <= SCAN_TOP) {
                double aboveTop = blocks.collisionTop(blockX, above, blockZ, x, z);
                if (aboveTop == BlockSource.NO_COLLISION) {
                    break;
                }
                floor = above + aboveTop;
                above++;
            }
            return floor;
        }
        return Double.NEGATIVE_INFINITY;
    }

    /**
     * Half the width of a player's collision box, a hair under it so a box that only touches the
     * next block does not count as resting on it.
     */
    private static final double FOOTPRINT = 0.2999;

    /**
     * How many steps {@link #restingFeet} samples across the box on each axis. The points are then
     * about 0.1 apart, closer than the width of a pane, so no support slips between them.
     */
    private static final int FOOTPRINT_STEPS = 6;

    /**
     * Where a player put at these feet comes to rest: the highest collision top under any sampled
     * point of their box, reading from the block the feet are in downwards, or the feet themselves
     * over the void. Feet sunk into a floor rest on its top rather than on whatever is under it.
     *
     * <p>A dedicated server holds a restored player where the teleport put them for as long as a
     * wait blocks its thread, while the joined client keeps ticking and falls. A position saved on
     * a block that the test then removed therefore never matches the client's camera, so the
     * restore asks how far the client would fall before it waits.
     */
    public static double restingFeet(BlockSource blocks, double x, double feetY, double z) {
        double rest = Double.NEGATIVE_INFINITY;
        for (int i = 0; i <= FOOTPRINT_STEPS; i++) {
            double pointX = x + FOOTPRINT * (2.0 * i / FOOTPRINT_STEPS - 1.0);
            for (int j = 0; j <= FOOTPRINT_STEPS; j++) {
                double pointZ = z + FOOTPRINT * (2.0 * j / FOOTPRINT_STEPS - 1.0);
                rest = Math.max(rest, surfaceBelow(blocks, pointX, feetY, pointZ));
            }
        }
        return rest == Double.NEGATIVE_INFINITY ? feetY : rest;
    }

    /**
     * The block columns a player at {@code x}, {@code z} overlaps, each as {@code {blockX,
     * blockZ}}. A player on a block edge rests on either side of it, and on a chunk edge those
     * sides are in two chunks, so a client that has to stand there needs them all (#3239).
     */
    public static List<int[]> footprintColumns(double x, double z) {
        List<int[]> columns = new ArrayList<>();
        int maxX = (int) Math.floor(x + FOOTPRINT);
        int maxZ = (int) Math.floor(z + FOOTPRINT);
        for (int blockX = (int) Math.floor(x - FOOTPRINT); blockX <= maxX; blockX++) {
            for (int blockZ = (int) Math.floor(z - FOOTPRINT); blockZ <= maxZ; blockZ++) {
                columns.add(new int[] {blockX, blockZ});
            }
        }
        return columns;
    }

    private static double surfaceBelow(BlockSource blocks, double x, double feetY, double z) {
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        for (int y = Math.min((int) Math.floor(feetY), SCAN_TOP); y >= SCAN_BOTTOM; y--) {
            double top = blocks.collisionTop(blockX, y, blockZ, x, z);
            if (top != BlockSource.NO_COLLISION) {
                return y + top;
            }
        }
        return Double.NEGATIVE_INFINITY;
    }

    /**
     * Whether the feet are below the floor, which is when the server puts the player back on it. A
     * player exactly on it, or a millionth above it, is left alone so the hold cannot fight the
     * client's own position.
     */
    public static boolean below(double feetY, double floorTop) {
        return feetY < floorTop;
    }

    /**
     * The height a room is built around while a server holds the player at {@code heldFeetY}: never
     * below it. The room's stand block goes in the block under this height, and the hold keeps the
     * feet at the held height once they are more than a quarter block under it, so a build anchored
     * at feet a fraction under the held height put the stand block a block too low and left the
     * player hovering above it, which the game's own floating check kicks after 4 s (#1068).
     */
    public static double buildAnchor(double feetY, double heldFeetY) {
        return Math.max(feetY, heldFeetY);
    }

    /**
     * How far the player may be from the held pose on any axis before the hold puts them back. It
     * absorbs only the arithmetic noise between the server's decimal pose and the client's single
     * precision eye (5e-9 on y), not a drift: a quarter block of sag or a push of 0.4 on x and z
     * moved the joined a1 client's camera, and a capture pins its eye to wherever the camera was
     * (#1613).
     */
    public static final double HELD_POSE_EPSILON = 1.0e-6;

    /**
     * Whether the player is off the pose the test commanded on any of the three axes. A held axis
     * that is NaN has no pose yet and is never off it.
     */
    public static boolean offHeldPose(
            double heldX, double heldY, double heldZ, double x, double y, double z) {
        return off(heldX, x) || off(heldY, y) || off(heldZ, z);
    }

    private static boolean off(double held, double actual) {
        return !Double.isNaN(held) && Math.abs(actual - held) > HELD_POSE_EPSILON;
    }

    /**
     * Whether the feet are on the floor, within {@link #TOLERANCE}. A player below it is inside the
     * ground and one above it is still falling, and neither may start a run.
     */
    public static boolean standsOn(double feetY, double floorTop) {
        return Math.abs(feetY - floorTop) <= TOLERANCE;
    }

    /**
     * Whether a dedicated server may start a run with the feet here: the server's own world has a
     * floor under them and they are on it, and they are not inside a block.
     *
     * <p>{@code onGround} alone is not enough. The server copies it from the client's movement
     * packets, and a client that fell through the terrain while its chunks were arriving reports a
     * position a fraction of a block inside the ground, which the server accepts because the box
     * its collision check tests is contracted by 0.0625. From there the client's own collision
     * never reports support, so the value stays false and the wait for a joined player times out
     * with the client in the world and the run already started (#1095). The floor is the server's
     * own, so standing on it is enough, and a feet position inside a block's shape is never
     * accepted, so the room is never built around a player the ground has swallowed (#1136).
     *
     * <p>Every dedicated-server loader asks this one function, so the rule cannot drift between
     * them the way five copies of it could.
     */
    public static boolean mayStart(
            BlockSource blocks, double x, double feetY, double z, boolean onGround) {
        return !insideABlock(blocks, x, feetY, z)
                && (onGround || standsOn(feetY, floorTop(blocks, x, feetY, z)));
    }

    /**
     * Whether the feet are inside a block's collision shape, which is never a state a test may
     * start in: the room would be built around the wrong height and a forwarded capture would see
     * the inside of the block. A player standing on a shape's top is not inside it, within the same
     * {@link #TOLERANCE} that {@link #standsOn} uses, so a slab's top at 70.5 is stood on and not
     * fallen through.
     */
    public static boolean insideABlock(BlockSource blocks, double x, double feetY, double z) {
        int blockY = (int) Math.floor(feetY);
        double top = blocks.collisionTop((int) Math.floor(x), blockY, (int) Math.floor(z), x, z);
        return top != BlockSource.NO_COLLISION && feetY < blockY + top - TOLERANCE;
    }

    /**
     * Whether the block the feet are in has a collision shape under the point {@code x}, {@code z}:
     * a slab or a full cube does, and a plant, a torch, water or air does not.
     */
    public static boolean hasCollisionAt(BlockSource blocks, double x, double feetY, double z) {
        return blocks.collisionTop(
                        (int) Math.floor(x), (int) Math.floor(feetY), (int) Math.floor(z), x, z)
                != BlockSource.NO_COLLISION;
    }

    /** The minimum gap between two reports of the floor hold, in milliseconds. */
    static final long HOLD_REPORT_INTERVAL_MILLIS = 5000;

    /**
     * Whether the floor hold says so now: on its first hold, and then at most once per {@link
     * #HOLD_REPORT_INTERVAL_MILLIS}. {@code holds} counts this hold already.
     */
    public static boolean holdReportDue(long holds, long nowMillis, long lastReportMillis) {
        return holds == 1 || nowMillis - lastReportMillis >= HOLD_REPORT_INTERVAL_MILLIS;
    }

    /** The line the floor hold prints when it puts a player back on the floor. */
    public static String holdMessage(double floorTop, double feetY) {
        return "[GRUG CI] holding the test player on the floor at "
                + floorTop
                + ", up from "
                + feetY
                + " (inside the ground)";
    }

    /**
     * The count of holds a run made and when it last said so, which is all a loader's floor hold
     * keeps besides the teleport. The loaders call {@link #record} from the one arm that moves the
     * player and {@link #printSummary} from the stop, so neither the throttle nor the totals live
     * in a class the gate cannot count.
     */
    public static final class HoldLog {
        private long holds;
        private long lastReportMillis;

        /**
         * Counts one hold and prints its line to {@code out} on the first one and then at most once
         * per {@link #HOLD_REPORT_INTERVAL_MILLIS}.
         */
        public void record(java.io.PrintStream out, double floorTop, double feetY, long nowMillis) {
            holds++;
            if (holdReportDue(holds, nowMillis, lastReportMillis)) {
                lastReportMillis = nowMillis;
                out.println(holdMessage(floorTop, feetY));
            }
        }

        /** How many holds were counted. */
        public long holds() {
            return holds;
        }

        /** Prints how often the player was held, and nothing when they never were. */
        public void printSummary(java.io.PrintStream out) {
            if (holds > 0) {
                out.println("[GRUG CI] The test player was held on the floor " + holds + " times.");
            }
        }
    }

    /** The line a run prints when it puts the player back at the height the run started at. */
    public static String startHeightMessage(double holdY, double feetY) {
        return "[GRUG CI] holding the test player at " + holdY + ", back from " + feetY;
    }

    /**
     * The count, the throttle and the text of the start-height hold (#1134), apart from the floor
     * hold's {@link HoldLog}: it prints its first correction and then at most one per {@link
     * #HOLD_REPORT_INTERVAL_MILLIS}, and {@link #printSummary} says how often it ran.
     */
    public static final class StartHoldLog {
        private long holds;
        private long lastReportMillis;

        /** Counts one correction and prints its line to {@code out} when it is due. */
        public void record(java.io.PrintStream out, double holdY, double feetY, long nowMillis) {
            holds++;
            if (holdReportDue(holds, nowMillis, lastReportMillis)) {
                lastReportMillis = nowMillis;
                out.println(startHeightMessage(holdY, feetY));
            }
        }

        /** Prints how often the player was corrected, and nothing when they never were. */
        public void printSummary(java.io.PrintStream out) {
            if (holds > 0) {
                out.println(
                        "[GRUG CI] The test player was held at their start height "
                                + holds
                                + " times.");
            }
        }
    }
}
