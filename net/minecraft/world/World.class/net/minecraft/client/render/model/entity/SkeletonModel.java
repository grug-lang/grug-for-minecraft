package net.minecraft.client.render.model.entity;

import net.minecraft.client.render.model.ModelPart;

public class SkeletonModel extends ZombieModel {
    public SkeletonModel() {
        float var1 = 0.0F;
        this.rightArm = new ModelPart(40, 16);
        this.rightArm.addBox(-1.0F, -2.0F, -1.0F, 2, 12, 2, var1);
        this.rightArm.setPos(-5.0F, 2.0F, 0.0F);
        this.leftArm = new ModelPart(40, 16);
        this.leftArm.flipped = true;
        this.leftArm.addBox(-1.0F, -2.0F, -1.0F, 2, 12, 2, var1);
        this.leftArm.setPos(5.0F, 2.0F, 0.0F);
        this.rightLeg = new ModelPart(0, 16);
        this.rightLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 12, 2, var1);
        this.rightLeg.setPos(-2.0F, 12.0F, 0.0F);
        this.leftLeg = new ModelPart(0, 16);
        this.leftLeg.flipped = true;
        this.leftLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 12, 2, var1);
        this.leftLeg.setPos(2.0F, 12.0F, 0.0F);
    }
}
