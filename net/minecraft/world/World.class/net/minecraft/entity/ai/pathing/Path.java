package net.minecraft.entity.ai.pathing;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

public class Path {
    private final PathNode[] nodes;
    public final int length;
    private int currentIndex;

    public Path(PathNode[] nodes) {
        this.nodes = nodes;
        this.length = nodes.length;
    }

    public void advance() {
        this.currentIndex++;
    }

    public boolean isDone() {
        return this.currentIndex >= this.nodes.length;
    }

    public Vec3d getPos(Entity target) {
        double var2 = this.nodes[this.currentIndex].x + (int) (target.width + 1.0F) * 0.5;
        double var4 = this.nodes[this.currentIndex].y;
        double var6 = this.nodes[this.currentIndex].z + (int) (target.width + 1.0F) * 0.5;
        return Vec3d.fromPool(var2, var4, var6);
    }
}
