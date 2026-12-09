package net.grug.minecraft.core;

import java.util.List;

/**
 * The recipe index's host methods, answered from a loader's {@link GrugRecipeBook} (#867).
 *
 * <p>Every loader that has a recipe manager builds a book once and extends this class, so the
 * bounds and the focus lookup are written once and measured by one unit test rather than five
 * times. The host has already checked every index against the count it read here, so these methods
 * trust the numbers the host passes. A loader's adapter extends this class and declares that it
 * implements {@link ModLoaderAdapter}, whose recipe methods these then answer.
 */
public abstract class GrugRecipeBookAdapter {

    /** The book this side draws, built once by the loader. */
    protected abstract GrugRecipeBook recipeBook();

    public int recipeCategoryCount() {
        return recipeBook().categories().size();
    }

    public String recipeCategoryKind(int category) {
        return recipeBook().categories().get(category).kind();
    }

    public String recipeCategoryName(int category) {
        return recipeBook().categories().get(category).name();
    }

    public int recipeCount(int category) {
        return recipeBook().categories().get(category).recipes().size();
    }

    public int recipeCountFor(int category, Object itemObj, boolean uses) {
        int count = 0;
        for (GrugRecipeBook.Entry candidate : recipeBook().categories().get(category).recipes()) {
            if (holds(candidate, itemObj, uses)) {
                count++;
            }
        }
        return count;
    }

    public int recipeIndexFor(int category, Object itemObj, int index, boolean uses) {
        List<GrugRecipeBook.Entry> recipes = recipeBook().categories().get(category).recipes();
        int count = 0;
        for (int position = 0; position < recipes.size(); position++) {
            if (holds(recipes.get(position), itemObj, uses)) {
                if (count == index) {
                    return position;
                }
                count++;
            }
        }
        return -1;
    }

    public int recipeSlotCount(int category, int recipe) {
        return recipeBook().categories().get(category).recipes().get(recipe).slots().size();
    }

    public int recipeSlotItemCount(int category, int recipe, int slot) {
        return recipeBook()
                .categories()
                .get(category)
                .recipes()
                .get(recipe)
                .slots()
                .get(slot)
                .items()
                .size();
    }

    public Object recipeSlotItem(int category, int recipe, int slot, int alternative) {
        return recipeBook()
                .categories()
                .get(category)
                .recipes()
                .get(recipe)
                .slots()
                .get(slot)
                .items()
                .get(alternative);
    }

    public int recipeSlotAmount(int category, int recipe, int slot) {
        return recipeBook()
                .categories()
                .get(category)
                .recipes()
                .get(recipe)
                .slots()
                .get(slot)
                .amount();
    }

    public double recipeValue(int category, int recipe, String name) {
        return recipeBook().categories().get(category).recipes().get(recipe).value(name);
    }

    /**
     * The reference recipe type a category stands for, which the click areas, the catalysts and the
     * transfer handlers name. It is derived from the category's kind and title rather than stored,
     * so a loader that adds a category adds nothing here.
     */
    public String recipeCategoryReference(int category) {
        GrugRecipeBook.Category named = recipeBook().categories().get(category);
        return GrugRecipeTypes.reference(named.kind(), named.name());
    }

    public int recipeCatalystCount(int category) {
        return recipeBook().categories().get(category).catalysts().size();
    }

    public Object recipeCatalystItem(int category, int catalyst) {
        return recipeBook().categories().get(category).catalysts().get(catalyst);
    }

    /**
     * One recipe, for the transfer's own reads of its input slots. The host has already checked the
     * category and recipe against the counts this adapter gave.
     */
    public GrugRecipeBook.Entry recipeEntry(int category, int recipe) {
        return recipeBook().categories().get(category).recipes().get(recipe);
    }

    private static boolean holds(GrugRecipeBook.Entry recipe, Object item, boolean uses) {
        return (uses ? recipe.inputs() : recipe.outputs()).contains(item);
    }
}
