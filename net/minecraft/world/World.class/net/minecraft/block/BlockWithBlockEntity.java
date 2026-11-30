package net.minecraft.block;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

public abstract class BlockWithBlockEntity extends Block {
    protected BlockWithBlockEntity(int i, Material material) {
        super(i, material);
        HAS_BLOCK_ENTITY[i] = true;
    }

    protected BlockWithBlockEntity(int i, int j, Material material) {
        super(i, j, material);
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        super.onAdded(world, x, y, z);
        world.setBlockEntity(x, y, z, this.createBlockEntity());
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        super.onRemoved(world, x, y, z);
        world.removeBlockEntity(x, y, z);
    }

    protected abstract BlockEntity createBlockEntity();
}
