package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Covers the categories mods add after the version's own, through the host functions. */
class GrugModRecipesTest {

    private ModLoaderAdapter previous;

    /** An adapter with one category of its own that holds no recipe, and stacks of five. */
    private static ModLoaderAdapter adapter() {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        GrugModRecipesTest.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "recipeCategoryCount":
                                    return 1;
                                case "recipeCategoryKind":
                                    return "crafting";
                                case "recipeCategoryName":
                                    return "vanilla";
                                case "recipeCount":
                                case "recipeCountFor":
                                    return 0;
                                case "recipeIndexFor":
                                case "recipeSlotCount":
                                case "recipeSlotItemCount":
                                case "recipeSlotAmount":
                                    return 4;
                                case "recipeValue":
                                    return 2.0;
                                case "getStackItem":
                                    return args[0];
                                case "canonicalItem":
                                    // As Alpha's, where a block and its item are two objects.
                                    return ((String) args[0]).replace("block:", "");
                                case "getStackCount":
                                    return 5.0;
                                default:
                                    return null;
                            }
                        });
    }

    private static void set(ModLoaderAdapter adapter) throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        field.set(null, adapter);
    }

    @BeforeEach
    void setUp() throws Exception {
        previous = GrugCore.getAdapter();
        set(adapter());
        GrugModRecipes.clear();
        drain();
    }

    @AfterEach
    void tearDown() throws Exception {
        set(previous);
        GrugModRecipes.clear();
        GrugEntities.entityData.clear();
    }

    private static List<String> drain() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            List<String> reports = new ArrayList<>(GrugErrors.runtimeErrorQueue);
            GrugErrors.runtimeErrorQueue.clear();
            return reports;
        }
    }

    private static long stack(String item) {
        return GrugEntities.addEntity(GrugEntityType.ItemStack, item);
    }

    @Test
    void aModCategoryFollowsTheVersionsOwnAndKeepsItsRecipes() {
        assertEquals(1.0, HostFunctions.add_recipe_category("anvil", "press"));
        assertEquals(1.0, HostFunctions.add_recipe_category("anvil", "press"));
        assertEquals(2.0, HostFunctions.recipe_category_count());
        assertEquals("anvil", HostFunctions.recipe_category_kind(1));
        assertEquals("press", HostFunctions.recipe_category_name(1));
        assertEquals("vanilla", HostFunctions.recipe_category_name(0));
        assertEquals(0.0, HostFunctions.recipe_count(0));

        assertEquals(0.0, HostFunctions.add_category_recipe(1));
        assertEquals(1.0, HostFunctions.add_category_recipe(1));
        assertEquals(2.0, HostFunctions.recipe_count(1));
        assertEquals(3.0, HostFunctions.recipe_slot_count(1, 0));
        assertEquals(0.0, HostFunctions.recipe_slot_item_count(1, 0, 0));
        HostFunctions.set_category_recipe_slot(1, 1, 0, stack("in"));
        HostFunctions.set_category_recipe_slot(1, 1, 2, stack("out"));
        HostFunctions.set_category_recipe_text(1, 1, "words");

        assertEquals(1.0, HostFunctions.recipe_slot_item_count(1, 1, 0));
        assertEquals(5.0, HostFunctions.recipe_slot_amount(1, 1, 0));
        assertEquals("words", HostFunctions.recipe_text(1, 1));
        assertEquals("", HostFunctions.recipe_text(1, 0));
        assertEquals(0.0, HostFunctions.recipe_value(1, 1, "experience"));
        assertTrue(HostFunctions.recipe_slot_item(1, 1, 0, 0) != 0);
        long in = GrugEntities.addEntity(GrugEntityType.Item, "in");
        long out = GrugEntities.addEntity(GrugEntityType.Item, "out");
        assertEquals(1.0, HostFunctions.recipe_count_for(1, in, true));
        assertEquals(0.0, HostFunctions.recipe_count_for(1, in, false));
        assertEquals(1.0, HostFunctions.recipe_index_for(1, out, 0, false));
        long block = GrugEntities.addEntity(GrugEntityType.Item, "block:in");
        assertEquals(1.0, HostFunctions.recipe_count_for(1, block, true));
        assertTrue(drain().isEmpty());
    }

    @Test
    void theVersionsOwnCategoryIsTheAdapters() {
        assertEquals("crafting", GrugModRecipes.kind(0));
        assertEquals(0, GrugModRecipes.countFor(0, "in", true));
        assertEquals(4, GrugModRecipes.indexFor(0, "in", 0, true));
        assertEquals(4, GrugModRecipes.slotCount(0, 0));
        assertEquals(4, GrugModRecipes.slotItemCount(0, 0, 0));
        assertEquals(4, GrugModRecipes.slotAmount(0, 0, 0));
        assertEquals(null, GrugModRecipes.slotItem(0, 0, 0, 0));
        assertEquals(2.0, GrugModRecipes.value(0, 0, "experience"));
        assertEquals("", GrugModRecipes.text(0, 0));
    }

    @Test
    void refusalsReport() {
        HostFunctions.add_recipe_category("smelting", "no");
        HostFunctions.add_category_recipe(0);
        HostFunctions.add_category_recipe(9);
        HostFunctions.set_category_recipe_text(0, 0, "no");
        HostFunctions.add_recipe_category("information", "about");
        HostFunctions.set_category_recipe_text(1, 0, "no");
        HostFunctions.set_category_recipe_slot(1, 0, 0, stack("x"));
        HostFunctions.add_category_recipe(1);
        HostFunctions.set_category_recipe_slot(1, 0, 1, stack("x"));
        HostFunctions.recipe_text(1, 4);

        assertEquals(8, drain().size());
    }
}
