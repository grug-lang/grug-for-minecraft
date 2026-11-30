package net.minecraft.block;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.material.Material;

import java.util.Random;

public class MobSpawnerBlock extends BlockWithBlockEntity {
    protected MobSpawnerBlock(int id, int sprite) {
        super(id, sprite, Material.STONE);
    }

    @Override
    protected BlockEntity createBlockEntity() {
        return new MobSpawnerBlockEntity();
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return 0;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 0;
    }

    @Override
    public boolean isSolid() {
        return false;
    }
}
