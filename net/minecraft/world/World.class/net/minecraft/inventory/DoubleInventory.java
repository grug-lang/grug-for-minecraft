package net.minecraft.inventory;

import net.minecraft.item.ItemStack;

public class DoubleInventory implements Inventory {
    private String name;
    private Inventory inventory1;
    private Inventory inventory2;

    public DoubleInventory(String name, Inventory inventory1, Inventory inventory2) {
        this.name = name;
        this.inventory1 = inventory1;
        this.inventory2 = inventory2;
    }

    @Override
    public int getSize() {
        return this.inventory1.getSize() + this.inventory2.getSize();
    }

    @Override
    public String getInventoryName() {
        return this.name;
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= this.inventory1.getSize()
                ? this.inventory2.getItem(slot - this.inventory1.getSize())
                : this.inventory1.getItem(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return slot >= this.inventory1.getSize()
                ? this.inventory2.removeItem(slot - this.inventory1.getSize(), amount)
                : this.inventory1.removeItem(slot, amount);
    }

    @Override
    public void setItem(int slot, ItemStack item) {
        if (slot >= this.inventory1.getSize()) {
            this.inventory2.setItem(slot - this.inventory1.getSize(), item);
        } else {
            this.inventory1.setItem(slot, item);
        }
    }

    @Override
    public int getMaxStackSize() {
        return this.inventory1.getMaxStackSize();
    }

    @Override
    public void markDirty() {
        this.inventory1.markDirty();
        this.inventory2.markDirty();
    }
}
