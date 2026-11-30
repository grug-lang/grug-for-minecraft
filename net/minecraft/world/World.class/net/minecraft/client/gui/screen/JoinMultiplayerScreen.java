package net.minecraft.client.gui.screen;

import net.minecraft.client.gui.widget.ButtonWidget;

public class JoinMultiplayerScreen extends Screen {
    private Screen parent;
    private int ticks = 0;
    private String address = "";

    public JoinMultiplayerScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    public void tick() {
        this.ticks++;
    }

    @Override
    public void init() {
        this.buttons.clear();
        this.buttons.add(
                new ButtonWidget(0, this.width / 2 - 100, this.height / 4 + 96 + 12, "Connect"));
        this.buttons.add(
                new ButtonWidget(1, this.width / 2 - 100, this.height / 4 + 120 + 12, "Cancel"));
        ((ButtonWidget) this.buttons.get(0)).active = false;
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.active) {
            if (button.id == 1) {
                this.minecraft.openScreen(this.parent);
            } else if (button.id == 0) {
                String[] var2 = this.address.split(":");
                this.minecraft.openScreen(
                        new ConnectScreen(
                                this.minecraft,
                                var2[0],
                                var2.length > 1 ? Integer.parseInt(var2[1]) : 25565));
            }
        }
    }

    @Override
    protected void keyPressed(char chr, int key) {
        if (chr == 22) {
            String var3 = Screen.getClipboard();
            if (var3 == null) {
                var3 = "";
            }

            int var4 = 32 - this.address.length();
            if (var4 > var3.length()) {
                var4 = var3.length();
            }

            if (var4 > 0) {
                this.address = this.address + var3.substring(0, var4);
            }
        }

        if (chr == '\r') {
            this.buttonClicked((ButtonWidget) this.buttons.get(0));
        }

        if (key == 14 && this.address.length() > 0) {
            this.address = this.address.substring(0, this.address.length() - 1);
        }

        if (" !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_'abcdefghijklmnopqrstuvwxyz{|}~⌂ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿®¬½¼¡«»"
                                .indexOf(chr)
                        >= 0
                && this.address.length() < 32) {
            this.address = this.address + chr;
        }

        ((ButtonWidget) this.buttons.get(0)).active = this.address.length() > 0;
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(
                this.textRenderer,
                "Play Multiplayer",
                this.width / 2,
                this.height / 4 - 60 + 20,
                16777215);
        this.drawString(
                this.textRenderer,
                "Minecraft Multiplayer is currently not finished, but there",
                this.width / 2 - 140,
                this.height / 4 - 60 + 60 + 0,
                10526880);
        this.drawString(
                this.textRenderer,
                "is some buggy early testing going on.",
                this.width / 2 - 140,
                this.height / 4 - 60 + 60 + 9,
                10526880);
        this.drawString(
                this.textRenderer,
                "Enter the IP of a server to connect to it:",
                this.width / 2 - 140,
                this.height / 4 - 60 + 60 + 36,
                10526880);
        int var4 = this.width / 2 - 100;
        int var5 = this.height / 4 - 10 + 50 + 18;
        short var6 = 200;
        byte var7 = 20;
        this.fill(var4 - 1, var5 - 1, var4 + var6 + 1, var5 + var7 + 1, -6250336);
        this.fill(var4, var5, var4 + var6, var5 + var7, -16777216);
        this.drawString(
                this.textRenderer,
                this.address + (this.ticks / 6 % 2 == 0 ? "_" : ""),
                var4 + 4,
                var5 + (var7 - 8) / 2,
                14737632);
        super.render(mouseX, mouseY, tickDelta);
    }
}
