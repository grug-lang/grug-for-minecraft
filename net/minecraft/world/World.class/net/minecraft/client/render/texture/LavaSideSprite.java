package net.minecraft.client.render.texture;

import net.minecraft.block.Block;
import net.minecraft.util.math.MathHelper;

public class LavaSideSprite extends DynamicTexture {
    protected float[] current = new float[256];
    protected float[] next = new float[256];
    protected float[] heat = new float[256];
    protected float[] heatDelta = new float[256];
    int ticks = 0;

    public LavaSideSprite() {
        super(Block.FLOWING_LAVA.sprite + 1);
        this.replicate = 2;
    }

    @Override
    public void tick() {
        this.ticks++;

        for (int var1 = 0; var1 < 16; var1++) {
            for (int var2 = 0; var2 < 16; var2++) {
                float var3 = 0.0F;
                int var4 = (int) (MathHelper.sin(var2 * (float) Math.PI * 2.0F / 16.0F) * 1.2F);
                int var5 = (int) (MathHelper.sin(var1 * (float) Math.PI * 2.0F / 16.0F) * 1.2F);

                for (int var6 = var1 - 1; var6 <= var1 + 1; var6++) {
                    for (int var7 = var2 - 1; var7 <= var2 + 1; var7++) {
                        int var8 = var6 + var4 & 15;
                        int var9 = var7 + var5 & 15;
                        var3 += this.current[var8 + var9 * 16];
                    }
                }

                this.next[var1 + var2 * 16] =
                        var3 / 10.0F
                                + (this.heat[(var1 + 0 & 15) + (var2 + 0 & 15) * 16]
                                                + this.heat[(var1 + 1 & 15) + (var2 + 0 & 15) * 16]
                                                + this.heat[(var1 + 1 & 15) + (var2 + 1 & 15) * 16]
                                                + this.heat[(var1 + 0 & 15) + (var2 + 1 & 15) * 16])
                                        / 4.0F
                                        * 0.8F;
                this.heat[var1 + var2 * 16] =
                        this.heat[var1 + var2 * 16] + this.heatDelta[var1 + var2 * 16] * 0.01F;
                if (this.heat[var1 + var2 * 16] < 0.0F) {
                    this.heat[var1 + var2 * 16] = 0.0F;
                }

                this.heatDelta[var1 + var2 * 16] = this.heatDelta[var1 + var2 * 16] - 0.06F;
                if (Math.random() < 0.005) {
                    this.heatDelta[var1 + var2 * 16] = 1.5F;
                }
            }
        }

        float[] var11 = this.next;
        this.next = this.current;
        this.current = var11;

        for (int var12 = 0; var12 < 256; var12++) {
            float var13 = this.current[var12 - this.ticks / 3 * 16 & 0xFF] * 2.0F;
            if (var13 > 1.0F) {
                var13 = 1.0F;
            }

            if (var13 < 0.0F) {
                var13 = 0.0F;
            }

            int var14 = (int) (var13 * 100.0F + 155.0F);
            int var15 = (int) (var13 * var13 * 255.0F);
            int var16 = (int) (var13 * var13 * var13 * var13 * 128.0F);
            if (this.anaglyph) {
                int var17 = (var14 * 30 + var15 * 59 + var16 * 11) / 100;
                int var18 = (var14 * 30 + var15 * 70) / 100;
                int var10 = (var14 * 30 + var16 * 70) / 100;
                var14 = var17;
                var15 = var18;
                var16 = var10;
            }

            this.pixels[var12 * 4 + 0] = (byte) var14;
            this.pixels[var12 * 4 + 1] = (byte) var15;
            this.pixels[var12 * 4 + 2] = (byte) var16;
            this.pixels[var12 * 4 + 3] = -1;
        }
    }
}
