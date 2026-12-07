package net.grug.minecraft.stationapi.mixin;

import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugFrameRequest;
import net.grug.minecraft.stationapi.GrugClientHooks;
import net.grug.minecraft.stationapi.client.GrugClientPlayer;
import net.grug.minecraft.stationapi.client.GrugOverlayHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.player.PlayerEntity;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The frame hook: {@code onFrameUpdate} ends by drawing the frame, so its return is where the
 * settle answer samples what that frame left behind.
 *
 * <p>{@code applyFog} sets the distance fog up once a frame, and the fog's start is a quarter of
 * the render distance, so a large room would be tinted with the time-of-day fog colour and a
 * capture would depend on the render distance and the time. Pushing the start and end far past the
 * drawn world while a run owns the client removes that tint without touching the fog colour or the
 * enable bit. See #444.
 *
 * <p>See {@code ModLoaderAdapter#onFrameRendered} for why this is a frame hook and not a game tick.
 */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    // Temporary (#2395): the interval between run-loop frames, which is what decides whether the
    // client's clock at 10x can turn the capture's 20 ticks into two frames. This must not land.
    @Unique private static long grug$frameStampNanos;
    @Unique private static int grug$framesSinceStamp;

    @Unique
    private static void grug$stampFrameInterval() {
        long now = System.nanoTime();
        if (grug$frameStampNanos == 0) {
            grug$frameStampNanos = now;
            return;
        }
        grug$framesSinceStamp++;
        long elapsed = now - grug$frameStampNanos;
        if (elapsed < 5_000_000_000L) return;
        double frames = grug$framesSinceStamp;
        double seconds = elapsed / 1_000_000_000.0;
        System.out.println(
                "[GRUG CI] client frames "
                        + String.format("%.1f", frames / seconds)
                        + "/s, interval "
                        + String.format("%.1f", 1000.0 * seconds / frames)
                        + " ms ("
                        + grug$framesSinceStamp
                        + " frames)");
        grug$frameStampNanos = now;
        grug$framesSinceStamp = 0;
    }
    @Inject(method = "onFrameUpdate(F)V", at = @At("RETURN"))
    private void grug$onFrameRendered(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) FabricLoader.getInstance().getGameInstance();
        if (minecraft.world != null && minecraft.currentScreen == null) {
            GrugOverlayHost.drawHud(minecraft);
        }
        GrugCore.getAdapter().onFrameRendered();
    }

    /**
     * Skips a frame the running test has asked for none of, so a test that reads state rather than
     * pixels pays no draw: the level, its chunk rebuilds and the GUI are all inside {@code
     * onFrameUpdate}.
     *
     * <p>Cancelling here also skips the return injection above, so a frame nobody wanted is never
     * sampled as one a capture could read. The fog pin is part of the draw (Beta calls {@code
     * applyFog} from it), so it is skipped too and the next drawn frame pins it before drawing. See
     * {@code GrugFrameRequest} and #760.
     */
    @Inject(method = "onFrameUpdate(F)V", at = @At("HEAD"), cancellable = true)
    private void grug$skipUnwantedFrame(float partialTicks, CallbackInfo ci) {
        grug$stampFrameInterval();
        // Outside every display list, which is where a texture a chunk compile created is really
        // uploaded (GrugPendingUploads, #1096).
        net.grug.minecraft.stationapi.client.GrugModelRenderer.flushPendingUploads();
        if (!GrugFrameRequest.wanted()) {
            ci.cancel();
            return;
        }
        // A pending capture's pin is re-applied here, after the tick's physics and before the
        // draw, so the frame draws from the eye even when work later in the tick moved the player
        // (#1850).
        net.grug.minecraft.stationapi.control.GrugControlStationClient.holdForFrame(
                (Minecraft) FabricLoader.getInstance().getGameInstance());
        // A run's room can reach past the distance the game's own pass compiles within, and a far
        // chunk the frame draws has to be in it. See #2078.
        if (GrugClientHooks.isRunActive()) {
            grug$forceChunkCompiles((Minecraft) FabricLoader.getInstance().getGameInstance());
        }
    }

    /**
     * Rebuilds every chunk the frame draws, whatever its distance, through the game's own force
     * path.
     *
     * <p>{@code compileChunks(player, true)} is the pass the game runs each frame with the distance
     * check dropped: it compiles every chunk in view, so a room a test builds past 16 blocks is in
     * the frame that draws it rather than in a later one. The game's own pass then finds nothing
     * left in view, so this moves the work earlier rather than adding it. The player is null before
     * a world is loaded, which a run waits for, so the guard is for that frame.
     */
    @Unique
    private static void grug$forceChunkCompiles(Minecraft minecraft) {
        PlayerEntity player = GrugClientPlayer.of(minecraft);
        if (player != null && minecraft.worldRenderer != null) {
            minecraft.worldRenderer.compileChunks(player, true);
        }
    }

    /**
     * The world overlay hook: the snow pass is the last world draw before the clouds, the depth
     * clear and the hand, so a line drawn at its return is depth-tested against the world. It is a
     * method of this class, so it needs no call-site target.
     */
    @Inject(method = "renderSnow(F)V", at = @At("RETURN"))
    private void grug$drawWorldOverlay(float partialTicks, CallbackInfo ci) {
        GrugOverlayHost.drawWorld(
                (Minecraft) FabricLoader.getInstance().getGameInstance(), partialTicks);
    }

    @Inject(method = "applyFog(IF)V", at = @At("RETURN"))
    private void grug$disableFog(int mode, float partialTicks, CallbackInfo ci) {
        if (GrugClientHooks.isRunActive()) {
            GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
            GL11.glFogf(GL11.GL_FOG_START, 1.0E9F);
            // The end must stay above the start, or the fixed-function division is 0/0.
            GL11.glFogf(GL11.GL_FOG_END, 2.0E9F);
        }
    }
}
