package net.minecraft.client.render.block.entity;

import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

public class MobSpawnerRenderer extends BlockEntityRenderer {
    private Map models = new HashMap();

    public void render(
            MobSpawnerBlockEntity blockEntity, double dx, double dy, double dz, float tickDelta) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx + 0.5F, (float) dy, (float) dz + 0.5F);
        Entity var9 = (Entity) this.models.get(blockEntity.type);
        if (var9 == null) {
            var9 = Entities.createSilently(blockEntity.type, null);
            this.models.put(blockEntity.type, var9);
        }

        if (var9 != null) {
            var9.setWorld(blockEntity.world);
            float var10 = 0.4375F;
            GL11.glTranslatef(0.0F, 0.4F, 0.0F);
            GL11.glRotatef(
                    (float)
                                    (blockEntity.lastRotation
                                            + (blockEntity.rotation - blockEntity.lastRotation)
                                                    * tickDelta)
                            * 10.0F,
                    0.0F,
                    1.0F,
                    0.0F);
            GL11.glRotatef(-30.0F, 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(0.0F, -0.4F, 0.0F);
            GL11.glScalef(var10, var10, var10);
            var9.setPositionAndAngles(dx, dy, dz, 0.0F, 0.0F);
            EntityRenderDispatcher.INSTANCE.render(var9, 0.0, 0.0, 0.0, 0.0F, tickDelta);
        }

        GL11.glPopMatrix();
    }
}
