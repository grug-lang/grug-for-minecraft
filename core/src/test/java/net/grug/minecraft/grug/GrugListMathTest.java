package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The list's scroll and viewport arithmetic, which is a pure function of what the frame knows so
 * every row a list draws is decided by a test rather than by where the wheel happened to land.
 */
class GrugListMathTest {

    @Test
    void aListThatFitsDoesNotScroll() {
        assertEquals(0.0, GrugListMath.maxScroll(2, 10.0, 50.0));
        assertEquals(0.0, GrugListMath.maxScroll(0, 10.0, 50.0));
        assertEquals(0.0, GrugListMath.maxScroll(5, 0.0, 50.0));
        assertEquals(0.0, GrugListMath.maxScroll(5, 10.0, 0.0));
        assertEquals(0.0, GrugListMath.maxScroll(-1, 10.0, 50.0));
    }

    @Test
    void theScrollStopsWhenTheLastRowReachesTheBottom() {
        assertEquals(50.0, GrugListMath.maxScroll(10, 10.0, 50.0));
        assertEquals(10.0, GrugListMath.maxScroll(6, 10.0, 50.0));
    }

    @Test
    void aScrollIsBroughtIntoRange() {
        assertEquals(0.0, GrugListMath.clampScroll(-5.0, 10, 10.0, 50.0));
        assertEquals(0.0, GrugListMath.clampScroll(Double.NaN, 10, 10.0, 50.0));
        assertEquals(25.0, GrugListMath.clampScroll(25.0, 10, 10.0, 50.0));
        assertEquals(50.0, GrugListMath.clampScroll(75.0, 10, 10.0, 50.0));
    }

    @Test
    void theWheelMovesTheScrollByAWholeRow() {
        assertEquals(10.0, GrugListMath.scrollBy(0.0, -1.0, 10, 10.0, 50.0));
        assertEquals(0.0, GrugListMath.scrollBy(10.0, 1.0, 10, 10.0, 50.0));
        assertEquals(5.0, GrugListMath.scrollBy(0.0, -0.5, 10, 10.0, 50.0));
        assertEquals(
                5.0,
                GrugListMath.scrollBy(5.0, 0.0, 10, 10.0, 50.0),
                "no movement keeps the scroll");
        assertEquals(
                50.0,
                GrugListMath.scrollBy(45.0, -100.0, 10, 10.0, 50.0),
                "a scroll past the end is clamped");
        assertEquals(
                0.0,
                GrugListMath.scrollBy(5.0, 100.0, 10, 10.0, 50.0),
                "a scroll above the start is clamped");
    }

    @Test
    void theViewportStartsAtTheRowTheScrollNames() {
        assertEquals(0, GrugListMath.firstVisible(0.0, 10, 10.0));
        assertEquals(0, GrugListMath.firstVisible(5.0, 10, 10.0));
        assertEquals(1, GrugListMath.firstVisible(10.0, 10, 10.0));
        assertEquals(0, GrugListMath.firstVisible(-5.0, 10, 10.0));
        assertEquals(0, GrugListMath.firstVisible(0.0, 0, 10.0));
        assertEquals(0, GrugListMath.firstVisible(0.0, 10, 0.0));
        assertEquals(10, GrugListMath.firstVisible(1000.0, 10, 10.0));
    }

    @Test
    void theViewportEndsAtTheLastRowItShows() {
        assertEquals(4, GrugListMath.lastVisible(0.0, 10, 10.0, 50.0));
        assertEquals(9, GrugListMath.lastVisible(50.0, 10, 10.0, 50.0));
        assertEquals(2, GrugListMath.lastVisible(0.0, 10, 10.0, 25.0), "a half row shows");
        assertEquals(-1, GrugListMath.lastVisible(0.0, 0, 10.0, 50.0));
        assertEquals(-1, GrugListMath.lastVisible(0.0, 10, 0.0, 50.0));
        assertEquals(-1, GrugListMath.lastVisible(0.0, 10, 10.0, 0.0));
        assertEquals(9, GrugListMath.lastVisible(1000.0, 10, 10.0, 50.0));
    }

    @Test
    void theVisibleCountIsWhatTheFrameAsksFor() {
        assertEquals(5, GrugListMath.visibleCount(0.0, 10, 10.0, 50.0));
        assertEquals(2, GrugListMath.visibleCount(0.0, 2, 10.0, 50.0));
        assertEquals(0, GrugListMath.visibleCount(0.0, 0, 10.0, 50.0));
    }

    @Test
    void theLastRowAtAPaintedLineIsTheOneThePixelsShow() {
        // At half a row per pixel, rows 0 and 1 share the top line, and row 1 is drawn over row 0,
        // so the frame asks row 1 for that line and row 2 for the next.
        assertEquals(0, GrugListMath.lastPaintedRowAtOrAbove(0.0, 0.0, 100, 0.5));
        assertEquals(2, GrugListMath.lastPaintedRowAtOrAbove(1.0, 0.0, 100, 0.5));
        assertEquals(58, GrugListMath.lastPaintedRowAtOrAbove(29.0, 0.0, 100, 0.5));
        assertEquals(1, GrugListMath.lastPaintedRowAtOrAbove(0.0, 0.3, 100, 0.5));
        assertEquals(3, GrugListMath.lastPaintedRowAtOrAbove(1.0, 0.3, 100, 0.5));
        // Every row of a list shorter than a pixel shares the same line, so the last one answers.
        assertEquals(9_999, GrugListMath.lastPaintedRowAtOrAbove(0.0, 0.0, 10_000, 1e-9));
        // A whole-pixel list has one row per line, so the line names its own row.
        assertEquals(4, GrugListMath.lastPaintedRowAtOrAbove(40.0, 0.0, 10, 10.0));
        assertEquals(9, GrugListMath.lastPaintedRowAtOrAbove(90.0, 0.0, 10, 10.0));
        // A point below the first painted top names no row, as does a list that paints nothing.
        assertEquals(-1, GrugListMath.lastPaintedRowAtOrAbove(-10.0, 5.0, 10, 10.0));
        assertEquals(-1, GrugListMath.lastPaintedRowAtOrAbove(0.0, 0.0, 0, 10.0));
        assertEquals(-1, GrugListMath.lastPaintedRowAtOrAbove(0.0, 0.0, 10, 0.0));
    }

    @Test
    void aRowIsPaintedAtAWholePixelItsTopAndHeight() {
        assertEquals(0, GrugListMath.paintedRowTop(0, 0.0, 10.0));
        assertEquals(20, GrugListMath.paintedRowTop(2, 0.0, 10.0));
        assertEquals(10, GrugListMath.paintedRowTop(2, 10.0, 10.0));
        assertEquals(-5, GrugListMath.paintedRowTop(0, 5.0, 10.0));
        assertEquals(20, GrugListMath.paintedRowTop(1, 0.25, 20.0), "19.75 rounds to 20");
        assertEquals(19, GrugListMath.paintedRowTop(1, 0.75, 20.0), "19.25 rounds to 19");
        assertEquals(21, GrugListMath.paintedRowTop(2, 0.0, 10.4), "20.8 rounds to 21");
        assertEquals(9, GrugListMath.paintedRowTop(1, 0.6, 10.0), "9.4 rounds to 9");
        assertEquals(10, GrugListMath.paintedRowHeight(10.0));
        assertEquals(10, GrugListMath.paintedRowHeight(10.4));
        assertEquals(11, GrugListMath.paintedRowHeight(10.5));
        assertEquals(1, GrugListMath.paintedRowHeight(0.4));
    }

    @Test
    void aClickOnAVeryLongListSelectsAVisibleRow() {
        // Index 430M times ten pixels wraps the int the painted top rounds to, so the hit test must
        // search only the rows the viewport shows.
        assertEquals(0, GrugListMath.rowAtPainted(5.0, 30.0, 0.0, 430_000_000, 10.0));
        assertEquals(1, GrugListMath.rowAtPainted(15.0, 30.0, 0.0, 430_000_000, 10.0));
        assertEquals(2, GrugListMath.rowAtPainted(25.0, 30.0, 0.0, 430_000_000, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(30.0, 30.0, 0.0, 430_000_000, 10.0));
    }

    @Test
    void aPointPicksTheRowWhosePaintedPixelsContainIt() {
        assertEquals(0, GrugListMath.rowAtPainted(0.0, 50.0, 0.0, 10, 10.0));
        assertEquals(0, GrugListMath.rowAtPainted(9.9, 50.0, 0.0, 10, 10.0));
        assertEquals(1, GrugListMath.rowAtPainted(10.0, 50.0, 0.0, 10, 10.0));
        assertEquals(2, GrugListMath.rowAtPainted(5.0, 50.0, 15.0, 10, 10.0));
    }

    @Test
    void aFractionalScrollMovesThePaintedBoundaryAndTheHitTestTogether() {
        // A scroll of 0.25 with 20 pixel rows paints row 1 from relative y 20, so a point just
        // above that pixel is row 0 even though the unrounded boundary is at 19.75 (#1965).
        assertEquals(0, GrugListMath.rowAtPainted(19.75, 50.0, 0.25, 10, 20.0));
        assertEquals(0, GrugListMath.rowAtPainted(19.99, 50.0, 0.25, 10, 20.0));
        assertEquals(1, GrugListMath.rowAtPainted(20.0, 50.0, 0.25, 10, 20.0));
        // A scroll of 0.6 with 10 pixel rows paints row 1 from y 9, where the unrounded boundary
        // is 9.4, so the whole-pixel press at 9 is the case a player and a test can hit.
        assertEquals(0, GrugListMath.rowAtPainted(8.0, 80.0, 0.6, 10, 10.0));
        assertEquals(1, GrugListMath.rowAtPainted(9.0, 80.0, 0.6, 10, 10.0));
        assertEquals(2, GrugListMath.rowAtPainted(19.0, 80.0, 0.6, 10, 10.0));
    }

    @Test
    void aFractionalRowHeightMovesThePaintedBoundaryToo() {
        // 10.4 pixel rows paint row 1 from y 10, where the unrounded boundary is 10.4.
        assertEquals(0, GrugListMath.rowAtPainted(9.0, 80.0, 0.0, 10, 10.4));
        assertEquals(1, GrugListMath.rowAtPainted(10.0, 80.0, 0.0, 10, 10.4));
        assertEquals(2, GrugListMath.rowAtPainted(21.0, 80.0, 0.0, 10, 10.4));
    }

    @Test
    void aPointBelowTheLastRowBelongsToNoRow() {
        assertEquals(1, GrugListMath.rowAtPainted(19.0, 80.0, 0.0, 3, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(30.0, 80.0, 0.0, 3, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(79.0, 80.0, 0.0, 3, 10.0));
        // With two 10 pixel rows at scroll 0.6 the last row is painted from 9, so its band ends
        // at 19.
        assertEquals(1, GrugListMath.rowAtPainted(18.9, 80.0, 0.6, 2, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(19.0, 80.0, 0.6, 2, 10.0));
    }

    @Test
    void aPointOutsideTheListOrItsRowsIsUnselected() {
        assertEquals(-1, GrugListMath.rowAtPainted(50.0, 50.0, 0.0, 10, 10.0), "the bottom edge");
        assertEquals(-1, GrugListMath.rowAtPainted(-1.0, 50.0, 0.0, 10, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(0.0, 50.0, 0.0, 0, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(0.0, 50.0, 0.0, 10, 0.0));
        assertEquals(-1, GrugListMath.rowAtPainted(Double.NaN, 50.0, 0.0, 10, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(0.0, 50.0, Double.NaN, 10, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(45.0, 50.0, 100.0, 10, 10.0));
        assertEquals(-1, GrugListMath.rowAtPainted(0.0, 0.0, 0.0, 10, 10.0), "no height");
        assertEquals(-1, GrugListMath.rowAtPainted(0.0, -5.0, 0.0, 10, 10.0), "above the top");
        assertEquals(
                -1, GrugListMath.rowAtPainted(0.0, 50.0, -15.0, 10, 10.0), "scrolled above row 0");
    }

    @Test
    void twoRowsOnTheSamePixelAnswerTheLastPaintedOne() {
        // A row height below a pixel lets two rows share a painted top, and the later row answers
        // then because it was drawn over the earlier one.
        assertEquals(1, GrugListMath.rowAtPainted(0.0, 50.0, 0.0, 3, 0.4));
        assertEquals(2, GrugListMath.rowAtPainted(1.0, 50.0, 0.0, 3, 0.4));
        assertEquals(-1, GrugListMath.rowAtPainted(2.0, 50.0, 0.0, 3, 0.4));
    }

    @Test
    void aSelectionWhoseRowIsGoneIsDropped() {
        assertEquals(-1, GrugListMath.selectionAfterRowsChange(-1, 5));
        assertEquals(0, GrugListMath.selectionAfterRowsChange(0, 5));
        assertEquals(4, GrugListMath.selectionAfterRowsChange(4, 5));
        assertEquals(-1, GrugListMath.selectionAfterRowsChange(5, 5));
        assertEquals(-1, GrugListMath.selectionAfterRowsChange(0, 0));
    }

    @Test
    void onlyTheFourSelectionKeysMoveTheSelection() {
        assertTrue(GrugListMath.isSelectionKey(GrugOverlay.KEY_UP));
        assertTrue(GrugListMath.isSelectionKey(GrugOverlay.KEY_DOWN));
        assertTrue(GrugListMath.isSelectionKey(GrugOverlay.KEY_HOME));
        assertTrue(GrugListMath.isSelectionKey(GrugOverlay.KEY_END));
        assertFalse(GrugListMath.isSelectionKey(GrugOverlay.KEY_LEFT));
        assertFalse(GrugListMath.isSelectionKey(GrugOverlay.KEY_ENTER));
        assertFalse(GrugListMath.isSelectionKey(0));
    }

    @Test
    void theArrowKeysWalkTheRowsAndClampAtTheEnds() {
        assertEquals(1, GrugListMath.selectionAfterKey(0, 3, GrugOverlay.KEY_DOWN));
        assertEquals(2, GrugListMath.selectionAfterKey(1, 3, GrugOverlay.KEY_DOWN));
        assertEquals(
                2,
                GrugListMath.selectionAfterKey(2, 3, GrugOverlay.KEY_DOWN),
                "Down on the last row stays there");
        assertEquals(1, GrugListMath.selectionAfterKey(2, 3, GrugOverlay.KEY_UP));
        assertEquals(0, GrugListMath.selectionAfterKey(1, 3, GrugOverlay.KEY_UP));
        assertEquals(
                0,
                GrugListMath.selectionAfterKey(0, 3, GrugOverlay.KEY_UP),
                "Up on the first row stays there");
        assertEquals(
                Integer.MAX_VALUE - 1,
                GrugListMath.selectionAfterKey(
                        Integer.MAX_VALUE, Integer.MAX_VALUE, GrugOverlay.KEY_DOWN),
                "a selection on the last row of the largest list does not overflow");
    }

    @Test
    void homeAndEndJumpToTheEnds() {
        assertEquals(0, GrugListMath.selectionAfterKey(2, 3, GrugOverlay.KEY_HOME));
        assertEquals(2, GrugListMath.selectionAfterKey(0, 3, GrugOverlay.KEY_END));
        assertEquals(0, GrugListMath.selectionAfterKey(-1, 3, GrugOverlay.KEY_HOME));
        assertEquals(2, GrugListMath.selectionAfterKey(-1, 3, GrugOverlay.KEY_END));
    }

    @Test
    void aListWithNoSelectionStartsAtItsFirstRow() {
        assertEquals(0, GrugListMath.selectionAfterKey(-1, 3, GrugOverlay.KEY_DOWN));
        assertEquals(0, GrugListMath.selectionAfterKey(-1, 3, GrugOverlay.KEY_UP));
        assertEquals(-1, GrugListMath.selectionAfterKey(-1, 0, GrugOverlay.KEY_DOWN));
        assertEquals(-1, GrugListMath.selectionAfterKey(-1, 0, GrugOverlay.KEY_HOME));
        assertEquals(-1, GrugListMath.selectionAfterKey(-1, 0, GrugOverlay.KEY_END));
    }

    @Test
    void aKeyTheListDoesNotTakeLeavesTheSelectionAlone() {
        assertEquals(1, GrugListMath.selectionAfterKey(1, 3, GrugOverlay.KEY_LEFT));
    }

    @Test
    void theScrollFollowsARowOutOfTheViewport() {
        // Ten-pixel rows in a forty-pixel viewport, so rows 0 to 3 fill it at the top.
        assertEquals(
                10.0,
                GrugListMath.scrollToShow(4, 0.0, 10, 10.0, 40.0),
                "a row below the viewport scrolls it to the row's bottom edge");
        assertEquals(
                0.0,
                GrugListMath.scrollToShow(0, 30.0, 10, 10.0, 40.0),
                "a row above the viewport scrolls it to the row's top edge");
        assertEquals(
                30.0,
                GrugListMath.scrollToShow(5, 30.0, 10, 10.0, 40.0),
                "a row already shown keeps the scroll");
        assertEquals(
                60.0,
                GrugListMath.scrollToShow(9, 0.0, 10, 10.0, 40.0),
                "the last row stops at the largest scroll");
        assertEquals(
                50.0,
                GrugListMath.scrollToShow(1, 0.0, 3, 50.0, 40.0),
                "a row taller than the viewport shows its top");
        assertEquals(
                30.0,
                GrugListMath.scrollToShow(-1, 30.0, 10, 10.0, 40.0),
                "no row keeps the scroll");
        assertEquals(0.0, GrugListMath.scrollToShow(0, 0.0, 0, 10.0, 40.0));
        assertEquals(0.0, GrugListMath.scrollToShow(0, 0.0, 10, 0.0, 40.0));
        assertEquals(0.0, GrugListMath.scrollToShow(0, 0.0, 10, 10.0, 0.0));
    }
}
