package net.minecraft.client;

public class TickTimer {
    public float tps;
    private double timeSec;
    public int ticksThisFrame;
    public float partialTick;
    public float tpsScale = 1.0F;
    public float tickDelta = 0.0F;
    private long lastTickTime;
    private long cumTickTime;
    private double tickTimeCorrection = 1.0;

    public TickTimer(float tps) {
        this.tps = tps;
        this.lastTickTime = System.currentTimeMillis();
        this.cumTickTime = System.nanoTime() / 1000000L;
    }

    public void advance() {
        long var1 = System.currentTimeMillis();
        long var3 = var1 - this.lastTickTime;
        long var5 = System.nanoTime() / 1000000L;
        if (var3 > 1000L) {
            long var7 = var5 - this.cumTickTime;
            double var9 = (double) var3 / var7;
            this.tickTimeCorrection =
                    this.tickTimeCorrection + (var9 - this.tickTimeCorrection) * 0.2F;
            this.lastTickTime = var1;
            this.cumTickTime = var5;
        }

        if (var3 < 0L) {
            this.lastTickTime = var1;
            this.cumTickTime = var5;
        }

        double var11 = var5 / 1000.0;
        double var12 = (var11 - this.timeSec) * this.tickTimeCorrection;
        this.timeSec = var11;
        if (var12 < 0.0) {
            var12 = 0.0;
        }

        if (var12 > 1.0) {
            var12 = 1.0;
        }

        this.tickDelta = (float) (this.tickDelta + var12 * this.tpsScale * this.tps);
        this.ticksThisFrame = (int) this.tickDelta;
        this.tickDelta = this.tickDelta - this.ticksThisFrame;
        if (this.ticksThisFrame > 10) {
            this.ticksThisFrame = 10;
        }

        this.partialTick = this.tickDelta;
    }
}
