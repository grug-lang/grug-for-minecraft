package net.grug.minecraft.grug;

import java.util.Arrays;
import java.util.List;

/**
 * One tooltip an overlay's render() recorded for the loader to draw on the screen: the game's own
 * tooltip, its panel and its text, with the text's line at the point the script gave.
 *
 * <p>The panel is the loader's to draw, because every version draws a tooltip its own way and the
 * reference's own tooltip is the game's. The point is the screen pixel the tooltip is anchored at,
 * which is where the reference passes the mouse: each loader places the text and its panel from
 * there by its version's own rule.
 *
 * <p>A text may hold more than one line, separated by {@code \n}, which is how a mod draws a whole
 * tooltip in one call: the loader draws one panel around every line, as the game's own tooltip
 * does.
 */
public final class GrugScreenTooltip implements GrugOverlayElement {
    private final String text;
    private final double x;
    private final double y;

    /**
     * @param text the lines to draw, separated by {@code \n}
     * @param x the anchor's screen pixel, from the window's top-left
     * @param y the anchor's screen pixel, from the window's top-left
     */
    public GrugScreenTooltip(String text, double x, double y) {
        this.text = text;
        this.x = x;
        this.y = y;
    }

    /** The lines to draw, in order, a text with no {@code \n} being one line. */
    public List<String> lines() {
        return Arrays.asList(text.split("\n", -1));
    }

    /** The lines as one text, which is how the script gave them. */
    public String text() {
        return text;
    }

    /** The anchor's screen pixel, from the window's top-left. */
    public double x() {
        return x;
    }

    /** The anchor's screen pixel, from the window's top-left. */
    public double y() {
        return y;
    }
}
