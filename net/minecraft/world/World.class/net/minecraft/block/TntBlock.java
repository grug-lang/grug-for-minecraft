package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.world.World;

import java.util.Random;

public class TntBlock extends Block {
    public TntBlock(int id, int sprite) {
        super(id, sprite, Material.TNT);
    }

    @Override
    public int getSprite(int face) {
        if (face == 0) {
            return this.sprite + 2;
        } else {
            return face == 1 ? this.sprite + 1 : this.sprite;
        }
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        if (neighborBlock > 0
                && Block.BY_ID[neighborBlock].isSignalSource()
                && world.hasNeighborSignal(x, y, z)) {
            this.onBroken(world, x, y, z, 0);
            world.setBlock(x, y, z, 0);
        }
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 0;
    }

    @Override
    public void onExploded(World world, int x, int y, int z) {
        PrimedTntEntity var5 = new PrimedTntEntity(world, x + 0.5F, y + 0.5F, z + 0.5F);
        var5.fuseTimer = world.random.nextInt(var5.fuseTimer / 4) + var5.fuseTimer / 8;
        world.addEntity(var5);
    }

    @Override
    public void onBroken(World world, int x, int y, int z, int metadata) {
        PrimedTntEntity var6 = new PrimedTntEntity(world, x + 0.5F, y + 0.5F, z + 0.5F);
        world.addEntity(var6);
        world.playSound(var6, "random.fuse", 1.0F, 1.0F);
    }
}
