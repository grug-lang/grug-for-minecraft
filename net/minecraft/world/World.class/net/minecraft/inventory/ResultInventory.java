package net.minecraft.inventory;

import net.minecraft.item.ItemStack;

public class ResultInventory implements Inventory {
    private ItemStack[] items = new ItemStack[1];

    @Override
    public int getSize() {
        return 1;
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.items[slot];
    }

    @Override
    public String getInventoryName() {
        return "Result";
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (this.items[slot] != null) {
            ItemStack var3 = this.items[slot];
            this.items[slot] = null;
            return var3;
        } else {
            return null;
        }
    }

    @Override
    public void setItem(int slot, ItemStack item) {
        this.items[slot] = item;
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    @Override
    public void markDirty() {}
}
