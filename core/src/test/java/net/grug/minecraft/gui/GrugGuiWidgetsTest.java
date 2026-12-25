package net.grug.minecraft.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

class GrugGuiWidgetsTest {
    private static GrugGuiWidgets widgets() {
        GrugGuiWidgets widgets = new GrugGuiWidgets();
        widgets.buttons.add(
                new GrugGuiWidgets.Button("go", "Go", 10, -20, 30, 20, false, false, false));
        widgets.buttons.add(
                new GrugGuiWidgets.Button("cycle", "C", 50, -20, 16, 16, true, true, false));
        widgets.pressGrids.add(new GrugGuiWidgets.PressGrid("cell", 8, 40, 3, 2));
        return widgets;
    }

    @Test
    void aPressNamesWhatItLandsOn() {
        GrugGuiWidgets widgets = widgets();
        assertEquals("go", widgets.pressAt(10, 146, 0, 166));
        assertNull(widgets.pressAt(10, 146, 1, 166));
        assertEquals("cycle:1", widgets.pressAt(50, -20, 1, 166));
        assertEquals("cell:4:2", widgets.pressAt(26, 58, 2, 166));
        assertNull(widgets.pressAt(6, 58, 0, 166));
        assertNull(widgets.pressAt(8, 80, 0, 166));
        assertNull(widgets.pressAt(70, 40, 0, 166));
    }

    @Test
    void aFittedPanelTakesTheRowsTheWindowLeaves() {
        assertEquals(3, GrugGuiWidgets.rows(100, 115, 0, 6));
        assertEquals(4, GrugGuiWidgets.rows(200, 115, 0, 6));
        assertEquals(6, GrugGuiWidgets.rows(900, 115, 0, 6));
    }

    @Test
    void aFilteredSlotTakesItsItemsUpToTheirMax() {
        GrugGuiWidgets widgets = new GrugGuiWidgets();
        assertFalse(widgets.restrictsSlots());
        Object card = new Object();
        Object other = new Object();
        widgets.filters.add(new GrugGuiWidgets.Filter(0, card, 2));
        widgets.filters.add(new GrugGuiWidgets.Filter(1, card, 2));
        assertTrue(widgets.restrictsSlots());
        assertTrue(widgets.accepts(0, card, slot -> card, slot -> slot == 0 ? 1 : 0));
        assertFalse(widgets.accepts(0, card, slot -> card, slot -> 1));
        assertFalse(widgets.accepts(1, other, slot -> null, slot -> 0));
        assertTrue(widgets.accepts(2, other, slot -> null, slot -> 0));
        widgets.limits.add(new int[] {3, 1});
        assertEquals(1, widgets.limit(3, 64));
        assertEquals(64, widgets.limit(0, 64));
    }

    @Test
    void theLayoutCarriesTheWidgetsAClientDraws() throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder("a.png");
        layout.widgets.buttons.addAll(widgets().buttons);
        layout.widgets.pressGrids.addAll(widgets().pressGrids);
        layout.widgets.shiftClickButton = "move";
        layout.widgets.tickerName = "tick";
        layout.widgets.tickerTicks = 5;
        layout.widgets.fit = true;
        layout.widgets.fitMaxRows = 6;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        GrugGuiLayoutCodec.write(new DataOutputStream(bytes), layout);

        GrugGuiWidgets read =
                GrugGuiLayoutCodec.read(
                                new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())))
                        .widgets;

        assertEquals("cycle:1", read.pressAt(50, -20, 1, 166));
        assertEquals("cell:0:0", read.pressAt(8, 40, 0, 166));
        assertEquals("move", read.shiftClickButton);
        assertEquals("tick", read.tickerName);
        assertEquals(5, read.tickerTicks);
        assertTrue(read.fit);
        assertEquals(6, read.fitMaxRows);
        GrugGuiLayoutCodec.skip(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test
    void aScrollbarAnswersPressesAndWheelTurns() {
        GrugGuiWidgets widgets = new GrugGuiWidgets();
        assertNull(widgets.wheelScrollbar(1));
        widgets.scrollbar = new GrugGuiWidgets.Scrollbar("row", 100, 20, 115, 10, 5, 3);
        assertEquals(50, widgets.scrollbar.handle());
        assertEquals("row:8", widgets.wheelScrollbar(1));
        assertEquals("row:2", widgets.wheelScrollbar(-2));
        assertNull(widgets.wheelScrollbar(0));
        assertEquals("row:0", widgets.pressAt(100, 20, 0, 0));
        assertEquals("row:10", widgets.pressAt(111, 134, 0, 0));
        assertNull(widgets.pressAt(100, 20, 1, 0));
        assertNull(widgets.pressAt(99, 20, 0, 0));
        assertNull(widgets.pressAt(112, 20, 0, 0));
        assertNull(widgets.pressAt(100, 19, 0, 0));
        assertNull(widgets.pressAt(100, 135, 0, 0));
        widgets.scrollbar = new GrugGuiWidgets.Scrollbar("row", 100, -20, 15, 4, 4, 1);
        assertEquals("row:0", widgets.pressAt(100, 87, 0, 100));
        assertEquals("row:4", widgets.wheelScrollbar(1));
        widgets.scrollbar = new GrugGuiWidgets.Scrollbar("row", 100, 20, 115, 0, 0, 1);
        assertEquals(0, widgets.scrollbar.handle());
        assertNull(widgets.wheelScrollbar(1));
        assertNull(widgets.pressAt(100, 20, 0, 0));
    }
}
