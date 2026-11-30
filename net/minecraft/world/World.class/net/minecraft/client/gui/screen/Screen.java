package net.minecraft.client.gui.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.vertex.Tesselator;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.util.ArrayList;
import java.util.List;

public class Screen extends GuiElement {
    protected Minecraft minecraft;
    public int width;
    public int height;
    protected List buttons = new ArrayList();
    public boolean passEvents = false;
    protected TextRenderer textRenderer;
    private ButtonWidget lastClickedButton = null;

    public void render(int mouseX, int mouseY, float tickDelta) {
        for (int var4 = 0; var4 < this.buttons.size(); var4++) {
            ButtonWidget var5 = (ButtonWidget) this.buttons.get(var4);
            var5.render(this.minecraft, mouseX, mouseY);
        }
    }

    protected void keyPressed(char chr, int key) {
        if (key == 1) {
            this.minecraft.openScreen(null);
            this.minecraft.lockMouse();
        }
    }

    public static String getClipboard() {
        try {
            Transferable var0 = Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
            if (var0 != null && var0.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                return (String) var0.getTransferData(DataFlavor.stringFlavor);
            }
        } catch (Exception var2) {
        }

        return null;
    }

    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0) {
            for (int var4 = 0; var4 < this.buttons.size(); var4++) {
                ButtonWidget var5 = (ButtonWidget) this.buttons.get(var4);
                if (var5.mouseClicked(this.minecraft, mouseX, mouseY)) {
                    this.lastClickedButton = var5;
                    this.minecraft.soundEngine.play("random.click", 1.0F, 1.0F);
                    this.buttonClicked(var5);
                }
            }
        }
    }

    protected void mouseReleased(int mouseX, int mouseY, int button) {
        if (this.lastClickedButton != null && button == 0) {
            this.lastClickedButton.mouseReleased(mouseX, mouseY);
            this.lastClickedButton = null;
        }
    }

    protected void buttonClicked(ButtonWidget button) {}

    public void init(Minecraft minecraft, int width, int height) {
        this.minecraft = minecraft;
        this.textRenderer = minecraft.textRenderer;
        this.width = width;
        this.height = height;
        this.init();
    }

    public void init() {}

    public void handleInputs() {
        while (Mouse.next()) {
            this.handleMouse();
        }

        while (Keyboard.next()) {
            this.handleKeyboard();
        }
    }

    public void handleMouse() {
        if (Mouse.getEventButtonState()) {
            int var1 = Mouse.getEventX() * this.width / this.minecraft.width;
            int var2 = this.height - Mouse.getEventY() * this.height / this.minecraft.height - 1;
            this.mouseClicked(var1, var2, Mouse.getEventButton());
        } else {
            int var3 = Mouse.getEventX() * this.width / this.minecraft.width;
            int var4 = this.height - Mouse.getEventY() * this.height / this.minecraft.height - 1;
            this.mouseReleased(var3, var4, Mouse.getEventButton());
        }
    }

    public void handleKeyboard() {
        if (Keyboard.getEventKeyState()) {
            if (Keyboard.getEventKey() == 87) {
                this.minecraft.toggleFullscreen();
                return;
            }

            this.keyPressed(Keyboard.getEventCharacter(), Keyboard.getEventKey());
        }
    }

    public void tick() {}

    public void removed() {}

    public void renderBackground() {
        this.renderBackground(0);
    }

    public void renderBackground(int offset) {
        if (this.minecraft.world != null) {
            this.fillGradient(0, 0, this.width, this.height, -1072689136, -804253680);
        } else {
            this.drawBackgroundTexture(offset);
        }
    }

    public void drawBackgroundTexture(int offset) {
        GL11.glDisable(2896);
        GL11.glDisable(2912);
        Tesselator var2 = Tesselator.INSTANCE;
        GL11.glBindTexture(3553, this.minecraft.textureManager.load("/dirt.png"));
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        float var3 = 32.0F;
        var2.begin();
        var2.color(4210752);
        var2.vertex(0.0, this.height, 0.0, 0.0, this.height / var3 + offset);
        var2.vertex(this.width, this.height, 0.0, this.width / var3, this.height / var3 + offset);
        var2.vertex(this.width, 0.0, 0.0, this.width / var3, 0 + offset);
        var2.vertex(0.0, 0.0, 0.0, 0.0, 0 + offset);
        var2.end();
    }

    public boolean isPauseScreen() {
        return true;
    }

    public void confirmResult(boolean result, int id) {}
}
