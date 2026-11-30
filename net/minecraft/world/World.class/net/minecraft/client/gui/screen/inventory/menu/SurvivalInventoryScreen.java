package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

public class SurvivalInventoryScreen extends InventoryMenuScreen {
    private PlayerMenu menu;
    private float mouseX;
    private float mouseY;

    public SurvivalInventoryScreen(Inventory inventory, ItemStack[] craftingSlots) {
        this.passEvents = true;
        this.menu = new PlayerMenu(craftingSlots);
        this.menuSlots.add(
                new CraftingResultSlot(
                        this, this.menu.craftingInventory, this.menu.resultInventory, 0, 144, 36));

        for (int var3 = 0; var3 < 2; var3++) {
            for (int var4 = 0; var4 < 2; var4++) {
                this.menuSlots.add(
                        new InventoryMenuSlot(
                                this,
                                this.menu.craftingInventory,
                                var4 + var3 * 2,
                                88 + var4 * 18,
                                26 + var3 * 18));
            }
        }

        for (int var5 = 0; var5 < 4; var5++) {
            this.menuSlots.add(
                    new SurvivalInventoryScreen$82076943(
                            this,
                            this,
                            inventory,
                            inventory.getSize() - 1 - var5,
                            8,
                            8 + var5 * 18,
                            var5));
        }

        for (int var6 = 0; var6 < 3; var6++) {
            for (int var8 = 0; var8 < 9; var8++) {
                this.menuSlots.add(
                        new InventoryMenuSlot(
                                this,
                                inventory,
                                var8 + (var6 + 1) * 9,
                                8 + var8 * 18,
                                84 + var6 * 18));
            }
        }

        for (int var7 = 0; var7 < 9; var7++) {
            this.menuSlots.add(new InventoryMenuSlot(this, inventory, var7, 8 + var7 * 18, 142));
        }
    }

    @Override
    protected void renderLabels() {
        this.textRenderer.draw("Crafting", 86, 16, 4210752);
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        super.render(mouseX, mouseY, tickDelta);
        this.mouseX = mouseX;
        this.mouseY = mouseY;
    }

    @Override
    protected void renderMenuBackground(float tickDelta) {
        int var2 = this.minecraft.textureManager.load("/gui/inventory.png");
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.minecraft.textureManager.bind(var2);
        int var3 = (this.width - this.backgroundWidth) / 2;
        int var4 = (this.height - this.backgroundHeight) / 2;
        this.drawTexture(var3, var4, 0, 0, this.backgroundWidth, this.backgroundHeight);
        GL11.glEnable(32826);
        GL11.glEnable(2903);
        GL11.glPushMatrix();
        GL11.glTranslatef(var3 + 51, var4 + 75, 50.0F);
        float var5 = 30.0F;
        GL11.glScalef(-var5, var5, var5);
        GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
        float var6 = this.minecraft.player.bodyYaw;
        float var7 = this.minecraft.player.yaw;
        float var8 = this.minecraft.player.pitch;
        float var9 = var3 + 51 - this.mouseX;
        float var10 = var4 + 75 - 50 - this.mouseY;
        GL11.glRotatef(135.0F, 0.0F, 1.0F, 0.0F);
        Lighting.turnOn();
        GL11.glRotatef(-135.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-((float) Math.atan(var10 / 40.0F)) * 20.0F, 1.0F, 0.0F, 0.0F);
        this.minecraft.player.bodyYaw = (float) Math.atan(var9 / 40.0F) * 20.0F;
        this.minecraft.player.yaw = (float) Math.atan(var9 / 40.0F) * 40.0F;
        this.minecraft.player.pitch = -((float) Math.atan(var10 / 40.0F)) * 20.0F;
        GL11.glTranslatef(0.0F, this.minecraft.player.eyeHeight, 0.0F);
        EntityRenderDispatcher.INSTANCE.render(this.minecraft.player, 0.0, 0.0, 0.0, 0.0F, 1.0F);
        this.minecraft.player.bodyYaw = var6;
        this.minecraft.player.yaw = var7;
        this.minecraft.player.pitch = var8;
        GL11.glPopMatrix();
        Lighting.turnOff();
        GL11.glDisable(32826);
    }
}
