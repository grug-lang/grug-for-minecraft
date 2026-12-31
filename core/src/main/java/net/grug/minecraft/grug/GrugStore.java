package net.grug.minecraft.grug;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A mod's own rows (#1836): under a name the mod chose, either one number or a list of records, and
 * a record holds numbers, texts and items in separate namespaces. A key keeps the kind it was
 * written with until it is removed. The rows are held in memory, and no loader saves them with the
 * world yet (#2439).
 */
public final class GrugStore {
    /** A call that named a row or a record it cannot use, with the message to report. */
    static final class Problem extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Problem(String message) {
            super(message, null, false, false);
        }
    }

    private static final class Record {
        final Map<String, Double> numbers = new HashMap<>();
        final Map<String, String> texts = new HashMap<>();
        final Map<String, Object> items = new HashMap<>();
        final Map<String, Object> stacks = new HashMap<>();

        private boolean sameAs(Record other) {
            if (!numbers.equals(other.numbers)
                    || !texts.equals(other.texts)
                    || !items.equals(other.items)
                    || !stacks.keySet().equals(other.stacks.keySet())) {
                return false;
            }
            for (Map.Entry<String, Object> entry : stacks.entrySet()) {
                if (!HostFunctions.sameKeptStack(
                        entry.getValue(), other.stacks.get(entry.getKey()))) {
                    return false;
                }
            }
            return true;
        }
    }

    private static final class Row {
        /** Null for a row that holds a number. */
        final List<Record> records;

        double number;

        Row(List<Record> records) {
            this.records = records;
        }

        private boolean sameAs(Row other) {
            if (records == null || other.records == null) {
                return records == other.records && number == other.number;
            }
            if (records.size() != other.records.size()) return false;
            for (int i = 0; i < records.size(); i++) {
                if (!records.get(i).sameAs(other.records.get(i))) return false;
            }
            return true;
        }
    }

    private static final Map<String, GrugStore> BY_MOD = new HashMap<>();

    private static final Map<String, GrugStore> BY_BAG = new HashMap<>();

    private final Map<String, Row> rows = new HashMap<>();

    static synchronized GrugStore forMod(String mod) {
        return BY_MOD.computeIfAbsent(mod, name -> new GrugStore());
    }

    /**
     * The data of the item stacks that carry {@code id} (#2439). A save keeps the id on the stack,
     * and the rows themselves are held in memory, as a mod's are.
     */
    static synchronized GrugStore forBag(String id) {
        return BY_BAG.computeIfAbsent(id, name -> new GrugStore());
    }

    /**
     * Gives a new stack data id its own copy of {@code source}'s rows, which is how an extra listed
     * stack starts with the data its item declared.
     */
    static synchronized String newBag(GrugStore source) {
        String id = UUID.randomUUID().toString();
        GrugStore bag = forBag(id);
        for (Map.Entry<String, Row> entry : source.rows.entrySet()) {
            Row from = entry.getValue();
            List<Record> records = null;
            if (from.records != null) {
                records = new ArrayList<>();
                for (Record record : from.records) {
                    Record copy = new Record();
                    copy.numbers.putAll(record.numbers);
                    copy.texts.putAll(record.texts);
                    copy.items.putAll(record.items);
                    copy.stacks.putAll(record.stacks);
                    records.add(copy);
                }
            }
            Row row = new Row(records);
            row.number = from.number;
            bag.rows.put(entry.getKey(), row);
        }
        return id;
    }

    private static final Map<Object, GrugStore> BY_ENTITY = new WeakHashMap<>();

    /** The data of an entity, which lives as long as the entity does (#2439). */
    static synchronized GrugStore forEntity(Object entity) {
        return BY_ENTITY.computeIfAbsent(entity, key -> new GrugStore());
    }

    /**
     * Whether two stack data ids hold the same rows. No id and no rows are the same, so a stack
     * never given data matches one whose data is empty.
     */
    public static synchronized boolean sameData(String first, String second) {
        Map<String, Row> a = rowsOf(first);
        Map<String, Row> b = rowsOf(second);
        if (!a.keySet().equals(b.keySet())) return false;
        for (Map.Entry<String, Row> entry : a.entrySet()) {
            if (!entry.getValue().sameAs(b.get(entry.getKey()))) return false;
        }
        return true;
    }

    private static Map<String, Row> rowsOf(String id) {
        GrugStore store = id == null ? null : BY_BAG.get(id);
        return store == null ? Collections.<String, Row>emptyMap() : store.rows;
    }

    /** The rows of a stack data id as text, which differs once any of them changes. */
    public static synchronized String signature(String id) {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Row> entry : new TreeMap<>(rowsOf(id)).entrySet()) {
            Row row = entry.getValue();
            text.append(entry.getKey()).append('=').append(row.number);
            if (row.records != null) {
                for (Record record : row.records) {
                    text.append(record.numbers).append(record.texts);
                    text.append(record.items).append(record.stacks);
                }
            }
            text.append(';');
        }
        return text.toString();
    }

    /**
     * Writes the numbers and texts of a stack data id's rows, for a client that draws from its own
     * copy of a server's stack. Items and stacks are handles of one game process, so they stay.
     */
    public static synchronized void writeBag(String id, DataOutput out) throws IOException {
        Map<String, Row> bag = rowsOf(id);
        out.writeInt(bag.size());
        for (Map.Entry<String, Row> entry : new TreeMap<>(bag).entrySet()) {
            Row row = entry.getValue();
            out.writeUTF(entry.getKey());
            out.writeDouble(row.number);
            out.writeInt(row.records == null ? -1 : row.records.size());
            if (row.records == null) continue;
            for (Record record : row.records) {
                out.writeInt(record.numbers.size());
                for (Map.Entry<String, Double> number : record.numbers.entrySet()) {
                    out.writeUTF(number.getKey());
                    out.writeDouble(number.getValue());
                }
                out.writeInt(record.texts.size());
                for (Map.Entry<String, String> text : record.texts.entrySet()) {
                    out.writeUTF(text.getKey());
                    out.writeUTF(text.getValue());
                }
            }
        }
    }

    /** Replaces a stack data id's rows with what {@link #writeBag} wrote. */
    public static synchronized void readBag(String id, DataInput in) throws IOException {
        GrugStore bag = forBag(id);
        bag.rows.clear();
        for (int rowsLeft = in.readInt(); rowsLeft > 0; rowsLeft--) {
            String key = in.readUTF();
            double value = in.readDouble();
            int size = in.readInt();
            Row row = new Row(size < 0 ? null : new ArrayList<>());
            row.number = value;
            for (int i = 0; i < size; i++) {
                Record record = new Record();
                for (int left = in.readInt(); left > 0; left--) {
                    String name = in.readUTF();
                    record.numbers.put(name, in.readDouble());
                }
                for (int left = in.readInt(); left > 0; left--) {
                    String name = in.readUTF();
                    record.texts.put(name, in.readUTF());
                }
                row.records.add(record);
            }
            bag.rows.put(key, row);
        }
    }

    /** Drops every mod's rows, so a test starts from none, as a fresh save does. */
    public static synchronized void clearAll() {
        for (GrugStore store : BY_MOD.values()) {
            store.rows.clear();
        }
        BY_BAG.clear();
        BY_ENTITY.clear();
    }

    double getNumber(String key) {
        Row row = rows.get(key);
        if (row == null) return 0;
        if (row.records != null) {
            throw new Problem("Store.get_number: the key " + key + " holds a list, not a number");
        }
        return row.number;
    }

    void setNumber(String key, double value) {
        Row row = rows.computeIfAbsent(key, name -> new Row(null));
        if (row.records != null) {
            throw new Problem(
                    "Store.set_number: the key "
                            + key
                            + " holds a list, so remove it first to reuse the name");
        }
        row.number = value;
    }

    boolean has(String key) {
        return rows.containsKey(key);
    }

    /** Whether {@code key} holds a number, so it is no list. */
    boolean holdsNumber(String key) {
        Row row = rows.get(key);
        return row != null && row.records == null;
    }

    void remove(String key) {
        rows.remove(key);
    }

    double listSize(String key) {
        Row row = rows.get(key);
        if (row == null) return 0;
        return list("list_size", key, row).size();
    }

    double listAppend(String key) {
        Row row = rows.computeIfAbsent(key, name -> new Row(new ArrayList<>()));
        if (row.records == null) {
            throw new Problem(
                    "Store.list_append: the key "
                            + key
                            + " holds a number, so remove it first to reuse the name");
        }
        row.records.add(new Record());
        return row.records.size() - 1;
    }

    void listRemove(String key, double index) {
        Record record = record(key, index);
        List<Record> records = rows.get(key).records;
        // By identity: Record keeps Object's equals.
        records.remove(record);
    }

    double getListNumber(String key, double index, String field) {
        return record(key, index).numbers.getOrDefault(field, 0.0);
    }

    void setListNumber(String key, double index, String field, double value) {
        record(key, index).numbers.put(field, value);
    }

    String getListText(String key, double index, String field) {
        return record(key, index).texts.getOrDefault(field, "");
    }

    void setListText(String key, double index, String field, String text) {
        record(key, index).texts.put(field, text);
    }

    /** The item under {@code field}, or null when the record never stored one there. */
    Object getListItem(String key, double index, String field) {
        return record(key, index).items.get(field);
    }

    void setListItem(String key, double index, String field, Object item) {
        record(key, index).items.put(field, item);
    }

    /** The stack under {@code field}, or null when the record never stored one there. */
    Object getListStack(String key, double index, String field) {
        return record(key, index).stacks.get(field);
    }

    void setListStack(String key, double index, String field, Object stack) {
        record(key, index).stacks.put(field, stack);
    }

    /**
     * A stable sort by one field. Texts compare as {@code String.compare} does, and a field that
     * either record holds as text compares as text, with a record without it counting as empty.
     */
    void sortList(String key, String field, boolean descending) {
        Row row = rows.get(key);
        if (row == null) return;
        Comparator<Record> order =
                (first, second) -> {
                    String a = first.texts.get(field);
                    String b = second.texts.get(field);
                    if (a != null || b != null) {
                        return (a == null ? "" : a).compareTo(b == null ? "" : b);
                    }
                    double x = first.numbers.getOrDefault(field, 0.0);
                    double y = second.numbers.getOrDefault(field, 0.0);
                    return x < y ? -1 : x > y ? 1 : 0;
                };
        Collections.sort(
                list("sort_list", key, row), descending ? Collections.reverseOrder(order) : order);
    }

    private static List<Record> list(String method, String key, Row row) {
        if (row.records == null) {
            throw new Problem(
                    "Store." + method + ": the key " + key + " holds a number, not a list");
        }
        return row.records;
    }

    /**
     * What a slot kept in record {@code index} of the list {@code key} holds: the item, its damage
     * and its count, or null for an empty slot.
     */
    public Object[] slotAt(String key, int index) {
        Row row = rows.get(key);
        if (row == null || row.records == null || index >= row.records.size()) return null;
        Record record = row.records.get(index);
        Object item = record.items.get("item");
        double count = record.numbers.getOrDefault("count", 0.0);
        if (item == null || count <= 0) return null;
        return new Object[] {item, record.numbers.getOrDefault("damage", 0.0), count};
    }

    /** Writes a slot's record, with a null item and a count of 0 for an empty slot. */
    public void setSlot(String key, int index, Object item, double damage, double count) {
        Row row = rows.computeIfAbsent(key, name -> new Row(new ArrayList<>()));
        if (row.records == null) {
            throw new Problem("GUI.add_item_slot: the key " + key + " holds a number, not a list");
        }
        while (row.records.size() <= index) row.records.add(new Record());
        Record record = row.records.get(index);
        if (item != null) record.items.put("item", item);
        record.numbers.put("damage", damage);
        record.numbers.put("count", count);
    }

    private Record record(String key, double index) {
        Row row = rows.get(key);
        List<Record> records = row == null ? null : row.records;
        int size = records == null ? 0 : records.size();
        if (index < 0 || index > Integer.MAX_VALUE || index != Math.floor(index)) {
            throw new Problem(
                    "The index has to be a whole number from 0 to " + Math.max(size - 1, 0));
        }
        if (index >= size) {
            throw new Problem("There is no record at index " + (long) index);
        }
        return records.get((int) index);
    }
}
