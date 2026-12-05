package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugFrameRequest;
import net.grug.minecraft.ornithe.GrugClientHooks;
import net.grug.minecraft.ornithe.client.GrugClientPlayer;
import net.grug.minecraft.ornithe.client.GrugOverlayHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The frame hook: {@code render} is the whole of Alpha's frame, so its return is where the settle
 * answer samples what that frame left behind.
 *
 * <p>{@code setupFog} sets the distance fog up once a frame, and the fog's start is a fraction of
 * the near plane, so a large room would be tinted with the time-of-day fog colour and a capture
 * would depend on the render distance and the time. Pushing the start and end far past the drawn
 * world while a run owns the client removes that tint without touching the fog colour or the enable
 * bit. See #444.
 *
 * <p>See {@code ModLoaderAdapter#onFrameRendered} for why this is a frame hook and not a game tick.
 */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "render(F)V", at = @At("RETURN"))
    private void grug$onFrameRendered(CallbackInfo ci) {
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.world != null && minecraft.screen == null) {
            GrugOverlayHost.drawHud(minecraft);
        }
        GrugCore.getAdapter().onFrameRendered();
    }

    /**
     * Skips a frame the running test has asked for none of, so a test that reads state rather than
     * pixels pays no draw: the level, its chunk rebuilds and the GUI are all inside {@code render}.
     *
     * <p>Cancelling here also skips the return injection above, so a frame nobody wanted is never
     * sampled as one a capture could read. The fog pin is part of the draw (Alpha calls {@code
     * setupFog} from it), so it is skipped too and the next drawn frame pins it before drawing. See
     * {@code GrugFrameRequest} and #760.
     */
    @Inject(method = "render(F)V", at = @At("HEAD"), cancellable = true)
    private void grug$skipUnwantedFrame(float partialTicks, CallbackInfo ci) {
        // Outside every display list, which is where a texture a chunk compile created is really
        // uploaded (GrugPendingUploads, #1096).
        net.grug.minecraft.ornithe.client.GrugModelRenderer.flushPendingUploads();
        if (!GrugFrameRequest.wanted()) {
            ci.cancel();
            return;
        }
        // A pending capture's pin is re-applied here, after the tick's physics and before the
        // draw, so the frame draws from the eye even when work later in the tick moved the player
        // (#1850).
        net.grug.minecraft.ornithe.control.GrugControlAlphaClient.holdForFrame(
                MinecraftInstance.get());
        // A run's room can reach past the distance the game's own pass compiles within, and a far
        // chunk the frame draws has to be in it. See #2078.
        if (GrugClientHooks.isTestRunActive()) {
            grug$forceChunkCompiles(MinecraftInstance.get());
        }
    }

    /**
     * Rebuilds every chunk the frame draws, whatever its distance, through the game's own force
     * path.
     *
     * <p>{@code compileChunks(player, true)} is the pass the game runs each frame with the distance
     * check dropped: it compiles every chunk in view, so a room a test builds past 32 blocks is in
     * the frame that draws it rather than in a later one. The game's own pass then finds nothing
     * left in view, so this moves the work earlier rather than adding it. The player is null before
     * a world is loaded, which a run waits for, so the guard is for that frame.
     */
    @Unique
    private static void grug$forceChunkCompiles(Minecraft minecraft) {
        PlayerEntity player = GrugClientPlayer.of(minecraft);
        if (player != null && minecraft.worldRenderer != null) {
            // Diagnostic for #2203: how many dirty chunks the pass found and cleared, so a settle
            // that never comes true can be told from a pass that never compiled its list.
            int before = ((WorldRendererAccess) minecraft.worldRenderer).grug$dirtyChunks().size();
            minecraft.worldRenderer.compileChunks(player, true);
            int after = ((WorldRendererAccess) minecraft.worldRenderer).grug$dirtyChunks().size();
            net.grug.minecraft.ornithe.client.GrugAlphaSettleDiag.forcePass(before, after);
        }
    }

    /**
     * The world overlay hook: the cloud pass is the last world draw before the depth clear and the
     * hand, so a line drawn just before it is depth-tested against the world. Alpha's {@code
     * renderRain} is only called while the level is snow covered, so it cannot carry the hook.
     * {@code renderWorld} calls {@code renderClouds} from one site (checked with javap on the Alpha
     * jar), so the draw runs once per frame, and {@code require = 1} fails the boot if a game
     * update loses it.
     */
    @Inject(
            method = "renderWorld(F)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/render/world/WorldRenderer;renderClouds(F)V"),
            require = 1)
    private void grug$drawWorldOverlay(float partialTicks, CallbackInfo ci) {
        GrugOverlayHost.drawWorld(MinecraftInstance.get(), partialTicks);
    }

    @Inject(method = "setupFog(I)V", at = @At("RETURN"))
    private void grug$disableFog(int mode, CallbackInfo ci) {
        if (GrugClientHooks.isTestRunActive()) {
            GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
            GL11.glFogf(GL11.GL_FOG_START, 1.0E9F);
            // The end must stay above the start, or the fixed-function division is 0/0.
            GL11.glFogf(GL11.GL_FOG_END, 2.0E9F);
        }
    }
}
