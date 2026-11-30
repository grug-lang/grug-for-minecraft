package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

public abstract class InventoryMenuScreen extends Screen {
    private static ItemRenderer itemRenderer = new ItemRenderer();
    protected int backgroundWidth = 176;
    protected int backgroundHeight = 166;
    protected List menuSlots = new ArrayList();

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        int var4 = (this.width - this.backgroundWidth) / 2;
        int var5 = (this.height - this.backgroundHeight) / 2;
        this.renderMenuBackground(tickDelta);
        GL11.glPushMatrix();
        GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
        Lighting.turnOn();
        GL11.glPopMatrix();
        GL11.glPushMatrix();
        GL11.glTranslatef(var4, var5, 0.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(32826);

        for (int var6 = 0; var6 < this.menuSlots.size(); var6++) {
            InventoryMenuSlot var7 = (InventoryMenuSlot) this.menuSlots.get(var6);
            this.renderSlot(var7);
            if (var7.mouseClicked(mouseX, mouseY)) {
                GL11.glDisable(2896);
                GL11.glDisable(2929);
                int var8 = var7.x;
                int var9 = var7.y;
                this.fillGradient(var8, var9, var8 + 16, var9 + 16, -2130706433, -2130706433);
                GL11.glEnable(2896);
                GL11.glEnable(2929);
            }
        }

        PlayerInventory var10 = this.minecraft.player.inventory;
        if (var10.cursorItem != null) {
            GL11.glTranslatef(0.0F, 0.0F, 32.0F);
            itemRenderer.renderGuiItem(
                    this.textRenderer,
                    this.minecraft.textureManager,
                    var10.cursorItem,
                    mouseX - var4 - 8,
                    mouseY - var5 - 8);
            itemRenderer.renderGuiItemDecoration(
                    this.textRenderer,
                    this.minecraft.textureManager,
                    var10.cursorItem,
                    mouseX - var4 - 8,
                    mouseY - var5 - 8);
        }

        GL11.glDisable(32826);
        Lighting.turnOff();
        GL11.glDisable(2896);
        GL11.glDisable(2929);
        this.renderLabels();
        GL11.glEnable(2896);
        GL11.glEnable(2929);
        GL11.glPopMatrix();
    }

    protected void renderLabels() {}

    protected abstract void renderMenuBackground(float tickDelta);

    private void renderSlot(InventoryMenuSlot slot) {
        Inventory var2 = slot.inventory;
        int var3 = slot.id;
        int var4 = slot.x;
        int var5 = slot.y;
        ItemStack var6 = var2.getItem(var3);
        if (var6 == null) {
            int var7 = slot.getTexture();
            if (var7 >= 0) {
                GL11.glDisable(2896);
                this.minecraft.textureManager.bind(
                        this.minecraft.textureManager.load("/gui/items.png"));
                this.drawTexture(var4, var5, var7 % 16 * 16, var7 / 16 * 16, 16, 16);
                GL11.glEnable(2896);
                return;
            }
        }

        itemRenderer.renderGuiItem(
                this.textRenderer, this.minecraft.textureManager, var6, var4, var5);
        itemRenderer.renderGuiItemDecoration(
                this.textRenderer, this.minecraft.textureManager, var6, var4, var5);
    }

    private InventorySlot getSlot(int x, int y) {
        for (int var3 = 0; var3 < this.menuSlots.size(); var3++) {
            InventoryMenuSlot var4 = (InventoryMenuSlot) this.menuSlots.get(var3);
            if (var4.mouseClicked(x, y)) {
                return var4;
            }
        }

        return null;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 || button == 1) {
            InventorySlot var4 = this.getSlot(mouseX, mouseY);
            PlayerInventory var5 = this.minecraft.player.inventory;
            if (var4 != null) {
                ItemStack var6 = var4.getItem();
                if (var6 != null || var5.cursorItem != null) {
                    if (var6 != null && var5.cursorItem == null) {
                        int var13 = button == 0 ? var6.size : (var6.size + 1) / 2;
                        var5.cursorItem = var4.inventory.removeItem(var4.id, var13);
                        if (var6.size == 0) {
                            var4.setItem(null);
                        }

                        var4.onItemRemoved();
                    } else if (var6 == null
                            && var5.cursorItem != null
                            && var4.isItemAllowed(var5.cursorItem)) {
                        int var12 = button == 0 ? var5.cursorItem.size : 1;
                        if (var12 > var4.inventory.getMaxStackSize()) {
                            var12 = var4.inventory.getMaxStackSize();
                        }

                        var4.setItem(var5.cursorItem.split(var12));
                        if (var5.cursorItem.size == 0) {
                            var5.cursorItem = null;
                        }
                    } else if (var6 != null && var5.cursorItem != null) {
                        if (var4.isItemAllowed(var5.cursorItem)) {
                            if (var6.id != var5.cursorItem.id) {
                                if (var5.cursorItem.size <= var4.inventory.getMaxStackSize()) {
                                    var4.setItem(var5.cursorItem);
                                    var5.cursorItem = var6;
                                }
                            } else if (var6.id == var5.cursorItem.id) {
                                if (button == 0) {
                                    int var7 = var5.cursorItem.size;
                                    if (var7 > var4.inventory.getMaxStackSize() - var6.size) {
                                        var7 = var4.inventory.getMaxStackSize() - var6.size;
                                    }

                                    if (var7 > var5.cursorItem.getMaxSize() - var6.size) {
                                        var7 = var5.cursorItem.getMaxSize() - var6.size;
                                    }

                                    var5.cursorItem.split(var7);
                                    if (var5.cursorItem.size == 0) {
                                        var5.cursorItem = null;
                                    }

                                    var6.size += var7;
                                } else if (button == 1) {
                                    int var10 = 1;
                                    if (var10 > var4.inventory.getMaxStackSize() - var6.size) {
                                        var10 = var4.inventory.getMaxStackSize() - var6.size;
                                    }

                                    if (var10 > var5.cursorItem.getMaxSize() - var6.size) {
                                        var10 = var5.cursorItem.getMaxSize() - var6.size;
                                    }

                                    var5.cursorItem.split(var10);
                                    if (var5.cursorItem.size == 0) {
                                        var5.cursorItem = null;
                                    }

                                    var6.size += var10;
                                }
                            }
                        } else if (var6.id == var5.cursorItem.id
                                && var5.cursorItem.getMaxSize() > 1) {
                            int var11 = var6.size;
                            if (var11 > 0
                                    && var11 + var5.cursorItem.size
                                            <= var5.cursorItem.getMaxSize()) {
                                var5.cursorItem.size += var11;
                                var6.split(var11);
                                if (var6.size == 0) {
                                    var4.setItem(null);
                                }

                                var4.onItemRemoved();
                            }
                        }
                    }
                }

                var4.markDirty();
            } else if (var5.cursorItem != null) {
                int var9 = (this.width - this.backgroundWidth) / 2;
                int var14 = (this.height - this.backgroundHeight) / 2;
                if (mouseX < var9
                        || mouseY < var14
                        || mouseX >= var9 + this.backgroundWidth
                        || mouseY >= var14 + this.backgroundWidth) {
                    ClientPlayerEntity var8 = this.minecraft.player;
                    if (button == 0) {
                        var8.dropItem(var5.cursorItem);
                        var5.cursorItem = null;
                    }

                    if (button == 1) {
                        var8.dropItem(var5.cursorItem.split(1));
                        if (var5.cursorItem.size == 0) {
                            var5.cursorItem = null;
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int button) {
        if (button == 0) {}
    }

    @Override
    protected void keyPressed(char chr, int key) {
        if (key == 1 || key == this.minecraft.options.inventoryKey.keyCode) {
            this.minecraft.openScreen(null);
        }
    }

    @Override
    public void removed() {
        PlayerInventory var1 = this.minecraft.player.inventory;
        if (var1.cursorItem != null) {
            this.minecraft.player.dropItem(var1.cursorItem);
            var1.cursorItem = null;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
