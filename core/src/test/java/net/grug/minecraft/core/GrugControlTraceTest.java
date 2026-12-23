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
    void onlyRequestsAreLogged() {
        GrugControlTrace.written(GrugControlWire.runEnd());
        GrugControlTrace.written(GrugControlWire.answerNumber(3, 1));
        GrugControlTrace.read(GrugControlWire.runEnd(), watchdogs::add);
        GrugControlTrace.read(GrugControlWire.answerNumber(3, 1));
        assertEquals("", out.toString());
        assertTrue(watchdogs.isEmpty());
    }

    @Test
    void writtenAndReadNameTheRequest() {
        GrugControlTrace.written(call(7));
        GrugControlTrace.read(
                GrugControlWire.captureRequest(8, 0, 0, 1, 1, 0, 0, 0), watchdogs::add);
        assertTrue(out.toString().contains("wire: request 7 written on "));
        assertTrue(out.toString().contains("wire: request 8 read on "));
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
    void aStallWithNoGameThreadSaysSo() {
        GrugControlTrace.read(call(6), watchdogs::add);
        watchdogs.get(0).run();
        assertTrue(out.toString().contains("no game thread is known"));
    }

    @Test
    void theRealWatchdogDoesNotHoldTheReader() {
        GrugControlTrace.read(call(9));
        assertTrue(out.toString().contains("wire: request 9 read on "));
    }
}
