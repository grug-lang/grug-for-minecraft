package net.minecraft.crafting;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public class FoodRecipes {
    public void register(CraftingManager manager) {
        manager.registerShaped(
                new ItemStack(Item.MUSHROOM_STEW),
                "Y",
                "X",
                "#",
                'X',
                Block.BROWN_MUSHROOM,
                'Y',
                Block.RED_MUSHROOM,
                '#',
                Item.BOWL);
        manager.registerShaped(
                new ItemStack(Item.MUSHROOM_STEW),
                "Y",
                "X",
                "#",
                'X',
                Block.RED_MUSHROOM,
                'Y',
                Block.BROWN_MUSHROOM,
                '#',
                Item.BOWL);
    }
}
