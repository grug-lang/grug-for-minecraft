package net.minecraft.client.gui.screen;

import net.minecraft.client.gui.widget.ButtonWidget;

public class DisconnectedScreen extends Screen {
    private String title;
    private String reason;

    public DisconnectedScreen(String title, String reason) {
        this.title = title;
        this.reason = reason;
    }

    @Override
    public void tick() {}

    @Override
    protected void keyPressed(char chr, int key) {}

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
        if (button.id == 0) {
            this.minecraft.openScreen(new TitleScreen());
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(
                this.textRenderer, this.title, this.width / 2, this.height / 2 - 50, 16777215);
        this.drawCenteredString(
                this.textRenderer, this.reason, this.width / 2, this.height / 2 - 10, 16777215);
        super.render(mouseX, mouseY, tickDelta);
    }
}
