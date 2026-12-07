package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.GrugTestState;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.function.Function;

/**
 * Covers {@link GrugRandomTicks}: which {@code GRUG_CI} values and test-run states freeze the
 * world's random block ticks, and that the freeze is named in the log once. See #2252.
 */
class GrugRandomTicksTest {

    private final boolean savedTestRunActive = GrugTestState.testRunActive;

    @AfterEach
    void restoreState() {
        GrugTestState.testRunActive = savedTestRunActive;
        GrugRandomTicks.forgetTheNamedFreeze();
    }

    private static Function<String, String> env(String value) {
        return name -> "GRUG_CI".equals(name) ? value : null;
    }

    @Test
    void onlyTheExactValueTrueNamesACiRun() {
        assertTrue(GrugRandomTicks.isCiRun(env("true")), "the value the CI sets is a CI run");
        assertFalse(GrugRandomTicks.isCiRun(env(null)), "an unset variable is not a CI run");
        assertFalse(GrugRandomTicks.isCiRun(env("")), "an empty value is not a CI run");
        assertFalse(GrugRandomTicks.isCiRun(env("false")), "false is not a CI run");
        assertFalse(GrugRandomTicks.isCiRun(env("0")), "0 is not a CI run");
    }

    @Test
    void theNormalSampleCountSurvivesEveryOtherCase() {
        GrugTestState.testRunActive = false;
        assertEquals(80, GrugRandomTicks.samples(80), "a run without a test run keeps its samples");
        assertEquals(0, GrugRandomTicks.samplesFrom(80, true, true), "a CI test run freezes");
        assertEquals(
                80, GrugRandomTicks.samplesFrom(80, true, false), "no test run means no freeze");
        assertEquals(
                80, GrugRandomTicks.samplesFrom(80, false, true), "a non-CI run keeps its samples");
        assertEquals(
                80,
                GrugRandomTicks.samplesFrom(80, false, false),
                "a plain game keeps its samples");
    }

    @Test
    void theFreezeIsNamedOnceWithItsOwnLine() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream saved = System.out;
        try (PrintStream out = new PrintStream(bytes, true, "UTF-8")) {
            System.setOut(out);
            GrugRandomTicks.samplesFrom(80, true, true);
            GrugRandomTicks.samplesFrom(80, true, true);
        } finally {
            System.setOut(saved);
        }
        String printed = bytes.toString("UTF-8");
        assertEquals(
                GrugRandomTicks.frozenMessage() + System.lineSeparator(),
                printed,
                "the first frozen pass prints the freeze, and the second is silent");
    }
}
