package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.GrugClientHooks;
import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.grug.minecraft.ornithe.client.GrugSheets;
import net.minecraft.block.Block;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws a sprite item model in the hand as the flat icon the game itself draws a block item's icon
 * with.
 *
 * <p>This renderer asks the block whether its item is a shape and draws the flat icon otherwise, so
 * a sprite model has to be turned away from the shape branch. See {@link
 * GrugModelRenderer#itemRenderType(Block)}. Both the player's own hand and the hand of a rendered
 * player go through this call, so the item looks the same in first and third person.
 *
 * <p>The icon may live on a grug sheet (#3035): the redirect below answers the atlas load with the
 * sheet holding it, or with the game's own atlas for a vanilla item. Nothing is stored, so a nested
 * draw or one that throws cannot leave a sheet bound for the next icon.
 */
@GrugGenerated(
        "a mixin into the game's hand renderer: the game runs the copied method, not this class,"
                + " and a dedicated server applies no client mixin")
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {

    /** Leaves the first-person hand undrawn behind a screen a run captures. */
    @Inject(method = "renderHand(F)V", at = @At("HEAD"), cancellable = true)
    private void grug$noHandBehindScreen(float tickDelta, CallbackInfo info) {
        if (GrugTestScreens.hidesHand(
                GrugClientHooks.isTestRunActive(), GrugCore.getAdapter().screenIdentityForTest())) {
            info.cancel();
        }
    }

    @Redirect(
            method = "render(Lnet/minecraft/entity/mob/MobEntity;Lnet/minecraft/item/ItemStack;)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/render/texture/TextureManager;load(Ljava/lang/String;)I"))
    private int grug$handItemSheet(
            TextureManager textures, String path, MobEntity entity, ItemStack stack) {
        return GrugSheets.itemTexture(stack == null ? -1 : stack.id, textures.load(path));
    }

    @Redirect(
            method = "render(Lnet/minecraft/entity/mob/MobEntity;Lnet/minecraft/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getRenderType()I"))
    private int grug$flatSpriteInHand(Block block) {
        return GrugModelRenderer.itemRenderType(block);
    }
}
