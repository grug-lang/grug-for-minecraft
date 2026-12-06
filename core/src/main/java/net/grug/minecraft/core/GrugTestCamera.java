package net.grug.minecraft.core;

import net.grug.minecraft.grug.Vec3;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Whether a frame a run drew has to be counted busy because the mouse moved the player's view.
 *
 * <p>A run owns the camera: the runner levels the player's view when a test starts, no test can
 * turn it, and a captured frame has to show that view. The mouse can still turn it during a run,
 * because closing a screen grabs the cursor and the warp back to the window's centre is reported to
 * the game as a movement on a later frame. That is about 80 degrees of yaw and 45 to 54 of pitch on
 * Alpha at the default sensitivity, so a capture then shows the room from wherever the cursor left
 * the view rather than the settled scene the test built. See #1128.
 *
 * <p>The frame hook samples the view at the end of the frame, where the game has already read the
 * mouse for it, and puts the view back for the next frame. The frame the turn landed in is the one
 * the sample calls moved, so the loader counts it as busy and the frame a capture reads is one
 * drawn after the view was level again.
 *
 * <p>The first-person hand is drawn from its own eased copy of those angles on the generations that
 * have one: the game halves the hand's arm angles toward the camera's on every tick, and the hand
 * renderer draws the arm at the lag they have left. Nothing levels that copy, so the lag at a
 * capture is a function of the ticks since the snap, which varies with the run's frame rate, and
 * the hand's pose varies with it: on 1.2.5 a shift of a few thousandths of a pixel moved the
 * flat-lit hand's silhouette across one pixel between runs (#1785). The arm angles are therefore
 * part of the view the runner owns, and the level write zeroes them beside the camera's own. A
 * generation whose hand renderer draws the hand at the camera angles themselves has no such copy to
 * level, and its loader answers zero.
 *
 * <p>The decision is a pure function of the values the loader reads, so its unit test covers every
 * combination. The loaders carry no branch whose arm a run only meets when a warp happens to land
 * inside the coverage tests, and the level write is made on every frame of a run rather than only
 * on a frame a move was read, so every run reaches that write too.
 */
public final class GrugTestCamera {
    private GrugTestCamera() {}

    /**
     * A loader's view of its local player: the angles a frame's camera comes from, the angles a
     * first-person hand lags behind them by, and the write that levels them.
     *
     * <p>The eight are this generation's own fields or accessors, so a loader passes the player it
     * already chose and reads and writes it here without carrying a branch of its own. A generation
     * whose hand renderer draws the hand at the camera angles themselves answers zero for the arm.
     */
    public interface View {
        /** The player's yaw. */
        float yaw(Object player);

        /** The player's pitch. */
        float pitch(Object player);

        /** The yaw a frame interpolates the camera from. */
        float previousYaw(Object player);

        /** The pitch a frame interpolates the camera from. */
        float previousPitch(Object player);

        /**
         * The yaw the first-person hand is drawn with, which the game eases toward the camera's.
         */
        float armYaw(Object player);

        /**
         * The pitch the first-person hand is drawn with, which the game eases toward the camera's.
         */
        float armPitch(Object player);

        /** The yaw the last frame interpolated the hand from. */
        float previousArmYaw(Object player);

        /** The pitch the last frame interpolated the hand from. */
        float previousArmPitch(Object player);

        /** Sets the view to the level one, so the next frame is drawn from it. */
        void level(Object player);
    }

    /**
     * Whether the player's view is not the level one the runner snapped, given what the loader read
     * at the end of a frame. Pure, so its unit test covers every combination.
     *
     * <p>The hand's arm angles count as part of the view: a frame whose arm still lags the level
     * angle draws a hand the level view does not, however level the camera itself is.
     *
     * @param viewOwned whether the runner holds the player's view, from a test's snap to its
     *     restore
     * @param playerPresent whether the loader has a local player whose view it can read
     */
    public static boolean viewMoved(
            boolean viewOwned,
            boolean playerPresent,
            float yaw,
            float pitch,
            float previousYaw,
            float previousPitch,
            float armYaw,
            float armPitch,
            float previousArmYaw,
            float previousArmPitch) {
        return viewOwned
                && playerPresent
                && (yaw != 0.0F
                        || pitch != 0.0F
                        || previousYaw != 0.0F
                        || previousPitch != 0.0F
                        || armYaw != 0.0F
                        || armPitch != 0.0F
                        || previousArmYaw != 0.0F
                        || previousArmPitch != 0.0F);
    }

    /**
     * Puts the player's view back when the runner owns it, and answers whether the frame that just
     * finished was drawn from a view the mouse had moved.
     *
     * <p>The view is written whenever the runner owns it, not only when it had moved: a level write
     * over an already level view keeps the write on every frame of a run, so no coverage arm
     * depends on a warp landing at the right moment. The answer is still the move, so only the
     * frame a turn landed in is counted as busy.
     */
    public static boolean levelForFrame(boolean viewOwned, Object player, View view) {
        if (player == null) return false;
        boolean moved =
                viewMoved(
                        viewOwned,
                        true,
                        view.yaw(player),
                        view.pitch(player),
                        view.previousYaw(player),
                        view.previousPitch(player),
                        view.armYaw(player),
                        view.armPitch(player),
                        view.previousArmYaw(player),
                        view.previousArmPitch(player));
        if (viewOwned) {
            view.level(player);
        }
        return moved;
    }

    /**
     * Whether the frame that just finished is one a capture may not read: it still had work in it,
     * or it was drawn from a view the mouse had moved.
     */
    public static boolean frameBusy(
            boolean frameHadPendingWork, boolean viewOwned, Object player, View view) {
        // Levelled first, so a frame with work left is levelled for the next one too; the answer
        // combines both reasons a capture may not read the frame.
        boolean moved = levelForFrame(viewOwned, player, view);
        return frameHadPendingWork || moved;
    }

    /**
     * How far a client's own camera may be from the eye a capture names and still be that view, in
     * blocks.
     *
     * <p>The two come from the same server and client player, so a match is the same place to
     * within the noise of two processes integrating a tick each: a thousandth of a block is a tenth
     * of a pixel at the distance a test's fixture sits, and anything larger is the client not
     * having arrived yet rather than rounding. See #1161.
     */
    public static final double CAPTURE_EYE_TOLERANCE = 1.0 / 1024;

    /**
     * How many client ticks past the minimum a capture waits for its camera to reach the eye.
     *
     * <p>A joined client's camera is one process's copy of the player the server teleported a few
     * ticks before the request, so it is already at the room's eye when the frame is ready: every
     * dedicated-server leg that carries the parity logs its first capture at or after the minimum
     * with {@code camera at the room's eye: true}. A side whose eye the room was never built around
     * (#1178) never gets there, and waiting a capture's whole budget on each of a suite's captures
     * stretched a leg past its run timeout, so the wait is bounded. A capture whose camera never
     * arrived still takes its frame and says so.
     */
    public static final int EYE_GRACE_TICKS = 60;

    /**
     * Whether a capture that has waited {@code waited} client ticks still has to wait: its frame
     * has to be ready, and its camera has a bounded grace past the minimum to reach the eye.
     *
     * <p>Pure, so the five capture clients share one decision and its unit test covers every
     * combination.
     */
    public static boolean waitsForCapture(
            int waited, int minTicks, int maxTicks, boolean frameReady, boolean cameraHere) {
        if (waited < minTicks) return true;
        if (!frameReady && waited < maxTicks) return true;
        return !cameraHere && waited < Math.min(maxTicks, minTicks + EYE_GRACE_TICKS);
    }

    /**
     * The player write a capture client makes at a frame boundary, so the frame drawn after it is
     * drawn from the eye the capture named (#1850).
     */
    public interface FramePin {
        /** Holds the client's player at {@code eye}. */
        void pin(Vec3 eye);
    }

    /**
     * Re-applies a pending capture's pin at the frame boundary, so a frame drawn after the tick
     * that moved the player is still drawn from the eye the capture named.
     *
     * <p>The pin at the head of the client tick runs before the world's physics, and work later in
     * that tick, a mob push for example, can move the player again; the frame a capture reads is
     * the one drawn after the tick (#1850). The write is made whenever a capture is pending, not
     * only when the player had moved, so no coverage arm depends on a push landing at the right
     * moment.
     *
     * <p>Pure over the three values the loader reads, so its unit test covers every combination.
     */
    public static void pinForFrame(
            boolean capturePending, Vec3 eye, boolean playerPresent, FramePin pin) {
        if (!capturePending || eye == null || !playerPresent) return;
        pin.pin(eye);
    }

    /**
     * Whether {@code camera} is the eye {@code eye}, so a capture taken now is drawn from the place
     * the test's room was built above.
     *
     * <p>A side with no camera yet, or a request that named no eye, is never at it: a capture waits
     * for both rather than reading a frame nobody has.
     */
    public static boolean cameraAt(Vec3 camera, Vec3 eye) {
        return cameraAt(camera, eye, CAPTURE_EYE_TOLERANCE);
    }

    /**
     * Whether {@code camera} is within {@code tolerance} of {@code eye} on every axis, for a caller
     * whose own bound differs from a capture's: a dimension travel waits for a client that lands a
     * fraction of a block from the teleport target (#2242). A side with no camera, or a request
     * that named no eye, is never at it.
     *
     * <p>Pure over the values the loader reads, so its unit test covers every axis and both null
     * arms, and a loader keeps only the read.
     */
    public static boolean cameraAt(Vec3 camera, Vec3 eye, double tolerance) {
        if (camera == null || eye == null) return false;
        return Math.abs(camera.x() - eye.x()) <= tolerance
                && Math.abs(camera.y() - eye.y()) <= tolerance
                && Math.abs(camera.z() - eye.z()) <= tolerance;
    }

    /**
     * Whether a client has arrived at a destination: {@code camera} is within {@code tolerance} of
     * {@code eye}, and within {@code stillTolerance} of the camera the previous sample read. A
     * first sample passes no previous camera and is never enough, and a client still falling or
     * walking through the destination changes by more than {@code stillTolerance} between two
     * samples, so a wait does not end in the neighbourhood of the destination (#2242).
     *
     * <p>{@code laterUpdate} is what makes the two cameras two samples rather than two reads of one
     * client update. The client's {@link GrugRenderSettle} counts the frames it draws, and a settle
     * generation answers settled only after the two idle frames that follow it, so a camera read at
     * a later generation is drawn after the previous sample. Two reads at one generation can be
     * served from the same update, and comparing them would end the wait on a client still moving.
     *
     * <p>Pure over the values the loader reads, so its unit test covers a missing camera, eye or
     * previous sample, two reads of one update, a camera at the level the client left, one still
     * moving, and a still one inside the bound.
     */
    public static boolean arrivedAt(
            Vec3 camera,
            Vec3 eye,
            Vec3 previous,
            boolean laterUpdate,
            double tolerance,
            double stillTolerance) {
        return laterUpdate
                && cameraAt(camera, eye, tolerance)
                && cameraAt(previous, camera, stillTolerance);
    }

    /**
     * Whether a camera sample read at {@code generation} comes from a later client update than the
     * sample read at {@code previousGeneration}.
     *
     * <p>The travel wait opens one settle generation per camera sample, and a generation's answer
     * is settled only after the client has drawn the two idle frames that follow it, so a sample at
     * a later generation is drawn after the previous sample. Two reads at one generation can be
     * served by the same client update, so their cameras are not two samples and the wait cannot
     * compare them (#2242).
     *
     * @param generation the settle generation the camera was read at
     * @param previousGeneration the generation of the previous sample, or {@link Long#MIN_VALUE}
     *     before there is one
     */
    public static boolean laterUpdate(long generation, long previousGeneration) {
        return generation > previousGeneration;
    }

    /**
     * Whether this poll of a travel's camera wait opens a new settle generation, which is a new
     * world revision, rather than asking at the one it already has open.
     *
     * <p>A camera sample is read from one generation: the new revision makes the client forget the
     * frames it has counted, and the generation answers settled only once the client has drawn the
     * two idle frames after that forget ({@link GrugRenderSettle}). The polls that wait for that
     * answer keep the revision, so a client that has not drawn the frames yet answers unsettled and
     * the next poll counts the frames it has drawn since; opening a new revision on every poll
     * would make the client forget that count again, and a client drawing fewer than two frames
     * between two polls could then never answer settled (#2242).
     *
     * <p>A sample closes its generation once its camera is read, so the next sample opens another.
     * The server remembers the settled answer for a revision and screen, so asking again at the
     * revision the sample used would be answered from that memory without reaching the client, and
     * two camera samples could be read from the same client update.
     *
     * @param sampleOpen whether the sample this poll is about has already opened its generation
     */
    public static boolean opensSettleGeneration(boolean sampleOpen) {
        return !sampleOpen;
    }

    /**
     * One component of a camera position, 0 for x, 1 for y and 2 for z, which is what a forwarded
     * {@link GrugControlWire#CALL_CAMERA} asks for.
     *
     * <p>It throws rather than answering 0 for an axis a caller invented, and for a side with no
     * player: the forwarded call turns that into an error answer, so a test sees why its camera
     * could not be read instead of a position the game never had.
     */
    public static double axis(Vec3 camera, int axis) {
        if (camera == null) {
            throw new IllegalStateException("this side has no test player to read a camera from");
        }
        switch (axis) {
            case 0:
                return camera.x();
            case 1:
                return camera.y();
            case 2:
                return camera.z();
            default:
                throw new IllegalArgumentException("there is no camera axis " + axis);
        }
    }

    /**
     * The camera calls of a dedicated server, which has no camera of its own: the joined client of
     * the player who started the run reports its own, which is the view a capture is drawn from
     * (#1161).
     *
     * <p>The server comes in as a supplier rather than as a server, because a loader creates it on
     * the first use and the adapter that holds this object outlives that, as with the screen calls.
     */
    public static final class Forwarded {
        private final Supplier<GrugControlServer> server;
        private final Consumer<String> failed;

        public Forwarded(Supplier<GrugControlServer> server, Consumer<String> failed) {
            this.server = server;
            this.failed = failed;
        }

        /**
         * The joined client's own camera, or null when it could not be asked, which the failure
         * reports as the host function's error.
         */
        public Vec3 camera() {
            try {
                return new Vec3(
                        server.get().camera(0), server.get().camera(1), server.get().camera(2));
            } catch (GrugControlServer.ControlException e) {
                failed.accept("TestTickContext.camera: " + e.getMessage());
                return null;
            }
        }
    }
}
