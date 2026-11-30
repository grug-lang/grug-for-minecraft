package net.minecraft.entity.projectile;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

import java.util.List;

public class ArrowEntity extends Entity {
    private int blockX = -1;
    private int blockY = -1;
    private int blockZ = -1;
    private int block = 0;
    private boolean inGround = false;
    public int shake = 0;
    private MobEntity shooter;
    private int inBlockTicks;
    private int inAirTicks = 0;

    public ArrowEntity(World world) {
        super(world);
        this.setSize(0.5F, 0.5F);
    }

    public ArrowEntity(World world, MobEntity shooter) {
        super(world);
        this.shooter = shooter;
        this.setSize(0.5F, 0.5F);
        this.setPositionAndAngles(shooter.x, shooter.y, shooter.z, shooter.yaw, shooter.pitch);
        this.x = this.x - MathHelper.cos(this.yaw / 180.0F * (float) Math.PI) * 0.16F;
        this.y -= 0.1F;
        this.z = this.z - MathHelper.sin(this.yaw / 180.0F * (float) Math.PI) * 0.16F;
        this.setPosition(this.x, this.y, this.z);
        this.eyeHeight = 0.0F;
        this.velocityX =
                -MathHelper.sin(this.yaw / 180.0F * (float) Math.PI)
                        * MathHelper.cos(this.pitch / 180.0F * (float) Math.PI);
        this.velocityZ =
                MathHelper.cos(this.yaw / 180.0F * (float) Math.PI)
                        * MathHelper.cos(this.pitch / 180.0F * (float) Math.PI);
        this.velocityY = -MathHelper.sin(this.pitch / 180.0F * (float) Math.PI);
        this.shoot(this.velocityX, this.velocityY, this.velocityZ, 1.5F, 1.0F);
    }

    public void shoot(
            double velocityX, double velocityY, double velocityZ, float power, float variance) {
        float var9 =
                MathHelper.sqrt(
                        velocityX * velocityX + velocityY * velocityY + velocityZ * velocityZ);
        velocityX /= var9;
        velocityY /= var9;
        velocityZ /= var9;
        velocityX += this.random.nextGaussian() * 0.0075F * variance;
        velocityY += this.random.nextGaussian() * 0.0075F * variance;
        velocityZ += this.random.nextGaussian() * 0.0075F * variance;
        velocityX *= power;
        velocityY *= power;
        velocityZ *= power;
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;
        float var10 = MathHelper.sqrt(velocityX * velocityX + velocityZ * velocityZ);
        this.lastYaw =
                this.yaw = (float) (Math.atan2(velocityX, velocityZ) * 180.0 / (float) Math.PI);
        this.lastPitch =
                this.pitch = (float) (Math.atan2(velocityY, var10) * 180.0 / (float) Math.PI);
        this.inBlockTicks = 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.shake > 0) {
            this.shake--;
        }

        if (this.inGround) {
            int var1 = this.world.getBlock(this.blockX, this.blockY, this.blockZ);
            if (var1 == this.block) {
                this.inBlockTicks++;
                if (this.inBlockTicks == 1200) {
                    this.remove();
                }

                return;
            }

            this.inGround = false;
            this.velocityX = this.velocityX * (this.random.nextFloat() * 0.2F);
            this.velocityY = this.velocityY * (this.random.nextFloat() * 0.2F);
            this.velocityZ = this.velocityZ * (this.random.nextFloat() * 0.2F);
            this.inBlockTicks = 0;
            this.inAirTicks = 0;
        } else {
            this.inAirTicks++;
        }

        Vec3d var15 = Vec3d.fromPool(this.x, this.y, this.z);
        Vec3d var2 =
                Vec3d.fromPool(
                        this.x + this.velocityX, this.y + this.velocityY, this.z + this.velocityZ);
        HitResult var3 = this.world.rayTrace(var15, var2);
        var15 = Vec3d.fromPool(this.x, this.y, this.z);
        var2 =
                Vec3d.fromPool(
                        this.x + this.velocityX, this.y + this.velocityY, this.z + this.velocityZ);
        if (var3 != null) {
            var2 = Vec3d.fromPool(var3.facePos.x, var3.facePos.y, var3.facePos.z);
        }

        Entity var4 = null;
        List var5 =
                this.world.getEntities(
                        this,
                        this.shape
                                .expanded(this.velocityX, this.velocityY, this.velocityZ)
                                .grown(1.0, 1.0, 1.0));
        double var6 = 0.0;

        for (int var8 = 0; var8 < var5.size(); var8++) {
            Entity var9 = (Entity) var5.get(var8);
            if (var9.hasCollision() && (var9 != this.shooter || this.inAirTicks >= 5)) {
                float var10 = 0.3F;
                Box var11 = var9.shape.grown(var10, var10, var10);
                HitResult var12 = var11.clip(var15, var2);
                if (var12 != null) {
                    double var13 = var15.distanceTo(var12.facePos);
                    if (var13 < var6 || var6 == 0.0) {
                        var4 = var9;
                        var6 = var13;
                    }
                }
            }
        }

        if (var4 != null) {
            var3 = new HitResult(var4);
        }

        if (var3 != null) {
            if (var3.entity != null) {
                if (var3.entity.takeDamage(this.shooter, 4)) {
                    this.world.playSound(
                            this,
                            "random.drr",
                            1.0F,
                            1.2F / (this.random.nextFloat() * 0.2F + 0.9F));
                    this.remove();
                } else {
                    this.velocityX *= -0.1F;
                    this.velocityY *= -0.1F;
                    this.velocityZ *= -0.1F;
                    this.yaw += 180.0F;
                    this.lastYaw += 180.0F;
                    this.inAirTicks = 0;
                }
            } else {
                this.blockX = var3.x;
                this.blockY = var3.y;
                this.blockZ = var3.z;
                this.block = this.world.getBlock(this.blockX, this.blockY, this.blockZ);
                this.velocityX = (float) (var3.facePos.x - this.x);
                this.velocityY = (float) (var3.facePos.y - this.y);
                this.velocityZ = (float) (var3.facePos.z - this.z);
                float var18 =
                        MathHelper.sqrt(
                                this.velocityX * this.velocityX
                                        + this.velocityY * this.velocityY
                                        + this.velocityZ * this.velocityZ);
                this.x = this.x - this.velocityX / var18 * 0.05F;
                this.y = this.y - this.velocityY / var18 * 0.05F;
                this.z = this.z - this.velocityZ / var18 * 0.05F;
                this.world.playSound(
                        this, "random.drr", 1.0F, 1.2F / (this.random.nextFloat() * 0.2F + 0.9F));
                this.inGround = true;
                this.shake = 7;
            }
        }

        this.x = this.x + this.velocityX;
        this.y = this.y + this.velocityY;
        this.z = this.z + this.velocityZ;
        float var19 =
                MathHelper.sqrt(this.velocityX * this.velocityX + this.velocityZ * this.velocityZ);
        this.yaw = (float) (Math.atan2(this.velocityX, this.velocityZ) * 180.0 / (float) Math.PI);
        this.pitch = (float) (Math.atan2(this.velocityY, var19) * 180.0 / (float) Math.PI);

        while (this.pitch - this.lastPitch < -180.0F) {
            this.lastPitch -= 360.0F;
        }

        while (this.pitch - this.lastPitch >= 180.0F) {
            this.lastPitch += 360.0F;
        }

        while (this.yaw - this.lastYaw < -180.0F) {
            this.lastYaw -= 360.0F;
        }

        while (this.yaw - this.lastYaw >= 180.0F) {
            this.lastYaw += 360.0F;
        }

        this.pitch = this.lastPitch + (this.pitch - this.lastPitch) * 0.2F;
        this.yaw = this.lastYaw + (this.yaw - this.lastYaw) * 0.2F;
        float var20 = 0.99F;
        float var21 = 0.03F;
        if (this.checkWaterCollisions()) {
            for (int var22 = 0; var22 < 4; var22++) {
                float var23 = 0.25F;
                this.world.addParticle(
                        "bubble",
                        this.x - this.velocityX * var23,
                        this.y - this.velocityY * var23,
                        this.z - this.velocityZ * var23,
                        this.velocityX,
                        this.velocityY,
                        this.velocityZ);
            }

            var20 = 0.8F;
        }

        this.velocityX *= var20;
        this.velocityY *= var20;
        this.velocityZ *= var20;
        this.velocityY -= var21;
        this.setPosition(this.x, this.y, this.z);
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        nbt.putShort("xTile", (short) this.blockX);
        nbt.putShort("yTile", (short) this.blockY);
        nbt.putShort("zTile", (short) this.blockZ);
        nbt.putByte("inTile", (byte) this.block);
        nbt.putByte("shake", (byte) this.shake);
        nbt.putByte("inGround", (byte) (this.inGround ? 1 : 0));
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        this.blockX = nbt.getShort("xTile");
        this.blockY = nbt.getShort("yTile");
        this.blockZ = nbt.getShort("zTile");
        this.block = nbt.getByte("inTile") & 255;
        this.shake = nbt.getByte("shake") & 255;
        this.inGround = nbt.getByte("inGround") == 1;
    }

    @Override
    public void onPlayerCollision(PlayerEntity player) {
        if (this.inGround
                && this.shooter == player
                && this.shake <= 0
                && player.inventory.addItem(new ItemStack(Item.ARROW.id, 1))) {
            this.world.playSound(
                    this,
                    "random.pop",
                    0.2F,
                    ((this.random.nextFloat() - this.random.nextFloat()) * 0.7F + 1.0F) * 2.0F);
            player.pickUp(this, 1);
            this.remove();
        }
    }

    @Override
    public float getShadowHeightOffset() {
        return 0.0F;
    }
}
