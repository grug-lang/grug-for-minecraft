package net.minecraft.block;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.ArrayList;
import java.util.Random;

public class StairsBlock extends Block {
    private Block baseBlock;

    protected StairsBlock(int id, Block baseBlock) {
        super(id, baseBlock.sprite, baseBlock.material);
        this.baseBlock = baseBlock;
        this.setStrength(baseBlock.miningTime);
        this.setBlastResistance(baseBlock.blastResistance / 3.0F);
        this.setSounds(baseBlock.sounds);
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
        return 10;
    }

    @Override
    public boolean shouldRenderFace(WorldView world, int x, int y, int z, int face) {
        return super.shouldRenderFace(world, x, y, z, face);
    }

    @Override
    public void addCollisions(World world, int x, int y, int z, Box shape, ArrayList collisions) {
        int var7 = world.getBlockMetadata(x, y, z);
        if (var7 == 0) {
            this.setShape(0.0F, 0.0F, 0.0F, 0.5F, 0.5F, 1.0F);
            super.addCollisions(world, x, y, z, shape, collisions);
            this.setShape(0.5F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            super.addCollisions(world, x, y, z, shape, collisions);
        } else if (var7 == 1) {
            this.setShape(0.0F, 0.0F, 0.0F, 0.5F, 1.0F, 1.0F);
            super.addCollisions(world, x, y, z, shape, collisions);
            this.setShape(0.5F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
            super.addCollisions(world, x, y, z, shape, collisions);
        } else if (var7 == 2) {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 0.5F);
            super.addCollisions(world, x, y, z, shape, collisions);
            this.setShape(0.0F, 0.0F, 0.5F, 1.0F, 1.0F, 1.0F);
            super.addCollisions(world, x, y, z, shape, collisions);
        } else if (var7 == 3) {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.5F);
            super.addCollisions(world, x, y, z, shape, collisions);
            this.setShape(0.0F, 0.0F, 0.5F, 1.0F, 0.5F, 1.0F);
            super.addCollisions(world, x, y, z, shape, collisions);
        }

        this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        if (!world.isMultiplayer) {
            if (world.getMaterial(x, y + 1, z).isSolid()) {
                world.setBlock(x, y, z, this.baseBlock.id);
            } else {
                this.updateShape(world, x, y, z);
                this.updateShape(world, x + 1, y - 1, z);
                this.updateShape(world, x - 1, y - 1, z);
                this.updateShape(world, x, y - 1, z - 1);
                this.updateShape(world, x, y - 1, z + 1);
                this.updateShape(world, x + 1, y + 1, z);
                this.updateShape(world, x - 1, y + 1, z);
                this.updateShape(world, x, y + 1, z - 1);
                this.updateShape(world, x, y + 1, z + 1);
            }

            this.baseBlock.neighborChanged(world, x, y, z, neighborBlock);
        }
    }

    private void updateShape(World world, int x, int y, int z) {
        if (this.isStairsBlock(world, x, y, z)) {
            byte var5 = -1;
            if (this.isStairsBlock(world, x + 1, y + 1, z)) {
                var5 = 0;
            }

            if (this.isStairsBlock(world, x - 1, y + 1, z)) {
                var5 = 1;
            }

            if (this.isStairsBlock(world, x, y + 1, z + 1)) {
                var5 = 2;
            }

            if (this.isStairsBlock(world, x, y + 1, z - 1)) {
                var5 = 3;
            }

            if (var5 < 0) {
                if (this.isSolidBlock(world, x + 1, y, z)
                        && !this.isSolidBlock(world, x - 1, y, z)) {
                    var5 = 0;
                }

                if (this.isSolidBlock(world, x - 1, y, z)
                        && !this.isSolidBlock(world, x + 1, y, z)) {
                    var5 = 1;
                }

                if (this.isSolidBlock(world, x, y, z + 1)
                        && !this.isSolidBlock(world, x, y, z - 1)) {
                    var5 = 2;
                }

                if (this.isSolidBlock(world, x, y, z - 1)
                        && !this.isSolidBlock(world, x, y, z + 1)) {
                    var5 = 3;
                }
            }

            if (var5 < 0) {
                if (this.isStairsBlock(world, x - 1, y - 1, z)) {
                    var5 = 0;
                }

                if (this.isStairsBlock(world, x + 1, y - 1, z)) {
                    var5 = 1;
                }

                if (this.isStairsBlock(world, x, y - 1, z - 1)) {
                    var5 = 2;
                }

                if (this.isStairsBlock(world, x, y - 1, z + 1)) {
                    var5 = 3;
                }
            }

            if (var5 >= 0) {
                world.setBlockMetadata(x, y, z, var5);
            }
        }
    }

    private boolean isSolidBlock(World world, int x, int y, int z) {
        return world.getMaterial(x, y, z).isSolid();
    }

    private boolean isStairsBlock(World world, int x, int y, int z) {
        int var5 = world.getBlock(x, y, z);
        return var5 == 0 ? false : Block.BY_ID[var5].getRenderType() == 10;
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        this.baseBlock.randomDisplayTick(world, x, y, z, random);
    }

    @Override
    public void startMining(World world, int x, int y, int z, PlayerEntity player) {
        this.baseBlock.startMining(world, x, y, z, player);
    }

    @Override
    public void onBroken(World world, int x, int y, int z, int metadata) {
        this.baseBlock.onBroken(world, x, y, z, metadata);
    }

    @Override
    public float getBrightness(WorldView world, int x, int y, int z) {
        return this.baseBlock.getBrightness(world, x, y, z);
    }

    @Override
    public float getBlastResistance(Entity entity) {
        return this.baseBlock.getBlastResistance(entity);
    }

    @Override
    public int getRenderLayer() {
        return this.baseBlock.getRenderLayer();
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return this.baseBlock.getDropItem(metadata, random);
    }

    @Override
    public int getBaseDropCount(Random random) {
        return this.baseBlock.getBaseDropCount(random);
    }

    @Override
    public int getSprite(int face, int metadata) {
        return this.baseBlock.getSprite(face, metadata);
    }

    @Override
    public int getSprite(int face) {
        return this.baseBlock.getSprite(face);
    }

    @Override
    public int getSprite(WorldView world, int x, int y, int z, int face) {
        return this.baseBlock.getSprite(world, x, y, z, face);
    }

    @Override
    public int getTickRate() {
        return this.baseBlock.getTickRate();
    }

    @Override
    public Box getOutlineShape(World world, int x, int y, int z) {
        return this.baseBlock.getOutlineShape(world, x, y, z);
    }

    @Override
    public void applyMaterialDrag(World world, int x, int y, int z, Entity entity, Vec3d velocity) {
        this.baseBlock.applyMaterialDrag(world, x, y, z, entity, velocity);
    }

    @Override
    public boolean canRayTrace() {
        return this.baseBlock.canRayTrace();
    }

    @Override
    public boolean canRayTrace(int metadata, boolean allowLiquids) {
        return this.baseBlock.canRayTrace(metadata, allowLiquids);
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        return this.baseBlock.canBePlaced(world, x, y, z);
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        this.neighborChanged(world, x, y, z, 0);
        this.baseBlock.onAdded(world, x, y, z);
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        this.baseBlock.onRemoved(world, x, y, z);
    }

    @Override
    public void dropItems(World world, int x, int y, int z, int metadata, float luck) {
        this.baseBlock.dropItems(world, x, y, z, metadata, luck);
    }

    @Override
    public void dropItems(World world, int x, int y, int z, int metadata) {
        this.baseBlock.dropItems(world, x, y, z, metadata);
    }

    @Override
    public void onSteppedOn(World world, int x, int y, int z, Entity entity) {
        this.baseBlock.onSteppedOn(world, x, y, z, entity);
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        this.baseBlock.tick(world, x, y, z, random);
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        return this.baseBlock.use(world, x, y, z, player);
    }

    @Override
    public void onExploded(World world, int x, int y, int z) {
        this.baseBlock.onExploded(world, x, y, z);
    }
}
