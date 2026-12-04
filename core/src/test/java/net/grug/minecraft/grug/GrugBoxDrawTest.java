package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Covers what a frame pass records for a box: the texture and the box's six numbers. */
class GrugBoxDrawTest {

    @Test
    void aDrawCarriesItsTextureAndBox() {
        GrugBoxDraw draw =
                new GrugBoxDraw(
                        "buildcraft/assets/grug/textures/block/pump_tube.png",
                        0.25,
                        -3.01,
                        0.25,
                        0.75,
                        -0.01,
                        0.75);

        assertEquals("buildcraft/assets/grug/textures/block/pump_tube.png", draw.texture());
        assertEquals(0.25, draw.x1());
        assertEquals(-3.01, draw.y1());
        assertEquals(0.25, draw.z1());
        assertEquals(0.75, draw.x2());
        assertEquals(-0.01, draw.y2());
        assertEquals(0.75, draw.z2());
    }

    @Test
    void aBoxOfOneBlockCoversOneCubeOnEveryAxis() {
        GrugBoxDraw draw = new GrugBoxDraw("a/assets/box.png", 0.25, 0.5, 0.75, 1.25, 1.5, 1.75);

        assertEquals(1, draw.cubesX());
        assertEquals(1, draw.cubesY());
        assertEquals(1, draw.cubesZ());
    }

    @Test
    void aBoxCoveringPartOfABlockCoversOneCube() {
        // The reference's loop runs while its index is below the size, so a fraction is one cube
        // showing that part of the image.
        GrugBoxDraw draw = new GrugBoxDraw("a/assets/box.png", 0, 0, 0, 0.5, 0.125, 0.999);

        assertEquals(1, draw.cubesX());
        assertEquals(1, draw.cubesY());
        assertEquals(1, draw.cubesZ());
    }

    @Test
    void aBoxCoveringSeveralBlocksCoversOneCubePerBlock() {
        GrugBoxDraw draw = new GrugBoxDraw("a/assets/box.png", -0.5, 0.0, -0.5, 1.5, 1.5, 1.5);

        assertEquals(2, draw.cubesX());
        assertEquals(2, draw.cubesY());
        assertEquals(2, draw.cubesZ());
    }

    @Test
    void aBoxWithAFractionPastWholeBlocksCoversOneMoreCube() {
        GrugBoxDraw draw = new GrugBoxDraw("a/assets/box.png", 0, 0, 0, 2.25, 3, 1);

        assertEquals(3, draw.cubesX());
        assertEquals(3, draw.cubesY());
        assertEquals(1, draw.cubesZ());
    }

    @Test
    void aZeroSizeAxisCoversNoCubeSoNothingIsDrawn() {
        // A plate is a shape, so the call is accepted; the loader has no cube to draw on the axis
        // with no extent, and the pass records nothing that axis can draw.
        GrugBoxDraw draw = new GrugBoxDraw("a/assets/box.png", 0.5, 0.5, 0.5, 0.5, 1.0, 1.0);

        assertEquals(0, draw.cubesX());
        assertEquals(1, draw.cubesY());
        assertEquals(1, draw.cubesZ());
    }

    @Test
    void aDrawsCubeCountIsTheProductOfItsAxes() {
        GrugBoxDraw draw = new GrugBoxDraw("a/assets/box.png", 0, 0, 0, 2.25, 3, 1);

        assertEquals(9L, draw.cubeCount());
    }

    @Test
    void aPlatesCubeCountIsZeroOnEveryAxis() {
        // A plate is a shape, so the call is accepted, and the pass records nothing on the axis
        // with no extent whichever of the three it is.
        GrugBoxDraw xPlate = new GrugBoxDraw("a/assets/box.png", 0.5, 0.5, 0.5, 0.5, 1.0, 1.0);
        GrugBoxDraw yPlate = new GrugBoxDraw("a/assets/box.png", 0.5, 0.5, 0.5, 1.0, 0.5, 1.0);
        GrugBoxDraw zPlate = new GrugBoxDraw("a/assets/box.png", 0.5, 0.5, 0.5, 1.0, 1.0, 0.5);

        assertEquals(0L, xPlate.cubeCount());
        assertEquals(0L, yPlate.cubeCount());
        assertEquals(0L, zPlate.cubeCount());
    }

    @Test
    void aPlatesCubeCountIsZeroAndStaysComparableWithTheLimit() {
        GrugBoxDraw plate = new GrugBoxDraw("a/assets/box.png", 0.5, 0.5, 0.5, 0.5, 1.0, 1.0);
        assertEquals(0L, plate.cubeCount());

        // The axes saturate the int cast, so the product is widened before multiplying; it still
        // says "far past the limit" instead of wrapping to a count below it.
        GrugBoxDraw huge = new GrugBoxDraw("a/assets/box.png", 0, 0, 0, 1e30, 1e30, 1e30);
        assertTrue(huge.cubeCount() > GrugBoxDraw.MAX_CUBES);
    }

    @Test
    void aDrawNamesItsTextureInItsText() {
        assertEquals(
                "GrugBoxDraw[a/assets/box.png]",
                new GrugBoxDraw("a/assets/box.png", 0, 0, 0, 1, 1, 1).toString());
    }
}
