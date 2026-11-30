package net.minecraft.client.gui.screen;

import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.OptionButtonWidget;

public class ConfirmScreen extends Screen {
    private Screen listener;
    private String title;
    private String description;
    private int id;

    public ConfirmScreen(Screen parent, String title, String description, int id) {
        this.listener = parent;
        this.title = title;
        this.description = description;
        this.id = id;
    }

    @Override
    public void init() {
        this.buttons.add(
                new OptionButtonWidget(0, this.width / 2 - 155 + 0, this.height / 6 + 96, "Yes"));
        this.buttons.add(
                new OptionButtonWidget(1, this.width / 2 - 155 + 160, this.height / 6 + 96, "No"));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        this.listener.confirmResult(button.id == 0, this.id);
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(this.textRenderer, this.title, this.width / 2, 70, 16777215);
        this.drawCenteredString(this.textRenderer, this.description, this.width / 2, 90, 16777215);
        super.render(mouseX, mouseY, tickDelta);
    }
}
