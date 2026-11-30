package net.minecraft.client.render.block;

import net.minecraft.block.Block;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LiquidBlock;
import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.block.material.Material;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import org.lwjgl.opengl.GL11;

public class BlockRenderer {
    private WorldView world;
    private int forcedSprite = -1;
    private boolean renderFlipped = false;
    private boolean renderFaceAlways = false;

    public BlockRenderer(WorldView world) {
        this.world = world;
    }

    public BlockRenderer() {}

    public void renderMiningProgress(Block block, int x, int y, int z, int sprite) {
        this.forcedSprite = sprite;
        this.tesselateInWorld(block, x, y, z);
        this.forcedSprite = -1;
    }

    public boolean tesselateInWorld(Block block, int x, int y, int z) {
        int var5 = block.getRenderType();
        block.updateShape(this.world, x, y, z);
        if (var5 == 0) {
            return this.tesselateBlock(block, x, y, z);
        } else if (var5 == 4) {
            return this.tesselateLiquid(block, x, y, z);
        } else if (var5 == 13) {
            return this.tesselateCactus(block, x, y, z);
        } else if (var5 == 1) {
            return this.tesselateCross(block, x, y, z);
        } else if (var5 == 6) {
            return this.tesselatePlant(block, x, y, z);
        } else if (var5 == 2) {
            return this.tesselateTorch(block, x, y, z);
        } else if (var5 == 3) {
            return this.tesselateFire(block, x, y, z);
        } else if (var5 == 5) {
            return this.tesselateRedstoneWire(block, x, y, z);
        } else if (var5 == 8) {
            return this.tesselateLadder(block, x, y, z);
        } else if (var5 == 7) {
            return this.tesselateDoor(block, x, y, z);
        } else if (var5 == 9) {
            return this.tesselateRail(block, x, y, z);
        } else if (var5 == 10) {
            return this.tesselateStairs(block, x, y, z);
        } else if (var5 == 11) {
            return this.tesselateFence(block, x, y, z);
        } else {
            return var5 == 12 ? this.tesselateLever(block, x, y, z) : false;
        }
    }

    public boolean tesselateTorch(Block block, int x, int y, int z) {
        int var5 = this.world.getBlockMetadata(x, y, z);
        Tesselator var6 = Tesselator.INSTANCE;
        float var7 = block.getBrightness(this.world, x, y, z);
        if (Block.LIGHT[block.id] > 0) {
            var7 = 1.0F;
        }

        var6.color(var7, var7, var7);
        double var8 = 0.4F;
        double var10 = 0.5 - var8;
        double var12 = 0.2F;
        if (var5 == 1) {
            this.tesselateTorch(block, x - var10, y + var12, z, -var8, 0.0);
        } else if (var5 == 2) {
            this.tesselateTorch(block, x + var10, y + var12, z, var8, 0.0);
        } else if (var5 == 3) {
            this.tesselateTorch(block, x, y + var12, z - var10, 0.0, -var8);
        } else if (var5 == 4) {
            this.tesselateTorch(block, x, y + var12, z + var10, 0.0, var8);
        } else {
            this.tesselateTorch(block, x, y, z, 0.0, 0.0);
        }

        return true;
    }

    public boolean tesselateLever(Block block, int x, int y, int z) {
        int var5 = this.world.getBlockMetadata(x, y, z);
        int var6 = var5 & 7;
        boolean var7 = (var5 & 8) > 0;
        Tesselator var8 = Tesselator.INSTANCE;
        boolean var9 = this.forcedSprite >= 0;
        if (!var9) {
            this.forcedSprite = Block.COBBLESTONE.sprite;
        }

        float var10 = 0.25F;
        float var11 = 0.1875F;
        float var12 = 0.1875F;
        if (var6 == 5) {
            block.setShape(0.5F - var11, 0.0F, 0.5F - var10, 0.5F + var11, var12, 0.5F + var10);
        } else if (var6 == 6) {
            block.setShape(0.5F - var10, 0.0F, 0.5F - var11, 0.5F + var10, var12, 0.5F + var11);
        } else if (var6 == 4) {
            block.setShape(
                    0.5F - var11, 0.5F - var10, 1.0F - var12, 0.5F + var11, 0.5F + var10, 1.0F);
        } else if (var6 == 3) {
            block.setShape(0.5F - var11, 0.5F - var10, 0.0F, 0.5F + var11, 0.5F + var10, var12);
        } else if (var6 == 2) {
            block.setShape(
                    1.0F - var12, 0.5F - var10, 0.5F - var11, 1.0F, 0.5F + var10, 0.5F + var11);
        } else if (var6 == 1) {
            block.setShape(0.0F, 0.5F - var10, 0.5F - var11, var12, 0.5F + var10, 0.5F + var11);
        }

        this.tesselateBlock(block, x, y, z);
        if (!var9) {
            this.forcedSprite = -1;
        }

        float var13 = block.getBrightness(this.world, x, y, z);
        if (Block.LIGHT[block.id] > 0) {
            var13 = 1.0F;
        }

        var8.color(var13, var13, var13);
        int var14 = block.getSprite(0);
        if (this.forcedSprite >= 0) {
            var14 = this.forcedSprite;
        }

        int var15 = (var14 & 15) << 4;
        int var16 = var14 & 240;
        float var17 = var15 / 256.0F;
        float var18 = (var15 + 15.99F) / 256.0F;
        float var19 = var16 / 256.0F;
        float var20 = (var16 + 15.99F) / 256.0F;
        Vec3d[] var21 = new Vec3d[8];
        float var22 = 0.0625F;
        float var23 = 0.0625F;
        float var24 = 0.625F;
        var21[0] = Vec3d.fromPool(-var22, 0.0, -var23);
        var21[1] = Vec3d.fromPool(var22, 0.0, -var23);
        var21[2] = Vec3d.fromPool(var22, 0.0, var23);
        var21[3] = Vec3d.fromPool(-var22, 0.0, var23);
        var21[4] = Vec3d.fromPool(-var22, var24, -var23);
        var21[5] = Vec3d.fromPool(var22, var24, -var23);
        var21[6] = Vec3d.fromPool(var22, var24, var23);
        var21[7] = Vec3d.fromPool(-var22, var24, var23);

        for (int var25 = 0; var25 < 8; var25++) {
            if (var7) {
                var21[var25].z -= 0.0625;
                var21[var25].rotateX((float) Math.PI * 2.0F / 9.0F);
            } else {
                var21[var25].z += 0.0625;
                var21[var25].rotateX((float) -Math.PI * 2.0F / 9.0F);
            }

            if (var6 == 6) {
                var21[var25].rotateY((float) (Math.PI / 2));
            }

            if (var6 < 5) {
                var21[var25].y -= 0.375;
                var21[var25].rotateX((float) (Math.PI / 2));
                if (var6 == 4) {
                    var21[var25].rotateY(0.0F);
                }

                if (var6 == 3) {
                    var21[var25].rotateY((float) Math.PI);
                }

                if (var6 == 2) {
                    var21[var25].rotateY((float) (Math.PI / 2));
                }

                if (var6 == 1) {
                    var21[var25].rotateY((float) (-Math.PI / 2));
                }

                var21[var25].x += x + 0.5;
                var21[var25].y += y + 0.5F;
                var21[var25].z += z + 0.5;
            } else {
                var21[var25].x += x + 0.5;
                var21[var25].y += y + 0.125F;
                var21[var25].z += z + 0.5;
            }
        }

        Vec3d var30 = null;
        Vec3d var26 = null;
        Vec3d var27 = null;
        Vec3d var28 = null;

        for (int var29 = 0; var29 < 6; var29++) {
            if (var29 == 0) {
                var17 = (var15 + 7) / 256.0F;
                var18 = (var15 + 9 - 0.01F) / 256.0F;
                var19 = (var16 + 6) / 256.0F;
                var20 = (var16 + 8 - 0.01F) / 256.0F;
            } else if (var29 == 2) {
                var17 = (var15 + 7) / 256.0F;
                var18 = (var15 + 9 - 0.01F) / 256.0F;
                var19 = (var16 + 6) / 256.0F;
                var20 = (var16 + 16 - 0.01F) / 256.0F;
            }

            if (var29 == 0) {
                var30 = var21[0];
                var26 = var21[1];
                var27 = var21[2];
                var28 = var21[3];
            } else if (var29 == 1) {
                var30 = var21[7];
                var26 = var21[6];
                var27 = var21[5];
                var28 = var21[4];
            } else if (var29 == 2) {
                var30 = var21[1];
                var26 = var21[0];
                var27 = var21[4];
                var28 = var21[5];
            } else if (var29 == 3) {
                var30 = var21[2];
                var26 = var21[1];
                var27 = var21[5];
                var28 = var21[6];
            } else if (var29 == 4) {
                var30 = var21[3];
                var26 = var21[2];
                var27 = var21[6];
                var28 = var21[7];
            } else if (var29 == 5) {
                var30 = var21[0];
                var26 = var21[3];
                var27 = var21[7];
                var28 = var21[4];
            }

            var8.vertex(var30.x, var30.y, var30.z, var17, var20);
            var8.vertex(var26.x, var26.y, var26.z, var18, var20);
            var8.vertex(var27.x, var27.y, var27.z, var18, var19);
            var8.vertex(var28.x, var28.y, var28.z, var17, var19);
        }

        return true;
    }

    public boolean tesselateFire(Block block, int x, int y, int z) {
        Tesselator var5 = Tesselator.INSTANCE;
        int var6 = block.getSprite(0);
        if (this.forcedSprite >= 0) {
            var6 = this.forcedSprite;
        }

        float var7 = block.getBrightness(this.world, x, y, z);
        var5.color(var7, var7, var7);
        int var8 = (var6 & 15) << 4;
        int var9 = var6 & 240;
        double var10 = var8 / 256.0F;
        double var12 = (var8 + 15.99F) / 256.0F;
        double var14 = var9 / 256.0F;
        double var16 = (var9 + 15.99F) / 256.0F;
        float var18 = 1.4F;
        if (!this.world.isSolidBlock(x, y - 1, z)
                && !Block.FIRE.isFlammable(this.world, x, y - 1, z)) {
            float var60 = 0.2F;
            float var20 = 0.0625F;
            if ((x + y + z & 1) == 1) {
                var10 = var8 / 256.0F;
                var12 = (var8 + 15.99F) / 256.0F;
                var14 = (var9 + 16) / 256.0F;
                var16 = (var9 + 15.99F + 16.0F) / 256.0F;
            }

            if ((x / 2 + y / 2 + z / 2 & 1) == 1) {
                double var62 = var12;
                var12 = var10;
                var10 = var62;
            }

            if (Block.FIRE.isFlammable(this.world, x - 1, y, z)) {
                var5.vertex(x + var60, y + var18 + var20, z + 1, var12, var14);
                var5.vertex(x + 0, y + 0 + var20, z + 1, var12, var16);
                var5.vertex(x + 0, y + 0 + var20, z + 0, var10, var16);
                var5.vertex(x + var60, y + var18 + var20, z + 0, var10, var14);
                var5.vertex(x + var60, y + var18 + var20, z + 0, var10, var14);
                var5.vertex(x + 0, y + 0 + var20, z + 0, var10, var16);
                var5.vertex(x + 0, y + 0 + var20, z + 1, var12, var16);
                var5.vertex(x + var60, y + var18 + var20, z + 1, var12, var14);
            }

            if (Block.FIRE.isFlammable(this.world, x + 1, y, z)) {
                var5.vertex(x + 1 - var60, y + var18 + var20, z + 0, var10, var14);
                var5.vertex(x + 1 - 0, y + 0 + var20, z + 0, var10, var16);
                var5.vertex(x + 1 - 0, y + 0 + var20, z + 1, var12, var16);
                var5.vertex(x + 1 - var60, y + var18 + var20, z + 1, var12, var14);
                var5.vertex(x + 1 - var60, y + var18 + var20, z + 1, var12, var14);
                var5.vertex(x + 1 - 0, y + 0 + var20, z + 1, var12, var16);
                var5.vertex(x + 1 - 0, y + 0 + var20, z + 0, var10, var16);
                var5.vertex(x + 1 - var60, y + var18 + var20, z + 0, var10, var14);
            }

            if (Block.FIRE.isFlammable(this.world, x, y, z - 1)) {
                var5.vertex(x + 0, y + var18 + var20, z + var60, var12, var14);
                var5.vertex(x + 0, y + 0 + var20, z + 0, var12, var16);
                var5.vertex(x + 1, y + 0 + var20, z + 0, var10, var16);
                var5.vertex(x + 1, y + var18 + var20, z + var60, var10, var14);
                var5.vertex(x + 1, y + var18 + var20, z + var60, var10, var14);
                var5.vertex(x + 1, y + 0 + var20, z + 0, var10, var16);
                var5.vertex(x + 0, y + 0 + var20, z + 0, var12, var16);
                var5.vertex(x + 0, y + var18 + var20, z + var60, var12, var14);
            }

            if (Block.FIRE.isFlammable(this.world, x, y, z + 1)) {
                var5.vertex(x + 1, y + var18 + var20, z + 1 - var60, var10, var14);
                var5.vertex(x + 1, y + 0 + var20, z + 1 - 0, var10, var16);
                var5.vertex(x + 0, y + 0 + var20, z + 1 - 0, var12, var16);
                var5.vertex(x + 0, y + var18 + var20, z + 1 - var60, var12, var14);
                var5.vertex(x + 0, y + var18 + var20, z + 1 - var60, var12, var14);
                var5.vertex(x + 0, y + 0 + var20, z + 1 - 0, var12, var16);
                var5.vertex(x + 1, y + 0 + var20, z + 1 - 0, var10, var16);
                var5.vertex(x + 1, y + var18 + var20, z + 1 - var60, var10, var14);
            }

            if (Block.FIRE.isFlammable(this.world, x, y + 1, z)) {
                double var63 = x + 0.5 + 0.5;
                double var65 = x + 0.5 - 0.5;
                double var67 = z + 0.5 + 0.5;
                double var69 = z + 0.5 - 0.5;
                double var71 = x + 0.5 - 0.5;
                double var73 = x + 0.5 + 0.5;
                double var75 = z + 0.5 - 0.5;
                double var35 = z + 0.5 + 0.5;
                var10 = var8 / 256.0F;
                var12 = (var8 + 15.99F) / 256.0F;
                var14 = var9 / 256.0F;
                var16 = (var9 + 15.99F) / 256.0F;
                y++;
                var18 = -0.2F;
                if ((x + y + z & 1) == 0) {
                    var5.vertex(var71, y + var18, z + 0, var12, var14);
                    var5.vertex(var63, y + 0, z + 0, var12, var16);
                    var5.vertex(var63, y + 0, z + 1, var10, var16);
                    var5.vertex(var71, y + var18, z + 1, var10, var14);
                    var10 = var8 / 256.0F;
                    var12 = (var8 + 15.99F) / 256.0F;
                    var14 = (var9 + 16) / 256.0F;
                    var16 = (var9 + 15.99F + 16.0F) / 256.0F;
                    var5.vertex(var73, y + var18, z + 1, var12, var14);
                    var5.vertex(var65, y + 0, z + 1, var12, var16);
                    var5.vertex(var65, y + 0, z + 0, var10, var16);
                    var5.vertex(var73, y + var18, z + 0, var10, var14);
                } else {
                    var5.vertex(x + 0, y + var18, var35, var12, var14);
                    var5.vertex(x + 0, y + 0, var69, var12, var16);
                    var5.vertex(x + 1, y + 0, var69, var10, var16);
                    var5.vertex(x + 1, y + var18, var35, var10, var14);
                    var10 = var8 / 256.0F;
                    var12 = (var8 + 15.99F) / 256.0F;
                    var14 = (var9 + 16) / 256.0F;
                    var16 = (var9 + 15.99F + 16.0F) / 256.0F;
                    var5.vertex(x + 1, y + var18, var75, var12, var14);
                    var5.vertex(x + 1, y + 0, var67, var12, var16);
                    var5.vertex(x + 0, y + 0, var67, var10, var16);
                    var5.vertex(x + 0, y + var18, var75, var10, var14);
                }
            }
        } else {
            double var19 = x + 0.5 + 0.2;
            double var21 = x + 0.5 - 0.2;
            double var23 = z + 0.5 + 0.2;
            double var25 = z + 0.5 - 0.2;
            double var27 = x + 0.5 - 0.3;
            double var29 = x + 0.5 + 0.3;
            double var31 = z + 0.5 - 0.3;
            double var33 = z + 0.5 + 0.3;
            var5.vertex(var27, y + var18, z + 1, var12, var14);
            var5.vertex(var19, y + 0, z + 1, var12, var16);
            var5.vertex(var19, y + 0, z + 0, var10, var16);
            var5.vertex(var27, y + var18, z + 0, var10, var14);
            var5.vertex(var29, y + var18, z + 0, var12, var14);
            var5.vertex(var21, y + 0, z + 0, var12, var16);
            var5.vertex(var21, y + 0, z + 1, var10, var16);
            var5.vertex(var29, y + var18, z + 1, var10, var14);
            var10 = var8 / 256.0F;
            var12 = (var8 + 15.99F) / 256.0F;
            var14 = (var9 + 16) / 256.0F;
            var16 = (var9 + 15.99F + 16.0F) / 256.0F;
            var5.vertex(x + 1, y + var18, var33, var12, var14);
            var5.vertex(x + 1, y + 0, var25, var12, var16);
            var5.vertex(x + 0, y + 0, var25, var10, var16);
            var5.vertex(x + 0, y + var18, var33, var10, var14);
            var5.vertex(x + 0, y + var18, var31, var12, var14);
            var5.vertex(x + 0, y + 0, var23, var12, var16);
            var5.vertex(x + 1, y + 0, var23, var10, var16);
            var5.vertex(x + 1, y + var18, var31, var10, var14);
            var19 = x + 0.5 - 0.5;
            var21 = x + 0.5 + 0.5;
            var23 = z + 0.5 - 0.5;
            var25 = z + 0.5 + 0.5;
            var27 = x + 0.5 - 0.4;
            var29 = x + 0.5 + 0.4;
            var31 = z + 0.5 - 0.4;
            var33 = z + 0.5 + 0.4;
            var5.vertex(var27, y + var18, z + 0, var10, var14);
            var5.vertex(var19, y + 0, z + 0, var10, var16);
            var5.vertex(var19, y + 0, z + 1, var12, var16);
            var5.vertex(var27, y + var18, z + 1, var12, var14);
            var5.vertex(var29, y + var18, z + 1, var10, var14);
            var5.vertex(var21, y + 0, z + 1, var10, var16);
            var5.vertex(var21, y + 0, z + 0, var12, var16);
            var5.vertex(var29, y + var18, z + 0, var12, var14);
            var10 = var8 / 256.0F;
            var12 = (var8 + 15.99F) / 256.0F;
            var14 = var9 / 256.0F;
            var16 = (var9 + 15.99F) / 256.0F;
            var5.vertex(x + 0, y + var18, var33, var10, var14);
            var5.vertex(x + 0, y + 0, var25, var10, var16);
            var5.vertex(x + 1, y + 0, var25, var12, var16);
            var5.vertex(x + 1, y + var18, var33, var12, var14);
            var5.vertex(x + 1, y + var18, var31, var10, var14);
            var5.vertex(x + 1, y + 0, var23, var10, var16);
            var5.vertex(x + 0, y + 0, var23, var12, var16);
            var5.vertex(x + 0, y + var18, var31, var12, var14);
        }

        return true;
    }

    public boolean tesselateRedstoneWire(Block block, int x, int y, int z) {
        Tesselator var5 = Tesselator.INSTANCE;
        int var6 = block.getSprite(1, this.world.getBlockMetadata(x, y, z));
        if (this.forcedSprite >= 0) {
            var6 = this.forcedSprite;
        }

        float var7 = block.getBrightness(this.world, x, y, z);
        var5.color(var7, var7, var7);
        int var8 = (var6 & 15) << 4;
        int var9 = var6 & 240;
        double var10 = var8 / 256.0F;
        double var12 = (var8 + 15.99F) / 256.0F;
        double var14 = var9 / 256.0F;
        double var16 = (var9 + 15.99F) / 256.0F;
        float var18 = 0.0F;
        float var19 = 0.03125F;
        boolean var20 =
                RedstoneWireBlock.shouldConnectTo(this.world, x - 1, y, z)
                        || !this.world.isSolidBlock(x - 1, y, z)
                                && RedstoneWireBlock.shouldConnectTo(this.world, x - 1, y - 1, z);
        boolean var21 =
                RedstoneWireBlock.shouldConnectTo(this.world, x + 1, y, z)
                        || !this.world.isSolidBlock(x + 1, y, z)
                                && RedstoneWireBlock.shouldConnectTo(this.world, x + 1, y - 1, z);
        boolean var22 =
                RedstoneWireBlock.shouldConnectTo(this.world, x, y, z - 1)
                        || !this.world.isSolidBlock(x, y, z - 1)
                                && RedstoneWireBlock.shouldConnectTo(this.world, x, y - 1, z - 1);
        boolean var23 =
                RedstoneWireBlock.shouldConnectTo(this.world, x, y, z + 1)
                        || !this.world.isSolidBlock(x, y, z + 1)
                                && RedstoneWireBlock.shouldConnectTo(this.world, x, y - 1, z + 1);
        if (!this.world.isSolidBlock(x, y + 1, z)) {
            if (this.world.isSolidBlock(x - 1, y, z)
                    && RedstoneWireBlock.shouldConnectTo(this.world, x - 1, y + 1, z)) {
                var20 = true;
            }

            if (this.world.isSolidBlock(x + 1, y, z)
                    && RedstoneWireBlock.shouldConnectTo(this.world, x + 1, y + 1, z)) {
                var21 = true;
            }

            if (this.world.isSolidBlock(x, y, z - 1)
                    && RedstoneWireBlock.shouldConnectTo(this.world, x, y + 1, z - 1)) {
                var22 = true;
            }

            if (this.world.isSolidBlock(x, y, z + 1)
                    && RedstoneWireBlock.shouldConnectTo(this.world, x, y + 1, z + 1)) {
                var23 = true;
            }
        }

        float var24 = 0.3125F;
        float var25 = x + 0;
        float var26 = x + 1;
        float var27 = z + 0;
        float var28 = z + 1;
        byte var29 = 0;
        if ((var20 || var21) && !var22 && !var23) {
            var29 = 1;
        }

        if ((var22 || var23) && !var21 && !var20) {
            var29 = 2;
        }

        if (var29 != 0) {
            var10 = (var8 + 16) / 256.0F;
            var12 = (var8 + 16 + 15.99F) / 256.0F;
            var14 = var9 / 256.0F;
            var16 = (var9 + 15.99F) / 256.0F;
        }

        if (var29 == 0) {
            if (var21 || var22 || var23 || var20) {
                if (!var20) {
                    var25 += var24;
                }

                if (!var20) {
                    var10 += var24 / 16.0F;
                }

                if (!var21) {
                    var26 -= var24;
                }

                if (!var21) {
                    var12 -= var24 / 16.0F;
                }

                if (!var22) {
                    var27 += var24;
                }

                if (!var22) {
                    var14 += var24 / 16.0F;
                }

                if (!var23) {
                    var28 -= var24;
                }

                if (!var23) {
                    var16 -= var24 / 16.0F;
                }
            }

            var5.vertex(var26 + var18, y + var19, var28 + var18, var12, var16);
            var5.vertex(var26 + var18, y + var19, var27 - var18, var12, var14);
            var5.vertex(var25 - var18, y + var19, var27 - var18, var10, var14);
            var5.vertex(var25 - var18, y + var19, var28 + var18, var10, var16);
        }

        if (var29 == 1) {
            var5.vertex(var26 + var18, y + var19, var28 + var18, var12, var16);
            var5.vertex(var26 + var18, y + var19, var27 - var18, var12, var14);
            var5.vertex(var25 - var18, y + var19, var27 - var18, var10, var14);
            var5.vertex(var25 - var18, y + var19, var28 + var18, var10, var16);
        }

        if (var29 == 2) {
            var5.vertex(var26 + var18, y + var19, var28 + var18, var12, var16);
            var5.vertex(var26 + var18, y + var19, var27 - var18, var10, var16);
            var5.vertex(var25 - var18, y + var19, var27 - var18, var10, var14);
            var5.vertex(var25 - var18, y + var19, var28 + var18, var12, var14);
        }

        var10 = (var8 + 16) / 256.0F;
        var12 = (var8 + 16 + 15.99F) / 256.0F;
        var14 = var9 / 256.0F;
        var16 = (var9 + 15.99F) / 256.0F;
        if (!this.world.isSolidBlock(x, y + 1, z)) {
            if (this.world.isSolidBlock(x - 1, y, z)
                    && this.world.getBlock(x - 1, y + 1, z) == Block.REDSTONE_WIRE.id) {
                var5.vertex(x + var19, y + 1 + var18, z + 1 + var18, var12, var14);
                var5.vertex(x + var19, y + 0 - var18, z + 1 + var18, var10, var14);
                var5.vertex(x + var19, y + 0 - var18, z + 0 - var18, var10, var16);
                var5.vertex(x + var19, y + 1 + var18, z + 0 - var18, var12, var16);
            }

            if (this.world.isSolidBlock(x + 1, y, z)
                    && this.world.getBlock(x + 1, y + 1, z) == Block.REDSTONE_WIRE.id) {
                var5.vertex(x + 1 - var19, y + 0 - var18, z + 1 + var18, var10, var16);
                var5.vertex(x + 1 - var19, y + 1 + var18, z + 1 + var18, var12, var16);
                var5.vertex(x + 1 - var19, y + 1 + var18, z + 0 - var18, var12, var14);
                var5.vertex(x + 1 - var19, y + 0 - var18, z + 0 - var18, var10, var14);
            }

            if (this.world.isSolidBlock(x, y, z - 1)
                    && this.world.getBlock(x, y + 1, z - 1) == Block.REDSTONE_WIRE.id) {
                var5.vertex(x + 1 + var18, y + 0 - var18, z + var19, var10, var16);
                var5.vertex(x + 1 + var18, y + 1 + var18, z + var19, var12, var16);
                var5.vertex(x + 0 - var18, y + 1 + var18, z + var19, var12, var14);
                var5.vertex(x + 0 - var18, y + 0 - var18, z + var19, var10, var14);
            }

            if (this.world.isSolidBlock(x, y, z + 1)
                    && this.world.getBlock(x, y + 1, z + 1) == Block.REDSTONE_WIRE.id) {
                var5.vertex(x + 1 + var18, y + 1 + var18, z + 1 - var19, var12, var14);
                var5.vertex(x + 1 + var18, y + 0 - var18, z + 1 - var19, var10, var14);
                var5.vertex(x + 0 - var18, y + 0 - var18, z + 1 - var19, var10, var16);
                var5.vertex(x + 0 - var18, y + 1 + var18, z + 1 - var19, var12, var16);
            }
        }

        return true;
    }

    public boolean tesselateRail(Block block, int x, int y, int z) {
        Tesselator var5 = Tesselator.INSTANCE;
        int var6 = this.world.getBlockMetadata(x, y, z);
        int var7 = block.getSprite(0, var6);
        if (this.forcedSprite >= 0) {
            var7 = this.forcedSprite;
        }

        float var8 = block.getBrightness(this.world, x, y, z);
        var5.color(var8, var8, var8);
        int var9 = (var7 & 15) << 4;
        int var10 = var7 & 240;
        double var11 = var9 / 256.0F;
        double var13 = (var9 + 15.99F) / 256.0F;
        double var15 = var10 / 256.0F;
        double var17 = (var10 + 15.99F) / 256.0F;
        float var19 = 0.0625F;
        float var20 = x + 1;
        float var21 = x + 1;
        float var22 = x + 0;
        float var23 = x + 0;
        float var24 = z + 0;
        float var25 = z + 1;
        float var26 = z + 1;
        float var27 = z + 0;
        float var28 = y + var19;
        float var29 = y + var19;
        float var30 = y + var19;
        float var31 = y + var19;
        if (var6 == 1 || var6 == 2 || var6 == 3 || var6 == 7) {
            var20 = var23 = x + 1;
            var21 = var22 = x + 0;
            var24 = var25 = z + 1;
            var26 = var27 = z + 0;
        } else if (var6 == 8) {
            var20 = var21 = x + 0;
            var22 = var23 = x + 1;
            var24 = var27 = z + 1;
            var25 = var26 = z + 0;
        } else if (var6 == 9) {
            var20 = var23 = x + 0;
            var21 = var22 = x + 1;
            var24 = var25 = z + 0;
            var26 = var27 = z + 1;
        }

        if (var6 == 2 || var6 == 4) {
            var28++;
            var31++;
        } else if (var6 == 3 || var6 == 5) {
            var29++;
            var30++;
        }

        var5.vertex(var20, var28, var24, var13, var15);
        var5.vertex(var21, var29, var25, var13, var17);
        var5.vertex(var22, var30, var26, var11, var17);
        var5.vertex(var23, var31, var27, var11, var15);
        var5.vertex(var23, var31, var27, var11, var15);
        var5.vertex(var22, var30, var26, var11, var17);
        var5.vertex(var21, var29, var25, var13, var17);
        var5.vertex(var20, var28, var24, var13, var15);
        return true;
    }

    public boolean tesselateLadder(Block block, int x, int y, int z) {
        Tesselator var5 = Tesselator.INSTANCE;
        int var6 = block.getSprite(0);
        if (this.forcedSprite >= 0) {
            var6 = this.forcedSprite;
        }

        float var7 = block.getBrightness(this.world, x, y, z);
        var5.color(var7, var7, var7);
        int var8 = (var6 & 15) << 4;
        int var9 = var6 & 240;
        double var10 = var8 / 256.0F;
        double var12 = (var8 + 15.99F) / 256.0F;
        double var14 = var9 / 256.0F;
        double var16 = (var9 + 15.99F) / 256.0F;
        int var18 = this.world.getBlockMetadata(x, y, z);
        float var19 = 0.0F;
        float var20 = 0.05F;
        if (var18 == 5) {
            var5.vertex(x + var20, y + 1 + var19, z + 1 + var19, var10, var14);
            var5.vertex(x + var20, y + 0 - var19, z + 1 + var19, var10, var16);
            var5.vertex(x + var20, y + 0 - var19, z + 0 - var19, var12, var16);
            var5.vertex(x + var20, y + 1 + var19, z + 0 - var19, var12, var14);
        }

        if (var18 == 4) {
            var5.vertex(x + 1 - var20, y + 0 - var19, z + 1 + var19, var12, var16);
            var5.vertex(x + 1 - var20, y + 1 + var19, z + 1 + var19, var12, var14);
            var5.vertex(x + 1 - var20, y + 1 + var19, z + 0 - var19, var10, var14);
            var5.vertex(x + 1 - var20, y + 0 - var19, z + 0 - var19, var10, var16);
        }

        if (var18 == 3) {
            var5.vertex(x + 1 + var19, y + 0 - var19, z + var20, var12, var16);
            var5.vertex(x + 1 + var19, y + 1 + var19, z + var20, var12, var14);
            var5.vertex(x + 0 - var19, y + 1 + var19, z + var20, var10, var14);
            var5.vertex(x + 0 - var19, y + 0 - var19, z + var20, var10, var16);
        }

        if (var18 == 2) {
            var5.vertex(x + 1 + var19, y + 1 + var19, z + 1 - var20, var10, var14);
            var5.vertex(x + 1 + var19, y + 0 - var19, z + 1 - var20, var10, var16);
            var5.vertex(x + 0 - var19, y + 0 - var19, z + 1 - var20, var12, var16);
            var5.vertex(x + 0 - var19, y + 1 + var19, z + 1 - var20, var12, var14);
        }

        return true;
    }

    public boolean tesselateCross(Block block, int x, int y, int z) {
        Tesselator var5 = Tesselator.INSTANCE;
        float var6 = block.getBrightness(this.world, x, y, z);
        var5.color(var6, var6, var6);
        this.tesselateCross(block, this.world.getBlockMetadata(x, y, z), x, y, z);
        return true;
    }

    public boolean tesselatePlant(Block block, int x, int y, int z) {
        Tesselator var5 = Tesselator.INSTANCE;
        float var6 = block.getBrightness(this.world, x, y, z);
        var5.color(var6, var6, var6);
        this.tesselatePlant(block, this.world.getBlockMetadata(x, y, z), x, y - 0.0625F, z);
        return true;
    }

    public void tesselateTorch(Block block, double x, double y, double z, double dx, double dz) {
        Tesselator var12 = Tesselator.INSTANCE;
        int var13 = block.getSprite(0);
        if (this.forcedSprite >= 0) {
            var13 = this.forcedSprite;
        }

        int var14 = (var13 & 15) << 4;
        int var15 = var13 & 240;
        float var16 = var14 / 256.0F;
        float var17 = (var14 + 15.99F) / 256.0F;
        float var18 = var15 / 256.0F;
        float var19 = (var15 + 15.99F) / 256.0F;
        double var20 = var16 + 0.02734375;
        double var22 = var18 + 0.0234375;
        double var24 = var16 + 0.03515625;
        double var26 = var18 + 0.03125;
        x += 0.5;
        z += 0.5;
        double var28 = x - 0.5;
        double var30 = x + 0.5;
        double var32 = z - 0.5;
        double var34 = z + 0.5;
        double var36 = 0.0625;
        double var38 = 0.625;
        var12.vertex(
                x + dx * (1.0 - var38) - var36,
                y + var38,
                z + dz * (1.0 - var38) - var36,
                var20,
                var22);
        var12.vertex(
                x + dx * (1.0 - var38) - var36,
                y + var38,
                z + dz * (1.0 - var38) + var36,
                var20,
                var26);
        var12.vertex(
                x + dx * (1.0 - var38) + var36,
                y + var38,
                z + dz * (1.0 - var38) + var36,
                var24,
                var26);
        var12.vertex(
                x + dx * (1.0 - var38) + var36,
                y + var38,
                z + dz * (1.0 - var38) - var36,
                var24,
                var22);
        var12.vertex(x - var36, y + 1.0, var32, var16, var18);
        var12.vertex(x - var36 + dx, y + 0.0, var32 + dz, var16, var19);
        var12.vertex(x - var36 + dx, y + 0.0, var34 + dz, var17, var19);
        var12.vertex(x - var36, y + 1.0, var34, var17, var18);
        var12.vertex(x + var36, y + 1.0, var34, var16, var18);
        var12.vertex(x + dx + var36, y + 0.0, var34 + dz, var16, var19);
        var12.vertex(x + dx + var36, y + 0.0, var32 + dz, var17, var19);
        var12.vertex(x + var36, y + 1.0, var32, var17, var18);
        var12.vertex(var28, y + 1.0, z + var36, var16, var18);
        var12.vertex(var28 + dx, y + 0.0, z + var36 + dz, var16, var19);
        var12.vertex(var30 + dx, y + 0.0, z + var36 + dz, var17, var19);
        var12.vertex(var30, y + 1.0, z + var36, var17, var18);
        var12.vertex(var30, y + 1.0, z - var36, var16, var18);
        var12.vertex(var30 + dx, y + 0.0, z - var36 + dz, var16, var19);
        var12.vertex(var28 + dx, y + 0.0, z - var36 + dz, var17, var19);
        var12.vertex(var28, y + 1.0, z - var36, var17, var18);
    }

    public void tesselateCross(Block block, int metadata, double x, double y, double z) {
        Tesselator var9 = Tesselator.INSTANCE;
        int var10 = block.getSprite(0, metadata);
        if (this.forcedSprite >= 0) {
            var10 = this.forcedSprite;
        }

        int var11 = (var10 & 15) << 4;
        int var12 = var10 & 240;
        double var13 = var11 / 256.0F;
        double var15 = (var11 + 15.99F) / 256.0F;
        double var17 = var12 / 256.0F;
        double var19 = (var12 + 15.99F) / 256.0F;
        double var21 = x + 0.5 - 0.45F;
        double var23 = x + 0.5 + 0.45F;
        double var25 = z + 0.5 - 0.45F;
        double var27 = z + 0.5 + 0.45F;
        var9.vertex(var21, y + 1.0, var25, var13, var17);
        var9.vertex(var21, y + 0.0, var25, var13, var19);
        var9.vertex(var23, y + 0.0, var27, var15, var19);
        var9.vertex(var23, y + 1.0, var27, var15, var17);
        var9.vertex(var23, y + 1.0, var27, var13, var17);
        var9.vertex(var23, y + 0.0, var27, var13, var19);
        var9.vertex(var21, y + 0.0, var25, var15, var19);
        var9.vertex(var21, y + 1.0, var25, var15, var17);
        var9.vertex(var21, y + 1.0, var27, var13, var17);
        var9.vertex(var21, y + 0.0, var27, var13, var19);
        var9.vertex(var23, y + 0.0, var25, var15, var19);
        var9.vertex(var23, y + 1.0, var25, var15, var17);
        var9.vertex(var23, y + 1.0, var25, var13, var17);
        var9.vertex(var23, y + 0.0, var25, var13, var19);
        var9.vertex(var21, y + 0.0, var27, var15, var19);
        var9.vertex(var21, y + 1.0, var27, var15, var17);
    }

    public void tesselatePlant(Block block, int metadata, double x, double y, double z) {
        Tesselator var9 = Tesselator.INSTANCE;
        int var10 = block.getSprite(0, metadata);
        if (this.forcedSprite >= 0) {
            var10 = this.forcedSprite;
        }

        int var11 = (var10 & 15) << 4;
        int var12 = var10 & 240;
        double var13 = var11 / 256.0F;
        double var15 = (var11 + 15.99F) / 256.0F;
        double var17 = var12 / 256.0F;
        double var19 = (var12 + 15.99F) / 256.0F;
        double var21 = x + 0.5 - 0.25;
        double var23 = x + 0.5 + 0.25;
        double var25 = z + 0.5 - 0.5;
        double var27 = z + 0.5 + 0.5;
        var9.vertex(var21, y + 1.0, var25, var13, var17);
        var9.vertex(var21, y + 0.0, var25, var13, var19);
        var9.vertex(var21, y + 0.0, var27, var15, var19);
        var9.vertex(var21, y + 1.0, var27, var15, var17);
        var9.vertex(var21, y + 1.0, var27, var13, var17);
        var9.vertex(var21, y + 0.0, var27, var13, var19);
        var9.vertex(var21, y + 0.0, var25, var15, var19);
        var9.vertex(var21, y + 1.0, var25, var15, var17);
        var9.vertex(var23, y + 1.0, var27, var13, var17);
        var9.vertex(var23, y + 0.0, var27, var13, var19);
        var9.vertex(var23, y + 0.0, var25, var15, var19);
        var9.vertex(var23, y + 1.0, var25, var15, var17);
        var9.vertex(var23, y + 1.0, var25, var13, var17);
        var9.vertex(var23, y + 0.0, var25, var13, var19);
        var9.vertex(var23, y + 0.0, var27, var15, var19);
        var9.vertex(var23, y + 1.0, var27, var15, var17);
        var21 = x + 0.5 - 0.5;
        var23 = x + 0.5 + 0.5;
        var25 = z + 0.5 - 0.25;
        var27 = z + 0.5 + 0.25;
        var9.vertex(var21, y + 1.0, var25, var13, var17);
        var9.vertex(var21, y + 0.0, var25, var13, var19);
        var9.vertex(var23, y + 0.0, var25, var15, var19);
        var9.vertex(var23, y + 1.0, var25, var15, var17);
        var9.vertex(var23, y + 1.0, var25, var13, var17);
        var9.vertex(var23, y + 0.0, var25, var13, var19);
        var9.vertex(var21, y + 0.0, var25, var15, var19);
        var9.vertex(var21, y + 1.0, var25, var15, var17);
        var9.vertex(var23, y + 1.0, var27, var13, var17);
        var9.vertex(var23, y + 0.0, var27, var13, var19);
        var9.vertex(var21, y + 0.0, var27, var15, var19);
        var9.vertex(var21, y + 1.0, var27, var15, var17);
        var9.vertex(var21, y + 1.0, var27, var13, var17);
        var9.vertex(var21, y + 0.0, var27, var13, var19);
        var9.vertex(var23, y + 0.0, var27, var15, var19);
        var9.vertex(var23, y + 1.0, var27, var15, var17);
    }

    public boolean tesselateLiquid(Block block, int x, int y, int z) {
        Tesselator var5 = Tesselator.INSTANCE;
        boolean var6 = block.shouldRenderFace(this.world, x, y + 1, z, 1);
        boolean var7 = block.shouldRenderFace(this.world, x, y - 1, z, 0);
        boolean[] var8 =
                new boolean[] {
                    block.shouldRenderFace(this.world, x, y, z - 1, 2),
                    block.shouldRenderFace(this.world, x, y, z + 1, 3),
                    block.shouldRenderFace(this.world, x - 1, y, z, 4),
                    block.shouldRenderFace(this.world, x + 1, y, z, 5)
                };
        if (!var6 && !var7 && !var8[0] && !var8[1] && !var8[2] && !var8[3]) {
            return false;
        } else {
            boolean var9 = false;
            float var10 = 0.5F;
            float var11 = 1.0F;
            float var12 = 0.8F;
            float var13 = 0.6F;
            double var14 = 0.0;
            double var16 = 1.0;
            Material var18 = block.material;
            int var19 = this.world.getBlockMetadata(x, y, z);
            float var20 = this.getLiquidHeight(x, y, z, var18);
            float var21 = this.getLiquidHeight(x, y, z + 1, var18);
            float var22 = this.getLiquidHeight(x + 1, y, z + 1, var18);
            float var23 = this.getLiquidHeight(x + 1, y, z, var18);
            if (this.renderFaceAlways || var6) {
                var9 = true;
                int var24 = block.getSprite(1, var19);
                float var25 = (float) LiquidBlock.getFlowAngle(this.world, x, y, z, var18);
                if (var25 > -999.0F) {
                    var24 = block.getSprite(2, var19);
                }

                int var26 = (var24 & 15) << 4;
                int var27 = var24 & 240;
                double var28 = (var26 + 8.0) / 256.0;
                double var30 = (var27 + 8.0) / 256.0;
                if (var25 < -999.0F) {
                    var25 = 0.0F;
                } else {
                    var28 = (var26 + 16) / 256.0F;
                    var30 = (var27 + 16) / 256.0F;
                }

                float var32 = MathHelper.sin(var25) * 8.0F / 256.0F;
                float var33 = MathHelper.cos(var25) * 8.0F / 256.0F;
                float var34 = block.getBrightness(this.world, x, y, z);
                var5.color(var11 * var34, var11 * var34, var11 * var34);
                var5.vertex(x + 0, y + var20, z + 0, var28 - var33 - var32, var30 - var33 + var32);
                var5.vertex(x + 0, y + var21, z + 1, var28 - var33 + var32, var30 + var33 + var32);
                var5.vertex(x + 1, y + var22, z + 1, var28 + var33 + var32, var30 + var33 - var32);
                var5.vertex(x + 1, y + var23, z + 0, var28 + var33 - var32, var30 - var33 - var32);
            }

            if (this.renderFaceAlways || var7) {
                float var48 = block.getBrightness(this.world, x, y - 1, z);
                var5.color(var10 * var48, var10 * var48, var10 * var48);
                this.tesselateBottomFace(block, x, y, z, block.getSprite(0));
                var9 = true;
            }

            for (int var49 = 0; var49 < 4; var49++) {
                int var50 = x;
                int var51 = z;
                if (var49 == 0) {
                    var51 = z - 1;
                }

                if (var49 == 1) {
                    var51++;
                }

                if (var49 == 2) {
                    var50 = x - 1;
                }

                if (var49 == 3) {
                    var50++;
                }

                int var52 = block.getSprite(var49 + 2, var19);
                int var29 = (var52 & 15) << 4;
                int var53 = var52 & 240;
                if (this.renderFaceAlways || var8[var49]) {
                    float var31;
                    float var35;
                    float var36;
                    float var54;
                    float var55;
                    float var56;
                    if (var49 == 0) {
                        var31 = var20;
                        var54 = var23;
                        var55 = x;
                        var35 = x + 1;
                        var56 = z;
                        var36 = z;
                    } else if (var49 == 1) {
                        var31 = var22;
                        var54 = var21;
                        var55 = x + 1;
                        var35 = x;
                        var56 = z + 1;
                        var36 = z + 1;
                    } else if (var49 == 2) {
                        var31 = var21;
                        var54 = var20;
                        var55 = x;
                        var35 = x;
                        var56 = z + 1;
                        var36 = z;
                    } else {
                        var31 = var23;
                        var54 = var22;
                        var55 = x + 1;
                        var35 = x + 1;
                        var56 = z;
                        var36 = z + 1;
                    }

                    var9 = true;
                    double var37 = (var29 + 0) / 256.0F;
                    double var39 = (var29 + 16 - 0.01) / 256.0;
                    double var41 = (var53 + (1.0F - var31) * 16.0F) / 256.0F;
                    double var43 = (var53 + (1.0F - var54) * 16.0F) / 256.0F;
                    double var45 = (var53 + 16 - 0.01) / 256.0;
                    float var47 = block.getBrightness(this.world, var50, y, var51);
                    if (var49 < 2) {
                        var47 *= var12;
                    } else {
                        var47 *= var13;
                    }

                    var5.color(var11 * var47, var11 * var47, var11 * var47);
                    var5.vertex(var55, y + var31, var56, var37, var41);
                    var5.vertex(var35, y + var54, var36, var39, var43);
                    var5.vertex(var35, y + 0, var36, var39, var45);
                    var5.vertex(var55, y + 0, var56, var37, var45);
                }
            }

            block.minY = var14;
            block.maxY = var16;
            return var9;
        }
    }

    private float getLiquidHeight(int x, int y, int z, Material liquid) {
        int var5 = 0;
        float var6 = 0.0F;

        for (int var7 = 0; var7 < 4; var7++) {
            int var8 = x - (var7 & 1);
            int var10 = z - (var7 >> 1 & 1);
            if (this.world.getMaterial(var8, y + 1, var10) == liquid) {
                return 1.0F;
            }

            Material var11 = this.world.getMaterial(var8, y, var10);
            if (var11 == liquid) {
                int var12 = this.world.getBlockMetadata(var8, y, var10);
                if (var12 >= 8 || var12 == 0) {
                    var6 += LiquidBlock.getHeightLoss(var12) * 10.0F;
                    var5 += 10;
                }

                var6 += LiquidBlock.getHeightLoss(var12);
                var5++;
            } else if (!var11.isSolid()) {
                var6++;
                var5++;
            }
        }

        return 1.0F - var6 / var5;
    }

    public void tesselateFallingBlock(Block block, World world, int x, int y, int z) {
        float var6 = 0.5F;
        float var7 = 1.0F;
        float var8 = 0.8F;
        float var9 = 0.6F;
        Tesselator var10 = Tesselator.INSTANCE;
        var10.begin();
        float var11 = block.getBrightness(world, x, y, z);
        float var12 = block.getBrightness(world, x, y - 1, z);
        if (var12 < var11) {
            var12 = var11;
        }

        var10.color(var6 * var12, var6 * var12, var6 * var12);
        this.tesselateBottomFace(block, -0.5, -0.5, -0.5, block.getSprite(0));
        var12 = block.getBrightness(world, x, y + 1, z);
        if (var12 < var11) {
            var12 = var11;
        }

        var10.color(var7 * var12, var7 * var12, var7 * var12);
        this.tesselateTopFace(block, -0.5, -0.5, -0.5, block.getSprite(1));
        var12 = block.getBrightness(world, x, y, z - 1);
        if (var12 < var11) {
            var12 = var11;
        }

        var10.color(var8 * var12, var8 * var12, var8 * var12);
        this.tesselateNorthFace(block, -0.5, -0.5, -0.5, block.getSprite(2));
        var12 = block.getBrightness(world, x, y, z + 1);
        if (var12 < var11) {
            var12 = var11;
        }

        var10.color(var8 * var12, var8 * var12, var8 * var12);
        this.tesselateSouthFace(block, -0.5, -0.5, -0.5, block.getSprite(3));
        var12 = block.getBrightness(world, x - 1, y, z);
        if (var12 < var11) {
            var12 = var11;
        }

        var10.color(var9 * var12, var9 * var12, var9 * var12);
        this.tesselateWestFace(block, -0.5, -0.5, -0.5, block.getSprite(4));
        var12 = block.getBrightness(world, x + 1, y, z);
        if (var12 < var11) {
            var12 = var11;
        }

        var10.color(var9 * var12, var9 * var12, var9 * var12);
        this.tesselateEastFace(block, -0.5, -0.5, -0.5, block.getSprite(5));
        var10.end();
    }

    public boolean tesselateBlock(Block block, int x, int y, int z) {
        int var5 = block.getColor(this.world, x, y, z);
        float var6 = (var5 >> 16 & 0xFF) / 255.0F;
        float var7 = (var5 >> 8 & 0xFF) / 255.0F;
        float var8 = (var5 & 0xFF) / 255.0F;
        return this.tesselateWithoutAmbientOcclusion(block, x, y, z, var6, var7, var8);
    }

    public boolean tesselateWithoutAmbientOcclusion(
            Block block, int x, int y, int z, float r, float g, float b) {
        Tesselator var8 = Tesselator.INSTANCE;
        boolean var9 = false;
        float var10 = 0.5F;
        float var11 = 1.0F;
        float var12 = 0.8F;
        float var13 = 0.6F;
        float var14 = var10 * r;
        float var15 = var11 * r;
        float var16 = var12 * r;
        float var17 = var13 * r;
        float var18 = var10 * g;
        float var19 = var11 * g;
        float var20 = var12 * g;
        float var21 = var13 * g;
        float var22 = var10 * b;
        float var23 = var11 * b;
        float var24 = var12 * b;
        float var25 = var13 * b;
        float var26 = block.getBrightness(this.world, x, y, z);
        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x, y - 1, z, 0)) {
            float var27 = block.getBrightness(this.world, x, y - 1, z);
            var8.color(var14 * var27, var18 * var27, var22 * var27);
            this.tesselateBottomFace(block, x, y, z, block.getSprite(this.world, x, y, z, 0));
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x, y + 1, z, 1)) {
            float var28 = block.getBrightness(this.world, x, y + 1, z);
            if (block.maxY != 1.0 && !block.material.isLiquid()) {
                var28 = var26;
            }

            var8.color(var15 * var28, var19 * var28, var23 * var28);
            this.tesselateTopFace(block, x, y, z, block.getSprite(this.world, x, y, z, 1));
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x, y, z - 1, 2)) {
            float var29 = block.getBrightness(this.world, x, y, z - 1);
            if (block.minZ > 0.0) {
                var29 = var26;
            }

            var8.color(var16 * var29, var20 * var29, var24 * var29);
            this.tesselateNorthFace(block, x, y, z, block.getSprite(this.world, x, y, z, 2));
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x, y, z + 1, 3)) {
            float var30 = block.getBrightness(this.world, x, y, z + 1);
            if (block.maxZ < 1.0) {
                var30 = var26;
            }

            var8.color(var16 * var30, var20 * var30, var24 * var30);
            this.tesselateSouthFace(block, x, y, z, block.getSprite(this.world, x, y, z, 3));
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x - 1, y, z, 4)) {
            float var31 = block.getBrightness(this.world, x - 1, y, z);
            if (block.minX > 0.0) {
                var31 = var26;
            }

            var8.color(var17 * var31, var21 * var31, var25 * var31);
            this.tesselateWestFace(block, x, y, z, block.getSprite(this.world, x, y, z, 4));
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x + 1, y, z, 5)) {
            float var32 = block.getBrightness(this.world, x + 1, y, z);
            if (block.maxX < 1.0) {
                var32 = var26;
            }

            var8.color(var17 * var32, var21 * var32, var25 * var32);
            this.tesselateEastFace(block, x, y, z, block.getSprite(this.world, x, y, z, 5));
            var9 = true;
        }

        return var9;
    }

    public boolean tesselateCactus(Block block, int x, int y, int z) {
        int var5 = block.getColor(this.world, x, y, z);
        float var6 = (var5 >> 16 & 0xFF) / 255.0F;
        float var7 = (var5 >> 8 & 0xFF) / 255.0F;
        float var8 = (var5 & 0xFF) / 255.0F;
        return this.tesselateCactus(block, x, y, z, var6, var7, var8);
    }

    public boolean tesselateCactus(Block block, int x, int y, int z, float r, float g, float b) {
        Tesselator var8 = Tesselator.INSTANCE;
        boolean var9 = false;
        float var10 = 0.5F;
        float var11 = 1.0F;
        float var12 = 0.8F;
        float var13 = 0.6F;
        float var14 = var10 * r;
        float var15 = var11 * r;
        float var16 = var12 * r;
        float var17 = var13 * r;
        float var18 = var10 * g;
        float var19 = var11 * g;
        float var20 = var12 * g;
        float var21 = var13 * g;
        float var22 = var10 * b;
        float var23 = var11 * b;
        float var24 = var12 * b;
        float var25 = var13 * b;
        float var26 = 0.0625F;
        float var27 = block.getBrightness(this.world, x, y, z);
        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x, y - 1, z, 0)) {
            float var28 = block.getBrightness(this.world, x, y - 1, z);
            var8.color(var14 * var28, var18 * var28, var22 * var28);
            this.tesselateBottomFace(block, x, y, z, block.getSprite(this.world, x, y, z, 0));
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x, y + 1, z, 1)) {
            float var29 = block.getBrightness(this.world, x, y + 1, z);
            if (block.maxY != 1.0 && !block.material.isLiquid()) {
                var29 = var27;
            }

            var8.color(var15 * var29, var19 * var29, var23 * var29);
            this.tesselateTopFace(block, x, y, z, block.getSprite(this.world, x, y, z, 1));
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x, y, z - 1, 2)) {
            float var30 = block.getBrightness(this.world, x, y, z - 1);
            if (block.minZ > 0.0) {
                var30 = var27;
            }

            var8.color(var16 * var30, var20 * var30, var24 * var30);
            var8.addOffset(0.0F, 0.0F, var26);
            this.tesselateNorthFace(block, x, y, z, block.getSprite(this.world, x, y, z, 2));
            var8.addOffset(0.0F, 0.0F, -var26);
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x, y, z + 1, 3)) {
            float var31 = block.getBrightness(this.world, x, y, z + 1);
            if (block.maxZ < 1.0) {
                var31 = var27;
            }

            var8.color(var16 * var31, var20 * var31, var24 * var31);
            var8.addOffset(0.0F, 0.0F, -var26);
            this.tesselateSouthFace(block, x, y, z, block.getSprite(this.world, x, y, z, 3));
            var8.addOffset(0.0F, 0.0F, var26);
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x - 1, y, z, 4)) {
            float var32 = block.getBrightness(this.world, x - 1, y, z);
            if (block.minX > 0.0) {
                var32 = var27;
            }

            var8.color(var17 * var32, var21 * var32, var25 * var32);
            var8.addOffset(var26, 0.0F, 0.0F);
            this.tesselateWestFace(block, x, y, z, block.getSprite(this.world, x, y, z, 4));
            var8.addOffset(-var26, 0.0F, 0.0F);
            var9 = true;
        }

        if (this.renderFaceAlways || block.shouldRenderFace(this.world, x + 1, y, z, 5)) {
            float var33 = block.getBrightness(this.world, x + 1, y, z);
            if (block.maxX < 1.0) {
                var33 = var27;
            }

            var8.color(var17 * var33, var21 * var33, var25 * var33);
            var8.addOffset(-var26, 0.0F, 0.0F);
            this.tesselateEastFace(block, x, y, z, block.getSprite(this.world, x, y, z, 5));
            var8.addOffset(var26, 0.0F, 0.0F);
            var9 = true;
        }

        return var9;
    }

    public boolean tesselateFence(Block block, int x, int y, int z) {
        boolean var5 = false;
        float var6 = 0.375F;
        float var7 = 0.625F;
        block.setShape(var6, 0.0F, var6, var7, 1.0F, var7);
        this.tesselateBlock(block, x, y, z);
        boolean var8 = false;
        boolean var9 = false;
        if (this.world.getBlock(x - 1, y, z) == block.id
                || this.world.getBlock(x + 1, y, z) == block.id) {
            var8 = true;
        }

        if (this.world.getBlock(x, y, z - 1) == block.id
                || this.world.getBlock(x, y, z + 1) == block.id) {
            var9 = true;
        }

        boolean var10 = this.world.getBlock(x - 1, y, z) == block.id;
        boolean var11 = this.world.getBlock(x + 1, y, z) == block.id;
        boolean var12 = this.world.getBlock(x, y, z - 1) == block.id;
        boolean var13 = this.world.getBlock(x, y, z + 1) == block.id;
        if (!var8 && !var9) {
            var8 = true;
        }

        var6 = 0.4375F;
        var7 = 0.5625F;
        float var14 = 0.75F;
        float var15 = 0.9375F;
        float var16 = var10 ? 0.0F : var6;
        float var17 = var11 ? 1.0F : var7;
        float var18 = var12 ? 0.0F : var6;
        float var19 = var13 ? 1.0F : var7;
        if (var8) {
            block.setShape(var16, var14, var6, var17, var15, var7);
            this.tesselateBlock(block, x, y, z);
        }

        if (var9) {
            block.setShape(var6, var14, var18, var7, var15, var19);
            this.tesselateBlock(block, x, y, z);
        }

        var14 = 0.375F;
        var15 = 0.5625F;
        if (var8) {
            block.setShape(var16, var14, var6, var17, var15, var7);
            this.tesselateBlock(block, x, y, z);
        }

        if (var9) {
            block.setShape(var6, var14, var18, var7, var15, var19);
            this.tesselateBlock(block, x, y, z);
        }

        block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        return var5;
    }

    public boolean tesselateStairs(Block block, int x, int y, int z) {
        boolean var5 = false;
        int var6 = this.world.getBlockMetadata(x, y, z);
        if (var6 == 0) {
            block.setShape(0.0F, 0.0F, 0.0F, 0.5F, 0.5F, 1.0F);
            this.tesselateBlock(block, x, y, z);
            block.setShape(0.5F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            this.tesselateBlock(block, x, y, z);
        } else if (var6 == 1) {
            block.setShape(0.0F, 0.0F, 0.0F, 0.5F, 1.0F, 1.0F);
            this.tesselateBlock(block, x, y, z);
            block.setShape(0.5F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
            this.tesselateBlock(block, x, y, z);
        } else if (var6 == 2) {
            block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 0.5F);
            this.tesselateBlock(block, x, y, z);
            block.setShape(0.0F, 0.0F, 0.5F, 1.0F, 1.0F, 1.0F);
            this.tesselateBlock(block, x, y, z);
        } else if (var6 == 3) {
            block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.5F);
            this.tesselateBlock(block, x, y, z);
            block.setShape(0.0F, 0.0F, 0.5F, 1.0F, 0.5F, 1.0F);
            this.tesselateBlock(block, x, y, z);
        }

        block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        return var5;
    }

    public boolean tesselateDoor(Block block, int x, int y, int z) {
        Tesselator var5 = Tesselator.INSTANCE;
        DoorBlock var6 = (DoorBlock) block;
        boolean var7 = false;
        float var8 = 0.5F;
        float var9 = 1.0F;
        float var10 = 0.8F;
        float var11 = 0.6F;
        float var12 = block.getBrightness(this.world, x, y, z);
        float var13 = block.getBrightness(this.world, x, y - 1, z);
        if (var6.minY > 0.0) {
            var13 = var12;
        }

        if (Block.LIGHT[block.id] > 0) {
            var13 = 1.0F;
        }

        var5.color(var8 * var13, var8 * var13, var8 * var13);
        this.tesselateBottomFace(block, x, y, z, block.getSprite(this.world, x, y, z, 0));
        var7 = true;
        var13 = block.getBrightness(this.world, x, y + 1, z);
        if (var6.maxY < 1.0) {
            var13 = var12;
        }

        if (Block.LIGHT[block.id] > 0) {
            var13 = 1.0F;
        }

        var5.color(var9 * var13, var9 * var13, var9 * var13);
        this.tesselateTopFace(block, x, y, z, block.getSprite(this.world, x, y, z, 1));
        var7 = true;
        var13 = block.getBrightness(this.world, x, y, z - 1);
        if (var6.minZ > 0.0) {
            var13 = var12;
        }

        if (Block.LIGHT[block.id] > 0) {
            var13 = 1.0F;
        }

        var5.color(var10 * var13, var10 * var13, var10 * var13);
        int var14 = block.getSprite(this.world, x, y, z, 2);
        if (var14 < 0) {
            this.renderFlipped = true;
            var14 = -var14;
        }

        this.tesselateNorthFace(block, x, y, z, var14);
        var7 = true;
        this.renderFlipped = false;
        var13 = block.getBrightness(this.world, x, y, z + 1);
        if (var6.maxZ < 1.0) {
            var13 = var12;
        }

        if (Block.LIGHT[block.id] > 0) {
            var13 = 1.0F;
        }

        var5.color(var10 * var13, var10 * var13, var10 * var13);
        var14 = block.getSprite(this.world, x, y, z, 3);
        if (var14 < 0) {
            this.renderFlipped = true;
            var14 = -var14;
        }

        this.tesselateSouthFace(block, x, y, z, var14);
        var7 = true;
        this.renderFlipped = false;
        var13 = block.getBrightness(this.world, x - 1, y, z);
        if (var6.minX > 0.0) {
            var13 = var12;
        }

        if (Block.LIGHT[block.id] > 0) {
            var13 = 1.0F;
        }

        var5.color(var11 * var13, var11 * var13, var11 * var13);
        var14 = block.getSprite(this.world, x, y, z, 4);
        if (var14 < 0) {
            this.renderFlipped = true;
            var14 = -var14;
        }

        this.tesselateWestFace(block, x, y, z, var14);
        var7 = true;
        this.renderFlipped = false;
        var13 = block.getBrightness(this.world, x + 1, y, z);
        if (var6.maxX < 1.0) {
            var13 = var12;
        }

        if (Block.LIGHT[block.id] > 0) {
            var13 = 1.0F;
        }

        var5.color(var11 * var13, var11 * var13, var11 * var13);
        var14 = block.getSprite(this.world, x, y, z, 5);
        if (var14 < 0) {
            this.renderFlipped = true;
            var14 = -var14;
        }

        this.tesselateEastFace(block, x, y, z, var14);
        var7 = true;
        this.renderFlipped = false;
        return var7;
    }

    public void tesselateBottomFace(Block block, double x, double y, double z, int sprite) {
        Tesselator var9 = Tesselator.INSTANCE;
        if (this.forcedSprite >= 0) {
            sprite = this.forcedSprite;
        }

        int var10 = (sprite & 15) << 4;
        int var11 = sprite & 240;
        double var12 = (var10 + block.minX * 16.0) / 256.0;
        double var14 = (var10 + block.maxX * 16.0 - 0.01) / 256.0;
        double var16 = (var11 + block.minZ * 16.0) / 256.0;
        double var18 = (var11 + block.maxZ * 16.0 - 0.01) / 256.0;
        if (block.minX < 0.0 || block.maxX > 1.0) {
            var12 = (var10 + 0.0F) / 256.0F;
            var14 = (var10 + 15.99F) / 256.0F;
        }

        if (block.minZ < 0.0 || block.maxZ > 1.0) {
            var16 = (var11 + 0.0F) / 256.0F;
            var18 = (var11 + 15.99F) / 256.0F;
        }

        double var20 = x + block.minX;
        double var22 = x + block.maxX;
        double var24 = y + block.minY;
        double var26 = z + block.minZ;
        double var28 = z + block.maxZ;
        var9.vertex(var20, var24, var28, var12, var18);
        var9.vertex(var20, var24, var26, var12, var16);
        var9.vertex(var22, var24, var26, var14, var16);
        var9.vertex(var22, var24, var28, var14, var18);
    }

    public void tesselateTopFace(Block block, double x, double y, double z, int sprite) {
        Tesselator var9 = Tesselator.INSTANCE;
        if (this.forcedSprite >= 0) {
            sprite = this.forcedSprite;
        }

        int var10 = (sprite & 15) << 4;
        int var11 = sprite & 240;
        double var12 = (var10 + block.minX * 16.0) / 256.0;
        double var14 = (var10 + block.maxX * 16.0 - 0.01) / 256.0;
        double var16 = (var11 + block.minZ * 16.0) / 256.0;
        double var18 = (var11 + block.maxZ * 16.0 - 0.01) / 256.0;
        if (block.minX < 0.0 || block.maxX > 1.0) {
            var12 = (var10 + 0.0F) / 256.0F;
            var14 = (var10 + 15.99F) / 256.0F;
        }

        if (block.minZ < 0.0 || block.maxZ > 1.0) {
            var16 = (var11 + 0.0F) / 256.0F;
            var18 = (var11 + 15.99F) / 256.0F;
        }

        double var20 = x + block.minX;
        double var22 = x + block.maxX;
        double var24 = y + block.maxY;
        double var26 = z + block.minZ;
        double var28 = z + block.maxZ;
        var9.vertex(var22, var24, var28, var14, var18);
        var9.vertex(var22, var24, var26, var14, var16);
        var9.vertex(var20, var24, var26, var12, var16);
        var9.vertex(var20, var24, var28, var12, var18);
    }

    public void tesselateNorthFace(Block block, double x, double y, double z, int sprite) {
        Tesselator var9 = Tesselator.INSTANCE;
        if (this.forcedSprite >= 0) {
            sprite = this.forcedSprite;
        }

        int var10 = (sprite & 15) << 4;
        int var11 = sprite & 240;
        double var12 = (var10 + block.minX * 16.0) / 256.0;
        double var14 = (var10 + block.maxX * 16.0 - 0.01) / 256.0;
        double var16 = (var11 + block.minY * 16.0) / 256.0;
        double var18 = (var11 + block.maxY * 16.0 - 0.01) / 256.0;
        if (this.renderFlipped) {
            double var20 = var12;
            var12 = var14;
            var14 = var20;
        }

        if (block.minX < 0.0 || block.maxX > 1.0) {
            var12 = (var10 + 0.0F) / 256.0F;
            var14 = (var10 + 15.99F) / 256.0F;
        }

        if (block.minY < 0.0 || block.maxY > 1.0) {
            var16 = (var11 + 0.0F) / 256.0F;
            var18 = (var11 + 15.99F) / 256.0F;
        }

        double var30 = x + block.minX;
        double var22 = x + block.maxX;
        double var24 = y + block.minY;
        double var26 = y + block.maxY;
        double var28 = z + block.minZ;
        var9.vertex(var30, var26, var28, var14, var16);
        var9.vertex(var22, var26, var28, var12, var16);
        var9.vertex(var22, var24, var28, var12, var18);
        var9.vertex(var30, var24, var28, var14, var18);
    }

    public void tesselateSouthFace(Block block, double x, double y, double z, int sprite) {
        Tesselator var9 = Tesselator.INSTANCE;
        if (this.forcedSprite >= 0) {
            sprite = this.forcedSprite;
        }

        int var10 = (sprite & 15) << 4;
        int var11 = sprite & 240;
        double var12 = (var10 + block.minX * 16.0) / 256.0;
        double var14 = (var10 + block.maxX * 16.0 - 0.01) / 256.0;
        double var16 = (var11 + block.minY * 16.0) / 256.0;
        double var18 = (var11 + block.maxY * 16.0 - 0.01) / 256.0;
        if (this.renderFlipped) {
            double var20 = var12;
            var12 = var14;
            var14 = var20;
        }

        if (block.minX < 0.0 || block.maxX > 1.0) {
            var12 = (var10 + 0.0F) / 256.0F;
            var14 = (var10 + 15.99F) / 256.0F;
        }

        if (block.minY < 0.0 || block.maxY > 1.0) {
            var16 = (var11 + 0.0F) / 256.0F;
            var18 = (var11 + 15.99F) / 256.0F;
        }

        double var30 = x + block.minX;
        double var22 = x + block.maxX;
        double var24 = y + block.minY;
        double var26 = y + block.maxY;
        double var28 = z + block.maxZ;
        var9.vertex(var30, var26, var28, var12, var16);
        var9.vertex(var30, var24, var28, var12, var18);
        var9.vertex(var22, var24, var28, var14, var18);
        var9.vertex(var22, var26, var28, var14, var16);
    }

    public void tesselateWestFace(Block block, double x, double y, double z, int sprite) {
        Tesselator var9 = Tesselator.INSTANCE;
        if (this.forcedSprite >= 0) {
            sprite = this.forcedSprite;
        }

        int var10 = (sprite & 15) << 4;
        int var11 = sprite & 240;
        double var12 = (var10 + block.minZ * 16.0) / 256.0;
        double var14 = (var10 + block.maxZ * 16.0 - 0.01) / 256.0;
        double var16 = (var11 + block.minY * 16.0) / 256.0;
        double var18 = (var11 + block.maxY * 16.0 - 0.01) / 256.0;
        if (this.renderFlipped) {
            double var20 = var12;
            var12 = var14;
            var14 = var20;
        }

        if (block.minZ < 0.0 || block.maxZ > 1.0) {
            var12 = (var10 + 0.0F) / 256.0F;
            var14 = (var10 + 15.99F) / 256.0F;
        }

        if (block.minY < 0.0 || block.maxY > 1.0) {
            var16 = (var11 + 0.0F) / 256.0F;
            var18 = (var11 + 15.99F) / 256.0F;
        }

        double var30 = x + block.minX;
        double var22 = y + block.minY;
        double var24 = y + block.maxY;
        double var26 = z + block.minZ;
        double var28 = z + block.maxZ;
        var9.vertex(var30, var24, var28, var14, var16);
        var9.vertex(var30, var24, var26, var12, var16);
        var9.vertex(var30, var22, var26, var12, var18);
        var9.vertex(var30, var22, var28, var14, var18);
    }

    public void tesselateEastFace(Block block, double x, double y, double z, int sprite) {
        Tesselator var9 = Tesselator.INSTANCE;
        if (this.forcedSprite >= 0) {
            sprite = this.forcedSprite;
        }

        int var10 = (sprite & 15) << 4;
        int var11 = sprite & 240;
        double var12 = (var10 + block.minZ * 16.0) / 256.0;
        double var14 = (var10 + block.maxZ * 16.0 - 0.01) / 256.0;
        double var16 = (var11 + block.minY * 16.0) / 256.0;
        double var18 = (var11 + block.maxY * 16.0 - 0.01) / 256.0;
        if (this.renderFlipped) {
            double var20 = var12;
            var12 = var14;
            var14 = var20;
        }

        if (block.minZ < 0.0 || block.maxZ > 1.0) {
            var12 = (var10 + 0.0F) / 256.0F;
            var14 = (var10 + 15.99F) / 256.0F;
        }

        if (block.minY < 0.0 || block.maxY > 1.0) {
            var16 = (var11 + 0.0F) / 256.0F;
            var18 = (var11 + 15.99F) / 256.0F;
        }

        double var30 = x + block.maxX;
        double var22 = y + block.minY;
        double var24 = y + block.maxY;
        double var26 = z + block.minZ;
        double var28 = z + block.maxZ;
        var9.vertex(var30, var22, var28, var12, var18);
        var9.vertex(var30, var22, var26, var14, var18);
        var9.vertex(var30, var24, var26, var14, var16);
        var9.vertex(var30, var24, var28, var12, var16);
    }

    public void tesselateGuiItem(Block block, float tickDelta) {
        int var3 = block.getRenderType();
        Tesselator var4 = Tesselator.INSTANCE;
        if (var3 == 0) {
            block.resetShape();
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            float var5 = 0.5F;
            float var6 = 1.0F;
            float var7 = 0.8F;
            float var8 = 0.6F;
            var4.begin();
            var4.color(var6, var6, var6, tickDelta);
            this.tesselateBottomFace(block, 0.0, 0.0, 0.0, block.getSprite(0));
            var4.color(var5, var5, var5, tickDelta);
            this.tesselateTopFace(block, 0.0, 0.0, 0.0, block.getSprite(1));
            var4.color(var7, var7, var7, tickDelta);
            this.tesselateNorthFace(block, 0.0, 0.0, 0.0, block.getSprite(2));
            this.tesselateSouthFace(block, 0.0, 0.0, 0.0, block.getSprite(3));
            var4.color(var8, var8, var8, tickDelta);
            this.tesselateWestFace(block, 0.0, 0.0, 0.0, block.getSprite(4));
            this.tesselateEastFace(block, 0.0, 0.0, 0.0, block.getSprite(5));
            var4.end();
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        }
    }

    public void renderAsItem(Block block) {
        byte var2 = -1;
        Tesselator var3 = Tesselator.INSTANCE;
        int var4 = block.getRenderType();
        if (var4 == 0) {
            block.resetShape();
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            var3.begin();
            var3.normal(0.0F, -1.0F, 0.0F);
            this.tesselateBottomFace(block, 0.0, 0.0, 0.0, block.getSprite(0));
            var3.end();
            var3.begin();
            var3.normal(0.0F, 1.0F, 0.0F);
            this.tesselateTopFace(block, 0.0, 0.0, 0.0, block.getSprite(1));
            var3.end();
            var3.begin();
            var3.normal(0.0F, 0.0F, -1.0F);
            this.tesselateNorthFace(block, 0.0, 0.0, 0.0, block.getSprite(2));
            var3.end();
            var3.begin();
            var3.normal(0.0F, 0.0F, 1.0F);
            this.tesselateSouthFace(block, 0.0, 0.0, 0.0, block.getSprite(3));
            var3.end();
            var3.begin();
            var3.normal(-1.0F, 0.0F, 0.0F);
            this.tesselateWestFace(block, 0.0, 0.0, 0.0, block.getSprite(4));
            var3.end();
            var3.begin();
            var3.normal(1.0F, 0.0F, 0.0F);
            this.tesselateEastFace(block, 0.0, 0.0, 0.0, block.getSprite(5));
            var3.end();
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        } else if (var4 == 1) {
            var3.begin();
            var3.normal(0.0F, -1.0F, 0.0F);
            this.tesselateCross(block, var2, -0.5, -0.5, -0.5);
            var3.end();
        } else if (var4 == 13) {
            block.resetShape();
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            float var5 = 0.0625F;
            var3.begin();
            var3.normal(0.0F, -1.0F, 0.0F);
            this.tesselateBottomFace(block, 0.0, 0.0, 0.0, block.getSprite(0));
            var3.end();
            var3.begin();
            var3.normal(0.0F, 1.0F, 0.0F);
            this.tesselateTopFace(block, 0.0, 0.0, 0.0, block.getSprite(1));
            var3.end();
            var3.begin();
            var3.normal(0.0F, 0.0F, -1.0F);
            var3.addOffset(0.0F, 0.0F, var5);
            this.tesselateNorthFace(block, 0.0, 0.0, 0.0, block.getSprite(2));
            var3.addOffset(0.0F, 0.0F, -var5);
            var3.end();
            var3.begin();
            var3.normal(0.0F, 0.0F, 1.0F);
            var3.addOffset(0.0F, 0.0F, -var5);
            this.tesselateSouthFace(block, 0.0, 0.0, 0.0, block.getSprite(3));
            var3.addOffset(0.0F, 0.0F, var5);
            var3.end();
            var3.begin();
            var3.normal(-1.0F, 0.0F, 0.0F);
            var3.addOffset(var5, 0.0F, 0.0F);
            this.tesselateWestFace(block, 0.0, 0.0, 0.0, block.getSprite(4));
            var3.addOffset(-var5, 0.0F, 0.0F);
            var3.end();
            var3.begin();
            var3.normal(1.0F, 0.0F, 0.0F);
            var3.addOffset(-var5, 0.0F, 0.0F);
            this.tesselateEastFace(block, 0.0, 0.0, 0.0, block.getSprite(5));
            var3.addOffset(var5, 0.0F, 0.0F);
            var3.end();
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        } else if (var4 == 6) {
            var3.begin();
            var3.normal(0.0F, -1.0F, 0.0F);
            this.tesselatePlant(block, var2, -0.5, -0.5, -0.5);
            var3.end();
        } else if (var4 == 2) {
            var3.begin();
            var3.normal(0.0F, -1.0F, 0.0F);
            this.tesselateTorch(block, -0.5, -0.5, -0.5, 0.0, 0.0);
            var3.end();
        } else if (var4 == 10) {
            for (int var7 = 0; var7 < 2; var7++) {
                if (var7 == 0) {
                    block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.5F);
                }

                if (var7 == 1) {
                    block.setShape(0.0F, 0.0F, 0.5F, 1.0F, 0.5F, 1.0F);
                }

                GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
                var3.begin();
                var3.normal(0.0F, -1.0F, 0.0F);
                this.tesselateBottomFace(block, 0.0, 0.0, 0.0, block.getSprite(0));
                var3.end();
                var3.begin();
                var3.normal(0.0F, 1.0F, 0.0F);
                this.tesselateTopFace(block, 0.0, 0.0, 0.0, block.getSprite(1));
                var3.end();
                var3.begin();
                var3.normal(0.0F, 0.0F, -1.0F);
                this.tesselateNorthFace(block, 0.0, 0.0, 0.0, block.getSprite(2));
                var3.end();
                var3.begin();
                var3.normal(0.0F, 0.0F, 1.0F);
                this.tesselateSouthFace(block, 0.0, 0.0, 0.0, block.getSprite(3));
                var3.end();
                var3.begin();
                var3.normal(-1.0F, 0.0F, 0.0F);
                this.tesselateWestFace(block, 0.0, 0.0, 0.0, block.getSprite(4));
                var3.end();
                var3.begin();
                var3.normal(1.0F, 0.0F, 0.0F);
                this.tesselateEastFace(block, 0.0, 0.0, 0.0, block.getSprite(5));
                var3.end();
                GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            }
        } else if (var4 == 11) {
            for (int var8 = 0; var8 < 4; var8++) {
                float var6 = 0.125F;
                if (var8 == 0) {
                    block.setShape(0.5F - var6, 0.0F, 0.0F, 0.5F + var6, 1.0F, var6 * 2.0F);
                }

                if (var8 == 1) {
                    block.setShape(0.5F - var6, 0.0F, 1.0F - var6 * 2.0F, 0.5F + var6, 1.0F, 1.0F);
                }

                var6 = 0.0625F;
                if (var8 == 2) {
                    block.setShape(
                            0.5F - var6,
                            1.0F - var6 * 3.0F,
                            -var6 * 2.0F,
                            0.5F + var6,
                            1.0F - var6,
                            1.0F + var6 * 2.0F);
                }

                if (var8 == 3) {
                    block.setShape(
                            0.5F - var6,
                            0.5F - var6 * 3.0F,
                            -var6 * 2.0F,
                            0.5F + var6,
                            0.5F - var6,
                            1.0F + var6 * 2.0F);
                }

                GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
                var3.begin();
                var3.normal(0.0F, -1.0F, 0.0F);
                this.tesselateBottomFace(block, 0.0, 0.0, 0.0, block.getSprite(0));
                var3.end();
                var3.begin();
                var3.normal(0.0F, 1.0F, 0.0F);
                this.tesselateTopFace(block, 0.0, 0.0, 0.0, block.getSprite(1));
                var3.end();
                var3.begin();
                var3.normal(0.0F, 0.0F, -1.0F);
                this.tesselateNorthFace(block, 0.0, 0.0, 0.0, block.getSprite(2));
                var3.end();
                var3.begin();
                var3.normal(0.0F, 0.0F, 1.0F);
                this.tesselateSouthFace(block, 0.0, 0.0, 0.0, block.getSprite(3));
                var3.end();
                var3.begin();
                var3.normal(-1.0F, 0.0F, 0.0F);
                this.tesselateWestFace(block, 0.0, 0.0, 0.0, block.getSprite(4));
                var3.end();
                var3.begin();
                var3.normal(1.0F, 0.0F, 0.0F);
                this.tesselateEastFace(block, 0.0, 0.0, 0.0, block.getSprite(5));
                var3.end();
                GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            }

            block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    public static boolean isItem3d(int type) {
        if (type == 0) {
            return true;
        } else if (type == 13) {
            return true;
        } else {
            return type == 10 ? true : type == 11;
        }
    }
}
