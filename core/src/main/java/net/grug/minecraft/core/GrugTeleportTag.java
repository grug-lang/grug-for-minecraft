package net.grug.minecraft.core;

/**
 * Makes each {@code set_player_position} and restore teleport of a dedicated server's joined player
 * name a position no other one did (#3304). The snap before a test is left exact, because tests
 * stand the player on exact cuts such as a placed block's 45 degree facing boundary.
 *
 * <p>Alpha, Beta, 1.2.5 and 1.7.10 confirm a teleport with no id: the server ignores the client's
 * moves until one names exactly the teleport's target, and takes every later one as the player's
 * own movement. The runner teleports to the same positions again and again, so the late echo of an
 * older teleport confirmed a newer one, and the echoes still behind it then moved the server's
 * player. An x that differs by a few billionths of a block from every recent teleport's makes the
 * game's own exact comparison into the missing id.
 */
public final class GrugTeleportTag {
    /** The distance between two tags, well above a double's precision near any test room. */
    static final double STEP = 0x1p-34;

    /** How many teleports pass before a tag is used again, more than one test leaves in flight. */
    static final int CYCLE = 4096;

    private static int count;

    private GrugTeleportTag() {}

    /**
     * {@code x} moved by this teleport's tag, less than a millionth of a block. Every tag is a
     * different double for {@code |x|} below 2^18, far past any test room.
     */
    public static double x(double x) {
        count = count % CYCLE + 1;
        return x + count * STEP;
    }
}
