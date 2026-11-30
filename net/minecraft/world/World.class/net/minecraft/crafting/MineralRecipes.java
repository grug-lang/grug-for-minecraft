package net.minecraft.crafting;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public class MineralRecipes {
    private Object[][] recipes =
            new Object[][] {
                {Block.GOLD_BLOCK, Item.GOLD_INGOT},
                {Block.IRON_BLOCK, Item.IRON_INGOT},
                {Block.DIAMOND_BLOCK, Item.DIAMOND}
            };

    public void register(CraftingManager manager) {
        for (int var2 = 0; var2 < this.recipes.length; var2++) {
            Block var3 = (Block) this.recipes[var2][0];
            Item var4 = (Item) this.recipes[var2][1];
            manager.registerShaped(new ItemStack(var3), "###", "###", "###", '#', var4);
            manager.registerShaped(new ItemStack(var4, 9), "#", '#', var3);
        }
    }
}
