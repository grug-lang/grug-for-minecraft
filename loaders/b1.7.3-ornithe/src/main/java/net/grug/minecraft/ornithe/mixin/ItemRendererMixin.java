package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.grug.minecraft.ornithe.client.GrugSheets;
import net.minecraft.block.Block;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.entity.ItemEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws a sprite item model into a GUI slot as the flat icon the game itself draws a block item's
 * icon with, and draws it that way on the ground too.
 *
 * <p>A model whose faces all lie in the block's plane is not a shape, so putting it through the
 * block item's item transform, which turns it 210 degrees about x and 45 about y, would show a
 * sheared parallelogram rather than BuildCraft 2.2.14's flat icon. See {@link
 * GrugModelRenderer#drawSpriteItemInGui(net.minecraft.block.Block, int, int)} and {@link
 * GrugModelRenderer#itemRenderType(net.minecraft.block.Block)}. Every other item form is still
 * drawn by {@link BlockRendererMixin} through the block renderer, and the ItemStack overload the
 * GUI calls reaches this one.
 *
 * <p>Both the GUI slot and the dropped item also mark which grug item is drawn, so the texture
 * manager answers {@code /gui/items.png} with that item's grug sheet (#3035). The mark is set only
 * after the flat-sprite branch has decided not to cancel, and the branch only cancels for block
 * ids, which are never grug items.
 */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {

    @Inject(method = "renderGuiItem", at = @At("HEAD"), cancellable = true)
    private void grug$flatSpriteGui(
            TextRenderer textRenderer,
            TextureManager textureManager,
            int item,
            int metadata,
            int sprite,
            int x,
            int y,
            CallbackInfo ci) {
        if (item >= 0
                && item < Block.BY_ID.length
                && GrugModelRenderer.drawSpriteItemInGui(Block.BY_ID[item], x, y)) {
            ci.cancel();
            return;
        }
        GrugSheets.beginItem(item);
    }

    @Inject(method = "renderGuiItem", at = @At("RETURN"))
    private void grug$leaveGuiItemSheet(CallbackInfo ci) {
        GrugSheets.endItem();
    }

    /** Marks the item whose icon the dropped-item renderer is about to draw. */
    @Inject(method = "render(Lnet/minecraft/entity/ItemEntity;DDDFF)V", at = @At("HEAD"))
    private void grug$groundItemSheet(
            ItemEntity entity,
            double x,
            double y,
            double z,
            float yaw,
            float tickDelta,
            CallbackInfo ci) {
        GrugSheets.beginItem(entity.item);
    }

    @Inject(method = "render(Lnet/minecraft/entity/ItemEntity;DDDFF)V", at = @At("RETURN"))
    private void grug$leaveGroundItemSheet(
            ItemEntity entity,
            double x,
            double y,
            double z,
            float yaw,
            float tickDelta,
            CallbackInfo ci) {
        GrugSheets.endItem();
    }

    /**
     * Makes a sprite item model take this renderer's flat icon branch on the ground, instead of
     * being drawn as the block's shape. See {@link GrugModelRenderer#itemRenderType(Block)}.
     */
    @Redirect(
            method = "render(Lnet/minecraft/entity/ItemEntity;DDDFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getRenderType()I"))
    private int grug$flatSpriteOnGround(Block block) {
        return GrugModelRenderer.itemRenderType(block);
    }
}
