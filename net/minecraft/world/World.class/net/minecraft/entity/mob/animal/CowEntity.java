package net.minecraft.entity.mob.animal;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

public class CowEntity extends AnimalEntity {
    public boolean f_12501010 = false;

    public CowEntity(World world) {
        super(world);
        this.texture = "/mob/cow.png";
        this.setSize(0.9F, 1.3F);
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
    protected String getAmbientSound() {
        return "mob.cow";
    }

    @Override
    protected String getHurtSound() {
        return "mob.cowhurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.cowhurt";
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    @Override
    protected int getDropItem() {
        return Item.LEATHER.id;
    }

    @Override
    public boolean interact(PlayerEntity player) {
        ItemStack var2 = player.inventory.getSelectedItem();
        if (var2 != null && var2.id == Item.BUCKET.id) {
            player.inventory.setItem(
                    player.inventory.selectedSlot, new ItemStack(Item.MILK_BUCKET));
            return true;
        } else {
            return false;
        }
    }
}
