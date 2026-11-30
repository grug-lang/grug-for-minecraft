package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public abstract class LiquidBlock extends Block {
    protected int decay = 1;

    protected LiquidBlock(int i, Material material) {
        super(i, (material == Material.LAVA ? 14 : 12) * 16 + 13, material);
        float var3 = 0.0F;
        float var4 = 0.0F;
        if (material == Material.LAVA) {
            this.decay = 2;
        }

        this.setShape(0.0F + var4, 0.0F + var3, 0.0F + var4, 1.0F + var4, 1.0F + var3, 1.0F + var4);
        this.setTicksRandomly(true);
    }

    public static float getHeightLoss(int state) {
        if (state >= 8) {
            state = 0;
        }

        return (state + 1) / 9.0F;
    }

    @Override
    public int getSprite(int face) {
        return face != 0 && face != 1 ? this.sprite + 1 : this.sprite;
    }

    protected int getLiquidState(World world, int x, int y, int z) {
        return world.getMaterial(x, y, z) != this.material ? -1 : world.getBlockMetadata(x, y, z);
    }

    protected int getLiquidDepth(WorldView world, int x, int y, int z) {
        if (world.getMaterial(x, y, z) != this.material) {
            return -1;
        } else {
            int var5 = world.getBlockMetadata(x, y, z);
            if (var5 >= 8) {
                var5 = 0;
            }

            return var5;
        }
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
    public boolean canRayTrace(int metadata, boolean allowLiquids) {
        return allowLiquids && metadata == 0;
    }

    @Override
    public boolean shouldRenderFace(WorldView world, int x, int y, int z, int face) {
        Material var6 = world.getMaterial(x, y, z);
        if (var6 == this.material) {
            return false;
        } else if (var6 == Material.ICE) {
            return false;
        } else {
            return face == 1 ? true : super.shouldRenderFace(world, x, y, z, face);
        }
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public int getRenderType() {
        return 4;
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return 0;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 0;
    }

    private Vec3d getFlow(WorldView world, int x, int y, int z) {
        Vec3d var5 = Vec3d.fromPool(0.0, 0.0, 0.0);
        int var6 = this.getLiquidDepth(world, x, y, z);

        for (int var7 = 0; var7 < 4; var7++) {
            int var8 = x;
            int var10 = z;
            if (var7 == 0) {
                var8 = x - 1;
            }

            if (var7 == 1) {
                var10 = z - 1;
            }

            if (var7 == 2) {
                var8++;
            }

            if (var7 == 3) {
                var10++;
            }

            int var11 = this.getLiquidDepth(world, var8, y, var10);
            if (var11 < 0) {
                if (!world.getMaterial(var8, y, var10).blocksMovement()) {
                    var11 = this.getLiquidDepth(world, var8, y - 1, var10);
                    if (var11 >= 0) {
                        int var12 = var11 - (var6 - 8);
                        var5 = var5.add((var8 - x) * var12, (y - y) * var12, (var10 - z) * var12);
                    }
                }
            } else if (var11 >= 0) {
                int var15 = var11 - var6;
                var5 = var5.add((var8 - x) * var15, (y - y) * var15, (var10 - z) * var15);
            }
        }

        if (world.getBlockMetadata(x, y, z) >= 8) {
            boolean var13 = false;
            if (var13 || this.shouldRenderFace(world, x, y, z - 1, 2)) {
                var13 = true;
            }

            if (var13 || this.shouldRenderFace(world, x, y, z + 1, 3)) {
                var13 = true;
            }

            if (var13 || this.shouldRenderFace(world, x - 1, y, z, 4)) {
                var13 = true;
            }

            if (var13 || this.shouldRenderFace(world, x + 1, y, z, 5)) {
                var13 = true;
            }

            if (var13 || this.shouldRenderFace(world, x, y + 1, z - 1, 2)) {
                var13 = true;
            }

            if (var13 || this.shouldRenderFace(world, x, y + 1, z + 1, 3)) {
                var13 = true;
            }

            if (var13 || this.shouldRenderFace(world, x - 1, y + 1, z, 4)) {
                var13 = true;
            }

            if (var13 || this.shouldRenderFace(world, x + 1, y + 1, z, 5)) {
                var13 = true;
            }

            if (var13) {
                var5 = var5.normalize().add(0.0, -6.0, 0.0);
            }
        }

        return var5.normalize();
    }

    @Override
    public void applyMaterialDrag(World world, int x, int y, int z, Entity entity, Vec3d velocity) {
        Vec3d var7 = this.getFlow(world, x, y, z);
        velocity.x = velocity.x + var7.x;
        velocity.y = velocity.y + var7.y;
        velocity.z = velocity.z + var7.z;
    }

    @Override
    public int getTickRate() {
        if (this.material == Material.WATER) {
            return 5;
        } else {
            return this.material == Material.LAVA ? 30 : 0;
        }
    }

    @Override
    public float getBrightness(WorldView world, int x, int y, int z) {
        float var5 = world.getBrightness(x, y, z);
        float var6 = world.getBrightness(x, y + 1, z);
        return var5 > var6 ? var5 : var6;
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        super.tick(world, x, y, z, random);
    }

    @Override
    public int getRenderLayer() {
        return this.material == Material.WATER ? 1 : 0;
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (this.material == Material.WATER && random.nextInt(64) == 0) {
            int var6 = world.getBlockMetadata(x, y, z);
            if (var6 > 0 && var6 < 8) {
                world.playSound(
                        x + 0.5F,
                        y + 0.5F,
                        z + 0.5F,
                        "liquid.water",
                        random.nextFloat() * 0.25F + 0.75F,
                        random.nextFloat() * 1.0F + 0.5F);
            }
        }

        if (this.material == Material.LAVA
                && world.getMaterial(x, y + 1, z) == Material.AIR
                && !world.isSolidBlock(x, y + 1, z)
                && random.nextInt(100) == 0) {
            double var12 = x + random.nextFloat();
            double var8 = y + this.maxY;
            double var10 = z + random.nextFloat();
            world.addParticle("lava", var12, var8, var10, 0.0, 0.0, 0.0);
        }
    }

    public static double getFlowAngle(WorldView world, int x, int y, int z, Material material) {
        Vec3d var5 = null;
        if (material == Material.WATER) {
            var5 = ((LiquidBlock) Block.FLOWING_WATER).getFlow(world, x, y, z);
        }

        if (material == Material.LAVA) {
            var5 = ((LiquidBlock) Block.FLOWING_LAVA).getFlow(world, x, y, z);
        }

        return var5.x == 0.0 && var5.z == 0.0
                ? -1000.0
                : Math.atan2(var5.z, var5.x) - (Math.PI / 2);
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        this.checkBlockCollisions(world, x, y, z);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        this.checkBlockCollisions(world, x, y, z);
    }

    private void checkBlockCollisions(World world, int x, int y, int z) {
        if (world.getBlock(x, y, z) == this.id) {
            if (this.material == Material.LAVA) {
                boolean var5 = false;
                if (var5 || world.getMaterial(x, y, z - 1) == Material.WATER) {
                    var5 = true;
                }

                if (var5 || world.getMaterial(x, y, z + 1) == Material.WATER) {
                    var5 = true;
                }

                if (var5 || world.getMaterial(x - 1, y, z) == Material.WATER) {
                    var5 = true;
                }

                if (var5 || world.getMaterial(x + 1, y, z) == Material.WATER) {
                    var5 = true;
                }

                if (var5 || world.getMaterial(x, y + 1, z) == Material.WATER) {
                    var5 = true;
                }

                if (var5) {
                    int var6 = world.getBlockMetadata(x, y, z);
                    if (var6 == 0) {
                        world.setBlock(x, y, z, Block.OBSIDIAN.id);
                    } else if (var6 <= 4) {
                        world.setBlock(x, y, z, Block.COBBLESTONE.id);
                    }

                    this.fizz(world, x, y, z);
                }
            }
        }
    }

    protected void fizz(World world, int x, int y, int z) {
        world.playSound(
                x + 0.5F,
                y + 0.5F,
                z + 0.5F,
                "random.fizz",
                0.5F,
                2.6F + (world.random.nextFloat() - world.random.nextFloat()) * 0.8F);

        for (int var5 = 0; var5 < 8; var5++) {
            world.addParticle(
                    "largesmoke", x + Math.random(), y + 1.2, z + Math.random(), 0.0, 0.0, 0.0);
        }
    }
}
