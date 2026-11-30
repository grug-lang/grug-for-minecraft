package net.minecraft.util.math;

import java.util.ArrayList;
import java.util.List;

public class Vec3d {
    private static List POOL = new ArrayList();
    private static int poolIndex = 0;
    public double x;
    public double y;
    public double z;

    public static Vec3d of(double x, double y, double z) {
        return new Vec3d(x, y, z);
    }

    public static void resetPool() {
        poolIndex = 0;
    }

    public static Vec3d fromPool(double x, double y, double z) {
        if (poolIndex >= POOL.size()) {
            POOL.add(of(0.0, 0.0, 0.0));
        }

        return ((Vec3d) POOL.get(poolIndex++)).subtract(x, y, z);
    }

    private Vec3d(double x, double y, double z) {
        if (x == -0.0) {
            x = 0.0;
        }

        if (y == -0.0) {
            y = 0.0;
        }

        if (z == -0.0) {
            z = 0.0;
        }

        this.x = x;
        this.y = y;
        this.z = z;
    }

    private Vec3d subtract(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    public Vec3d subtractFrom(Vec3d vec) {
        return fromPool(vec.x - this.x, vec.y - this.y, vec.z - this.z);
    }

    public Vec3d normalize() {
        double var1 = MathHelper.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
        return var1 < 1.0E-4
                ? fromPool(0.0, 0.0, 0.0)
                : fromPool(this.x / var1, this.y / var1, this.z / var1);
    }

    public Vec3d cross(Vec3d vec) {
        return fromPool(
                this.y * vec.z - this.z * vec.y,
                this.z * vec.x - this.x * vec.z,
                this.x * vec.y - this.y * vec.x);
    }

    public Vec3d add(double x, double y, double z) {
        return fromPool(this.x + x, this.y + y, this.z + z);
    }

    public double distanceTo(Vec3d vec) {
        double var2 = vec.x - this.x;
        double var4 = vec.y - this.y;
        double var6 = vec.z - this.z;
        return MathHelper.sqrt(var2 * var2 + var4 * var4 + var6 * var6);
    }

    public double squaredDistanceTo(Vec3d vec) {
        double var2 = vec.x - this.x;
        double var4 = vec.y - this.y;
        double var6 = vec.z - this.z;
        return var2 * var2 + var4 * var4 + var6 * var6;
    }

    public double squaredDistanceTo(double x, double y, double z) {
        double var7 = x - this.x;
        double var9 = y - this.y;
        double var11 = z - this.z;
        return var7 * var7 + var9 * var9 + var11 * var11;
    }

    public double length() {
        return MathHelper.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
    }

    public Vec3d intermediateWithX(Vec3d vec, double x) {
        double var4 = vec.x - this.x;
        double var6 = vec.y - this.y;
        double var8 = vec.z - this.z;
        if (var4 * var4 < 1.0E-7F) {
            return null;
        } else {
            double var10 = (x - this.x) / var4;
            return !(var10 < 0.0) && !(var10 > 1.0)
                    ? fromPool(this.x + var4 * var10, this.y + var6 * var10, this.z + var8 * var10)
                    : null;
        }
    }

    public Vec3d intermediateWithY(Vec3d vec, double y) {
        double var4 = vec.x - this.x;
        double var6 = vec.y - this.y;
        double var8 = vec.z - this.z;
        if (var6 * var6 < 1.0E-7F) {
            return null;
        } else {
            double var10 = (y - this.y) / var6;
            return !(var10 < 0.0) && !(var10 > 1.0)
                    ? fromPool(this.x + var4 * var10, this.y + var6 * var10, this.z + var8 * var10)
                    : null;
        }
    }

    public Vec3d intermediateWithZ(Vec3d vec, double z) {
        double var4 = vec.x - this.x;
        double var6 = vec.y - this.y;
        double var8 = vec.z - this.z;
        if (var8 * var8 < 1.0E-7F) {
            return null;
        } else {
            double var10 = (z - this.z) / var8;
            return !(var10 < 0.0) && !(var10 > 1.0)
                    ? fromPool(this.x + var4 * var10, this.y + var6 * var10, this.z + var8 * var10)
                    : null;
        }
    }

    @Override
    public String toString() {
        return "(" + this.x + ", " + this.y + ", " + this.z + ")";
    }

    public void rotateX(float angle) {
        float var2 = MathHelper.cos(angle);
        float var3 = MathHelper.sin(angle);
        double var4 = this.x;
        double var6 = this.y * var2 + this.z * var3;
        double var8 = this.z * var2 - this.y * var3;
        this.x = var4;
        this.y = var6;
        this.z = var8;
    }

    public void rotateY(float angle) {
        float var2 = MathHelper.cos(angle);
        float var3 = MathHelper.sin(angle);
        double var4 = this.x * var2 + this.z * var3;
        double var6 = this.y;
        double var8 = this.z * var2 - this.x * var3;
        this.x = var4;
        this.y = var6;
        this.z = var8;
    }
}
