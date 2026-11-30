package net.grug.minecraft.grug;

/**
 * The pure arithmetic of a scrolling list: how far it may scroll, which rows its viewport shows,
 * which row a point belongs to, and what happens to its selection when the row count changes.
 *
 * <p>A list's scroll is a pixel offset from its first row, so a wheel notch moves it one row and a
 * trackpad's fraction of a notch moves it that fraction. The viewport shows every row that
 * intersects it, including a partly visible row at either end, which is what the reference's own
 * selection list draws.
 *
 * <p>A row is drawn at a whole pixel, because the frame rounds its top edge and its height. The hit
 * test reads the same two pixels through {@link #paintedRowTop} and {@link #rowAtPainted}, so a
 * fractional scroll or row height moves the drawn boundary and the clicked one together (#1965).
 */
public final class GrugListMath {

    @GrugGenerated("utility class: never instantiated")
    private GrugListMath() {}

    /** The largest scroll the list has, or 0 when every row fits. */
    public static double maxScroll(int rows, double rowHeight, double height) {
        if (rows <= 0 || rowHeight <= 0.0 || height <= 0.0) return 0.0;
        return Math.max(0.0, rows * rowHeight - height);
    }

    /** {@code scroll} brought into the range the list can be scrolled to. */
    public static double clampScroll(double scroll, int rows, double rowHeight, double height) {
        double max = maxScroll(rows, rowHeight, height);
        if (!(scroll > 0.0)) return 0.0;
        return Math.min(scroll, max);
    }

    /** The scroll after turning the wheel by {@code delta} notches, positive up and away. */
    public static double scrollBy(
            double scroll, double delta, int rows, double rowHeight, double height) {
        if (delta == 0.0) return clampScroll(scroll, rows, rowHeight, height);
        return clampScroll(scroll - delta * rowHeight, rows, rowHeight, height);
    }

    /** The first row the viewport shows, or 0 for a list with no rows. */
    public static int firstVisible(double scroll, int rows, double rowHeight) {
        if (rows <= 0 || rowHeight <= 0.0) return 0;
        int first = (int) Math.floor(scroll / rowHeight);
        if (first < 0) return 0;
        return Math.min(first, rows);
    }

    /** The last row the viewport shows, or {@code first - 1} when it shows none. */
    public static int lastVisible(double scroll, int rows, double rowHeight, double height) {
        int first = firstVisible(scroll, rows, rowHeight);
        if (rows <= 0 || rowHeight <= 0.0 || height <= 0.0) return first - 1;
        int last = (int) Math.ceil((scroll + height) / rowHeight) - 1;
        // A scroll past the list's end can put the last row before the first, and the max answers
        // first - 1 then, the viewport that shows no row.
        return Math.min(Math.max(last, first - 1), rows - 1);
    }

    /** How many rows the viewport shows. */
    public static int visibleCount(double scroll, int rows, double rowHeight, double height) {
        int first = firstVisible(scroll, rows, rowHeight);
        int last = lastVisible(scroll, rows, rowHeight, height);
        return Math.max(0, last - first + 1);
    }

    /** The pixel height a list paints each row at. The frame and the hit test both read it. */
    public static int paintedRowHeight(double rowHeight) {
        return Math.max(1, (int) Math.round(rowHeight));
    }

    /** The pixel top edge of row {@code index}, as a distance from the list's own top edge. */
    public static int paintedRowTop(int index, double scroll, double rowHeight) {
        return (int) Math.round(index * rowHeight - scroll);
    }

    /**
     * The last row of the first {@code rows} whose painted top edge is at or above {@code y}, or -1
     * when no row's is. The caller passes the number of rows the viewport shows, not the list's row
     * count, so the search stays where {@code index * rowHeight - scroll} is small and its cast to
     * a pixel cannot wrap.
     *
     * <p>No two rows share a painted top edge at a row height of one pixel or more. Below one pixel
     * later rows can share a line, and the later one is drawn over the earlier one, so the earlier
     * row's band is covered. Its text is not: the host draws a row's text above the row's painted
     * band, so a frame that asks only the later row of the line leaves the earlier row's glyphs
     * out. That is the trade that keeps a list of a million rows finite, and this helper answers
     * the later row so the frame asks the row a click on the line selects.
     */
    public static int lastPaintedRowAtOrAbove(double y, double scroll, int rows, double rowHeight) {
        if (rows <= 0 || rowHeight <= 0.0) return -1;
        // The painted tops only rise as the index does, so a binary search finds the last one at
        // or above the point.
        int low = 0;
        int high = rows - 1;
        int index = -1;
        while (low <= high) {
            int middle = low + ((high - low) >>> 1);
            if (paintedRowTop(middle, scroll, rowHeight) <= y) {
                index = middle;
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return index;
    }

    /**
     * The row a point inside the list is painted as belonging to, or -1 when it belongs to none.
     * The point answers with the row whose painted top edge is the last at or above it, so a click
     * on a row's first painted pixel is that row's even when the unrounded position would put it in
     * the row before.
     *
     * <p>A point below the last row's painted band belongs to no row, which leaves a click on the
     * empty space under a short list unselected. A point above the first row's painted top is the
     * same, which only happens while the scroll is not clamped.
     */
    public static int rowAtPainted(
            double y, double height, double scroll, int rows, double rowHeight) {
        if (rows <= 0 || rowHeight <= 0.0 || !(height > 0.0)) return -1;
        if (!(y >= 0.0) || y >= height) return -1;
        // The rows below the viewport paint at or below its bottom edge, so the search stops at
        // the last one it shows: a huge row count cannot take the index times the row height past
        // the int a painted top rounds to.
        int last = Math.min(rows - 1, lastVisible(scroll, rows, rowHeight, height));
        if (last < 0) return -1;
        if (y < paintedRowTop(0, scroll, rowHeight)) return -1;
        int belowLast = paintedRowTop(last, scroll, rowHeight) + paintedRowHeight(rowHeight);
        if (y >= belowLast) return -1;
        return lastPaintedRowAtOrAbove(y, scroll, last + 1, rowHeight);
    }

    /** The selection left after the row count becomes {@code rows}: -1 when its row is gone. */
    public static int selectionAfterRowsChange(int selected, int rows) {
        if (selected < 0) return -1;
        return selected < rows ? selected : -1;
    }

    /**
     * Whether {@code key} is one of the four that move a list's selection: the two arrows that walk
     * the rows and the two that jump to an end.
     */
    public static boolean isSelectionKey(int key) {
        return key == GrugOverlay.KEY_UP
                || key == GrugOverlay.KEY_DOWN
                || key == GrugOverlay.KEY_HOME
                || key == GrugOverlay.KEY_END;
    }

    /**
     * The selection {@code key} moves to, clamped to the rows: Down at the last row stays there and
     * Up at the first stays there, Home is the first row and End the last, and a list with no
     * selection starts at its first row whichever arrow it is given.
     */
    public static int selectionAfterKey(int selected, int rows, int key) {
        if (rows <= 0) return -1;
        if (key == GrugOverlay.KEY_HOME) return 0;
        if (key == GrugOverlay.KEY_END) return rows - 1;
        // A key the list does not take leaves the selection alone, and an unknown selection has
        // nothing to move from, so the first row is the one a player starting with the keyboard
        // lands on.
        if (key != GrugOverlay.KEY_UP && key != GrugOverlay.KEY_DOWN) return selected;
        if (selected < 0) return 0;
        if (key == GrugOverlay.KEY_DOWN) {
            return selected < rows - 1 ? selected + 1 : rows - 1;
        }
        return selected > 0 ? selected - 1 : 0;
    }

    /**
     * The scroll that shows row {@code index} inside the viewport, moved only as far as that row
     * needs: a row above the viewport scrolls it to the row's top edge and a row below scrolls it
     * to the row's bottom edge. A row taller than the viewport shows its top, because its bottom
     * edge would otherwise hide the start of the text the player is moving to. The answer is
     * clamped to the scroll the list has, so the last row never scrolls past the end.
     */
    public static double scrollToShow(
            int index, double scroll, int rows, double rowHeight, double height) {
        double clamped = clampScroll(scroll, rows, rowHeight, height);
        if (index < 0 || rows <= 0 || rowHeight <= 0.0 || height <= 0.0) return clamped;
        double top = index * rowHeight;
        double bottom = top + rowHeight;
        if (top < clamped || rowHeight >= height) return clampScroll(top, rows, rowHeight, height);
        if (bottom > clamped + height) return clampScroll(bottom - height, rows, rowHeight, height);
        return clamped;
    }
}
