package net.grug.minecraft.ornithe.control;

import net.grug.minecraft.core.GrugControlClient;
import net.grug.minecraft.core.GrugControlFaults;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugQuietCount;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerMove;
import net.grug.minecraft.core.GrugTestPlayerPin;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.ornithe.GrugClientHooks;
import net.grug.minecraft.ornithe.OrnitheAdapter;
import net.grug.minecraft.ornithe.client.GrugClientPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.network.Connection;

import java.awt.image.BufferedImage;
import java.util.function.Consumer;

/**
 * The Beta client half of the test-control channel (#1040, option A): obeys only during a run its
 * own player started. All decisions live in core's {@link GrugControlClient}.
 *
 * <p>It is a class of its own because the client types it names must not be reachable from {@link
 * GrugControlBeta}: a dedicated server builds that class when its adapter is constructed, and
 * resolving the client {@code Minecraft} from it failed the server's boot (#1246). Only a client
 * loads this class, from {@link GrugControlBeta#onHandle}'s client branch and from the client's own
 * tick.
 */
@GrugGenerated(
        "a joined client: no test the coverage gate counts can reach it, since only the multiplayer"
                + " job launches one")
public final class GrugControlBetaClient {
    /**
     * Client ticks to wait for the frames that show what the server sent, at the least: one full
     * game-loop iteration plus margin, because a frame is drawn once per iteration after up to ten
     * ticks, and the capture reads the back buffer drawn before its own tick. Shorter than an
     * iteration and the capture could read the frame drawn before the pin at the head of the tick;
     * 20 is two iterations at the most, and what the a1 client uses (#1199).
     */
    static final int MIN_TICKS = 20;

    /**
     * Client ticks after which the frame the client has is captured even if not settled: 15 s at 20
     * ticks a second, well inside the server's 20 s wait, so the answer is back in time.
     */
    static final int MAX_TICKS = 300;

    private static GrugControlClient client;

    /**
     * Whether this client has started its one run on the connection it is on. It stays set after
     * that run ends while the client is still in the same world, so the connection starts no second
     * run, and it is cleared when the client leaves so a fresh connection starts its own.
     */
    private static boolean started = false;

    private static Vec3 eye;

    private static int x1;
    private static int y1;
    private static int x2;
    private static int y2;
    private static Consumer<BufferedImage> done;
    private static Consumer<String> failed;
    private static int waited;
    private static boolean pending = false;

    private GrugControlBetaClient() {}

    private static synchronized GrugControlClient client() {
        if (client == null) {
            client =
                    new GrugControlClient(
                            message -> {
                                Connection connection = clientConnection();
                                if (connection == null) {
                                    throw new IllegalStateException(
                                            "the control channel has an answer to send but the"
                                                    + " client has no connection to the server");
                                }
                                connection.send(new GrugControlPacket(message));
                                // The writer sleeps 100 ms before it looks at its queue again,
                                // so the answer would otherwise leave at that thread's next wake,
                                // which is most of the wait the server sees (#2391).
                                connection.interrupt();
                            },
                            GrugControlBetaClient::capture,
                            GrugControlClient.adapterCaller(GrugCore::getAdapter),
                            GrugControlFaults.intFromEnv("GRUG_CI_CONTROL_DROP_WIDTH", -1),
                            GrugControlFaults.intFromEnv("GRUG_CI_CONTROL_LATE_WIDTH", -1));
        }
        return client;
    }

    /** A message from the server, on the game thread. */
    static void onMessage(byte[] bytes) {
        client().onMessage(bytes);
    }

    private static void capture(
            Vec3 at,
            int left,
            int top,
            int right,
            int bottom,
            Consumer<BufferedImage> onDone,
            Consumer<String> onFailed) {
        eye = at;
        x1 = left;
        y1 = top;
        x2 = right;
        y2 = bottom;
        done = onDone;
        failed = onFailed;
        waited = 0;
        pending = true;
    }

    /**
     * Holds the client's own player at the eye the capture named. The server cannot: it is frozen
     * inside the call that asked for the frame, so nothing there ticks to hold its player, and a
     * client that drifted from the eye drew the room from where it had drifted to (#1178). The eye
     * is what the request names, and this version's {@code setPositionAndAngles} takes the feet and
     * adds the eye height itself, so the feet go one eye height below it.
     *
     * <p>It runs at the head of the client tick, before the world's own physics, and the frame a
     * capture reads is the one the client drew after that tick. That frame is still drawn from the
     * eye: {@code GameRenderer.transformCamera} interpolates between {@code lastY} and {@code y},
     * {@code setPositionAndAngles} writes both, and the pin zeroes the velocity. This version's
     * {@code MobEntity.moveRelative} moves the player by the velocity the previous tick ended with
     * and only then applies gravity, so the physics cannot carry a pinned player off the eye in the
     * tick the pin ran in, and that pair is the eye at every partial tick. ({@code prevX/Y/Z},
     * which {@code World.tickEntity} and the position packets write, is not the camera's pair.) See
     * #1193.
     */
    private static void pinAtCaptureEye(PlayerEntity player) {
        pinAt(player, eye);
    }

    /** Writes the pin, with the eye the capture named, and zeroes the velocity. */
    private static void pinAt(PlayerEntity player, Vec3 at) {
        player.setPositionAndAngles(at.x(), GrugTestOrigin.feetOfEye(at.y()), at.z(), 0.0F, 0.0F);
        player.velocityX = 0.0;
        player.velocityY = 0.0;
        player.velocityZ = 0.0;
    }

    /**
     * Re-applies the pending capture's pin at the frame boundary, so the frame drawn after the tick
     * is drawn from the eye even when work later in that tick, a mob push for example, moved the
     * player after {@link #pinAtCaptureEye} ran (#1850). The decision is core's, so its unit test
     * covers every combination.
     */
    public static void holdForFrame(Minecraft mc) {
        PlayerEntity player = GrugClientPlayer.of(mc);
        GrugTestCamera.pinForFrame(pending, eye, player != null, at -> pinAt(player, at));
    }

    /**
     * While a run is active, holds this joined client's player in the column the server's last
     * position packet put it in: the snap, a test's move or a correction. The server cannot do it
     * alone, because it is frozen inside every forwarded call while this client keeps ticking, so a
     * mob could push the player between one camera read and the next (#3298).
     */
    public static void holdAtCorrection(PlayerEntity player) {
        if (GrugControlClient.runActiveHere()) {
            GrugTestPlayerPin.holdColumn(player.x, player.z);
        }
    }

    /**
     * Runs at the end of the client tick, after the world's physics. The pin zeroes the player's
     * velocity at the head of the tick and the physics then applies gravity, so a held player is
     * airborne and its camera tilt becomes {@code atan(-velocityY * 0.2) * 15}, 0.235 degrees,
     * which draws the world 2 px lower than the golden's grounded player (#1213, measured field by
     * field on the joined and client-only legs). A joined capture and a client-only test's pin both
     * hold a player, and {@link GrugTestPlayerPin#levelsTilt} is the one decision for both, so an
     * ordinary player is never touched. The tilt and the walk bob are written back to zero so the
     * frame the next tick's capture reads is drawn level (#2415, #3216).
     */
    public static void afterClientTick(Minecraft mc) {
        PlayerEntity player = GrugClientPlayer.of(mc);
        if (!GrugTestPlayerPin.levelsTilt(pending && eye != null, player != null)) return;
        player.tilt = 0.0F;
        player.lastTilt = 0.0F;
        // A joined client's player has walked, so its view bob decays from a small nonzero amount
        // that moves a texel edge by a hair from one capture to the next (#3216). A client-only
        // run's player has never moved and bobs by exactly zero.
        player.bob = 0.0F;
        player.lastBob = 0.0F;
        player.walkDistance = 0.0F;
        player.lastWalkDistance = 0.0F;
    }

    /**
     * The client starts its run only once the chunks around its player have stopped arriving: the
     * count of loaded chunks in a square of {@link #SETTLE_RADIUS} chunks has held for {@link
     * #SETTLE_QUIET_TICKS} ticks, with the 3x3 around the player at least. The server freezes at
     * the first forwarded call, so a run that started while chunks were half sent left the client's
     * recursive light update running off its stack (#1040). The server keeps ticking and sending
     * until the client's start arrives, so the count reaches the end of what it will send.
     */
    static final int SETTLE_RADIUS = 10;

    static final int SETTLE_QUIET_TICKS = 60;

    private static final GrugQuietCount chunksQuiet = new GrugQuietCount(SETTLE_QUIET_TICKS, 9);

    private static int loadedChunksAround(Minecraft mc) {
        int centreX = (int) Math.floor(mc.player.x) >> 4;
        int centreZ = (int) Math.floor(mc.player.z) >> 4;
        int loaded = 0;
        for (int dx = -SETTLE_RADIUS; dx <= SETTLE_RADIUS; dx++) {
            for (int dz = -SETTLE_RADIUS; dz <= SETTLE_RADIUS; dz++) {
                int x = (centreX + dx) * 16 + 8;
                int z = (centreZ + dz) * 16 + 8;
                // isChunkLoaded is true for every chunk of a multiplayer client (#1507), so a
                // received chunk is one the cache hands back as other than its empty placeholder.
                boolean isLoaded = mc.world.isChunkLoaded(x, 64, z);
                if (GrugTestPlayerMove.chunkReceived(
                        isLoaded, isLoaded && mc.world.getChunk(x, z).isEmpty())) {
                    loaded++;
                }
            }
        }
        return loaded;
    }

    private static Connection clientConnection() {
        return GrugControlBeta.findConnection(
                net.ornithemc.osl.lifecycle.api.client.MinecraftInstance.get().world, 1);
    }

    /**
     * One client tick, called from {@code Minecraft.tick}'s head. A client launched with
     * GRUG_CI_CONNECT starts its run once it is in the world and the chunks around it have settled
     * (the stand-in for the operator's hotkey), and a pending capture is taken once the client has
     * had the frames that show what the server sent.
     *
     * <p>The head of the tick is enough for a capture (#1193): the pin runs before the world's
     * physics, and the frame the capture reads is one a later tick drew, after a tick this same
     * call pinned. The pin still describes that frame because it zeroes the velocity and this
     * version applies gravity after the move; see {@link #pinAtCaptureEye}.
     */
    public static void onClientTick(Minecraft mc, GrugClientHooks hooks) {
        if (!started
                && System.getenv("GRUG_CI_CONNECT") != null
                && mc.world != null
                && mc.player != null
                && mc.isMultiplayer()
                && GrugCore.getAdapter().isWorldReady(mc.player)
                && chunksQuiet.tick(loadedChunksAround(mc))) {
            // A run this client started by hand owns the window and its particle switch until it
            // ends, so the joined run waits for it rather than sharing them (#1213).
            if (hooks.beginControlRun()) {
                started = true;
                client().beginRun();
                System.out.println("[GRUG CONTROL] this client started a run, and sent the start");
            }
        }
        if (started && (mc.world == null || !client().runActive())) {
            // The run is over: this client left the server it ran on, or the server ended the run
            // while the client stays in its world, which is a joined client's ordinary state
            // outside a run (#1040). Its window and particle switch go back to ordinary play
            // either way, and the gate stays set while the client is still in that world so the
            // same connection starts no second run. Both calls are idempotent on the ticks
            // after.
            pending = false;
            client().endRun();
            hooks.endControlRun();
            GrugTestPlayerPin.release();
            if (mc.world == null) {
                // A run belongs to the connection that started it, and a fresh connection starts
                // its own.
                started = false;
            }
        }
        if (!pending) return;
        waited++;
        if (waited == 1 || waited % 100 == 0) {
            System.out.println(
                    "[GRUG CONTROL] a capture is pending, client tick "
                            + waited
                            + " on "
                            + Thread.currentThread().getName());
        }
        PlayerEntity player = GrugClientPlayer.of(mc);
        if (eye != null && player != null) {
            pinAtCaptureEye(player);
        }
        boolean settled = GrugCore.getAdapter().isWorldSettled();
        // The frame has to show the world the server has and be drawn from the place the test's
        // room was built around, so a capture names the eye and the client waits for its own camera
        // to reach it (#1161).
        boolean cameraHere = GrugTestCamera.cameraAt(GrugCore.getAdapter().testCamera(), eye);
        if (GrugTestCamera.waitsForCapture(waited, MIN_TICKS, MAX_TICKS, settled, cameraHere))
            return;
        pending = false;
        if (mc.width != GrugScreenshots.WIDTH || mc.height != GrugScreenshots.HEIGHT) {
            failed.accept(
                    "the window is "
                            + mc.width
                            + "x"
                            + mc.height
                            + ", but screenshot tests are captured at "
                            + GrugScreenshots.WIDTH
                            + "x"
                            + GrugScreenshots.HEIGHT);
            return;
        }
        String bad = GrugScreenshots.rectangleProblem(x1, y1, x2, y2);
        if (bad != null) {
            failed.accept(bad);
            return;
        }
        System.out.println(
                "[GRUG CONTROL] capturing after "
                        + waited
                        + " client ticks (world settled: "
                        + settled
                        + ", camera at the room's eye: "
                        + cameraHere
                        + ")");
        done.accept(((OrnitheAdapter) GrugCore.getAdapter()).captureForControl(x1, y1, x2, y2, mc));
    }
}
