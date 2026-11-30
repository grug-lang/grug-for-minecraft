package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.entity.mob.monster.GiantEntity;

import org.lwjgl.opengl.GL11;

public class GiantRenderer extends MobRenderer {
    private float scale;

    public GiantRenderer(Model model, float shadowSize, float scale) {
        super(model, shadowSize * scale);
        this.scale = scale;
    }

    protected void applyScale(GiantEntity entity, float scale) {
        GL11.glScalef(this.scale, this.scale, this.scale);
    }
}
