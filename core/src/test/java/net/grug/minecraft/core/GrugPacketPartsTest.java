package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import java.util.List;

class GrugPacketPartsTest {

    private static final byte[] PAYLOAD = {1, 2, 3, 4, 5};

    @Test
    void partsJoinBackIntoThePayload() {
        List<byte[]> parts = GrugPacketParts.split(PAYLOAD, 2);
        assertEquals(3, parts.size());
        GrugPacketParts joiner = new GrugPacketParts();
        assertNull(joiner.join(0, 3, parts.get(0)));
        assertNull(joiner.join(1, 3, parts.get(1)));
        assertArrayEquals(PAYLOAD, joiner.join(2, 3, parts.get(2)));
    }

    @Test
    void aPartWhoseEarlierPartsNeverCameIsDropped() {
        GrugPacketParts joiner = new GrugPacketParts();
        assertNull(joiner.join(1, 2, new byte[] {2}));
        assertNull(joiner.join(0, 3, new byte[] {1}));
        assertNull(joiner.join(2, 3, new byte[] {3}));
        // The gap threw away the first part too, so the second alone completes nothing.
        assertNull(joiner.join(1, 3, new byte[] {2}));
    }

    @Test
    void aNewPayloadReplacesAnUnfinishedOne() {
        GrugPacketParts joiner = new GrugPacketParts();
        assertNull(joiner.join(0, 2, new byte[] {9}));
        assertNull(joiner.join(0, 2, new byte[] {1}));
        assertArrayEquals(new byte[] {1, 2}, joiner.join(1, 2, new byte[] {2}));
    }
}
