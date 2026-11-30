package net.minecraft.client.render.texture;

import net.minecraft.block.Block;

public class WaterSideSprite extends DynamicTexture {
    protected float[] current = new float[256];
    protected float[] next = new float[256];
    protected float[] heat = new float[256];
    protected float[] heatDelta = new float[256];
    private int ticks = 0;

    public WaterSideSprite() {
        super(Block.FLOWING_WATER.sprite + 1);
        this.replicate = 2;
    }

    @Override
    public void tick() {
        this.ticks++;

        for (int var1 = 0; var1 < 16; var1++) {
            for (int var2 = 0; var2 < 16; var2++) {
                float var3 = 0.0F;

                for (int var4 = var2 - 2; var4 <= var2; var4++) {
                    int var5 = var1 & 15;
                    int var6 = var4 & 15;
                    var3 += this.current[var5 + var6 * 16];
                }

                this.next[var1 + var2 * 16] = var3 / 3.2F + this.heat[var1 + var2 * 16] * 0.8F;
            }
        }

        for (int var12 = 0; var12 < 16; var12++) {
            for (int var14 = 0; var14 < 16; var14++) {
                this.heat[var12 + var14 * 16] =
                        this.heat[var12 + var14 * 16] + this.heatDelta[var12 + var14 * 16] * 0.05F;
                if (this.heat[var12 + var14 * 16] < 0.0F) {
                    this.heat[var12 + var14 * 16] = 0.0F;
                }

                this.heatDelta[var12 + var14 * 16] = this.heatDelta[var12 + var14 * 16] - 0.3F;
                if (Math.random() < 0.2) {
                    this.heatDelta[var12 + var14 * 16] = 0.5F;
                }
            }
        }

        float[] var13 = this.next;
        this.next = this.current;
        this.current = var13;

        for (int var15 = 0; var15 < 256; var15++) {
            float var16 = this.current[var15 - this.ticks * 16 & 0xFF];
            if (var16 > 1.0F) {
                var16 = 1.0F;
            }

            if (var16 < 0.0F) {
                var16 = 0.0F;
            }

            float var17 = var16 * var16;
            int var18 = (int) (32.0F + var17 * 32.0F);
            int var19 = (int) (50.0F + var17 * 64.0F);
            int var7 = 255;
            int var8 = (int) (146.0F + var17 * 50.0F);
            if (this.anaglyph) {
                int var9 = (var18 * 30 + var19 * 59 + var7 * 11) / 100;
                int var10 = (var18 * 30 + var19 * 70) / 100;
                int var11 = (var18 * 30 + var7 * 70) / 100;
                var18 = var9;
                var19 = var10;
                var7 = var11;
            }

            this.pixels[var15 * 4 + 0] = (byte) var18;
            this.pixels[var15 * 4 + 1] = (byte) var19;
            this.pixels[var15 * 4 + 2] = (byte) var7;
            this.pixels[var15 * 4 + 3] = (byte) var8;
        }
    }
}
