package net.minecraft.block;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class FurnaceBlock extends BlockWithBlockEntity {
    private final boolean lit;

    protected FurnaceBlock(int id, boolean lit) {
        super(id, Material.STONE);
        this.lit = lit;
        this.sprite = 45;
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.FURNACE.id;
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        super.onAdded(world, x, y, z);
        this.updateFacing(world, x, y, z);
    }

    private void updateFacing(World world, int x, int y, int z) {
        int var5 = world.getBlock(x, y, z - 1);
        int var6 = world.getBlock(x, y, z + 1);
        int var7 = world.getBlock(x - 1, y, z);
        int var8 = world.getBlock(x + 1, y, z);
        byte var9 = 3;
        if (Block.IS_SOLID[var5] && !Block.IS_SOLID[var6]) {
            var9 = 3;
        }

        if (Block.IS_SOLID[var6] && !Block.IS_SOLID[var5]) {
            var9 = 2;
        }

        if (Block.IS_SOLID[var7] && !Block.IS_SOLID[var8]) {
            var9 = 5;
        }

        if (Block.IS_SOLID[var8] && !Block.IS_SOLID[var7]) {
            var9 = 4;
        }

        world.setBlockMetadata(x, y, z, var9);
    }

    @Override
    public int getSprite(WorldView world, int x, int y, int z, int face) {
        if (face == 1) {
            return Block.STONE.sprite;
        } else if (face == 0) {
            return Block.STONE.sprite;
        } else {
            int var6 = world.getBlockMetadata(x, y, z);
            if (face != var6) {
                return this.sprite;
            } else {
                return this.lit ? this.sprite + 16 : this.sprite - 1;
            }
        }
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (this.lit) {
            int var6 = world.getBlockMetadata(x, y, z);
            float var7 = x + 0.5F;
            float var8 = y + 0.0F + random.nextFloat() * 6.0F / 16.0F;
            float var9 = z + 0.5F;
            float var10 = 0.52F;
            float var11 = random.nextFloat() * 0.6F - 0.3F;
            if (var6 == 4) {
                world.addParticle("smoke", var7 - var10, var8, var9 + var11, 0.0, 0.0, 0.0);
                world.addParticle("flame", var7 - var10, var8, var9 + var11, 0.0, 0.0, 0.0);
            } else if (var6 == 5) {
                world.addParticle("smoke", var7 + var10, var8, var9 + var11, 0.0, 0.0, 0.0);
                world.addParticle("flame", var7 + var10, var8, var9 + var11, 0.0, 0.0, 0.0);
            } else if (var6 == 2) {
                world.addParticle("smoke", var7 + var11, var8, var9 - var10, 0.0, 0.0, 0.0);
                world.addParticle("flame", var7 + var11, var8, var9 - var10, 0.0, 0.0, 0.0);
            } else if (var6 == 3) {
                world.addParticle("smoke", var7 + var11, var8, var9 + var10, 0.0, 0.0, 0.0);
                world.addParticle("flame", var7 + var11, var8, var9 + var10, 0.0, 0.0, 0.0);
            }
        }
    }

    @Override
    public int getSprite(int face) {
        if (face == 1) {
            return Block.STONE.id;
        } else if (face == 0) {
            return Block.STONE.id;
        } else {
            return face == 3 ? this.sprite - 1 : this.sprite;
        }
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        FurnaceBlockEntity var6 = (FurnaceBlockEntity) world.getBlockEntity(x, y, z);
        player.openFurnaceMenu(var6);
        return true;
    }

    public static void updateLitState(boolean lit, World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        BlockEntity var6 = world.getBlockEntity(x, y, z);
        if (lit) {
            world.setBlock(x, y, z, Block.LIT_FURNACE.id);
        } else {
            world.setBlock(x, y, z, Block.FURNACE.id);
        }

        world.setBlockMetadata(x, y, z, var5);
        world.setBlockEntity(x, y, z, var6);
    }

    @Override
    protected BlockEntity createBlockEntity() {
        return new FurnaceBlockEntity();
    }
}
