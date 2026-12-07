package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Covers the three answers a settle ask gives and the wire value each one carries (#1664). */
class GrugSettleStateTest {

    @Test
    void eachAnswerKeepsItsOwnWireValue() {
        assertEquals((byte) 0, GrugSettleState.DRAINING.wire());
        assertEquals((byte) 1, GrugSettleState.SETTLED.wire());
        assertEquals((byte) 2, GrugSettleState.BLOCK_MISMATCH.wire());
    }

    @Test
    void aWireValueReadsBackAsTheAnswerItNames() {
        assertSame(GrugSettleState.DRAINING, GrugSettleState.fromWire((byte) 0));
        assertSame(GrugSettleState.SETTLED, GrugSettleState.fromWire((byte) 1));
        assertSame(GrugSettleState.BLOCK_MISMATCH, GrugSettleState.fromWire((byte) 2));
        assertNull(GrugSettleState.fromWire((byte) 3), "a value this build does not know");
        assertNull(GrugSettleState.fromWire((byte) -1));
    }

    @Test
    void onlyTheSettledAnswerCountsAsSettled() {
        assertTrue(GrugSettleState.SETTLED.settled());
        assertFalse(GrugSettleState.DRAINING.settled());
        assertFalse(GrugSettleState.BLOCK_MISMATCH.settled());
    }
}
