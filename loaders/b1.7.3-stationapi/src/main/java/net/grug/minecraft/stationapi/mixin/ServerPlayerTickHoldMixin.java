package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.server.GrugServerRun;
import net.minecraft.entity.player.ServerPlayerEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds the run's test player at their height before the game's own player tick, so the container
 * reach check that tick ends with reads the held height (#2395).
 *
 * <p>The identity check is the mixin's, so that a server with several players only asks the run
 * about the one it owns; {@link GrugServerRun#holdBeforeGameTick} then ignores every player until a
 * run has started. An ordinary player on an ordinary server, and a second player during a run,
 * keeps the game's own reach check and can take damage and fall.
 */
@GrugGenerated("a mixin into the game's server player tick: the game runs it")
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerTickHoldMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void grug$holdBeforeTick(CallbackInfo ci) {
        ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
        if (player == GrugCore.getAdapter().testPlayer()) {
            GrugServerRun.holdBeforeGameTick(player);
        }
    }
}
