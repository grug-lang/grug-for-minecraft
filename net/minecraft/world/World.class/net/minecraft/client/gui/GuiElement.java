package net.minecraft.client.gui;

import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.vertex.Tesselator;

import org.lwjgl.opengl.GL11;

public class GuiElement {
    protected float drawOffset = 0.0F;

    protected void fill(int x1, int y1, int x2, int y2, int color) {
        float var6 = (color >> 24 & 0xFF) / 255.0F;
        float var7 = (color >> 16 & 0xFF) / 255.0F;
        float var8 = (color >> 8 & 0xFF) / 255.0F;
        float var9 = (color & 0xFF) / 255.0F;
        Tesselator var10 = Tesselator.INSTANCE;
        GL11.glEnable(3042);
        GL11.glDisable(3553);
        GL11.glBlendFunc(770, 771);
        GL11.glColor4f(var7, var8, var9, var6);
        var10.begin();
        var10.vertex(x1, y2, 0.0);
        var10.vertex(x2, y2, 0.0);
        var10.vertex(x2, y1, 0.0);
        var10.vertex(x1, y1, 0.0);
        var10.end();
        GL11.glEnable(3553);
        GL11.glDisable(3042);
    }

    protected void fillGradient(int x1, int y1, int x2, int y2, int color1, int color2) {
        float var7 = (color1 >> 24 & 0xFF) / 255.0F;
        float var8 = (color1 >> 16 & 0xFF) / 255.0F;
        float var9 = (color1 >> 8 & 0xFF) / 255.0F;
        float var10 = (color1 & 0xFF) / 255.0F;
        float var11 = (color2 >> 24 & 0xFF) / 255.0F;
        float var12 = (color2 >> 16 & 0xFF) / 255.0F;
        float var13 = (color2 >> 8 & 0xFF) / 255.0F;
        float var14 = (color2 & 0xFF) / 255.0F;
        GL11.glDisable(3553);
        GL11.glEnable(3042);
        GL11.glDisable(3008);
        GL11.glBlendFunc(770, 771);
        GL11.glShadeModel(7425);
        Tesselator var15 = Tesselator.INSTANCE;
        var15.begin();
        var15.color(var8, var9, var10, var7);
        var15.vertex(x2, y1, 0.0);
        var15.vertex(x1, y1, 0.0);
        var15.color(var12, var13, var14, var11);
        var15.vertex(x1, y2, 0.0);
        var15.vertex(x2, y2, 0.0);
        var15.end();
        GL11.glShadeModel(7424);
        GL11.glDisable(3042);
        GL11.glEnable(3008);
        GL11.glEnable(3553);
    }

    public void drawCenteredString(
            TextRenderer textRenderer, String text, int centerX, int y, int color) {
        textRenderer.drawWithShadow(text, centerX - textRenderer.getWidth(text) / 2, y, color);
    }

    public void drawString(TextRenderer textRenderer, String text, int x, int y, int color) {
        textRenderer.drawWithShadow(text, x, y, color);
    }

    public void drawTexture(int x, int y, int u, int v, int width, int height) {
        float var7 = 0.00390625F;
        float var8 = 0.00390625F;
        Tesselator var9 = Tesselator.INSTANCE;
        var9.begin();
        var9.vertex(x + 0, y + height, this.drawOffset, (u + 0) * var7, (v + height) * var8);
        var9.vertex(
                x + width, y + height, this.drawOffset, (u + width) * var7, (v + height) * var8);
        var9.vertex(x + width, y + 0, this.drawOffset, (u + width) * var7, (v + 0) * var8);
        var9.vertex(x + 0, y + 0, this.drawOffset, (u + 0) * var7, (v + 0) * var8);
        var9.end();
    }
}
