package net.grug.minecraft.gui;

import net.grug.minecraft.grug.GrugItemView;

import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * The layout of a grug GUI in the bytes of a packet: the texture, the player inventory's placement,
 * the crafting grids, the crafting results, the plain slots, the progress bars, the liquid gauges,
 * the images, the labels, the panel's size, the rectangles and the aligned labels.
 *
 * <p>A server builds a GUI's container from the layout a mod filled in, and the joining client
 * cannot rebuild that layout from its own copy of a {@code GrugGuiBuilder}, so the layout crosses
 * the process boundary and both sides build their slots from the same records. Every loader that
 * opens a GUI on a dedicated server writes it with this class, so their slot order cannot drift
 * apart.
 *
 * <p>The game's own string codec is not used, so a label is not capped at its length. A length is
 * bounded here instead, so a corrupt stream cannot ask for a huge allocation, and so are the record
 * counts, so it cannot make the reader loop until the stream ends. A layout holding more records or
 * a longer text than the reader accepts is refused when it is written too, because the alternative
 * is a client that refuses the packet and loses the connection the server sent it over.
 */
public final class GrugGuiLayoutCodec {
    /** The most bytes one label or texture path may hold. */
    public static final int MAX_TEXT = 1 << 20;

    /**
     * The most grids, results or labels one layout may hold. A layout is a handful of each, and a
     * corrupt or hostile stream must not be able to make a client loop until the stream ends.
     */
    public static final int MAX_ENTRIES = 64;

    /** The most slots of one kind: the cell workbench binds 66 (#2439). */
    public static final int MAX_SLOTS = 128;

    private GrugGuiLayoutCodec() {}

    /**
     * The bytes {@code text} takes in a layout, which is the measure {@link #MAX_TEXT} bounds. A
     * caller that adds a label asks this before it adds one, so the layout a script builds is one
     * the reader accepts and the call that would not fit is the thing that fails.
     */
    public static int textBytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    /** Writes {@code layout} field for field, in the order {@link #read} reads it. */
    public static void write(DataOutput out, GrugGuiBuilder layout) throws IOException {
        writeText(out, layout.texturePath != null ? layout.texturePath : "");
        out.writeBoolean(layout.hasPlayerInventory);
        out.writeInt(layout.playerInvX);
        out.writeInt(layout.playerInvY);
        out.writeInt(layout.hotbarX);
        out.writeInt(layout.hotbarY);

        writeCount(out, layout.craftingGrids.size(), "grids");
        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            out.writeInt(grid.startSlot());
            out.writeInt(grid.x());
            out.writeInt(grid.y());
        }

        writeCount(out, layout.craftingResults.size(), "results");
        for (GrugGuiBuilder.CraftingResultDef result : layout.craftingResults) {
            out.writeInt(result.x());
            out.writeInt(result.y());
        }

        writeCount(out, layout.slots.size(), "slots", MAX_SLOTS);
        for (GrugGuiBuilder.SlotDef slot : layout.slots) {
            out.writeInt(slot.slot());
            out.writeInt(slot.x());
            out.writeInt(slot.y());
        }

        writeCount(out, layout.boundSlots.size(), "bound slots", MAX_SLOTS);
        for (GrugGuiBuilder.BoundSlotDef slot : layout.boundSlots) {
            out.writeByte(slot.kind);
            out.writeInt(slot.x);
            out.writeInt(slot.y);
        }

        writeCount(out, layout.progressBars.size(), "progress bars");
        for (GrugGuiBuilder.ProgressBarDef bar : layout.progressBars) {
            writeText(out, bar.savedNumber());
            out.writeInt(bar.x());
            out.writeInt(bar.y());
            out.writeInt(bar.width());
            out.writeInt(bar.height());
            out.writeInt(bar.u());
            out.writeInt(bar.v());
        }

        writeCount(out, layout.liquidGauges.size(), "liquid gauges");
        for (GrugGuiBuilder.LiquidGaugeDef gauge : layout.liquidGauges) {
            writeText(out, gauge.savedNumber());
            writeText(out, gauge.savedLiquid());
            out.writeInt(gauge.x());
            out.writeInt(gauge.y());
            out.writeInt(gauge.height());
        }

        writeCount(out, layout.images.size(), "images");
        for (GrugGuiBuilder.ImageDef image : layout.images) {
            out.writeInt(image.x());
            out.writeInt(image.y());
            out.writeInt(image.u());
            out.writeInt(image.v());
            out.writeInt(image.width());
            out.writeInt(image.height());
        }

        writeCount(out, layout.texts.size(), "texts");
        for (GrugGuiBuilder.TextDef text : layout.texts) {
            writeText(out, text.text());
            out.writeInt(text.x());
            out.writeInt(text.y());
            out.writeInt(text.color());
        }

        out.writeInt(layout.width);
        out.writeInt(layout.height);
        writeCount(out, layout.rects.size(), "rectangles");
        for (GrugGuiBuilder.RectDef rect : layout.rects) {
            out.writeInt(rect.x());
            out.writeInt(rect.y());
            out.writeInt(rect.width());
            out.writeInt(rect.height());
            out.writeInt(rect.color());
        }
        writeCount(out, layout.labels.size(), "aligned texts");
        for (GrugGuiBuilder.LabelDef label : layout.labels) {
            writeText(out, label.text());
            out.writeInt(label.x());
            out.writeInt(label.y());
            out.writeInt(label.color());
            out.writeFloat(label.align());
            out.writeFloat(label.scale());
            out.writeInt(label.maxWidth());
        }
        writeWidgets(out, layout.widgets);
    }

    /** The pressable parts; a slot's rules stay with the server, which applies its clicks. */
    private static void writeWidgets(DataOutput out, GrugGuiWidgets widgets) throws IOException {
        writeCount(out, widgets.buttons.size(), "buttons");
        for (GrugGuiWidgets.Button button : widgets.buttons) {
            writeText(out, button.name);
            writeText(out, button.label);
            out.writeInt(button.x);
            out.writeInt(button.y);
            out.writeInt(button.width);
            out.writeInt(button.height);
            out.writeBoolean(button.top);
            out.writeBoolean(button.any);
            out.writeBoolean(button.area);
        }
        writeCount(out, widgets.pressGrids.size(), "press grids");
        for (GrugGuiWidgets.PressGrid grid : widgets.pressGrids) {
            writeText(out, grid.name);
            out.writeInt(grid.x);
            out.writeInt(grid.y);
            out.writeInt(grid.columns);
            out.writeInt(grid.rows);
        }
        GrugGuiWidgets.Scrollbar bar = widgets.scrollbar;
        out.writeBoolean(bar != null);
        if (bar != null) {
            writeText(out, bar.name);
            out.writeInt(bar.x);
            out.writeInt(bar.y);
            out.writeInt(bar.height);
            out.writeInt(bar.last);
            out.writeInt(bar.value);
            out.writeInt(bar.step);
        }
        writeText(out, widgets.shiftClickButton);
        writeText(out, widgets.tickerName);
        out.writeInt(widgets.tickerTicks);
        out.writeBoolean(widgets.fit);
        out.writeInt(widgets.fitBase);
        out.writeInt(widgets.fitReserved);
        out.writeInt(widgets.fitMaxRows);
        writeCount(out, widgets.icons.size(), "icons");
        for (GrugGuiWidgets.Icon icon : widgets.icons) {
            writeText(out, icon.itemName);
            out.writeInt(icon.x);
            out.writeInt(icon.y);
            writeText(out, icon.tooltip);
        }
        writeCount(out, widgets.overlayRects.size(), "overlay rectangles");
        for (GrugGuiBuilder.RectDef rect : widgets.overlayRects) {
            out.writeInt(rect.x());
            out.writeInt(rect.y());
            out.writeInt(rect.width());
            out.writeInt(rect.height());
            out.writeInt(rect.color());
        }
        writeCount(out, widgets.sheets.size(), "textures");
        for (GrugGuiWidgets.Sheet sheet : widgets.sheets) {
            writeText(out, sheet.path);
            out.writeInt(sheet.x);
            out.writeInt(sheet.y);
            out.writeInt(sheet.u);
            out.writeInt(sheet.v);
            out.writeInt(sheet.width);
            out.writeInt(sheet.height);
        }
        GrugTextField field = widgets.textField;
        out.writeBoolean(field != null);
        if (field != null) {
            writeText(out, field.name);
            writeText(out, field.text);
            out.writeInt(field.x);
            out.writeInt(field.y);
            out.writeInt(field.width);
            out.writeInt(field.height);
            out.writeBoolean(field.search);
        }
        writeText(out, widgets.viewButton);
        writeCount(out, widgets.views.size(), "views");
        for (GrugItemView view : widgets.views) {
            writeText(out, view.list);
            out.writeInt(view.x);
            out.writeInt(view.y);
            out.writeInt(view.columns);
        }
    }

    private static void readWidgets(DataInputStream in, boolean keep, GrugGuiWidgets widgets)
            throws IOException {
        int buttons = readCount(in, "buttons");
        for (int i = 0; i < buttons; i++) {
            String name = readText(in, keep);
            String label = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int width = in.readInt();
            int height = in.readInt();
            boolean top = in.readBoolean();
            boolean any = in.readBoolean();
            boolean area = in.readBoolean();
            if (keep) {
                widgets.buttons.add(
                        new GrugGuiWidgets.Button(
                                name, label, x, y, width, height, top, any, area));
            }
        }
        int grids = readCount(in, "press grids");
        for (int i = 0; i < grids; i++) {
            String name = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int columns = in.readInt();
            int rows = in.readInt();
            if (keep) {
                widgets.pressGrids.add(new GrugGuiWidgets.PressGrid(name, x, y, columns, rows));
            }
        }
        if (in.readBoolean()) {
            String name = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int height = in.readInt();
            int last = in.readInt();
            int value = in.readInt();
            int step = in.readInt();
            if (keep) {
                widgets.scrollbar =
                        new GrugGuiWidgets.Scrollbar(name, x, y, height, last, value, step);
            }
        }
        widgets.shiftClickButton = readText(in, keep);
        widgets.tickerName = readText(in, keep);
        widgets.tickerTicks = in.readInt();
        widgets.fit = in.readBoolean();
        widgets.fitBase = in.readInt();
        widgets.fitReserved = in.readInt();
        widgets.fitMaxRows = in.readInt();
        int icons = readCount(in, "icons");
        for (int i = 0; i < icons; i++) {
            String itemName = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            String tooltip = readText(in, keep);
            if (keep) {
                widgets.icons.add(new GrugGuiWidgets.Icon(null, itemName, x, y, tooltip));
            }
        }
        int overlays = readCount(in, "overlay rectangles");
        for (int i = 0; i < overlays; i++) {
            int x = in.readInt();
            int y = in.readInt();
            int width = in.readInt();
            int height = in.readInt();
            int color = in.readInt();
            if (keep) {
                widgets.overlayRects.add(new GrugGuiBuilder.RectDef(x, y, width, height, color));
            }
        }
        int sheets = readCount(in, "textures");
        for (int i = 0; i < sheets; i++) {
            String path = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int u = in.readInt();
            int v = in.readInt();
            int width = in.readInt();
            int height = in.readInt();
            if (keep) {
                widgets.sheets.add(new GrugGuiWidgets.Sheet(path, x, y, u, v, width, height));
            }
        }
        if (in.readBoolean()) {
            String name = readText(in, keep);
            String text = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int width = in.readInt();
            int height = in.readInt();
            boolean search = in.readBoolean();
            if (keep) {
                widgets.textField = new GrugTextField(name, text, x, y, width, height, search);
            }
        }
        widgets.viewButton = readText(in, keep);
        int views = readCount(in, "views");
        for (int i = 0; i < views; i++) {
            String list = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int columns = in.readInt();
            if (keep) {
                widgets.views.add(GrugItemView.sent(list, x, y, columns));
            }
        }
    }

    /** Reads what {@link #write} wrote, refusing a text length no layout can hold. */
    public static GrugGuiBuilder read(DataInputStream in) throws IOException {
        return read(in, true);
    }

    /**
     * Consumes what {@link #write} wrote and throws it away, for the side of a connection that only
     * has to stay in step with the stream.
     *
     * <p>The game reads a packet's body straight from the connection, with no length in front of
     * it, so the side that must not decode a layout still has to read exactly as much as a decoder
     * would. It is walked here rather than built, so a body a client sends a server is not turned
     * into a layout of its own.
     */
    public static void skip(DataInputStream in) throws IOException {
        read(in, false);
    }

    /**
     * Reads the layout field for field, or with {@code keep} false only walks the same fields and
     * drops what it read. One implementation, so the fields a skipped layout steps over cannot
     * drift from the fields a decoded one reads.
     */
    private static GrugGuiBuilder read(DataInputStream in, boolean keep) throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder(readText(in, keep));
        layout.hasPlayerInventory = in.readBoolean();
        layout.playerInvX = in.readInt();
        layout.playerInvY = in.readInt();
        layout.hotbarX = in.readInt();
        layout.hotbarY = in.readInt();

        int grids = readCount(in, "grids");
        for (int i = 0; i < grids; i++) {
            int startSlot = in.readInt();
            int x = in.readInt();
            int y = in.readInt();
            if (keep) {
                layout.craftingGrids.add(new GrugGuiBuilder.CraftingGridDef(startSlot, x, y));
            }
        }

        int results = readCount(in, "results");
        for (int i = 0; i < results; i++) {
            int x = in.readInt();
            int y = in.readInt();
            if (keep) {
                layout.craftingResults.add(new GrugGuiBuilder.CraftingResultDef(x, y));
            }
        }

        int slots = readCount(in, "slots", MAX_SLOTS);
        for (int i = 0; i < slots; i++) {
            int slot = in.readInt();
            int x = in.readInt();
            int y = in.readInt();
            if (keep) {
                layout.slots.add(new GrugGuiBuilder.SlotDef(slot, x, y));
            }
        }

        int bound = readCount(in, "bound slots", MAX_SLOTS);
        for (int i = 0; i < bound; i++) {
            int kind = in.readByte();
            int x = in.readInt();
            int y = in.readInt();
            if (keep) {
                layout.boundSlots.add(
                        new GrugGuiBuilder.BoundSlotDef(kind, null, "", i, null, null, x, y));
            }
        }

        int bars = readCount(in, "progress bars");
        for (int i = 0; i < bars; i++) {
            String name = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int width = in.readInt();
            int height = in.readInt();
            int u = in.readInt();
            int v = in.readInt();
            if (keep) {
                layout.progressBars.add(
                        new GrugGuiBuilder.ProgressBarDef(name, x, y, width, height, u, v));
            }
        }

        int gauges = readCount(in, "liquid gauges");
        for (int i = 0; i < gauges; i++) {
            String savedNumber = readText(in, keep);
            String savedLiquid = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int height = in.readInt();
            if (keep) {
                layout.liquidGauges.add(
                        new GrugGuiBuilder.LiquidGaugeDef(savedNumber, savedLiquid, x, y, height));
            }
        }

        int images = readCount(in, "images");
        for (int i = 0; i < images; i++) {
            int x = in.readInt();
            int y = in.readInt();
            int u = in.readInt();
            int v = in.readInt();
            int width = in.readInt();
            int height = in.readInt();
            if (keep) {
                layout.images.add(new GrugGuiBuilder.ImageDef(x, y, u, v, width, height));
            }
        }

        int texts = readCount(in, "texts");
        for (int i = 0; i < texts; i++) {
            String text = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int color = in.readInt();
            if (keep) {
                layout.texts.add(new GrugGuiBuilder.TextDef(text, x, y, color));
            }
        }

        layout.width = in.readInt();
        layout.height = in.readInt();
        int rects = readCount(in, "rectangles");
        for (int i = 0; i < rects; i++) {
            int x = in.readInt();
            int y = in.readInt();
            int width = in.readInt();
            int height = in.readInt();
            int color = in.readInt();
            if (keep) {
                layout.rects.add(new GrugGuiBuilder.RectDef(x, y, width, height, color));
            }
        }
        int labels = readCount(in, "aligned texts");
        for (int i = 0; i < labels; i++) {
            String text = readText(in, keep);
            int x = in.readInt();
            int y = in.readInt();
            int color = in.readInt();
            float align = in.readFloat();
            float scale = in.readFloat();
            int maxWidth = in.readInt();
            if (keep) {
                layout.labels.add(
                        new GrugGuiBuilder.LabelDef(text, x, y, color, align, scale, maxWidth));
            }
        }
        readWidgets(in, keep, layout.widgets);
        return layout;
    }

    /** Writes a record count, refusing one no layout could have read back. */
    private static void writeCount(DataOutput out, int count, String what) throws IOException {
        writeCount(out, count, what, MAX_ENTRIES);
    }

    private static void writeCount(DataOutput out, int count, String what, int most)
            throws IOException {
        if (count > most) {
            throw new IOException("a GUI layout names " + count + " " + what);
        }
        out.writeInt(count);
    }

    /** Reads a record count, refusing one no layout can hold. */
    private static int readCount(DataInput in, String what) throws IOException {
        return readCount(in, what, MAX_ENTRIES);
    }

    private static int readCount(DataInput in, String what, int most) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > most) {
            throw new IOException("a GUI layout names " + count + " " + what);
        }
        return count;
    }

    /**
     * Writes a text, refusing one longer than {@link #MAX_TEXT}, which is the length the reader
     * refuses. A text no reader accepts is not written, so no caller can send a client a layout it
     * would refuse and lose the connection over.
     */
    private static void writeText(DataOutput out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_TEXT) {
            throw new IOException("a GUI layout's text is " + bytes.length + " bytes long");
        }
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    /**
     * Reads a text, or with {@code keep} false skips its bytes and answers an empty one. A server
     * that only consumes a client's layout reads no text at all, so the most a body can cost it is
     * the buffer this copies into, never a text of the largest length it declares.
     */
    private static String readText(DataInputStream in, boolean keep) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_TEXT) {
            throw new IOException("a GUI layout's text is " + length + " bytes long");
        }
        if (!keep) {
            skipFully(in, length);
            return "";
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /** Reads past {@code length} bytes, in pieces so no text's size becomes one allocation. */
    private static void skipFully(DataInputStream in, int length) throws IOException {
        byte[] scratch = new byte[Math.min(length, 1 << 13)];
        int left = length;
        while (left > 0) {
            int read = in.read(scratch, 0, Math.min(scratch.length, left));
            if (read < 0) {
                throw new EOFException(
                        "a GUI layout's text is shorter than its " + length + " bytes");
            }
            left -= read;
        }
    }
}
