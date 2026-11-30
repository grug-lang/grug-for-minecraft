package net.minecraft.world;

public class ScheduledTick implements Comparable {
    private static long idCounter = 0L;
    public int x;
    public int y;
    public int z;
    public int block;
    public long time;
    private long id = idCounter++;

    public ScheduledTick(int x, int y, int z, int block) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.block = block;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof ScheduledTick)) {
            return false;
        } else {
            ScheduledTick var2 = (ScheduledTick) object;
            return this.x == var2.x
                    && this.y == var2.y
                    && this.z == var2.z
                    && this.block == var2.block;
        }
    }

    @Override
    public int hashCode() {
        return (this.x * 128 * 1024 + this.z * 128 + this.y) * 256 + this.block;
    }

    public ScheduledTick setTime(long time) {
        this.time = time;
        return this;
    }

    public int compareTo(ScheduledTick scheduledTick) {
        if (this.time < scheduledTick.time) {
            return -1;
        } else if (this.time > scheduledTick.time) {
            return 1;
        } else if (this.id < scheduledTick.id) {
            return -1;
        } else {
            return this.id > scheduledTick.id ? 1 : 0;
        }
    }
}
