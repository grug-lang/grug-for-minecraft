package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.inventory.Inventory;

import java.util.ArrayList;
import java.util.List;

public class InventoryMenu {
    protected List f_28417695 = new ArrayList();

    public void close(PlayerEntity player) {
        PlayerInventory var2 = player.inventory;
        if (var2.cursorItem != null) {
            player.dropItem(var2.cursorItem);
        }
    }

    public void onContentsChanged(Inventory inventory) {}
}
