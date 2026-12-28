package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugRecipeResolution;
import net.grug.minecraft.grug.GrugRecipeTree;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.GameRegistry;

import java.io.File;

/**
 * Registers the mods' {@code data/<namespace>/recipes} files, as the 1.2.5 loader's parser does.
 */
public final class GrugRecipes1122 {
    private GrugRecipes1122() {}

    public static void registerAll(File grugModsDir) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        int index = 0;

        for (GrugRecipeTree.Recipe recipe : GrugRecipeTree.recipes(grugModsDir)) {
            if (recipe.kind() == GrugRecipeTree.Kind.OTHER) {
                reportUnregisterable(recipe);
                continue;
            }

            GrugRecipeResolution.Resolved resolved =
                    GrugRecipeResolution.resolve(recipe, adapter, grugModsDir);
            if (!resolved.complete()) continue;

            ItemStack output =
                    (ItemStack)
                            adapter.createItemStack(resolved.resultItem(), 0, recipe.resultCount());
            ResourceLocation name = new ResourceLocation("grug", "recipe_" + index++);
            ResourceLocation group = new ResourceLocation("grug", "recipes");
            if (recipe.kind() == GrugRecipeTree.Kind.SHAPED) {
                GameRegistry.addShapedRecipe(name, group, output, resolved.inputs());
            } else {
                Object[] inputs = resolved.inputs();
                Ingredient[] ingredients = new Ingredient[inputs.length];
                for (int i = 0; i < inputs.length; i++) {
                    ingredients[i] = Ingredient.fromItem((Item) inputs[i]);
                }
                GameRegistry.addShapelessRecipe(name, group, output, ingredients);
            }
        }
    }

    private static void reportUnregisterable(GrugRecipeTree.Recipe recipe) {
        String type = recipe.type();
        if (!GrugRecipeTree.isWellFormedType(type)) {
            GrugModTreeDefect.report(
                    "Recipe '" + recipe.path() + "' has the malformed type '" + type + "'.");
            return;
        }
        GrugModTreeDefect.report(
                "Recipe '"
                        + recipe.path()
                        + "' is a '"
                        + type
                        + "' recipe, which grug does not know how to register.");
    }
}
