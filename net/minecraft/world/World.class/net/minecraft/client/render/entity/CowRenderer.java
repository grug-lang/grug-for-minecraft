package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.animal.CowEntity;

public class CowRenderer extends MobRenderer {
    public CowRenderer(Model model, float f) {
        super(model, f);
    }

    public void render(
            CowEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        super.render((MobEntity) entity, dx, dy, dz, yaw, tickDelta);
    }
}
