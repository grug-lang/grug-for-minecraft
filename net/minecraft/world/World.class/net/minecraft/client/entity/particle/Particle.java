package net.minecraft.client.entity.particle;

import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class Particle extends Entity {
    protected int sprite;
    protected float offsetU;
    protected float offsetV;
    protected int age = 0;
    protected int lifetime = 0;
    protected float size;
    protected float gravity;
    protected float red;
    protected float green;
    protected float blue;
    public static double lerpCameraX;
    public static double lerpCameraY;
    public static double lerpCameraZ;

    public Particle(
            World world,
            double x,
            double y,
            double z,
            double velocityX,
            double velocityY,
            double velocityZ) {
        super(world);
        this.setSize(0.2F, 0.2F);
        this.eyeHeight = this.height / 2.0F;
        this.setPosition(x, y, z);
        this.red = this.green = this.blue = 1.0F;
        this.velocityX = velocityX + (float) (Math.random() * 2.0 - 1.0) * 0.4F;
        this.velocityY = velocityY + (float) (Math.random() * 2.0 - 1.0) * 0.4F;
        this.velocityZ = velocityZ + (float) (Math.random() * 2.0 - 1.0) * 0.4F;
        float var14 = (float) (Math.random() + Math.random() + 1.0) * 0.15F;
        float var15 =
                MathHelper.sqrt(
                        this.velocityX * this.velocityX
                                + this.velocityY * this.velocityY
                                + this.velocityZ * this.velocityZ);
        this.velocityX = this.velocityX / var15 * var14 * 0.4F;
        this.velocityY = this.velocityY / var15 * var14 * 0.4F + 0.1F;
        this.velocityZ = this.velocityZ / var15 * var14 * 0.4F;
        this.offsetU = this.random.nextFloat() * 3.0F;
        this.offsetV = this.random.nextFloat() * 3.0F;
        this.size = (this.random.nextFloat() * 0.5F + 0.5F) * 2.0F;
        this.lifetime = (int) (4.0F / (this.random.nextFloat() * 0.9F + 0.1F));
        this.age = 0;
        this.makesSteps = false;
    }

    public Particle multiplyVelocity(float value) {
        this.velocityX *= value;
        this.velocityY = (this.velocityY - 0.1F) * value + 0.1F;
        this.velocityZ *= value;
        return this;
    }

    public Particle multiplySize(float value) {
        this.setSize(0.2F * value, 0.2F * value);
        this.size *= value;
        return this;
    }

    @Override
    public void tick() {
        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;
        if (this.age++ >= this.lifetime) {
            this.remove();
        }

        this.velocityY = this.velocityY - 0.04 * this.gravity;
        this.move(this.velocityX, this.velocityY, this.velocityZ);
        this.velocityX *= 0.98F;
        this.velocityY *= 0.98F;
        this.velocityZ *= 0.98F;
        if (this.onGround) {
            this.velocityX *= 0.7F;
            this.velocityZ *= 0.7F;
        }
    }

    public void render(
            Tesselator tesselator,
            float tickDelta,
            float dx,
            float dy,
            float dz,
            float forwards,
            float sideways) {
        float var8 = this.sprite % 16 / 16.0F;
        float var9 = var8 + 0.0624375F;
        float var10 = this.sprite / 16 / 16.0F;
        float var11 = var10 + 0.0624375F;
        float var12 = 0.1F * this.size;
        float var13 = (float) (this.lastX + (this.x - this.lastX) * tickDelta - lerpCameraX);
        float var14 = (float) (this.lastY + (this.y - this.lastY) * tickDelta - lerpCameraY);
        float var15 = (float) (this.lastZ + (this.z - this.lastZ) * tickDelta - lerpCameraZ);
        float var16 = this.getBrightness(tickDelta);
        tesselator.color(this.red * var16, this.green * var16, this.blue * var16);
        tesselator.vertex(
                var13 - dx * var12 - forwards * var12,
                var14 - dy * var12,
                var15 - dz * var12 - sideways * var12,
                var8,
                var11);
        tesselator.vertex(
                var13 - dx * var12 + forwards * var12,
                var14 + dy * var12,
                var15 - dz * var12 + sideways * var12,
                var8,
                var10);
        tesselator.vertex(
                var13 + dx * var12 + forwards * var12,
                var14 + dy * var12,
                var15 + dz * var12 + sideways * var12,
                var9,
                var10);
        tesselator.vertex(
                var13 + dx * var12 - forwards * var12,
                var14 - dy * var12,
                var15 + dz * var12 - sideways * var12,
                var9,
                var11);
    }

    public int getAtlasType() {
        return 0;
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {}

    @Override
    public void readCustomNbt(NbtCompound nbt) {}
}
