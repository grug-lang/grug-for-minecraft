package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.world.WorldView;

public class TranslucentBlock extends Block {
    protected boolean culling;

    protected TranslucentBlock(int id, int sprite, Material material, boolean culling) {
        super(id, sprite, material);
        this.culling = culling;
    }

    @Override
    public boolean isSolid() {
        return false;
    }

    @Override
    public boolean shouldRenderFace(WorldView world, int x, int y, int z, int face) {
        int var6 = world.getBlock(x, y, z);
        return !this.culling && var6 == this.id
                ? false
                : super.shouldRenderFace(world, x, y, z, face);
    }
}
