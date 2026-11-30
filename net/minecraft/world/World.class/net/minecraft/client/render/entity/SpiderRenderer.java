package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.entity.SpiderModel;
import net.minecraft.entity.mob.monster.SpiderEntity;

import org.lwjgl.opengl.GL11;

public class SpiderRenderer extends MobRenderer {
    public SpiderRenderer() {
        super(new SpiderModel(), 1.0F);
        this.setDecorationModel(new SpiderModel());
    }

    protected float getDeathYaw(SpiderEntity entity) {
        return 180.0F;
    }

    protected boolean bindTexture(SpiderEntity mob, int layer) {
        if (layer != 0) {
            return false;
        } else if (layer != 0) {
            return false;
        } else {
            this.bindTexture("/mob/spider_eyes.png");
            float var3 = (1.0F - mob.getBrightness(1.0F)) * 0.5F;
            GL11.glEnable(3042);
            GL11.glDisable(3008);
            GL11.glBlendFunc(770, 771);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, var3);
            return true;
        }
    }
}
