package net.grug.minecraft.core;

import java.util.EnumMap;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Which part of a {@code TestTickContext.world_settled} answer was false, so that a test whose
 * bounded settle wait fails says why instead of only that the world did not settle (#3130).
 *
 * <p>A loader passes the values it read to the method of that part, which decides the answer and
 * remembers a false one. {@code TestTickContext.assert} appends {@link #suffix} to its failure
 * message. The counts tell a part that stayed false for the whole wait from parts that took turns,
 * so that no run of fully settled answers ever formed. Only 1.20.6's in-process client answer
 * reports here; every other answer leaves the report empty.
 *
 * <p>Synchronized because the settle ask runs on the server thread and a frame ends on the render
 * thread.
 */
public final class GrugSettleReport {
    /** One part of the settle answer. */
    private enum Arm {
        SERVER_LIGHT("server light"),
        ROOM_LIGHT("room light"),
        HAND("hand"),
        RELOAD("resource reload"),
        CLIENT_LIGHT("client light"),
        FRAMES("frames"),
        BLOCKS("test blocks");

        private final String label;

        Arm(String label) {
            this.label = label;
        }
    }

    /** How many false answers each part has been in since the test started. */
    private static final Map<Arm, Integer> COUNTS = new EnumMap<>(Arm.class);

    /** What made the last false answer false, or null when this test has had none. */
    private static String last;

    /**
     * The settled answers given since {@link #last}. A wait that holds for several settled answers
     * in a row, such as redstone_engine_facing_stages' first one, can trip its bound on one of
     * them, so the false answer that kept restarting it is not forgotten by a settled one (#3130).
     */
    private static long settledSince;

    /** What kept the frames from counting as idle last: a busy frame, or a call between two. */
    private static String lastBusy = "none seen";

    /** Frames drawn since the test started. */
    private static long frames;

    /** {@link #frames} when {@link #lastBusy} was recorded. */
    private static long lastBusyAt;

    /** {@link #frames} at the last false answer. */
    private static long framesAtFalse;

    /** The screen the last frame drew, which outlives a test as the loader's own does. */
    private static long frameScreen;

    private GrugSettleReport() {}

    /** Forgets the previous test's answers. */
    public static synchronized void reset() {
        COUNTS.clear();
        last = null;
        lastBusy = "none seen";
        frames = 0;
        lastBusyAt = 0;
        framesAtFalse = 0;
    }

    /** {@link GrugRenderSettle#serverLightSettled}, remembering a false answer. */
    public static synchronized boolean server(
            boolean engineHasLightWork,
            boolean tasksQueued,
            boolean updateScheduled,
            boolean checksInbound) {
        boolean settled =
                GrugRenderSettle.serverLightSettled(
                        engineHasLightWork, tasksQueued, updateScheduled, checksInbound);
        if (!settled) {
            StringJoiner busy = new StringJoiner(", ", "the server light engine holds ", "");
            add(busy, engineHasLightWork, "propagation work");
            add(busy, tasksQueued, "queued tasks");
            add(busy, updateScheduled, "a scheduled batch");
            add(busy, checksInbound, "inbound checks");
            count(Arm.SERVER_LIGHT);
            answeredFalse(busy.toString());
        }
        return settled;
    }

    /** The answer of {@link GrugLightSync#roomSettled}, remembering a false one. */
    public static synchronized boolean roomLight(boolean matched) {
        if (!matched) {
            count(Arm.ROOM_LIGHT);
            answeredFalse("the client's room light differs: " + GrugLightSync.roomDifference());
        }
        return matched;
    }

    /** A settle answer that was false because the first-person hand moved. */
    public static synchronized void hand() {
        count(Arm.HAND);
        busy("a moving hand");
        answeredFalse("the hand moved");
    }

    /**
     * The loader made the frames drawn so far say nothing, between two frames: {@link
     * GrugRenderSettle#noteBusy} or a reset.
     */
    public static synchronized void busy(String cause) {
        lastBusy = cause;
        lastBusyAt = frames;
    }

    /**
     * The client's half of the settle answer: no resource reload, and {@link
     * GrugRenderSettle#clientSettled}. A true answer is the whole answer being true.
     *
     * @param screen the screen open at the question
     */
    public static synchronized boolean client(
            boolean reloading,
            boolean engineHasLightWork,
            boolean updateQueueEmpty,
            boolean framesIdleForScreen,
            boolean blocksIdle,
            long screen) {
        boolean settled =
                !reloading
                        && GrugRenderSettle.clientSettled(
                                engineHasLightWork,
                                updateQueueEmpty,
                                framesIdleForScreen,
                                blocksIdle);
        if (settled) {
            settledSince++;
            return true;
        }
        StringJoiner busy = new StringJoiner(", ");
        long sinceFalse = frames - framesAtFalse;
        if (reloading) {
            count(Arm.RELOAD);
            busy.add("a resource reload is running");
        }
        if (!GrugRenderSettle.lightSettled(engineHasLightWork, updateQueueEmpty)) {
            count(Arm.CLIENT_LIGHT);
            add(busy, engineHasLightWork, "the client light engine has work");
            add(busy, !updateQueueEmpty, "light packets are queued");
        }
        if (!framesIdleForScreen) {
            count(Arm.FRAMES);
            add(busy, screen != frameScreen, "the screen changed with no frame drawn since");
            busy.add(
                    "the frames are not idle (last busy: "
                            + lastBusy
                            + ", "
                            + (frames - lastBusyAt)
                            + " frames ago; "
                            + sinceFalse
                            + " frames drawn since the previous false answer, "
                            + frames
                            + " in this test)");
        }
        if (!blocksIdle) {
            count(Arm.BLOCKS);
            busy.add("a test's block is still owed to the client");
        }
        answeredFalse(busy.toString());
        return false;
    }

    /**
     * One completed frame, with what the loader passes {@link GrugRenderSettle#onFrame} and what
     * made it up, so that a false frames answer can name the last thing that kept a frame busy and
     * say whether frames are being drawn at all.
     *
     * @param rendererBusy whether the chunk renderer still had work
     * @param handMoved whether the first-person hand was moving
     * @param busy the pending-work answer the frame is counted with, which is also true for a view
     *     the mouse moved
     * @param blocksPending whether a test's block edit was still owed
     * @param screen the screen the frame drew
     */
    public static synchronized void frame(
            boolean rendererBusy,
            boolean handMoved,
            boolean busy,
            boolean blocksPending,
            long screen) {
        StringJoiner why = new StringJoiner(", ");
        add(why, rendererBusy, "chunk rebuilds");
        add(why, handMoved, "a moving hand");
        add(why, busy && !rendererBusy && !handMoved, "a moved camera");
        add(why, blocksPending, "an owed block");
        add(why, screen != frameScreen, "a screen change");
        frameScreen = screen;
        frames++;
        if (why.length() > 0) {
            busy(why.toString());
        }
    }

    /** What a failed assertion appends: empty unless this test has had a false settle answer. */
    public static synchronized String suffix() {
        if (last == null) {
            return "";
        }
        StringJoiner counts = new StringJoiner(", ");
        for (Map.Entry<Arm, Integer> arm : COUNTS.entrySet()) {
            counts.add(arm.getKey().label + " " + arm.getValue());
        }
        String which =
                settledSince == 0
                        ? " The last world_settled answer was false because "
                        : " The last false world_settled answer, followed by "
                                + settledSince
                                + " settled ones, was false because ";
        return which
                + last
                + ". First failing stage of the false answers since the test started, as later"
                + " stages are not read: "
                + counts
                + ".";
    }

    private static void add(StringJoiner joiner, boolean condition, String text) {
        if (condition) {
            joiner.add(text);
        }
    }

    private static void answeredFalse(String why) {
        last = why;
        settledSince = 0;
        framesAtFalse = frames;
    }

    private static void count(Arm arm) {
        COUNTS.merge(arm, 1, Integer::sum);
    }
}
