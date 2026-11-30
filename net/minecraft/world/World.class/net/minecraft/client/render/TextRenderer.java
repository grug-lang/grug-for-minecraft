package net.minecraft.client.render;

import net.minecraft.client.options.GameOptions;
import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.Tesselator;

import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.Buffer;
import java.nio.IntBuffer;

import javax.imageio.ImageIO;

public class TextRenderer {
    private int[] characterWidths = new int[256];
    public int boundTexture = 0;
    private int boundPage;
    private IntBuffer pageBuffer = MemoryTracker.createIntBuffer(1024);

    public TextRenderer(GameOptions options, String fontPath, TextureManager textureManager) {
        BufferedImage var4;
        try {
            var4 = ImageIO.read(TextureManager.class.getResourceAsStream(fontPath));
        } catch (IOException var18) {
            throw new RuntimeException(var18);
        }

        int var5 = var4.getWidth();
        int var6 = var4.getHeight();
        int[] var7 = new int[var5 * var6];
        var4.getRGB(0, 0, var5, var6, var7, 0, var5);

        for (int var8 = 0; var8 < 256; var8++) {
            int var9 = var8 % 16;
            int var10 = var8 / 16;

            int var11;
            for (var11 = 7; var11 >= 0; var11--) {
                int var12 = var9 * 8 + var11;
                boolean var13 = true;

                for (int var14 = 0; var14 < 8 && var13; var14++) {
                    int var15 = (var10 * 8 + var14) * var5;
                    int var16 = var7[var12 + var15] & 0xFF;
                    if (var16 > 0) {
                        var13 = false;
                    }
                }

                if (!var13) {
                    break;
                }
            }

            if (var8 == 32) {
                var11 = 2;
            }

            this.characterWidths[var8] = var11 + 2;
        }

        this.boundTexture = textureManager.load(var4);
        this.boundPage = MemoryTracker.getLists(288);
        Tesselator var19 = Tesselator.INSTANCE;

        for (int var20 = 0; var20 < 256; var20++) {
            GL11.glNewList(this.boundPage + var20, 4864);
            var19.begin();
            int var22 = var20 % 16 * 8;
            int var24 = var20 / 16 * 8;
            float var26 = 7.99F;
            float var28 = 0.0F;
            float var30 = 0.0F;
            var19.vertex(
                    0.0,
                    0.0F + var26,
                    0.0,
                    var22 / 128.0F + var28,
                    (var24 + var26) / 128.0F + var30);
            var19.vertex(
                    0.0F + var26,
                    0.0F + var26,
                    0.0,
                    (var22 + var26) / 128.0F + var28,
                    (var24 + var26) / 128.0F + var30);
            var19.vertex(
                    0.0F + var26,
                    0.0,
                    0.0,
                    (var22 + var26) / 128.0F + var28,
                    var24 / 128.0F + var30);
            var19.vertex(0.0, 0.0, 0.0, var22 / 128.0F + var28, var24 / 128.0F + var30);
            var19.end();
            GL11.glTranslatef(this.characterWidths[var20], 0.0F, 0.0F);
            GL11.glEndList();
        }

        for (int var21 = 0; var21 < 32; var21++) {
            int var23 = (var21 >> 3 & 1) * 85;
            int var25 = (var21 >> 2 & 1) * 170 + var23;
            int var27 = (var21 >> 1 & 1) * 170 + var23;
            int var29 = (var21 >> 0 & 1) * 170 + var23;
            if (var21 == 6) {
                var25 += 85;
            }

            boolean var31 = var21 >= 16;
            if (options.anaglyph) {
                int var32 = (var25 * 30 + var27 * 59 + var29 * 11) / 100;
                int var33 = (var25 * 30 + var27 * 70) / 100;
                int var17 = (var25 * 30 + var29 * 70) / 100;
                var25 = var32;
                var27 = var33;
                var29 = var17;
            }

            if (var31) {
                var25 /= 4;
                var27 /= 4;
                var29 /= 4;
            }

            GL11.glNewList(this.boundPage + 256 + var21, 4864);
            GL11.glColor3f(var25 / 255.0F, var27 / 255.0F, var29 / 255.0F);
            GL11.glEndList();
        }
    }

    public void drawWithShadow(String text, int x, int y, int color) {
        this.drawLayer(text, x + 1, y + 1, color, true);
        this.draw(text, x, y, color);
    }

    public void draw(String text, int x, int y, int color) {
        this.drawLayer(text, x, y, color, false);
    }

    public void drawLayer(String text, int x, int y, int color, boolean shadow) {
        if (text != null) {
            if (shadow) {
                int var6 = color & 0xFF000000;
                color = (color & 16579836) >> 2;
                color += var6;
            }

            GL11.glBindTexture(3553, this.boundTexture);
            float var11 = (color >> 16 & 0xFF) / 255.0F;
            float var7 = (color >> 8 & 0xFF) / 255.0F;
            float var8 = (color & 0xFF) / 255.0F;
            float var9 = (color >> 24 & 0xFF) / 255.0F;
            if (var9 == 0.0F) {
                var9 = 1.0F;
            }

            GL11.glColor4f(var11, var7, var8, var9);
            ((Buffer) this.pageBuffer).clear();
            GL11.glPushMatrix();
            GL11.glTranslatef(x, y, 0.0F);

            for (int var12 = 0; var12 < text.length(); var12++) {
                for (; text.charAt(var12) == 167 && text.length() > var12 + 1; var12 += 2) {
                    int var13 = "0123456789abcdef".indexOf(text.toLowerCase().charAt(var12 + 1));
                    if (var13 < 0 || var13 > 15) {
                        var13 = 15;
                    }

                    this.pageBuffer.put(this.boundPage + 256 + var13 + (shadow ? 16 : 0));
                    if (this.pageBuffer.remaining() == 0) {
                        ((Buffer) this.pageBuffer).flip();
                        GL11.glCallLists(this.pageBuffer);
                        ((Buffer) this.pageBuffer).clear();
                    }
                }

                int var14 =
                        " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_'abcdefghijklmnopqrstuvwxyz{|}~⌂ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿®¬½¼¡«»"
                                .indexOf(text.charAt(var12));
                if (var14 >= 0) {
                    this.pageBuffer.put(this.boundPage + var14 + 32);
                }

                if (this.pageBuffer.remaining() == 0) {
                    ((Buffer) this.pageBuffer).flip();
                    GL11.glCallLists(this.pageBuffer);
                    ((Buffer) this.pageBuffer).clear();
                }
            }

            ((Buffer) this.pageBuffer).flip();
            GL11.glCallLists(this.pageBuffer);
            GL11.glPopMatrix();
        }
    }

    public int getWidth(String text) {
        if (text == null) {
            return 0;
        } else {
            int var2 = 0;

            for (int var3 = 0; var3 < text.length(); var3++) {
                if (text.charAt(var3) == 167) {
                    var3++;
                } else {
                    int var4 =
                            " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_'abcdefghijklmnopqrstuvwxyz{|}~⌂ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿®¬½¼¡«»"
                                    .indexOf(text.charAt(var3));
                    if (var4 >= 0) {
                        var2 += this.characterWidths[var4 + 32];
                    }
                }
            }

            return var2;
        }
    }
}
