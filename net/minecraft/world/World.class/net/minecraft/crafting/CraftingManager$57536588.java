package net.minecraft.crafting;

import java.util.Comparator;

class CraftingManager$57536588 implements Comparator {
    CraftingManager$57536588(CraftingManager craftingManager) {
        this.f_17833278 = craftingManager;
    }

    public int compare(Recipe recipe, Recipe recipe2) {
        if (recipe2.size() < recipe.size()) {
            return -1;
        } else {
            return recipe2.size() > recipe.size() ? 1 : 0;
        }
    }
}
