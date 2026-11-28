package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Covers where the mod manager's screen puts its rows after the shortage lines (#1923). */
class GrugModsScreenLayoutTest {

    @Test
    void aScreenWithNoShortageKeepsTheLayoutItAlwaysHad() {
        assertEquals(16, GrugModsScreenLayout.titleY(0));
        assertEquals(36, GrugModsScreenLayout.firstRowY(0));
        assertEquals(5, GrugModsScreenLayout.rowsPerPage(0));
    }

    @Test
    void aShortageLineStartsBelowTheTitleAndAboveTheRows() {
        assertEquals(4, GrugModsScreenLayout.titleY(1));
        assertEquals(15, GrugModsScreenLayout.lineY(0));
        assertEquals(25, GrugModsScreenLayout.lineY(1));
        assertEquals(45, GrugModsScreenLayout.lineY(3));
    }

    @Test
    void fourShortageLinesLeaveRoomForFourRowsAboveThePager() {
        // Startup can record block ids, block sprites, item ids and item sprites, which is the
        // case the screen drew over its first button.
        int lines = 4;
        int firstRow = GrugModsScreenLayout.firstRowY(lines);
        assertEquals(56, firstRow);
        assertEquals(4, GrugModsScreenLayout.rowsPerPage(lines));

        assertTrue(
                firstRow >= GrugModsScreenLayout.lineY(lines - 1) + GrugModsScreenLayout.LINE_PITCH,
                "The last shortage line must end before the first mod row.");
        assertTrue(
                firstRow
                                + GrugModsScreenLayout.ROW_PITCH
                                        * (GrugModsScreenLayout.rowsPerPage(lines) - 1)
                                + GrugModsScreenLayout.ROW_HEIGHT
                        <= GrugModsScreenLayout.PAGER_Y,
                "The last mod row must end above the pager.");
    }

    @Test
    void everyCountOfLinesKeepsTheRowsApart() {
        for (int lines = 0; lines <= 6; lines++) {
            int firstRow = GrugModsScreenLayout.firstRowY(lines);
            if (lines > 0) {
                assertTrue(
                        firstRow
                                >= GrugModsScreenLayout.lineY(lines - 1)
                                        + GrugModsScreenLayout.LINE_PITCH,
                        "Line count " + lines + " draws a row over its last line.");
            }
            int rows = GrugModsScreenLayout.rowsPerPage(lines);
            assertTrue(rows > 0, "Line count " + lines + " leaves no room for a mod.");
            assertTrue(
                    firstRow
                                    + GrugModsScreenLayout.ROW_PITCH * (rows - 1)
                                    + GrugModsScreenLayout.ROW_HEIGHT
                            <= GrugModsScreenLayout.PAGER_Y,
                    "Line count " + lines + " draws a row over the pager.");
            // One more row would not fit, which is what makes the count the room there is.
            assertTrue(
                    firstRow
                                    + GrugModsScreenLayout.ROW_PITCH * rows
                                    + GrugModsScreenLayout.ROW_HEIGHT
                            > GrugModsScreenLayout.PAGER_Y,
                    "Line count " + lines + " could list one more mod.");
        }
    }
}
