package net.minecraft.entity.mob.monster;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.PathFinderMobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

public class MonsterEntity extends PathFinderMobEntity implements Monster {
    protected int attackDamage = 2;

    public MonsterEntity(World world) {
        super(world);
        this.health = 20;
    }

    @Override
    public void mobTick() {
        float var1 = this.getBrightness(1.0F);
        if (var1 > 0.5F) {
            this.farFromPlayerTicks += 2;
        }

        super.mobTick();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.world.difficulty == 0) {
            this.remove();
        }
    }

    @Override
    protected Entity findTarget() {
        PlayerEntity var1 = this.world.getNearestPlayer(this, 16.0);
        return var1 != null && this.canSee(var1) ? var1 : null;
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        if (super.takeDamage(source, amount)) {
            if (this.rider != source && this.vehicle != source) {
                if (source != this) {
                    this.walkTarget = source;
                }

                return true;
            } else {
                return true;
            }
        } else {
            return false;
        }
    }

    @Override
    protected void targetInSight(Entity target, float distance) {
        if (distance < 2.5
                && target.shape.maxY > this.shape.minY
                && target.shape.minY < this.shape.maxY) {
            this.attackTimer = 20;
            target.takeDamage(this, this.attackDamage);
        }
    }

    @Override
    protected float getPathfindingFavor(int x, int y, int z) {
        return 0.5F - this.world.getBrightness(x, y, z);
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
    public boolean canSpawn() {
        int var1 = MathHelper.floor(this.x);
        int var2 = MathHelper.floor(this.shape.minY);
        int var3 = MathHelper.floor(this.z);
        if (this.world.getLight(LightType.SKY, var1, var2, var3) > this.random.nextInt(32)) {
            return false;
        } else {
            int var4 = this.world.getRawBrightness(var1, var2, var3);
            return var4 <= this.random.nextInt(8) && super.canSpawn();
        }
    }
}
