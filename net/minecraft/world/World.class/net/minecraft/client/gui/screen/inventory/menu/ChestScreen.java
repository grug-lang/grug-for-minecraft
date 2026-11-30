package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.inventory.Inventory;

import org.lwjgl.opengl.GL11;

public class ChestScreen extends InventoryMenuScreen {
    private Inventory playerInventory;
    private Inventory inventory;
    private int rows = 0;

    public ChestScreen(Inventory playerInventory, Inventory inventory) {
        this.playerInventory = playerInventory;
        this.inventory = inventory;
        this.passEvents = false;
        short var3 = 222;
        int var4 = var3 - 108;
        this.rows = inventory.getSize() / 9;
        this.backgroundHeight = var4 + this.rows * 18;
        int var5 = (this.rows - 4) * 18;

        for (int var6 = 0; var6 < this.rows; var6++) {
            for (int var7 = 0; var7 < 9; var7++) {
                this.menuSlots.add(
                        new InventoryMenuSlot(
                                this, inventory, var7 + var6 * 9, 8 + var7 * 18, 18 + var6 * 18));
            }
        }

        for (int var8 = 0; var8 < 3; var8++) {
            for (int var10 = 0; var10 < 9; var10++) {
                this.menuSlots.add(
                        new InventoryMenuSlot(
                                this,
                                playerInventory,
                                var10 + (var8 + 1) * 9,
                                8 + var10 * 18,
                                103 + var8 * 18 + var5));
            }
        }

        for (int var9 = 0; var9 < 9; var9++) {
            this.menuSlots.add(
                    new InventoryMenuSlot(this, playerInventory, var9, 8 + var9 * 18, 161 + var5));
        }
    }

    @Override
    protected void renderLabels() {
        this.textRenderer.draw(this.inventory.getInventoryName(), 8, 6, 4210752);
        this.textRenderer.draw(
                this.playerInventory.getInventoryName(),
                8,
                this.backgroundHeight - 96 + 2,
                4210752);
    }

    @Override
    protected void renderMenuBackground(float tickDelta) {
        int var2 = this.minecraft.textureManager.load("/gui/container.png");
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.minecraft.textureManager.bind(var2);
        int var3 = (this.width - this.backgroundWidth) / 2;
        int var4 = (this.height - this.backgroundHeight) / 2;
        this.drawTexture(var3, var4, 0, 0, this.backgroundWidth, this.rows * 18 + 17);
        this.drawTexture(var3, var4 + this.rows * 18 + 17, 0, 126, this.backgroundWidth, 96);
    }
}
