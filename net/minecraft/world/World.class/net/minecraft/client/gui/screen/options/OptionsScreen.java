package net.minecraft.client.gui.screen.options;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.OptionButtonWidget;
import net.minecraft.client.gui.widget.OptionSliderWidget;
import net.minecraft.client.options.GameOptions;

public class OptionsScreen extends Screen {
    private Screen parent;
    protected String title = "Options";
    private GameOptions options;

    public OptionsScreen(Screen parent, GameOptions options) {
        this.parent = parent;
        this.options = options;
    }

    @Override
    public void init() {
        for (int var1 = 0; var1 < this.options.count; var1++) {
            int var2 = this.options.getInt(var1);
            if (var2 == 0) {
                this.buttons.add(
                        new OptionButtonWidget(
                                var1,
                                this.width / 2 - 155 + var1 % 2 * 160,
                                this.height / 6 + 24 * (var1 >> 1),
                                this.options.getAsString(var1)));
            } else {
                this.buttons.add(
                        new OptionSliderWidget(
                                var1,
                                this.width / 2 - 155 + var1 % 2 * 160,
                                this.height / 6 + 24 * (var1 >> 1),
                                var1,
                                this.options.getAsString(var1),
                                this.options.getFloat(var1)));
            }
        }

        this.buttons.add(
                new ButtonWidget(
                        100, this.width / 2 - 100, this.height / 6 + 120 + 12, "Controls..."));
        this.buttons.add(
                new ButtonWidget(200, this.width / 2 - 100, this.height / 6 + 168, "Done"));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.active) {
            if (button.id < 100) {
                this.options.set(button.id, 1);
                button.message = this.options.getAsString(button.id);
            }

            if (button.id == 100) {
                this.minecraft.openScreen(new ControlsOptionsScreen(this, this.options));
            }

            if (button.id == 200) {
                this.minecraft.openScreen(this.parent);
            }
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(this.textRenderer, this.title, this.width / 2, 20, 16777215);
        super.render(mouseX, mouseY, tickDelta);
    }
}
