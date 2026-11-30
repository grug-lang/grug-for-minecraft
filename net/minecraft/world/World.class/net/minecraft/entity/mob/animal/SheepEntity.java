package net.minecraft.entity.mob.animal;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

public class SheepEntity extends AnimalEntity {
    public boolean sheared = false;

    public SheepEntity(World world) {
        super(world);
        this.texture = "/mob/sheep.png";
        this.setSize(0.9F, 1.3F);
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        if (!this.sheared && source instanceof MobEntity) {
            this.sheared = true;
            int var3 = 1 + this.random.nextInt(3);

            for (int var4 = 0; var4 < var3; var4++) {
                ItemEntity var5 = this.dropItem(Block.WOOL.id, 1, 1.0F);
                var5.velocityY = var5.velocityY + this.random.nextFloat() * 0.05F;
                var5.velocityX =
                        var5.velocityX + (this.random.nextFloat() - this.random.nextFloat()) * 0.1F;
                var5.velocityZ =
                        var5.velocityZ + (this.random.nextFloat() - this.random.nextFloat()) * 0.1F;
            }
        }

        return super.takeDamage(source, amount);
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        super.writeCustomNbt(nbt);
        nbt.putBoolean("Sheared", this.sheared);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        super.readCustomNbt(nbt);
        this.sheared = nbt.getBoolean("Sheared");
    }

    @Override
    protected String getAmbientSound() {
        return "mob.sheep";
    }

    @Override
    protected String getHurtSound() {
        return "mob.sheep";
    }

    @Override
    protected String getDeathSound() {
        return "mob.sheep";
    }
}
