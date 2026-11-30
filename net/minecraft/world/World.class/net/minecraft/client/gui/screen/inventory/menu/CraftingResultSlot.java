package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

public class CraftingResultSlot extends InventoryMenuSlot {
    private final Inventory craftingInventory;

    public CraftingResultSlot(
            InventoryMenuScreen screen,
            Inventory craftingInventory,
            Inventory inventory,
            int id,
            int x,
            int y) {
        super(screen, inventory, id, x, y);
        this.craftingInventory = craftingInventory;
    }

    @Override
    public boolean isItemAllowed(ItemStack item) {
        return false;
    }

    @Override
    public void onItemRemoved() {
        for (int var1 = 0; var1 < this.craftingInventory.getSize(); var1++) {
            if (this.craftingInventory.getItem(var1) != null) {
                this.craftingInventory.removeItem(var1, 1);
            }
        }
    }
}
