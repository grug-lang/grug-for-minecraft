package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.entity.BoatModel;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.opengl.GL11;

public class BoatRenderer extends EntityRenderer {
    protected Model model;

    public BoatRenderer() {
        this.shadowSize = 0.5F;
        this.model = new BoatModel();
    }

    public void render(
            BoatEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
        float var10 = entity.damagedTimer - tickDelta;
        float var11 = entity.damage - tickDelta;
        if (var11 < 0.0F) {
            var11 = 0.0F;
        }

        if (var10 > 0.0F) {
            GL11.glRotatef(
                    MathHelper.sin(var10) * var10 * var11 / 10.0F * entity.damagedSwingDir,
                    1.0F,
                    0.0F,
                    0.0F);
        }

        this.bindTexture("/terrain.png");
        float var12 = 0.75F;
        GL11.glScalef(var12, var12, var12);
        GL11.glScalef(1.0F / var12, 1.0F / var12, 1.0F / var12);
        this.bindTexture("/item/boat.png");
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        this.model.render(0.0F, 0.0F, -0.1F, 0.0F, 0.0F, 0.0625F);
        GL11.glPopMatrix();
    }
}
