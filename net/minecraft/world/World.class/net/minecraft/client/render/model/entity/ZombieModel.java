package net.minecraft.client.render.model.entity;

import net.minecraft.util.math.MathHelper;

public class ZombieModel extends HumanoidModel {
    @Override
    public void setupAnimation(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {
        super.setupAnimation(walkAnimationProgress, walkAnimationSpeed, bob, yaw, pitch, scale);
        float var7 = MathHelper.sin(this.attackAnimationProgress * (float) Math.PI);
        float var8 =
                MathHelper.sin(
                        (1.0F
                                        - (1.0F - this.attackAnimationProgress)
                                                * (1.0F - this.attackAnimationProgress))
                                * (float) Math.PI);
        this.rightArm.rotationZ = 0.0F;
        this.leftArm.rotationZ = 0.0F;
        this.rightArm.rotationY = -(0.1F - var7 * 0.6F);
        this.leftArm.rotationY = 0.1F - var7 * 0.6F;
        this.rightArm.rotationX = (float) (-Math.PI / 2);
        this.leftArm.rotationX = (float) (-Math.PI / 2);
        this.rightArm.rotationX -= var7 * 1.2F - var8 * 0.4F;
        this.leftArm.rotationX -= var7 * 1.2F - var8 * 0.4F;
        this.rightArm.rotationZ =
                this.rightArm.rotationZ + (MathHelper.cos(bob * 0.09F) * 0.05F + 0.05F);
        this.leftArm.rotationZ =
                this.leftArm.rotationZ - (MathHelper.cos(bob * 0.09F) * 0.05F + 0.05F);
        this.rightArm.rotationX = this.rightArm.rotationX + MathHelper.sin(bob * 0.067F) * 0.05F;
        this.leftArm.rotationX = this.leftArm.rotationX - MathHelper.sin(bob * 0.067F) * 0.05F;
    }
}
