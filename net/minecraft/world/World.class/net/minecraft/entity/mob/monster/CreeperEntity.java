package net.minecraft.entity.mob.monster;

import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

public class CreeperEntity extends MonsterEntity {
    int fuse;
    int lastFuse;
    int fuseDuration = 30;
    int fuseCooldown = -1;

    public CreeperEntity(World world) {
        super(world);
        this.texture = "/mob/creeper.png";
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
    protected void aiTick() {
        this.lastFuse = this.fuse;
        if (this.fuse > 0 && this.fuseCooldown < 0) {
            this.fuse--;
        }

        if (this.fuseCooldown >= 0) {
            this.fuseCooldown = 2;
        }

        super.aiTick();
        if (this.fuseCooldown != 1) {
            this.fuseCooldown = -1;
        }
    }

    @Override
    protected String getHurtSound() {
        return "mob.creeper";
    }

    @Override
    protected String getDeathSound() {
        return "mob.creeperdeath";
    }

    @Override
    public void die(Entity killer) {
        super.die(killer);
        if (killer instanceof SkeletonEntity) {
            this.dropItem(Item.RECORD_13.id + this.random.nextInt(2), 1);
        }
    }

    @Override
    protected void targetInSight(Entity target, float distance) {
        if (this.fuseCooldown <= 0 && distance < 3.0F || this.fuseCooldown > 0 && distance < 7.0F) {
            if (this.fuse == 0) {
                this.world.playSound(this, "random.fuse", 1.0F, 0.5F);
            }

            this.fuseCooldown = 1;
            this.fuse++;
            if (this.fuse == this.fuseDuration) {
                this.world.explode(this, this.x, this.y, this.z, 3.0F);
                this.remove();
            }

            this.stoppedMoving = true;
        }
    }

    public float getFuse(float tickDelta) {
        return (this.lastFuse + (this.fuse - this.lastFuse) * tickDelta) / (this.fuseDuration - 2);
    }

    @Override
    protected int getDropItem() {
        return Item.GUNPOWDER.id;
    }
}
