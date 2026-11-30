package net.minecraft.client.render.model.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.util.math.MathHelper;

public class ChickenModel extends Model {
    public ModelPart head;
    public ModelPart body;
    public ModelPart rightLeg;
    public ModelPart leftLeg;
    public ModelPart rightWing;
    public ModelPart leftWing;
    public ModelPart beak;
    public ModelPart waddle;

    public ChickenModel() {
        byte var1 = 16;
        this.head = new ModelPart(0, 0);
        this.head.addBox(-2.0F, -6.0F, -2.0F, 4, 6, 3, 0.0F);
        this.head.setPos(0.0F, -1 + var1, -4.0F);
        this.beak = new ModelPart(14, 0);
        this.beak.addBox(-2.0F, -4.0F, -4.0F, 4, 2, 2, 0.0F);
        this.beak.setPos(0.0F, -1 + var1, -4.0F);
        this.waddle = new ModelPart(14, 4);
        this.waddle.addBox(-1.0F, -2.0F, -3.0F, 2, 2, 2, 0.0F);
        this.waddle.setPos(0.0F, -1 + var1, -4.0F);
        this.body = new ModelPart(0, 9);
        this.body.addBox(-3.0F, -4.0F, -3.0F, 6, 8, 6, 0.0F);
        this.body.setPos(0.0F, 0 + var1, 0.0F);
        this.rightLeg = new ModelPart(26, 0);
        this.rightLeg.addBox(-1.0F, 0.0F, -3.0F, 3, 5, 3);
        this.rightLeg.setPos(-2.0F, 3 + var1, 1.0F);
        this.leftLeg = new ModelPart(26, 0);
        this.leftLeg.addBox(-1.0F, 0.0F, -3.0F, 3, 5, 3);
        this.leftLeg.setPos(1.0F, 3 + var1, 1.0F);
        this.rightWing = new ModelPart(24, 13);
        this.rightWing.addBox(0.0F, 0.0F, -3.0F, 1, 4, 6);
        this.rightWing.setPos(-4.0F, -3 + var1, 0.0F);
        this.leftWing = new ModelPart(24, 13);
        this.leftWing.addBox(-1.0F, 0.0F, -3.0F, 1, 4, 6);
        this.leftWing.setPos(4.0F, -3 + var1, 0.0F);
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
        this.beak.render(scale);
        this.waddle.render(scale);
        this.body.render(scale);
        this.rightLeg.render(scale);
        this.leftLeg.render(scale);
        this.rightWing.render(scale);
        this.leftWing.render(scale);
    }

    @Override
    public void setupAnimation(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {
        this.head.rotationX = -(pitch / (180.0F / (float) Math.PI));
        this.head.rotationY = yaw / (180.0F / (float) Math.PI);
        this.beak.rotationX = this.head.rotationX;
        this.beak.rotationY = this.head.rotationY;
        this.waddle.rotationX = this.head.rotationX;
        this.waddle.rotationY = this.head.rotationY;
        this.body.rotationX = (float) (Math.PI / 2);
        this.rightLeg.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F) * 1.4F * walkAnimationSpeed;
        this.leftLeg.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F + (float) Math.PI)
                        * 1.4F
                        * walkAnimationSpeed;
        this.rightWing.rotationZ = bob;
        this.leftWing.rotationZ = -bob;
    }
}
