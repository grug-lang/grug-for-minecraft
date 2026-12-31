package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.client.GrugItemViewDraw;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws a slot's {@code item_icon()} layers and {@code tooltip()} bar. */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(ItemRenderer.class)
public class ItemViewMixin {

    @Inject(method = "renderGuiItem", at = @At("HEAD"), cancellable = true)
    private void grug$drawLayers(
            TextRenderer textRenderer,
            TextureManager textureManager,
            ItemStack item,
            int x,
            int y,
            CallbackInfo ci) {
        if (GrugItemViewDraw.drawIcon(item, x, y)) ci.cancel();
    }

    @Inject(method = "renderGuiItemDecoration", at = @At("TAIL"))
    private void grug$drawBar(
            TextRenderer textRenderer,
            TextureManager textureManager,
            ItemStack item,
            int x,
            int y,
            CallbackInfo ci) {
        GrugItemViewDraw.drawBar(item, x, y);
    }
}
