package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugTravelMoveGuard;
import net.grug.minecraft.ornithe.GrugServerTravelArmed;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.server.network.handler.ServerPlayNetworkHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Answers, rather than kicks for, a move far from the teleport target while a server teleport of
 * the joined test player is armed (#2242, #2407).
 *
 * <p>Beta 1.7.3's {@code ServerPlayNetworkHandler.handlePlayerMove} disconnects a client whose move
 * is more than ten blocks from the target the travel's teleport set. The joined client replaces its
 * player at the destination's world spawn after it answers the respawn, and the moves it reports
 * while it does are far from the server's position, so a dispatch slow enough to keep them in
 * flight past the teleport's answer reads the burst as a hack and kicks the test player (#2273). A
 * joined client at the test speed has the same moves in flight when the runner snaps it before a
 * test or restores it after one, which is why every server teleport of the joined player arms the
 * tolerance (#2407). The arm is set only by the test adapter, so an ordinary client's check is
 * unchanged.
 *
 * <p>A far move is answered with the destination again, the same resync the vanilla path sends,
 * rather than swallowed: each queued spawn move then converges on the destination instead of
 * leaving the client at its spawn. {@link GrugTravelMoveGuard} holds the budget and the calm run,
 * so the state machine is the one core's unit test covers. This is the machine 1.2.5's server patch
 * uses (#2241), which this generation reaches through a mixin.
 */
@GrugGenerated("a mixin into the game's server handler: its methods run in the target, not itself")
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerTravelMoveMixin implements GrugServerTravelArmed {
    @Shadow private ServerPlayerEntity player;
    @Shadow private boolean teleported;
    @Shadow private double teleportTargetX;
    @Shadow private double teleportTargetY;
    @Shadow private double teleportTargetZ;

    @Unique private final GrugTravelMoveGuard grug$travel = new GrugTravelMoveGuard();

    // Throwaway diagnostics for #2407 on this measurement branch: the arm, the answer and the moves
    // that follow it, so one failing leg says why the guard answered nothing.
    @Unique private boolean grug$diagWasTeleported = true;
    @Unique private int grug$diagFar;
    @Unique private int grug$diagArms;

    @Shadow
    public abstract void teleport(double x, double y, double z, float yaw, float pitch);

    @Unique private static String grug$diagPoint(double x, double y, double z) {
        return String.format(java.util.Locale.ROOT, "%.3f,%.3f,%.3f", x, y, z);
    }

    @Override
    public void grug$armServerTeleport() {
        grug$travel.arm();
        if (grug$diagArms++ < 400) {
            ServerPlayNetworkHandler.LOGGER.info("[grug diag] arm at player "
                    + grug$diagPoint(player.x, player.y, player.z)
                    + " dimension " + player.dimension
                    + " teleported " + teleported
                    + " target " + grug$diagPoint(teleportTargetX, teleportTargetY, teleportTargetZ));
        }
    }

    @Override
    public void grug$beginDimensionTravelWait() {
        grug$travel.beginWait();
    }

    @Override
    public void grug$endDimensionTravelWait() {
        grug$travel.endWait();
    }

    @Override
    public void grug$disarmDimensionTravel(boolean travelled) {
        grug$travel.disarmUnless(travelled);
    }

    @Inject(method = "handlePlayerMove", at = @At("HEAD"), cancellable = true)
    private void grug$tolerateTravelMove(PlayerMovePacket packet, CallbackInfo ci) {
        // Throwaway diagnostics for #2407: the ack that ends the game's own ignore window, and every
        // far move, armed or not, so a kick's log says what the guard knew.
        if (teleported && !grug$diagWasTeleported) {
            ServerPlayNetworkHandler.LOGGER.info("[grug diag] ack at packet "
                    + grug$diagPoint(packet.x, packet.minY, packet.z)
                    + " player " + grug$diagPoint(player.x, player.y, player.z));
        }
        grug$diagWasTeleported = teleported;
        if (!grug$travel.armed()) {
            if (packet.hasPos && teleported && player.vehicle == null && grug$diagFar++ < 40) {
                double dx = packet.x - player.x;
                double dy = packet.minY - player.y;
                double dz = packet.z - player.z;
                if (dx * dx + dy * dy + dz * dz > 100.0) {
                    ServerPlayNetworkHandler.LOGGER.info("[grug diag] far while idle at packet "
                            + grug$diagPoint(packet.x, packet.minY, packet.z)
                            + " player " + grug$diagPoint(player.x, player.y, player.z)
                            + " target "
                            + grug$diagPoint(teleportTargetX, teleportTargetY, teleportTargetZ));
                }
            }
            return;
        }
        // The game reads a position of -999 as one it should ignore, and its distance check then
        // uses the player's own position, which is never far.
        boolean positioned = packet.hasPos && !(packet.minY == -999.0 && packet.y == -999.0);
        boolean far = false;
        if (positioned && teleported && player.vehicle == null) {
            double dx = packet.x - player.x;
            double dy = packet.minY - player.y;
            double dz = packet.z - player.z;
            far = dx * dx + dy * dy + dz * dz > 100.0;
        }
        if (!far) {
            // The game's own in-limit path runs under the same guard: a vehicle move returns
            // before its distance check, so only a move that reaches it counts.
            if (teleported && player.vehicle == null) {
                if (grug$travel.calmMove()) {
                    ServerPlayNetworkHandler.LOGGER.info("[grug diag] calm disarm at packet "
                            + grug$diagPoint(packet.x, packet.minY, packet.z)
                            + " player " + grug$diagPoint(player.x, player.y, player.z)
                            + " target "
                            + grug$diagPoint(teleportTargetX, teleportTargetY, teleportTargetZ));
                }
            }
            return;
        }
        GrugTravelMoveGuard.Answer answer = grug$travel.farMove();
        if (grug$diagFar++ < 40) {
            ServerPlayNetworkHandler.LOGGER.info("[grug diag] far armed answer " + answer
                    + " at packet " + grug$diagPoint(packet.x, packet.minY, packet.z)
                    + " player " + grug$diagPoint(player.x, player.y, player.z)
                    + " target " + grug$diagPoint(teleportTargetX, teleportTargetY, teleportTargetZ));
        }
        if (answer == GrugTravelMoveGuard.Answer.NONE) {
            // Past the budget the game's own distance check and kick apply.
            return;
        }
        if (answer == GrugTravelMoveGuard.Answer.FIRST_DESTINATION) {
            ServerPlayNetworkHandler.LOGGER.info(
                    "answered a move over the limit after a test's server teleport (#2242, #2407)");
        }
        teleport(teleportTargetX, teleportTargetY, teleportTargetZ, player.yaw, player.pitch);
        ci.cancel();
    }
}
