package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The numbers a world pass publishes for its own mod's tests, and the mod they belong to. */
class GrugReportedNumbersTest {

    @BeforeEach
    @AfterEach
    void clear() {
        GrugReportedNumbers.clear();
    }

    @Test
    void aReportKeepsTheLastValueUnderItsName() {
        GrugReportedNumbers.report("coverage", "passes", 3);
        assertEquals(3.0, GrugReportedNumbers.number("coverage", "passes"));
        GrugReportedNumbers.report("coverage", "passes", 4);
        assertEquals(4.0, GrugReportedNumbers.number("coverage", "passes"));
    }

    @Test
    void aNameThatWasNeverReportedAnswersZero() {
        GrugReportedNumbers.report("coverage", "passes", 3);
        assertEquals(0.0, GrugReportedNumbers.number("coverage", "other"));
    }

    @Test
    void aModThatNeverReportedAnswersZero() {
        GrugReportedNumbers.report("coverage", "passes", 3);
        assertEquals(0.0, GrugReportedNumbers.number("buildguide", "passes"));
    }

    @Test
    void aMissingModAnswersZero() {
        assertEquals(0.0, GrugReportedNumbers.number(null, "passes"));
    }
}
