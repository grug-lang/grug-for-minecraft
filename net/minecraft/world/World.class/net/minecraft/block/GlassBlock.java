package net.minecraft.block;

import net.minecraft.block.material.Material;

import java.util.Random;

public class GlassBlock extends TransparentBlock {
    public GlassBlock(int i, int j, Material material, boolean bl) {
        super(i, j, material, bl);
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 0;
    }
}
