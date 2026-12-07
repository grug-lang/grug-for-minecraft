package net.grug.minecraft.stationapi.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.ClientNetworkHandler;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.network.packet.s2c.play.CloseScreenS2CPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Temporary (#2395): which handler a client close packet names. Must not land. */
@Mixin(ClientNetworkHandler.class)
public abstract class ClientCloseDiagMixin {
    @Shadow private Minecraft minecraft;

    @Inject(method = "onCloseScreen", at = @At("HEAD"))
    private void grug$diagClose(CloseScreenS2CPacket packet, CallbackInfo ci) {
        ClientPlayerEntity player = this.minecraft.player;
        System.out.println(
                "[GRUG CI] diag client close packet: packet "
                        + packet.syncId
                        + " current "
                        + (player.currentScreenHandler == null
                                ? -1
                                : player.currentScreenHandler.syncId)
                        + " screen "
                        + (this.minecraft.currentScreen == null
                                ? "null"
                                : this.minecraft.currentScreen.getClass().getSimpleName()));
    }
}
