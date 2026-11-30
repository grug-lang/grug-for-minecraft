package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class StoneSlabBlock extends Block {
    private boolean doubleSlab;

    public StoneSlabBlock(int id, boolean doubleSlab) {
        super(id, 6, Material.STONE);
        this.doubleSlab = doubleSlab;
        if (!doubleSlab) {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
        }

        this.setOpacity(255);
    }

    @Override
    public int getSprite(int face) {
        return face <= 1 ? 6 : 5;
    }

    @Override
    public boolean isSolid() {
        return this.doubleSlab;
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        if (this == Block.STONE_SLAB) {
            ;
        }
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        if (this != Block.STONE_SLAB) {
            super.onAdded(world, x, y, z);
        }

        int var5 = world.getBlock(x, y - 1, z);
        if (var5 == STONE_SLAB.id) {
            world.setBlock(x, y, z, 0);
            world.setBlock(x, y - 1, z, Block.DOUBLE_STONE_SLAB.id);
        }
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.STONE_SLAB.id;
    }

    @Override
    public boolean isCube() {
        return this.doubleSlab;
    }

    @Override
    public boolean shouldRenderFace(WorldView world, int x, int y, int z, int face) {
        if (this != Block.STONE_SLAB) {
            super.shouldRenderFace(world, x, y, z, face);
        }

        if (face == 1) {
            return true;
        } else if (!super.shouldRenderFace(world, x, y, z, face)) {
            return false;
        } else {
            return face == 0 ? true : world.getBlock(x, y, z) != this.id;
        }
    }
}
