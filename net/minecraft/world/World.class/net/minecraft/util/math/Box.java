package net.minecraft.util.math;

import net.minecraft.world.HitResult;

import java.util.ArrayList;
import java.util.List;

public class Box {
    private static List POOL = new ArrayList();
    private static int poolIndex = 0;
    public double minX;
    public double minY;
    public double minZ;
    public double maxX;
    public double maxY;
    public double maxZ;

    public static Box of(
            double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static void resetPool() {
        poolIndex = 0;
    }

    public static Box fromPool(
            double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        if (poolIndex >= POOL.size()) {
            POOL.add(of(0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        }

        return ((Box) POOL.get(poolIndex++)).set(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public Box set(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
        return this;
    }

    public Box expanded(double dx, double dy, double dz) {
        double var7 = this.minX;
        double var9 = this.minY;
        double var11 = this.minZ;
        double var13 = this.maxX;
        double var15 = this.maxY;
        double var17 = this.maxZ;
        if (dx < 0.0) {
            var7 += dx;
        }

        if (dx > 0.0) {
            var13 += dx;
        }

        if (dy < 0.0) {
            var9 += dy;
        }

        if (dy > 0.0) {
            var15 += dy;
        }

        if (dz < 0.0) {
            var11 += dz;
        }

        if (dz > 0.0) {
            var17 += dz;
        }

        return fromPool(var7, var9, var11, var13, var15, var17);
    }

    public Box grown(double dx, double dy, double dz) {
        double var7 = this.minX - dx;
        double var9 = this.minY - dy;
        double var11 = this.minZ - dz;
        double var13 = this.maxX + dx;
        double var15 = this.maxY + dy;
        double var17 = this.maxZ + dz;
        return fromPool(var7, var9, var11, var13, var15, var17);
    }

    public Box moved(double dx, double dy, double dz) {
        return fromPool(
                this.minX + dx,
                this.minY + dy,
                this.minZ + dz,
                this.maxX + dx,
                this.maxY + dy,
                this.maxZ + dz);
    }

    public double intersectX(Box box, double limit) {
        if (box.maxY <= this.minY || box.minY >= this.maxY) {
            return limit;
        } else if (!(box.maxZ <= this.minZ) && !(box.minZ >= this.maxZ)) {
            if (limit > 0.0 && box.maxX <= this.minX) {
                double var4 = this.minX - box.maxX;
                if (var4 < limit) {
                    limit = var4;
                }
            }

            if (limit < 0.0 && box.minX >= this.maxX) {
                double var6 = this.maxX - box.minX;
                if (var6 > limit) {
                    limit = var6;
                }
            }

            return limit;
        } else {
            return limit;
        }
    }

    public double intersectY(Box box, double limit) {
        if (box.maxX <= this.minX || box.minX >= this.maxX) {
            return limit;
        } else if (!(box.maxZ <= this.minZ) && !(box.minZ >= this.maxZ)) {
            if (limit > 0.0 && box.maxY <= this.minY) {
                double var4 = this.minY - box.maxY;
                if (var4 < limit) {
                    limit = var4;
                }
            }

            if (limit < 0.0 && box.minY >= this.maxY) {
                double var6 = this.maxY - box.minY;
                if (var6 > limit) {
                    limit = var6;
                }
            }

            return limit;
        } else {
            return limit;
        }
    }

    public double intersectZ(Box box, double limit) {
        if (box.maxX <= this.minX || box.minX >= this.maxX) {
            return limit;
        } else if (!(box.maxY <= this.minY) && !(box.minY >= this.maxY)) {
            if (limit > 0.0 && box.maxZ <= this.minZ) {
                double var4 = this.minZ - box.maxZ;
                if (var4 < limit) {
                    limit = var4;
                }
            }

            if (limit < 0.0 && box.minZ >= this.maxZ) {
                double var6 = this.maxZ - box.minZ;
                if (var6 > limit) {
                    limit = var6;
                }
            }

            return limit;
        } else {
            return limit;
        }
    }

    public boolean intersects(Box box) {
        if (box.maxX <= this.minX || box.minX >= this.maxX) {
            return false;
        } else {
            return box.maxY <= this.minY || box.minY >= this.maxY
                    ? false
                    : !(box.maxZ <= this.minZ) && !(box.minZ >= this.maxZ);
        }
    }

    public Box move(double dx, double dy, double dz) {
        this.minX += dx;
        this.minY += dy;
        this.minZ += dz;
        this.maxX += dx;
        this.maxY += dy;
        this.maxZ += dz;
        return this;
    }

    public double getAverageSideLength() {
        double var1 = this.maxX - this.minX;
        double var3 = this.maxY - this.minY;
        double var5 = this.maxZ - this.minZ;
        return (var1 + var3 + var5) / 3.0;
    }

    public Box copy() {
        return fromPool(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
    }

    public HitResult clip(Vec3d from, Vec3d to) {
        Vec3d var3 = from.intermediateWithX(to, this.minX);
        Vec3d var4 = from.intermediateWithX(to, this.maxX);
        Vec3d var5 = from.intermediateWithY(to, this.minY);
        Vec3d var6 = from.intermediateWithY(to, this.maxY);
        Vec3d var7 = from.intermediateWithZ(to, this.minZ);
        Vec3d var8 = from.intermediateWithZ(to, this.maxZ);
        if (!this.containsYZ(var3)) {
            var3 = null;
        }

        if (!this.containsYZ(var4)) {
            var4 = null;
        }

        if (!this.containsXZ(var5)) {
            var5 = null;
        }

        if (!this.containsXZ(var6)) {
            var6 = null;
        }

        if (!this.containsXY(var7)) {
            var7 = null;
        }

        if (!this.containsXY(var8)) {
            var8 = null;
        }

        Vec3d var9 = null;
        if (var3 != null
                && (var9 == null || from.squaredDistanceTo(var3) < from.squaredDistanceTo(var9))) {
            var9 = var3;
        }

        if (var4 != null
                && (var9 == null || from.squaredDistanceTo(var4) < from.squaredDistanceTo(var9))) {
            var9 = var4;
        }

        if (var5 != null
                && (var9 == null || from.squaredDistanceTo(var5) < from.squaredDistanceTo(var9))) {
            var9 = var5;
        }

        if (var6 != null
                && (var9 == null || from.squaredDistanceTo(var6) < from.squaredDistanceTo(var9))) {
            var9 = var6;
        }

        if (var7 != null
                && (var9 == null || from.squaredDistanceTo(var7) < from.squaredDistanceTo(var9))) {
            var9 = var7;
        }

        if (var8 != null
                && (var9 == null || from.squaredDistanceTo(var8) < from.squaredDistanceTo(var9))) {
            var9 = var8;
        }

        if (var9 == null) {
            return null;
        } else {
            byte var10 = -1;
            if (var9 == var3) {
                var10 = 4;
            }

            if (var9 == var4) {
                var10 = 5;
            }

            if (var9 == var5) {
                var10 = 0;
            }

            if (var9 == var6) {
                var10 = 1;
            }

            if (var9 == var7) {
                var10 = 2;
            }

            if (var9 == var8) {
                var10 = 3;
            }

            return new HitResult(0, 0, 0, var10, var9);
        }
    }

    private boolean containsYZ(Vec3d vec) {
        return vec == null
                ? false
                : vec.y >= this.minY
                        && vec.y <= this.maxY
                        && vec.z >= this.minZ
                        && vec.z <= this.maxZ;
    }

    private boolean containsXZ(Vec3d vec) {
        return vec == null
                ? false
                : vec.x >= this.minX
                        && vec.x <= this.maxX
                        && vec.z >= this.minZ
                        && vec.z <= this.maxZ;
    }

    private boolean containsXY(Vec3d vec) {
        return vec == null
                ? false
                : vec.x >= this.minX
                        && vec.x <= this.maxX
                        && vec.y >= this.minY
                        && vec.y <= this.maxY;
    }

    public void set(Box box) {
        this.minX = box.minX;
        this.minY = box.minY;
        this.minZ = box.minZ;
        this.maxX = box.maxX;
        this.maxY = box.maxY;
        this.maxZ = box.maxZ;
    }
}
