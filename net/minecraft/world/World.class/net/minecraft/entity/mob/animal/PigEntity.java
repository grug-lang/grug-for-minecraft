package net.minecraft.entity.mob.animal;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

public class PigEntity extends AnimalEntity {
    public boolean saddled = false;

    public PigEntity(World world) {
        super(world);
        this.texture = "/mob/pig.png";
        this.setSize(0.9F, 0.9F);
        this.saddled = false;
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        super.writeCustomNbt(nbt);
        nbt.putBoolean("Saddle", this.saddled);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        super.readCustomNbt(nbt);
        this.saddled = nbt.getBoolean("Saddle");
    }

    @Override
    protected String getAmbientSound() {
        return "mob.pig";
    }

    @Override
    protected String getHurtSound() {
        return "mob.pig";
    }

    @Override
    protected String getDeathSound() {
        return "mob.pigdeath";
    }

    @Override
    public boolean interact(PlayerEntity player) {
        if (this.saddled) {
            player.startRiding(this);
            return true;
        } else {
            return false;
        }
    }

    @Override
    protected int getDropItem() {
        return Item.PORKCHOP.id;
    }
}
