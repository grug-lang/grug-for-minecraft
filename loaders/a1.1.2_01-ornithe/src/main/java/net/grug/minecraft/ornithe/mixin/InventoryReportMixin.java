package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.core.GrugControlClient;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PlayerHeldItemPacket;
import net.minecraft.network.packet.PlayerInventoryPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops Alpha 1.1.2_01's client sending its copy of the player's inventory to the server while a
 * run is active (#1981).
 *
 * <p>The server that drives a run owns the player's inventory, and the harness pushes every set
 * into the joined client so a client-side call sees it. The client then has two ways to send that
 * mirror back. Its interaction manager reports the item in the selected slot whenever it changes
 * ({@code sendSelectedHotbarSlot}), and its local player's {@code sendMovement} sends the whole
 * inventory, main, crafting and armor, every twenty ticks when that copy differs from the one last
 * sent. The server writes a held-item report into the selected slot and replaces the main inventory
 * from a full report, so either one puts the item of an earlier set back into the hand. The mirror
 * is only ever behind by a set, because the push that changed it is what makes it differ, so a
 * report that lands after a later set undoes that set: the item a test just set is replaced by the
 * one before it, and a run's round trip to the client gives the report the ticks it needs to
 * arrive. A test that sets and reads within one tick never sees it, which is why the loss looked
 * like a flake of the joined client (#1981).
 *
 * <p>Both packets are dropped here, at the one point the client sends either, rather than at their
 * two senders: the report is a statement about the client's mirror, and no caller has anything to
 * add to it. Nothing of the control wire travels as either packet, so a run's own messages still
 * reach the server.
 */
@Mixin(ClientNetworkHandler.class)
public abstract class InventoryReportMixin {

    @Inject(method = "sendPacket", at = @At("HEAD"), cancellable = true)
    private void grug$keepTheRunsInventory(Packet packet, CallbackInfo ci) {
        if (!GrugControlClient.runActiveHere()) {
            return;
        }
        if (packet instanceof PlayerHeldItemPacket || packet instanceof PlayerInventoryPacket) {
            ci.cancel();
        }
    }
}
