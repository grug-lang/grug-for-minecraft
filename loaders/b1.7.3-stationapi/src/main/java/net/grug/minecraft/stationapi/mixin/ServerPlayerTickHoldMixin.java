package net.grug.minecraft.stationapi.mixin;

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
 */
@GrugGenerated("a mixin into the game's server player tick: the game runs it")
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerTickHoldMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void grug$holdBeforeTick(CallbackInfo ci) {
        GrugServerRun.holdBeforeGameTick((ServerPlayerEntity) (Object) this);
    }
}
