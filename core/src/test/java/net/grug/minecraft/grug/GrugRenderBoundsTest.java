package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Covers the one visibility decision a loader makes about a declared render volume: whether any
 * part of a box is inside the frame's planes.
 *
 * <p>The planes here are the six half-spaces of a box-shaped view, minus five to five across x and
 * y and nought to ten along z, so each face a box can be tested against has a name a failure says
 * out loud. A real frustum is the same arithmetic with slanted planes.
 */
class GrugRenderBoundsTest {

    /** The normals and offsets of that view, in the order a framebuffer's frustum holds them. */
    private static final float[][] VIEW = {
        {1, 0, 0, 5}, // x >= -5
        {-1, 0, 0, 5}, // x <= 5
        {0, 1, 0, 5}, // y >= -5
        {0, -1, 0, 5}, // y <= 5
        {0, 0, 1, 0}, // z >= 0
        {0, 0, -1, 10}, // z <= 10
    };

    private static GrugRenderBounds.Box box(
            double x1, double y1, double z1, double x2, double y2, double z2) {
        return new GrugRenderBounds.Box(x1, y1, z1, x2, y2, z2);
    }

    private static boolean visible(GrugRenderBounds.Box box) {
        return GrugRenderBounds.visible(VIEW, 0.0, 0.0, 0.0, box);
    }

    @Test
    void aBoxFullyInsideEveryPlaneIsVisible() {
        assertTrue(visible(box(1, 1, 1, 2, 2, 2)));
    }

    @Test
    void aBoxFullyBehindTheNearPlaneIsNotVisible() {
        // The whole box is at negative z, which is behind the camera.
        assertFalse(visible(box(1, 1, -3, 2, 2, -1)));
    }

    @Test
    void aBoxFullyBehindTheFarPlaneIsNotVisible() {
        assertFalse(visible(box(1, 1, 11, 2, 2, 12)));
    }

    @Test
    void aBoxBeyondOneSideIsNotVisible() {
        assertFalse(visible(box(-10, 1, 1, -6, 2, 2)));
        assertFalse(visible(box(6, 1, 1, 10, 2, 2)));
        assertFalse(visible(box(1, -10, 1, 2, -6, 2)));
        assertFalse(visible(box(1, 6, 1, 2, 10, 2)));
    }

    @Test
    void aBoxStraddlingEachPlaneIsVisible() {
        // One box crosses each of the six planes and is otherwise inside the view, so every plane
        // has an arm where the p-vertex is behind it and the box is still visible.
        assertTrue(visible(box(-6, 1, 1, -4, 2, 2)), "the left plane");
        assertTrue(visible(box(4, 1, 1, 6, 2, 2)), "the right plane");
        assertTrue(visible(box(1, -6, 1, 2, -4, 2)), "the bottom plane");
        assertTrue(visible(box(1, 4, 1, 2, 6, 2)), "the top plane");
        assertTrue(visible(box(1, 1, -1, 2, 2, 1)), "the near plane");
        assertTrue(visible(box(1, 1, 9, 2, 2, 11)), "the far plane");
    }

    @Test
    void aBoxTouchingAPlaneIsVisible() {
        // A corner exactly on a plane is inside it, which is what makes a plate on the near plane
        // draw rather than flicker as the camera moves.
        assertTrue(visible(box(1, 1, 0, 2, 2, 2)));
        assertTrue(visible(box(1, 1, 1, 2, 2, 10)));
    }

    @Test
    void aBoxThatContainsTheEyeIsVisible() {
        assertTrue(visible(box(-1, -1, -1, 1, 1, 1)));
    }

    @Test
    void aBoxAroundTheEyeIsVisibleWhereTheEyeIs() {
        // The planes are in eye space, so the same box is in front of a camera at the origin only
        // when the camera's position moves the box there.
        GrugRenderBounds.Box around = box(19, -1, 4, 21, 1, 6);

        assertFalse(visible(around), "the box sits far to the right of a camera at the origin");
        assertTrue(GrugRenderBounds.visible(VIEW, 20.0, 0.0, 5.0, around));
    }

    @Test
    void aBoxWithNoExtentIsStillAVolume() {
        // A point, a line and a plate are shapes a loader draws, so they are tested like a box.
        assertTrue(visible(box(1, 1, 1, 1, 1, 1)), "a point");
        assertTrue(visible(box(1, 1, 1, 1, 2, 2)), "a line");
        assertTrue(visible(box(1, 1, 1, 2, 1, 2)), "a plate");
    }

    @Test
    void aBoxTheWrongWayRoundIsNotVisible() {
        // No point is inside a box whose near corner is past its far one.
        assertFalse(visible(box(2, 2, 2, 1, 1, 1)));
    }

    @Test
    void aBoxWithANonFiniteCornerIsNotVisible() {
        assertFalse(visible(box(Double.NaN, 1, 1, 2, 2, 2)));
        assertFalse(visible(box(1, 1, 1, 2, Double.POSITIVE_INFINITY, 2)));
        assertFalse(visible(box(1, Double.NEGATIVE_INFINITY, 1, 2, 2, 2)));
    }

    @Test
    void aViewWithNoPlanesCullsNothing() {
        // A host with no camera has nothing to test against, and a box the wrong way round is
        // still not a volume.
        assertTrue(GrugRenderBounds.visible(null, 0.0, 0.0, 0.0, box(1, 1, 1, 2, 2, 2)));
        assertTrue(GrugRenderBounds.visible(new float[0][], 0.0, 0.0, 0.0, box(1, 1, 1, 2, 2, 2)));
        assertFalse(GrugRenderBounds.visible(null, 0.0, 0.0, 0.0, box(2, 2, 2, 1, 1, 1)));
    }

    @Test
    void theViewCarriesItsPlanesAndEye() {
        GrugRenderBounds.View view = new GrugRenderBounds.View(VIEW, 20.0, 0.0, 5.0);

        assertTrue(GrugRenderBounds.visible(view, box(19, -1, 4, 21, 1, 6)));
        assertFalse(GrugRenderBounds.visible(view, box(1, 1, 1, 2, 2, 2)));
        assertTrue(
                GrugRenderBounds.visible(GrugRenderBounds.View.EVERYTHING, box(1, 1, 1, 2, 2, 2)),
                "a view with no planes culls nothing");
        assertTrue(GrugRenderBounds.visible(null, box(1, 1, 1, 2, 2, 2)));
        assertFalse(GrugRenderBounds.visible(null, box(2, 2, 2, 1, 1, 1)));
    }

    @Test
    void aBoxMovesByItsOffsets() {
        GrugRenderBounds.Box moved = box(0, 1, 2, 3, 4, 5).moved(10, -1, 0.5);

        assertEquals(10.0, moved.x1);
        assertEquals(0.0, moved.y1);
        assertEquals(2.5, moved.z1);
        assertEquals(13.0, moved.x2);
        assertEquals(3.0, moved.y2);
        assertEquals(5.5, moved.z2);
    }

    @Test
    void aBoxKnowsWhenItHasNoInside() {
        assertFalse(box(0, 0, 0, 1, 1, 1).isEmpty());
        assertTrue(box(1, 0, 0, 0, 1, 1).isEmpty());
        assertTrue(box(0, 1, 0, 1, 0, 1).isEmpty());
        assertTrue(box(0, 0, 1, 1, 1, 0).isEmpty());
        // Every corner has to be a number a comparison can order: one non-finite corner of each
        // pair is enough to say so, and each is named so a missed one shows which.
        assertTrue(box(Double.NaN, 0, 0, 1, 1, 1).isEmpty());
        assertTrue(box(0, Double.POSITIVE_INFINITY, 0, 1, 1, 1).isEmpty());
        assertTrue(box(0, 0, Double.NEGATIVE_INFINITY, 1, 1, 1).isEmpty());
        assertTrue(box(0, 0, 0, Double.NaN, 1, 1).isEmpty());
        assertTrue(box(0, 0, 0, 1, Double.POSITIVE_INFINITY, 1).isEmpty());
        assertTrue(box(0, 0, 0, 1, 1, Double.NEGATIVE_INFINITY).isEmpty());
        // A corner pair an infinity does order, as two equal infinities do, still fails the
        // finiteness test: a case where the ordering does not fail first, so the finiteness of each
        // pair is the check that answers.
        assertTrue(box(Double.POSITIVE_INFINITY, 0, 0, Double.POSITIVE_INFINITY, 1, 1).isEmpty());
        assertTrue(box(0, 0, 0, Double.POSITIVE_INFINITY, 1, 1).isEmpty());
        assertTrue(box(0, 0, 0, 1, 1, Double.POSITIVE_INFINITY).isEmpty());
    }
}
