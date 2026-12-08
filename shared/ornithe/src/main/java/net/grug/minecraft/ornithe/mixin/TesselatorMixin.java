package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.grug.minecraft.ornithe.client.GrugSheets;
import net.minecraft.client.render.vertex.Tesselator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hands the corners the block renderer draws to GrugModelRenderer while it records, instead of
 * drawing them, so a model face can be lit by the game's own block lighting.
 *
 * <p>This version's Tesselator is a final singleton, so it cannot be swapped for a recorder the way
 * 1.2.5's is. These are the only two calls the block renderer's face methods make to it for a
 * corner: the colour, which holds the corner's light, and the corner itself.
 *
 * <p>The colour is also remembered for {@link GrugSheets}, and a new batch forgets it: binding a
 * grug sheet flushes the batch, so the face's colour has to be put back, and a batch the game began
 * without a colour (an item icon's, say) must not inherit the last block's.
 */
@Mixin(Tesselator.class)
public class TesselatorMixin {

    @Inject(method = "color(FFF)V", at = @At("HEAD"), cancellable = true)
    private void grug$recordColor(float red, float green, float blue, CallbackInfo ci) {
        // Remembered even while recording: a sheet bind later in the same block compile flushes the
        // batch and has to put the face's colour back (see GrugSheets.bindBlockFace).
        GrugSheets.rememberColor(red, green, blue);
        if (GrugModelRenderer.recordingFaces) {
            GrugModelRenderer.recordColor(red, green, blue);
            ci.cancel();
        }
    }

    @Inject(method = "normal(FFF)V", at = @At("HEAD"))
    private void grug$rememberNormal(float x, float y, float z, CallbackInfo ci) {
        GrugSheets.rememberNormal(x, y, z);
    }

    @Inject(method = "begin()V", at = @At("HEAD"))
    private void grug$beginBatch(CallbackInfo ci) {
        GrugSheets.beginBatch();
    }

    @Inject(method = "begin(I)V", at = @At("HEAD"))
    private void grug$beginModeBatch(int mode, CallbackInfo ci) {
        GrugSheets.beginBatch();
    }

    @Inject(method = "end()V", at = @At("HEAD"))
    private void grug$endBatch(CallbackInfo ci) {
        GrugSheets.endBatch();
    }

    @Inject(method = "vertex(DDDDD)V", at = @At("HEAD"), cancellable = true)
    private void grug$recordVertex(
            double x, double y, double z, double u, double v, CallbackInfo ci) {
        if (GrugModelRenderer.recordingFaces) {
            GrugModelRenderer.recordCorner(x, y, z);
            ci.cancel();
        }
    }
}
