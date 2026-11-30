package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.List;
import java.util.Random;

public class PressurePlateBlock extends Block {
    private PressurePlateBlock$ActivationRule rule;

    protected PressurePlateBlock(int id, int sprite, PressurePlateBlock$ActivationRule rule) {
        super(id, sprite, Material.STONE);
        this.rule = rule;
        this.setTicksRandomly(true);
        float var4 = 0.0625F;
        this.setShape(var4, 0.0F, var4, 1.0F - var4, 0.03125F, 1.0F - var4);
    }

    @Override
    public int getTickRate() {
        return 20;
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        return null;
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
    public boolean canBePlaced(World world, int x, int y, int z) {
        return world.isSolidBlock(x, y - 1, z);
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {}

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        boolean var6 = false;
        if (!world.isSolidBlock(x, y - 1, z)) {
            var6 = true;
        }

        if (var6) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
        }
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (world.getBlockMetadata(x, y, z) != 0) {
            this.updateOutputState(world, x, y, z);
        }
    }

    @Override
    public void onEntityCollision(World world, int x, int y, int z, Entity entity) {
        if (world.getBlockMetadata(x, y, z) != 1) {
            this.updateOutputState(world, x, y, z);
        }
    }

    private void updateOutputState(World world, int x, int y, int z) {
        boolean var5 = world.getBlockMetadata(x, y, z) == 1;
        boolean var6 = false;
        float var7 = 0.125F;
        List var8 = null;
        if (this.rule == PressurePlateBlock$ActivationRule.EVERYTHING) {
            var8 =
                    world.getEntities(
                            null,
                            Box.fromPool(
                                    x + var7, y, z + var7, x + 1 - var7, y + 0.25, z + 1 - var7));
        }

        if (this.rule == PressurePlateBlock$ActivationRule.MOBS) {
            var8 =
                    world.getEntitiesOfType(
                            MobEntity.class,
                            Box.fromPool(
                                    x + var7, y, z + var7, x + 1 - var7, y + 0.25, z + 1 - var7));
        }

        if (this.rule == PressurePlateBlock$ActivationRule.PLAYERS) {
            var8 =
                    world.getEntitiesOfType(
                            PlayerEntity.class,
                            Box.fromPool(
                                    x + var7, y, z + var7, x + 1 - var7, y + 0.25, z + 1 - var7));
        }

        if (var8.size() > 0) {
            var6 = true;
        }

        if (var6 && !var5) {
            world.setBlockMetadata(x, y, z, 1);
            world.updateNeighbors(x, y, z, this.id);
            world.updateNeighbors(x, y - 1, z, this.id);
            world.notifyRegionChanged(x, y, z, x, y, z);
            world.playSound(x + 0.5, y + 0.1, z + 0.5, "random.click", 0.3F, 0.6F);
        }

        if (!var6 && var5) {
            world.setBlockMetadata(x, y, z, 0);
            world.updateNeighbors(x, y, z, this.id);
            world.updateNeighbors(x, y - 1, z, this.id);
            world.notifyRegionChanged(x, y, z, x, y, z);
            world.playSound(x + 0.5, y + 0.1, z + 0.5, "random.click", 0.3F, 0.5F);
        }

        if (var6) {
            world.scheduleTick(x, y, z, this.id);
        }
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        if (var5 > 0) {
            world.updateNeighbors(x, y, z, this.id);
            world.updateNeighbors(x, y - 1, z, this.id);
        }

        super.onRemoved(world, x, y, z);
    }

    @Override
    public void updateShape(WorldView world, int x, int y, int z) {
        boolean var5 = world.getBlockMetadata(x, y, z) == 1;
        float var6 = 0.0625F;
        if (var5) {
            this.setShape(var6, 0.0F, var6, 1.0F - var6, 0.03125F, 1.0F - var6);
        } else {
            this.setShape(var6, 0.0F, var6, 1.0F - var6, 0.0625F, 1.0F - var6);
        }
    }

    @Override
    public boolean hasSignal(WorldView world, int x, int y, int z, int dir) {
        return world.getBlockMetadata(x, y, z) > 0;
    }

    @Override
    public boolean hasDirectSignal(World world, int x, int y, int z, int dir) {
        return world.getBlockMetadata(x, y, z) == 0 ? false : dir == 1;
    }

    @Override
    public boolean isSignalSource() {
        return true;
    }

    @Override
    public void resetShape() {
        float var1 = 0.5F;
        float var2 = 0.125F;
        float var3 = 0.5F;
        this.setShape(0.5F - var1, 0.5F - var2, 0.5F - var3, 0.5F + var1, 0.5F + var2, 0.5F + var3);
    }
}
