package net.minecraft.crafting;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public class ArmorRecipes {
    private String[][] patterns =
            new String[][] {
                {"XXX", "X X"}, {"X X", "XXX", "XXX"}, {"XXX", "X X", "X X"}, {"X X", "X X"}
            };
    private Object[][] recipes =
            new Object[][] {
                {Item.LEATHER, Block.FIRE, Item.IRON_INGOT, Item.DIAMOND, Item.GOLD_INGOT},
                {
                    Item.LEATHER_HELMET,
                    Item.CHAINMAIL_HELMET,
                    Item.IRON_HELMET,
                    Item.DIAMOND_HELMET,
                    Item.GOLDEN_HELMET
                },
                {
                    Item.LEATHER_CHESTPLATE,
                    Item.CHAINMAIL_CHESTPLATE,
                    Item.IRON_CHESTPLATE,
                    Item.DIAMOND_CHESTPLATE,
                    Item.GOLDEN_CHESTPLATE
                },
                {
                    Item.LEATHER_LEGGINGS,
                    Item.CHAINMAIL_LEGGINGS,
                    Item.IRON_LEGGINGS,
                    Item.DIAMOND_LEGGINGS,
                    Item.GOLDEN_LEGGINGS
                },
                {
                    Item.LEATHER_BOOTS,
                    Item.CHAINMAIL_BOOTS,
                    Item.IRON_BOOTS,
                    Item.DIAMOND_BOOTS,
                    Item.GOLDEN_BOOTS
                }
            };

    public void register(CraftingManager manager) {
        for (int var2 = 0; var2 < this.recipes[0].length; var2++) {
            Object var3 = this.recipes[0][var2];

            for (int var4 = 0; var4 < this.recipes.length - 1; var4++) {
                Item var5 = (Item) this.recipes[var4 + 1][var2];
                manager.registerShaped(new ItemStack(var5), this.patterns[var4], 'X', var3);
            }
        }
    }
}
