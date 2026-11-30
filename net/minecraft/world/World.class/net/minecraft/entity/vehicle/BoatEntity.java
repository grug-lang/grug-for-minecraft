package net.minecraft.entity.vehicle;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.List;

public class BoatEntity extends Entity {
    public int damage = 0;
    public int damagedTimer = 0;
    public int damagedSwingDir = 1;

    public BoatEntity(World world) {
        super(world);
        this.blocksBuilding = true;
        this.setSize(1.5F, 0.6F);
        this.eyeHeight = this.height / 2.0F;
        this.makesSteps = false;
    }

    @Override
    public Box getCollisionAgainstShape(Entity other) {
        return other.shape;
    }

    @Override
    public Box getCollisionShape() {
        return this.shape;
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    public BoatEntity(World world, double x, double y, double z) {
        this(world);
        this.setPosition(x, y + this.eyeHeight, z);
        this.velocityX = 0.0;
        this.velocityY = 0.0;
        this.velocityZ = 0.0;
        this.lastX = x;
        this.lastY = y;
        this.lastZ = z;
    }

    @Override
    public double getMountHeight() {
        return this.height * 0.0 - 0.3F;
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        this.damagedSwingDir = -this.damagedSwingDir;
        this.damagedTimer = 10;
        this.damage += amount * 10;
        if (this.damage > 40) {
            for (int var3 = 0; var3 < 3; var3++) {
                this.dropItem(Block.PLANKS.id, 1, 0.0F);
            }

            for (int var4 = 0; var4 < 2; var4++) {
                this.dropItem(Item.STICK.id, 1, 0.0F);
            }

            this.remove();
        }

        return true;
    }

    @Override
    public boolean hasCollision() {
        return !this.removed;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.damagedTimer > 0) {
            this.damagedTimer--;
        }

        if (this.damage > 0) {
            this.damage--;
        }

        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;
        byte var1 = 5;
        double var2 = 0.0;

        for (int var4 = 0; var4 < var1; var4++) {
            double var5 =
                    this.shape.minY
                            + (this.shape.maxY - this.shape.minY) * (var4 + 0) / var1
                            - 0.125;
            double var7 =
                    this.shape.minY
                            + (this.shape.maxY - this.shape.minY) * (var4 + 1) / var1
                            - 0.125;
            Box var9 =
                    Box.fromPool(
                            this.shape.minX,
                            var5,
                            this.shape.minZ,
                            this.shape.maxX,
                            var7,
                            this.shape.maxZ);
            if (this.world.containsLiquid(var9, Material.WATER)) {
                var2 += 1.0 / var1;
            }
        }

        double var23 = var2 * 2.0 - 1.0;
        this.velocityY += 0.04F * var23;
        if (this.rider != null) {
            this.velocityX = this.velocityX + this.rider.velocityX * 0.2;
            this.velocityZ = this.velocityZ + this.rider.velocityZ * 0.2;
        }

        double var6 = 0.4;
        if (this.velocityX < -var6) {
            this.velocityX = -var6;
        }

        if (this.velocityX > var6) {
            this.velocityX = var6;
        }

        if (this.velocityZ < -var6) {
            this.velocityZ = -var6;
        }

        if (this.velocityZ > var6) {
            this.velocityZ = var6;
        }

        if (this.onGround) {
            this.velocityX *= 0.5;
            this.velocityY *= 0.5;
            this.velocityZ *= 0.5;
        }

        this.move(this.velocityX, this.velocityY, this.velocityZ);
        double var8 = Math.sqrt(this.velocityX * this.velocityX + this.velocityZ * this.velocityZ);
        if (var8 > 0.15) {
            double var10 = Math.cos(this.yaw * Math.PI / 180.0);
            double var12 = Math.sin(this.yaw * Math.PI / 180.0);

            for (int var14 = 0; var14 < 1.0 + var8 * 60.0; var14++) {
                double var15 = this.random.nextFloat() * 2.0F - 1.0F;
                double var17 = (this.random.nextInt(2) * 2 - 1) * 0.7;
                if (this.random.nextBoolean()) {
                    double var19 = this.x - var10 * var15 * 0.8 + var12 * var17;
                    double var21 = this.z - var12 * var15 * 0.8 - var10 * var17;
                    this.world.addParticle(
                            "splash",
                            var19,
                            this.y - 0.125,
                            var21,
                            this.velocityX,
                            this.velocityY,
                            this.velocityZ);
                } else {
                    double var29 = this.x + var10 + var12 * var15 * 0.7;
                    double var31 = this.z + var12 - var10 * var15 * 0.7;
                    this.world.addParticle(
                            "splash",
                            var29,
                            this.y - 0.125,
                            var31,
                            this.velocityX,
                            this.velocityY,
                            this.velocityZ);
                }
            }
        }

        if (this.collidingHorizontally && var8 > 0.15) {
            this.remove();

            for (int var24 = 0; var24 < 3; var24++) {
                this.dropItem(Block.PLANKS.id, 1, 0.0F);
            }

            for (int var25 = 0; var25 < 2; var25++) {
                this.dropItem(Item.STICK.id, 1, 0.0F);
            }
        } else {
            this.velocityX *= 0.99F;
            this.velocityY *= 0.95F;
            this.velocityZ *= 0.99F;
        }

        this.pitch = 0.0F;
        double var26 = this.yaw;
        double var27 = this.lastX - this.x;
        double var28 = this.lastZ - this.z;
        if (var27 * var27 + var28 * var28 > 0.001) {
            var26 = (float) (Math.atan2(var28, var27) * 180.0 / Math.PI);
        }

        double var16 = var26 - this.yaw;

        while (var16 >= 180.0) {
            var16 -= 360.0;
        }

        while (var16 < -180.0) {
            var16 += 360.0;
        }

        if (var16 > 20.0) {
            var16 = 20.0;
        }

        if (var16 < -20.0) {
            var16 = -20.0;
        }

        this.yaw = (float) (this.yaw + var16);
        this.setRotation(this.yaw, this.pitch);
        List var18 = this.world.getEntities(this, this.shape.grown(0.2F, 0.0, 0.2F));
        if (var18 != null && var18.size() > 0) {
            for (int var30 = 0; var30 < var18.size(); var30++) {
                Entity var20 = (Entity) var18.get(var30);
                if (var20 != this.rider && var20.isPushable() && var20 instanceof BoatEntity) {
                    var20.push(this);
                }
            }
        }

        if (this.rider != null && this.rider.removed) {
            this.rider = null;
        }
    }

    @Override
    protected void updateRiderPositon() {
        double var1 = Math.cos(this.yaw * Math.PI / 180.0) * 0.4;
        double var3 = Math.sin(this.yaw * Math.PI / 180.0) * 0.4;
        this.rider.setPosition(
                this.x + var1,
                this.y + this.getMountHeight() + this.rider.getRideHeight(),
                this.z + var3);
    }

    @Override
    protected void writeCustomNbt(NbtCompound nbt) {}

    @Override
    protected void readCustomNbt(NbtCompound nbt) {}

    @Override
    public float getShadowHeightOffset() {
        return 0.0F;
    }

    @Override
    public boolean interact(PlayerEntity player) {
        player.startRiding(this);
        return true;
    }
}
