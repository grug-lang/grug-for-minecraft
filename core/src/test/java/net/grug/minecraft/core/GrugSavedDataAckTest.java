package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

/** The decision a travel's per-position saved-data wait is made of (#3101). */
class GrugSavedDataAckTest {
    @Test
    void aPositionRoundTripsThroughItsKey() {
        int[][] positions = {
            {37, 72, 28},
            {-1, 0, -1},
            {-30000000, 0, 30000000},
            {30000000, 255, -30000000},
            {0, 255, 0},
        };
        for (int[] at : positions) {
            long key = GrugSavedDataAck.position(at[0], at[1], at[2]);
            assertEquals(
                    at[0], GrugSavedDataAck.x(key), "x of " + at[0] + "," + at[1] + "," + at[2]);
            assertEquals(
                    at[1], GrugSavedDataAck.y(key), "y of " + at[0] + "," + at[1] + "," + at[2]);
            assertEquals(
                    at[2], GrugSavedDataAck.z(key), "z of " + at[0] + "," + at[1] + "," + at[2]);
        }
    }

    @Test
    void twoPositionsShareNoKey() {
        assertTrue(
                GrugSavedDataAck.position(1, 2, 3) != GrugSavedDataAck.position(3, 2, 1),
                "x and z must not swap into the same key");
        assertTrue(
                GrugSavedDataAck.position(1, 2, 3) != GrugSavedDataAck.position(2, 1, 3),
                "a height difference must change the key");
        assertTrue(
                GrugSavedDataAck.position(-1, 2, 3) != GrugSavedDataAck.position(0, 2, 3),
                "a negative coordinate must not collapse onto zero");
    }

    @Test
    void onlyThePositionsWhoseOwnAnswerIsShortAreUnconfirmed() {
        Map<Long, Long> required = new LinkedHashMap<>();
        required.put(GrugSavedDataAck.position(1, 2, 3), 41L);
        required.put(GrugSavedDataAck.position(4, 5, 6), 42L);
        required.put(GrugSavedDataAck.position(7, 8, 9), 43L);
        Map<Long, Long> applied = new LinkedHashMap<>();
        applied.put(GrugSavedDataAck.position(1, 2, 3), 41L);
        applied.put(GrugSavedDataAck.position(4, 5, 6), 40L);
        applied.put(GrugSavedDataAck.position(7, 8, 9), 99L);

        Map<Long, Long> missing =
                GrugSavedDataAck.unconfirmed(required, key -> applied.getOrDefault(key, 0L));

        assertEquals(1, missing.size(), missing.toString());
        assertEquals(42L, missing.get(GrugSavedDataAck.position(4, 5, 6)));
    }

    @Test
    void aPositionTheClientNeverAnsweredIsUnconfirmed() {
        Map<Long, Long> required = new LinkedHashMap<>();
        required.put(GrugSavedDataAck.position(1, 2, 3), 7L);

        Map<Long, Long> missing = GrugSavedDataAck.unconfirmed(required, key -> 0L);

        assertEquals(required, missing);
    }

    @Test
    void everyPositionAnsweredLeavesNothingToResend() {
        Map<Long, Long> required = new LinkedHashMap<>();
        required.put(GrugSavedDataAck.position(1, 2, 3), 7L);
        required.put(GrugSavedDataAck.position(4, 5, 6), 8L);

        assertTrue(GrugSavedDataAck.unconfirmed(required, key -> 8L).isEmpty());
        assertTrue(GrugSavedDataAck.unconfirmed(new LinkedHashMap<>(), key -> 0L).isEmpty());
    }
}
