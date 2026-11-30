package net.minecraft.crafting;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public class ToolRecipes {
    private String[][] patterns =
            new String[][] {
                {"XXX", " # ", " # "}, {"X", "#", "#"}, {"XX", "X#", " #"}, {"XX", " #", " #"}
            };
    private Object[][] recipes =
            new Object[][] {
                {Block.PLANKS, Block.COBBLESTONE, Item.IRON_INGOT, Item.DIAMOND, Item.GOLD_INGOT},
                {
                    Item.WOODEN_PICKAXE,
                    Item.STONE_PICKAXE,
                    Item.IRON_PICKAXE,
                    Item.DIAMOND_PICKAXE,
                    Item.GOLDEN_PICKAXE
                },
                {
                    Item.WOODEN_SHOVEL,
                    Item.STONE_SHOVEL,
                    Item.IRON_SHOVEL,
                    Item.DIAMOND_SHOVEL,
                    Item.GOLDEN_SHOVEL
                },
                {Item.WOODEN_AXE, Item.STONE_AXE, Item.IRON_AXE, Item.DIAMOND_AXE, Item.GOLDEN_AXE},
                {Item.WOODEN_HOE, Item.STONE_HOE, Item.IRON_HOE, Item.DIAMOND_HOE, Item.GOLDEN_HOE}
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
    }
}
