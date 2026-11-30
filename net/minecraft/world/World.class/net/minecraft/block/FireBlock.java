package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class FireBlock extends Block {
    private int[] flammability = new int[256];
    private int[] burnChance = new int[256];

    protected FireBlock(int id, int sprite) {
        super(id, sprite, Material.FIRE);
        this.setFlammable(Block.PLANKS.id, 5, 20);
        this.setFlammable(Block.LOG.id, 5, 5);
        this.setFlammable(Block.LEAVES.id, 30, 60);
        this.setFlammable(Block.BOOKSHELF.id, 30, 20);
        this.setFlammable(Block.TNT.id, 15, 100);
        this.setFlammable(Block.WOOL.id, 30, 60);
        this.setTicksRandomly(true);
    }

    private void setFlammable(int block, int flammability, int burnChance) {
        this.flammability[block] = flammability;
        this.burnChance[block] = burnChance;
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
        return 3;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 0;
    }

    @Override
    public int getTickRate() {
        return 10;
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        int var6 = world.getBlockMetadata(x, y, z);
        if (var6 < 15) {
            world.setBlockMetadata(x, y, z, var6 + 1);
            world.scheduleTick(x, y, z, this.id);
        }

        if (!this.hasFlammableNeighbor(world, x, y, z)) {
            if (!world.isSolidBlock(x, y - 1, z) || var6 > 3) {
                world.setBlock(x, y, z, 0);
            }
        } else if (!this.isFlammable(world, x, y - 1, z) && var6 == 15 && random.nextInt(4) == 0) {
            world.setBlock(x, y, z, 0);
        } else {
            if (var6 % 2 == 0 && var6 > 2) {
                this.burnNeighbor(world, x + 1, y, z, 300, random);
                this.burnNeighbor(world, x - 1, y, z, 300, random);
                this.burnNeighbor(world, x, y - 1, z, 200, random);
                this.burnNeighbor(world, x, y + 1, z, 250, random);
                this.burnNeighbor(world, x, y, z - 1, 300, random);
                this.burnNeighbor(world, x, y, z + 1, 300, random);

                for (int var7 = x - 1; var7 <= x + 1; var7++) {
                    for (int var8 = z - 1; var8 <= z + 1; var8++) {
                        for (int var9 = y - 1; var9 <= y + 4; var9++) {
                            if (var7 != x || var9 != y || var8 != z) {
                                int var10 = 100;
                                if (var9 > y + 1) {
                                    var10 += (var9 - (y + 1)) * 100;
                                }

                                int var11 = this.getSpreadChance(world, var7, var9, var8);
                                if (var11 > 0 && random.nextInt(var10) <= var11) {
                                    world.setBlock(var7, var9, var8, this.id);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private void burnNeighbor(World world, int x, int y, int z, int chance, Random random) {
        int var7 = this.burnChance[world.getBlock(x, y, z)];
        if (random.nextInt(chance) < var7) {
            boolean var8 = world.getBlock(x, y, z) == Block.TNT.id;
            if (random.nextInt(2) == 0) {
                world.setBlock(x, y, z, this.id);
            } else {
                world.setBlock(x, y, z, 0);
            }

            if (var8) {
                Block.TNT.onBroken(world, x, y, z, 0);
            }
        }
    }

    private boolean hasFlammableNeighbor(World world, int x, int y, int z) {
        if (this.isFlammable(world, x + 1, y, z)) {
            return true;
        } else if (this.isFlammable(world, x - 1, y, z)) {
            return true;
        } else if (this.isFlammable(world, x, y - 1, z)) {
            return true;
        } else if (this.isFlammable(world, x, y + 1, z)) {
            return true;
        } else {
            return this.isFlammable(world, x, y, z - 1)
                    ? true
                    : this.isFlammable(world, x, y, z + 1);
        }
    }

    private int getSpreadChance(World world, int x, int y, int z) {
        int var5 = 0;
        if (world.getBlock(x, y, z) != 0) {
            return 0;
        } else {
            var5 = this.getFlammability(world, x + 1, y, z, var5);
            var5 = this.getFlammability(world, x - 1, y, z, var5);
            var5 = this.getFlammability(world, x, y - 1, z, var5);
            var5 = this.getFlammability(world, x, y + 1, z, var5);
            var5 = this.getFlammability(world, x, y, z - 1, var5);
            return this.getFlammability(world, x, y, z + 1, var5);
        }
    }

    @Override
    public boolean canRayTrace() {
        return false;
    }

    public boolean isFlammable(WorldView world, int x, int y, int z) {
        return this.flammability[world.getBlock(x, y, z)] > 0;
    }

    public int getFlammability(World world, int x, int y, int z, int min) {
        int var6 = this.flammability[world.getBlock(x, y, z)];
        return var6 > min ? var6 : min;
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        return world.isSolidBlock(x, y - 1, z) || this.hasFlammableNeighbor(world, x, y, z);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        if (!world.isSolidBlock(x, y - 1, z) && !this.hasFlammableNeighbor(world, x, y, z)) {
            world.setBlock(x, y, z, 0);
        }
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        if (!world.isSolidBlock(x, y - 1, z) && !this.hasFlammableNeighbor(world, x, y, z)) {
            world.setBlock(x, y, z, 0);
        } else {
            world.scheduleTick(x, y, z, this.id);
        }
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (random.nextInt(24) == 0) {
            world.playSound(
                    x + 0.5F,
                    y + 0.5F,
                    z + 0.5F,
                    "fire.fire",
                    1.0F + random.nextFloat(),
                    random.nextFloat() * 0.7F + 0.3F);
        }

        if (!world.isSolidBlock(x, y - 1, z) && !Block.FIRE.isFlammable(world, x, y - 1, z)) {
            if (Block.FIRE.isFlammable(world, x - 1, y, z)) {
                for (int var10 = 0; var10 < 2; var10++) {
                    float var15 = x + random.nextFloat() * 0.1F;
                    float var20 = y + random.nextFloat();
                    float var25 = z + random.nextFloat();
                    world.addParticle("largesmoke", var15, var20, var25, 0.0, 0.0, 0.0);
                }
            }

            if (Block.FIRE.isFlammable(world, x + 1, y, z)) {
                for (int var11 = 0; var11 < 2; var11++) {
                    float var16 = x + 1 - random.nextFloat() * 0.1F;
                    float var21 = y + random.nextFloat();
                    float var26 = z + random.nextFloat();
                    world.addParticle("largesmoke", var16, var21, var26, 0.0, 0.0, 0.0);
                }
            }

            if (Block.FIRE.isFlammable(world, x, y, z - 1)) {
                for (int var12 = 0; var12 < 2; var12++) {
                    float var17 = x + random.nextFloat();
                    float var22 = y + random.nextFloat();
                    float var27 = z + random.nextFloat() * 0.1F;
                    world.addParticle("largesmoke", var17, var22, var27, 0.0, 0.0, 0.0);
                }
            }

            if (Block.FIRE.isFlammable(world, x, y, z + 1)) {
                for (int var13 = 0; var13 < 2; var13++) {
                    float var18 = x + random.nextFloat();
                    float var23 = y + random.nextFloat();
                    float var28 = z + 1 - random.nextFloat() * 0.1F;
                    world.addParticle("largesmoke", var18, var23, var28, 0.0, 0.0, 0.0);
                }
            }

            if (Block.FIRE.isFlammable(world, x, y + 1, z)) {
                for (int var14 = 0; var14 < 2; var14++) {
                    float var19 = x + random.nextFloat();
                    float var24 = y + 1 - random.nextFloat() * 0.1F;
                    float var29 = z + random.nextFloat();
                    world.addParticle("largesmoke", var19, var24, var29, 0.0, 0.0, 0.0);
                }
            }
        } else {
            for (int var6 = 0; var6 < 3; var6++) {
                float var7 = x + random.nextFloat();
                float var8 = y + random.nextFloat() * 0.5F + 0.5F;
                float var9 = z + random.nextFloat();
                world.addParticle("largesmoke", var7, var8, var9, 0.0, 0.0, 0.0);
            }
        }
    }
}
