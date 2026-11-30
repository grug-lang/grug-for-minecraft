package net.minecraft.block;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class SignBlock extends BlockWithBlockEntity {
    private Class blockEntityType;
    private boolean standing;

    protected SignBlock(int id, Class blockEntityType, boolean standing) {
        super(id, Material.WOOD);
        this.standing = standing;
        this.sprite = 4;
        this.blockEntityType = blockEntityType;
        float var4 = 0.25F;
        float var5 = 1.0F;
        this.setShape(0.5F - var4, 0.0F, 0.5F - var4, 0.5F + var4, var5, 0.5F + var4);
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public Box getOutlineShape(World world, int x, int y, int z) {
        this.updateShape(world, x, y, z);
        return super.getOutlineShape(world, x, y, z);
    }

    @Override
    public void updateShape(WorldView world, int x, int y, int z) {
        if (!this.standing) {
            int var5 = world.getBlockMetadata(x, y, z);
            float var6 = 0.28125F;
            float var7 = 0.78125F;
            float var8 = 0.0F;
            float var9 = 1.0F;
            float var10 = 0.125F;
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            if (var5 == 2) {
                this.setShape(var8, var6, 1.0F - var10, var9, var7, 1.0F);
            }

            if (var5 == 3) {
                this.setShape(var8, var6, 0.0F, var9, var7, var10);
            }

            if (var5 == 4) {
                this.setShape(1.0F - var10, var6, var8, 1.0F, var7, var9);
            }

            if (var5 == 5) {
                this.setShape(0.0F, var6, var8, var10, var7, var9);
            }
        }
    }

    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean isCube() {
        return false;
    }

    @Override
    public boolean isSolid() {
        return false;
    }

    @Override
    protected BlockEntity createBlockEntity() {
        try {
            return (BlockEntity) this.blockEntityType.newInstance();
        } catch (Exception var2) {
            throw new RuntimeException(var2);
        }
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Item.SIGN.id;
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        boolean var6 = false;
        if (this.standing) {
            if (!world.getMaterial(x, y - 1, z).isSolid()) {
                var6 = true;
            }
        } else {
            int var7 = world.getBlockMetadata(x, y, z);
            var6 = true;
            if (var7 == 2 && world.getMaterial(x, y, z + 1).isSolid()) {
                var6 = false;
            }

            if (var7 == 3 && world.getMaterial(x, y, z - 1).isSolid()) {
                var6 = false;
            }

            if (var7 == 4 && world.getMaterial(x + 1, y, z).isSolid()) {
                var6 = false;
            }

            if (var7 == 5 && world.getMaterial(x - 1, y, z).isSolid()) {
                var6 = false;
            }
        }

        if (var6) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
        }

        super.neighborChanged(world, x, y, z, neighborBlock);
    }
}
