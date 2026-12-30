package net.grug.minecraft.forge.mixin;

import net.grug.minecraft.forge.GrugControlClientForge;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells a joined client where the server has just put its player, so a test run can hold it. */
@GrugGenerated(
        "a mixin into the client's position packet handler: the game runs it, and"
                + " GrugTestPlayerPinTest covers the hold it takes")
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void grug$holdAtCorrection(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        GrugControlClientForge.holdAtCorrection(Minecraft.getInstance().player);
    }
}
