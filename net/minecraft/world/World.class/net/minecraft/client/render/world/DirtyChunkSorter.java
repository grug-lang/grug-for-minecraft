package net.minecraft.client.render.world;

import net.minecraft.entity.mob.player.PlayerEntity;

import java.util.Comparator;

public class DirtyChunkSorter implements Comparator {
    private PlayerEntity camera;

    public DirtyChunkSorter(PlayerEntity camera) {
        this.camera = camera;
    }

    public int compare(RenderChunk renderChunk, RenderChunk renderChunk2) {
        boolean var3 = renderChunk.visible;
        boolean var4 = renderChunk2.visible;
        if (var3 && !var4) {
            return 1;
        } else if (var4 && !var3) {
            return -1;
        } else {
            return renderChunk.squaredDistanceToCenter(this.camera)
                            < renderChunk2.squaredDistanceToCenter(this.camera)
                    ? 1
                    : -1;
        }
    }
}
