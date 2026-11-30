package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class DoorItem extends Item {
    private Material material;

    public DoorItem(int id, Material material) {
        super(id);
        this.material = material;
        this.maxDamage = 64;
        this.maxStackSize = 1;
    }

    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        if (face != 1) {
            return false;
        } else {
            y++;
            Block var8;
            if (this.material == Material.WOOD) {
                var8 = Block.WOODEN_DOOR;
            } else {
                var8 = Block.IRON_DOOR;
            }

            if (!var8.canBePlaced(world, x, y, z)) {
                return false;
            } else {
                int var9 = MathHelper.floor((player.yaw + 180.0F) * 4.0F / 360.0F - 0.5) & 3;
                byte var10 = 0;
                byte var11 = 0;
                if (var9 == 0) {
                    var11 = 1;
                }

                if (var9 == 1) {
                    var10 = -1;
                }

                if (var9 == 2) {
                    var11 = -1;
                }

                if (var9 == 3) {
                    var10 = 1;
                }

                int var12 =
                        (world.isSolidBlock(x - var10, y, z - var11) ? 1 : 0)
                                + (world.isSolidBlock(x - var10, y + 1, z - var11) ? 1 : 0);
                int var13 =
                        (world.isSolidBlock(x + var10, y, z + var11) ? 1 : 0)
                                + (world.isSolidBlock(x + var10, y + 1, z + var11) ? 1 : 0);
                boolean var14 =
                        world.getBlock(x - var10, y, z - var11) == var8.id
                                || world.getBlock(x - var10, y + 1, z - var11) == var8.id;
                boolean var15 =
                        world.getBlock(x + var10, y, z + var11) == var8.id
                                || world.getBlock(x + var10, y + 1, z + var11) == var8.id;
                boolean var16 = false;
                if (var14 && !var15) {
                    var16 = true;
                } else if (var13 > var12) {
                    var16 = true;
                }

                if (var16) {
                    var9 = var9 - 1 & 3;
                    var9 += 4;
                }

                world.setBlock(x, y, z, var8.id);
                world.setBlockMetadata(x, y, z, var9);
                world.setBlock(x, y + 1, z, var8.id);
                world.setBlockMetadata(x, y + 1, z, var9 + 8);
                stack.size--;
                return true;
            }
        }
    }
}
