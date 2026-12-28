package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Covers {@link GrugTestPlayerPin}: a pose is held from a hold until a release. */
class GrugTestPlayerPinTest {
    @AfterEach
    void release() {
        GrugTestPlayerPin.release();
    }

    @Test
    void nothingIsHeldOutsideATest() {
        assertNull(GrugTestPlayerPin.target());
    }

    @Test
    void aHoldNamesThePoseUntilItIsReleased() {
        GrugTestPlayerPin.hold(314.5, 70.5, 148.5);
        GrugTestPlayerPin.Pose pose = GrugTestPlayerPin.target();
        assertNotNull(pose);
        assertEquals(314.5, pose.x);
        assertEquals(70.5, pose.y);
        assertEquals(148.5, pose.z);
        GrugTestPlayerPin.release();
        assertNull(GrugTestPlayerPin.target());
    }

    @Test
    void aColumnHoldLeavesTheHeightAlone() {
        GrugTestPlayerPin.holdColumn(314.5, 148.5);
        GrugTestPlayerPin.Pose pose = GrugTestPlayerPin.target();
        assertEquals(314.5, pose.x);
        assertTrue(Double.isNaN(pose.y));
        assertEquals(148.5, pose.z);
    }

    @Test
    void aSecondHoldMovesTheTarget() {
        GrugTestPlayerPin.hold(1, 2, 3);
        GrugTestPlayerPin.hold(4, 5, 6);
        assertEquals(4, GrugTestPlayerPin.target().x);
        assertEquals(5, GrugTestPlayerPin.target().y);
    }

    @Test
    void aRetargetMovesAHeldPoseAndHoldsNothingOtherwise() {
        GrugTestPlayerPin.retarget(7, 5, 8);
        assertNull(GrugTestPlayerPin.target());
        GrugTestPlayerPin.hold(1, 2, 3);
        GrugTestPlayerPin.retarget(7, 5, 8);
        assertEquals(7, GrugTestPlayerPin.target().x);
        assertEquals(5, GrugTestPlayerPin.target().y);
        assertEquals(8, GrugTestPlayerPin.target().z);
    }

    @Test
    void aTickHoldsOnlyWhenAPoseIsHeldAndThereIsAPlayer() {
        assertNull(GrugTestPlayerPin.poseFor(true));
        GrugTestPlayerPin.hold(1, 2, 3);
        assertNull(GrugTestPlayerPin.poseFor(false));
        assertEquals(1, GrugTestPlayerPin.poseFor(true).x);
    }

    @Test
    void aTickTailLevelsTheViewOnlyForAPlayerACaptureOrAHoldOwns() {
        // All eight combinations: with no hold only a pending capture with a player present is
        // levelled, so an ordinary player (no capture, no hold) is never touched, and with a hold
        // every player present is.
        assertFalse(GrugTestPlayerPin.levelsTilt(false, false));
        assertFalse(GrugTestPlayerPin.levelsTilt(true, false));
        assertFalse(GrugTestPlayerPin.levelsTilt(false, true));
        assertTrue(GrugTestPlayerPin.levelsTilt(true, true));
        GrugTestPlayerPin.hold(1, 2, 3);
        assertFalse(GrugTestPlayerPin.levelsTilt(false, false));
        assertFalse(GrugTestPlayerPin.levelsTilt(true, false));
        assertTrue(GrugTestPlayerPin.levelsTilt(false, true));
        assertTrue(GrugTestPlayerPin.levelsTilt(true, true));
    }
}
