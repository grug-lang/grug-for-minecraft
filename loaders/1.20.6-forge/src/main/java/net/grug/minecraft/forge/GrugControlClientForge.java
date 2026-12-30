package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugControlClient;
import net.grug.minecraft.core.GrugControlFaults;
import net.grug.minecraft.core.GrugControlWire;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.core.GrugTestPlayerPin;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.network.CustomPayloadEvent;

import java.awt.image.BufferedImage;
import java.util.function.Consumer;

/**
 * The client half of the test-control channel on 1.20.6 (#1040, option A): obeys a forwarded
 * screenshot request, but only while a run that this client's own player started is active, which
 * core's {@link GrugControlClient} decides.
 *
 * <p>A request arrives on the game thread (ordered after the block updates the server sent before
 * it) and is answered a few client ticks later, once the client has drawn frames that show those
 * updates and its renderer is idle. That wait is the client-side settle the singleplayer path does
 * with {@code TestTickContext.world_settled}; here the server cannot ask for it, because it is
 * frozen.
 */
@GrugGenerated(
        "a joined client: no test the coverage gate counts can reach it, since only the multiplayer"
                + " job launches one")
public final class GrugControlClientForge {
    /** Client ticks to wait for the frames that show what the server sent, at the least. */
    static final int MIN_TICKS = 4;

    /**
     * Client ticks after which the frame the client has is captured even if it is still busy. Three
     * seconds at 20 ticks, under the 5 s the CI run gives the server to wait, so a busy renderer
     * delays the answer but never past the server's timeout (the server's default wait is 20 s).
     */
    static final int MAX_TICKS = 60;

    private static GrugControlClient client;

    private static int x1;
    private static int y1;
    private static int x2;
    private static int y2;
    private static Vec3 eye;
    private static Consumer<BufferedImage> done;
    private static Consumer<String> failed;
    private static int waited;
    private static boolean pendingCapture = false;

    private GrugControlClientForge() {}

    private static synchronized GrugControlClient client() {
        if (client == null) {
            client =
                    new GrugControlClient(
                            GrugControlForge::sendToServer,
                            GrugControlClientForge::capture,
                            GrugControlClient.adapterCaller(GrugCore::getAdapter),
                            GrugControlFaults.intFromEnv("GRUG_CI_CONTROL_DROP_WIDTH", -1),
                            GrugControlFaults.intFromEnv("GRUG_CI_CONTROL_LATE_WIDTH", -1));
        }
        return client;
    }

    /** The player started a run (here, the client joined a server named by GRUG_CI_CONNECT). */
    public static void beginRun() {
        started = true;
        client().beginRun();
    }

    /** Whether this client already started a run on the connection it is on. */
    static boolean connectionRunStarted() {
        return started;
    }

    /**
     * Set once this client started a run on the server it joined. A run belongs to the connection
     * that started it, so this stays set while the client is still in that world, even after the
     * run ended, and is cleared when the client leaves (#1213).
     */
    private static boolean started;

    /** Whether a capture the server asked for is still waiting for its frame. */
    static boolean capturePending() {
        return pendingCapture;
    }

    /** A message from the server, on the network thread. */
    static void onServerMessage(byte[] bytes, CustomPayloadEvent.Context ctx) {
        ctx.enqueueWork(() -> client().onMessage(bytes));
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
        pendingCapture = true;
    }

    /**
     * While a run is active, holds this joined client's player in the column the server's last
     * position packet put it in: the snap, a test's move or a correction. The server cannot do it
     * alone, because it is frozen inside every forwarded call while this client keeps ticking, so a
     * mob could push the player between one camera read and the next (#3298).
     */
    public static void holdAtCorrection(Player player) {
        if (GrugControlClient.runActiveHere()) {
            GrugTestPlayerPin.holdColumn(player.getX(), player.getZ());
        }
    }

    /** One client tick: takes the pending capture once the frame shows the server's world. */
    public static void onClientTick(Minecraft mc) {
        if (mc.level == null) {
            // Left the server: a run belongs to the connection that started it, and a fresh
            // connection starts its own.
            pendingCapture = false;
            if (client != null) client.endRun();
            GrugModLoader.endControlRun(mc);
            GrugTestPlayerPin.release();
            started = false;
            return;
        }
        // The second player of the 1.20.6 leg (#1027) answers the first request ids on every tick,
        // which it was never asked. run-multiplayer.sh asserts that the starter's answer is the one
        // that completes its calls and that this client never received a request of its own, so a
        // server that counted a stranger's answer would fail the first call it hit rather than pass
        // quietly. The variable is set only on that client.
        if (System.getenv("GRUG_CI_CONTROL_STRANGER_ANSWER") != null) {
            for (long id = 1; id <= 16; id++) {
                GrugControlForge.sendToServer(
                        GrugControlWire.answerError(id, "a second player answered"));
            }
        }
        if (started && client != null && !client.runActive()) {
            // The run is over while the client is still in its world, which is a joined client's
            // ordinary state outside a run (#1040): the window and the settings the start changed
            // go back to ordinary play. The gate stays set, so this connection starts no second
            // run.
            pendingCapture = false;
            client.endRun();
            GrugModLoader.endControlRun(mc);
            GrugTestPlayerPin.release();
        }
        if (!pendingCapture) return;
        waited++;
        boolean idle = mc.level != null && ClientForgeAdapter.clientIdleForControl(mc);
        // The frame has to show the world the server has and be drawn from the place the test's
        // room was built around, so a capture names the eye and the client waits for its own
        // camera to reach it (#1161).
        boolean cameraHere = GrugTestCamera.cameraAt(GrugCore.getAdapter().testCamera(), eye);
        if (GrugTestCamera.waitsForCapture(waited, MIN_TICKS, MAX_TICKS, idle, cameraHere)) return;
        pendingCapture = false;
        if (mc.getWindow().getWidth() != GrugScreenshots.WIDTH
                || mc.getWindow().getHeight() != GrugScreenshots.HEIGHT) {
            failed.accept(
                    "the window is "
                            + mc.getWindow().getWidth()
                            + "x"
                            + mc.getWindow().getHeight()
                            + ", but screenshot tests are captured at "
                            + GrugScreenshots.WIDTH
                            + "x"
                            + GrugScreenshots.HEIGHT);
            return;
        }
        if (x1 < 0
                || y1 < 0
                || x2 > GrugScreenshots.WIDTH
                || y2 > GrugScreenshots.HEIGHT
                || x2 <= x1
                || y2 <= y1) {
            failed.accept(
                    "the rectangle ("
                            + x1
                            + ","
                            + y1
                            + ","
                            + x2
                            + ","
                            + y2
                            + ") is empty or outside the "
                            + GrugScreenshots.WIDTH
                            + "x"
                            + GrugScreenshots.HEIGHT
                            + " frame");
            return;
        }
        System.out.println(
                "[GRUG CONTROL] capturing after "
                        + waited
                        + " client ticks (renderer idle: "
                        + idle
                        + ", camera at the room's eye: "
                        + cameraHere
                        + ")");
        done.accept(ClientForgeAdapter.captureRectangle(x1, y1, x2, y2));
    }
}
