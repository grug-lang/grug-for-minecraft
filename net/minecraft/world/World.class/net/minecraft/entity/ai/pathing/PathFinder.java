package net.minecraft.entity.ai.pathing;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.Int2ObjectHashMap;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.WorldView;

public class PathFinder {
    private WorldView world;
    private BinaryHeap heap = new BinaryHeap();
    private Int2ObjectHashMap nodes = new Int2ObjectHashMap();
    private PathNode[] neighbors = new PathNode[32];

    public PathFinder(WorldView world) {
        this.world = world;
    }

    public Path findPath(Entity entity, Entity target, float range) {
        return this.findPath(entity, target.x, target.shape.minY, target.z, range);
    }

    public Path findPath(Entity entity, int x, int y, int z, float range) {
        return this.findPath(
                entity, (double) (x + 0.5F), (double) (y + 0.5F), (double) (z + 0.5F), range);
    }

    private Path findPath(Entity entity, double x, double y, double z, float range) {
        this.heap.clear();
        this.nodes.clear();
        PathNode var9 =
                this.getOrAddNode(
                        MathHelper.floor(entity.shape.minX),
                        MathHelper.floor(entity.shape.minY),
                        MathHelper.floor(entity.shape.minZ));
        PathNode var10 =
                this.getOrAddNode(
                        MathHelper.floor(x - entity.width / 2.0F),
                        MathHelper.floor(y),
                        MathHelper.floor(z - entity.width / 2.0F));
        PathNode var11 =
                new PathNode(
                        MathHelper.floor(entity.width + 1.0F),
                        MathHelper.floor(entity.height + 1.0F),
                        MathHelper.floor(entity.width + 1.0F));
        return this.buildPath(entity, var9, var10, var11, range);
    }

    private Path buildPath(
            Entity entity, PathNode start, PathNode target, PathNode bounds, float range) {
        start.distanceFromStart = 0.0F;
        start.distanceToTarget = start.distanceTo(target);
        start.weight = start.distanceToTarget;
        this.heap.clear();
        this.heap.insert(start);
        PathNode var6 = start;

        while (!this.heap.isEmpty()) {
            PathNode var7 = this.heap.pop();
            if (var7.hash == target.hash) {
                return this.buildPath(start, target);
            }

            if (var7.distanceTo(target) < var6.distanceTo(target)) {
                var6 = var7;
            }

            var7.visited = true;
            int var8 = this.getNeighbors(entity, var7, bounds, target, range);

            for (int var9 = 0; var9 < var8; var9++) {
                PathNode var10 = this.neighbors[var9];
                float var11 = var7.distanceFromStart + var7.distanceTo(var10);
                if (!var10.isInHeap() || var11 < var10.distanceFromStart) {
                    var10.prev = var7;
                    var10.distanceFromStart = var11;
                    var10.distanceToTarget = var10.distanceTo(target);
                    if (var10.isInHeap()) {
                        this.heap.setWeight(
                                var10, var10.distanceFromStart + var10.distanceToTarget);
                    } else {
                        var10.weight = var10.distanceFromStart + var10.distanceToTarget;
                        this.heap.insert(var10);
                    }
                }
            }
        }

        return var6 == start ? null : this.buildPath(start, var6);
    }

    private int getNeighbors(
            Entity entity, PathNode node, PathNode bounds, PathNode target, float range) {
        int var6 = 0;
        byte var7 = 0;
        if (this.getBlockingType(entity, node.x, node.y + 1, node.z, bounds) > 0) {
            var7 = 1;
        }

        PathNode var8 = this.getValidNode(entity, node.x, node.y, node.z + 1, bounds, var7);
        PathNode var9 = this.getValidNode(entity, node.x - 1, node.y, node.z, bounds, var7);
        PathNode var10 = this.getValidNode(entity, node.x + 1, node.y, node.z, bounds, var7);
        PathNode var11 = this.getValidNode(entity, node.x, node.y, node.z - 1, bounds, var7);
        if (var8 != null && !var8.visited && var8.distanceTo(target) < range) {
            this.neighbors[var6++] = var8;
        }

        if (var9 != null && !var9.visited && var9.distanceTo(target) < range) {
            this.neighbors[var6++] = var9;
        }

        if (var10 != null && !var10.visited && var10.distanceTo(target) < range) {
            this.neighbors[var6++] = var10;
        }

        if (var11 != null && !var11.visited && var11.distanceTo(target) < range) {
            this.neighbors[var6++] = var11;
        }

        return var6;
    }

    private PathNode getValidNode(
            Entity entity, int x, int y, int z, PathNode bounds, int neighborBlockingType) {
        PathNode var7 = null;
        if (this.getBlockingType(entity, x, y, z, bounds) > 0) {
            var7 = this.getOrAddNode(x, y, z);
        }

        if (var7 == null
                && this.getBlockingType(entity, x, y + neighborBlockingType, z, bounds) > 0) {
            var7 = this.getOrAddNode(x, y + neighborBlockingType, z);
            y += neighborBlockingType;
        }

        if (var7 != null) {
            int var8 = 0;

            int var10;
            for (boolean var9 = false;
                    y > 0 && (var10 = this.getBlockingType(entity, x, y - 1, z, bounds)) > 0;
                    y--) {
                if (var10 < 0) {
                    return null;
                }

                if (++var8 >= 4) {
                    return null;
                }
            }

            if (y > 0) {
                var7 = this.getOrAddNode(x, y, z);
            }
        }

        return var7;
    }

    private final PathNode getOrAddNode(int x, int y, int z) {
        int var4 = x | y << 10 | z << 20;
        PathNode var5 = (PathNode) this.nodes.get(var4);
        if (var5 == null) {
            var5 = new PathNode(x, y, z);
            this.nodes.put(var4, var5);
        }

        return var5;
    }

    private int getBlockingType(Entity entity, int x, int y, int z, PathNode bounds) {
        for (int var6 = x; var6 < x + bounds.x; var6++) {
            for (int var7 = y; var7 < y + bounds.y; var7++) {
                for (int var8 = z; var8 < z + bounds.z; var8++) {
                    Material var9 = this.world.getMaterial(x, y, z);
                    if (var9.blocksMovement()) {
                        return 0;
                    }

                    if (var9 == Material.WATER || var9 == Material.LAVA) {
                        return -1;
                    }
                }
            }
        }

        return 1;
    }

    private Path buildPath(PathNode start, PathNode target) {
        int var3 = 1;

        for (PathNode var4 = target; var4.prev != null; var4 = var4.prev) {
            var3++;
        }

        PathNode[] var5 = new PathNode[var3];
        PathNode var7 = target;

        for (var5[--var3] = target; var7.prev != null; var5[--var3] = var7) {
            var7 = var7.prev;
        }

        return new Path(var5);
    }
}
