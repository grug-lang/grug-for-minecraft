package net.minecraft.client.render.model.entity;

import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.ModelPart;

public class MinecartModel extends Model {
    public ModelPart[] parts = new ModelPart[7];

    public MinecartModel() {
        this.parts[0] = new ModelPart(0, 10);
        this.parts[1] = new ModelPart(0, 0);
        this.parts[2] = new ModelPart(0, 0);
        this.parts[3] = new ModelPart(0, 0);
        this.parts[4] = new ModelPart(0, 0);
        this.parts[5] = new ModelPart(44, 10);
        byte var1 = 20;
        byte var2 = 8;
        byte var3 = 16;
        byte var4 = 4;
        this.parts[0].addBox(-var1 / 2, -var3 / 2, -1.0F, var1, var3, 2, 0.0F);
        this.parts[0].setPos(0.0F, 0 + var4, 0.0F);
        this.parts[5].addBox(-var1 / 2 + 1, -var3 / 2 + 1, -1.0F, var1 - 2, var3 - 2, 1, 0.0F);
        this.parts[5].setPos(0.0F, 0 + var4, 0.0F);
        this.parts[1].addBox(-var1 / 2 + 2, -var2 - 1, -1.0F, var1 - 4, var2, 2, 0.0F);
        this.parts[1].setPos(-var1 / 2 + 1, 0 + var4, 0.0F);
        this.parts[2].addBox(-var1 / 2 + 2, -var2 - 1, -1.0F, var1 - 4, var2, 2, 0.0F);
        this.parts[2].setPos(var1 / 2 - 1, 0 + var4, 0.0F);
        this.parts[3].addBox(-var1 / 2 + 2, -var2 - 1, -1.0F, var1 - 4, var2, 2, 0.0F);
        this.parts[3].setPos(0.0F, 0 + var4, -var3 / 2 + 1);
        this.parts[4].addBox(-var1 / 2 + 2, -var2 - 1, -1.0F, var1 - 4, var2, 2, 0.0F);
        this.parts[4].setPos(0.0F, 0 + var4, var3 / 2 - 1);
        this.parts[0].rotationX = (float) (Math.PI / 2);
        this.parts[1].rotationY = (float) (Math.PI * 3.0 / 2.0);
        this.parts[2].rotationY = (float) (Math.PI / 2);
        this.parts[3].rotationY = (float) Math.PI;
        this.parts[5].rotationX = (float) (-Math.PI / 2);
    }

    @Override
    public void render(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {
        this.parts[5].y = 4.0F - bob;

        for (int var7 = 0; var7 < 6; var7++) {
            this.parts[var7].render(scale);
        }
    }

    @Override
    public void setupAnimation(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {}
}
