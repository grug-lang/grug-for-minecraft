package net.minecraft.client.render.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.opengl.GL11;

public class MobRenderer extends EntityRenderer {
    protected Model model;
    protected Model decorationModel;

    public MobRenderer(Model model, float shadowSize) {
        this.model = model;
        this.shadowSize = shadowSize;
    }

    public void setDecorationModel(Model decorationModel) {
        this.decorationModel = decorationModel;
    }

    public void render(
            MobEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        GL11.glPushMatrix();
        GL11.glDisable(2884);
        this.model.attackAnimationProgress = this.getAttackAnimationProgress(entity, tickDelta);
        this.model.riding = entity.vehicle != null;
        if (this.decorationModel != null) {
            this.decorationModel.riding = this.model.riding;
        }

        try {
            float var10 = entity.lastBodyYaw + (entity.bodyYaw - entity.lastBodyYaw) * tickDelta;
            float var11 = entity.lastYaw + (entity.yaw - entity.lastYaw) * tickDelta;
            float var12 = entity.lastPitch + (entity.pitch - entity.lastPitch) * tickDelta;
            GL11.glTranslatef((float) dx, (float) dy, (float) dz);
            float var13 = this.getBob(entity, tickDelta);
            GL11.glRotatef(180.0F - var10, 0.0F, 1.0F, 0.0F);
            if (entity.deathTicks > 0) {
                float var14 = (entity.deathTicks + tickDelta - 1.0F) / 20.0F * 1.6F;
                var14 = MathHelper.sqrt(var14);
                if (var14 > 1.0F) {
                    var14 = 1.0F;
                }

                GL11.glRotatef(var14 * this.getDeathYaw(entity), 0.0F, 0.0F, 1.0F);
            }

            float var26 = 0.0625F;
            GL11.glEnable(32826);
            GL11.glScalef(-1.0F, -1.0F, 1.0F);
            this.applyScale(entity, tickDelta);
            GL11.glTranslatef(0.0F, -24.0F * var26 - 0.0078125F, 0.0F);
            float var15 =
                    entity.lastWalkAnimationSpeed
                            + (entity.walkAnimationSpeed - entity.lastWalkAnimationSpeed)
                                    * tickDelta;
            float var16 =
                    entity.walkAnimationProgress - entity.walkAnimationSpeed * (1.0F - tickDelta);
            if (var15 > 1.0F) {
                var15 = 1.0F;
            }

            this.bindHttpTexture(entity.skin, entity.getTexture());
            GL11.glEnable(3008);
            this.model.render(var16, var15, var13, var11 - var10, var12, var26);

            for (int var17 = 0; var17 < 4; var17++) {
                if (this.bindTexture(entity, var17)) {
                    this.decorationModel.render(var16, var15, var13, var11 - var10, var12, var26);
                    GL11.glDisable(3042);
                    GL11.glEnable(3008);
                }
            }

            this.renderMore(entity, tickDelta);
            float var27 = entity.getBrightness(tickDelta);
            int var18 = this.getOverlayColor(entity, var27, tickDelta);
            if ((var18 >> 24 & 0xFF) > 0 || entity.damagedTimer > 0 || entity.deathTicks > 0) {
                GL11.glDisable(3553);
                GL11.glDisable(3008);
                GL11.glEnable(3042);
                GL11.glBlendFunc(770, 771);
                GL11.glDepthFunc(514);
                if (entity.damagedTimer > 0 || entity.deathTicks > 0) {
                    GL11.glColor4f(var27, 0.0F, 0.0F, 0.4F);
                    this.model.render(var16, var15, var13, var11 - var10, var12, var26);

                    for (int var19 = 0; var19 < 4; var19++) {
                        if (this.bindTexture(entity, var19)) {
                            GL11.glColor4f(var27, 0.0F, 0.0F, 0.4F);
                            this.decorationModel.render(
                                    var16, var15, var13, var11 - var10, var12, var26);
                        }
                    }
                }

                if ((var18 >> 24 & 0xFF) > 0) {
                    float var28 = (var18 >> 16 & 0xFF) / 255.0F;
                    float var20 = (var18 >> 8 & 0xFF) / 255.0F;
                    float var21 = (var18 & 0xFF) / 255.0F;
                    float var22 = (var18 >> 24 & 0xFF) / 255.0F;
                    GL11.glColor4f(var28, var20, var21, var22);
                    this.model.render(var16, var15, var13, var11 - var10, var12, var26);

                    for (int var23 = 0; var23 < 4; var23++) {
                        if (this.bindTexture(entity, var23)) {
                            GL11.glColor4f(var28, var20, var21, var22);
                            this.decorationModel.render(
                                    var16, var15, var13, var11 - var10, var12, var26);
                        }
                    }
                }

                GL11.glDepthFunc(515);
                GL11.glDisable(3042);
                GL11.glEnable(3008);
                GL11.glEnable(3553);
            }

            GL11.glDisable(32826);
        } catch (Exception var24) {
            var24.printStackTrace();
        }

        GL11.glEnable(2884);
        GL11.glPopMatrix();
    }

    protected float getAttackAnimationProgress(MobEntity entity, float tickDelta) {
        return entity.getAttackAnimationProgress(tickDelta);
    }

    protected float getBob(MobEntity entity, float tickDelta) {
        return entity.ticks + tickDelta;
    }

    protected void renderMore(MobEntity entity, float tickDelta) {}

    protected boolean bindTexture(MobEntity mob, int layer) {
        return false;
    }

    protected float getDeathYaw(MobEntity entity) {
        return 90.0F;
    }

    protected int getOverlayColor(MobEntity entity, float brightness, float timeDelta) {
        return 0;
    }

    protected void applyScale(MobEntity entity, float scale) {}
}
