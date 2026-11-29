package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.core.GrugControlClient;
import net.minecraft.client.MultiplayerInteractionManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps this client from reporting a hand the run's server owns (#1981).
 *
 * <p>This version's client compares the item in its own copy of the selected slot with the item it
 * last reported, and sends a {@code PlayerHeldItemPacket} with the item whenever they differ, from
 * both its tick and its own block use. The server answers that packet by moving the player's
 * selected slot to the last inventory slot and writing the reported item there, so the item the
 * client reports becomes the server's hand.
 *
 * <p>That is harmless while the two copies agree, and they cannot while a test drives the hand: the
 * harness pushes the server's inventory to the joined client after every set it makes, so the
 * client's copy changes because of the server's own set and not because a player chose anything.
 * The client then reports the item of the set before, one round trip behind, and a report read
 * after the server's next set replaces that hand with the older item. The tank's bucket click is
 * one such set: a port's {@code replace_held_item} writes the water bucket in the click's tick and
 * the report of the empty bucket overwrites it, so the hand never becomes the water bucket and the
 * tank's test waits out its ticks (#1981).
 *
 * <p>While a run is active this client therefore reports nothing, because the server's copy is the
 * one the run owns and the push it makes has already told this client what to draw. Outside a run,
 * where the player is the one choosing the item, nothing changes.
 */
@Mixin(MultiplayerInteractionManager.class)
public abstract class SelectedSlotReportMixin {

    @Inject(method = "sendSelectedHotbarSlot", at = @At("HEAD"), cancellable = true)
    private void grug$keepTheRunsHand(CallbackInfo ci) {
        if (GrugControlClient.runActiveHere()) {
            ci.cancel();
        }
    }
}
