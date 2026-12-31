package net.grug.minecraft.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GrugTextFieldTest {
    @Test
    void pressesMoveTheKeyboardAndARightPressEmptiesASearch() {
        GrugTextField field = new GrugTextField("s", "ab", 10, -20, 40, 12, true);
        assertNull(field.press(0, 0, 0, 100));
        assertFalse(field.focused);
        assertEquals("", field.press(10, 80, 0, 100));
        assertTrue(field.focused);
        assertNull(field.press(50, 80, 1, 100));
        assertTrue(field.focused);
        assertEquals("s:", field.press(49, 91, 1, 100));
        assertEquals("", field.text);
        GrugTextField plain = new GrugTextField("p", "ab", 10, 20, 40, 12, false);
        assertEquals("", plain.press(10, 20, 1, 100));
    }

    @Test
    void keysEditTheTextWhileFocused() {
        GrugTextField field = new GrugTextField("s", "", 0, 0, 1, 1, false);
        assertEquals("s:", field.type((char) 0, true));
        assertEquals("s:a", field.type('a', false));
        assertEquals("s:", field.type((char) 0, true));
        assertNull(field.type((char) 0, false));
        assertNull(field.type((char) 127, false));
        for (int i = 0; i < GrugTextField.MAX_LENGTH + 1; i++) field.type('a', false);
        assertEquals(GrugTextField.MAX_LENGTH, field.text.length());
        field.focused = false;
        assertNull(field.type('a', false));

        GrugTextField next = new GrugTextField("s", "", 0, 0, 1, 1, false);
        next.keepFocus(null);
        assertTrue(next.focused);
        next.keepFocus(new GrugTextField("other", "", 0, 0, 1, 1, false));
        assertTrue(next.focused);
        next.keepFocus(field);
        assertFalse(next.focused);
    }
}
