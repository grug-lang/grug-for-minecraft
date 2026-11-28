package net.grug.minecraft.grug;

/**
 * How a text field fits its text into the width it draws in, measured in one pass over the
 * characters (#1907).
 *
 * <p>The loaders that draw their own text field used to measure each character with the font and
 * then, for every caret position they drew, measure a substring of the text again, so a long text
 * made a frame's work grow with its square. A field measures every character once here and keeps
 * the running width, so the first drawn character, the caret and the selection are all answered
 * from that one measurement. The widths add up the way the font's own substring measurement does,
 * because a text field's font has no kerning between characters.
 *
 * <p>The class carries no font of its own: the loader hands it a measurer, which is what lets a
 * unit test measure with a width of its own choosing.
 */
public final class GrugTextLayout {

    /** The width one character takes in the font the field is drawn with. */
    public interface CharacterWidth {
        /** The width of {@code character}, in the font's pixels. */
        int of(char character);
    }

    /** {@code prefix[i]} is the width of the text's first {@code i} characters. */
    private final int[] prefix;

    /** The caret the layout was made for, clamped into the text. */
    private final int caret;

    /** The first character the field draws. */
    private final int first;

    private GrugTextLayout(int[] prefix, int caret, int first) {
        this.prefix = prefix;
        this.caret = caret;
        this.first = first;
    }

    /**
     * Measures {@code text} once for a field that draws {@code innerWidth} pixels and has its caret
     * at {@code caret}. The first drawn character is the earliest one that keeps the text from
     * there to the caret inside the field, which is what a field that scrolls to its caret does.
     */
    public static GrugTextLayout of(String text, int caret, int innerWidth, CharacterWidth width) {
        int[] prefix = new int[text.length() + 1];
        for (int index = 0; index < text.length(); index++) {
            prefix[index + 1] = prefix[index] + Math.max(0, width.of(text.charAt(index)));
        }
        int clamped = Math.max(0, Math.min(caret, text.length()));
        int first = 0;
        while (first < clamped && prefix[clamped] - prefix[first] > innerWidth) {
            first++;
        }
        return new GrugTextLayout(prefix, clamped, first);
    }

    /** The first character the field draws. */
    public int first() {
        return first;
    }

    /** The caret this layout was made for, clamped into the text. */
    public int caret() {
        return caret;
    }

    /**
     * The width from the first drawn character up to {@code index}, clamped into the drawn range.
     * This is where the character at {@code index} starts.
     */
    public int widthBefore(int index) {
        int at = Math.max(first, Math.min(index, prefix.length - 1));
        return prefix[at] - prefix[first];
    }

    /**
     * The index a press {@code pixels} pixels from the first drawn character lands the caret
     * before: the last character whose middle is left of the point, or the end of the text.
     */
    public int caretIndexAt(int pixels) {
        for (int index = first; index < prefix.length - 1; index++) {
            int characterWidth = prefix[index + 1] - prefix[index];
            if (pixels < widthBefore(index) + characterWidth / 2) return index;
        }
        return prefix.length - 1;
    }
}
