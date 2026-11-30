package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.world.World;

import java.util.Random;

public class RedstoneOreBlock extends Block {
    private boolean lit;

    public RedstoneOreBlock(int id, int sprite, boolean lit) {
        super(id, sprite, Material.STONE);
        if (lit) {
            this.setTicksRandomly(true);
        }

        this.lit = lit;
    }

    @Override
    public int getTickRate() {
        return 30;
    }

    @Override
    public void startMining(World world, int x, int y, int z, PlayerEntity player) {
        this.interact(world, x, y, z);
        super.startMining(world, x, y, z, player);
    }

    @Override
    public void onSteppedOn(World world, int x, int y, int z, Entity entity) {
        this.interact(world, x, y, z);
        super.onSteppedOn(world, x, y, z, entity);
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        this.interact(world, x, y, z);
        return super.use(world, x, y, z, player);
    }

    private void interact(World world, int x, int y, int z) {
        this.addParticles(world, x, y, z);
        if (this.id == Block.REDSTONE_ORE.id) {
            world.setBlock(x, y, z, Block.LIT_REDSTONE_ORE.id);
        }
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (this.id == Block.LIT_REDSTONE_ORE.id) {
            world.setBlock(x, y, z, Block.REDSTONE_ORE.id);
        }
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Item.REDSTONE.id;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 4 + random.nextInt(2);
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (this.lit) {
            this.addParticles(world, x, y, z);
        }
    }

    private void addParticles(World world, int x, int y, int z) {
        Random var5 = world.random;
        double var6 = 0.0625;

        for (int var8 = 0; var8 < 6; var8++) {
            double var9 = x + var5.nextFloat();
            double var11 = y + var5.nextFloat();
            double var13 = z + var5.nextFloat();
            if (var8 == 0 && !world.isSolidBlock(x, y + 1, z)) {
                var11 = y + 1 + var6;
            }

            if (var8 == 1 && !world.isSolidBlock(x, y - 1, z)) {
                var11 = y + 0 - var6;
            }

            if (var8 == 2 && !world.isSolidBlock(x, y, z + 1)) {
                var13 = z + 1 + var6;
            }

            if (var8 == 3 && !world.isSolidBlock(x, y, z - 1)) {
                var13 = z + 0 - var6;
            }

            if (var8 == 4 && !world.isSolidBlock(x + 1, y, z)) {
                var9 = x + 1 + var6;
            }

            if (var8 == 5 && !world.isSolidBlock(x - 1, y, z)) {
                var9 = x + 0 - var6;
            }

            if (var9 < x
                    || var9 > x + 1
                    || var11 < 0.0
                    || var11 > y + 1
                    || var13 < z
                    || var13 > z + 1) {
                world.addParticle("reddust", var9, var11, var13, 0.0, 0.0, 0.0);
            }
        }
    }
}
