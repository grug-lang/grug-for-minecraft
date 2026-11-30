package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.world.World;

import java.util.Random;

public class FallingBlock extends Block {
    public static boolean fallImmediately = false;

    public FallingBlock(int id, int sprite) {
        super(id, sprite, Material.SAND);
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        world.scheduleTick(x, y, z, this.id);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        world.scheduleTick(x, y, z, this.id);
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        this.tryFall(world, x, y, z);
    }

    private void tryFall(World world, int x, int y, int z) {
        if (canFallThrough(world, x, y - 1, z) && y >= 0) {
            FallingBlockEntity var8 =
                    new FallingBlockEntity(world, x + 0.5F, y + 0.5F, z + 0.5F, this.id);
            if (fallImmediately) {
                while (!var8.removed) {
                    var8.tick();
                }
            } else {
                world.addEntity(var8);
            }
        }
    }

    @Override
    public int getTickRate() {
        return 3;
    }

    public static boolean canFallThrough(World world, int x, int y, int z) {
        int var4 = world.getBlock(x, y, z);
        if (var4 == 0) {
            return true;
        } else if (var4 == Block.FIRE.id) {
            return true;
        } else {
            Material var5 = Block.BY_ID[var4].material;
            return var5 == Material.WATER ? true : var5 == Material.LAVA;
        }
    }
}
