package net.grug.minecraft.forge1122.block;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugGeometry;
import net.minecraftforge.common.property.IUnlistedProperty;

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

    public final GrugGeometry geometry;

    /** Bit {@code i} is set when the neighbour on the side with index {@code i} leaves it seen. */
    public final int visibleSides;

    GrugChunkGeometry(GrugGeometry geometry, int visibleSides) {
        this.geometry = geometry;
        this.visibleSides = visibleSides;
    }
}
