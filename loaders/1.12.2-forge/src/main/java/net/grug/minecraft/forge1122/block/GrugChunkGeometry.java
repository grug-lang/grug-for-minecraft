package net.grug.minecraft.forge1122.block;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugGeometry;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.property.IUnlistedProperty;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * What a custom rendered block's {@code render()} drew at one position, carried on the extended
 * block state from the chunk compile to the block's baked model (#3168).
 */
@GrugGenerated("a value the game's renderer carries from the block to its model")
public final class GrugChunkGeometry {

    public static final IUnlistedProperty<GrugChunkGeometry> PROPERTY =
            new IUnlistedProperty<GrugChunkGeometry>() {
                @Override
                public String getName() {
                    return "grug_geometry";
                }

                @Override
                public boolean isValid(GrugChunkGeometry value) {
                    return true;
                }

                @Override
                public Class<GrugChunkGeometry> getType() {
                    return GrugChunkGeometry.class;
                }

                @Override
                public String valueToString(GrugChunkGeometry value) {
                    return "geometry";
                }
            };

    /**
     * The thread that draws no script geometry for now, or null: the client's, while a test's call
     * waits for it. A block it skips is left in {@link #DEFERRED} to be drawn after a later frame.
     */
    public static volatile Thread deferredThread;

    public static final Queue<BlockPos> DEFERRED = new ConcurrentLinkedQueue<BlockPos>();

    /**
     * Blocks whose copy or data reached the client, or whose draw was deferred. The game compiles
     * only the chunks it can see, so the next frame runs each one's {@code render()} itself, as the
     * loaders that compile every changed chunk would.
     */
    public static final Queue<BlockPos> RECEIVED = new ConcurrentLinkedQueue<BlockPos>();

    public final GrugGeometry geometry;

    /** Bit {@code i} is set when the neighbour on the side with index {@code i} leaves it seen. */
    public final int visibleSides;

    GrugChunkGeometry(GrugGeometry geometry, int visibleSides) {
        this.geometry = geometry;
        this.visibleSides = visibleSides;
    }
}
