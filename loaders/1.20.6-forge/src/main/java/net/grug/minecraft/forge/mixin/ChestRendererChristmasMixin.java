package net.grug.minecraft.forge.mixin;

import net.grug.minecraft.core.GrugChestSkin;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.ChestRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells a CI process's chest renderer that it is Christmas, so that {@link ChestRendererMixin}'s
 * override is exercised by every chest golden on every day of the year (#3190). Kept apart from the
 * override on purpose: with the override gone, this one still draws gifts and the goldens fail.
 */
@Mixin(ChestRenderer.class)
public abstract class ChestRendererChristmasMixin {

    @Shadow private boolean xmasTextures;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void grug$pretendChristmasInCi(
            BlockEntityRendererProvider.Context context, CallbackInfo ci) {
        if (GrugChestSkin.pretendsChristmas(System::getenv)) {
            this.xmasTextures = true;
        }
    }
}
