package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.GrugClientHooks;
import net.minecraft.client.render.item.HeldItemRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves the first-person hand undrawn behind a screen a run captures. */
@GrugGenerated(
        "a mixin into the game's hand renderer: the game runs the copied method, not this class,"
                + " and a dedicated server applies no client mixin")
@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {

    @Inject(method = "render(F)V", at = @At("HEAD"), cancellable = true)
    private void grug$noHandBehindScreen(float tickDelta, CallbackInfo info) {
        if (GrugTestScreens.hidesHand(
                GrugClientHooks.isRunActive(), GrugCore.getAdapter().screenIdentityForTest())) {
            info.cancel();
        }
    }
}
