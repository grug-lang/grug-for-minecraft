package net.minecraft.block;

import net.minecraft.world.World;

public class MushroomPlantBlock extends PlantBlock {
    protected MushroomPlantBlock(int i, int j) {
        super(i, j);
        float var3 = 0.2F;
        this.setShape(0.5F - var3, 0.0F, 0.5F - var3, 0.5F + var3, var3 * 2.0F, 0.5F + var3);
    }

    @Override
    protected boolean canBePlacedOn(int block) {
        return Block.IS_SOLID[block];
    }

    @Override
    public boolean canSurvive(World world, int x, int y, int z) {
        return world.getRawBrightness(x, y, z) <= 13
                && this.canBePlacedOn(world.getBlock(x, y - 1, z));
    }
}
