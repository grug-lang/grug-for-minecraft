package net.grug.minecraft.stationapi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugRecipeStacks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.modificationstation.stationapi.api.registry.ItemRegistry;
import net.modificationstation.stationapi.api.tag.TagKey;
import net.modificationstation.stationapi.api.util.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * What a smelting map key names (#3048).
 *
 * <p>{@code SmeltingRecipeManager}'s map is keyed three ways: an integer id for this version's own
 * table, an {@link ItemStack} for a recipe a mod registered from a stack, and a {@link TagKey} for
 * one it registered from a tag, which a JSON smelting recipe adds. The index used to read every key
 * as a number, so either of the last two failed the whole book with a {@code ClassCastException}.
 *
 * <p>Both non-tag keys are read against an item table, which a unit test passes as a fake because
 * the game's {@code Item} class cannot finish its own static initialization without a game: its
 * table is filled there, not here. An {@link ItemStack} is built with its {@code (id, count,
 * damage)} constructor, which keeps the id without touching that table. A tag's entries arrive at
 * game bootstrap, so a tag this test invents holds none, the one answer the tag case can give here;
 * the game run reaches the expanded arm through the coverage mod's tag crafting recipes.
 */
class StationApiRecipeIndexTest {

    private static final Object LOG = "grug:log";
    private static final Object[] ITEMS = {null, LOG};

    @Test
    void anIntegerKeyNamesTheItemItsIdDoes() {
        List<GrugRecipeStacks.Stack> ingredients =
                StationApiRecipeIndex.ingredients(Integer.valueOf(1), ITEMS);

        assertEquals(1, ingredients.size(), "an integer key names its one item");
        assertSame(LOG, ingredients.get(0).item(), "the id names that item");
        assertEquals(1, ingredients.get(0).count(), "one item is the smelting input");
    }

    @Test
    void anIntegerKeyNamingNoItemNamesNoIngredient() {
        assertTrue(
                StationApiRecipeIndex.ingredients(Integer.valueOf(0), ITEMS).isEmpty(),
                "an id with no item in the table names no ingredient to draw");
        assertTrue(
                StationApiRecipeIndex.ingredients(Integer.valueOf(9), ITEMS).isEmpty(),
                "an id outside the table names no item either");
    }

    @Test
    void anItemStackKeyNamesItsOwnItem() {
        List<GrugRecipeStacks.Stack> ingredients =
                StationApiRecipeIndex.ingredients(new ItemStack(1, 2, 0), ITEMS);

        assertEquals(1, ingredients.size(), "a stack key names its one item");
        assertSame(LOG, ingredients.get(0).item(), "the stack's own item is the input");
        assertEquals(2, ingredients.get(0).count(), "the stack's count is what the slot shows");
    }

    @Test
    void anItemStackKeyNamingNoItemNamesNoIngredient() {
        assertTrue(
                StationApiRecipeIndex.ingredients(new ItemStack(0, 1, 0), ITEMS).isEmpty(),
                "a stack whose id names no item names no ingredient");
    }

    @Test
    void aTagKeyNamesEveryItemOfItsTag() {
        TagKey<Item> tag = TagKey.of(ItemRegistry.KEY, Identifier.of("grug:test_smelting_tag"));

        assertTrue(
                StationApiRecipeIndex.ingredients(tag, ITEMS).isEmpty(),
                "a tag whose entries bootstrap has not populated names none, not a crash");
    }

    @Test
    void anUnknownKeyNamesNoIngredient() {
        assertTrue(
                StationApiRecipeIndex.ingredients("not a smelting key", ITEMS).isEmpty(),
                "a key of a kind this version never keys names no ingredient");
    }
}
