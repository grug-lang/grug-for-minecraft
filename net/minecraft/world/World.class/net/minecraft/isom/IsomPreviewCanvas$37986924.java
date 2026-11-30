package net.minecraft.isom;

import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.chunk.ReadOnlyChunkCache;
import net.minecraft.world.chunk.storage.AlphaChunkStorage;

import java.io.File;

class IsomPreviewCanvas$37986924 extends World {
    IsomPreviewCanvas$37986924(IsomPreviewCanvas isomPreviewCanvas, File file, String string) {
        super(file, string);
        this.f_22698867 = isomPreviewCanvas;
    }

    @Override
    protected ChunkSource createChunkCache(File dir) {
        return new ReadOnlyChunkCache(this, new AlphaChunkStorage(dir, false));
    }
}
