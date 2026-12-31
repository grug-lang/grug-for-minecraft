package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class GrugOrientationTest {

    @Test
    void savesEveryOrientationAndDefaultsToSouthUp() {
        assertEquals(3, GrugOrientation.forward(0));
        assertEquals(1, GrugOrientation.up(0));
        for (int forward = 0; forward < 6; forward++) {
            for (int up = 0; up < 6; up++) {
                if (forward / 2 == up / 2) {
                    assertNotNull(GrugOrientation.problem(forward, up));
                    continue;
                }
                assertNull(GrugOrientation.problem(forward, up));
                double saved = GrugOrientation.pack(forward, up);
                assertEquals(forward, GrugOrientation.forward(saved));
                assertEquals(up, GrugOrientation.up(saved));
                int[] turns = GrugOrientation.quarterTurns(forward, up);
                assertEquals(forward, GrugQuad.turnedSide(3, turns[0], turns[1], turns[2]));
                assertEquals(up, GrugQuad.turnedSide(1, turns[0], turns[1], turns[2]));
            }
        }
        assertNotNull(GrugOrientation.problem(6, 1));
        assertNotNull(GrugOrientation.problem(1.5, 2));
        assertNotNull(GrugOrientation.problem(-1, 2));
    }

    @Test
    void facesThePlayerAndTurns() {
        int[] facing = {2, 5, 3, 4};
        for (int quarter = 0; quarter < 4; quarter++) {
            double saved = GrugOrientation.facingPlayer(quarter * 90, 0);
            assertEquals(facing[quarter], GrugOrientation.forward(saved));
        }
        assertEquals(GrugOrientation.pack(1, 3), GrugOrientation.facingPlayer(0, 80));
        assertEquals(GrugOrientation.pack(0, 3), GrugOrientation.facingPlayer(0, -80));
        assertArrayEquals(
                new int[] {4, 3, 5, 2, 1},
                new int[] {
                    GrugOrientation.turned(2, 1),
                    GrugOrientation.turned(4, 1),
                    GrugOrientation.turned(3, 1),
                    GrugOrientation.turned(5, 1),
                    GrugOrientation.turned(1, 1)
                });
    }
}
