package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.entity.mob.player.PlayerInventory;

import org.lwjgl.opengl.GL11;

public class CraftingTableScreen extends InventoryMenuScreen {
    public CraftingTableMenu menu = new CraftingTableMenu();

    public CraftingTableScreen(PlayerInventory playerInventory) {
        this.menuSlots.add(
                new CraftingResultSlot(
                        this, this.menu.inventory, this.menu.resultInventory, 0, 124, 35));

        for (int var2 = 0; var2 < 3; var2++) {
            for (int var3 = 0; var3 < 3; var3++) {
                this.menuSlots.add(
                        new InventoryMenuSlot(
                                this,
                                this.menu.inventory,
                                var3 + var2 * 3,
                                30 + var3 * 18,
                                17 + var2 * 18));
            }
        }

        for (int var4 = 0; var4 < 3; var4++) {
            for (int var6 = 0; var6 < 9; var6++) {
                this.menuSlots.add(
                        new InventoryMenuSlot(
                                this,
                                playerInventory,
                                var6 + (var4 + 1) * 9,
                                8 + var6 * 18,
                                84 + var4 * 18));
            }
        }

        for (int var5 = 0; var5 < 9; var5++) {
            this.menuSlots.add(
                    new InventoryMenuSlot(this, playerInventory, var5, 8 + var5 * 18, 142));
        }
    }

    @Override
    public void removed() {
        super.removed();
        this.menu.close(this.minecraft.player);
    }

    @Override
    protected void renderLabels() {
        this.textRenderer.draw("Crafting", 28, 6, 4210752);
        this.textRenderer.draw("Inventory", 8, this.backgroundHeight - 96 + 2, 4210752);
    }

    @Override
    protected void renderMenuBackground(float tickDelta) {
        int var2 = this.minecraft.textureManager.load("/gui/crafting.png");
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.minecraft.textureManager.bind(var2);
        int var3 = (this.width - this.backgroundWidth) / 2;
        int var4 = (this.height - this.backgroundHeight) / 2;
        this.drawTexture(var3, var4, 0, 0, this.backgroundWidth, this.backgroundHeight);
    }
}
