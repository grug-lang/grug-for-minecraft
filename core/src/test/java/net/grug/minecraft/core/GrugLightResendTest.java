package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Covers the region a dedicated server sends its joined client again in {@link GrugLightResend}.
 */
class GrugLightResendTest {

    @Test
    void nothingIsOwedUntilABlockChanges() {
        GrugLightResend resend = new GrugLightResend();

        assertFalse(resend.pending());
        assertTrue(resend.due().isEmpty());
        assertTrue(resend.due().isEmpty());
    }

    @Test
    void theRegionFollowsTheTickThatMadeTheChange() {
        GrugLightResend resend = new GrugLightResend();
        resend.noteBlock(5, 64, 5);

        assertTrue(resend.pending());
        assertTrue(resend.due().isEmpty(), "the poll of the changing tick sends nothing");
        assertTrue(resend.pending());

        List<int[]> regions = resend.due();

        assertEquals(1, regions.size());
        assertArrayEquals(new int[] {0, 48, 0, 16, 32, 16}, regions.get(0));
        assertFalse(resend.pending());
        assertTrue(resend.due().isEmpty(), "what was sent is not owed again");
    }

    @Test
    void aRegionCoversTheWholeSectionTheChangeFallsIn() {
        GrugLightResend resend = new GrugLightResend();
        // One block at the bottom of a section: the client keeps its light per section, so the
        // whole section is sent and not the three-cell box the change touched (#1956).
        resend.noteBlock(17, 70, 33);
        resend.due();

        List<int[]> regions = resend.due();

        assertEquals(1, regions.size());
        assertArrayEquals(new int[] {16, 64, 32, 16, 16, 16}, regions.get(0));
    }

    @Test
    void aChangeAfterTheWaitStartsTheWaitOver() {
        GrugLightResend resend = new GrugLightResend();
        resend.noteBlock(5, 64, 5);
        assertTrue(resend.due().isEmpty());
        resend.noteBlock(6, 64, 5);

        assertTrue(resend.due().isEmpty(), "the second change's tick has not ended");
        assertArrayEquals(new int[] {0, 48, 0, 16, 32, 16}, resend.due().get(0));
    }

    @Test
    void theBoxGrowsInEveryDirection() {
        GrugLightResend resend = new GrugLightResend();
        resend.noteBlock(5, 64, 5);
        resend.noteBlock(2, 70, 9);
        resend.noteBlock(8, 60, 1);
        resend.due();

        assertArrayEquals(new int[] {0, 48, 0, 16, 32, 16}, resend.due().get(0));
    }

    @Test
    void aBoxOverSeveralChunksIsSplitPerChunk() {
        GrugLightResend resend = new GrugLightResend();
        resend.noteBlock(15, 10, 15);
        resend.noteBlock(15, 10, 16);
        resend.due();

        List<int[]> regions = resend.due();

        assertEquals(4, regions.size());
        assertArrayEquals(new int[] {0, 0, 0, 16, 16, 16}, regions.get(0));
        assertArrayEquals(new int[] {0, 0, 16, 16, 16, 16}, regions.get(1));
        assertArrayEquals(new int[] {16, 0, 0, 16, 16, 16}, regions.get(2));
        assertArrayEquals(new int[] {16, 0, 16, 16, 16, 16}, regions.get(3));
    }

    @Test
    void theRegionStaysInsideTheWorldsHeight() {
        GrugLightResend low = new GrugLightResend();
        low.noteBlock(0, 0, 0);
        low.due();
        List<int[]> atTheBottom = low.due();
        assertEquals(4, atTheBottom.size());
        for (int[] region : atTheBottom) {
            assertEquals(0, region[1], "the section below the world is not sent");
            assertEquals(16, region[4], "the world's first section is whole");
        }
        assertArrayEquals(new int[] {-16, 0, -16, 16, 16, 16}, atTheBottom.get(0));

        GrugLightResend high = new GrugLightResend();
        high.noteBlock(0, 127, 0);
        high.due();
        List<int[]> atTheTop = high.due();
        assertEquals(4, atTheTop.size());
        for (int[] region : atTheTop) {
            assertEquals(112, region[1], "the world's last section is whole");
            assertEquals(16, region[4], "no cell above the world is sent");
        }
    }

    @Test
    void aBlockOutsideTheWorldsHeightOwesNothingToSend() {
        GrugLightResend resend = new GrugLightResend();
        resend.noteBlock(0, 200, 0);
        resend.due();

        assertTrue(resend.due().isEmpty());
        assertFalse(resend.pending());
    }

    @Test
    void theSettleAnswerIsNoUntilTheRegionWentOut() {
        GrugLightResend resend = new GrugLightResend();

        assertFalse(resend.pending(), "nothing is owed, so the world is settled");

        resend.noteBlock(5, 64, 5);
        assertTrue(resend.pending(), "the client does not hold this server's light yet");

        assertTrue(resend.due().isEmpty(), "the poll that only arms the send owes the region");
        assertTrue(resend.pending(), "arming the send is not sending it, so not settled either");

        resend.due();
        assertFalse(resend.pending(), "the region went out, so the next poll may settle");
    }

    @Test
    void theBoxOfTheLastSendIsKept() {
        GrugLightResend resend = new GrugLightResend();
        assertEquals(0, resend.lastBox().length);
        resend.noteBlock(5, 64, 5);
        resend.noteBlock(2, 70, 9);
        resend.due();
        assertEquals(0, resend.lastBox().length, "nothing was sent for the waiting poll");
        resend.due();

        assertArrayEquals(new int[] {1, 63, 4, 6, 71, 10}, resend.lastBox());
    }

    @Test
    void aSettledClientGetsTheRegion() {
        int[] sends = {0};

        GrugLightResend.sendUnlessNotSettled(GrugSettleState.SETTLED, () -> sends[0]++);

        assertEquals(1, sends[0], "a client that settled holds the field the region is cut from");
    }

    @Test
    void aClientThatHasNotSettledWaitsForItsDrain() {
        int[] sends = {0};

        GrugLightResend.sendUnlessNotSettled(GrugSettleState.DRAINING, () -> sends[0]++);

        assertEquals(0, sends[0], "the client's drain would light the region away (#1956)");
    }

    @Test
    void aClientWhoseBlocksDifferGetsTheRegion() {
        int[] sends = {0};

        GrugLightResend.sendUnlessNotSettled(GrugSettleState.BLOCK_MISMATCH, () -> sends[0]++);

        assertEquals(
                1, sends[0], "its frames are idle, so the drain is over and the region repairs it");
    }

    @Test
    void aClientThatCouldNotAnswerStillGetsTheRegion() {
        int[] sends = {0};

        GrugLightResend.sendUnlessNotSettled(null, () -> sends[0]++);

        assertEquals(1, sends[0], "the ask's failure is reported, and the run is not held for it");
    }

    @Test
    void theSectionsOfSeveralBoxesSkipTheChunksBetweenThem() {
        assertTrue(GrugLightResend.sections(List.of()).isEmpty(), "no box owes nothing");
        List<int[]> regions =
                GrugLightResend.sections(
                        List.of(new int[] {5, 64, 5, 6, 65, 6}, new int[] {40, 64, 5, 41, 65, 6}));

        assertEquals(2, regions.size(), "the chunk between the two boxes is not sent");
        assertArrayEquals(new int[] {0, 64, 0, 16, 16, 16}, regions.get(0));
        assertArrayEquals(new int[] {32, 64, 0, 16, 16, 16}, regions.get(1));
    }

    @Test
    void theSectionsOfOneBoxSpanEachChunkItReaches() {
        List<int[]> regions = GrugLightResend.sections(List.of(new int[] {15, 70, 15, 16, 71, 16}));

        assertEquals(4, regions.size());
        assertArrayEquals(new int[] {0, 64, 0, 16, 16, 16}, regions.get(0));
        assertArrayEquals(new int[] {0, 64, 16, 16, 16, 16}, regions.get(1));
        assertArrayEquals(new int[] {16, 64, 0, 16, 16, 16}, regions.get(2));
        assertArrayEquals(new int[] {16, 64, 16, 16, 16, 16}, regions.get(3));
    }
}
