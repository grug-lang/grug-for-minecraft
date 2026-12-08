package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.grug.minecraft.ornithe.client.GrugSheets;
import net.minecraft.block.Block;
import net.minecraft.client.render.ItemInHandRenderer;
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
 * <p>The hand also marks which grug item is drawn, so the texture manager answers {@code
 * /gui/items.png} with that item's grug sheet (#3035).
 */
@GrugGenerated(
        "a mixin into the game's hand renderer: the game runs the copied method, not this class,"
                + " and a dedicated server applies no client mixin")
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {

    @Inject(
            method = "render(Lnet/minecraft/entity/mob/MobEntity;Lnet/minecraft/item/ItemStack;)V",
            at = @At("HEAD"))
    private void grug$handItemSheet(MobEntity entity, ItemStack stack, CallbackInfo ci) {
        GrugSheets.beginItem(stack);
    }

    @Inject(
            method = "render(Lnet/minecraft/entity/mob/MobEntity;Lnet/minecraft/item/ItemStack;)V",
            at = @At("RETURN"))
    private void grug$leaveHandItemSheet(MobEntity entity, ItemStack stack, CallbackInfo ci) {
        GrugSheets.endItem();
    }

    @Redirect(
            method = "render(Lnet/minecraft/entity/mob/MobEntity;Lnet/minecraft/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getRenderType()I"))
    private int grug$flatSpriteInHand(Block block) {
        return GrugModelRenderer.itemRenderType(block);
    }
}
