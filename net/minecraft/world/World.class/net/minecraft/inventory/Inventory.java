package net.minecraft.inventory;

import net.minecraft.item.ItemStack;

public interface Inventory {
    int getSize();

    ItemStack getItem(int slot);

    ItemStack removeItem(int slot, int amount);

    void setItem(int slot, ItemStack item);

    String getInventoryName();

    int getMaxStackSize();

    void markDirty();
}
