package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

class GrugSlabStairsTest {
    /** A stair beside the stair under test, as a step and its metadata. */
    private static GrugSlabStairs.Neighbors beside(int[]... stairs) {
        return (dx, dz) -> {
            for (int[] stair : stairs) {
                if (stair[0] == dx && stair[1] == dz) return stair[2];
            }
            return -1;
        };
    }

    private static final GrugBox BASE = new GrugBox(0, 0, 0, 1, 0.5, 1);
    private static final GrugBox EAST_STEP = new GrugBox(0.5, 0.5, 0, 1, 1, 1);

    @Test
    void aPlacementPicksTheHalfFromTheClick() {
        assertEquals(1, GrugSlabStairs.slabPlacement(0, 0.0F));
        assertEquals(0, GrugSlabStairs.slabPlacement(1, 1.0F));
        assertEquals(0, GrugSlabStairs.slabPlacement(2, 0.5F));
        assertEquals(1, GrugSlabStairs.slabPlacement(2, 0.75F));
        assertEquals(GrugSlabStairs.UPSIDE_DOWN, GrugSlabStairs.upsideDownBit(0, 0.0F));
        assertEquals(0, GrugSlabStairs.upsideDownBit(1, 1.0F));
    }

    @Test
    void aStairFacesTheWayThePlayerLooks() {
        assertEquals(2, GrugSlabStairs.stairFacing(0.0F));
        assertEquals(1, GrugSlabStairs.stairFacing(90.0F));
        assertEquals(3, GrugSlabStairs.stairFacing(180.0F));
        assertEquals(0, GrugSlabStairs.stairFacing(-90.0F));
    }

    @Test
    void aSecondSlabJoinsOnlyFromTheFreeSide() {
        assertTrue(GrugSlabStairs.joinsClickedSlab(0, 1));
        assertTrue(GrugSlabStairs.joinsClickedSlab(1, 0));
        assertFalse(GrugSlabStairs.joinsClickedSlab(0, 0));
        assertFalse(GrugSlabStairs.joinsClickedSlab(1, 1));
        assertFalse(GrugSlabStairs.joinsClickedSlab(GrugSlabStairs.DOUBLE_SLAB, 1));
    }

    @Test
    void aSlabIsItsHalfAndADoubledOneTheWholeBlock() {
        assertEquals(BASE, GrugSlabStairs.slabBox(0));
        assertEquals(new GrugBox(0, 0.5, 0, 1, 1, 1), GrugSlabStairs.slabBox(1));
        assertEquals(new GrugBox(0, 0, 0, 1, 1, 1), GrugSlabStairs.slabBox(2));
    }

    @Test
    void aLoneStairHasItsStepOnTheSideItFaces() {
        GrugBox[] steps = {
            EAST_STEP,
            new GrugBox(0, 0.5, 0, 0.5, 1, 1),
            new GrugBox(0, 0.5, 0.5, 1, 1, 1),
            new GrugBox(0, 0.5, 0, 1, 1, 0.5),
        };
        for (int facing = 0; facing < 4; facing++) {
            assertEquals(
                    Arrays.asList(BASE, steps[facing]),
                    GrugSlabStairs.stairBoxes(facing, beside()));
        }
        assertEquals(
                Arrays.asList(new GrugBox(0, 0.5, 0, 1, 1, 1), new GrugBox(0.5, 0, 0, 1, 0.5, 1)),
                GrugSlabStairs.stairBoxes(4, beside()));
    }

    @Test
    void aStairTurningBehindMakesAnOuterCorner() {
        // An east stair with a north stair to its east keeps only the north east quarter.
        List<GrugBox> corner = Arrays.asList(BASE, new GrugBox(0.5, 0.5, 0, 1, 1, 0.5));
        assertEquals(corner, GrugSlabStairs.stairBoxes(0, beside(new int[] {1, 0, 3})));
        // Unless an identical stair to the south continues the straight run.
        assertEquals(
                Arrays.asList(BASE, EAST_STEP),
                GrugSlabStairs.stairBoxes(0, beside(new int[] {1, 0, 3}, new int[] {0, 1, 0})));
    }

    @Test
    void aStairTurningInFrontMakesAnInnerCorner() {
        List<GrugBox> corner = Arrays.asList(BASE, EAST_STEP, new GrugBox(0, 0.5, 0, 0.5, 1, 0.5));
        assertEquals(corner, GrugSlabStairs.stairBoxes(0, beside(new int[] {-1, 0, 3})));
        assertEquals(
                Arrays.asList(BASE, EAST_STEP),
                GrugSlabStairs.stairBoxes(0, beside(new int[] {-1, 0, 3}, new int[] {0, -1, 0})));
    }

    @Test
    void aStairAlongTheSameAxisOrHungTheOtherWayMakesNoCorner() {
        assertEquals(
                Arrays.asList(BASE, EAST_STEP),
                GrugSlabStairs.stairBoxes(0, beside(new int[] {1, 0, 1}, new int[] {-1, 0, 7})));
    }

    @Test
    void aHalfSlabIsSolidOnlyBelowOrAboveAndADoubledOneEverywhere() {
        for (int side = 0; side < 6; side++) {
            assertEquals(side == 0, GrugSlabStairs.slabSideSolid(0, side));
            assertEquals(side == 1, GrugSlabStairs.slabSideSolid(1, side));
            assertTrue(GrugSlabStairs.slabSideSolid(GrugSlabStairs.DOUBLE_SLAB, side));
        }
    }

    @Test
    void aStairIsSolidOnlyOnItsFlatSide() {
        for (int side = 0; side < 6; side++) {
            assertEquals(side == 0, GrugSlabStairs.stairSideSolid(3, side));
            assertEquals(side == 1, GrugSlabStairs.stairSideSolid(7, side));
        }
    }
}
