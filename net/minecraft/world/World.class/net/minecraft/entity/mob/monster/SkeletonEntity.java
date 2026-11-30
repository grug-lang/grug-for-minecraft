package net.minecraft.entity.mob.monster;

import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class SkeletonEntity extends MonsterEntity {
    public SkeletonEntity(World world) {
        super(world);
        this.texture = "/mob/skeleton.png";
    }

    @Override
    protected String getAmbientSound() {
        return "mob.skeleton";
    }

    @Override
    protected String getHurtSound() {
        return "mob.skeletonhurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.skeletonhurt";
    }

    @Override
    public void mobTick() {
        if (this.world.isSunny()) {
            float var1 = this.getBrightness(1.0F);
            if (var1 > 0.5F
                    && this.world.hasSkyAccess(
                            MathHelper.floor(this.x),
                            MathHelper.floor(this.y),
                            MathHelper.floor(this.z))
                    && this.random.nextFloat() * 30.0F < (var1 - 0.4F) * 2.0F) {
                this.onFireTimer = 300;
            }
        }

        super.mobTick();
    }

    @Override
    protected void targetInSight(Entity target, float distance) {
        if (distance < 10.0F) {
            double var3 = target.x - this.x;
            double var5 = target.z - this.z;
            if (this.attackTimer == 0) {
                ArrowEntity var7 = new ArrowEntity(this.world, this);
                var7.y++;
                double var8 = target.y - 0.2F - var7.y;
                float var10 = MathHelper.sqrt(var3 * var3 + var5 * var5) * 0.2F;
                this.world.playSound(
                        this, "random.bow", 1.0F, 1.0F / (this.random.nextFloat() * 0.4F + 0.8F));
                this.world.addEntity(var7);
                var7.shoot(var3, var8 + var10, var5, 0.6F, 12.0F);
                this.attackTimer = 30;
            }

            this.yaw = (float) (Math.atan2(var5, var3) * 180.0 / (float) Math.PI) - 90.0F;
            this.stoppedMoving = true;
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
        return Item.ARROW.id;
    }
}
