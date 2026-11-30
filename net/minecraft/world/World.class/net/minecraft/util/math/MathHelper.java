package net.minecraft.util.math;

public class MathHelper {
    private static float[] SINE_TABLE = new float[65536];

    public static final float sin(float x) {
        return SINE_TABLE[(int) (x * 10430.378F) & 65535];
    }

    public static final float cos(float x) {
        return SINE_TABLE[(int) (x * 10430.378F + 16384.0F) & 65535];
    }

    public static final float sqrt(float x) {
        return (float) Math.sqrt(x);
    }

    public static final float sqrt(double x) {
        return (float) Math.sqrt(x);
    }

    public static int floor(float x) {
        int var1 = (int) x;
        return x < var1 ? var1 - 1 : var1;
    }

    public static int floor(double x) {
        int var2 = (int) x;
        return x < var2 ? var2 - 1 : var2;
    }

    public static float abs(float x) {
        return x >= 0.0F ? x : -x;
    }

    public static double absMax(double a, double b) {
        if (a < 0.0) {
            a = -a;
        }

        if (b < 0.0) {
            b = -b;
        }

        return a > b ? a : b;
    }

    public static int floorDiv(int a, int b) {
        return a < 0 ? -((-a - 1) / b) - 1 : a / b;
    }

    static {
        for (int var0 = 0; var0 < 65536; var0++) {
            SINE_TABLE[var0] = (float) Math.sin(var0 * Math.PI * 2.0 / 65536.0);
        }
    }
}
