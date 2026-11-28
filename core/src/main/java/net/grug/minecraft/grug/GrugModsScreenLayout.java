package net.grug.minecraft.grug;

/**
 * Where the mod manager's screen puts its title, its shortage lines and its page of mod buttons
 * (#1923). The loaders do no arithmetic of their own: the Ornithe and 1.2.5 screens share this, and
 * the page size the model lists comes from it too, so a line that says how short the game is can
 * never be drawn over a mod and the buttons stay above the pager.
 */
public final class GrugModsScreenLayout {
    /** The title's y when no shortage line is drawn above the mods. */
    public static final int TITLE_Y = 16;

    /** The title's y when the shortage lines take the room the title normally has. */
    public static final int SHORT_TITLE_Y = 4;

    /** The y of the first shortage line. */
    public static final int FIRST_LINE_Y = 15;

    /** How far apart two shortage lines are, which is also the room one line needs. */
    public static final int LINE_PITCH = 10;

    /** The y of the first mod button when nothing is drawn above it. */
    public static final int FIRST_ROW_Y = 36;

    /** How far apart two mod buttons are: a 20 pixel button and a 2 pixel gap. */
    public static final int ROW_PITCH = 22;

    /** The height of a mod button. */
    public static final int ROW_HEIGHT = 20;

    /** The y of a page's previous, next and update-all buttons, which the rows must not reach. */
    public static final int PAGER_Y = 148;

    private GrugModsScreenLayout() {}

    /** The title's y: above the lines when the game is short, otherwise at its usual place. */
    public static int titleY(int shortageLines) {
        return shortageLines == 0 ? TITLE_Y : SHORT_TITLE_Y;
    }

    /** The y of the shortage line with that index, counted from 0. */
    public static int lineY(int line) {
        return FIRST_LINE_Y + LINE_PITCH * line;
    }

    /**
     * The y of the first mod button: one line pitch below the last shortage line, and never above
     * the place it has always had, so a screen with no shortage keeps its layout. A line's glyphs
     * are about eight pixels tall and the next line starts ten below it, so starting a pitch past
     * the last line leaves a small gap above the first button.
     */
    public static int firstRowY(int shortageLines) {
        return Math.max(FIRST_ROW_Y, FIRST_LINE_Y + LINE_PITCH * shortageLines + 1);
    }

    /**
     * How many mod buttons fit above the pager. {@link GrugModsScreenModel} lists this many, so a
     * page whose shortage lines take a row's room lists one mod fewer rather than drawing the last
     * one over the pager.
     */
    public static int rowsPerPage(int shortageLines) {
        int first = firstRowY(shortageLines);
        int rows = 0;
        while (first + ROW_PITCH * rows + ROW_HEIGHT <= PAGER_Y) rows++;
        return rows;
    }
}
