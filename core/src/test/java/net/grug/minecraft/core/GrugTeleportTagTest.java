package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

class GrugTeleportTagTest {
    @Test
    void everyTeleportOfACycleNamesItsOwnX() {
        for (double x : new double[] {0.0, -17.5, 37.5, 100000.5}) {
            Set<Double> seen = new HashSet<>();
            for (int i = 0; i < GrugTeleportTag.CYCLE; i++) {
                double tagged = GrugTeleportTag.x(x);
                assertTrue(seen.add(tagged), "a repeated tag at " + x);
                assertEquals(x, tagged, 1.0e-6);
                assertTrue(tagged > x, "a tag must not move a block edge into the block before");
            }
        }
    }
}
