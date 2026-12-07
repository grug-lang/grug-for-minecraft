package net.grug.minecraft.stationapi.mixin;

import net.minecraft.entity.player.ServerPlayerEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Temporary (#2395): who closes the server's screen handler. Must not land. */
@Mixin(ServerPlayerEntity.class)
public abstract class ScreenCloseDiagMixin {
    @Inject(method = "closeHandledScreen", at = @At("HEAD"))
    private void grug$diagClose(CallbackInfo ci) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        StackTraceElement[] trace = new Throwable().getStackTrace();
        StringBuilder frames = new StringBuilder();
        for (int i = 1; i < Math.min(trace.length, 8); i++) {
            frames.append(" <- ").append(trace[i]);
        }
        System.out.println(
                "[GRUG CI] diag server closeHandledScreen: handler "
                        + (self.currentScreenHandler == null ? -1 : self.currentScreenHandler.syncId)
                        + " player "
                        + self.x
                        + ","
                        + self.y
                        + ","
                        + self.z
                        + frames);
    }
}
