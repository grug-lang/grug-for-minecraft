package net.minecraft.client.render.world;

import net.minecraft.entity.Entity;

import java.util.Comparator;

public class DistanceChunkSorter implements Comparator {
    private Entity camera;

    public DistanceChunkSorter(Entity camera) {
        this.camera = camera;
    }

    public int compare(RenderChunk renderChunk, RenderChunk renderChunk2) {
        return renderChunk.squaredDistanceToCenter(this.camera)
                        < renderChunk2.squaredDistanceToCenter(this.camera)
                ? -1
                : 1;
    }
}
