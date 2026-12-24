package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.client.render.world.WorldRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Unpacks the block breaking event: a 12-bit id below the metadata (#3196). */
@Mixin(WorldRenderer.class)
public class WorldRendererExtendedIdsMixin {

    /** The two reads of the id. The third 255 masks the metadata and stays. */
    @ModifyConstant(
            method = "doEvent",
            constant = {
                @Constant(intValue = 255, ordinal = 0),
                @Constant(intValue = 255, ordinal = 1)
            },
            require = 2)
    private int grug$idMask(int mask) {
        return GrugExtendedIds.CAPACITY - 1;
    }

    @ModifyConstant(method = "doEvent", constant = @Constant(intValue = 8))
    private int grug$metadataShift(int shift) {
        return 12;
    }
}
