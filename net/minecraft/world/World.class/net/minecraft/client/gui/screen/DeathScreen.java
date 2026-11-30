package net.minecraft.client.gui.screen;

import net.minecraft.client.gui.widget.ButtonWidget;

import org.lwjgl.opengl.GL11;

public class DeathScreen extends Screen {
    @Override
    public void init() {
        this.buttons.clear();
        this.buttons.add(
                new ButtonWidget(1, this.width / 2 - 100, this.height / 4 + 72, "Respawn"));
        this.buttons.add(
                new ButtonWidget(2, this.width / 2 - 100, this.height / 4 + 96, "Title menu"));
        if (this.minecraft.session == null) {
            ((ButtonWidget) this.buttons.get(1)).active = false;
        }
    }

    @Override
    protected void keyPressed(char chr, int key) {}

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.id == 0) {}

        if (button.id == 1) {
            this.minecraft.respawnPlayer();
            this.minecraft.openScreen(null);
        }

        if (button.id == 2) {
            this.minecraft.setWorld(null);
            this.minecraft.openScreen(new TitleScreen());
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.fillGradient(0, 0, this.width, this.height, 1615855616, -1602211792);
        GL11.glPushMatrix();
        GL11.glScalef(2.0F, 2.0F, 2.0F);
        this.drawCenteredString(this.textRenderer, "Game over!", this.width / 2 / 2, 30, 16777215);
        GL11.glPopMatrix();
        this.drawCenteredString(
                this.textRenderer,
                "Score: &e" + this.minecraft.player.getScore(),
                this.width / 2,
                100,
                16777215);
        super.render(mouseX, mouseY, tickDelta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
