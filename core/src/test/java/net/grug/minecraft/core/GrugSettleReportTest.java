package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GrugSettleReportTest {
    private static final String PREFIX = " The last world_settled answer was false because ";
    private static final String COUNTS =
            ". First failing stage of the false answers since the test started, as later stages are"
                    + " not read: ";

    @BeforeEach
    void reset() {
        GrugSettleReport.reset();
        GrugSettleReport.frame(false, false, false, false, 0);
        GrugSettleReport.reset();
        GrugLightSync.forgetRoom();
    }

    @Test
    void nothingReportedOrSettledAddsNothing() {
        assertEquals("", GrugSettleReport.suffix());
        assertTrue(GrugSettleReport.server(false, false, false, false));
        assertTrue(GrugSettleReport.roomLight(true));
        assertTrue(GrugSettleReport.client(false, false, true, true, true, 0));
        assertEquals("", GrugSettleReport.suffix());
    }

    @Test
    void aSettledAnswerKeepsTheFalseOneBeforeIt() {
        GrugSettleReport.hand();
        assertTrue(GrugSettleReport.client(false, false, true, true, true, 0));
        assertTrue(GrugSettleReport.client(false, false, true, true, true, 0));
        assertEquals(
                " The last false world_settled answer, followed by 2 settled ones, was false"
                        + " because the hand moved"
                        + COUNTS
                        + "hand 1.",
                GrugSettleReport.suffix());
        // A new false answer is the last one again, and a new test starts with none.
        GrugSettleReport.hand();
        assertTrue(GrugSettleReport.suffix().startsWith(PREFIX + "the hand moved."));
        GrugSettleReport.reset();
        assertEquals("", GrugSettleReport.suffix());
    }

    @Test
    void namesWhatTheServerLightEngineHolds() {
        assertFalse(GrugSettleReport.server(true, true, true, true));
        assertEquals(
                PREFIX
                        + "the server light engine holds propagation work, queued tasks, a"
                        + " scheduled batch, inbound checks"
                        + COUNTS
                        + "server light 1.",
                GrugSettleReport.suffix());
        assertFalse(GrugSettleReport.server(false, false, false, true));
        assertEquals(
                PREFIX
                        + "the server light engine holds inbound checks"
                        + COUNTS
                        + "server light 2.",
                GrugSettleReport.suffix());
    }

    @Test
    void namesTheRoomSectionThatDiffers() {
        // Two sections, both differing: the message names the first.
        GrugLightSync.oweRoom(16, 32, 48, 32, 32, 48);
        byte[] lit = new byte[2048];
        lit[0] = 0x21;
        lit[5] = 0x30;
        assertFalse(
                GrugSettleReport.roomLight(
                        GrugLightSync.roomSettled((x, y, z) -> lit, (x, y, z) -> null)));
        assertEquals(
                PREFIX
                        + "the client's room light differs: section 1 2 3, 3 levels"
                        + COUNTS
                        + "room light 1.",
                GrugSettleReport.suffix());
        GrugLightSync.forgetRoom();
    }

    @Test
    void namesEveryClientPartThatIsFalseAndCountsThem() {
        GrugSettleReport.hand();
        assertFalse(GrugSettleReport.client(true, true, false, false, false, 0));
        assertEquals(
                PREFIX
                        + "a resource reload is running, the client light engine has work, light"
                        + " packets are queued, the frames are not idle (last busy: a moving"
                        + " hand, 0 frames ago; 0 frames drawn since the previous false answer, 0"
                        + " in this test), a test's block is still owed to the client"
                        + COUNTS
                        + "hand 1, resource reload 1, client light 1, frames 1, test blocks 1.",
                GrugSettleReport.suffix());
        assertFalse(GrugSettleReport.client(false, false, false, true, true, 0));
        assertTrue(GrugSettleReport.suffix().startsWith(PREFIX + "light packets are queued."));
        assertFalse(GrugSettleReport.client(false, true, true, true, true, 0));
        assertTrue(
                GrugSettleReport.suffix().startsWith(PREFIX + "the client light engine has work."));
    }

    @Test
    void namesWhyTheLastBusyFrameWasBusy() {
        assertBusyFrame("chunk rebuilds", true, false, true, false, 0);
        assertBusyFrame("a moving hand", false, true, true, false, 0);
        assertBusyFrame("a moved camera", false, false, true, false, 0);
        assertBusyFrame("an owed block", false, false, false, true, 0);
        assertBusyFrame("a screen change", false, false, false, false, 7);
        // An idle frame after it leaves the last busy one named, one frame older.
        GrugSettleReport.frame(false, false, false, false, 7);
        GrugSettleReport.client(false, false, true, false, true, 7);
        assertContains("(last busy: a screen change, 1 frames ago; 1 frames drawn since");
    }

    @Test
    void namesACallBetweenFramesAndAStalledRenderer() {
        GrugSettleReport.frame(false, false, false, false, 0);
        GrugSettleReport.busy("a placed block");
        GrugSettleReport.client(false, false, true, false, true, 0);
        GrugSettleReport.client(false, false, true, false, true, 0);
        assertContains(
                "(last busy: a placed block, 0 frames ago; 0 frames drawn since the previous false"
                        + " answer, 1 in this test)");
    }

    @Test
    void namesAScreenThatNoFrameHasDrawn() {
        GrugSettleReport.client(false, false, true, false, true, 9);
        assertContains("because the screen changed with no frame drawn since, the frames");
    }

    private static void assertContains(String text) {
        assertTrue(GrugSettleReport.suffix().contains(text), GrugSettleReport.suffix());
    }

    private static void assertBusyFrame(
            String why,
            boolean rendererBusy,
            boolean handMoved,
            boolean busy,
            boolean blocksPending,
            long screen) {
        GrugSettleReport.frame(rendererBusy, handMoved, busy, blocksPending, screen);
        GrugSettleReport.client(false, false, true, false, true, screen);
        assertContains("(last busy: " + why + ", 0 frames ago;");
    }
}
