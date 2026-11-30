package net.minecraft.client.gui.screen;

import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.network.packet.PingHostPacket;

public class DownloadingTerrainScreen extends Screen {
    private ClientNetworkHandler networkHandler;
    private int ticks = 0;

    public DownloadingTerrainScreen(ClientNetworkHandler networkHandler) {
        this.networkHandler = networkHandler;
    }

    @Override
    protected void keyPressed(char chr, int key) {}

    @Override
    public void init() {
        this.buttons.clear();
    }

    @Override
    public void tick() {
        this.ticks++;
        if (this.ticks % 20 == 0) {
            this.networkHandler.sendPacket(new PingHostPacket());
        }

        if (this.networkHandler != null) {
            this.networkHandler.tick();
        }
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {}

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.drawBackgroundTexture(0);
        this.drawCenteredString(
                this.textRenderer,
                "Downloading terrain",
                this.width / 2,
                this.height / 2 - 50,
                16777215);
        super.render(mouseX, mouseY, tickDelta);
    }
}
