package net.grug.minecraft.forge.mixin;

import net.grug.minecraft.core.GrugRandomTicks;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.server.level.ServerLevel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Runs no random block samples while a test drives a {@code GRUG_CI} game, so natural terrain
 * outside the test room stops changing a capture (#2252).
 *
 * <p>1.20.6's chunk tick takes the random tick speed as its second argument, which is the game
 * rule's value: three samples per random-ticking chunk section by default. Passing zero through
 * that argument is exactly what setting the game rule to zero does, and leaves the game's own
 * {@code if (speed > 0)} and loop in charge, so the loader adds no branch of its own. The value
 * also gates the tick's precipitation loop, so a frozen run skips that loop as well, which is the
 * same determinism the samples get. The decision lives in {@link GrugRandomTicks#samples(int)},
 * where a unit test covers both answers.
 */
@GrugGenerated(
        "a mixin into the game's chunk tick: the game runs it, and GrugRandomTicksTest covers the"
                + " freeze decision")
@Mixin(ServerLevel.class)
public abstract class ServerLevelRandomTicksMixin {
    @ModifyVariable(method = "tickChunk", at = @At("HEAD"), argsOnly = true)
    private int grug$randomTickSamples(int samples) {
        return GrugRandomTicks.samples(samples);
    }
}
