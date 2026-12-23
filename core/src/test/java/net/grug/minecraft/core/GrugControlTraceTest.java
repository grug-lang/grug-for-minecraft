package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

class GrugControlTraceTest {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final PrintStream original = System.out;
    private final List<Runnable> watchdogs = new ArrayList<>();

    @BeforeEach
    void capture() {
        GrugControlTrace.reset();
        System.setOut(new PrintStream(out, true));
    }

    @AfterEach
    void restore() {
        System.setOut(original);
        GrugControlTrace.reset();
    }

    private static byte[] call(long id) {
        return GrugControlWire.callRequest(id, GrugControlWire.CALL_CLOSE_SCREEN, "", 0, 0, 0);
    }

    @Test
    void onlyRequestsAreRemembered() {
        GrugControlTrace.written(GrugControlWire.runEnd());
        GrugControlTrace.written(GrugControlWire.answerNumber(3, 1));
        GrugControlTrace.read(GrugControlWire.runEnd(), watchdogs::add);
        GrugControlTrace.read(GrugControlWire.answerNumber(3, 1));
        assertEquals("", out.toString());
        assertTrue(watchdogs.isEmpty());
    }

    @Test
    void anUnansweredRequestNamesTheLastOneWritten() {
        GrugControlTrace.written(call(7));
        assertEquals("", out.toString());
        GrugControlTrace.unanswered(8);
        assertTrue(
                out.toString()
                        .contains(
                                "request 8 went unanswered; the last request written was 7 on "
                                        + Thread.currentThread().getName()));
    }

    @Test
    void consecutiveReadsAreQuiet() {
        GrugControlTrace.read(call(7), watchdogs::add);
        GrugControlTrace.read(
                GrugControlWire.captureRequest(8, 0, 0, 1, 1, 0, 0, 0), watchdogs::add);
        assertEquals("", out.toString());
    }

    @Test
    void aGapOrARepeatIsPrinted() {
        GrugControlTrace.read(call(7), watchdogs::add);
        GrugControlTrace.read(call(9), watchdogs::add);
        GrugControlTrace.read(call(9), watchdogs::add);
        assertTrue(out.toString().contains("wire: request 9 read after request 7 on "));
        assertTrue(out.toString().contains("wire: request 9 read after request 9 on "));
    }

    @Test
    void aPerformedRequestReportsNoStall() {
        GrugControlTrace.read(call(4), watchdogs::add);
        GrugControlTrace.performing(call(4));
        out.reset();
        watchdogs.get(0).run();
        assertEquals("", out.toString());
    }

    @Test
    void aRequestNobodyPerformsPrintsTheGameThreadsStack() {
        GrugControlTrace.onGameThread();
        GrugControlTrace.read(call(5), watchdogs::add);
        watchdogs.get(0).run();
        assertTrue(out.toString().contains("request 5 is not performed 5000 ms"));
        assertTrue(out.toString().contains("wire:   at "));
    }

    @Test
    void anUndecodableRequestIsPrintedAndNotAlsoAStall() {
        byte[] cut = java.util.Arrays.copyOf(call(3), 9);
        GrugControlTrace.read(cut, watchdogs::add);
        new GrugControlClient(message -> {}, null, null, 0, 0).onMessage(cut);
        watchdogs.get(0).run();
        assertTrue(out.toString().contains("wire: request 3 could not be decoded: "));
        assertTrue(!out.toString().contains("is not performed"));
    }

    @Test
    void aStallWithNoGameThreadSaysSo() {
        GrugControlTrace.read(call(6), watchdogs::add);
        watchdogs.get(0).run();
        assertTrue(out.toString().contains("no game thread is known"));
    }

    @Test
    void theRealWatchdogDoesNotHoldTheReader() {
        GrugControlTrace.read(call(9));
        assertEquals("", out.toString());
    }
}
