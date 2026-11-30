package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.slot.InventorySlot;

public class InventoryMenuSlot extends InventorySlot {
    private final InventoryMenuScreen menuScreen;
    public final int x;
    public final int y;

    public InventoryMenuSlot(
            InventoryMenuScreen menuScreen, Inventory inventory, int id, int x, int y) {
        super(inventory, id);
        this.menuScreen = menuScreen;
        this.x = x;
        this.y = y;
    }

    public boolean mouseClicked(int mouseX, int mouseY) {
        int var3 = (this.menuScreen.width - this.menuScreen.backgroundWidth) / 2;
        int var4 = (this.menuScreen.height - this.menuScreen.backgroundHeight) / 2;
        mouseX -= var3;
        mouseY -= var4;
        return mouseX >= this.x - 1
                && mouseX < this.x + 16 + 1
                && mouseY >= this.y - 1
                && mouseY < this.y + 16 + 1;
    }
}
