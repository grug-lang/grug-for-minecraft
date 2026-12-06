package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.Vec3;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** Covers the view rule in {@link GrugTestCamera}. */
class GrugTestCameraTest {

    /** A view a test can read and level, standing in for a loader's own fields. */
    private static final class View implements GrugTestCamera.View {
        private float yaw;
        private float pitch;
        private float previousYaw;
        private float previousPitch;
        private float armYaw;
        private float armPitch;
        private float previousArmYaw;
        private float previousArmPitch;
        private int levelCalls;

        @Override
        public float yaw(Object player) {
            return yaw;
        }

        @Override
        public float pitch(Object player) {
            return pitch;
        }

        @Override
        public float previousYaw(Object player) {
            return previousYaw;
        }

        @Override
        public float previousPitch(Object player) {
            return previousPitch;
        }

        @Override
        public float armYaw(Object player) {
            return armYaw;
        }

        @Override
        public float armPitch(Object player) {
            return armPitch;
        }

        @Override
        public float previousArmYaw(Object player) {
            return previousArmYaw;
        }

        @Override
        public float previousArmPitch(Object player) {
            return previousArmPitch;
        }

        @Override
        public void level(Object player) {
            yaw = 0.0F;
            pitch = 0.0F;
            previousYaw = 0.0F;
            previousPitch = 0.0F;
            armYaw = 0.0F;
            armPitch = 0.0F;
            previousArmYaw = 0.0F;
            previousArmPitch = 0.0F;
            levelCalls++;
        }
    }

    @Test
    void aViewIsMovedOnlyWhileTheRunOwnsItAndAnAngleIsOffLevel() {
        float[] offLevel = {3.0F, -7.0F, 180.0F, 45.0F, 0.06F, -0.13F, 0.25F, -90.0F};
        for (int mask = 0; mask < 256; mask++) {
            float yaw = (mask & 1) == 0 ? 0.0F : offLevel[0];
            float pitch = (mask & 2) == 0 ? 0.0F : offLevel[1];
            float previousYaw = (mask & 4) == 0 ? 0.0F : offLevel[2];
            float previousPitch = (mask & 8) == 0 ? 0.0F : offLevel[3];
            float armYaw = (mask & 16) == 0 ? 0.0F : offLevel[4];
            float armPitch = (mask & 32) == 0 ? 0.0F : offLevel[5];
            float previousArmYaw = (mask & 64) == 0 ? 0.0F : offLevel[6];
            float previousArmPitch = (mask & 128) == 0 ? 0.0F : offLevel[7];
            boolean anyOffLevel = mask != 0;
            for (boolean owned : new boolean[] {false, true}) {
                for (boolean present : new boolean[] {false, true}) {
                    assertEquals(
                            owned && present && anyOffLevel,
                            GrugTestCamera.viewMoved(
                                    owned,
                                    present,
                                    yaw,
                                    pitch,
                                    previousYaw,
                                    previousPitch,
                                    armYaw,
                                    armPitch,
                                    previousArmYaw,
                                    previousArmPitch),
                            "owned=" + owned + " present=" + present + " mask=" + mask);
                }
            }
        }
    }

    @Test
    void aHandStillLaggingTheViewCountsAsMovedAndIsLevelled() {
        // A hand whose arm angles lag the level camera draws a different hand, so the frame is not
        // one a capture may read, and the level write clears them beside the camera's own (#1785).
        View view = new View();
        view.armYaw = 0.06F;
        view.armPitch = 0.04F;
        view.previousArmYaw = -0.03F;
        view.previousArmPitch = -0.02F;

        assertTrue(GrugTestCamera.levelForFrame(true, new Object(), view));
        assertEquals(0.0F, view.armYaw, "armYaw");
        assertEquals(0.0F, view.armPitch, "armPitch");
        assertEquals(0.0F, view.previousArmYaw, "previousArmYaw");
        assertEquals(0.0F, view.previousArmPitch, "previousArmPitch");
        assertEquals(1, view.levelCalls);
    }

    @Test
    void aMissingPlayerHasNoViewToLevel() {
        View view = new View();
        view.yaw = 30.0F;

        assertFalse(GrugTestCamera.levelForFrame(true, null, view));
        assertEquals(30.0F, view.yaw);
        assertEquals(0, view.levelCalls);
    }

    @Test
    void aViewOwnedByTheRunIsLevelledAndAnUnmovedOneIsNotCounted() {
        View view = new View();
        view.yaw = 30.0F;
        view.pitch = -12.0F;

        assertFalse(GrugTestCamera.levelForFrame(false, new Object(), view));
        assertEquals(30.0F, view.yaw, "A view the runner does not own is left alone.");
        assertEquals(0, view.levelCalls);

        assertTrue(GrugTestCamera.levelForFrame(true, new Object(), view));
        assertEquals(0.0F, view.yaw);
        assertEquals(0.0F, view.pitch);
        assertEquals(1, view.levelCalls);
    }

    @Test
    void aLevelViewIsWrittenBackOnEveryFrame() {
        View view = new View();

        assertFalse(GrugTestCamera.levelForFrame(true, new Object(), view));
        assertEquals(
                1,
                view.levelCalls,
                "The level write runs on every frame of a run, so no coverage arm waits for a"
                        + " warp.");
    }

    @Test
    void aFrameIsBusyWithWorkLeftOrAMovedView() {
        View moved = new View();
        moved.yaw = 20.0F;
        View level = new View();

        assertTrue(GrugTestCamera.frameBusy(true, false, new Object(), level));
        assertTrue(GrugTestCamera.frameBusy(false, true, new Object(), moved));
        assertFalse(GrugTestCamera.frameBusy(false, true, new Object(), level));
    }

    @Test
    void aBusyFrameStillLevelsTheViewForTheNextOne() {
        View moved = new View();
        moved.pitch = 45.0F;

        assertTrue(GrugTestCamera.frameBusy(true, true, new Object(), moved));
        assertEquals(0.0F, moved.pitch);
        assertEquals(1, moved.levelCalls);
    }

    @Test
    void aCaptureWaitsForTheCameraToBeTheEyeItNames() {
        Vec3 eye = new Vec3(0.5, 65.62, -0.5);

        assertTrue(GrugTestCamera.cameraAt(eye, new Vec3(0.5, 65.62, -0.5)));
        // Within the tolerance the two processes' own arithmetic leaves.
        assertTrue(
                GrugTestCamera.cameraAt(
                        new Vec3(
                                0.5 + GrugTestCamera.CAPTURE_EYE_TOLERANCE,
                                65.62,
                                -0.5 - GrugTestCamera.CAPTURE_EYE_TOLERANCE),
                        eye));
        // A camera that has not arrived, on any of the three axes, is not the eye.
        for (Vec3 off :
                new Vec3[] {
                    new Vec3(0.5 + 0.01, 65.62, -0.5),
                    new Vec3(0.5, 65.62 + 0.01, -0.5),
                    new Vec3(0.5, 65.62, -0.5 + 0.01)
                }) {
            assertFalse(GrugTestCamera.cameraAt(off, eye));
        }
        // A side with no camera, or a request that named no eye, is never there.
        assertFalse(GrugTestCamera.cameraAt(null, eye));
        assertFalse(GrugTestCamera.cameraAt(eye, null));
    }

    @Test
    void aCallerWithItsOwnBoundComparesWithinItAndTheCaptureKeepsTheTightOne() {
        Vec3 eye = new Vec3(0.5, 0.5, -0.5);

        // Inside the bound on every axis, and exactly at it.
        assertTrue(GrugTestCamera.cameraAt(new Vec3(0.6, 0.4, -0.4), eye, 0.5));
        assertTrue(GrugTestCamera.cameraAt(new Vec3(1.0, 1.0, 0.0), eye, 0.5));
        // Outside it on one axis is enough to fail.
        assertFalse(GrugTestCamera.cameraAt(new Vec3(1.0000001, 0.5, -0.5), eye, 0.5));
        assertFalse(GrugTestCamera.cameraAt(new Vec3(0.5, 1.0000001, -0.5), eye, 0.5));
        assertFalse(GrugTestCamera.cameraAt(new Vec3(0.5, 0.5, 0.0000001), eye, 0.5));
        // The capture's bound stays the tight one, so a loose caller's camera is not its eye.
        assertFalse(GrugTestCamera.cameraAt(new Vec3(1.0, 0.5, -0.5), eye));
        assertTrue(GrugTestCamera.cameraAt(eye, eye));
        // The null arms hold at any bound.
        assertFalse(GrugTestCamera.cameraAt(null, eye, 1.0));
        assertFalse(GrugTestCamera.cameraAt(eye, null, 1.0));
    }

    @Test
    void anArrivedClientIsAtTheEyeAndHasNotMovedSinceThePreviousSample() {
        Vec3 eye = new Vec3(0.5, 70.62, -0.5);
        double still = 1.0 / 1024;

        // No camera, no eye or no previous sample is never an arrival: the first sample cannot end
        // a wait, because a single read can catch the client between two positions.
        assertFalse(GrugTestCamera.arrivedAt(null, eye, eye, true, 1.0, still));
        assertFalse(GrugTestCamera.arrivedAt(eye, null, eye, true, 1.0, still));
        assertFalse(GrugTestCamera.arrivedAt(eye, eye, null, true, 1.0, still));
        // Two reads at one generation can be served by one client update, so their cameras are not
        // two samples and cannot agree on a destination.
        assertFalse(GrugTestCamera.arrivedAt(eye, eye, eye, false, 1.0, still));
        // A camera at the level the client left is not there, however still it is.
        assertFalse(
                GrugTestCamera.arrivedAt(
                        new Vec3(0.5, 48.18, -0.5),
                        eye,
                        new Vec3(0.5, 48.18, -0.5),
                        true,
                        1.0,
                        still));
        // Near the eye but still moving between the two samples is not there yet.
        assertFalse(
                GrugTestCamera.arrivedAt(eye, eye, new Vec3(0.5, 70.12, -0.5), true, 1.0, still));
        // Within the travel's loose bound and unchanged across the two samples is an arrival; the
        // bound is inclusive, and the capture's still bound stays the tight one.
        assertTrue(
                GrugTestCamera.arrivedAt(
                        eye, eye, new Vec3(0.5, 70.62, -0.4995), true, 1.0, still));
        assertTrue(
                GrugTestCamera.arrivedAt(
                        new Vec3(1.5, 70.62, -0.5),
                        eye,
                        new Vec3(1.5, 70.62, -0.5),
                        true,
                        1.0,
                        still));
        assertFalse(
                GrugTestCamera.arrivedAt(
                        new Vec3(1.5000001, 70.62, -0.5),
                        eye,
                        new Vec3(1.5000001, 70.62, -0.5),
                        true,
                        1.0,
                        still));
    }

    @Test
    void aTravelOpensOneSettleGenerationPerCameraSample() {
        // The first poll of a sample opens a new revision, which makes the client forget the
        // frames it has counted.
        assertTrue(GrugTestCamera.opensSettleGeneration(false));
        // A client that has not drawn the sample's two idle frames yet answers unsettled; every
        // later poll of that sample keeps the revision, so the frames it counts accumulate instead
        // of being forgotten again, however many polls it takes (#2242).
        for (int poll = 0; poll < 100; poll++) {
            assertFalse(GrugTestCamera.opensSettleGeneration(true));
        }
        // The sample is read and closes its generation, so the next sample opens a revision the
        // server has no remembered settled answer for, and its camera is drawn after this sample's
        // frame.
        assertTrue(GrugTestCamera.opensSettleGeneration(false));
    }

    /** A camera sample a wait read, with the generation and the client's frame count. */
    private static final class TravelSample {
        final int poll;
        final long generation;
        final long frames;
        final boolean fromMemory;

        TravelSample(int poll, long generation, long frames, boolean fromMemory) {
            this.poll = poll;
            this.generation = generation;
            this.frames = frames;
            this.fromMemory = fromMemory;
        }
    }

    /**
     * Runs the wait's settle loop against a client that draws {@code framesPerPoll[poll]} frames
     * between polls, and collects the camera samples it takes. {@code revisionEveryPoll} models the
     * old policy that opened a new revision on every poll, which forgot the frame count before it
     * could reach two.
     */
    private static List<TravelSample> travelSamples(
            int[] framesPerPoll, boolean revisionEveryPoll) {
        GrugSettledRevision memo = new GrugSettledRevision();
        GrugRenderSettle frames = new GrugRenderSettle();
        long seenRevision = Long.MIN_VALUE;
        long revision = 0;
        long screen = 0;
        long generation = Long.MIN_VALUE;
        boolean sampleOpen = false;
        List<TravelSample> samples = new ArrayList<>();
        for (int poll = 0; poll < framesPerPoll.length; poll++) {
            if (GrugTestCamera.opensSettleGeneration(revisionEveryPoll ? false : sampleOpen)) {
                generation = ++revision;
                sampleOpen = true;
            }
            boolean fromMemory = memo.answeredSettled(revision, screen);
            boolean settled;
            if (fromMemory) {
                settled = true;
            } else {
                if (revision != seenRevision) {
                    seenRevision = revision;
                    frames.reset();
                    settled = false;
                } else {
                    settled = frames.settled();
                }
                memo.record(revision, screen, settled);
            }
            if (settled) {
                samples.add(new TravelSample(poll, generation, frames.framesDrawn(), fromMemory));
                sampleOpen = false;
            }
            for (int frame = 0; frame < framesPerPoll[poll]; frame++) {
                frames.onFrame(false, false, 0);
            }
        }
        return samples;
    }

    @Test
    void aTravelSettleCountsFramesAcrossPollsAndOpensOneGenerationPerSample() {
        // One frame per poll: no single poll sees the two idle frames, but the count accumulates
        // at the generation the wait keeps open, so the third poll settles (#2242).
        int[] onePerPoll = {1, 1, 1, 1, 1, 1};
        List<TravelSample> samples = travelSamples(onePerPoll, false);
        assertEquals(2, samples.size());
        assertEquals(2, samples.get(0).poll);
        assertEquals(1, samples.get(0).generation);
        assertEquals(2, samples.get(0).frames);
        assertFalse(samples.get(0).fromMemory);

        // The next sample is at a new generation, so the server's remembered settled answer for
        // the first generation cannot answer it: the client forgets and draws two frames again.
        assertEquals(5, samples.get(1).poll);
        assertEquals(2, samples.get(1).generation);
        assertEquals(2, samples.get(1).frames);
        assertFalse(samples.get(1).fromMemory);
        assertTrue(GrugTestCamera.laterUpdate(2, 1));
        assertFalse(GrugTestCamera.laterUpdate(1, 1));

        // The old policy opened a revision every poll, which made the client forget the one frame
        // it had counted, so no poll ever saw two idle frames.
        assertTrue(travelSamples(onePerPoll, true).isEmpty());
    }

    @Test
    void aClientThatDrawsNoFramesForAWhileStillSettles() {
        int[] late = new int[14];
        // Ten polls with no frame, then one frame per poll.
        for (int i = 0; i < late.length; i++) {
            late[i] = i < 10 ? 0 : 1;
        }
        List<TravelSample> samples = travelSamples(late, false);
        assertEquals(1, samples.size());
        assertEquals(12, samples.get(0).poll);
        assertEquals(1, samples.get(0).generation);
        assertEquals(2, samples.get(0).frames);
    }

    @Test
    void aPendingCapturePinsTheFrameAtItsEye() {
        Vec3 eye = new Vec3(12.5, 65.62, -3.5);
        List<Vec3> pinned = new ArrayList<>();

        // No capture, no eye, or no player to hold is not a frame pin.
        GrugTestCamera.pinForFrame(false, eye, true, pinned::add);
        GrugTestCamera.pinForFrame(true, null, true, pinned::add);
        GrugTestCamera.pinForFrame(true, eye, false, pinned::add);
        assertTrue(pinned.isEmpty());

        GrugTestCamera.pinForFrame(true, eye, true, pinned::add);
        assertEquals(List.of(eye), pinned);
    }

    @Test
    void aCaptureWaitsForTheFrameAndGivesTheCameraABoundedGrace() {
        // Under the minimum it always waits, whatever the other two say.
        assertTrue(GrugTestCamera.waitsForCapture(0, 60, 300, true, true));
        assertTrue(GrugTestCamera.waitsForCapture(59, 60, 300, false, false));
        // A frame that is not ready keeps the capture waiting to its own budget.
        assertTrue(GrugTestCamera.waitsForCapture(100, 60, 300, false, true));
        assertFalse(GrugTestCamera.waitsForCapture(300, 60, 300, false, true));
        // The camera has a grace past the minimum, and no longer.
        assertTrue(GrugTestCamera.waitsForCapture(100, 60, 300, true, false));
        assertFalse(
                GrugTestCamera.waitsForCapture(
                        60 + GrugTestCamera.EYE_GRACE_TICKS, 60, 300, true, false));
        // Ready and at the eye is a capture, and the grace never outlives the budget.
        assertFalse(GrugTestCamera.waitsForCapture(60, 60, 300, true, true));
        assertFalse(GrugTestCamera.waitsForCapture(60, 4, 60, true, false));
    }

    @Test
    void aCameraAxisIsOneComponentOfThePosition() {
        Vec3 camera = new Vec3(1.5, 65.62, -2.5);

        assertEquals(1.5, GrugTestCamera.axis(camera, 0), 0.0);
        assertEquals(65.62, GrugTestCamera.axis(camera, 1), 0.0);
        assertEquals(-2.5, GrugTestCamera.axis(camera, 2), 0.0);
        assertThrows(IllegalArgumentException.class, () -> GrugTestCamera.axis(camera, 3));
        IllegalStateException none =
                assertThrows(IllegalStateException.class, () -> GrugTestCamera.axis(null, 0));
        assertTrue(none.getMessage().contains("no test player"), none.getMessage());
    }
}
