package net.grug.minecraft.grug;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The furnace recipes mods added with add_smelting_recipe (#2899). The host answers
 * item_smelt_result from these itself, because the Alpha and Beta furnaces look an input up by its
 * item alone, while a mod's recipe names the input's damage too. A loader gives each recipe to its
 * game's furnace as well, which is what smelts it.
 *
 * <p>The recipes last as long as the process, and both game threads reach them, so the maps are
 * concurrent.
 */
final class GrugSmelting {
    private static final Map<Object, Map<Integer, Object>> RECIPES = new ConcurrentHashMap<>();

    @GrugGenerated("utility class: never instantiated")
    private GrugSmelting() {}

    /** Adds the recipe, replacing one for the same input and damage. */
    static void add(Object input, int damage, Object output) {
        RECIPES.computeIfAbsent(input, item -> new ConcurrentHashMap<>()).put(damage, output);
    }

    /** Whether a mod added a recipe for this item at any damage. */
    static boolean has(Object input) {
        return RECIPES.containsKey(input);
    }

    /** The added output for this input and damage, or null. */
    static Object result(Object input, int damage) {
        Map<Integer, Object> byDamage = RECIPES.get(input);
        return byDamage == null ? null : byDamage.get(damage);
    }
}
