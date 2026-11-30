package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class DoorBlock extends Block {
    protected DoorBlock(int i, Material material) {
        super(i, material);
        this.sprite = 97;
        if (material == Material.IRON) {
            this.sprite++;
        }

        float var3 = 0.5F;
        float var4 = 1.0F;
        this.setShape(0.5F - var3, 0.0F, 0.5F - var3, 0.5F + var3, var4, 0.5F + var3);
    }

    @Override
    public int getSprite(int face, int metadata) {
        if (face != 0 && face != 1) {
            int var3 = this.getFacing(metadata);
            if ((var3 == 0 || var3 == 2) ^ face <= 3) {
                return this.sprite;
            } else {
                int var4 = var3 / 2 + (face & 1 ^ var3);
                var4 += (metadata & 4) / 4;
                int var5 = this.sprite - (metadata & 8) * 2;
                if ((var4 & 1) != 0) {
                    var5 = -var5;
                }

                return var5;
            }
        } else {
            return this.sprite;
        }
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
        return 7;
    }

    @Override
    public Box getOutlineShape(World world, int x, int y, int z) {
        this.updateShape(world, x, y, z);
        return super.getOutlineShape(world, x, y, z);
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        this.updateShape(world, x, y, z);
        return super.getCollisionShape(world, x, y, z);
    }

    @Override
    public void updateShape(WorldView world, int x, int y, int z) {
        this.updateShape(this.getFacing(world.getBlockMetadata(x, y, z)));
    }

    public void updateShape(int facing) {
        float var2 = 0.1875F;
        this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 2.0F, 1.0F);
        if (facing == 0) {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, var2);
        }

        if (facing == 1) {
            this.setShape(1.0F - var2, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        if (facing == 2) {
            this.setShape(0.0F, 0.0F, 1.0F - var2, 1.0F, 1.0F, 1.0F);
        }

        if (facing == 3) {
            this.setShape(0.0F, 0.0F, 0.0F, var2, 1.0F, 1.0F);
        }
    }

    @Override
    public void startMining(World world, int x, int y, int z, PlayerEntity player) {
        this.use(world, x, y, z, player);
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        if (this.material == Material.IRON) {
            return true;
        } else {
            int var6 = world.getBlockMetadata(x, y, z);
            if ((var6 & 8) != 0) {
                if (world.getBlock(x, y - 1, z) == this.id) {
                    this.use(world, x, y - 1, z, player);
                }

                return true;
            } else {
                if (world.getBlock(x, y + 1, z) == this.id) {
                    world.setBlockMetadata(x, y + 1, z, (var6 ^ 4) + 8);
                }

                world.setBlockMetadata(x, y, z, var6 ^ 4);
                world.notifyRegionChanged(x, y - 1, z, x, y, z);
                if (Math.random() < 0.5) {
                    world.playSound(
                            x + 0.5,
                            y + 0.5,
                            z + 0.5,
                            "random.door_open",
                            1.0F,
                            world.random.nextFloat() * 0.1F + 0.9F);
                } else {
                    world.playSound(
                            x + 0.5,
                            y + 0.5,
                            z + 0.5,
                            "random.door_close",
                            1.0F,
                            world.random.nextFloat() * 0.1F + 0.9F);
                }

                return true;
            }
        }
    }

    public void updateOpenState(World world, int x, int y, int z, boolean open) {
        int var6 = world.getBlockMetadata(x, y, z);
        if ((var6 & 8) != 0) {
            if (world.getBlock(x, y - 1, z) == this.id) {
                this.updateOpenState(world, x, y - 1, z, open);
            }
        } else {
            boolean var7 = (world.getBlockMetadata(x, y, z) & 4) > 0;
            if (var7 != open) {
                if (world.getBlock(x, y + 1, z) == this.id) {
                    world.setBlockMetadata(x, y + 1, z, (var6 ^ 4) + 8);
                }

                world.setBlockMetadata(x, y, z, var6 ^ 4);
                world.notifyRegionChanged(x, y - 1, z, x, y, z);
                if (Math.random() < 0.5) {
                    world.playSound(
                            x + 0.5,
                            y + 0.5,
                            z + 0.5,
                            "random.door_open",
                            1.0F,
                            world.random.nextFloat() * 0.1F + 0.9F);
                } else {
                    world.playSound(
                            x + 0.5,
                            y + 0.5,
                            z + 0.5,
                            "random.door_close",
                            1.0F,
                            world.random.nextFloat() * 0.1F + 0.9F);
                }
            }
        }
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        int var6 = world.getBlockMetadata(x, y, z);
        if ((var6 & 8) != 0) {
            if (world.getBlock(x, y - 1, z) != this.id) {
                world.setBlock(x, y, z, 0);
            }

            if (neighborBlock > 0 && Block.BY_ID[neighborBlock].isSignalSource()) {
                this.neighborChanged(world, x, y - 1, z, neighborBlock);
            }
        } else {
            boolean var7 = false;
            if (world.getBlock(x, y + 1, z) != this.id) {
                world.setBlock(x, y, z, 0);
                var7 = true;
            }

            if (!world.isSolidBlock(x, y - 1, z)) {
                world.setBlock(x, y, z, 0);
                var7 = true;
                if (world.getBlock(x, y + 1, z) == this.id) {
                    world.setBlock(x, y + 1, z, 0);
                }
            }

            if (var7) {
                this.dropItems(world, x, y, z, var6);
            } else if (neighborBlock > 0 && Block.BY_ID[neighborBlock].isSignalSource()) {
                boolean var8 =
                        world.hasNeighborSignal(x, y, z) || world.hasNeighborSignal(x, y + 1, z);
                this.updateOpenState(world, x, y, z, var8);
            }
        }
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        if ((metadata & 8) != 0) {
            return 0;
        } else {
            return this.material == Material.IRON ? Item.IRON_DOOR.id : Item.WOODEN_DOOR.id;
        }
    }

    @Override
    public HitResult rayTrace(World world, int x, int y, int z, Vec3d from, Vec3d to) {
        this.updateShape(world, x, y, z);
        return super.rayTrace(world, x, y, z, from, to);
    }

    public int getFacing(int metadata) {
        return (metadata & 4) == 0 ? metadata - 1 & 3 : metadata & 3;
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        return y >= 127
                ? false
                : world.isSolidBlock(x, y - 1, z)
                        && super.canBePlaced(world, x, y, z)
                        && super.canBePlaced(world, x, y + 1, z);
    }
}
