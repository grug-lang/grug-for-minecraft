package net.minecraft.block;

import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class RedstoneTorchBlock extends TorchBlock {
    private boolean lit = false;
    private static List RECENT_TOGGLES = new ArrayList();

    @Override
    public int getSprite(int face, int metadata) {
        return face == 1
                ? Block.REDSTONE_WIRE.getSprite(face, metadata)
                : super.getSprite(face, metadata);
    }

    private boolean shouldBurnOut(World world, int x, int y, int z, boolean logToggle) {
        if (logToggle) {
            RECENT_TOGGLES.add(new RedstoneTorchBlock$ToggleEntry(x, y, z, world.ticks));
        }

        int var6 = 0;

        for (int var7 = 0; var7 < RECENT_TOGGLES.size(); var7++) {
            RedstoneTorchBlock$ToggleEntry var8 =
                    (RedstoneTorchBlock$ToggleEntry) RECENT_TOGGLES.get(var7);
            if (var8.x == x && var8.y == y && var8.z == z) {
                if (++var6 >= 8) {
                    return true;
                }
            }
        }

        return false;
    }

    protected RedstoneTorchBlock(int id, int sprite, boolean lit) {
        super(id, sprite);
        this.lit = lit;
        this.setTicksRandomly(true);
    }

    @Override
    public int getTickRate() {
        return 2;
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        if (world.getBlockMetadata(x, y, z) == 0) {
            super.onAdded(world, x, y, z);
        }

        if (this.lit) {
            world.updateNeighbors(x, y - 1, z, this.id);
            world.updateNeighbors(x, y + 1, z, this.id);
            world.updateNeighbors(x - 1, y, z, this.id);
            world.updateNeighbors(x + 1, y, z, this.id);
            world.updateNeighbors(x, y, z - 1, this.id);
            world.updateNeighbors(x, y, z + 1, this.id);
        }
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        if (this.lit) {
            world.updateNeighbors(x, y - 1, z, this.id);
            world.updateNeighbors(x, y + 1, z, this.id);
            world.updateNeighbors(x - 1, y, z, this.id);
            world.updateNeighbors(x + 1, y, z, this.id);
            world.updateNeighbors(x, y, z - 1, this.id);
            world.updateNeighbors(x, y, z + 1, this.id);
        }
    }

    @Override
    public boolean hasSignal(WorldView world, int x, int y, int z, int dir) {
        if (!this.lit) {
            return false;
        } else {
            int var6 = world.getBlockMetadata(x, y, z);
            if (var6 == 5 && dir == 1) {
                return false;
            } else if (var6 == 3 && dir == 3) {
                return false;
            } else if (var6 == 4 && dir == 2) {
                return false;
            } else {
                return var6 == 1 && dir == 5 ? false : var6 != 2 || dir != 4;
            }
        }
    }

    private boolean hasNeighborSignal(World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        if (var5 == 5 && world.hasSignal(x, y - 1, z, 0)) {
            return true;
        } else if (var5 == 3 && world.hasSignal(x, y, z - 1, 2)) {
            return true;
        } else if (var5 == 4 && world.hasSignal(x, y, z + 1, 3)) {
            return true;
        } else {
            return var5 == 1 && world.hasSignal(x - 1, y, z, 4)
                    ? true
                    : var5 == 2 && world.hasSignal(x + 1, y, z, 5);
        }
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        boolean var6 = this.hasNeighborSignal(world, x, y, z);

        while (RECENT_TOGGLES.size() > 0
                && world.ticks - ((RedstoneTorchBlock$ToggleEntry) RECENT_TOGGLES.get(0)).time
                        > 100L) {
            RECENT_TOGGLES.remove(0);
        }

        if (this.lit) {
            if (var6) {
                world.setBlockWithMetadata(
                        x, y, z, Block.UNLIT_REDSTONE_TORCH.id, world.getBlockMetadata(x, y, z));
                if (this.shouldBurnOut(world, x, y, z, true)) {
                    world.playSound(
                            x + 0.5F,
                            y + 0.5F,
                            z + 0.5F,
                            "random.fizz",
                            0.5F,
                            2.6F + (world.random.nextFloat() - world.random.nextFloat()) * 0.8F);

                    for (int var7 = 0; var7 < 5; var7++) {
                        double var8 = x + random.nextDouble() * 0.6 + 0.2;
                        double var10 = y + random.nextDouble() * 0.6 + 0.2;
                        double var12 = z + random.nextDouble() * 0.6 + 0.2;
                        world.addParticle("smoke", var8, var10, var12, 0.0, 0.0, 0.0);
                    }
                }
            }
        } else if (!var6 && !this.shouldBurnOut(world, x, y, z, false)) {
            world.setBlockWithMetadata(
                    x, y, z, Block.REDSTONE_TORCH.id, world.getBlockMetadata(x, y, z));
        }
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        super.neighborChanged(world, x, y, z, neighborBlock);
        world.scheduleTick(x, y, z, this.id);
    }

    @Override
    public boolean hasDirectSignal(World world, int x, int y, int z, int dir) {
        return dir == 0 ? this.hasSignal(world, x, y, z, dir) : false;
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.REDSTONE_TORCH.id;
    }

    @Override
    public boolean isSignalSource() {
        return true;
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (this.lit) {
            int var6 = world.getBlockMetadata(x, y, z);
            double var7 = x + 0.5F + (random.nextFloat() - 0.5F) * 0.2;
            double var9 = y + 0.7F + (random.nextFloat() - 0.5F) * 0.2;
            double var11 = z + 0.5F + (random.nextFloat() - 0.5F) * 0.2;
            double var13 = 0.22F;
            double var15 = 0.27F;
            if (var6 == 1) {
                world.addParticle("reddust", var7 - var15, var9 + var13, var11, 0.0, 0.0, 0.0);
            } else if (var6 == 2) {
                world.addParticle("reddust", var7 + var15, var9 + var13, var11, 0.0, 0.0, 0.0);
            } else if (var6 == 3) {
                world.addParticle("reddust", var7, var9 + var13, var11 - var15, 0.0, 0.0, 0.0);
            } else if (var6 == 4) {
                world.addParticle("reddust", var7, var9 + var13, var11 + var15, 0.0, 0.0, 0.0);
            } else {
                world.addParticle("reddust", var7, var9, var11, 0.0, 0.0, 0.0);
            }
        }
    }
}
