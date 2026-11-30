package net.minecraft.client.render.model.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.util.math.MathHelper;

public class CreeperModel extends Model {
    public ModelPart head;
    public ModelPart hat;
    public ModelPart body;
    public ModelPart rightBackLeg;
    public ModelPart leftBackleg;
    public ModelPart rightFrontLeg;
    public ModelPart leftFrontLeg;

    public CreeperModel() {
        float var1 = 0.0F;
        byte var2 = 4;
        this.head = new ModelPart(0, 0);
        this.head.addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8, var1);
        this.head.setPos(0.0F, var2, 0.0F);
        this.hat = new ModelPart(32, 0);
        this.hat.addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8, var1 + 0.5F);
        this.hat.setPos(0.0F, var2, 0.0F);
        this.body = new ModelPart(16, 16);
        this.body.addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4, var1);
        this.body.setPos(0.0F, var2, 0.0F);
        this.rightBackLeg = new ModelPart(0, 16);
        this.rightBackLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 6, 4, var1);
        this.rightBackLeg.setPos(-2.0F, 12 + var2, 4.0F);
        this.leftBackleg = new ModelPart(0, 16);
        this.leftBackleg.addBox(-2.0F, 0.0F, -2.0F, 4, 6, 4, var1);
        this.leftBackleg.setPos(2.0F, 12 + var2, 4.0F);
        this.rightFrontLeg = new ModelPart(0, 16);
        this.rightFrontLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 6, 4, var1);
        this.rightFrontLeg.setPos(-2.0F, 12 + var2, -4.0F);
        this.leftFrontLeg = new ModelPart(0, 16);
        this.leftFrontLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 6, 4, var1);
        this.leftFrontLeg.setPos(2.0F, 12 + var2, -4.0F);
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
        this.body.render(scale);
        this.rightBackLeg.render(scale);
        this.leftBackleg.render(scale);
        this.rightFrontLeg.render(scale);
        this.leftFrontLeg.render(scale);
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
        this.rightBackLeg.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F) * 1.4F * walkAnimationSpeed;
        this.leftBackleg.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F + (float) Math.PI)
                        * 1.4F
                        * walkAnimationSpeed;
        this.rightFrontLeg.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F + (float) Math.PI)
                        * 1.4F
                        * walkAnimationSpeed;
        this.leftFrontLeg.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F) * 1.4F * walkAnimationSpeed;
    }
}
