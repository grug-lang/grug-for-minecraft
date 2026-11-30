package net.minecraft.client.entity.mob.player;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class RemoteClientPlayerEntity extends PlayerEntity {
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYaw;
    private double lerpPitch;
    float f_58709213 = 0.0F;

    public RemoteClientPlayerEntity(World world, String name) {
        super(world);
        this.name = name;
        this.eyeHeight = 0.0F;
        this.stepHeight = 0.0F;
        if (name != null && name.length() > 0) {
            this.skin = "http://www.minecraft.net/skin/" + name + ".png";
            System.out.println("Loading texture " + this.skin);
        }

        this.noClip = true;
        this.viewDistanceScaling = 10.0;
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        return true;
    }

    @Override
    public void lerpPositionAndAngles(
            double x, double y, double z, float yaw, float pitch, int steps) {
        this.eyeHeight = 0.0F;
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpYaw = yaw;
        this.lerpPitch = pitch;
        this.lerpSteps = steps;
    }

    @Override
    public void tick() {
        super.tick();
        this.lastWalkAnimationSpeed = this.walkAnimationSpeed;
        double var1 = this.x - this.lastX;
        double var3 = this.z - this.lastZ;
        float var5 = MathHelper.sqrt(var1 * var1 + var3 * var3) * 4.0F;
        if (var5 > 1.0F) {
            var5 = 1.0F;
        }

        this.walkAnimationSpeed = this.walkAnimationSpeed + (var5 - this.walkAnimationSpeed) * 0.4F;
        this.walkAnimationProgress = this.walkAnimationProgress + this.walkAnimationSpeed;
    }

    @Override
    public float getShadowHeightOffset() {
        return 0.0F;
    }

    @Override
    public void mobTick() {
        super.aiTick();
        if (this.lerpSteps > 0) {
            double var1 = this.x + (this.lerpX - this.x) / this.lerpSteps;
            double var3 = this.y + (this.lerpY - this.y) / this.lerpSteps;
            double var5 = this.z + (this.lerpZ - this.z) / this.lerpSteps;
            double var7 = this.lerpYaw - this.yaw;

            while (var7 < -180.0) {
                var7 += 360.0;
            }

            while (var7 >= 180.0) {
                var7 -= 360.0;
            }

            this.yaw = (float) (this.yaw + var7 / this.lerpSteps);
            this.pitch = (float) (this.pitch + (this.lerpPitch - this.pitch) / this.lerpSteps);
            this.lerpSteps--;
            this.setPosition(var1, var3, var5);
            this.setRotation(this.yaw, this.pitch);
        }

        this.lastBob = this.bob;
        float var9 =
                MathHelper.sqrt(this.velocityX * this.velocityX + this.velocityZ * this.velocityZ);
        float var2 = (float) Math.atan(-this.velocityY * 0.2F) * 15.0F;
        if (var9 > 0.1F) {
            var9 = 0.1F;
        }

        if (!this.onGround || this.health <= 0) {
            var9 = 0.0F;
        }

        if (this.onGround || this.health <= 0) {
            var2 = 0.0F;
        }

        this.bob = this.bob + (var9 - this.bob) * 0.4F;
        this.tilt = this.tilt + (var2 - this.tilt) * 0.8F;
    }
}
