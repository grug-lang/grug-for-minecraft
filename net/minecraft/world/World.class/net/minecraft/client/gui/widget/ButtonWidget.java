package net.minecraft.client.gui.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.TextRenderer;

import org.lwjgl.opengl.GL11;

public class ButtonWidget extends GuiElement {
    protected int width = 200;
    protected int height = 20;
    public int x;
    public int y;
    public String message;
    public int id;
    public boolean active = true;
    public boolean visible = true;

    public ButtonWidget(int id, int x, int y, String message) {
        this(id, x, y, 200, 20, message);
    }

    protected ButtonWidget(int id, int x, int y, int width, int height, String message) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.message = message;
    }

    protected int getYImage(boolean hovered) {
        byte var2 = 1;
        if (!this.active) {
            var2 = 0;
        } else if (hovered) {
            var2 = 2;
        }

        return var2;
    }

    public void render(Minecraft minecraft, int mouseX, int mouseY) {
        if (this.visible) {
            TextRenderer var4 = minecraft.textRenderer;
            GL11.glBindTexture(3553, minecraft.textureManager.load("/gui/gui.png"));
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            boolean var5 =
                    mouseX >= this.x
                            && mouseY >= this.y
                            && mouseX < this.x + this.width
                            && mouseY < this.y + this.height;
            int var6 = this.getYImage(var5);
            this.drawTexture(this.x, this.y, 0, 46 + var6 * 20, this.width / 2, this.height);
            this.drawTexture(
                    this.x + this.width / 2,
                    this.y,
                    200 - this.width / 2,
                    46 + var6 * 20,
                    this.width / 2,
                    this.height);
            this.renderBackground(minecraft, mouseX, mouseY);
            if (!this.active) {
                this.drawCenteredString(
                        var4,
                        this.message,
                        this.x + this.width / 2,
                        this.y + (this.height - 8) / 2,
                        -6250336);
            } else if (var5) {
                this.drawCenteredString(
                        var4,
                        this.message,
                        this.x + this.width / 2,
                        this.y + (this.height - 8) / 2,
                        16777120);
            } else {
                this.drawCenteredString(
                        var4,
                        this.message,
                        this.x + this.width / 2,
                        this.y + (this.height - 8) / 2,
                        14737632);
            }
        }
    }

    protected void renderBackground(Minecraft minecraft, int mouseX, int mouseY) {}

    public void mouseReleased(int mouseX, int mouseY) {}

    public boolean mouseClicked(Minecraft minecraft, int mouseX, int mouseY) {
        return this.active
                && mouseX >= this.x
                && mouseY >= this.y
                && mouseX < this.x + this.width
                && mouseY < this.y + this.height;
    }
}
