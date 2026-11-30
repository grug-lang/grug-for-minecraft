package net.minecraft.client.render.texture;

import net.minecraft.client.options.GameOptions;
import net.minecraft.client.render.platform.MemoryTracker;

import org.lwjgl.opengl.GL11;

import java.awt.Graphics;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

public class TextureManager {
    public static boolean MIPMAP = false;
    private HashMap textureIds = new HashMap();
    private HashMap textureImages = new HashMap();
    private IntBuffer idBuffer = MemoryTracker.createIntBuffer(1);
    private ByteBuffer imageBuffer = MemoryTracker.createByteBuffer(1048576);
    private List dynamicTextures = new ArrayList();
    private Map httpTextures = new HashMap();
    private GameOptions options;
    private boolean blur = false;

    public TextureManager(GameOptions options) {
        this.options = options;
    }

    public int load(String path) {
        Integer var2 = (Integer) this.textureIds.get(path);
        if (var2 != null) {
            return var2;
        } else {
            try {
                ((Buffer) this.idBuffer).clear();
                MemoryTracker.genTextures(this.idBuffer);
                int var4 = this.idBuffer.get(0);
                if (path.startsWith("##")) {
                    this.load(
                            this.rescale(
                                    ImageIO.read(
                                            TextureManager.class.getResourceAsStream(
                                                    path.substring(2)))),
                            var4);
                } else if (path.startsWith("%%")) {
                    this.blur = true;
                    this.load(
                            ImageIO.read(
                                    TextureManager.class.getResourceAsStream(path.substring(2))),
                            var4);
                    this.blur = false;
                } else {
                    this.load(ImageIO.read(TextureManager.class.getResourceAsStream(path)), var4);
                }

                this.textureIds.put(path, var4);
                return var4;
            } catch (IOException var3) {
                throw new RuntimeException("!!");
            }
        }
    }

    private BufferedImage rescale(BufferedImage image) {
        int var2 = image.getWidth() / 16;
        BufferedImage var3 = new BufferedImage(16, image.getHeight() * var2, 2);
        Graphics var4 = var3.getGraphics();

        for (int var5 = 0; var5 < var2; var5++) {
            var4.drawImage(image, -var5 * 16, var5 * image.getHeight(), null);
        }

        var4.dispose();
        return var3;
    }

    public int load(BufferedImage image) {
        ((Buffer) this.idBuffer).clear();
        MemoryTracker.genTextures(this.idBuffer);
        int var2 = this.idBuffer.get(0);
        this.load(image, var2);
        this.textureImages.put(var2, image);
        return var2;
    }

    public void load(BufferedImage image, int id) {
        GL11.glBindTexture(3553, id);
        if (MIPMAP) {
            GL11.glTexParameteri(3553, 10241, 9987);
            GL11.glTexParameteri(3553, 10240, 9729);
        } else {
            GL11.glTexParameteri(3553, 10241, 9728);
            GL11.glTexParameteri(3553, 10240, 9728);
        }

        if (this.blur) {
            GL11.glTexParameteri(3553, 10242, 10496);
            GL11.glTexParameteri(3553, 10243, 10496);
        } else {
            GL11.glTexParameteri(3553, 10242, 10497);
            GL11.glTexParameteri(3553, 10243, 10497);
        }

        int var3 = image.getWidth();
        int var4 = image.getHeight();
        int[] var5 = new int[var3 * var4];
        byte[] var6 = new byte[var3 * var4 * 4];
        image.getRGB(0, 0, var3, var4, var5, 0, var3);

        for (int var7 = 0; var7 < var5.length; var7++) {
            int var8 = var5[var7] >> 24 & 0xFF;
            int var9 = var5[var7] >> 16 & 0xFF;
            int var10 = var5[var7] >> 8 & 0xFF;
            int var11 = var5[var7] & 0xFF;
            if (this.options != null && this.options.anaglyph) {
                int var12 = (var9 * 30 + var10 * 59 + var11 * 11) / 100;
                int var13 = (var9 * 30 + var10 * 70) / 100;
                int var14 = (var9 * 30 + var11 * 70) / 100;
                var9 = var12;
                var10 = var13;
                var11 = var14;
            }

            var6[var7 * 4 + 0] = (byte) var9;
            var6[var7 * 4 + 1] = (byte) var10;
            var6[var7 * 4 + 2] = (byte) var11;
            var6[var7 * 4 + 3] = (byte) var8;
        }

        ((Buffer) this.imageBuffer).clear();
        this.imageBuffer.put(var6);
        ((Buffer) this.imageBuffer).position(0).limit(var6.length);
        GL11.glTexImage2D(3553, 0, 6408, var3, var4, 0, 6408, 5121, this.imageBuffer);
        if (MIPMAP) {
            for (int var18 = 1; var18 <= 4; var18++) {
                int var19 = var3 >> var18 - 1;
                int var20 = var3 >> var18;
                int var21 = var4 >> var18;

                for (int var22 = 0; var22 < var20; var22++) {
                    for (int var23 = 0; var23 < var21; var23++) {
                        int var24 =
                                this.imageBuffer.getInt(
                                        (var22 * 2 + 0 + (var23 * 2 + 0) * var19) * 4);
                        int var25 =
                                this.imageBuffer.getInt(
                                        (var22 * 2 + 1 + (var23 * 2 + 0) * var19) * 4);
                        int var15 =
                                this.imageBuffer.getInt(
                                        (var22 * 2 + 1 + (var23 * 2 + 1) * var19) * 4);
                        int var16 =
                                this.imageBuffer.getInt(
                                        (var22 * 2 + 0 + (var23 * 2 + 1) * var19) * 4);
                        int var17 =
                                this.crispBlend(
                                        this.crispBlend(var24, var25),
                                        this.crispBlend(var15, var16));
                        this.imageBuffer.putInt((var22 + var23 * var20) * 4, var17);
                    }
                }

                GL11.glTexImage2D(3553, var18, 6408, var20, var21, 0, 6408, 5121, this.imageBuffer);
            }
        }
    }

    public void release(int id) {
        this.textureImages.remove(id);
        ((Buffer) this.idBuffer).clear();
        this.idBuffer.put(id);
        ((Buffer) this.idBuffer).flip();
        GL11.glDeleteTextures(this.idBuffer);
    }

    public int loadHttpTexture(String url, String backup) {
        HttpTexture var3 = (HttpTexture) this.httpTextures.get(url);
        if (var3 != null && var3.image != null && !var3.uploaded) {
            if (var3.id < 0) {
                var3.id = this.load(var3.image);
            } else {
                this.load(var3.image, var3.id);
            }

            var3.uploaded = true;
        }

        return var3 != null && var3.id >= 0 ? var3.id : this.load(backup);
    }

    public HttpTexture addHttpTexture(String url, HttpImageProcessor processor) {
        HttpTexture var3 = (HttpTexture) this.httpTextures.get(url);
        if (var3 == null) {
            this.httpTextures.put(url, new HttpTexture(url, processor));
        } else {
            var3.count++;
        }

        return var3;
    }

    public void removeHttpTexture(String url) {
        HttpTexture var2 = (HttpTexture) this.httpTextures.get(url);
        if (var2 != null) {
            var2.count--;
            if (var2.count == 0) {
                if (var2.id >= 0) {
                    this.release(var2.id);
                }

                this.httpTextures.remove(url);
            }
        }
    }

    public void addDynamicTexture(DynamicTexture texture) {
        this.dynamicTextures.add(texture);
        texture.tick();
    }

    public void tick() {
        for (int var1 = 0; var1 < this.dynamicTextures.size(); var1++) {
            DynamicTexture var2 = (DynamicTexture) this.dynamicTextures.get(var1);
            var2.anaglyph = this.options.anaglyph;
            var2.tick();
            ((Buffer) this.imageBuffer).clear();
            this.imageBuffer.put(var2.pixels);
            ((Buffer) this.imageBuffer).position(0).limit(var2.pixels.length);
            var2.bind(this);

            for (int var3 = 0; var3 < var2.replicate; var3++) {
                for (int var4 = 0; var4 < var2.replicate; var4++) {
                    GL11.glTexSubImage2D(
                            3553,
                            0,
                            var2.sprite % 16 * 16 + var3 * 16,
                            var2.sprite / 16 * 16 + var4 * 16,
                            16,
                            16,
                            6408,
                            5121,
                            this.imageBuffer);
                    if (MIPMAP) {
                        for (int var5 = 1; var5 <= 4; var5++) {
                            int var6 = 16 >> var5 - 1;
                            int var7 = 16 >> var5;

                            for (int var8 = 0; var8 < var7; var8++) {
                                for (int var9 = 0; var9 < var7; var9++) {
                                    int var10 =
                                            this.imageBuffer.getInt(
                                                    (var8 * 2 + 0 + (var9 * 2 + 0) * var6) * 4);
                                    int var11 =
                                            this.imageBuffer.getInt(
                                                    (var8 * 2 + 1 + (var9 * 2 + 0) * var6) * 4);
                                    int var12 =
                                            this.imageBuffer.getInt(
                                                    (var8 * 2 + 1 + (var9 * 2 + 1) * var6) * 4);
                                    int var13 =
                                            this.imageBuffer.getInt(
                                                    (var8 * 2 + 0 + (var9 * 2 + 1) * var6) * 4);
                                    int var14 =
                                            this.smoothBlend(
                                                    this.smoothBlend(var10, var11),
                                                    this.smoothBlend(var12, var13));
                                    this.imageBuffer.putInt((var8 + var9 * var7) * 4, var14);
                                }
                            }

                            GL11.glTexSubImage2D(
                                    3553,
                                    var5,
                                    var2.sprite % 16 * var7,
                                    var2.sprite / 16 * var7,
                                    var7,
                                    var7,
                                    6408,
                                    5121,
                                    this.imageBuffer);
                        }
                    }
                }
            }
        }

        for (int var15 = 0; var15 < this.dynamicTextures.size(); var15++) {
            DynamicTexture var16 = (DynamicTexture) this.dynamicTextures.get(var15);
            if (var16.copyTo > 0) {
                ((Buffer) this.imageBuffer).clear();
                this.imageBuffer.put(var16.pixels);
                ((Buffer) this.imageBuffer).position(0).limit(var16.pixels.length);
                GL11.glBindTexture(3553, var16.copyTo);
                GL11.glTexSubImage2D(3553, 0, 0, 0, 16, 16, 6408, 5121, this.imageBuffer);
                if (MIPMAP) {
                    for (int var17 = 1; var17 <= 4; var17++) {
                        int var18 = 16 >> var17 - 1;
                        int var19 = 16 >> var17;

                        for (int var20 = 0; var20 < var19; var20++) {
                            for (int var21 = 0; var21 < var19; var21++) {
                                int var22 =
                                        this.imageBuffer.getInt(
                                                (var20 * 2 + 0 + (var21 * 2 + 0) * var18) * 4);
                                int var23 =
                                        this.imageBuffer.getInt(
                                                (var20 * 2 + 1 + (var21 * 2 + 0) * var18) * 4);
                                int var24 =
                                        this.imageBuffer.getInt(
                                                (var20 * 2 + 1 + (var21 * 2 + 1) * var18) * 4);
                                int var25 =
                                        this.imageBuffer.getInt(
                                                (var20 * 2 + 0 + (var21 * 2 + 1) * var18) * 4);
                                int var26 =
                                        this.smoothBlend(
                                                this.smoothBlend(var22, var23),
                                                this.smoothBlend(var24, var25));
                                this.imageBuffer.putInt((var20 + var21 * var19) * 4, var26);
                            }
                        }

                        GL11.glTexSubImage2D(
                                3553, var17, 0, 0, var19, var19, 6408, 5121, this.imageBuffer);
                    }
                }
            }
        }
    }

    private int smoothBlend(int color1, int color2) {
        int var3 = (color1 & 0xFF000000) >> 24 & 0xFF;
        int var4 = (color2 & 0xFF000000) >> 24 & 0xFF;
        return (var3 + var4 >> 1 << 24) + ((color1 & 16711422) + (color2 & 16711422) >> 1);
    }

    private int crispBlend(int color1, int color2) {
        int var3 = (color1 & 0xFF000000) >> 24 & 0xFF;
        int var4 = (color2 & 0xFF000000) >> 24 & 0xFF;
        short var5 = 255;
        if (var3 + var4 == 0) {
            var3 = 1;
            var4 = 1;
            var5 = 0;
        }

        int var6 = (color1 >> 16 & 0xFF) * var3;
        int var7 = (color1 >> 8 & 0xFF) * var3;
        int var8 = (color1 & 0xFF) * var3;
        int var9 = (color2 >> 16 & 0xFF) * var4;
        int var10 = (color2 >> 8 & 0xFF) * var4;
        int var11 = (color2 & 0xFF) * var4;
        int var12 = (var6 + var9) / (var3 + var4);
        int var13 = (var7 + var10) / (var3 + var4);
        int var14 = (var8 + var11) / (var3 + var4);
        return var5 << 24 | var12 << 16 | var13 << 8 | var14;
    }

    public void reload() {
        for (int var2 : this.textureImages.keySet()) {
            BufferedImage var3 = (BufferedImage) this.textureImages.get(var2);
            this.load(var3, var2);
        }

        for (HttpTexture var8 : this.httpTextures.values()) {
            var8.uploaded = false;
        }

        for (String var9 : this.textureIds.keySet()) {
            try {
                BufferedImage var10;
                if (var9.startsWith("##")) {
                    var10 =
                            this.rescale(
                                    ImageIO.read(
                                            TextureManager.class.getResourceAsStream(
                                                    var9.substring(2))));
                } else if (var9.startsWith("%%")) {
                    this.blur = true;
                    var10 =
                            ImageIO.read(
                                    TextureManager.class.getResourceAsStream(var9.substring(2)));
                    this.blur = false;
                } else {
                    var10 = ImageIO.read(TextureManager.class.getResourceAsStream(var9));
                }

                int var4 = (Integer) this.textureIds.get(var9);
                this.load(var10, var4);
            } catch (IOException var5) {
                var5.printStackTrace();
            }
        }
    }

    public void bind(int id) {
        if (id >= 0) {
            GL11.glBindTexture(3553, id);
        }
    }
}
