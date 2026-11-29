package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.core.GrugLightBatch;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps a room build's writes from queueing light while the build's batch is open.
 *
 * <p>This version queues one light update per changed cell, and clears and rebuilds a large area
 * for every test room, so a room built over untouched terrain queued tens of thousands of updates
 * whose drain did not finish inside the test's tick (#1956). The writes still update the chunk's
 * blocks and height map; only the queued recompute is deferred, and the batch settles the box its
 * writes changed with the same sweep the room uses once it ends. See {@link GrugLightBatch}.
 *
 * <p>The mutable method is the one every queueing path funnels through, the six-coordinate {@code
 * queueLightUpdate} delegates to it, and the flag is down before the settle runs, so the settle
 * itself queues normally.
 */
@GrugGenerated(
        "a mixin into the game's light queue: the game runs it, and a room over untouched terrain"
                + " does not finish building without it")
@Mixin(World.class)
public abstract class WorldBatchLightMixin {
    @Inject(
            method = "queueLightUpdate(Lnet/minecraft/world/LightType;IIIIIIZ)V",
            at = @At("HEAD"),
            cancellable = true)
    private void grug$deferLightInBatch(CallbackInfo ci) {
        if (GrugLightBatch.isOpen()) {
            ci.cancel();
        }
    }
}
