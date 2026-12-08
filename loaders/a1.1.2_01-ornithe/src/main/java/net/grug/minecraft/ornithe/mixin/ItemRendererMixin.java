package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.grug.minecraft.ornithe.client.GrugSheets;
import net.minecraft.block.Block;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Marks the stretch in which Alpha draws an item into a GUI slot, which is the only place it shows
 * a block item's far side, draws a sprite item model as the flat icon the game itself draws a block
 * item's icon with, and draws it that way on the ground too.
 *
 * <p>A model whose faces all lie in the block's plane is not a shape, so putting it through the
 * block item's item transform, which turns it 210 degrees about x and 45 about y, would show a
 * sheared parallelogram rather than BuildCraft 2.2.14's flat icon. See {@link
 * GrugModelRenderer#drawSpriteItemInGui(net.minecraft.block.Block, int, int)} and {@link
 * GrugModelRenderer#itemRenderType(net.minecraft.block.Block)}. Every other item form is still
 * drawn by {@link BlockRendererMixin} through the block renderer.
 *
 * <p>The icon may live on a grug sheet (#3035). Rather than mark which item is drawn and have the
 * texture manager answer for it, the redirects below replace the one load the GUI asks for and the
 * one bind the dropped item asks for with {@link GrugSheets#itemTexture} and {@link
 * GrugSheets#bindItem}. Nothing is stored, so a nested icon or a draw that throws cannot leave a
 * sheet bound for the next vanilla icon.
 */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {

    @Inject(method = "renderGuiItem", at = @At("HEAD"), cancellable = true)
    private void grug$enterGui(
            TextRenderer textRenderer,
            TextureManager textureManager,
            ItemStack item,
            int x,
            int y,
            CallbackInfo ci) {
        if (item != null
                && item.id >= 0
                && item.id < Block.BY_ID.length
                && GrugModelRenderer.drawSpriteItemInGui(Block.BY_ID[item.id], x, y)) {
            // The flag stays false, so the block renderer still draws the honest way wherever the
            // state is not reset: nothing below this ran.
            ci.cancel();
            return;
        }
        GrugModelRenderer.drawingGuiItem = true;
    }

    @Inject(method = "renderGuiItem", at = @At("RETURN"))
    private void grug$leaveGui(CallbackInfo ci) {
        GrugModelRenderer.drawingGuiItem = false;
    }

    /**
     * Answers the GUI icon's atlas load with the grug sheet holding the icon, or with the game's
     * own atlas for a vanilla item.
     */
    @Redirect(
            method = "renderGuiItem",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/render/texture/TextureManager;load(Ljava/lang/String;)I"))
    private int grug$guiItemSheet(
            TextureManager textures,
            String path,
            TextRenderer textRenderer,
            TextureManager textureManager,
            ItemStack item,
            int x,
            int y) {
        return GrugSheets.itemTexture(item == null ? -1 : item.id, textures.load(path));
    }

    /**
     * Binds the atlas the dropped item's icon draws from, which is its grug sheet for a grug item
     * or a grug block's item.
     */
    @Redirect(
            method = "render(Lnet/minecraft/entity/ItemEntity;DDDFF)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/render/entity/ItemRenderer;bindTexture(Ljava/lang/String;)V"))
    private void grug$groundItemSheet(
            EntityRenderer renderer,
            String path,
            ItemEntity entity,
            double x,
            double y,
            double z,
            float yaw,
            float tickDelta) {
        GrugSheets.bindItem(entity.item, path);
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
