package net.minecraft.client.gui.screen;

import org.lwjgl.input.Keyboard;

public class ChatScreen extends Screen {
    private String lastChatMessage = "";
    private int ticks = 0;

    @Override
    public void init() {
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void removed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void tick() {
        this.ticks++;
    }

    @Override
    protected void keyPressed(char chr, int key) {
        if (key == 1) {
            this.minecraft.openScreen(null);
        } else if (key == 28) {
            String var3 = this.lastChatMessage.trim();
            if (var3.length() > 0) {
                this.minecraft.player.sendChat(this.lastChatMessage.trim());
            }

            this.minecraft.openScreen(null);
        } else {
            if (key == 14 && this.lastChatMessage.length() > 0) {
                this.lastChatMessage =
                        this.lastChatMessage.substring(0, this.lastChatMessage.length() - 1);
            }

            if (" !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_'abcdefghijklmnopqrstuvwxyz{|}~⌂ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿®¬½¼¡«»"
                                    .indexOf(chr)
                            >= 0
                    && this.lastChatMessage.length() < 100) {
                this.lastChatMessage = this.lastChatMessage + chr;
            }
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.fill(2, this.height - 14, this.width - 2, this.height - 2, Integer.MIN_VALUE);
        this.drawString(
                this.textRenderer,
                "> " + this.lastChatMessage + (this.ticks / 6 % 2 == 0 ? "_" : ""),
                4,
                this.height - 12,
                14737632);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && this.minecraft.gui.selectedName != null) {
            if (this.lastChatMessage.length() > 0 && !this.lastChatMessage.endsWith(" ")) {
                this.lastChatMessage = this.lastChatMessage + " ";
            }

            this.lastChatMessage = this.lastChatMessage + this.minecraft.gui.selectedName;
            byte var4 = 100;
            if (this.lastChatMessage.length() > var4) {
                this.lastChatMessage = this.lastChatMessage.substring(0, var4);
            }
        }
    }
}
