package net.minecraft.client.render.model.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.util.math.MathHelper;

public class SpiderModel extends Model {
    public ModelPart head;
    public ModelPart neck;
    public ModelPart body;
    public ModelPart backRightLeg;
    public ModelPart backLeftLeg;
    public ModelPart backMiddleRightLeg;
    public ModelPart backMiddleLeftLeg;
    public ModelPart frontMiddleRightLeg;
    public ModelPart frontMiddleLeftLeg;
    public ModelPart frontRightLeg;
    public ModelPart frontLeftLeg;

    public SpiderModel() {
        float var1 = 0.0F;
        byte var2 = 15;
        this.head = new ModelPart(32, 4);
        this.head.addBox(-4.0F, -4.0F, -8.0F, 8, 8, 8, var1);
        this.head.setPos(0.0F, 0 + var2, -3.0F);
        this.neck = new ModelPart(0, 0);
        this.neck.addBox(-3.0F, -3.0F, -3.0F, 6, 6, 6, var1);
        this.neck.setPos(0.0F, var2, 0.0F);
        this.body = new ModelPart(0, 12);
        this.body.addBox(-5.0F, -4.0F, -6.0F, 10, 8, 12, var1);
        this.body.setPos(0.0F, 0 + var2, 9.0F);
        this.backRightLeg = new ModelPart(18, 0);
        this.backRightLeg.addBox(-15.0F, -1.0F, -1.0F, 16, 2, 2, var1);
        this.backRightLeg.setPos(-4.0F, 0 + var2, 2.0F);
        this.backLeftLeg = new ModelPart(18, 0);
        this.backLeftLeg.addBox(-1.0F, -1.0F, -1.0F, 16, 2, 2, var1);
        this.backLeftLeg.setPos(4.0F, 0 + var2, 2.0F);
        this.backMiddleRightLeg = new ModelPart(18, 0);
        this.backMiddleRightLeg.addBox(-15.0F, -1.0F, -1.0F, 16, 2, 2, var1);
        this.backMiddleRightLeg.setPos(-4.0F, 0 + var2, 1.0F);
        this.backMiddleLeftLeg = new ModelPart(18, 0);
        this.backMiddleLeftLeg.addBox(-1.0F, -1.0F, -1.0F, 16, 2, 2, var1);
        this.backMiddleLeftLeg.setPos(4.0F, 0 + var2, 1.0F);
        this.frontMiddleRightLeg = new ModelPart(18, 0);
        this.frontMiddleRightLeg.addBox(-15.0F, -1.0F, -1.0F, 16, 2, 2, var1);
        this.frontMiddleRightLeg.setPos(-4.0F, 0 + var2, 0.0F);
        this.frontMiddleLeftLeg = new ModelPart(18, 0);
        this.frontMiddleLeftLeg.addBox(-1.0F, -1.0F, -1.0F, 16, 2, 2, var1);
        this.frontMiddleLeftLeg.setPos(4.0F, 0 + var2, 0.0F);
        this.frontRightLeg = new ModelPart(18, 0);
        this.frontRightLeg.addBox(-15.0F, -1.0F, -1.0F, 16, 2, 2, var1);
        this.frontRightLeg.setPos(-4.0F, 0 + var2, -1.0F);
        this.frontLeftLeg = new ModelPart(18, 0);
        this.frontLeftLeg.addBox(-1.0F, -1.0F, -1.0F, 16, 2, 2, var1);
        this.frontLeftLeg.setPos(4.0F, 0 + var2, -1.0F);
    }

    @Override
    public void render(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {
        this.setupAnimation(walkAnimationProgress, walkAnimationSpeed, bob, yaw, pitch, scale);
        this.head.render(scale);
        this.neck.render(scale);
        this.body.render(scale);
        this.backRightLeg.render(scale);
        this.backLeftLeg.render(scale);
        this.backMiddleRightLeg.render(scale);
        this.backMiddleLeftLeg.render(scale);
        this.frontMiddleRightLeg.render(scale);
        this.frontMiddleLeftLeg.render(scale);
        this.frontRightLeg.render(scale);
        this.frontLeftLeg.render(scale);
    }

    @Override
    public void setupAnimation(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {
        this.head.rotationY = yaw / (180.0F / (float) Math.PI);
        this.head.rotationX = pitch / (180.0F / (float) Math.PI);
        float var7 = (float) (Math.PI / 4);
        this.backRightLeg.rotationZ = -var7;
        this.backLeftLeg.rotationZ = var7;
        this.backMiddleRightLeg.rotationZ = -var7 * 0.74F;
        this.backMiddleLeftLeg.rotationZ = var7 * 0.74F;
        this.frontMiddleRightLeg.rotationZ = -var7 * 0.74F;
        this.frontMiddleLeftLeg.rotationZ = var7 * 0.74F;
        this.frontRightLeg.rotationZ = -var7;
        this.frontLeftLeg.rotationZ = var7;
        float var8 = -0.0F;
        float var9 = (float) (Math.PI / 8);
        this.backRightLeg.rotationY = var9 * 2.0F + var8;
        this.backLeftLeg.rotationY = -var9 * 2.0F - var8;
        this.backMiddleRightLeg.rotationY = var9 * 1.0F + var8;
        this.backMiddleLeftLeg.rotationY = -var9 * 1.0F - var8;
        this.frontMiddleRightLeg.rotationY = -var9 * 1.0F + var8;
        this.frontMiddleLeftLeg.rotationY = var9 * 1.0F - var8;
        this.frontRightLeg.rotationY = -var9 * 2.0F + var8;
        this.frontLeftLeg.rotationY = var9 * 2.0F - var8;
        float var10 =
                -(MathHelper.cos(walkAnimationProgress * 0.6662F * 2.0F + 0.0F) * 0.4F)
                        * walkAnimationSpeed;
        float var11 =
                -(MathHelper.cos(walkAnimationProgress * 0.6662F * 2.0F + (float) Math.PI) * 0.4F)
                        * walkAnimationSpeed;
        float var12 =
                -(MathHelper.cos(walkAnimationProgress * 0.6662F * 2.0F + (float) (Math.PI / 2))
                                * 0.4F)
                        * walkAnimationSpeed;
        float var13 =
                -(MathHelper.cos(
                                        walkAnimationProgress * 0.6662F * 2.0F
                                                + (float) (Math.PI * 3.0 / 2.0))
                                * 0.4F)
                        * walkAnimationSpeed;
        float var14 =
                Math.abs(MathHelper.sin(walkAnimationProgress * 0.6662F + 0.0F) * 0.4F)
                        * walkAnimationSpeed;
        float var15 =
                Math.abs(MathHelper.sin(walkAnimationProgress * 0.6662F + (float) Math.PI) * 0.4F)
                        * walkAnimationSpeed;
        float var16 =
                Math.abs(
                                MathHelper.sin(
                                                walkAnimationProgress * 0.6662F
                                                        + (float) (Math.PI / 2))
                                        * 0.4F)
                        * walkAnimationSpeed;
        float var17 =
                Math.abs(
                                MathHelper.sin(
                                                walkAnimationProgress * 0.6662F
                                                        + (float) (Math.PI * 3.0 / 2.0))
                                        * 0.4F)
                        * walkAnimationSpeed;
        this.backRightLeg.rotationY += var10;
        this.backLeftLeg.rotationY += -var10;
        this.backMiddleRightLeg.rotationY += var11;
        this.backMiddleLeftLeg.rotationY += -var11;
        this.frontMiddleRightLeg.rotationY += var12;
        this.frontMiddleLeftLeg.rotationY += -var12;
        this.frontRightLeg.rotationY += var13;
        this.frontLeftLeg.rotationY += -var13;
        this.backRightLeg.rotationZ += var14;
        this.backLeftLeg.rotationZ += -var14;
        this.backMiddleRightLeg.rotationZ += var15;
        this.backMiddleLeftLeg.rotationZ += -var15;
        this.frontMiddleRightLeg.rotationZ += var16;
        this.frontMiddleLeftLeg.rotationZ += -var16;
        this.frontRightLeg.rotationZ += var17;
        this.frontLeftLeg.rotationZ += -var17;
    }
}
