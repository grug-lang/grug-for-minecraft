package net.minecraft.client.gui.screen;

import net.minecraft.client.gui.widget.ButtonWidget;

public class WorldSaveConflictScreen extends Screen {
    private int age = 0;

    @Override
    public void tick() {
        this.age++;
    }

    @Override
    public void init() {
        this.buttons.clear();
        this.buttons.add(
                new ButtonWidget(
                        0,
                        this.width / 2 - 100,
                        this.height / 4 + 120 + 12,
                        "Back to title screen"));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.active) {
            if (button.id == 0) {
                this.minecraft.openScreen(new TitleScreen());
            }
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(
                this.textRenderer,
                "Level save conflict",
                this.width / 2,
                this.height / 4 - 60 + 20,
                16777215);
        this.drawString(
                this.textRenderer,
                "Minecraft detected a conflict in the level save data.",
                this.width / 2 - 140,
                this.height / 4 - 60 + 60 + 0,
                10526880);
        this.drawString(
                this.textRenderer,
                "This could be caused by two copies of the game",
                this.width / 2 - 140,
                this.height / 4 - 60 + 60 + 18,
                10526880);
        this.drawString(
                this.textRenderer,
                "accessing the same level.",
                this.width / 2 - 140,
                this.height / 4 - 60 + 60 + 27,
                10526880);
        this.drawString(
                this.textRenderer,
                "To prevent level corruption, the current game has quit.",
                this.width / 2 - 140,
                this.height / 4 - 60 + 60 + 45,
                10526880);
        super.render(mouseX, mouseY, tickDelta);
    }
}
