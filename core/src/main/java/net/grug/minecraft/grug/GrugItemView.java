package net.grug.minecraft.grug;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A scrolling grid of the items a mod store list holds, which a GUI draws with no slot behind a
 * cell (#2439). The side that owns the data refreshes {@link #rows} from the store, and a joined
 * client is sent them.
 */
public final class GrugItemView {
    /** The most views one GUI holds. */
    public static final int MAX_VIEWS = 8;

    /** The edge of one cell, which is a slot's pitch. */
    private static final int CELL = 18;

    /** The wheel press a screen sends the server, which no script's button can be named. */
    private static final String WHEEL = "\u0000wheel:";

    /** One record of the list: what one cell draws. */
    public static final class Row {
        public final String itemName;
        public final int damage;
        public final double count;

        public Row(String itemName, int damage, double count) {
            this.itemName = itemName;
            this.damage = damage;
            this.count = count;
        }
    }

    public final String list;
    public final int x;
    public final int y;
    public final int columns;

    /** The store holding the list, or null on a client that is sent the rows. */
    private final GrugStore store;

    public List<Row> rows = new ArrayList<>();

    /** How many rows of cells the view is scrolled down. */
    public int scroll;

    /** How many rows of cells the window shows, which only the client that draws it knows. */
    public int visibleRows;

    GrugItemView(GrugStore store, String list, int x, int y, int columns) {
        this.store = store;
        this.list = list;
        this.x = x;
        this.y = y;
        this.columns = columns;
    }

    /** The view a client builds from a layout packet. */
    public static GrugItemView sent(String list, int x, int y, int columns) {
        return new GrugItemView(null, list, x, y, columns);
    }

    /**
     * Reads the list again, and answers whether what it holds changed. A record with no item is
     * left out.
     *
     * @param itemName the name both sides know an item by
     */
    public boolean refresh(Function<Object, String> itemName) {
        if (store == null) return false;
        List<Row> read = new ArrayList<>();
        // A key that holds a number is no list, and shows nothing.
        int size = store.holdsNumber(list) ? 0 : (int) store.listSize(list);
        for (int index = 0; index < size; index++) {
            Object item = store.getListItem(list, index, "item");
            if (item == null) continue;
            read.add(
                    new Row(
                            itemName.apply(item),
                            (int) store.getListNumber(list, index, "damage"),
                            store.getListNumber(list, index, "count")));
        }
        boolean changed = !sameRows(rows, read);
        rows = read;
        return changed;
    }

    private static boolean sameRows(List<Row> first, List<Row> second) {
        if (first.size() != second.size()) return false;
        for (int i = 0; i < first.size(); i++) {
            Row a = first.get(i);
            Row b = second.get(i);
            if (a.damage != b.damage || a.count != b.count || !a.itemName.equals(b.itemName)) {
                return false;
            }
        }
        return true;
    }

    /** The record a visible cell shows, which may be past the end. */
    public int recordAt(int cell) {
        return scroll * columns + cell;
    }

    /** The row a visible cell shows, or null when the cell is empty. */
    public Row rowAt(int cell) {
        int record = recordAt(cell);
        return record >= 0 && record < rows.size() ? rows.get(record) : null;
    }

    /** The visible cell under a point from the view's corner, or -1 when the point is outside. */
    public int cellAt(int dx, int dy) {
        int column = Math.floorDiv(dx + 1, CELL);
        int row = Math.floorDiv(dy + 1, CELL);
        if (column < 0 || column >= columns || row < 0 || row >= visibleRows) return -1;
        return row * columns + column;
    }

    /** What a press of {@code button} on a visible cell says to {@code gui_button}. */
    public String press(String name, int cell, int button) {
        return name + ":" + button + ":" + recordAt(cell);
    }

    /** The largest scroll, which puts the last record in the last visible row. */
    public int maxScroll() {
        return Math.max(0, (rows.size() + columns - 1) / columns - visibleRows);
    }

    /** Moves by {@code notches} of the wheel, down for a positive number. */
    public void scrollBy(int notches) {
        long moved = scroll + (long) notches * Math.max(1, visibleRows / 6);
        scroll = (int) Math.max(0, Math.min(maxScroll(), moved));
    }

    /** The press that asks the side that owns view {@code index} to scroll it. */
    public static String wheelPress(int index, int notches, int visibleRows) {
        return WHEEL + index + ":" + notches + ":" + visibleRows;
    }

    /** Applies a {@link #wheelPress}, answering false for any other press. */
    public static boolean applyWheel(List<GrugItemView> views, String press) {
        if (!press.startsWith(WHEEL)) return false;
        String[] parts = press.substring(WHEEL.length()).split(":");
        GrugItemView view = views.get(Integer.parseInt(parts[0]));
        view.visibleRows = Integer.parseInt(parts[2]);
        view.scrollBy(Integer.parseInt(parts[1]));
        return true;
    }
}
