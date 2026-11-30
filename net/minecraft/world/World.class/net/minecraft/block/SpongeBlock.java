package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.world.World;

public class SpongeBlock extends Block {
    protected SpongeBlock(int id) {
        super(id, Material.SPONGE);
        this.sprite = 48;
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        byte var5 = 2;

        for (int var6 = x - var5; var6 <= x + var5; var6++) {
            for (int var7 = y - var5; var7 <= y + var5; var7++) {
                for (int var8 = z - var5; var8 <= z + var5; var8++) {
                    if (world.getMaterial(var6, var7, var8) == Material.WATER) {}
                }
            }
        }
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        byte var5 = 2;

        for (int var6 = x - var5; var6 <= x + var5; var6++) {
            for (int var7 = y - var5; var7 <= y + var5; var7++) {
                for (int var8 = z - var5; var8 <= z + var5; var8++) {
                    world.updateNeighbors(var6, var7, var8, world.getBlock(var6, var7, var8));
                }
            }
        }
    }
}
