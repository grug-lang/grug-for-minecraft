package net.minecraft.client.gui.widget;

import net.minecraft.client.Minecraft;

import org.lwjgl.opengl.GL11;

public class OptionSliderWidget extends ButtonWidget {
    public float value = 1.0F;
    public boolean dragging = false;
    private int option = 0;

    public OptionSliderWidget(int id, int x, int y, int option, String message, float value) {
        super(id, x, y, 150, 20, message);
        this.option = option;
        this.value = value;
    }

    @Override
    protected int getYImage(boolean hovered) {
        return 0;
    }

    @Override
    protected void renderBackground(Minecraft minecraft, int mouseX, int mouseY) {
        if (this.visible) {
            if (this.dragging) {
                this.value = (float) (mouseX - (this.x + 4)) / (this.width - 8);
                if (this.value < 0.0F) {
                    this.value = 0.0F;
                }

                if (this.value > 1.0F) {
                    this.value = 1.0F;
                }

                minecraft.options.set(this.option, this.value);
                this.message = minecraft.options.getAsString(this.option);
            }

            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.drawTexture(this.x + (int) (this.value * (this.width - 8)), this.y, 0, 66, 4, 20);
            this.drawTexture(
                    this.x + (int) (this.value * (this.width - 8)) + 4, this.y, 196, 66, 4, 20);
        }
    }

    @Override
    public boolean mouseClicked(Minecraft minecraft, int mouseX, int mouseY) {
        if (super.mouseClicked(minecraft, mouseX, mouseY)) {
            this.value = (float) (mouseX - (this.x + 4)) / (this.width - 8);
            if (this.value < 0.0F) {
                this.value = 0.0F;
            }

            if (this.value > 1.0F) {
                this.value = 1.0F;
            }

            minecraft.options.set(this.option, this.value);
            this.message = minecraft.options.getAsString(this.option);
            this.dragging = true;
            return true;
        } else {
            return false;
        }
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY) {
        this.dragging = false;
    }
}
