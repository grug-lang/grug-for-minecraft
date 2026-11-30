package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import java.util.Random;

public class FlowingLiquidBlock extends LiquidBlock {
    int adjacentSources = 0;
    boolean[] spread = new boolean[4];
    int[] distanceToGap = new int[4];

    protected FlowingLiquidBlock(int i, Material material) {
        super(i, material);
    }

    private void convertToSource(World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        world.setBlockWithMetadataQuietly(x, y, z, this.id + 1, var5);
        world.notifyRegionChanged(x, y, z, x, y, z);
        world.notifyBlockChanged(x, y, z);
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        int var6 = this.getLiquidState(world, x, y, z);
        boolean var7 = true;
        if (var6 > 0) {
            int var8 = -100;
            this.adjacentSources = 0;
            var8 = this.getLowestDepth(world, x - 1, y, z, var8);
            var8 = this.getLowestDepth(world, x + 1, y, z, var8);
            var8 = this.getLowestDepth(world, x, y, z - 1, var8);
            var8 = this.getLowestDepth(world, x, y, z + 1, var8);
            int var9 = var8 + this.decay;
            if (var9 >= 8 || var8 < 0) {
                var9 = -1;
            }

            if (this.getLiquidState(world, x, y + 1, z) >= 0) {
                int var10 = this.getLiquidState(world, x, y + 1, z);
                if (var10 >= 8) {
                    var9 = var10;
                } else {
                    var9 = var10 + 8;
                }
            }

            if (this.adjacentSources >= 2 && this.material == Material.WATER) {
                if (world.isSolidBlock(x, y - 1, z)) {
                    var9 = 0;
                } else if (world.getMaterial(x, y - 1, z) == this.material
                        && world.getBlockMetadata(x, y, z) == 0) {
                    var9 = 0;
                }
            }

            if (this.material == Material.LAVA
                    && var6 < 8
                    && var9 < 8
                    && var9 > var6
                    && random.nextInt(4) != 0) {
                var9 = var6;
                var7 = false;
            }

            if (var9 != var6) {
                var6 = var9;
                if (var9 < 0) {
                    world.setBlock(x, y, z, 0);
                } else {
                    world.setBlockMetadata(x, y, z, var9);
                    world.scheduleTick(x, y, z, this.id);
                    world.updateNeighbors(x, y, z, this.id);
                }
            } else if (var7) {
                this.convertToSource(world, x, y, z);
            }
        } else {
            this.convertToSource(world, x, y, z);
        }

        if (this.canSpreadTo(world, x, y - 1, z)) {
            if (var6 >= 8) {
                world.setBlockWithMetadata(x, y - 1, z, this.id, var6);
            } else {
                world.setBlockWithMetadata(x, y - 1, z, this.id, var6 + 8);
            }
        } else if (var6 >= 0 && (var6 == 0 || this.isLiquidBlocking(world, x, y - 1, z))) {
            boolean[] var15 = this.getSpread(world, x, y, z);
            int var16 = var6 + this.decay;
            if (var6 >= 8) {
                var16 = 1;
            }

            if (var16 >= 8) {
                return;
            }

            if (var15[0]) {
                this.spreadTo(world, x - 1, y, z, var16);
            }

            if (var15[1]) {
                this.spreadTo(world, x + 1, y, z, var16);
            }

            if (var15[2]) {
                this.spreadTo(world, x, y, z - 1, var16);
            }

            if (var15[3]) {
                this.spreadTo(world, x, y, z + 1, var16);
            }
        }
    }

    private void spreadTo(World world, int x, int y, int z, int depth) {
        if (this.canSpreadTo(world, x, y, z)) {
            int var6 = world.getBlock(x, y, z);
            if (var6 > 0) {
                if (this.material == Material.LAVA) {
                    this.fizz(world, x, y, z);
                } else {
                    Block.BY_ID[var6].dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
                }
            }

            world.setBlockWithMetadata(x, y, z, this.id, depth);
        }
    }

    private int getDistanceToGap(World world, int x, int y, int z, int distance, int fromDir) {
        int var7 = 1000;

        for (int var8 = 0; var8 < 4; var8++) {
            if ((var8 != 0 || fromDir != 1)
                    && (var8 != 1 || fromDir != 0)
                    && (var8 != 2 || fromDir != 3)
                    && (var8 != 3 || fromDir != 2)) {
                int var9 = x;
                int var11 = z;
                if (var8 == 0) {
                    var9 = x - 1;
                }

                if (var8 == 1) {
                    var9++;
                }

                if (var8 == 2) {
                    var11 = z - 1;
                }

                if (var8 == 3) {
                    var11++;
                }

                if (!this.isLiquidBlocking(world, var9, y, var11)
                        && (world.getMaterial(var9, y, var11) != this.material
                                || world.getBlockMetadata(var9, y, var11) != 0)) {
                    if (!this.isLiquidBlocking(world, var9, y - 1, var11)) {
                        return distance;
                    }

                    if (distance < 4) {
                        int var12 =
                                this.getDistanceToGap(world, var9, y, var11, distance + 1, var8);
                        if (var12 < var7) {
                            var7 = var12;
                        }
                    }
                }
            }
        }

        return var7;
    }

    private boolean[] getSpread(World world, int x, int y, int z) {
        for (int var5 = 0; var5 < 4; var5++) {
            this.distanceToGap[var5] = 1000;
            int var6 = x;
            int var8 = z;
            if (var5 == 0) {
                var6 = x - 1;
            }

            if (var5 == 1) {
                var6++;
            }

            if (var5 == 2) {
                var8 = z - 1;
            }

            if (var5 == 3) {
                var8++;
            }

            if (!this.isLiquidBlocking(world, var6, y, var8)
                    && (world.getMaterial(var6, y, var8) != this.material
                            || world.getBlockMetadata(var6, y, var8) != 0)) {
                if (!this.isLiquidBlocking(world, var6, y - 1, var8)) {
                    this.distanceToGap[var5] = 0;
                } else {
                    this.distanceToGap[var5] = this.getDistanceToGap(world, var6, y, var8, 1, var5);
                }
            }
        }

        int var9 = this.distanceToGap[0];

        for (int var10 = 1; var10 < 4; var10++) {
            if (this.distanceToGap[var10] < var9) {
                var9 = this.distanceToGap[var10];
            }
        }

        for (int var11 = 0; var11 < 4; var11++) {
            this.spread[var11] = this.distanceToGap[var11] == var9;
        }

        return this.spread;
    }

    private boolean isLiquidBlocking(World world, int x, int y, int z) {
        int var5 = world.getBlock(x, y, z);
        if (var5 == Block.WOODEN_DOOR.id
                || var5 == Block.IRON_DOOR.id
                || var5 == Block.STANDING_SIGN.id
                || var5 == Block.LADDER.id
                || var5 == Block.REEDS.id) {
            return true;
        } else if (var5 == 0) {
            return false;
        } else {
            Material var6 = Block.BY_ID[var5].material;
            return var6.isSolid();
        }
    }

    protected int getLowestDepth(World world, int x, int y, int z, int depth) {
        int var6 = this.getLiquidState(world, x, y, z);
        if (var6 < 0) {
            return depth;
        } else {
            if (var6 == 0) {
                this.adjacentSources++;
            }

            if (var6 >= 8) {
                var6 = 0;
            }

            return depth >= 0 && var6 >= depth ? depth : var6;
        }
    }

    private boolean canSpreadTo(World world, int x, int y, int z) {
        Material var5 = world.getMaterial(x, y, z);
        if (var5 == this.material) {
            return false;
        } else {
            return var5 == Material.LAVA ? false : !this.isLiquidBlocking(world, x, y, z);
        }
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        super.onAdded(world, x, y, z);
        if (world.getBlock(x, y, z) == this.id) {
            world.scheduleTick(x, y, z, this.id);
        }
    }
}
