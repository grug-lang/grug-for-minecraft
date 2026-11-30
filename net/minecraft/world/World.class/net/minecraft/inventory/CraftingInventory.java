package net.minecraft.inventory;

import net.minecraft.client.gui.screen.inventory.menu.InventoryMenu;
import net.minecraft.item.ItemStack;

public class CraftingInventory implements Inventory {
    private ItemStack[] items;
    private int size;
    private InventoryMenu menu;

    public CraftingInventory(InventoryMenu menu, int width, int height) {
        this.size = width * height;
        this.items = new ItemStack[this.size];
        this.menu = menu;
    }

    public CraftingInventory(InventoryMenu menu, ItemStack[] items) {
        this.size = items.length;
        this.items = items;
        this.menu = menu;
    }

    @Override
    public int getSize() {
        return this.size;
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.items[slot];
    }

    @Override
    public String getInventoryName() {
        return "Crafting";
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (this.items[slot] != null) {
            if (this.items[slot].size <= amount) {
                ItemStack var4 = this.items[slot];
                this.items[slot] = null;
                this.menu.onContentsChanged(this);
                return var4;
            } else {
                ItemStack var3 = this.items[slot].split(amount);
                if (this.items[slot].size == 0) {
                    this.items[slot] = null;
                }

                this.menu.onContentsChanged(this);
                return var3;
            }
        } else {
            return null;
        }
    }

    @Override
    public void setItem(int slot, ItemStack item) {
        this.items[slot] = item;
        this.menu.onContentsChanged(this);
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    @Override
    public void markDirty() {}
}
