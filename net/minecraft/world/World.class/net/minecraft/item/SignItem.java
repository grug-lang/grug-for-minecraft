package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class SignItem extends Item {
    public SignItem(int i) {
        super(i);
        this.maxDamage = 64;
        this.maxStackSize = 1;
    }

    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        if (face == 0) {
            return false;
        } else if (!world.getMaterial(x, y, z).isSolid()) {
            return false;
        } else {
            if (face == 1) {
                y++;
            }

            if (face == 2) {
                z--;
            }

            if (face == 3) {
                z++;
            }

            if (face == 4) {
                x--;
            }

            if (face == 5) {
                x++;
            }

            if (!Block.STANDING_SIGN.canBePlaced(world, x, y, z)) {
                return false;
            } else {
                if (face == 1) {
                    world.setBlockWithMetadata(
                            x,
                            y,
                            z,
                            Block.STANDING_SIGN.id,
                            MathHelper.floor((player.yaw + 180.0F) * 16.0F / 360.0F + 0.5) & 15);
                } else {
                    world.setBlockWithMetadata(x, y, z, Block.WALL_SIGN.id, face);
                }

                stack.size--;
                player.openSignEditor((SignBlockEntity) world.getBlockEntity(x, y, z));
                return true;
            }
        }
    }
}
