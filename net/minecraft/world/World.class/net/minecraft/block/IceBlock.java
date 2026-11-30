package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class IceBlock extends TransparentBlock {
    public IceBlock(int id, int sprite) {
        super(id, sprite, Material.ICE, false);
        this.slipperiness = 0.98F;
        this.setTicksRandomly(true);
    }

    @Override
    public int getRenderLayer() {
        return 1;
    }

    @Override
    public boolean shouldRenderFace(WorldView world, int x, int y, int z, int face) {
        return super.shouldRenderFace(world, x, y, z, 1 - face);
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        Material var5 = world.getMaterial(x, y - 1, z);
        if (var5.blocksMovement() || var5.isLiquid()) {
            world.setBlock(x, y, z, Block.FLOWING_WATER.id);
        }
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 0;
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (world.getLight(LightType.BLOCK, x, y, z) > 11 - Block.OPACITIES[this.id]) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, Block.WATER.id);
        }
    }
}
