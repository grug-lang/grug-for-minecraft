package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.crafting.CraftingManager;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.ResultInventory;
import net.minecraft.item.ItemStack;

public class PlayerMenu extends InventoryMenu {
    public CraftingInventory craftingInventory;
    public Inventory resultInventory = new ResultInventory();

    public PlayerMenu(ItemStack[] items) {
        this.craftingInventory = new CraftingInventory(this, items);
        this.onContentsChanged(this.craftingInventory);
    }

    @Override
    public void onContentsChanged(Inventory inventory) {
        int[] var2 = new int[9];

        for (int var3 = 0; var3 < 3; var3++) {
            for (int var4 = 0; var4 < 3; var4++) {
                int var5 = -1;
                if (var3 < 2 && var4 < 2) {
                    ItemStack var6 = this.craftingInventory.getItem(var3 + var4 * 2);
                    if (var6 != null) {
                        var5 = var6.id;
                    }
                }

                var2[var3 + var4 * 3] = var5;
            }
        }

        this.resultInventory.setItem(0, CraftingManager.getInstance().getResult(var2));
    }

    @Override
    public void close(PlayerEntity player) {
        super.close(player);

        for (int var2 = 0; var2 < 9; var2++) {
            ItemStack var3 = this.craftingInventory.getItem(var2);
            if (var3 != null) {
                player.dropItem(var3);
            }
        }
    }
}
