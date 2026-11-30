package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.entity.mob.animal.PigEntity;

public class PigRenderer extends MobRenderer {
    public PigRenderer(Model model, Model saddleModel, float shadowSize) {
        super(model, shadowSize);
        this.setDecorationModel(saddleModel);
    }

    protected boolean bindTexture(PigEntity mob, int layer) {
        this.bindTexture("/mob/saddle.png");
        return layer == 0 && mob.saddled;
    }
}
