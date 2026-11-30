package net.minecraft.world.gen.feature;

import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.Random;

public class LargeOakTreeFeature extends Feature {
    static final byte[] MINOR_AXES = new byte[] {2, 0, 0, 1, 2, 1};
    Random random = new Random();
    World world;
    int[] origin = new int[] {0, 0, 0};
    int height = 0;
    int trunkHeight;
    double trunkScale = 0.618;
    double branchDensity = 1.0;
    double branchSlope = 0.381;
    double branchLengthScale = 1.0;
    double foliageDensity = 1.0;
    int trunkWidth = 1;
    int maxTrunkHeight = 12;
    int foliageClusterHeight = 4;
    int[][] branches;

    void makeBranches() {
        this.trunkHeight = (int) (this.height * this.trunkScale);
        if (this.trunkHeight >= this.height) {
            this.trunkHeight = this.height - 1;
        }

        int var1 = (int) (1.382 + Math.pow(this.foliageDensity * this.height / 13.0, 2.0));
        if (var1 < 1) {
            var1 = 1;
        }

        int[][] var2 = new int[var1 * this.height][4];
        int var3 = this.origin[1] + this.height - this.foliageClusterHeight;
        int var4 = 1;
        int var5 = this.origin[1] + this.trunkHeight;
        int var6 = var3 - this.origin[1];
        var2[0][0] = this.origin[0];
        var2[0][1] = var3;
        var2[0][2] = this.origin[2];
        var2[0][3] = var5;
        var3--;

        while (var6 >= 0) {
            int var7 = 0;
            float var8 = this.getTreeShape(var6);
            if (var8 < 0.0F) {
                var3--;
                var6--;
            } else {
                for (double var9 = 0.5; var7 < var1; var7++) {
                    double var11 =
                            this.branchLengthScale * (var8 * (this.random.nextFloat() + 0.328));
                    double var13 = this.random.nextFloat() * 2.0 * 3.14159;
                    int var15 = (int) (var11 * Math.sin(var13) + this.origin[0] + var9);
                    int var16 = (int) (var11 * Math.cos(var13) + this.origin[2] + var9);
                    int[] var17 = new int[] {var15, var3, var16};
                    int[] var18 = new int[] {var15, var3 + this.foliageClusterHeight, var16};
                    if (this.tryBranch(var17, var18) == -1) {
                        int[] var19 = new int[] {this.origin[0], this.origin[1], this.origin[2]};
                        double var20 =
                                Math.sqrt(
                                        Math.pow(Math.abs(this.origin[0] - var17[0]), 2.0)
                                                + Math.pow(
                                                        Math.abs(this.origin[2] - var17[2]), 2.0));
                        double var22 = var20 * this.branchSlope;
                        if (var17[1] - var22 > var5) {
                            var19[1] = var5;
                        } else {
                            var19[1] = (int) (var17[1] - var22);
                        }

                        if (this.tryBranch(var19, var17) == -1) {
                            var2[var4][0] = var15;
                            var2[var4][1] = var3;
                            var2[var4][2] = var16;
                            var2[var4][3] = var19[1];
                            var4++;
                        }
                    }
                }

                var3--;
                var6--;
            }
        }

        this.branches = new int[var4][4];
        System.arraycopy(var2, 0, this.branches, 0, var4);
    }

    void placeCluster(int x, int y, int z, float shape, byte majorAxis, int clusterBlock) {
        int var7 = (int) (shape + 0.618);
        byte var8 = MINOR_AXES[majorAxis];
        byte var9 = MINOR_AXES[majorAxis + 3];
        int[] var10 = new int[] {x, y, z};
        int[] var11 = new int[] {0, 0, 0};
        int var12 = -var7;
        int var13 = -var7;

        for (var11[majorAxis] = var10[majorAxis]; var12 <= var7; var12++) {
            var11[var8] = var10[var8] + var12;
            var13 = -var7;

            while (var13 <= var7) {
                double var15 =
                        Math.sqrt(
                                Math.pow(Math.abs(var12) + 0.5, 2.0)
                                        + Math.pow(Math.abs(var13) + 0.5, 2.0));
                if (var15 > shape) {
                    var13++;
                } else {
                    var11[var9] = var10[var9] + var13;
                    int var14 = this.world.getBlock(var11[0], var11[1], var11[2]);
                    if (var14 != 0 && var14 != 18) {
                        var13++;
                    } else {
                        this.world.setBlockQuietly(var11[0], var11[1], var11[2], clusterBlock);
                        var13++;
                    }
                }
            }
        }
    }

    float getTreeShape(int height) {
        if (height < this.height * 0.3) {
            return -1.618F;
        } else {
            float var2 = this.height / 2.0F;
            float var3 = this.height / 2.0F - height;
            float var4;
            if (var3 == 0.0F) {
                var4 = var2;
            } else if (Math.abs(var3) >= var2) {
                var4 = 0.0F;
            } else {
                var4 =
                        (float)
                                Math.sqrt(
                                        Math.pow(Math.abs(var2), 2.0)
                                                - Math.pow(Math.abs(var3), 2.0));
            }

            return var4 * 0.5F;
        }
    }

    float getClusterShape(int layer) {
        if (layer < 0 || layer >= this.foliageClusterHeight) {
            return -1.0F;
        } else {
            return layer != 0 && layer != this.foliageClusterHeight - 1 ? 3.0F : 2.0F;
        }
    }

    void placeFoliageCluster(int x, int baseY, int z) {
        int var4 = baseY;

        for (int var5 = baseY + this.foliageClusterHeight; var4 < var5; var4++) {
            float var6 = this.getClusterShape(var4 - baseY);
            this.placeCluster(x, var4, z, var6, (byte) 1, 18);
        }
    }

    void placeBranch(int[] from, int[] to, int log) {
        int[] var4 = new int[] {0, 0, 0};
        byte var5 = 0;

        byte var6;
        for (var6 = 0; var5 < 3; var5++) {
            var4[var5] = to[var5] - from[var5];
            if (Math.abs(var4[var5]) > Math.abs(var4[var6])) {
                var6 = var5;
            }
        }

        if (var4[var6] != 0) {
            byte var7 = MINOR_AXES[var6];
            byte var8 = MINOR_AXES[var6 + 3];
            byte var9;
            if (var4[var6] > 0) {
                var9 = 1;
            } else {
                var9 = -1;
            }

            double var10 = (double) var4[var7] / var4[var6];
            double var12 = (double) var4[var8] / var4[var6];
            int[] var14 = new int[] {0, 0, 0};
            byte var15 = 0;

            for (int var16 = var4[var6] + var9; var15 != var16; var15 += var9) {
                var14[var6] = MathHelper.floor(from[var6] + var15 + 0.5);
                var14[var7] = MathHelper.floor(from[var7] + var15 * var10 + 0.5);
                var14[var8] = MathHelper.floor(from[var8] + var15 * var12 + 0.5);
                this.world.setBlockQuietly(var14[0], var14[1], var14[2], log);
            }
        }
    }

    void placeFoliage() {
        int var1 = 0;

        for (int var2 = this.branches.length; var1 < var2; var1++) {
            int var3 = this.branches[var1][0];
            int var4 = this.branches[var1][1];
            int var5 = this.branches[var1][2];
            this.placeFoliageCluster(var3, var4, var5);
        }
    }

    boolean shouldPlaceBranch(int height) {
        return !(height < this.height * 0.2);
    }

    void placeTrunk() {
        int var1 = this.origin[0];
        int var2 = this.origin[1];
        int var3 = this.origin[1] + this.trunkHeight;
        int var4 = this.origin[2];
        int[] var5 = new int[] {var1, var2, var4};
        int[] var6 = new int[] {var1, var3, var4};
        this.placeBranch(var5, var6, 17);
        if (this.trunkWidth == 2) {
            var5[0]++;
            var6[0]++;
            this.placeBranch(var5, var6, 17);
            var5[2]++;
            var6[2]++;
            this.placeBranch(var5, var6, 17);
            var5[0] += -1;
            var6[0] += -1;
            this.placeBranch(var5, var6, 17);
        }
    }

    void placeBranches() {
        int var1 = 0;
        int var2 = this.branches.length;

        for (int[] var3 = new int[] {this.origin[0], this.origin[1], this.origin[2]};
                var1 < var2;
                var1++) {
            int[] var4 = this.branches[var1];
            int[] var5 = new int[] {var4[0], var4[1], var4[2]};
            var3[1] = var4[3];
            int var6 = var3[1] - this.origin[1];
            if (this.shouldPlaceBranch(var6)) {
                this.placeBranch(var3, var5, 17);
            }
        }
    }

    int tryBranch(int[] from, int[] to) {
        int[] var3 = new int[] {0, 0, 0};
        byte var4 = 0;

        byte var5;
        for (var5 = 0; var4 < 3; var4++) {
            var3[var4] = to[var4] - from[var4];
            if (Math.abs(var3[var4]) > Math.abs(var3[var5])) {
                var5 = var4;
            }
        }

        if (var3[var5] == 0) {
            return -1;
        } else {
            byte var6 = MINOR_AXES[var5];
            byte var7 = MINOR_AXES[var5 + 3];
            byte var8;
            if (var3[var5] > 0) {
                var8 = 1;
            } else {
                var8 = -1;
            }

            double var9 = (double) var3[var6] / var3[var5];
            double var11 = (double) var3[var7] / var3[var5];
            int[] var13 = new int[] {0, 0, 0};
            byte var14 = 0;

            int var15;
            for (var15 = var3[var5] + var8; var14 != var15; var14 += var8) {
                var13[var5] = from[var5] + var14;
                var13[var6] = (int) (from[var6] + var14 * var9);
                var13[var7] = (int) (from[var7] + var14 * var11);
                int var16 = this.world.getBlock(var13[0], var13[1], var13[2]);
                if (var16 != 0 && var16 != 18) {
                    break;
                }
            }

            return var14 == var15 ? -1 : Math.abs((int) var14);
        }
    }

    boolean canPlace() {
        int[] var1 = new int[] {this.origin[0], this.origin[1], this.origin[2]};
        int[] var2 = new int[] {this.origin[0], this.origin[1] + this.height - 1, this.origin[2]};
        int var3 = this.world.getBlock(this.origin[0], this.origin[1] - 1, this.origin[2]);
        if (var3 != 2 && var3 != 3) {
            return false;
        } else {
            int var4 = this.tryBranch(var1, var2);
            if (var4 == -1) {
                return true;
            } else if (var4 < 6) {
                return false;
            } else {
                this.height = var4;
                return true;
            }
        }
    }

    @Override
    public void prepare(double d0, double d1, double d2) {
        this.maxTrunkHeight = (int) (d0 * 12.0);
        if (d0 > 0.5) {
            this.foliageClusterHeight = 5;
        }

        this.branchLengthScale = d1;
        this.foliageDensity = d2;
    }

    @Override
    public boolean place(World world, Random random, int x, int y, int z) {
        this.world = world;
        long var6 = random.nextLong();
        this.random.setSeed(var6);
        this.origin[0] = x;
        this.origin[1] = y;
        this.origin[2] = z;
        if (this.height == 0) {
            this.height = 5 + this.random.nextInt(this.maxTrunkHeight);
        }

        if (!this.canPlace()) {
            return false;
        } else {
            this.makeBranches();
            this.placeFoliage();
            this.placeTrunk();
            this.placeBranches();
            return true;
        }
    }
}
