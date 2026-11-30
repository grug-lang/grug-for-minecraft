package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class RailBlock extends Block {
    protected RailBlock(int id, int sprite) {
        super(id, sprite, Material.DECORATION);
        this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.125F, 1.0F);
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
    public HitResult rayTrace(World world, int x, int y, int z, Vec3d from, Vec3d to) {
        this.updateShape((WorldView) world, x, y, z);
        return super.rayTrace(world, x, y, z, from, to);
    }

    @Override
    public void updateShape(WorldView world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        if (var5 >= 2 && var5 <= 5) {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.625F, 1.0F);
        } else {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.125F, 1.0F);
        }
    }

    @Override
    public int getSprite(int face, int metadata) {
        return metadata >= 6 ? this.sprite - 16 : this.sprite;
    }

    @Override
    public boolean isCube() {
        return false;
    }

    @Override
    public int getRenderType() {
        return 9;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 1;
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        return world.isSolidBlock(x, y - 1, z);
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        world.setBlockMetadata(x, y, z, 15);
        this.updateShape(world, x, y, z);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        int var6 = world.getBlockMetadata(x, y, z);
        boolean var7 = false;
        if (!world.isSolidBlock(x, y - 1, z)) {
            var7 = true;
        }

        if (var6 == 2 && !world.isSolidBlock(x + 1, y, z)) {
            var7 = true;
        }

        if (var6 == 3 && !world.isSolidBlock(x - 1, y, z)) {
            var7 = true;
        }

        if (var6 == 4 && !world.isSolidBlock(x, y, z - 1)) {
            var7 = true;
        }

        if (var6 == 5 && !world.isSolidBlock(x, y, z + 1)) {
            var7 = true;
        }

        if (var7) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
        } else if (neighborBlock > 0
                && Block.BY_ID[neighborBlock].isSignalSource()
                && RailBlock$RailNode.m_40175913(new RailBlock$RailNode(this, world, x, y, z))
                        == 3) {
            this.updateShape(world, x, y, z);
        }
    }

    private void updateShape(World world, int x, int y, int z) {
        new RailBlock$RailNode(this, world, x, y, z).updateState(world.hasNeighborSignal(x, y, z));
    }
}
