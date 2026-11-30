package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.animal.ChickenEntity;
import net.minecraft.util.math.MathHelper;

public class ChickenRenderer extends MobRenderer {
    public ChickenRenderer(Model model, float f) {
        super(model, f);
    }

    public void render(
            ChickenEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        super.render((MobEntity) entity, dx, dy, dz, yaw, tickDelta);
    }

    protected float getBob(ChickenEntity entity, float tickDelta) {
        float var3 =
                entity.lastFlapProgress
                        + (entity.flapProgress - entity.lastFlapProgress) * tickDelta;
        float var4 = entity.lastFlapSpeed + (entity.flapSpeed - entity.lastFlapSpeed) * tickDelta;
        return (MathHelper.sin(var3) + 1.0F) * var4;
    }
}
