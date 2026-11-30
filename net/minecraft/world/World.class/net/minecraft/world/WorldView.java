package net.minecraft.world;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;

public interface WorldView {
    int getBlock(int x, int y, int z);

    BlockEntity getBlockEntity(int x, int y, int z);

    float getBrightness(int x, int y, int z);

    int getBlockMetadata(int x, int y, int z);

    Material getMaterial(int x, int y, int z);

    boolean isSolidBlock(int x, int y, int z);
}
