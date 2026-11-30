package net.minecraft.client.gui.screen.inventory.menu;

import net.minecraft.block.Block;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

public class SignEditScreen extends Screen {
    protected String title = "Edit sign message:";
    private SignBlockEntity sign;
    private int ticks;
    private int row = 0;

    public SignEditScreen(SignBlockEntity sign) {
        this.sign = sign;
    }

    @Override
    public void init() {
        this.buttons.clear();
        Keyboard.enableRepeatEvents(true);
        this.buttons.add(new ButtonWidget(0, this.width / 2 - 100, this.height / 4 + 120, "Done"));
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
    protected void buttonClicked(ButtonWidget button) {
        if (button.active) {
            if (button.id == 0) {
                this.sign.markDirty();
                this.minecraft.openScreen(null);
            }
        }
    }

    @Override
    protected void keyPressed(char chr, int key) {
        if (key == 200) {
            this.row = this.row - 1 & 3;
        }

        if (key == 208 || key == 28) {
            this.row = this.row + 1 & 3;
        }

        if (key == 14 && this.sign.lines[this.row].length() > 0) {
            this.sign.lines[this.row] =
                    this.sign.lines[this.row].substring(0, this.sign.lines[this.row].length() - 1);
        }

        if (" !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_'abcdefghijklmnopqrstuvwxyz{|}~⌂ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿®¬½¼¡«»"
                                .indexOf(chr)
                        >= 0
                && this.sign.lines[this.row].length() < 15) {
            this.sign.lines[this.row] = this.sign.lines[this.row] + chr;
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(this.textRenderer, this.title, this.width / 2, 40, 16777215);
        GL11.glPushMatrix();
        GL11.glTranslatef(this.width / 2, this.height / 2, 50.0F);
        float var4 = 93.75F;
        GL11.glScalef(-var4, -var4, -var4);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        Block var5 = this.sign.getBlock();
        if (var5 == Block.STANDING_SIGN) {
            float var6 = this.sign.getBlockMetadata() * 360 / 16.0F;
            GL11.glRotatef(var6, 0.0F, 1.0F, 0.0F);
        } else {
            int var8 = this.sign.getBlockMetadata();
            float var7 = 0.0F;
            if (var8 == 2) {
                var7 = 180.0F;
            }

            if (var8 == 4) {
                var7 = 90.0F;
            }

            if (var8 == 5) {
                var7 = -90.0F;
            }

            GL11.glRotatef(var7, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, 0.3125F, 0.0F);
        }

        if (this.ticks / 6 % 2 == 0) {
            this.sign.currentRow = this.row;
        }

        BlockEntityRenderDispatcher.INSTANCE.render(this.sign, -0.5, -0.75, -0.5, 0.0F);
        this.sign.currentRow = -1;
        GL11.glPopMatrix();
        super.render(mouseX, mouseY, tickDelta);
    }
}
