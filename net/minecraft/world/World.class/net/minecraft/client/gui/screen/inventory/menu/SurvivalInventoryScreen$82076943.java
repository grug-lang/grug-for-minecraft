package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.inventory.Inventory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;

class SurvivalInventoryScreen$82076943 extends InventoryMenuSlot {
    SurvivalInventoryScreen$82076943(
            SurvivalInventoryScreen survivalInventoryScreen,
            InventoryMenuScreen inventoryMenuScreen,
            Inventory inventory,
            int i,
            int j,
            int k,
            int l) {
        super(inventoryMenuScreen, inventory, i, j, k);
        this.f_63644183 = survivalInventoryScreen;
        this.f_79668884 = l;
    }

    @Override
    public boolean isItemAllowed(ItemStack item) {
        return item.getItem() instanceof ArmorItem
                ? ((ArmorItem) item.getItem()).slot == this.f_79668884
                : false;
    }

    @Override
    public int getTexture() {
        return 15 + this.f_79668884 * 16;
    }
}
