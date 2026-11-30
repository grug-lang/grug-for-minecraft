package net.minecraft.client.gui.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.handler.ClientNetworkHandler;

public class ConnectScreen extends Screen {
    private ClientNetworkHandler networkHandler;
    private boolean aborted = false;

    public ConnectScreen(Minecraft minecraft, String address, int port) {
        minecraft.setWorld(null);
        new ConnectScreen$04471202(this, minecraft, address, port).start();
    }

    @Override
    public void tick() {
        if (this.networkHandler != null) {
            this.networkHandler.tick();
        }
    }

    @Override
    protected void keyPressed(char chr, int key) {}

    @Override
    public void init() {
        this.buttons.clear();
        this.buttons.add(
                new ButtonWidget(0, this.width / 2 - 100, this.height / 4 + 120 + 12, "Cancel"));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.id == 0) {
            this.aborted = true;
            if (this.networkHandler != null) {
                this.networkHandler.disconnect();
            }

            this.minecraft.openScreen(new TitleScreen());
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        if (this.networkHandler == null) {
            this.drawCenteredString(
                    this.textRenderer,
                    "Connecting to the server...",
                    this.width / 2,
                    this.height / 2 - 50,
                    16777215);
            this.drawCenteredString(
                    this.textRenderer, "", this.width / 2, this.height / 2 - 10, 16777215);
        } else {
            this.drawCenteredString(
                    this.textRenderer,
                    "Logging in...",
                    this.width / 2,
                    this.height / 2 - 50,
                    16777215);
            this.drawCenteredString(
                    this.textRenderer,
                    this.networkHandler.message,
                    this.width / 2,
                    this.height / 2 - 10,
                    16777215);
        }

        super.render(mouseX, mouseY, tickDelta);
    }
}
