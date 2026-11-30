package net.minecraft.client.gui.screen;

import net.minecraft.client.gui.screen.options.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.util.math.MathHelper;

public class GameMenuScreen extends Screen {
    private int saveStep = 0;
    private int ticks = 0;

    @Override
    public void init() {
        this.saveStep = 0;
        this.buttons.clear();
        this.buttons.add(
                new ButtonWidget(
                        1, this.width / 2 - 100, this.height / 4 + 48, "Save and quit to title"));
        if (this.minecraft.isMultiplayer()) {
            ((ButtonWidget) this.buttons.get(0)).message = "Disconnect";
        }

        this.buttons.add(
                new ButtonWidget(4, this.width / 2 - 100, this.height / 4 + 24, "Back to game"));
        this.buttons.add(
                new ButtonWidget(0, this.width / 2 - 100, this.height / 4 + 96, "Options..."));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.id == 0) {
            this.minecraft.openScreen(new OptionsScreen(this, this.minecraft.options));
        }

        if (button.id == 1) {
            if (this.minecraft.isMultiplayer()) {
                this.minecraft.world.disconnect();
            }

            this.minecraft.setWorld(null);
            this.minecraft.openScreen(new TitleScreen());
        }

        if (button.id == 4) {
            this.minecraft.openScreen(null);
            this.minecraft.lockMouse();
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.ticks++;
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        boolean var4 = !this.minecraft.world.saveWhilePaused(this.saveStep++);
        if (var4 || this.ticks < 20) {
            float var5 = (this.ticks % 10 + tickDelta) / 10.0F;
            var5 = MathHelper.sin(var5 * (float) Math.PI * 2.0F) * 0.2F + 0.8F;
            int var6 = (int) (255.0F * var5);
            this.drawString(
                    this.textRenderer,
                    "Saving level..",
                    8,
                    this.height - 16,
                    var6 << 16 | var6 << 8 | var6);
        }

        this.drawCenteredString(this.textRenderer, "Game menu", this.width / 2, 40, 16777215);
        super.render(mouseX, mouseY, tickDelta);
    }
}
