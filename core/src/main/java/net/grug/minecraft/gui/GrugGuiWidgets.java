package net.grug.minecraft.gui;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntToDoubleFunction;

/**
 * The pressable parts of a grug GUI and the rules of its filtered and limited slots (#2439): what a
 * press at a point says to the block's {@code gui_button} export, and what a slot accepts.
 *
 * <p>Everything here is a pure function of the layout, so a screen on any loader asks the same
 * questions and gets the same answers. The smoketest's {@code overlay_contexts.c} is the model.
 */
public final class GrugGuiWidgets {
    /** The most press grids one GUI holds. */
    public static final int MAX_PRESS_GRIDS = 4;

    /** The edge of one cell of a press grid, which is a slot's pitch. */
    private static final int CELL = 18;

    /** A rectangle of another sheet, drawn at a position of the panel. */
    @GrugGenerated("record-equivalent: a value holder with no decisions")
    public static final class Sheet {
        public final String path;
        public final int x;
        public final int y;
        public final int u;
        public final int v;
        public final int width;
        public final int height;

        public Sheet(String path, int x, int y, int u, int v, int width, int height) {
            this.path = path;
            this.x = x;
            this.y = y;
            this.u = u;
            this.v = v;
            this.width = width;
            this.height = height;
        }
    }

    /** A button, or with {@code any} a button or area that takes every mouse button. */
    @GrugGenerated("record-equivalent: a value holder with no decisions")
    public static final class Button {
        public final String name;
        public final String label;
        public final int x;
        public final int y;
        public final int width;
        public final int height;

        /** Whether a negative y stays above the panel's top rather than counting from below. */
        public final boolean top;

        /** Whether every mouse button presses it, and the press names the button. */
        public final boolean any;

        /** Whether it draws nothing. */
        public final boolean area;

        public Button(
                String name,
                String label,
                int x,
                int y,
                int width,
                int height,
                boolean top,
                boolean any,
                boolean area) {
            this.name = name;
            this.label = label;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.top = top;
            this.any = any;
            this.area = area;
        }
    }

    /** One press area over a block of 18 pixel cells, which names the cell pressed. */
    @GrugGenerated("record-equivalent: a value holder with no decisions")
    public static final class PressGrid {
        public final String name;
        public final int x;
        public final int y;
        public final int columns;
        public final int rows;

        public PressGrid(String name, int x, int y, int columns, int rows) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.columns = columns;
            this.rows = rows;
        }
    }

    /** The game's scrollbar, a 12 pixel track with its handle at {@code value} of {@code last}. */
    @GrugGenerated("record-equivalent: a value holder with no decisions")
    public static final class Scrollbar {
        public static final int WIDTH = 12;
        public static final int HANDLE = 15;

        public final String name;
        public final int x;
        public final int y;
        public final int height;
        public final int last;
        public final int value;
        public final int step;

        public Scrollbar(String name, int x, int y, int height, int last, int value, int step) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.height = height;
            this.last = last;
            this.value = value;
            this.step = step;
        }

        /** How far below the track's top the handle is drawn. */
        public int handle() {
            return last <= 0 ? 0 : Math.max(0, height - HANDLE) * value / last;
        }

        private String moveTo(int row) {
            return name + ":" + Math.max(0, Math.min(last, row));
        }
    }

    /** The GUI's one scrollbar, or null for none. */
    public Scrollbar scrollbar;

    /** What a wheel turn of {@code notches} rows down says, or null with no scrollbar to move. */
    public String wheelScrollbar(int notches) {
        if (scrollbar == null || scrollbar.last <= 0 || notches == 0) {
            return null;
        }
        return scrollbar.moveTo(scrollbar.value + Integer.signum(notches) * scrollbar.step);
    }

    /** What a left press on the scrollbar's track says, or null when the press is elsewhere. */
    private String pressScrollbar(int x, int y, int button, int panelHeight) {
        if (scrollbar == null || scrollbar.last <= 0 || button != 0) {
            return null;
        }
        int top = scrollbar.y < 0 ? scrollbar.y + panelHeight : scrollbar.y;
        if (x < scrollbar.x
                || x >= scrollbar.x + Scrollbar.WIDTH
                || y < top
                || y >= top + scrollbar.height) {
            return null;
        }
        int travel = Math.max(1, scrollbar.height - Scrollbar.HANDLE);
        float at = (y - top - Scrollbar.HANDLE / 2.0F) / travel;
        return scrollbar.moveTo(Math.round(at * scrollbar.last));
    }

    /** One item a filtered slot lists, and how many the filtered slots may hold of it. */
    @GrugGenerated("record-equivalent: a value holder with no decisions")
    /** One item's icon, drawn with no slot behind it. */
    public static final class Icon {
        /** The game's item, or null on a client that reads it by {@link #itemName}. */
        public final Object item;

        /** The name the two sides know the item by. */
        public final String itemName;

        public final int x;
        public final int y;
        public final String tooltip;

        public Icon(Object item, String itemName, int x, int y, String tooltip) {
            this.item = item;
            this.itemName = itemName;
            this.x = x;
            this.y = y;
            this.tooltip = tooltip;
        }
    }

    public static final class Filter {
        final int slot;
        final Object item;
        final int max;

        public Filter(int slot, Object item, int max) {
            this.slot = slot;
            this.item = item;
            this.max = max;
        }
    }

    public final List<Icon> icons = new ArrayList<>();

    /** Washes drawn over everything the panel draws, slot and view contents included. */
    public final List<GrugGuiBuilder.RectDef> overlayRects = new ArrayList<>();

    /** Images from other sheets, drawn over the background and the buttons. */
    public final List<Sheet> sheets = new ArrayList<>();

    /** The GUI's one text field, or null for none. */
    public GrugTextField textField;

    public final List<GrugItemView> views = new ArrayList<>();

    /** The name a press on a view's cell sends, or empty for none. */
    public String viewButton = "";

    public final List<Button> buttons = new ArrayList<>();
    public final List<PressGrid> pressGrids = new ArrayList<>();

    /** The server's rules, which never cross to a client: only the server applies its clicks. */
    public final List<Filter> filters = new ArrayList<>();

    /** A limit for each limited slot, as pairs of slot and limit. */
    public final List<int[]> limits = new ArrayList<>();

    /** The button a shift press on a player slot names, or empty for the game's own move. */
    public String shiftClickButton = "";

    /** The name a ticker sends every {@link #tickerTicks} ticks, or empty for none. */
    public String tickerName = "";

    public int tickerTicks;

    /** Whether the panel's height follows the window, and the numbers it follows it by. */
    public boolean fit;

    public int fitBase;
    public int fitReserved;
    public int fitMaxRows;

    /** The rows the fitted panel got, or 0 before it is fitted. */
    public int fitRows;

    /** The rows of 18 pixels a window of {@code windowHeight} leaves, from 3 to the cap. */
    public static int rows(int windowHeight, int base, int reserved, int maxRows) {
        return Math.max(3, Math.min(maxRows, (windowHeight - base - reserved) / CELL));
    }

    /** Whether any slot has a rule the game's own click path does not know. */
    public boolean restrictsSlots() {
        return !filters.isEmpty() || !limits.isEmpty();
    }

    /**
     * What a press of {@code button} at ({@code x}, {@code y}) from the panel's corner says, or
     * null when it presses nothing here.
     */
    public String pressAt(int x, int y, int button, int panelHeight) {
        String scrolled = pressScrollbar(x, y, button, panelHeight);
        if (scrolled != null) {
            return scrolled;
        }
        for (Button b : buttons) {
            int top = b.y < 0 && !b.top ? b.y + panelHeight : b.y;
            if (x < b.x || x >= b.x + b.width || y < top || y >= top + b.height) {
                continue;
            }
            if (b.any) {
                return b.name + ":" + button;
            }
            if (button == 0) {
                return b.name;
            }
        }
        for (GrugItemView view : views) {
            int top = view.y < 0 ? view.y + panelHeight : view.y;
            int cell = view.cellAt(x - view.x, y - top);
            if (cell >= 0 && !viewButton.isEmpty()) {
                return view.press(viewButton, cell, button);
            }
        }
        for (PressGrid grid : pressGrids) {
            int top = grid.y < 0 ? grid.y + panelHeight : grid.y;
            int column = Math.floorDiv(x - grid.x + 1, CELL);
            int row = Math.floorDiv(y - top + 1, CELL);
            if (column >= 0 && column < grid.columns && row >= 0 && row < grid.rows) {
                return grid.name + ":" + (row * grid.columns + column) + ":" + button;
            }
        }
        return null;
    }

    /** The most {@code slot} holds, which is {@code otherwise} unless a limit is smaller. */
    public int limit(int slot, int otherwise) {
        int most = otherwise;
        for (int[] limit : limits) {
            if (limit[0] == slot) {
                most = Math.min(otherwise, limit[1]);
            }
        }
        return most;
    }

    /**
     * Whether {@code slot} takes {@code item}: a slot with no filter takes anything, and a filtered
     * one takes a listed item while the filtered slots together hold fewer than its max of it.
     *
     * @param itemIn the item a slot holds, or null when it is empty
     * @param countIn how many a slot holds
     */
    public boolean accepts(
            int slot, Object item, IntFunction<Object> itemIn, IntToDoubleFunction countIn) {
        boolean filtered = false;
        for (Filter filter : filters) {
            if (filter.slot != slot) {
                continue;
            }
            filtered = true;
            if (filter.item != item) {
                continue;
            }
            double held = 0;
            List<Integer> counted = new ArrayList<>();
            for (Filter other : filters) {
                if (!counted.contains(other.slot)) {
                    counted.add(other.slot);
                    if (itemIn.apply(other.slot) == item) {
                        held += countIn.applyAsDouble(other.slot);
                    }
                }
            }
            return held < filter.max;
        }
        return !filtered;
    }
}
