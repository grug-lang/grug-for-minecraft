package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.Random;

/**
 * The one-pass text field layout against the naive per-substring scan it replaced (#1907), and the
 * number of font measurements it makes.
 */
class GrugTextLayoutTest {

    /** A font whose characters have different widths, so a sum cannot pass for one measurement. */
    private static int width(char character) {
        switch (character) {
            case 'i':
            case 'l':
                return 2;
            case 'm':
            case 'W':
                return 9;
            case ' ':
                return 3;
            default:
                return 1 + (character % 5);
        }
    }

    private static int widthOf(String text, int from, int to) {
        int total = 0;
        for (int index = from; index < to; index++) total += width(text.charAt(index));
        return total;
    }

    /** The scan the loaders made: measure the substring from the start to the caret every time. */
    private static int naiveFirst(String text, int caret, int innerWidth) {
        int clamped = Math.max(0, Math.min(caret, text.length()));
        int first = 0;
        while (first < clamped && widthOf(text, first, clamped) > innerWidth) first++;
        return first;
    }

    /** The scan the loaders made for a press: measure each character of the drawn text again. */
    private static int naiveCaretIndexAt(String text, int first, int pixels) {
        int across = 0;
        for (int index = first; index < text.length(); index++) {
            int characterWidth = width(text.charAt(index));
            if (pixels < across + characterWidth / 2) return index;
            across += characterWidth;
        }
        return text.length();
    }

    /** A measurer that counts how often the field asked the font. */
    private static final class Counter implements GrugTextLayout.CharacterWidth {
        int calls;

        @Override
        public int of(char character) {
            calls++;
            return width(character);
        }
    }

    @Test
    void matchesTheNaiveScanForEveryCaretAndWidth() {
        String text = "a mixed-width field, with mil and W in it";
        for (int innerWidth = 0; innerWidth <= 120; innerWidth++) {
            for (int caret = 0; caret <= text.length(); caret++) {
                GrugTextLayout layout =
                        GrugTextLayout.of(text, caret, innerWidth, GrugTextLayoutTest::width);
                int first = naiveFirst(text, caret, innerWidth);
                assertEquals(first, layout.first(), "first at caret " + caret);
                assertEquals(Math.max(0, Math.min(caret, text.length())), layout.caret(), "caret");
                // Every position the field draws reads the same width the substring scan gave it.
                for (int index = first; index <= text.length(); index += 3) {
                    assertEquals(
                            widthOf(text, first, index),
                            layout.widthBefore(index),
                            "width before " + index + " at caret " + caret);
                }
                for (int pixels = -5; pixels <= innerWidth + 10; pixels++) {
                    assertEquals(
                            naiveCaretIndexAt(text, first, pixels),
                            layout.caretIndexAt(pixels),
                            "press at " + pixels + ", first " + first);
                }
            }
        }
    }

    @Test
    void measuresEachCharacterOnceAndNoMore() {
        String text = "the quick brown fox";
        Counter counter = new Counter();
        GrugTextLayout layout = GrugTextLayout.of(text, text.length(), 40, counter);
        assertEquals(text.length(), counter.calls, "one measurement per character");
        // Everything the frame and a press ask is answered from that one measurement.
        layout.first();
        layout.caret();
        for (int index = 0; index <= text.length(); index++) layout.widthBefore(index);
        for (int pixels = 0; pixels < 200; pixels++) layout.caretIndexAt(pixels);
        assertEquals(text.length(), counter.calls, "the answers add up the stored widths");
    }

    @Test
    void clampsTheCaretAndTheWidthQueries() {
        GrugTextLayout layout = GrugTextLayout.of("abc", 99, 100, GrugTextLayoutTest::width);
        assertEquals(3, layout.caret());
        assertEquals(0, layout.first());
        assertEquals(0, layout.widthBefore(-4));
        assertEquals(0, layout.widthBefore(0));
        assertEquals(widthOf("abc", 0, 3), layout.widthBefore(42));
        // A field too narrow for the text scrolls it, so the drawn range starts at the caret.
        assertEquals(3, GrugTextLayout.of("abc", 3, 0, GrugTextLayoutTest::width).first());
    }

    @Test
    void anEmptyFieldHasOneCaretPosition() {
        GrugTextLayout layout = GrugTextLayout.of("", 0, 0, GrugTextLayoutTest::width);
        assertEquals(0, layout.first());
        assertEquals(0, layout.caret());
        assertEquals(0, layout.widthBefore(0));
        assertEquals(0, layout.caretIndexAt(0));
        assertEquals(0, GrugTextLayout.of("", 99, 10, GrugTextLayoutTest::width).caret());
    }

    @Test
    void randomTextsAgreeWithTheNaiveScan() {
        Random random = new Random(1907);
        char[] alphabet = {'i', 'l', 'm', 'W', ' ', 'a', 'b', 'Z', '0', '!'};
        for (int round = 0; round < 200; round++) {
            StringBuilder text = new StringBuilder();
            int length = random.nextInt(60);
            for (int index = 0; index < length; index++) {
                text.append(alphabet[random.nextInt(alphabet.length)]);
            }
            String value = text.toString();
            int caret = random.nextInt(length + 1);
            int innerWidth = random.nextInt(80);
            GrugTextLayout layout =
                    GrugTextLayout.of(value, caret, innerWidth, GrugTextLayoutTest::width);
            int first = naiveFirst(value, caret, innerWidth);
            assertEquals(first, layout.first(), "first of " + value + " at " + caret);
            int pixels = random.nextInt(120) - 10;
            assertEquals(
                    naiveCaretIndexAt(value, first, pixels),
                    layout.caretIndexAt(pixels),
                    "press at " + pixels + " in " + value);
        }
    }
}
