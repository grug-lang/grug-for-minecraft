package net.minecraft.client.gui.screen.options;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.OptionButtonWidget;
import net.minecraft.client.options.GameOptions;

public class ControlsOptionsScreen extends Screen {
    private Screen parent;
    protected String title = "Controls";
    private GameOptions options;
    private int selectedKeyBinding = -1;

    public ControlsOptionsScreen(Screen parent, GameOptions options) {
        this.parent = parent;
        this.options = options;
    }

    @Override
    public void init() {
        for (int var1 = 0; var1 < this.options.keyBindings.length; var1++) {
            this.buttons.add(
                    new OptionButtonWidget(
                            var1,
                            this.width / 2 - 155 + var1 % 2 * 160,
                            this.height / 6 + 24 * (var1 >> 1),
                            this.options.getBoundKeyName(var1)));
        }

        this.buttons.add(
                new ButtonWidget(200, this.width / 2 - 100, this.height / 6 + 168, "Done"));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        for (int var2 = 0; var2 < this.options.keyBindings.length; var2++) {
            ((ButtonWidget) this.buttons.get(var2)).message = this.options.getBoundKeyName(var2);
        }

        if (button.id == 200) {
            this.minecraft.openScreen(this.parent);
        } else {
            this.selectedKeyBinding = button.id;
            button.message = "> " + this.options.getBoundKeyName(button.id) + " <";
        }
    }

    @Override
    protected void keyPressed(char chr, int key) {
        if (this.selectedKeyBinding >= 0) {
            this.options.bindKey(this.selectedKeyBinding, key);
            ((ButtonWidget) this.buttons.get(this.selectedKeyBinding)).message =
                    this.options.getBoundKeyName(this.selectedKeyBinding);
            this.selectedKeyBinding = -1;
        } else {
            super.keyPressed(chr, key);
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(this.textRenderer, this.title, this.width / 2, 20, 16777215);
        super.render(mouseX, mouseY, tickDelta);
    }
}
