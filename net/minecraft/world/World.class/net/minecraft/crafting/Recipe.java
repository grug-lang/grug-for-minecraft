package net.minecraft.crafting;

import net.minecraft.item.ItemStack;

public class Recipe {
    private int width;
    private int height;
    private int[] ingredients;
    private ItemStack result;
    public final int resultItem;

    public Recipe(int width, int height, int[] ingredients, ItemStack result) {
        this.resultItem = result.id;
        this.width = width;
        this.height = height;
        this.ingredients = ingredients;
        this.result = result;
    }

    public boolean matches(int[] inventory) {
        for (int var2 = 0; var2 <= 3 - this.width; var2++) {
            for (int var3 = 0; var3 <= 3 - this.height; var3++) {
                if (this.matches(inventory, var2, var3, true)) {
                    return true;
                }

                if (this.matches(inventory, var2, var3, false)) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean matches(int[] inventory, int x, int y, boolean rotate) {
        for (int var5 = 0; var5 < 3; var5++) {
            for (int var6 = 0; var6 < 3; var6++) {
                int var7 = var5 - x;
                int var8 = var6 - y;
                int var9 = -1;
                if (var7 >= 0 && var8 >= 0 && var7 < this.width && var8 < this.height) {
                    if (rotate) {
                        var9 = this.ingredients[this.width - var7 - 1 + var8 * this.width];
                    } else {
                        var9 = this.ingredients[var7 + var8 * this.width];
                    }
                }

                if (inventory[var5 + var6 * 3] != var9) {
                    return false;
                }
            }
        }

        return true;
    }

    public ItemStack getResult(int[] inventory) {
        return new ItemStack(this.result.id, this.result.size);
    }

    public int size() {
        return this.width * this.height;
    }
}
