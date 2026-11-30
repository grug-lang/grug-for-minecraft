package net.minecraft.entity.mob.animal;

import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

public class ChickenEntity extends AnimalEntity {
    public boolean sheared = false;
    public float flapProgress = 0.0F;
    public float flapSpeed = 0.0F;
    public float lastFlapSpeed;
    public float lastFlapProgress;
    public float flapping = 1.0F;
    public int layEggCooldown;

    public ChickenEntity(World world) {
        super(world);
        this.texture = "/mob/chicken.png";
        this.setSize(0.3F, 0.4F);
        this.health = 4;
        this.layEggCooldown = this.random.nextInt(6000) + 6000;
    }

    @Override
    public void mobTick() {
        super.mobTick();
        this.lastFlapProgress = this.flapProgress;
        this.lastFlapSpeed = this.flapSpeed;
        this.flapSpeed = (float) (this.flapSpeed + (this.onGround ? -1 : 4) * 0.3);
        if (this.flapSpeed < 0.0F) {
            this.flapSpeed = 0.0F;
        }

        if (this.flapSpeed > 1.0F) {
            this.flapSpeed = 1.0F;
        }

        if (!this.onGround && this.flapping < 1.0F) {
            this.flapping = 1.0F;
        }

        this.flapping = (float) (this.flapping * 0.9);
        if (!this.onGround && this.velocityY < 0.0) {
            this.velocityY *= 0.6;
        }

        this.flapProgress = this.flapProgress + this.flapping * 2.0F;
        if (!this.world.isMultiplayer && --this.layEggCooldown <= 0) {
            this.world.playSound(
                    this,
                    "mob.chickenplop",
                    1.0F,
                    (this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F);
            this.dropItem(Item.EGG.id, 1);
            this.layEggCooldown = this.random.nextInt(6000) + 6000;
        }
    }

    @Override
    protected void takeFallDamage(float distance) {}

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        super.writeCustomNbt(nbt);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        super.readCustomNbt(nbt);
    }

    @Override
    protected String getAmbientSound() {
        return "mob.chicken";
    }

    @Override
    protected String getHurtSound() {
        return "mob.chickenhurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.chickenhurt";
    }

    @Override
    protected int getDropItem() {
        return Item.FEATHER.id;
    }
}
