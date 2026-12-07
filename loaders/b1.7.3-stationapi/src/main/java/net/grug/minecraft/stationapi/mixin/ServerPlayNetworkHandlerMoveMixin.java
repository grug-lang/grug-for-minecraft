package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.GrugDimensionMoveAccess;
import net.grug.minecraft.stationapi.GrugEntityFallAccess;
import net.grug.minecraft.stationapi.server.GrugDimensionMove;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.packet.play.PlayerMovePacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tolerates the world-spawn moves a joined client's test dimension travel leaves queued (#2273).
 *
 * <p>Beta 1.7.3's {@code onPlayerMove} disconnects a player whose move is over the ten-block limit
 * from the positions the server set, and a travel's respawn and destination can arrive while the
 * client's own spawn moves are still queued. An over-limit move while the test travel armed the
 * guard is answered the way the game's own "moved wrongly" branch does: the server sends the
 * position it answered, so the client adopts the destination instead of staying at the world spawn,
 * and the move is dropped. The travel's own landing packet does not end the tolerance, because the
 * queued burst can follow it, and neither does the echo of a tolerated answer: the client sends
 * that echo when it answers the resync, and the travel's spawn moves can still be in flight behind
 * it (#2273). {@link GrugDimensionMove#CALM_MILLIS} of in-limit position reports ends the arm once
 * the client settles, and {@link GrugDimensionMove#BUDGET_MILLIS} bounds one whose still client
 * sends only look-only packets; {@link GrugDimensionMove#LIMIT}, a respawn and the budget all end
 * the tolerance, so every other move keeps the game's own disconnect.
 *
 * <p>The queued move reaches the game's check only after the landing packet has set {@code
 * teleported}, because before that the game ignores every move. Whether the client writes one of
 * its queued moves before or after its echo of the teleport is a race between its tick thread and
 * its packet reader: the server saw a far move after the landing and kicked the test player in run
 * 47529222875, and the same burst arrived before the landing in the probe run of the same travel. A
 * teleport's arming therefore keeps the last queued position packet and plays it back once the
 * landing has been handled, so the arm answers that order on every run instead of one race in many.
 * The landing that carries a queued move does not advance the calm run and the replay does not
 * spend the budget, so the stored move is always answered under the tolerance it was stored under.
 * The packet is the client's own, unchanged, and only the test adapter's teleports arm the guard (a
 * dimension travel, a set-position, a snap and a restore, #2407), so no other move is reordered.
 *
 * <p>A joined client at the test speed has the same burst in flight at the runner's set-position,
 * snap and restore teleports, so those arm the guard too (#2407). Its bounds are real time, not
 * packet counts, because the client's tick rate follows the test speed (#2395): the test reset no
 * longer disarms the arm either, since that reset is when the previous test's burst lands.
 *
 * <p>That burst also carries a fall distance: while a capture freezes the server, the client at the
 * test speed falls a dozen blocks, and the moves it queues would add that distance to the player's
 * fall on the server, which a teleport does not clear. A position report inside the armed window is
 * a teleport echo or a stale burst move rather than a real fall, so the guard clears the field
 * before the game applies it (#2395); the client clears it when the teleport reaches it.
 */
@GrugGenerated(
        "a mixin merged into the game's server handler, which the game runs; "
                + "coverage/tests/set_dimension-Test.grug is its test")
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMoveMixin implements GrugDimensionMoveAccess {

    @Shadow private ServerPlayerEntity player;
    @Shadow private boolean teleported;
    @Shadow private double teleportTargetX;
    @Shadow private double teleportTargetY;
    @Shadow private double teleportTargetZ;

    @Unique private GrugDimensionMove grug$dimensionMove;
    @Unique private PlayerMovePacket grug$queuedMove;
    @Unique private boolean grug$landing;
    @Unique private boolean grug$replaying;
    @Unique private boolean grug$armedPositionMove;

    @Override
    public void grug$armServerTeleport() {
        grug$dimensionMoveState().arm(grug$nowMillis());
        this.grug$queuedMove = null;
        this.grug$landing = false;
        this.grug$replaying = false;
    }

    /** The guard's clock, which is monotonic and independent of the client's tick rate (#2395). */
    @Unique
    private static long grug$nowMillis() {
        return System.nanoTime() / 1_000_000L;
    }

    /**
     * Clears the player's fall distance when the guard answers a position report, so a burst of
     * stale moves cannot add its distance to the player's fall (#2395). A position report inside an
     * armed window is a teleport echo or a stale burst move, never a real fall.
     */
    @Unique
    private void grug$clearMovementFall(GrugDimensionMove state, boolean hasPosition) {
        this.grug$armedPositionMove = hasPosition && state.isArmed();
        if (this.grug$armedPositionMove) {
            ((GrugEntityFallAccess) this.player).grug$resetFallDistance();
        }
    }

    @Override
    public void grug$disarmDimensionMove() {
        grug$dimensionMoveState().disarm();
        this.grug$queuedMove = null;
        this.grug$landing = false;
        this.grug$replaying = false;
    }

    @Unique
    private GrugDimensionMove grug$dimensionMoveState() {
        GrugDimensionMove state = this.grug$dimensionMove;
        if (state == null) {
            state = new GrugDimensionMove();
            this.grug$dimensionMove = state;
        }
        return state;
    }

    @Inject(method = "onPlayerMove", at = @At("HEAD"), cancellable = true)
    private void grug$tolerateTravelMove(PlayerMovePacket packet, CallbackInfo ci) {
        this.grug$landing = false;
        this.grug$armedPositionMove = false;
        GrugDimensionMove state = grug$dimensionMoveState();
        if (!state.isArmed()) {
            return;
        }
        // A replayed packet was counted when it was stored, so counting it again would spend the
        // budget twice and could disarm before the tolerance answers the replay.
        if (!this.grug$replaying) {
            state.observePacket(grug$nowMillis());
            if (!state.isArmed()) {
                System.out.println("[GRUG CI] travel guard disarmed by its budget");
                return;
            }
        }
        boolean hasPosition =
                packet.changePosition && !(packet.y == -999.0 && packet.eyeHeight == -999.0);
        // A position report inside an armed window is a teleport echo or a stale burst move, not a
        // real fall: at the test speed the client falls a dozen blocks while a capture freezes the
        // server, and the burst that arrives after it would otherwise add that distance to the
        // player's fall and kill them on the landing (#2395). The client clears the same field when
        // a
        // teleport reaches it; here the server clears it before the game applies the move.
        grug$clearMovementFall(state, hasPosition);
        boolean lands = grug$landsOnTarget(packet);
        if (!this.teleported) {
            if (lands) {
                this.grug$landing = true;
            } else {
                // The game ignores a move that has not reached the teleport target yet, so the
                // burst can still be answered when it arrives after this one. Keep the last
                // position packet of that burst for the landing to play back (the class comment).
                if (hasPosition) {
                    this.grug$queuedMove = packet;
                }
                return;
            }
        }
        if (hasPosition) {
            double dx = packet.x - this.player.x;
            double dy = packet.y - this.player.y;
            double dz = packet.z - this.player.z;
            if (dx * dx + dy * dy + dz * dz > 100.0) {
                // Temporary (#2395): what the guard saw when an over-limit move arrived, answered
                // or not, so a kick names the arm state it reached. This must not land.
                System.out.println(
                        "[GRUG CI] far move: client at "
                                + packet.x + ", " + packet.y + ", " + packet.z
                                + ", server at " + this.player.x + ", " + this.player.y + ", "
                                + this.player.z
                                + ", target at " + this.teleportTargetX + ", "
                                + this.teleportTargetY + ", " + this.teleportTargetZ
                                + ", teleported " + this.teleported
                                + ", landing " + this.grug$landing
                                + ", replaying " + this.grug$replaying
                                + ", armed " + state.isArmed()
                                + ", tolerated " + state.tolerated());
                if (state.tolerateOverLimit(grug$nowMillis())) {
                    System.out.println(
                            "[GRUG CI] tolerated move "
                                    + state.tolerated()
                                    + " of a dimension travel ("
                                    + (this.grug$replaying ? "replayed" : "direct")
                                    + "): client at "
                                    + packet.x
                                    + ", "
                                    + packet.y
                                    + ", "
                                    + packet.z
                                    + ", server at "
                                    + this.player.x
                                    + ", "
                                    + this.player.y
                                    + ", "
                                    + this.player.z
                                    + "; resending the server's position");
                    // The game's own resync, as its "moved wrongly" branch does: the client adopts
                    // the position the server answered instead of staying at the world spawn.
                    ((ServerPlayNetworkHandler) (Object) this)
                            .teleport(
                                    this.player.x,
                                    this.player.y,
                                    this.player.z,
                                    this.player.yaw,
                                    this.player.pitch);
                    ci.cancel();
                }
                return;
            }
        }
        // A landing that has a queued move must not advance the calm run: reaching CALM here would
        // disarm before the TAIL replay, and the stored far move would then reach the game's speed
        // check, which is the kick this guard exists to prevent. The replay runs under the
        // tolerance that stored the move, so this landing leaves the run to it.
        if (this.grug$landing && this.grug$queuedMove != null) {
            return;
        }
        state.moveInLimit(hasPosition, grug$nowMillis());
        if (!state.isArmed()) {
            System.out.println("[GRUG CI] travel guard disarmed by its calm window");
        }
    }

    /**
     * Plays the queued move back after the landing packet, as the client's race can order them, so
     * an armed test travel answers a move the game would otherwise kick for on every run.
     *
     * <p>A landing echo with nothing queued behind it does not end the arm: the echo can be the
     * client answering the resync a tolerated move sent, and the travel's spawn moves can still be
     * in flight behind it, which is how the burst reached the game's check in run 47699617342
     * (#2273). The calm run and the packet budget are what end the tolerance.
     */
    @Inject(method = "onPlayerMove", at = @At("TAIL"))
    private void grug$replayQueuedMove(PlayerMovePacket packet, CallbackInfo ci) {
        if (!this.grug$landing) {
            return;
        }
        this.grug$landing = false;
        PlayerMovePacket queued = this.grug$queuedMove;
        this.grug$queuedMove = null;
        if (grug$dimensionMoveState().landing(queued != null)
                == GrugDimensionMove.LandingAction.CONTINUE) {
            return;
        }
        this.grug$replaying = true;
        try {
            ((ServerPlayNetworkHandler) (Object) this).onPlayerMove(queued);
        } finally {
            this.grug$replaying = false;
        }
    }

    /**
     * Clears what the move's own landing added after the game applied it, so the next packet, which
     * may arrive after the arm ended, does not inherit it (#2395).
     */
    @Inject(method = "onPlayerMove", at = @At("TAIL"))
    private void grug$clearFallAfterMove(PlayerMovePacket packet, CallbackInfo ci) {
        if (this.grug$armedPositionMove) {
            ((GrugEntityFallAccess) this.player).grug$resetFallDistance();
        }
    }

    /**
     * Whether this packet is the one the game's own {@code teleported} flag waits for: the client
     * reporting exactly the teleport target.
     */
    @Unique
    private boolean grug$landsOnTarget(PlayerMovePacket packet) {
        double dy = packet.y - this.teleportTargetY;
        return packet.x == this.teleportTargetX
                && dy * dy < 0.01
                && packet.z == this.teleportTargetZ;
    }
}
