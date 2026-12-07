package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.stationapi.GrugClientHooks;
import net.minecraft.network.Connection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds the joined client's connection open while a control run owns it (#2395).
 *
 * <p>Beta's only connection timeout is a count of {@link Connection#tick} calls with no packet in
 * the read queue, 1200 of them, which is 60 s at the real-time clock. A run at the test speed ticks
 * ten times as often, so the same counter would drop the client after 6 s. The server is silent for
 * exactly as long as a control call it is waiting on, and that call's own timeout is 20 s, so at
 * the test speed the client would disconnect in the middle of a call the server still expects an
 * answer to. The count is a real-time rule and must not scale with the game's clock, so it is held
 * at zero while the server drives a run on this client. A client no run owns keeps the game's own
 * timeout, and a leg that really lost its server ends on its own deadline rather than on this
 * count.
 */
@Mixin(Connection.class)
public class ConnectionTimeoutMixin {
    @Shadow private int timeout;

    @Inject(method = "tick", at = @At("HEAD"))
    private void grug$holdTimeoutDuringControlRun(CallbackInfo ci) {
        if (GrugClientHooks.isControlRunActive()) {
            this.timeout = 0;
        }
    }
}
