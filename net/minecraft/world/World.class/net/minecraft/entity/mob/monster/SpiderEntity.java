package net.minecraft.entity.mob.monster;

import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class SpiderEntity extends MonsterEntity {
    public SpiderEntity(World world) {
        super(world);
        this.texture = "/mob/spider.png";
        this.setSize(1.4F, 0.9F);
        this.walkSpeed = 0.8F;
    }

    @Override
    public double getMountHeight() {
        return this.height * 0.75 - 0.5;
    }

    @Override
    protected Entity findTarget() {
        float var1 = this.getBrightness(1.0F);
        if (var1 < 0.5F) {
            double var2 = 16.0;
            return this.world.getNearestPlayer(this, var2);
        } else {
            return null;
        }
    }

    @Override
    protected String getAmbientSound() {
        return "mob.spider";
    }

    @Override
    protected String getHurtSound() {
        return "mob.spider";
    }

    @Override
    protected String getDeathSound() {
        return "mob.spiderdeath";
    }

    @Override
    protected void targetInSight(Entity target, float distance) {
        float var3 = this.getBrightness(1.0F);
        if (var3 > 0.5F && this.random.nextInt(100) == 0) {
            this.walkTarget = null;
        } else {
            if (!(distance > 2.0F) || !(distance < 6.0F) || this.random.nextInt(10) != 0) {
                super.targetInSight(target, distance);
            } else if (this.onGround) {
                double var4 = target.x - this.x;
                double var6 = target.z - this.z;
                float var8 = MathHelper.sqrt(var4 * var4 + var6 * var6);
                this.velocityX = var4 / var8 * 0.5 * 0.8F + this.velocityX * 0.2F;
                this.velocityZ = var6 / var8 * 0.5 * 0.8F + this.velocityZ * 0.2F;
                this.velocityY = 0.4F;
            }
        }
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        super.writeCustomNbt(nbt);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        super.readCustomNbt(nbt);
    }

    @Override
    protected int getDropItem() {
        return Item.STRING.id;
    }
}
