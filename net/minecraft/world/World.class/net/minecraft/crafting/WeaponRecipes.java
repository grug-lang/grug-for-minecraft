package net.minecraft.crafting;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public class WeaponRecipes {
    private String[][] patterns = new String[][] {{"X", "X", "#"}};
    private Object[][] recipes =
            new Object[][] {
                {Block.PLANKS, Block.COBBLESTONE, Item.IRON_INGOT, Item.DIAMOND, Item.GOLD_INGOT},
                {
                    Item.WOODEN_SWORD,
                    Item.STONE_SWORD,
                    Item.IRON_SWORD,
                    Item.DIAMOND_SWORD,
                    Item.GOLDEN_SWORD
                }
            };

    public void register(CraftingManager manager) {
        for (int var2 = 0; var2 < this.recipes[0].length; var2++) {
            Object var3 = this.recipes[0][var2];

            for (int var4 = 0; var4 < this.recipes.length - 1; var4++) {
                Item var5 = (Item) this.recipes[var4 + 1][var2];
                manager.registerShaped(
                        new ItemStack(var5), this.patterns[var4], '#', Item.STICK, 'X', var3);
            }
        }

        manager.registerShaped(
                new ItemStack(Item.BOW, 1), " #X", "# X", " #X", 'X', Item.STRING, '#', Item.STICK);
        manager.registerShaped(
                new ItemStack(Item.ARROW, 4),
                "X",
                "#",
                "Y",
                'Y',
                Item.FEATHER,
                'X',
                Item.FLINT,
                '#',
                Item.STICK);
    }
}
