package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.entity.mob.animal.SheepEntity;

public class SheepRenderer extends MobRenderer {
    public SheepRenderer(Model model, Model furModel, float shadowSize) {
        super(model, shadowSize);
        this.setDecorationModel(furModel);
    }

    protected boolean bindTexture(SheepEntity mob, int layer) {
        this.bindTexture("/mob/sheep_fur.png");
        return layer == 0 && !mob.sheared;
    }
}
