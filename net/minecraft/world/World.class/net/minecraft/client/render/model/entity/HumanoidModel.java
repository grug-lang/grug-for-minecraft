package net.minecraft.client.render.model.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.util.math.MathHelper;

public class HumanoidModel extends Model {
    public ModelPart head;
    public ModelPart hat;
    public ModelPart body;
    public ModelPart rightArm;
    public ModelPart leftArm;
    public ModelPart rightLeg;
    public ModelPart leftLeg;
    public boolean itemInLeftHand = false;
    public boolean itemInRightHand = false;
    public boolean sneaking = false;

    public HumanoidModel() {
        this(0.0F);
    }

    public HumanoidModel(float reduction) {
        this(reduction, 0.0F);
    }

    public HumanoidModel(float reduction, float pivotPoint) {
        this.head = new ModelPart(0, 0);
        this.head.addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8, reduction);
        this.head.setPos(0.0F, 0.0F + pivotPoint, 0.0F);
        this.hat = new ModelPart(32, 0);
        this.hat.addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8, reduction + 0.5F);
        this.hat.setPos(0.0F, 0.0F + pivotPoint, 0.0F);
        this.body = new ModelPart(16, 16);
        this.body.addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4, reduction);
        this.body.setPos(0.0F, 0.0F + pivotPoint, 0.0F);
        this.rightArm = new ModelPart(40, 16);
        this.rightArm.addBox(-3.0F, -2.0F, -2.0F, 4, 12, 4, reduction);
        this.rightArm.setPos(-5.0F, 2.0F + pivotPoint, 0.0F);
        this.leftArm = new ModelPart(40, 16);
        this.leftArm.flipped = true;
        this.leftArm.addBox(-1.0F, -2.0F, -2.0F, 4, 12, 4, reduction);
        this.leftArm.setPos(5.0F, 2.0F + pivotPoint, 0.0F);
        this.rightLeg = new ModelPart(0, 16);
        this.rightLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4, reduction);
        this.rightLeg.setPos(-2.0F, 12.0F + pivotPoint, 0.0F);
        this.leftLeg = new ModelPart(0, 16);
        this.leftLeg.flipped = true;
        this.leftLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4, reduction);
        this.leftLeg.setPos(2.0F, 12.0F + pivotPoint, 0.0F);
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
        this.rightArm.render(scale);
        this.leftArm.render(scale);
        this.rightLeg.render(scale);
        this.leftLeg.render(scale);
        this.hat.render(scale);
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
        this.hat.rotationY = this.head.rotationY;
        this.hat.rotationX = this.head.rotationX;
        this.rightArm.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F + (float) Math.PI)
                        * 2.0F
                        * walkAnimationSpeed
                        * 0.5F;
        this.leftArm.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F) * 2.0F * walkAnimationSpeed * 0.5F;
        this.rightArm.rotationZ = 0.0F;
        this.leftArm.rotationZ = 0.0F;
        this.rightLeg.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F) * 1.4F * walkAnimationSpeed;
        this.leftLeg.rotationX =
                MathHelper.cos(walkAnimationProgress * 0.6662F + (float) Math.PI)
                        * 1.4F
                        * walkAnimationSpeed;
        this.rightLeg.rotationY = 0.0F;
        this.leftLeg.rotationY = 0.0F;
        if (this.riding) {
            this.rightArm.rotationX += (float) (-Math.PI / 5);
            this.leftArm.rotationX += (float) (-Math.PI / 5);
            this.rightLeg.rotationX = (float) (-Math.PI * 2.0 / 5.0);
            this.leftLeg.rotationX = (float) (-Math.PI * 2.0 / 5.0);
            this.rightLeg.rotationY = (float) (Math.PI / 10);
            this.leftLeg.rotationY = (float) (-Math.PI / 10);
        }

        if (this.itemInLeftHand) {
            this.leftArm.rotationX = this.leftArm.rotationX * 0.5F - (float) (Math.PI / 10);
        }

        if (this.itemInRightHand) {
            this.rightArm.rotationX = this.rightArm.rotationX * 0.5F - (float) (Math.PI / 10);
        }

        this.rightArm.rotationY = 0.0F;
        this.leftArm.rotationY = 0.0F;
        if (this.attackAnimationProgress > -9990.0F) {
            float var7 = this.attackAnimationProgress;
            this.body.rotationY =
                    MathHelper.sin(MathHelper.sqrt(var7) * (float) Math.PI * 2.0F) * 0.2F;
            this.rightArm.z = MathHelper.sin(this.body.rotationY) * 5.0F;
            this.rightArm.x = -MathHelper.cos(this.body.rotationY) * 5.0F;
            this.leftArm.z = -MathHelper.sin(this.body.rotationY) * 5.0F;
            this.leftArm.x = MathHelper.cos(this.body.rotationY) * 5.0F;
            this.rightArm.rotationY = this.rightArm.rotationY + this.body.rotationY;
            this.leftArm.rotationY = this.leftArm.rotationY + this.body.rotationY;
            this.leftArm.rotationX = this.leftArm.rotationX + this.body.rotationY;
            var7 = 1.0F - this.attackAnimationProgress;
            var7 *= var7;
            var7 *= var7;
            var7 = 1.0F - var7;
            float var8 = MathHelper.sin(var7 * (float) Math.PI);
            float var9 =
                    MathHelper.sin(this.attackAnimationProgress * (float) Math.PI)
                            * -(this.head.rotationX - 0.7F)
                            * 0.75F;
            this.rightArm.rotationX = (float) (this.rightArm.rotationX - (var8 * 1.2 + var9));
            this.rightArm.rotationY = this.rightArm.rotationY + this.body.rotationY * 2.0F;
            this.rightArm.rotationZ =
                    MathHelper.sin(this.attackAnimationProgress * (float) Math.PI) * -0.4F;
        }

        if (this.sneaking) {
            this.body.rotationX = 0.5F;
            this.rightLeg.rotationX -= 0.0F;
            this.leftLeg.rotationX -= 0.0F;
            this.rightArm.rotationX += 0.4F;
            this.leftArm.rotationX += 0.4F;
            this.rightLeg.z = 4.0F;
            this.leftLeg.z = 4.0F;
            this.rightLeg.y = 9.0F;
            this.leftLeg.y = 9.0F;
            this.head.y = 1.0F;
        } else {
            this.body.rotationX = 0.0F;
            this.rightLeg.z = 0.0F;
            this.leftLeg.z = 0.0F;
            this.rightLeg.y = 12.0F;
            this.leftLeg.y = 12.0F;
            this.head.y = 0.0F;
        }

        this.rightArm.rotationZ =
                this.rightArm.rotationZ + (MathHelper.cos(bob * 0.09F) * 0.05F + 0.05F);
        this.leftArm.rotationZ =
                this.leftArm.rotationZ - (MathHelper.cos(bob * 0.09F) * 0.05F + 0.05F);
        this.rightArm.rotationX = this.rightArm.rotationX + MathHelper.sin(bob * 0.067F) * 0.05F;
        this.leftArm.rotationX = this.leftArm.rotationX - MathHelper.sin(bob * 0.067F) * 0.05F;
    }
}
