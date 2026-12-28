package net.grug.minecraft.forge1122;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.core.GrugClientRelight;
import net.grug.minecraft.core.GrugControlClient;
import net.grug.minecraft.core.GrugControlFaults;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugQuietCount;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.forge1122.control.GrugChannel1122;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;

import java.awt.image.BufferedImage;
import java.util.function.Consumer;

/**
 * The 1.12.2 client's half of the test-control channel (#1040, #3168): it obeys only during a run
 * its own player started. All decisions live in core's {@link GrugControlClient}; this class holds
 * the game's side of them, the settle wait before the start and the wait for frames before a
 * capture. It is only loaded on a client.
 */
@GrugGenerated(
        "the 1.12.2 channel glue of #1040: no test the coverage gate counts can reach it, since"
                + " only the multiplayer job runs it; every decision in it lives in core's"
                + " GrugControlClient")
final class GrugJoinedClient1122 {
    /** Client ticks to wait for the frames that show what the server sent, at the least. */
    private static final int MIN_TICKS = 20;

    /** Client ticks after which the frame the client has is captured, inside the server's wait. */
    private static final int MAX_TICKS = 300;

    /** The chunks counted around the player, and how long the count must hold. */
    private static final int SETTLE_RADIUS = 10;

    private static final int SETTLE_QUIET_TICKS = 60;

    private final GrugControlClient client =
            new GrugControlClient(
                    message ->
                            Minecraft.getMinecraft()
                                    .getConnection()
                                    .sendPacket(
                                            new CPacketCustomPayload(
                                                    GrugChannel1122.CONTROL,
                                                    new PacketBuffer(
                                                            Unpooled.wrappedBuffer(message)))),
                    this::capture,
                    GrugControlClient.adapterCaller(GrugCore::getAdapter),
                    GrugControlFaults.intFromEnv("GRUG_CI_CONTROL_DROP_WIDTH", -1),
                    GrugControlFaults.intFromEnv("GRUG_CI_CONTROL_LATE_WIDTH", -1));

    private final GrugQuietCount chunksQuiet = new GrugQuietCount(SETTLE_QUIET_TICKS, 9);

    private boolean started = false;
    private boolean pending = false;
    private Vec3 eye;
    private int x1;
    private int y1;
    private int x2;
    private int y2;
    private Consumer<BufferedImage> done;
    private Consumer<String> failed;
    private int waited;
    private boolean relit;

    /** Whether a capture waits, while which the held player is drawn level. */
    boolean capturePending() {
        return pending;
    }

    void onMessage(byte[] bytes) {
        client.onMessage(bytes);
    }

    private void capture(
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
        relit = false;
        pending = true;
    }

    private static int loadedChunksAround(Minecraft mc) {
        int centreX = (int) Math.floor(mc.player.posX) >> 4;
        int centreZ = (int) Math.floor(mc.player.posZ) >> 4;
        int loaded = 0;
        for (int dx = -SETTLE_RADIUS; dx <= SETTLE_RADIUS; dx++) {
            for (int dz = -SETTLE_RADIUS; dz <= SETTLE_RADIUS; dz++) {
                // The client's chunk provider says every chunk exists, so an empty one is one the
                // server has not sent.
                if (!mc.world.getChunk(centreX + dx, centreZ + dz).isEmpty()) {
                    loaded++;
                }
            }
        }
        return loaded;
    }

    /**
     * One client game tick. A client launched with GRUG_CI_CONNECT starts its run once it is in the
     * world and the chunks around it have settled (the stand-in for the operator's hotkey), and a
     * pending capture is taken once the client has had the frames that show what the server sent.
     */
    void onClientTick(Minecraft mc, GrugClientHooks1122 hooks) {
        if (!started
                && System.getenv("GRUG_CI_CONNECT") != null
                && mc.world != null
                && mc.player != null
                && !mc.isIntegratedServerRunning()
                && GrugCore.getAdapter().isWorldReady(mc.player)
                && chunksQuiet.tick(loadedChunksAround(mc))) {
            // A run this client started by hand owns the window until it ends, so this start is
            // refused and the client tries again on its next tick (#1213).
            if (hooks.beginControlRun()) {
                started = true;
                client.beginRun();
                System.out.println("[GRUG CONTROL] this client started a run, and sent the start");
            }
        }
        if (started && (mc.world == null || !client.runActive())) {
            // The run is over. The gate stays set while the client is still in that world, so the
            // same connection starts no second run.
            pending = false;
            client.endRun();
            hooks.endControlRun();
            if (mc.world == null) {
                started = false;
            }
        }
        if (!pending) return;
        waited++;
        if (waited == 1
                && (mc.currentScreen == null || mc.currentScreen instanceof GuiIngameMenu)) {
            // A headless client's menu would be captured over the world; a GUI the server or the
            // test opened is the capture's subject, so it stays.
            mc.displayGuiScreen(new GrugEmptyScreen1122());
        }
        if (waited == 1 || waited % 100 == 0) {
            System.out.println("[GRUG CONTROL] a capture is pending, client tick " + waited);
        }
        boolean settled = GrugCore.getAdapter().isWorldSettled();
        // The frame has to be drawn from the place the test's room was built around (#1161).
        boolean cameraHere = GrugTestCamera.cameraAt(GrugCore.getAdapter().testCamera(), eye);
        if (GrugTestCamera.waitsForCapture(waited, MIN_TICKS, MAX_TICKS, settled, cameraHere)) {
            return;
        }
        if (eye != null && GrugClientRelight.sweepNow(true, relit)) {
            // The client's incremental light depends on the changes it saw, so it is recomputed
            // from the blocks it holds now, and the frames that show it are waited for (#1213).
            relit = true;
            int[] box = GrugClientRelight.box(eye.x(), eye.y(), eye.z());
            GrugCore.getAdapter()
                    .relightRoom(mc.world, box[0], box[1], box[2], box[3], box[4], box[5]);
            return;
        }
        pending = false;
        if (mc.displayWidth != GrugScreenshots.WIDTH
                || mc.displayHeight != GrugScreenshots.HEIGHT) {
            failed.accept(
                    "the window is "
                            + mc.displayWidth
                            + "x"
                            + mc.displayHeight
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
                        + " client ticks at level time "
                        + GrugCore.getAdapter().getWorldTime(mc.world)
                        + " (world settled: "
                        + settled
                        + ", camera at the room's eye: "
                        + cameraHere
                        + ")");
        done.accept(GrugCore.getAdapter().captureScreenshot(x1, y1, x2, y2));
    }
}
