package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.core.GrugRandomTicks;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Runs no random block samples while a test drives a {@code GRUG_CI} game, so natural terrain
 * outside the test room stops changing a capture (#2252).
 *
 * <p>StationAPI's Beta mapping calls the chunk tick {@code manageChunkUpdatesAndEvents}, and it
 * samples 80 blocks per chunk. The count is what the loop bound becomes, so a frozen run leaves the
 * loop with nothing to do and the game needs no new branch: the decision lives in {@link
 * GrugRandomTicks#samples(int)}, where a unit test covers both answers.
 */
@GrugGenerated(
        "a mixin into the game's chunk tick: the game runs it, and GrugRandomTicksTest covers the"
                + " freeze decision")
@Mixin(World.class)
public abstract class WorldRandomTicksMixin {
    @ModifyConstant(method = "manageChunkUpdatesAndEvents", constant = @Constant(intValue = 80))
    private int grug$randomTickSamples(int samples) {
        return GrugRandomTicks.samples(samples);
    }
}
