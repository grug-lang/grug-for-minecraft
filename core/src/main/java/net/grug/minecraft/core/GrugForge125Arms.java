package net.grug.minecraft.core;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The decisions of the 1.2.5 dedicated server's glue (#1645) that depend only on values the loader
 * reads, so every combination is a unit test here where the coverage gate counts it, and the
 * loader's classes keep only the calls that need the game. Arms that need a race, a failing run or
 * a client that fell through the ground to be taken live here as pure functions, and the loader
 * calls them from a place no test has to force.
 */
public final class GrugForge125Arms {
    private GrugForge125Arms() {}

    /** What a weak reference still holds, or null for a missing or cleared reference. */
    public static <T> T referent(WeakReference<T> reference) {
        return reference == null ? null : reference.get();
    }

    /** Whether both values are known: a connection and its player are learnt together. */
    public static boolean bothKnown(Object first, Object second) {
        return first != null && second != null;
    }

    /** {@code value} when {@code condition} holds, else null. */
    public static <T> T onlyIf(boolean condition, T value) {
        return condition ? value : null;
    }

    /** Whether both conditions hold. */
    public static boolean both(boolean first, boolean second) {
        return first && second;
    }

    /** {@code value}, or an {@link IllegalStateException} with {@code message} when it is null. */
    public static <T> T required(T value, String message) {
        if (value == null) {
            throw new IllegalStateException(message);
        }
        return value;
    }

    /** {@code first} when it is known, else what {@code other} gives. */
    public static <T> T orElseGet(T first, Supplier<T> other) {
        return first != null ? first : other.get();
    }

    /**
     * Whether the server's tick drives the run: not once the run is over, not from inside a tick
     * the run itself advances, and only in a CI run.
     */
    public static boolean runs(boolean done, boolean advancing, boolean ci) {
        return !done && !advancing && ci;
    }

    /** Runs {@code body}, and hands whatever it throws to {@code onFail}. */
    public static void guarded(Runnable body, Consumer<Throwable> onFail) {
        try {
            body.run();
        } catch (Throwable thrown) {
            onFail.accept(thrown);
        }
    }

    /**
     * Whether the run has lost its test player: they died, or are no longer the one it started
     * with.
     *
     * <p>Health 0 counts, and not only as a closed question (#2516). The game calls {@code onDeath}
     * in the same world tick as the damage that takes the health to 0: that sets the entity's own
     * dead flag and drops the player's inventory, while {@code isDead} follows only when the death
     * animation ends twenty ticks later. A runner that heals every tick would reset the health of
     * such a player before the game could ever set {@code isDead}, so the health is the only signal
     * that catches the death, and the caller reads it before healing for exactly that reason.
     */
    public static boolean playerLost(boolean dead, int health, boolean sameAsStarted) {
        return dead || health <= 0 || !sameAsStarted;
    }

    /** How much health the player is missing, which the run heals back each tick. */
    public static int healed(int health, int maxHealth) {
        return Math.max(0, maxHealth - health);
    }

    /**
     * Whether the start-height hold moves the player this tick: the floor hold did not move them,
     * and their feet are a tolerance under the height the run holds. A held height of 0 is a height
     * like any other, so it is not read as "nothing held yet" (#1847).
     */
    public static boolean holdsStartHeight(
            boolean movedByFloor, double feetY, double heldFeetY, double tolerance) {
        return !movedByFloor && feetY < heldFeetY - tolerance;
    }

    /**
     * Whether a move's fall is cleared before the game books it, because this server tick is
     * applying a batch of the test player's moves rather than an ordinary tick's single move
     * (#2516).
     *
     * <p>A client sends one move per client tick, which a running server applies one per server
     * tick. A control freeze or a server stall holds those moves back, and the first tick after it
     * applies the whole backlog, so only a batch can sum many small descents into one charge. Such
     * a tick sets the pending latch, whose last move can arrive in the next tick: while it is set,
     * every move of the batch and that trailing first move are cleared. A tick that books exactly
     * one move and no pending batch is never cleared, so a real fall keeps the game's own
     * arithmetic.
     */
    public static boolean clearsBatchedFall(
            boolean holdsHeight, boolean testPlayer, int movesThisTick, boolean batchPending) {
        return holdsHeight && testPlayer && (movesThisTick > 1 || batchPending);
    }

    /**
     * Whether the next tick still belongs to a stall batch: a tick that booked more than one move
     * was one, and a batch may leave its last move for the next tick. A tick that booked exactly
     * one move ends it, the trailing move or an ordinary one, and a tick with no move of the test
     * player leaves the latch as it was (#2516).
     */
    public static boolean stallBatchPendingAfter(int movesThisTick, boolean batchPending) {
        if (movesThisTick > 1) {
            return true;
        }
        if (movesThisTick == 1) {
            return false;
        }
        return batchPending;
    }

    /**
     * The feet the 1.2.5 travel hold seats on: the floor under the arrival when the travel left the
     * player above it, so the server can put the joined client on that floor instead of leaving it
     * to fall onto it and be hurt, and the arrival's own feet when there is no floor under them or
     * they are already on or below it (#2516).
     *
     * <p>The travel keeps the Y the player had, so a destination can be open air far above its own
     * floor, and a portal puts the player half a block above a floor that a stalled tick lets the
     * client fall the whole way to. Seating the hold on the arrival keeps it at that mid-air
     * height, so the next tick lifts the player back and the fall repeats; seating it on the floor
     * leaves nothing to fall from. The floor hold still answers a player the client drops below it.
     */
    public static double travelSeatFeet(double arrivalFeet, double floorTop) {
        return floorTop < arrivalFeet && floorTop != Double.NEGATIVE_INFINITY
                ? floorTop
                : arrivalFeet;
    }

    /** What the 1.2.5 dedicated server does with its travel-scoped peaceful hold (#2516). */
    public enum PeacefulAction {
        /** No hold is on, and this call is not a travel: the difficulty is left alone. */
        NONE,
        /** A travel in a running test with no hold yet: capture the difficulty and hold it at 0. */
        START,
        /** The test that started the hold is still running: keep every world at 0. */
        HOLD,
        /** The runner moved to another test, or to none: restore each captured difficulty. */
        RELEASE
    }

    /**
     * What the travel-scoped peaceful hold does on a tick or a travel (#2516).
     *
     * <p>A 1.2.5 travel can arrive in the test save's mobbed ground, and the hostile damage that
     * follows is what made {@code dimension_travel_health} read an arrival cost. The hold starts at
     * a travel's seat and lasts only while the same test runs, so a test that never travels and the
     * rest of the leg keep the world's own difficulty.
     *
     * <p>The hold does not weaken the guard it exists for: the game's {@code
     * EntityPlayer.attackEntityFrom} scales only {@code EntityMob} and {@code EntityArrow} damage
     * by the difficulty, so fall, drowning, lava and suffocation damage is unchanged and a travel
     * that costs health that way still fails the guard. At difficulty 0 the hostile mobs {@code
     * setDead} in their own update, and the loader's spawn flags turn natural hostile spawning off
     * from the same field.
     *
     * @param travelled whether the player has just been seated after a travel
     * @param held whether a capture exists
     * @param capturedTest the test whose travel started the hold, or null
     * @param currentTest the test the runner is on, or null
     */
    public static PeacefulAction peacefulAction(
            boolean travelled, boolean held, String capturedTest, String currentTest) {
        if (held) {
            return currentTest != null && currentTest.equals(capturedTest)
                    ? PeacefulAction.HOLD
                    : PeacefulAction.RELEASE;
        }
        return travelled && currentTest != null ? PeacefulAction.START : PeacefulAction.NONE;
    }

    /**
     * Whether the run may start: a player is here, the run has a starter, that starter's player is
     * found and their world is ready. {@code worldReady} is asked last, only for a found starter.
     */
    public static boolean ready(
            boolean hasPlayers,
            boolean hasStarter,
            boolean starterFound,
            BooleanSupplier worldReady) {
        return hasPlayers && hasStarter && starterFound && worldReady.getAsBoolean();
    }

    /** Whether the test player is no longer on the server. */
    public static boolean playerGone(List<?> players, Object testPlayer) {
        return players.isEmpty() || !players.contains(testPlayer);
    }

    /** When the wait for a client began: the first call's time, kept by every later one. */
    public static long startedAt(long waitStartMillis, long nowMillis) {
        return waitStartMillis == 0 ? nowMillis : waitStartMillis;
    }

    /**
     * The seconds a failed wait spent, as its message reports them (#3145): whole seconds rounded
     * down, so a wait that ended at its own deadline still says 20 while one a single blocking ask
     * carried past the deadline says the wall time it really spent. A reader uses that to tell a
     * slow client from a quiet one.
     */
    public static String waitedSeconds(long waitedNanos) {
        long seconds = waitedNanos / 1_000_000_000L;
        return seconds == 1 ? "1 second" : seconds + " seconds";
    }

    /** A request to the joined client, which may fail with a reason the test reads. */
    public interface Forward<T> {
        T get() throws GrugControlServer.ControlException;
    }

    /**
     * The answer of a forwarded request, or {@code onError} after reporting {@code label: reason}
     * when the client could not answer.
     */
    public static <T> T forwarded(Forward<T> call, String label, Consumer<String> fail, T onError) {
        try {
            return call.get();
        } catch (GrugControlServer.ControlException e) {
            fail.accept(label + ": " + e.getMessage());
            return onError;
        }
    }

    /**
     * The client answered settled, so the blocks a test placed are held and the next ask carries
     * none. A draining answer and a block mismatch keep the region: the first ask may yet see the
     * blocks arrive, and the second is the answer a resend repairs (#1664).
     */
    public static void heldIfSettled(GrugSettleState asked, GrugBlockRegion region) {
        if (asked == GrugSettleState.SETTLED) {
            region.answeredSettled();
        }
    }

    /**
     * Whether the world is settled for a poll: {@code asked} is the client's answer, null when the
     * client could not answer (which settles, after the report) and absent when the poll owed a
     * region and asked no one. Only a settled answer counts, so a mismatch keeps the poll false
     * until the loader has resent the blocks (#1664).
     */
    public static boolean settled(boolean owed, GrugSettleState asked) {
        if (!owed && asked == null) {
            return true;
        }
        return GrugRenderSettle.serverSettled(asked != null && asked.settled(), owed);
    }

    /**
     * What a settle poll does with its answer (#1664): the blocks a joined client lost go out
     * again, a client that still drains gets nothing and only waits, and a poll that owes the light
     * region sends it only once the client has settled (#1956).
     */
    public enum SettlePoll {
        SETTLED(true),
        WAIT(false),
        RESEND_BLOCKS(false),
        RESEND_LIGHT(false);

        private final boolean settled;

        SettlePoll(boolean settled) {
            this.settled = settled;
        }

        /** Whether the world is settled for the poll that answered this. */
        public boolean settled() {
            return settled;
        }
    }

    /**
     * The answer a settle poll gives, and what it makes the loader do first (#1664): the blocks a
     * joined client lost go out again, and the poll answers false because that send moves the world
     * the client holds. A draining client only waits, and its light region stays withheld because
     * its own drain would light the region away (#1956). A settled one ends the poll.
     *
     * <p>Every arm is a unit test here rather than a branch in an adapter that only a real lost
     * block reaches, and the loader performs the resend this names.
     */
    public static SettlePoll settlePoll(GrugSettleState asked, boolean owed) {
        if (asked == GrugSettleState.BLOCK_MISMATCH) {
            return SettlePoll.RESEND_BLOCKS;
        }
        if (owed) {
            return asked == GrugSettleState.DRAINING ? SettlePoll.WAIT : SettlePoll.RESEND_LIGHT;
        }
        return settled(false, asked) ? SettlePoll.SETTLED : SettlePoll.WAIT;
    }

    /** The capture's answer, or null after reporting a bad rectangle or a failed ask. */
    public static <T> T captured(String bad, Forward<T> call, Consumer<String> fail) {
        String label = "Screenshot.capture";
        if (bad != null) {
            fail.accept(label + ": " + bad);
            return null;
        }
        return forwarded(call, label, fail, null);
    }

    /** Whether a chunk is loaded and the starter, when there is one, listens to it. */
    public static boolean chunkReaches(
            java.util.Collection<?> listening, boolean loaded, Object chunk) {
        return listening != null && loaded && listening.contains(chunk);
    }

    /**
     * Whether a travel's wait sends a chunk the client's connection still has queued: one in the
     * pending set, and one the client listens to and the server holds. A chunk that is not queued
     * is already the client's copy, so replacing it would undo nothing a test can see, and a chunk
     * the client does not listen to is never sent, so the room cannot reach it. See #3046.
     */
    public static boolean drainsChunk(boolean pending, boolean reaches) {
        return pending && reaches;
    }

    /**
     * The chunks a travel's drain covers: every chunk within {@code reach} of the player's own and
     * every chunk within {@code reach} of the room the running test built, each once, the player's
     * own window first (#3101).
     *
     * <p>A travel lands the player where the destination's portal puts them, which is not always
     * the room's chunk, so a window around the player alone can leave the room's own chunk queued
     * when the test reads it.
     */
    public static java.util.List<int[]> roomChunkWindow(
            int centreX, int centreZ, int roomX, int roomZ, int reach) {
        java.util.List<int[]> chunks = new java.util.ArrayList<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        addChunkWindow(chunks, seen, centreX, centreZ, reach);
        addChunkWindow(chunks, seen, roomX, roomZ, reach);
        return chunks;
    }

    /** Adds every chunk of the window around ({@code x}, {@code z}) that is not in {@code seen}. */
    private static void addChunkWindow(
            java.util.List<int[]> chunks, java.util.Set<Long> seen, int x, int z, int reach) {
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int cx = x + dx;
                int cz = z + dz;
                long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
                if (seen.add(key)) {
                    chunks.add(new int[] {cx, cz});
                }
            }
        }
    }

    /**
     * The distinct packed positions among {@code keys}, in the order they were first read, which a
     * travel's saved-data wait asks the joined client for (#3101).
     *
     * <p>The wait resends the saved data of the room's grug block entities and then compares the
     * client's answer with the number it sent. The client counts a position once, however often it
     * is sent, so the target has to count a position once too: a room's block entity can be read
     * from more than one chunk's tile entities, and a send counted per chunk would ask for an
     * answer the client can never give (#3101's 1.2.5 red, where the client held 3 positions while
     * the wait kept asking for more).
     */
    public static long[] distinctPositions(long[] keys) {
        java.util.LinkedHashSet<Long> distinct = new java.util.LinkedHashSet<>();
        for (long key : keys) {
            distinct.add(key);
        }
        long[] positions = new long[distinct.size()];
        int index = 0;
        for (Long position : distinct) {
            positions[index++] = position;
        }
        return positions;
    }

    /** What the function gives for a value, or null for none. */
    public static <T, R> R map(T value, java.util.function.Function<T, R> function) {
        return value == null ? null : function.apply(value);
    }

    /** Runs the action on a present value, or reports {@code message} when there is none. */
    public static <T> void ifPresent(
            T value, Consumer<T> action, Consumer<String> fail, String message) {
        if (value == null) {
            fail.accept(message);
            return;
        }
        action.accept(value);
    }

    /** Whether the first holds and then the second does, which is asked only after the first. */
    public static boolean allOf(boolean first, BooleanSupplier second) {
        return first && second.getAsBoolean();
    }

    /** True when there is no starter, else what {@code ask} answers, asked only for a starter. */
    public static boolean noStarterOr(boolean hasStarter, BooleanSupplier ask) {
        return !hasStarter || ask.getAsBoolean();
    }

    /** Whether the answer is already known, else the asked answer. */
    public static boolean answered(boolean known, BooleanSupplier ask) {
        return known || ask.getAsBoolean();
    }

    /** Runs the fallback for the argument unless the work was done. */
    public static void unlessDone(
            boolean done, int argument, java.util.function.IntConsumer fallback) {
        if (!done) {
            fallback.accept(argument);
        }
    }

    /** The mask of the 16-high sections of a 128-high world that a box from y spans for height. */
    public static int sectionMask(int minY, int height) {
        int minSection = Math.max(0, minY >> 4);
        int maxSection = Math.min(7, (minY + height - 1) >> 4);
        int mask = 0;
        for (int section = minSection; section <= maxSection; section++) {
            mask |= 1 << section;
        }
        return mask;
    }
}
