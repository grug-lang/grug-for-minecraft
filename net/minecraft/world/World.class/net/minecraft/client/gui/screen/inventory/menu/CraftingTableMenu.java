package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.crafting.CraftingManager;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.ResultInventory;
import net.minecraft.item.ItemStack;

public class CraftingTableMenu extends InventoryMenu {
    public CraftingInventory inventory = new CraftingInventory(this, 3, 3);
    public Inventory resultInventory = new ResultInventory();

    @Override
    public void onContentsChanged(Inventory inventory) {
        int[] var2 = new int[9];

        for (int var3 = 0; var3 < 3; var3++) {
            for (int var4 = 0; var4 < 3; var4++) {
                int var5 = var3 + var4 * 3;
                ItemStack var6 = this.inventory.getItem(var5);
                if (var6 == null) {
                    var2[var5] = -1;
                } else {
                    var2[var5] = var6.id;
                }
            }
        }

        this.resultInventory.setItem(0, CraftingManager.getInstance().getResult(var2));
    }

    @Override
    public void close(PlayerEntity player) {
        super.close(player);

        for (int var2 = 0; var2 < 9; var2++) {
            ItemStack var3 = this.inventory.getItem(var2);
            if (var3 != null) {
                player.dropItem(var3);
            }
        }
    }
}
