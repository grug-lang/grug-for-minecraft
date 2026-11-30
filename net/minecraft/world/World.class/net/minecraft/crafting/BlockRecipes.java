package net.minecraft.crafting;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

public class BlockRecipes {
    public void register(CraftingManager manager) {
        manager.registerShaped(new ItemStack(Block.CHEST), "###", "# #", "###", '#', Block.PLANKS);
        manager.registerShaped(
                new ItemStack(Block.FURNACE), "###", "# #", "###", '#', Block.COBBLESTONE);
        manager.registerShaped(new ItemStack(Block.CRAFTING_TABLE), "##", "##", '#', Block.PLANKS);
    }
}
