package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.entity.mob.player.PlayerInventory;

import org.lwjgl.opengl.GL11;

public class FurnaceScreen extends InventoryMenuScreen {
    private FurnaceBlockEntity furnace;

    public FurnaceScreen(PlayerInventory playerInventory, FurnaceBlockEntity furnace) {
        this.furnace = furnace;
        this.menuSlots.add(new InventoryMenuSlot(this, furnace, 0, 56, 17));
        this.menuSlots.add(new InventoryMenuSlot(this, furnace, 1, 56, 53));
        this.menuSlots.add(new InventoryMenuSlot(this, furnace, 2, 116, 35));

        for (int var3 = 0; var3 < 3; var3++) {
            for (int var4 = 0; var4 < 9; var4++) {
                this.menuSlots.add(
                        new InventoryMenuSlot(
                                this,
                                playerInventory,
                                var4 + (var3 + 1) * 9,
                                8 + var4 * 18,
                                84 + var3 * 18));
            }
        }

        for (int var5 = 0; var5 < 9; var5++) {
            this.menuSlots.add(
                    new InventoryMenuSlot(this, playerInventory, var5, 8 + var5 * 18, 142));
        }
    }

    @Override
    protected void renderLabels() {
        this.textRenderer.draw("Furnace", 60, 6, 4210752);
        this.textRenderer.draw("Inventory", 8, this.backgroundHeight - 96 + 2, 4210752);
    }

    @Override
    protected void renderMenuBackground(float tickDelta) {
        int var2 = this.minecraft.textureManager.load("/gui/furnace.png");
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.minecraft.textureManager.bind(var2);
        int var3 = (this.width - this.backgroundWidth) / 2;
        int var4 = (this.height - this.backgroundHeight) / 2;
        this.drawTexture(var3, var4, 0, 0, this.backgroundWidth, this.backgroundHeight);
        if (this.furnace.hasFuel()) {
            int var5 = this.furnace.getLitProgress(12);
            this.drawTexture(var3 + 56, var4 + 36 + 12 - var5, 176, 12 - var5, 14, var5 + 2);
        }

        int var6 = this.furnace.getCookProgress(24);
        this.drawTexture(var3 + 79, var4 + 34, 176, 14, var6 + 1, 16);
    }
}
