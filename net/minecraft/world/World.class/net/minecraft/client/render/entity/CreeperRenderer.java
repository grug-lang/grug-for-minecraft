package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.entity.CreeperModel;
import net.minecraft.entity.mob.monster.CreeperEntity;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.opengl.GL11;

public class CreeperRenderer extends MobRenderer {
    public CreeperRenderer() {
        super(new CreeperModel(), 0.5F);
    }

    protected void applyScale(CreeperEntity entity, float scale) {
        float var4 = entity.getFuse(scale);
        float var5 = 1.0F + MathHelper.sin(var4 * 100.0F) * var4 * 0.01F;
        if (var4 < 0.0F) {
            var4 = 0.0F;
        }

        if (var4 > 1.0F) {
            var4 = 1.0F;
        }

        var4 *= var4;
        var4 *= var4;
        float var6 = (1.0F + var4 * 0.4F) * var5;
        float var7 = (1.0F + var4 * 0.1F) / var5;
        GL11.glScalef(var6, var7, var6);
    }

    protected int getOverlayColor(CreeperEntity entity, float brightness, float timeDelta) {
        float var5 = entity.getFuse(timeDelta);
        if ((int) (var5 * 10.0F) % 2 == 0) {
            return 0;
        } else {
            int var6 = (int) (var5 * 0.2F * 255.0F);
            if (var6 < 0) {
                var6 = 0;
            }

            if (var6 > 255) {
                var6 = 255;
            }

            short var7 = 255;
            short var8 = 255;
            short var9 = 255;
            return var6 << 24 | var7 << 16 | var8 << 8 | var9;
        }
    }
}
