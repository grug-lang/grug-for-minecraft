package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class ButtonBlock extends Block {
    protected ButtonBlock(int id, int sprite) {
        super(id, sprite, Material.DECORATION);
        this.setTicksRandomly(true);
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public int getTickRate() {
        return 20;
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
        if (world.isSolidBlock(x - 1, y, z)) {
            return true;
        } else if (world.isSolidBlock(x + 1, y, z)) {
            return true;
        } else {
            return world.isSolidBlock(x, y, z - 1) ? true : world.isSolidBlock(x, y, z + 1);
        }
    }

    @Override
    public void updateMetadataOnPlaced(World world, int x, int y, int z, int face) {
        int var6 = world.getBlockMetadata(x, y, z);
        int var7 = var6 & 8;
        var6 &= 7;
        if (face == 2 && world.isSolidBlock(x, y, z + 1)) {
            var6 = 4;
        }

        if (face == 3 && world.isSolidBlock(x, y, z - 1)) {
            var6 = 3;
        }

        if (face == 4 && world.isSolidBlock(x + 1, y, z)) {
            var6 = 2;
        }

        if (face == 5 && world.isSolidBlock(x - 1, y, z)) {
            var6 = 1;
        }

        world.setBlockMetadata(x, y, z, var6 + var7);
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        if (world.isSolidBlock(x - 1, y, z)) {
            world.setBlockMetadata(x, y, z, 1);
        } else if (world.isSolidBlock(x + 1, y, z)) {
            world.setBlockMetadata(x, y, z, 2);
        } else if (world.isSolidBlock(x, y, z - 1)) {
            world.setBlockMetadata(x, y, z, 3);
        } else if (world.isSolidBlock(x, y, z + 1)) {
            world.setBlockMetadata(x, y, z, 4);
        }

        this.canSurviveOrBreak(world, x, y, z);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        if (this.canSurviveOrBreak(world, x, y, z)) {
            int var6 = world.getBlockMetadata(x, y, z) & 7;
            boolean var7 = false;
            if (!world.isSolidBlock(x - 1, y, z) && var6 == 1) {
                var7 = true;
            }

            if (!world.isSolidBlock(x + 1, y, z) && var6 == 2) {
                var7 = true;
            }

            if (!world.isSolidBlock(x, y, z - 1) && var6 == 3) {
                var7 = true;
            }

            if (!world.isSolidBlock(x, y, z + 1) && var6 == 4) {
                var7 = true;
            }

            if (var7) {
                this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
                world.setBlock(x, y, z, 0);
            }
        }
    }

    private boolean canSurviveOrBreak(World world, int x, int y, int z) {
        if (!this.canBePlaced(world, x, y, z)) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
            return false;
        } else {
            return true;
        }
    }

    @Override
    public void updateShape(WorldView world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        int var6 = var5 & 7;
        boolean var7 = (var5 & 8) > 0;
        float var8 = 0.375F;
        float var9 = 0.625F;
        float var10 = 0.1875F;
        float var11 = 0.125F;
        if (var7) {
            var11 = 0.0625F;
        }

        if (var6 == 1) {
            this.setShape(0.0F, var8, 0.5F - var10, var11, var9, 0.5F + var10);
        } else if (var6 == 2) {
            this.setShape(1.0F - var11, var8, 0.5F - var10, 1.0F, var9, 0.5F + var10);
        } else if (var6 == 3) {
            this.setShape(0.5F - var10, var8, 0.0F, 0.5F + var10, var9, var11);
        } else if (var6 == 4) {
            this.setShape(0.5F - var10, var8, 1.0F - var11, 0.5F + var10, var9, 1.0F);
        }
    }

    @Override
    public void startMining(World world, int x, int y, int z, PlayerEntity player) {
        this.use(world, x, y, z, player);
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        int var6 = world.getBlockMetadata(x, y, z);
        int var7 = var6 & 7;
        int var8 = 8 - (var6 & 8);
        if (var8 == 0) {
            return true;
        } else {
            world.setBlockMetadata(x, y, z, var7 + var8);
            world.notifyRegionChanged(x, y, z, x, y, z);
            world.playSound(x + 0.5, y + 0.5, z + 0.5, "random.click", 0.3F, 0.6F);
            world.updateNeighbors(x, y, z, this.id);
            if (var7 == 1) {
                world.updateNeighbors(x - 1, y, z, this.id);
            } else if (var7 == 2) {
                world.updateNeighbors(x + 1, y, z, this.id);
            } else if (var7 == 3) {
                world.updateNeighbors(x, y, z - 1, this.id);
            } else if (var7 == 4) {
                world.updateNeighbors(x, y, z + 1, this.id);
            } else {
                world.updateNeighbors(x, y - 1, z, this.id);
            }

            world.scheduleTick(x, y, z, this.id);
            return true;
        }
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        if ((var5 & 8) > 0) {
            world.updateNeighbors(x, y, z, this.id);
            int var6 = var5 & 7;
            if (var6 == 1) {
                world.updateNeighbors(x - 1, y, z, this.id);
            } else if (var6 == 2) {
                world.updateNeighbors(x + 1, y, z, this.id);
            } else if (var6 == 3) {
                world.updateNeighbors(x, y, z - 1, this.id);
            } else if (var6 == 4) {
                world.updateNeighbors(x, y, z + 1, this.id);
            } else {
                world.updateNeighbors(x, y - 1, z, this.id);
            }
        }

        super.onRemoved(world, x, y, z);
    }

    @Override
    public boolean hasSignal(WorldView world, int x, int y, int z, int dir) {
        return (world.getBlockMetadata(x, y, z) & 8) > 0;
    }

    @Override
    public boolean hasDirectSignal(World world, int x, int y, int z, int dir) {
        int var6 = world.getBlockMetadata(x, y, z);
        if ((var6 & 8) == 0) {
            return false;
        } else {
            int var7 = var6 & 7;
            if (var7 == 5 && dir == 1) {
                return true;
            } else if (var7 == 4 && dir == 2) {
                return true;
            } else if (var7 == 3 && dir == 3) {
                return true;
            } else {
                return var7 == 2 && dir == 4 ? true : var7 == 1 && dir == 5;
            }
        }
    }

    @Override
    public boolean isSignalSource() {
        return true;
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        int var6 = world.getBlockMetadata(x, y, z);
        if ((var6 & 8) != 0) {
            world.setBlockMetadata(x, y, z, var6 & 7);
            world.updateNeighbors(x, y, z, this.id);
            int var7 = var6 & 7;
            if (var7 == 1) {
                world.updateNeighbors(x - 1, y, z, this.id);
            } else if (var7 == 2) {
                world.updateNeighbors(x + 1, y, z, this.id);
            } else if (var7 == 3) {
                world.updateNeighbors(x, y, z - 1, this.id);
            } else if (var7 == 4) {
                world.updateNeighbors(x, y, z + 1, this.id);
            } else {
                world.updateNeighbors(x, y - 1, z, this.id);
            }

            world.playSound(x + 0.5, y + 0.5, z + 0.5, "random.click", 0.3F, 0.5F);
            world.notifyRegionChanged(x, y, z, x, y, z);
        }
    }

    @Override
    public void resetShape() {
        float var1 = 0.1875F;
        float var2 = 0.125F;
        float var3 = 0.125F;
        this.setShape(0.5F - var1, 0.5F - var2, 0.5F - var3, 0.5F + var1, 0.5F + var2, 0.5F + var3);
    }
}
