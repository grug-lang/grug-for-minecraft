package net.minecraft.client.render.entity;

import net.minecraft.entity.Entity;

import org.lwjgl.opengl.GL11;

public class DefaultRenderer extends EntityRenderer {
    @Override
    public void render(Entity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        GL11.glPushMatrix();
        renderShape(entity.shape, dx - entity.prevX, dy - entity.prevY, dz - entity.prevZ);
        GL11.glPopMatrix();
    }
}
