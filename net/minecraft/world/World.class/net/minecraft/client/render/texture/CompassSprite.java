package net.minecraft.client.render.texture;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;

import java.awt.image.BufferedImage;
import java.io.IOException;

import javax.imageio.ImageIO;

public class CompassSprite extends DynamicTexture {
    protected float[] f_02561021 = new float[320];
    protected float[] f_80911886 = new float[320];
    private Minecraft minecraft;
    private int[] compass = new int[256];
    private double angle;
    private double angleDelta;

    public CompassSprite(Minecraft minecraft) {
        super(Item.COMPASS.getSprite(null));
        this.minecraft = minecraft;
        this.atlas = 1;

        try {
            BufferedImage var2 = ImageIO.read(Minecraft.class.getResource("/gui/items.png"));
            int var3 = this.sprite % 16 * 16;
            int var4 = this.sprite / 16 * 16;
            var2.getRGB(var3, var4, 16, 16, this.compass, 0, 16);
        } catch (IOException var5) {
            var5.printStackTrace();
        }
    }

    @Override
    public void tick() {
        for (int var1 = 0; var1 < 256; var1++) {
            int var2 = this.compass[var1] >> 24 & 0xFF;
            int var3 = this.compass[var1] >> 16 & 0xFF;
            int var4 = this.compass[var1] >> 8 & 0xFF;
            int var5 = this.compass[var1] >> 0 & 0xFF;
            if (this.anaglyph) {
                int var6 = (var3 * 30 + var4 * 59 + var5 * 11) / 100;
                int var7 = (var3 * 30 + var4 * 70) / 100;
                int var8 = (var3 * 30 + var5 * 70) / 100;
                var3 = var6;
                var4 = var7;
                var5 = var8;
            }

            this.pixels[var1 * 4 + 0] = (byte) var3;
            this.pixels[var1 * 4 + 1] = (byte) var4;
            this.pixels[var1 * 4 + 2] = (byte) var5;
            this.pixels[var1 * 4 + 3] = (byte) var2;
        }

        double var20 = 0.0;
        if (this.minecraft.world != null && this.minecraft.player != null) {
            double var21 = this.minecraft.world.spawnPointX - this.minecraft.player.x;
            double var23 = this.minecraft.world.spawnPointZ - this.minecraft.player.z;
            var20 =
                    (this.minecraft.player.yaw - 90.0F) * Math.PI / 180.0
                            - Math.atan2(var23, var21);
        }

        double var22 = var20 - this.angle;

        while (var22 < -Math.PI) {
            var22 += Math.PI * 2;
        }

        while (var22 >= Math.PI) {
            var22 -= Math.PI * 2;
        }

        if (var22 < -1.0) {
            var22 = -1.0;
        }

        if (var22 > 1.0) {
            var22 = 1.0;
        }

        this.angleDelta += var22 * 0.1;
        this.angleDelta *= 0.8;
        this.angle = this.angle + this.angleDelta;
        double var24 = Math.sin(this.angle);
        double var25 = Math.cos(this.angle);

        for (int var9 = -4; var9 <= 4; var9++) {
            int var10 = (int) (8.5 + var25 * var9 * 0.3);
            int var11 = (int) (7.5 - var24 * var9 * 0.3 * 0.5);
            int var12 = var11 * 16 + var10;
            int var13 = 100;
            int var14 = 100;
            int var15 = 100;
            short var16 = 255;
            if (this.anaglyph) {
                int var17 = (var13 * 30 + var14 * 59 + var15 * 11) / 100;
                int var18 = (var13 * 30 + var14 * 70) / 100;
                int var19 = (var13 * 30 + var15 * 70) / 100;
                var13 = var17;
                var14 = var18;
                var15 = var19;
            }

            this.pixels[var12 * 4 + 0] = (byte) var13;
            this.pixels[var12 * 4 + 1] = (byte) var14;
            this.pixels[var12 * 4 + 2] = (byte) var15;
            this.pixels[var12 * 4 + 3] = (byte) var16;
        }

        for (int var26 = -8; var26 <= 16; var26++) {
            int var27 = (int) (8.5 + var24 * var26 * 0.3);
            int var28 = (int) (7.5 + var25 * var26 * 0.3 * 0.5);
            int var29 = var28 * 16 + var27;
            int var30 = var26 >= 0 ? 255 : 100;
            int var31 = var26 >= 0 ? 20 : 100;
            int var32 = var26 >= 0 ? 20 : 100;
            short var33 = 255;
            if (this.anaglyph) {
                int var34 = (var30 * 30 + var31 * 59 + var32 * 11) / 100;
                int var35 = (var30 * 30 + var31 * 70) / 100;
                int var36 = (var30 * 30 + var32 * 70) / 100;
                var30 = var34;
                var31 = var35;
                var32 = var36;
            }

            this.pixels[var29 * 4 + 0] = (byte) var30;
            this.pixels[var29 * 4 + 1] = (byte) var31;
            this.pixels[var29 * 4 + 2] = (byte) var32;
            this.pixels[var29 * 4 + 3] = (byte) var33;
        }
    }
}
