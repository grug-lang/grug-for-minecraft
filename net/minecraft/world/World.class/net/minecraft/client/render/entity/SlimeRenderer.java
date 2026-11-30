package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.entity.mob.monster.SlimeEntity;

import org.lwjgl.opengl.GL11;

public class SlimeRenderer extends MobRenderer {
    private Model innerModel;

    public SlimeRenderer(Model model, Model innerModel, float shadowSize) {
        super(model, shadowSize);
        this.innerModel = innerModel;
    }

    protected boolean bindTexture(SlimeEntity mob, int layer) {
        if (layer == 0) {
            this.setDecorationModel(this.innerModel);
            GL11.glEnable(2977);
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            return true;
        } else {
            if (layer == 1) {
                GL11.glDisable(3042);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }

            return false;
        }
    }

    protected void applyScale(SlimeEntity entity, float scale) {
        float var3 =
                (entity.lastStretch + (entity.stretch - entity.lastStretch) * scale)
                        / (entity.size * 0.5F + 1.0F);
        float var4 = 1.0F / (var3 + 1.0F);
        float var5 = entity.size;
        GL11.glScalef(var4 * var5, 1.0F / var4 * var5, var4 * var5);
    }
}
