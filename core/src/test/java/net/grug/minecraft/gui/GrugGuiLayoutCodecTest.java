package net.grug.minecraft.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.GrugItemView;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;

/**
 * The bytes a server sends a client so both build the same GUI slots (#1098). A round trip has to
 * keep every field, because a dropped one changes where a click lands, and a corrupt length has to
 * be refused rather than allocate it.
 */
class GrugGuiLayoutCodecTest {
    /** A value after a written layout, so a reader that steps over it proves how far it read. */
    private static final int MARKER = 0x5eed;

    @Test
    void roundTripsEveryField() throws IOException {
        GrugGuiBuilder layout =
                new GrugGuiBuilder("coverage/assets/grug/textures/gui/crafting.png");
        layout.hasPlayerInventory = true;
        layout.playerInvX = 8;
        layout.playerInvY = 84;
        layout.hotbarX = 8;
        layout.hotbarY = 142;
        layout.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(0, 30, 17));
        layout.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(9, 30, 35));
        layout.craftingResults.add(new GrugGuiBuilder.CraftingResultDef(124, 35));
        layout.slots.add(new GrugGuiBuilder.SlotDef(0, 80, 41));
        layout.progressBars.add(new GrugGuiBuilder.ProgressBarDef("burn", 80, 24, 14, 14, 176, 0));
        layout.liquidGauges.add(
                new GrugGuiBuilder.LiquidGaugeDef("fuel", "fuel_liquid", 104, 19, 58));
        layout.images.add(new GrugGuiBuilder.ImageDef(104, 19, 176, 0, 16, 60));
        layout.texts.add(new GrugGuiBuilder.TextDef("Storage", 8, 6, 0x404040));
        layout.texts.add(new GrugGuiBuilder.TextDef("\u00e9t\u00e9", 8, 20, 0xff0000));

        layout.width = 210;
        layout.height = 200;
        layout.rects.add(new GrugGuiBuilder.RectDef(1, 2, 3, 4, 0x80ff0000));
        layout.labels.add(new GrugGuiBuilder.LabelDef("12k", 24, 30, 0x404040, 1F, 0.5F, 7));

        GrugGuiBuilder read = roundTrip(layout);

        assertEquals(210, read.width);
        assertEquals(200, read.height);
        GrugGuiBuilder.RectDef rect = read.rects.get(0);
        assertEquals(1, rect.x());
        assertEquals(2, rect.y());
        assertEquals(3, rect.width());
        assertEquals(4, rect.height());
        assertEquals(0x80ff0000, rect.color());
        GrugGuiBuilder.LabelDef label = read.labels.get(0);
        assertEquals("12k", label.text());
        assertEquals(24, label.x());
        assertEquals(30, label.y());
        assertEquals(0x404040, label.color());
        assertEquals(1F, label.align());
        assertEquals(0.5F, label.scale());
        assertEquals(7, label.maxWidth());

        assertEquals(layout.texturePath, read.texturePath);
        assertTrue(read.hasPlayerInventory);
        assertEquals(layout.playerInvX, read.playerInvX);
        assertEquals(layout.playerInvY, read.playerInvY);
        assertEquals(layout.hotbarX, read.hotbarX);
        assertEquals(layout.hotbarY, read.hotbarY);
        assertEquals(layout.craftingGrids, read.craftingGrids);
        assertEquals(layout.craftingResults, read.craftingResults);
        assertEquals(layout.slots, read.slots);
        assertEquals(layout.progressBars, read.progressBars);
        assertEquals(layout.liquidGauges, read.liquidGauges);
        assertEquals(layout.images, read.images);
        assertEquals(layout.texts, read.texts);
    }

    @Test
    void roundTripsLiquidGaugesAndImages() throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder("grug:textures/gui/engine.png");
        layout.liquidGauges.add(
                new GrugGuiBuilder.LiquidGaugeDef("fuel", "fuel_liquid", 104, 19, 58));
        layout.liquidGauges.add(
                new GrugGuiBuilder.LiquidGaugeDef("coolant", "coolant_liquid", 122, 19, 58));
        layout.images.add(new GrugGuiBuilder.ImageDef(104, 19, 176, 0, 16, 60));

        GrugGuiBuilder read = roundTrip(layout);

        assertEquals(layout.liquidGauges, read.liquidGauges);
        assertEquals(layout.images, read.images);

        DataInputStream in =
                new DataInputStream(new ByteArrayInputStream(writtenWithMarker(layout)));
        GrugGuiLayoutCodec.skip(in);
        assertEquals(MARKER, in.readInt(), "a skipped layout steps over its gauges and images too");
    }

    @Test
    void roundTripsALayoutWithNoRecordsAndNoPlayerInventory() throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder("grug:textures/gui/empty.png");

        layout.width = 210;
        layout.height = 200;
        layout.rects.add(new GrugGuiBuilder.RectDef(1, 2, 3, 4, 0x80ff0000));
        layout.labels.add(new GrugGuiBuilder.LabelDef("12k", 24, 30, 0x404040, 1F, 0.5F, 7));

        GrugGuiBuilder read = roundTrip(layout);

        assertEquals(210, read.width);
        assertEquals(200, read.height);
        GrugGuiBuilder.RectDef rect = read.rects.get(0);
        assertEquals(1, rect.x());
        assertEquals(2, rect.y());
        assertEquals(3, rect.width());
        assertEquals(4, rect.height());
        assertEquals(0x80ff0000, rect.color());
        GrugGuiBuilder.LabelDef label = read.labels.get(0);
        assertEquals("12k", label.text());
        assertEquals(24, label.x());
        assertEquals(30, label.y());
        assertEquals(0x404040, label.color());
        assertEquals(1F, label.align());
        assertEquals(0.5F, label.scale());
        assertEquals(7, label.maxWidth());

        assertEquals(layout.texturePath, read.texturePath);
        assertFalse(read.hasPlayerInventory);
        assertTrue(read.craftingGrids.isEmpty());
        assertTrue(read.craftingResults.isEmpty());
        assertTrue(read.slots.isEmpty());
        assertTrue(read.progressBars.isEmpty());
        assertTrue(read.liquidGauges.isEmpty());
        assertTrue(read.images.isEmpty());
        assertTrue(read.texts.isEmpty());
    }

    @Test
    void writesNoTexturePathAsEmptyText() throws IOException {
        GrugGuiBuilder read = roundTrip(new GrugGuiBuilder(null));

        assertEquals("", read.texturePath);
    }

    @Test
    void refusesANegativeTextLength() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(-1);
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        assertThrows(IOException.class, () -> read(bytes.toByteArray()));
    }

    @Test
    void refusesAnOversizedTextLength() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(GrugGuiLayoutCodec.MAX_TEXT + 1);
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        assertThrows(IOException.class, () -> read(bytes.toByteArray()));
    }

    @Test
    void refusesATextShorterThanItsLength() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(4);
            out.writeByte('a');
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        assertThrows(EOFException.class, () -> read(bytes.toByteArray()));
    }

    @Test
    void refusesTooManyGrids() {
        assertThrows(
                IOException.class,
                () -> read(layoutHeader(GrugGuiLayoutCodec.MAX_ENTRIES + 1, 0, 0)));
    }

    @Test
    void refusesTooManyResults() {
        assertThrows(
                IOException.class,
                () -> read(layoutHeader(0, GrugGuiLayoutCodec.MAX_ENTRIES + 1, 0)));
    }

    @Test
    void refusesTooManySlots() {
        assertThrows(IOException.class, () -> read(slotHeader(GrugGuiLayoutCodec.MAX_SLOTS + 1)));
    }

    @Test
    void refusesTooManyProgressBars() {
        assertThrows(IOException.class, () -> read(barHeader(GrugGuiLayoutCodec.MAX_ENTRIES + 1)));
    }

    @Test
    void refusesTooManyTexts() {
        assertThrows(
                IOException.class,
                () -> read(layoutHeader(0, 0, GrugGuiLayoutCodec.MAX_ENTRIES + 1)));
    }

    @Test
    void refusesANegativeRecordCount() {
        assertThrows(IOException.class, () -> read(layoutHeader(-1, 0, 0)));
    }

    @Test
    void refusesToWriteTooManyGrids() {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        for (int i = 0; i <= GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            layout.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(0, 0, 0));
        }

        assertThrows(IOException.class, () -> write(layout));
    }

    @Test
    void refusesToWriteTooManyResults() {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        for (int i = 0; i <= GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            layout.craftingResults.add(new GrugGuiBuilder.CraftingResultDef(0, 0));
        }

        assertThrows(IOException.class, () -> write(layout));
    }

    @Test
    void refusesToWriteTooManySlots() {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        for (int i = 0; i <= GrugGuiLayoutCodec.MAX_SLOTS; i++) {
            layout.slots.add(new GrugGuiBuilder.SlotDef(0, 0, 0));
        }

        assertThrows(IOException.class, () -> write(layout));
    }

    @Test
    void refusesToWriteTooManyProgressBars() {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        for (int i = 0; i <= GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            layout.progressBars.add(new GrugGuiBuilder.ProgressBarDef("burn", 0, 0, 1, 1, 0, 0));
        }

        assertThrows(IOException.class, () -> write(layout));
    }

    @Test
    void refusesToWriteAProgressBarNameLongerThanTheReaderAccepts() {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        layout.progressBars.add(
                new GrugGuiBuilder.ProgressBarDef(
                        "a".repeat(GrugGuiLayoutCodec.MAX_TEXT + 1), 0, 0, 1, 1, 0, 0));

        assertThrows(IOException.class, () -> write(layout));
    }

    @Test
    void refusesToWriteTooManyTexts() {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        for (int i = 0; i <= GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            layout.texts.add(new GrugGuiBuilder.TextDef("text", 0, 0, 0));
        }

        assertThrows(IOException.class, () -> write(layout));
    }

    @Test
    void refusesToWriteALabelLongerThanTheReaderAccepts() {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        layout.texts.add(
                new GrugGuiBuilder.TextDef("a".repeat(GrugGuiLayoutCodec.MAX_TEXT + 1), 0, 0, 0));

        assertThrows(
                IOException.class,
                () -> write(layout),
                "a label the client's reader refuses must not be sent, or the client loses the"
                        + " connection the layout travelled over");
    }

    @Test
    void refusesToWriteATexturePathLongerThanTheReaderAccepts() {
        GrugGuiBuilder layout = new GrugGuiBuilder("a".repeat(GrugGuiLayoutCodec.MAX_TEXT + 1));

        assertThrows(IOException.class, () -> write(layout));
    }

    @Test
    void countsALabelsBytesRatherThanItsCharacters() throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        // Two bytes each, so this label is exactly the most bytes a layout may hold.
        String longest = "\u00e9".repeat(GrugGuiLayoutCodec.MAX_TEXT / 2);
        layout.texts.add(new GrugGuiBuilder.TextDef(longest, 0, 0, 0));

        GrugGuiBuilder read = roundTrip(layout);
        assertEquals(longest, read.texts.get(0).text());

        layout.texts.clear();
        layout.texts.add(new GrugGuiBuilder.TextDef(longest + "\u00e9", 0, 0, 0));
        assertThrows(IOException.class, () -> write(layout));
    }

    @Test
    void writesTheMostRecordsTheReaderAccepts() throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        for (int i = 0; i < GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            layout.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(i, i, i));
            layout.craftingResults.add(new GrugGuiBuilder.CraftingResultDef(i, i));
            layout.slots.add(new GrugGuiBuilder.SlotDef(i, i, i));
            layout.progressBars.add(
                    new GrugGuiBuilder.ProgressBarDef("burn " + i, i, i, i, i, i, i));
            layout.texts.add(new GrugGuiBuilder.TextDef("text " + i, i, i, i));
        }

        GrugGuiBuilder read = roundTrip(layout);

        assertEquals(layout.craftingGrids, read.craftingGrids);
        assertEquals(layout.craftingResults, read.craftingResults);
        assertEquals(layout.slots, read.slots);
        assertEquals(layout.progressBars, read.progressBars);
        assertEquals(layout.texts, read.texts);
    }

    @Test
    void skippingALayoutConsumesExactlyWhatWritingItWrote() throws IOException {
        GrugGuiBuilder layout =
                new GrugGuiBuilder("coverage/assets/grug/textures/gui/crafting.png");
        layout.hasPlayerInventory = true;
        layout.playerInvX = 8;
        layout.playerInvY = 84;
        layout.hotbarX = 8;
        layout.hotbarY = 142;
        layout.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(0, 30, 17));
        layout.craftingResults.add(new GrugGuiBuilder.CraftingResultDef(124, 35));
        layout.slots.add(new GrugGuiBuilder.SlotDef(0, 80, 41));
        layout.progressBars.add(new GrugGuiBuilder.ProgressBarDef("burn", 80, 24, 14, 14, 176, 0));
        layout.liquidGauges.add(
                new GrugGuiBuilder.LiquidGaugeDef("fuel", "fuel_liquid", 104, 19, 58));
        layout.images.add(new GrugGuiBuilder.ImageDef(104, 19, 176, 0, 16, 60));
        layout.texts.add(new GrugGuiBuilder.TextDef("Storage", 8, 6, 0x404040));
        layout.texts.add(new GrugGuiBuilder.TextDef("\u00e9t\u00e9", 8, 20, 0xff0000));

        DataInputStream in =
                new DataInputStream(new ByteArrayInputStream(writtenWithMarker(layout)));

        GrugGuiLayoutCodec.skip(in);

        assertEquals(
                MARKER,
                in.readInt(),
                "a skipped layout has to step over exactly the bytes it wrote, or the reader of a"
                        + " stream with no packet lengths loses the packets after it");
    }

    @Test
    void refusesToSkipAnOversizedTextLength() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(GrugGuiLayoutCodec.MAX_TEXT + 1);
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        assertThrows(IOException.class, () -> skip(bytes.toByteArray()));
    }

    @Test
    void refusesToSkipATextShorterThanItsLength() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(4);
            out.writeByte('a');
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        assertThrows(EOFException.class, () -> skip(bytes.toByteArray()));
    }

    /**
     * The bytes before the first record: an empty texture, no player inventory, zero placement, and
     * the seven counts a stream declares.
     */
    private static byte[] layoutHeader(int grids, int results, int texts) throws IOException {
        return header(grids, results, 0, 0, 0, 0, texts);
    }

    private static byte[] slotHeader(int slots) throws IOException {
        return header(0, 0, slots, 0, 0, 0, 0);
    }

    private static byte[] barHeader(int bars) throws IOException {
        return header(0, 0, 0, bars, 0, 0, 0);
    }

    private static byte[] header(
            int grids, int results, int slots, int bars, int gauges, int images, int texts)
            throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(0);
            out.writeBoolean(false);
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(grids);
            out.writeInt(results);
            out.writeInt(slots);
            out.writeInt(bars);
            out.writeInt(gauges);
            out.writeInt(images);
            out.writeInt(texts);
        }
        return bytes.toByteArray();
    }

    private static GrugGuiBuilder roundTrip(GrugGuiBuilder layout) throws IOException {
        return read(write(layout));
    }

    private static byte[] write(GrugGuiBuilder layout) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            GrugGuiLayoutCodec.write(out, layout);
        }
        return bytes.toByteArray();
    }

    /** A written layout and the marker after it, as one stream's bytes. */
    private static byte[] writtenWithMarker(GrugGuiBuilder layout) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            GrugGuiLayoutCodec.write(out, layout);
            out.writeInt(MARKER);
        }
        return bytes.toByteArray();
    }

    private static GrugGuiBuilder read(byte[] bytes) throws IOException {
        return GrugGuiLayoutCodec.read(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    private static void skip(byte[] bytes) throws IOException {
        GrugGuiLayoutCodec.skip(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    @Test
    void roundTripsAScrollbar() throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        layout.widgets.scrollbar = new GrugGuiWidgets.Scrollbar("row", 1, 2, 30, 4, 3, 2);

        GrugGuiWidgets.Scrollbar read = roundTrip(layout).widgets.scrollbar;

        assertEquals("row", read.name);
        assertEquals(1, read.x);
        assertEquals(2, read.y);
        assertEquals(30, read.height);
        assertEquals(4, read.last);
        assertEquals(3, read.value);
        assertEquals(2, read.step);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        GrugGuiLayoutCodec.write(new DataOutputStream(bytes), layout);
        GrugGuiLayoutCodec.skip(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test
    void roundTripsBoundSlotsAndTheWidgetRecords() throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder("");
        layout.boundSlots.add(
                new GrugGuiBuilder.BoundSlotDef(
                        GrugGuiBuilder.BoundSlotDef.STACK, null, "cards", 0, null, null, 8, 9));
        layout.widgets.icons.add(new GrugGuiWidgets.Icon(null, "stick", 1, 2, "a stick"));
        layout.widgets.overlayRects.add(new GrugGuiBuilder.RectDef(1, 2, 3, 4, 5));
        layout.widgets.sheets.add(new GrugGuiWidgets.Sheet("sheet.png", 1, 2, 3, 4, 5, 6));
        layout.widgets.textField = new GrugTextField("name", "text", 1, 2, 3, 4, true);
        layout.widgets.views.add(GrugItemView.sent("rows", 1, 2, 9));

        GrugGuiBuilder read = roundTrip(layout);

        assertEquals(GrugGuiBuilder.BoundSlotDef.STACK, read.boundSlots.get(0).kind);
        assertEquals("stick", read.widgets.icons.get(0).itemName);
        assertEquals("a stick", read.widgets.icons.get(0).tooltip);
        assertEquals(5, read.widgets.overlayRects.get(0).color());
        assertEquals("sheet.png", read.widgets.sheets.get(0).path);
        assertEquals("text", read.widgets.textField.text);
        assertTrue(read.widgets.textField.search);
        assertEquals("rows", read.widgets.views.get(0).list);
        assertEquals(9, read.widgets.views.get(0).columns);

        DataInputStream in =
                new DataInputStream(new ByteArrayInputStream(writtenWithMarker(layout)));
        GrugGuiLayoutCodec.skip(in);
        assertEquals(MARKER, in.readInt(), "a skipped layout steps over every record");
    }
}
