package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.GrugClientHooks;
import net.grug.minecraft.stationapi.GrugEntityFallAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.ClientNetworkHandler;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.network.packet.play.PlayerMovePacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Clears the fall distance a server teleport would otherwise carry into the client's own fall
 * damage.
 *
 * <p>Beta's {@code setPositionAndAngles} moves the client's player but leaves {@code fallDistance}
 * alone, so the distance the client fell before the teleport is added to the next landing. At the
 * test speed the client simulates up to ten ticks for every server tick, and while a capture
 * freezes the server it falls a dozen blocks, so the field built up capture after capture until a
 * landing killed the client and the death screen replaced the room a capture reads (#2395). A
 * server move packet is a teleport, never a fall, so the distance is cleared when the packet has a
 * position. This is the vanilla behaviour of a teleport, which the harness relies on rather than a
 * test's reading.
 *
 * <p>It is the joined client's own copy of a run's player and no one else's: a client that never
 * started a run on its server, and the game's own client player outside one, keeps the game's fall
 * damage, because nothing there moved the player under the client.
 */
@GrugGenerated(
        "a mixin merged into the game's client handler, which the game runs; the run that a death"
                + " in a capture failed is the coverage mod's forwarded_capture test")
@Mixin(ClientNetworkHandler.class)
public abstract class ClientMoveFallMixin {
    @Shadow private Minecraft minecraft;

    @Inject(method = "onPlayerMove", at = @At("TAIL"))
    private void grug$clearTeleportFall(PlayerMovePacket packet, CallbackInfo ci) {
        ClientPlayerEntity player = this.minecraft.player;
        if (packet.changePosition && player != null && GrugClientHooks.isControlRunActive()) {
            ((GrugEntityFallAccess) player).grug$resetFallDistance();
        }
    }
}
