package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.ArrayList;

public class FenceBlock extends Block {
    public FenceBlock(int id, int sprite) {
        super(id, sprite, Material.WOOD);
    }

    @Override
    public void addCollisions(World world, int x, int y, int z, Box shape, ArrayList collisions) {
        collisions.add(Box.fromPool(x, y, z, x + 1, y + 1.5, z + 1));
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        if (world.getBlock(x, y - 1, z) == this.id) {
            return false;
        } else {
            return !world.getMaterial(x, y - 1, z).isSolid()
                    ? false
                    : super.canBePlaced(world, x, y, z);
        }
    }

    @Override
    public boolean isSolid() {
        return false;
    }

    @Override
    public boolean isCube() {
        return false;
    }

    @Override
    public int getRenderType() {
        return 11;
    }
}
