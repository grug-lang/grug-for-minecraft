package net.minecraft.client.render.model.entity;

import net.minecraft.client.render.model.ModelPart;

public class CowModel extends QuadrupedModel {
    ModelPart udder;
    ModelPart leftHorn;
    ModelPart rightHorn;

    public CowModel() {
        super(12, 0.0F);
        this.head = new ModelPart(0, 0);
        this.head.addBox(-4.0F, -4.0F, -6.0F, 8, 8, 6, 0.0F);
        this.head.setPos(0.0F, 4.0F, -8.0F);
        this.leftHorn = new ModelPart(22, 0);
        this.leftHorn.addBox(-5.0F, -5.0F, -4.0F, 1, 3, 1, 0.0F);
        this.leftHorn.setPos(0.0F, 3.0F, -7.0F);
        this.rightHorn = new ModelPart(22, 0);
        this.rightHorn.addBox(4.0F, -5.0F, -4.0F, 1, 3, 1, 0.0F);
        this.rightHorn.setPos(0.0F, 3.0F, -7.0F);
        this.udder = new ModelPart(52, 0);
        this.udder.addBox(-2.0F, -3.0F, 0.0F, 4, 6, 2, 0.0F);
        this.udder.setPos(0.0F, 14.0F, 6.0F);
        this.udder.rotationX = (float) (Math.PI / 2);
        this.body = new ModelPart(18, 4);
        this.body.addBox(-6.0F, -10.0F, -7.0F, 12, 18, 10, 0.0F);
        this.body.setPos(0.0F, 5.0F, 2.0F);
        this.backRightLeg.x--;
        this.backLeftLeg.x++;
        this.backRightLeg.z += 0.0F;
        this.backLeftLeg.z += 0.0F;
        this.frontRightLeg.x--;
        this.frontLeftLeg.x++;
        this.frontRightLeg.z--;
        this.frontLeftLeg.z--;
    }

    @Override
    public void render(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {
        super.render(walkAnimationProgress, walkAnimationSpeed, bob, yaw, pitch, scale);
        this.leftHorn.render(scale);
        this.rightHorn.render(scale);
        this.udder.render(scale);
    }

    @Override
    public void setupAnimation(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {
        super.setupAnimation(walkAnimationProgress, walkAnimationSpeed, bob, yaw, pitch, scale);
        this.leftHorn.rotationY = this.head.rotationY;
        this.leftHorn.rotationX = this.head.rotationX;
        this.rightHorn.rotationY = this.head.rotationY;
        this.rightHorn.rotationX = this.head.rotationX;
    }
}
