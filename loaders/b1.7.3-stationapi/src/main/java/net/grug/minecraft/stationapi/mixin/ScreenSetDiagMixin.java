package net.grug.minecraft.stationapi.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.player.ClientPlayerEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Temporary (#2395): who replaces the joined client's screen, and with what. Must not land. */
@Mixin(Minecraft.class)
public abstract class ScreenSetDiagMixin {
    @Shadow public ClientPlayerEntity player;

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void grug$diagSetScreen(Screen screen, CallbackInfo ci) {
        StringBuilder stack = new StringBuilder();
        StackTraceElement[] trace = new Throwable().getStackTrace();
        for (int i = 0; i < Math.min(trace.length, 9); i++) {
            stack.append(" <- ")
                    .append(trace[i].getClassName())
                    .append('.')
                    .append(trace[i].getMethodName())
                    .append(':')
                    .append(trace[i].getLineNumber());
        }
        System.out.println(
                "[GRUG CI] diag setScreen("
                        + (screen == null ? "null" : screen.getClass().getName())
                        + ") on "
                        + Thread.currentThread().getName()
                        + " player "
                        + (this.player == null
                                ? "null"
                                : ("health " + this.player.health + " dead " + this.player.dead))
                        + stack);
    }
}
