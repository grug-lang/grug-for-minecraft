package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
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
 * Answers, rather than kicks for, a move far from the teleport target while a test's dimension
 * travel is armed (#2242).
 *
 * <p>Beta 1.7.3's {@code ServerPlayNetworkHandler.handlePlayerMove} disconnects a client whose move
 * is more than ten blocks from the target the travel's teleport set. The joined client replaces its
 * player at the destination's world spawn after it answers the respawn, and the moves it reports
 * while it does are far from the server's position, so a dispatch slow enough to keep them in
 * flight past the teleport's answer reads the burst as a hack and kicks the test player (#2273).
 * The arm is set only by {@link
 * net.grug.minecraft.ornithe.ServerOrnitheAdapter#setDimensionForTest}, right before the game's own
 * travel, so an ordinary client's check is unchanged.
 *
 * <p>A far move is answered with the destination again, the same resync the vanilla path sends,
 * rather than swallowed: each queued spawn move then converges on the destination instead of
 * leaving the client at its spawn. The arming lasts at most {@value #TRAVEL_MOVES} answered moves,
 * after which the game's own kick happens, and {@value #TRAVEL_CALM} in-limit moves in a row after
 * an answer disarm it. The destination answer alone does not, because the client can report the
 * spawn again after it. Only a run of in-limit moves proves the burst is over. This is the state
 * machine 1.2.5's server patch uses (#2241), which this generation reaches through a mixin.
 */
@GrugGenerated("a mixin into the game's server handler: its methods run in the target, not itself")
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerTravelMoveMixin implements GrugServerTravelArmed {
    /** Far moves one travel may answer before the game's own kick applies again. */
    private static final int TRAVEL_MOVES = 20;

    /** In-limit moves in a row that prove the burst is over. */
    private static final int TRAVEL_CALM = 20;

    @Shadow private ServerPlayerEntity player;
    @Shadow private boolean teleported;
    @Shadow private double teleportTargetX;
    @Shadow private double teleportTargetY;
    @Shadow private double teleportTargetZ;

    /** 0 while idle, 1 armed, 2 answering the burst. */
    @Unique private int grug$dimensionMove;

    /** How many far moves the armed travel may still answer. */
    @Unique private int grug$dimensionBudget;

    /** In-limit moves in a row since the last answered move. */
    @Unique private int grug$dimensionCalm;

    @Shadow
    public abstract void teleport(double x, double y, double z, float yaw, float pitch);

    @Override
    public void grug$armDimensionTravel() {
        grug$dimensionMove = 1;
        grug$dimensionBudget = TRAVEL_MOVES;
        grug$dimensionCalm = 0;
    }

    @Inject(method = "handlePlayerMove", at = @At("HEAD"), cancellable = true)
    private void grug$tolerateTravelMove(PlayerMovePacket packet, CallbackInfo ci) {
        if (grug$dimensionMove == 0) {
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
            if (grug$dimensionMove == 2 && teleported) {
                grug$dimensionCalm++;
                if (grug$dimensionCalm >= TRAVEL_CALM) {
                    grug$dimensionMove = 0;
                    grug$dimensionBudget = 0;
                    grug$dimensionCalm = 0;
                }
            }
            return;
        }
        if (grug$dimensionBudget <= 0) {
            // Past the budget the game's own distance check and kick apply.
            return;
        }
        if (grug$dimensionMove == 1) {
            ServerPlayNetworkHandler.LOGGER.info(
                    "answered a move over the limit for a test dimension travel (#2242)");
        }
        grug$dimensionBudget--;
        grug$dimensionMove = 2;
        grug$dimensionCalm = 0;
        teleport(teleportTargetX, teleportTargetY, teleportTargetZ, player.yaw, player.pitch);
        ci.cancel();
    }
}
