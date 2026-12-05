package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.GrugDimensionMoveAccess;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.PlayerManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Clears the dimension-travel tolerance when a player respawns, since this version's respawn reuses
 * the old connection's handler (#2273).
 *
 * <p>Without it, a guard armed by a test travel could outlive the player it was armed for and
 * tolerate that player's first move after the respawn. The respawn's own teleport is the game's
 * path, so it is not armed here, and the respawned player keeps the game's ordinary check.
 */
@GrugGenerated(
        "a mixin merged into the game's player manager, which the game runs; "
                + "no committed test drives a respawn")
@Mixin(PlayerManager.class)
public abstract class PlayerManagerRespawnMixin {

    @Inject(method = "respawnPlayer", at = @At("RETURN"))
    private void grug$disarmDimensionMoveOnRespawn(
            ServerPlayerEntity player,
            int dimensionId,
            CallbackInfoReturnable<ServerPlayerEntity> cir) {
        ServerPlayerEntity respawned = cir.getReturnValue();
        if (respawned != null && respawned.networkHandler != null) {
            ((GrugDimensionMoveAccess) respawned.networkHandler).grug$disarmDimensionMove();
        }
    }
}
