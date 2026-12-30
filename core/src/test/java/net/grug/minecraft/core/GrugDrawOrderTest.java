package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

class GrugDrawOrderTest {
    @Test
    void ordersByXThenYThenZWhateverTheStartingOrder() {
        int[] a = {-1, 5, 5};
        int[] b = {0, 1, 9};
        int[] c = {0, 2, 0};
        int[] d = {0, 2, 1};
        for (List<int[]> start :
                Arrays.asList(Arrays.asList(d, c, b, a), Arrays.asList(c, a, d, b))) {
            List<int[]> entries = new ArrayList<>(start);
            GrugDrawOrder.sortByPosition(entries, p -> p[0], p -> p[1], p -> p[2]);
            assertEquals(Arrays.asList(a, b, c, d), entries);
        }
    }
}
