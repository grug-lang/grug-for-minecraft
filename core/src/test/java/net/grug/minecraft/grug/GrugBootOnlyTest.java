package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

/** Covers how CI ends a run once grug has loaded. */
class GrugBootOnlyTest {

    @Test
    void aBootOnlyRunSaysSoAndStopsWithStatusZero() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> exits = new ArrayList<>();

        GrugBootOnly.finish(new FileInfo[0], name -> "1", new PrintStream(out), exits::add);

        assertEquals("[GRUG CI] GRUG LOADED" + System.lineSeparator(), out.toString());
        assertEquals(List.of(0), exits);
    }

    @Test
    void aBootOnlyRunReportsAFileThatFailedToCompile() {
        // A boot-only run never reaches the loader's own classify call, so the check has to
        // happen inside finish: a file with INVALID_GRUG_FILE_ID must reach the run's
        // [GRUG CI] FAIL line, which run-loader.sh fails on, and not only the MESSAGE it reads as
        // a pass (#2477).
        FileInfo failed =
                new FileInfo(
                        "mymod/code/foo-Block.grug",
                        "",
                        "",
                        "Block",
                        "foo-Block",
                        Grug.INVALID_GRUG_FILE_ID,
                        "boom");
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        PrintStream original = System.out;
        System.setOut(new PrintStream(printed));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> exits = new ArrayList<>();
        try {
            GrugBootOnly.finish(
                    new FileInfo[] {failed}, name -> "1", new PrintStream(out), exits::add);
        } finally {
            System.setOut(original);
        }

        assertTrue(
                printed.toString()
                        .contains(
                                "[GRUG CI] FAIL Failed to compile mymod/code/foo-Block.grug:\n"
                                        + "boom"),
                "the failed file is reported: " + printed);
        assertEquals(List.of(0), exits);
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    @Test
    void anyOtherRunGoesOn() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> exits = new ArrayList<>();

        GrugBootOnly.finish(new FileInfo[0], name -> null, new PrintStream(out), exits::add);

        assertEquals("", out.toString());
        assertEquals(List.of(), exits);
    }

    @Test
    void anEmptyValueIsNotARequest() {
        // A workflow's env: sets the variable for every matrix entry, empty for the loaders that
        // run their suite. An empty value must mean "carry on", as an unset one does (#2438).
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> exits = new ArrayList<>();

        GrugBootOnly.finish(new FileInfo[0], name -> "", new PrintStream(out), exits::add);

        assertEquals("", out.toString());
        assertEquals(List.of(), exits);
    }

    @Test
    void aPlatformThatTrapsTheExitStillPrintsTheLineAndCarriesOn() {
        // Forge 1.7.10's FMLSecurityManager refuses System.exit from a mod constructor, and its
        // exception is a fatal load error. The line is printed before the attempt, so the run must
        // carry on and the harness end the game on that line (#2438).
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> exits = new ArrayList<>();

        GrugBootOnly.finish(
                new FileInfo[0],
                name -> "1",
                new PrintStream(out),
                status -> {
                    exits.add(status);
                    throw new SecurityException("the platform traps the exit");
                });

        assertEquals("[GRUG CI] GRUG LOADED" + System.lineSeparator(), out.toString());
        assertEquals(List.of(0), exits);
    }

    @Test
    void theRealEnvironmentOfATestRunAsksForNothing() {
        // Ending this JVM would end the test run, so this only holds while the variable is unset.
        assertNull(System.getenv("GRUG_CI_BOOT_ONLY"));
        GrugBootOnly.finish(new FileInfo[0]);
    }
}
