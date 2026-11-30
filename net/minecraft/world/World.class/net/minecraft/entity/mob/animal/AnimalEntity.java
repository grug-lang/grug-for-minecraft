package net.minecraft.entity.mob.animal;

import net.minecraft.block.Block;
import net.minecraft.entity.mob.PathFinderMobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public abstract class AnimalEntity extends PathFinderMobEntity {
    public AnimalEntity(World world) {
        super(world);
    }

    @Override
    protected float getPathfindingFavor(int x, int y, int z) {
        return this.world.getBlock(x, y - 1, z) == Block.GRASS.id
                ? 10.0F
                : this.world.getBrightness(x, y, z) - 0.5F;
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
        return this.world.getBlock(var1, var2 - 1, var3) == Block.GRASS.id
                && this.world.getRawBrightness(var1, var2, var3) > 8
                && super.canSpawn();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 120;
    }
}
