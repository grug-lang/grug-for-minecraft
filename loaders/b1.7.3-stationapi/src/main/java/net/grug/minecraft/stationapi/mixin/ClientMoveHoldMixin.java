package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.control.GrugControlStationClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.ClientNetworkHandler;
import net.minecraft.network.packet.play.PlayerMovePacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells a joined client where the server has just put its player, so a test run can hold it. */
@GrugGenerated(
        "a mixin into the client's position packet handler: the game runs it, and"
                + " GrugTestPlayerPinTest covers the hold it takes")
@Mixin(ClientNetworkHandler.class)
public abstract class ClientMoveHoldMixin {

    @Shadow private Minecraft minecraft;

    @Inject(method = "onPlayerMove", at = @At("TAIL"))
    private void grug$holdAtCorrection(PlayerMovePacket packet, CallbackInfo ci) {
        GrugControlStationClient.holdAtCorrection(minecraft.player);
    }
}
