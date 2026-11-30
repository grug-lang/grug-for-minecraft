package net.minecraft.block;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.DoubleInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class ChestBlock extends BlockWithBlockEntity {
    private Random random = new Random();

    protected ChestBlock(int id) {
        super(id, Material.WOOD);
        this.sprite = 26;
    }

    @Override
    public int getSprite(WorldView world, int x, int y, int z, int face) {
        if (face == 1) {
            return this.sprite - 1;
        } else if (face == 0) {
            return this.sprite - 1;
        } else {
            int var6 = world.getBlock(x, y, z - 1);
            int var7 = world.getBlock(x, y, z + 1);
            int var8 = world.getBlock(x - 1, y, z);
            int var9 = world.getBlock(x + 1, y, z);
            if (var6 != this.id && var7 != this.id) {
                if (var8 != this.id && var9 != this.id) {
                    byte var15 = 3;
                    if (Block.IS_SOLID[var6] && !Block.IS_SOLID[var7]) {
                        var15 = 3;
                    }

                    if (Block.IS_SOLID[var7] && !Block.IS_SOLID[var6]) {
                        var15 = 2;
                    }

                    if (Block.IS_SOLID[var8] && !Block.IS_SOLID[var9]) {
                        var15 = 5;
                    }

                    if (Block.IS_SOLID[var9] && !Block.IS_SOLID[var8]) {
                        var15 = 4;
                    }

                    return face == var15 ? this.sprite + 1 : this.sprite;
                } else if (face != 4 && face != 5) {
                    int var14 = 0;
                    if (var8 == this.id) {
                        var14 = -1;
                    }

                    int var16 = world.getBlock(var8 == this.id ? x - 1 : x + 1, y, z - 1);
                    int var17 = world.getBlock(var8 == this.id ? x - 1 : x + 1, y, z + 1);
                    if (face == 3) {
                        var14 = -1 - var14;
                    }

                    byte var18 = 3;
                    if ((Block.IS_SOLID[var6] || Block.IS_SOLID[var16])
                            && !Block.IS_SOLID[var7]
                            && !Block.IS_SOLID[var17]) {
                        var18 = 3;
                    }

                    if ((Block.IS_SOLID[var7] || Block.IS_SOLID[var17])
                            && !Block.IS_SOLID[var6]
                            && !Block.IS_SOLID[var16]) {
                        var18 = 2;
                    }

                    return (face == var18 ? this.sprite + 16 : this.sprite + 32) + var14;
                } else {
                    return this.sprite;
                }
            } else if (face != 2 && face != 3) {
                int var10 = 0;
                if (var6 == this.id) {
                    var10 = -1;
                }

                int var11 = world.getBlock(x - 1, y, var6 == this.id ? z - 1 : z + 1);
                int var12 = world.getBlock(x + 1, y, var6 == this.id ? z - 1 : z + 1);
                if (face == 4) {
                    var10 = -1 - var10;
                }

                byte var13 = 5;
                if ((Block.IS_SOLID[var8] || Block.IS_SOLID[var11])
                        && !Block.IS_SOLID[var9]
                        && !Block.IS_SOLID[var12]) {
                    var13 = 5;
                }

                if ((Block.IS_SOLID[var9] || Block.IS_SOLID[var12])
                        && !Block.IS_SOLID[var8]
                        && !Block.IS_SOLID[var11]) {
                    var13 = 4;
                }

                return (face == var13 ? this.sprite + 16 : this.sprite + 32) + var10;
            } else {
                return this.sprite;
            }
        }
    }

    @Override
    public int getSprite(int face) {
        if (face == 1) {
            return this.sprite - 1;
        } else if (face == 0) {
            return this.sprite - 1;
        } else {
            return face == 3 ? this.sprite + 1 : this.sprite;
        }
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        int var5 = 0;
        if (world.getBlock(x - 1, y, z) == this.id) {
            var5++;
        }

        if (world.getBlock(x + 1, y, z) == this.id) {
            var5++;
        }

        if (world.getBlock(x, y, z - 1) == this.id) {
            var5++;
        }

        if (world.getBlock(x, y, z + 1) == this.id) {
            var5++;
        }

        if (var5 > 1) {
            return false;
        } else if (this.isDoubleChest(world, x - 1, y, z)) {
            return false;
        } else if (this.isDoubleChest(world, x + 1, y, z)) {
            return false;
        } else {
            return this.isDoubleChest(world, x, y, z - 1)
                    ? false
                    : !this.isDoubleChest(world, x, y, z + 1);
        }
    }

    private boolean isDoubleChest(World world, int x, int y, int z) {
        if (world.getBlock(x, y, z) != this.id) {
            return false;
        } else if (world.getBlock(x - 1, y, z) == this.id) {
            return true;
        } else if (world.getBlock(x + 1, y, z) == this.id) {
            return true;
        } else {
            return world.getBlock(x, y, z - 1) == this.id
                    ? true
                    : world.getBlock(x, y, z + 1) == this.id;
        }
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        ChestBlockEntity var5 = (ChestBlockEntity) world.getBlockEntity(x, y, z);

        for (int var6 = 0; var6 < var5.getSize(); var6++) {
            ItemStack var7 = var5.getItem(var6);
            if (var7 != null) {
                float var8 = this.random.nextFloat() * 0.8F + 0.1F;
                float var9 = this.random.nextFloat() * 0.8F + 0.1F;
                float var10 = this.random.nextFloat() * 0.8F + 0.1F;

                while (var7.size > 0) {
                    int var11 = this.random.nextInt(21) + 10;
                    if (var11 > var7.size) {
                        var11 = var7.size;
                    }

                    var7.size -= var11;
                    ItemEntity var12 =
                            new ItemEntity(
                                    world,
                                    x + var8,
                                    y + var9,
                                    z + var10,
                                    new ItemStack(var7.id, var11, var7.metadata));
                    float var13 = 0.05F;
                    var12.velocityX = (float) this.random.nextGaussian() * var13;
                    var12.velocityY = (float) this.random.nextGaussian() * var13 + 0.2F;
                    var12.velocityZ = (float) this.random.nextGaussian() * var13;
                    world.addEntity(var12);
                }
            }
        }

        super.onRemoved(world, x, y, z);
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        Object var6 = (ChestBlockEntity) world.getBlockEntity(x, y, z);
        if (world.isSolidBlock(x, y + 1, z)) {
            return true;
        } else if (world.getBlock(x - 1, y, z) == this.id && world.isSolidBlock(x - 1, y + 1, z)) {
            return true;
        } else if (world.getBlock(x + 1, y, z) == this.id && world.isSolidBlock(x + 1, y + 1, z)) {
            return true;
        } else if (world.getBlock(x, y, z - 1) == this.id && world.isSolidBlock(x, y + 1, z - 1)) {
            return true;
        } else if (world.getBlock(x, y, z + 1) == this.id && world.isSolidBlock(x, y + 1, z + 1)) {
            return true;
        } else {
            if (world.getBlock(x - 1, y, z) == this.id) {
                var6 =
                        new DoubleInventory(
                                "Large chest",
                                (ChestBlockEntity) world.getBlockEntity(x - 1, y, z),
                                (Inventory) var6);
            }

            if (world.getBlock(x + 1, y, z) == this.id) {
                var6 =
                        new DoubleInventory(
                                "Large chest",
                                (Inventory) var6,
                                (ChestBlockEntity) world.getBlockEntity(x + 1, y, z));
            }

            if (world.getBlock(x, y, z - 1) == this.id) {
                var6 =
                        new DoubleInventory(
                                "Large chest",
                                (ChestBlockEntity) world.getBlockEntity(x, y, z - 1),
                                (Inventory) var6);
            }

            if (world.getBlock(x, y, z + 1) == this.id) {
                var6 =
                        new DoubleInventory(
                                "Large chest",
                                (Inventory) var6,
                                (ChestBlockEntity) world.getBlockEntity(x, y, z + 1));
            }

            player.openChestMenu((Inventory) var6);
            return true;
        }
    }

    @Override
    protected BlockEntity createBlockEntity() {
        return new ChestBlockEntity();
    }
}
