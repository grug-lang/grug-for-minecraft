package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class RedstoneWireBlock extends Block {
    private boolean shouldSignal = true;

    public RedstoneWireBlock(int id, int sprite) {
        super(id, sprite, Material.DECORATION);
        this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.0625F, 1.0F);
    }

    @Override
    public int getSprite(int face, int metadata) {
        return this.sprite + (metadata > 0 ? 16 : 0);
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
    public int getRenderType() {
        return 5;
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        return world.isSolidBlock(x, y - 1, z);
    }

    private void updatePower(World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        int var6 = 0;
        this.shouldSignal = false;
        boolean var7 = world.hasNeighborSignal(x, y, z);
        this.shouldSignal = true;
        if (var7) {
            var6 = 15;
        } else {
            for (int var8 = 0; var8 < 4; var8++) {
                int var9 = x;
                int var10 = z;
                if (var8 == 0) {
                    var9 = x - 1;
                }

                if (var8 == 1) {
                    var9++;
                }

                if (var8 == 2) {
                    var10 = z - 1;
                }

                if (var8 == 3) {
                    var10++;
                }

                var6 = this.getHighestWirePower(world, var9, y, var10, var6);
                if (world.isSolidBlock(var9, y, var10) && !world.isSolidBlock(x, y + 1, z)) {
                    var6 = this.getHighestWirePower(world, var9, y + 1, var10, var6);
                } else if (!world.isSolidBlock(var9, y, var10)) {
                    var6 = this.getHighestWirePower(world, var9, y - 1, var10, var6);
                }
            }

            if (var6 > 0) {
                var6--;
            } else {
                var6 = 0;
            }
        }

        if (var5 != var6) {
            world.setBlockMetadata(x, y, z, var6);
            world.notifyRegionChanged(x, y, z, x, y, z);
            if (var6 > 0) {
                var6--;
            }

            for (int var14 = 0; var14 < 4; var14++) {
                int var15 = x;
                int var16 = z;
                int var11 = y - 1;
                if (var14 == 0) {
                    var15 = x - 1;
                }

                if (var14 == 1) {
                    var15++;
                }

                if (var14 == 2) {
                    var16 = z - 1;
                }

                if (var14 == 3) {
                    var16++;
                }

                if (world.isSolidBlock(var15, y, var16)) {
                    var11 += 2;
                }

                int var12 = this.getHighestWirePower(world, var15, y, var16, -1);
                if (var12 >= 0 && var12 != var6) {
                    this.updatePower(world, var15, y, var16);
                }

                var12 = this.getHighestWirePower(world, var15, var11, var16, -1);
                if (var12 >= 0 && var12 != var6) {
                    this.updatePower(world, var15, var11, var16);
                }
            }

            if (var5 == 0 || var6 == 0) {
                world.updateNeighbors(x, y, z, this.id);
                world.updateNeighbors(x - 1, y, z, this.id);
                world.updateNeighbors(x + 1, y, z, this.id);
                world.updateNeighbors(x, y, z - 1, this.id);
                world.updateNeighbors(x, y, z + 1, this.id);
                world.updateNeighbors(x, y - 1, z, this.id);
                world.updateNeighbors(x, y + 1, z, this.id);
            }
        }
    }

    private void updateNeighborsOfWire(World world, int x, int y, int z) {
        if (world.getBlock(x, y, z) == this.id) {
            world.updateNeighbors(x, y, z, this.id);
            world.updateNeighbors(x - 1, y, z, this.id);
            world.updateNeighbors(x + 1, y, z, this.id);
            world.updateNeighbors(x, y, z - 1, this.id);
            world.updateNeighbors(x, y, z + 1, this.id);
            world.updateNeighbors(x, y - 1, z, this.id);
            world.updateNeighbors(x, y + 1, z, this.id);
        }
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        super.onAdded(world, x, y, z);
        this.updatePower(world, x, y, z);
        world.updateNeighbors(x, y + 1, z, this.id);
        world.updateNeighbors(x, y - 1, z, this.id);
        this.updateNeighborsOfWire(world, x - 1, y, z);
        this.updateNeighborsOfWire(world, x + 1, y, z);
        this.updateNeighborsOfWire(world, x, y, z - 1);
        this.updateNeighborsOfWire(world, x, y, z + 1);
        if (world.isSolidBlock(x - 1, y, z)) {
            this.updateNeighborsOfWire(world, x - 1, y + 1, z);
        } else {
            this.updateNeighborsOfWire(world, x - 1, y - 1, z);
        }

        if (world.isSolidBlock(x + 1, y, z)) {
            this.updateNeighborsOfWire(world, x + 1, y + 1, z);
        } else {
            this.updateNeighborsOfWire(world, x + 1, y - 1, z);
        }

        if (world.isSolidBlock(x, y, z - 1)) {
            this.updateNeighborsOfWire(world, x, y + 1, z - 1);
        } else {
            this.updateNeighborsOfWire(world, x, y - 1, z - 1);
        }

        if (world.isSolidBlock(x, y, z + 1)) {
            this.updateNeighborsOfWire(world, x, y + 1, z + 1);
        } else {
            this.updateNeighborsOfWire(world, x, y - 1, z + 1);
        }
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        super.onRemoved(world, x, y, z);
        world.updateNeighbors(x, y + 1, z, this.id);
        world.updateNeighbors(x, y - 1, z, this.id);
        this.updatePower(world, x, y, z);
        this.updateNeighborsOfWire(world, x - 1, y, z);
        this.updateNeighborsOfWire(world, x + 1, y, z);
        this.updateNeighborsOfWire(world, x, y, z - 1);
        this.updateNeighborsOfWire(world, x, y, z + 1);
        if (world.isSolidBlock(x - 1, y, z)) {
            this.updateNeighborsOfWire(world, x - 1, y + 1, z);
        } else {
            this.updateNeighborsOfWire(world, x - 1, y - 1, z);
        }

        if (world.isSolidBlock(x + 1, y, z)) {
            this.updateNeighborsOfWire(world, x + 1, y + 1, z);
        } else {
            this.updateNeighborsOfWire(world, x + 1, y - 1, z);
        }

        if (world.isSolidBlock(x, y, z - 1)) {
            this.updateNeighborsOfWire(world, x, y + 1, z - 1);
        } else {
            this.updateNeighborsOfWire(world, x, y - 1, z - 1);
        }

        if (world.isSolidBlock(x, y, z + 1)) {
            this.updateNeighborsOfWire(world, x, y + 1, z + 1);
        } else {
            this.updateNeighborsOfWire(world, x, y - 1, z + 1);
        }
    }

    private int getHighestWirePower(World world, int x, int y, int z, int wirePower) {
        if (world.getBlock(x, y, z) != this.id) {
            return wirePower;
        } else {
            int var6 = world.getBlockMetadata(x, y, z);
            return var6 > wirePower ? var6 : wirePower;
        }
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        int var6 = world.getBlockMetadata(x, y, z);
        boolean var7 = this.canBePlaced(world, x, y, z);
        if (!var7) {
            this.dropItems(world, x, y, z, var6);
            world.setBlock(x, y, z, 0);
        } else {
            this.updatePower(world, x, y, z);
        }

        super.neighborChanged(world, x, y, z, neighborBlock);
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Item.REDSTONE.id;
    }

    @Override
    public boolean hasDirectSignal(World world, int x, int y, int z, int dir) {
        return !this.shouldSignal ? false : this.hasSignal(world, x, y, z, dir);
    }

    @Override
    public boolean hasSignal(WorldView world, int x, int y, int z, int dir) {
        if (!this.shouldSignal) {
            return false;
        } else if (world.getBlockMetadata(x, y, z) == 0) {
            return false;
        } else if (dir == 1) {
            return true;
        } else {
            boolean var6 =
                    shouldConnectTo(world, x - 1, y, z)
                            || !world.isSolidBlock(x - 1, y, z)
                                    && shouldConnectTo(world, x - 1, y - 1, z);
            boolean var7 =
                    shouldConnectTo(world, x + 1, y, z)
                            || !world.isSolidBlock(x + 1, y, z)
                                    && shouldConnectTo(world, x + 1, y - 1, z);
            boolean var8 =
                    shouldConnectTo(world, x, y, z - 1)
                            || !world.isSolidBlock(x, y, z - 1)
                                    && shouldConnectTo(world, x, y - 1, z - 1);
            boolean var9 =
                    shouldConnectTo(world, x, y, z + 1)
                            || !world.isSolidBlock(x, y, z + 1)
                                    && shouldConnectTo(world, x, y - 1, z + 1);
            if (!world.isSolidBlock(x, y + 1, z)) {
                if (world.isSolidBlock(x - 1, y, z) && shouldConnectTo(world, x - 1, y + 1, z)) {
                    var6 = true;
                }

                if (world.isSolidBlock(x + 1, y, z) && shouldConnectTo(world, x + 1, y + 1, z)) {
                    var7 = true;
                }

                if (world.isSolidBlock(x, y, z - 1) && shouldConnectTo(world, x, y + 1, z - 1)) {
                    var8 = true;
                }

                if (world.isSolidBlock(x, y, z + 1) && shouldConnectTo(world, x, y + 1, z + 1)) {
                    var9 = true;
                }
            }

            if (!var8 && !var7 && !var6 && !var9 && dir >= 2 && dir <= 5) {
                return true;
            } else if (dir == 2 && var8 && !var6 && !var7) {
                return true;
            } else if (dir == 3 && var9 && !var6 && !var7) {
                return true;
            } else {
                return dir == 4 && var6 && !var8 && !var9
                        ? true
                        : dir == 5 && var7 && !var8 && !var9;
            }
        }
    }

    @Override
    public boolean isSignalSource() {
        return this.shouldSignal;
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (world.getBlockMetadata(x, y, z) > 0) {
            double var6 = x + 0.5 + (random.nextFloat() - 0.5) * 0.2;
            double var8 = y + 0.0625F;
            double var10 = z + 0.5 + (random.nextFloat() - 0.5) * 0.2;
            world.addParticle("reddust", var6, var8, var10, 0.0, 0.0, 0.0);
        }
    }

    public static boolean shouldConnectTo(WorldView world, int x, int y, int z) {
        int var4 = world.getBlock(x, y, z);
        if (var4 == Block.REDSTONE_WIRE.id) {
            return true;
        } else {
            return var4 == 0 ? false : Block.BY_ID[var4].isSignalSource();
        }
    }
}
