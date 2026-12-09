package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A loader's recipe index, as the recipe screen reads it (#867).
 *
 * <p>A loader builds one of these once, filling it from its own recipe tables, and hands it to
 * {@link GrugRecipeBookAdapter}. A recipe is a number: the index of the recipe in its category's
 * own list, so nothing here hands out a game object and a grug script never holds one past the call
 * that made it.
 *
 * <p>A recipe's slots are its inputs first and then its outputs, in the order the layout draws
 * them. An empty cell of a crafting grid is a slot with no items, and a focus lookup counts a
 * recipe once however many of its slots hold the item.
 */
public final class GrugRecipeBook {

    /** One slot of a recipe: the items it accepts or yields, and the stack the icon shows. */
    public static final class Slot {
        private final List<Object> items;
        private final int amount;

        public Slot(List<Object> items, int amount) {
            this.items = items;
            this.amount = amount;
        }

        public List<Object> items() {
            return items;
        }

        public int amount() {
            return amount;
        }
    }

    /** One recipe: its slots and the numbers its drawing asks for by name. */
    public static final class Entry {
        private final List<Slot> slots;
        private final int inputSlots;
        private final List<Object> inputs = new ArrayList<>();
        private final List<Object> outputs = new ArrayList<>();
        private final Map<String, Double> values = new LinkedHashMap<>();

        public Entry(List<Slot> slots, int inputSlots) {
            this.slots = slots;
            this.inputSlots = inputSlots;
            for (int index = 0; index < slots.size(); index++) {
                List<Object> into = index < inputSlots ? inputs : outputs;
                for (Object item : slots.get(index).items()) {
                    if (!into.contains(item)) {
                        into.add(item);
                    }
                }
            }
        }

        public List<Slot> slots() {
            return slots;
        }

        /**
         * How many of the slots are inputs, in the order a transfer fills them. The rest are the
         * outputs, which no transfer moves.
         */
        public int inputSlots() {
            return inputSlots;
        }

        public List<Object> inputs() {
            return inputs;
        }

        public List<Object> outputs() {
            return outputs;
        }

        public void put(String name, double value) {
            values.put(name, value);
        }

        /** The named number, or 0 when the recipe has none, which the screen draws as no text. */
        public double value(String name) {
            Double value = values.get(name);
            return value == null ? 0.0 : value;
        }
    }

    /** One category: its layout kind, its title, and its recipes in the order it lists them. */
    public static final class Category {
        private final String kind;
        private final String name;
        private final List<Entry> recipes = new ArrayList<>();
        private final List<Object> catalysts = new ArrayList<>();

        public Category(String kind, String name) {
            this.kind = kind;
            this.name = name;
        }

        public String kind() {
            return kind;
        }

        public String name() {
            return name;
        }

        public List<Entry> recipes() {
            return recipes;
        }

        /**
         * The items the reference registers as this category's catalysts, in the reference's own
         * order. The recipe screen draws them in a column beside the recipe, and clicking one opens
         * that item's recipes.
         */
        public List<Object> catalysts() {
            return catalysts;
        }
    }

    private final List<Category> categories;

    private GrugRecipeBook(List<Category> categories) {
        this.categories = categories;
    }

    public static GrugRecipeBook of(List<Category> categories) {
        return new GrugRecipeBook(categories);
    }

    public List<Category> categories() {
        return categories;
    }
}
