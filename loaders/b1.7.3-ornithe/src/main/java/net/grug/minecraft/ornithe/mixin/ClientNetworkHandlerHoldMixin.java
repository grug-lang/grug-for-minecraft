package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.control.GrugControlBetaClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.network.packet.PlayerMovePacket;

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
public abstract class ClientNetworkHandlerHoldMixin {

    @Shadow private Minecraft minecraft;

    @Inject(method = "handlePlayerMove", at = @At("TAIL"))
    private void grug$holdAtCorrection(PlayerMovePacket packet, CallbackInfo ci) {
        GrugControlBetaClient.holdAtCorrection(minecraft.player);
    }
}
