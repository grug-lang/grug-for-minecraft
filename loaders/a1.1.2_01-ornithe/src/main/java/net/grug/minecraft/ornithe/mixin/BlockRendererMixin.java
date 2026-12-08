package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.block.GrugBoxRenderer;
import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.grug.minecraft.ornithe.client.GrugSheets;
import net.minecraft.block.Block;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.world.WorldView;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets a grug block entity draw its own geometry in place of its block's cube.
 *
 * <p>{@code tesselateInWorld} is where every block in a chunk gets turned into geometry, so this is
 * the one place that reaches all of them: a block that declares custom rendering is drawn here
 * instead of being tesselated from its render type. It runs inside a chunk compile, which is when
 * Alpha decides what a block looks like, and the Tesselator is already begun with the chunk's
 * translation pushed, which is what GrugBoxRenderer draws into.
 *
 * <p>Cancelling is what keeps the block from also drawing its cube. A block that does not declare
 * custom rendering is left alone and returns false, so every other block, grug or vanilla, still
 * goes through the game's own path.
 *
 * <p>The mining-progress overlay sets {@code forcedSprite} and then tesselates the block a second
 * time, and the face methods of {@code tesselateBlock}, which is what this class hands each box to,
 * use that sprite instead of the block's own. So the boxes are drawn with the crack on them, and
 * the only copy this cancels is the one {@code tesselateInWorld} would have drawn from the render
 * type, which is the cube the block does not use. See #201.
 *
 * <p>This is also where the grug sheets are bound: a block's faces may name textures from two
 * sheets once the first is full (#3035), so each of the six face methods binds the sheet its own
 * face draws from, and the block returns to {@code terrain.png} before the next one starts.
 */
@Mixin(BlockRenderer.class)
public class BlockRendererMixin {

    @Shadow private WorldView world;

    /** The destroy-stage sprite while the mining overlay draws, and -1 otherwise. */
    @Shadow private int forcedSprite;

    @Inject(method = "tesselateInWorld", at = @At("HEAD"), cancellable = true)
    private void grug$customGeometry(
            Block block, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        GrugSheets.beginBlock();
        if (GrugBoxRenderer.render(
                (BlockRenderer) (Object) this, world, block, x, y, z, forcedSprite >= 0)) {
            // True, not false: the block did draw geometry, so the chunk is not empty. Returning
            // false would let the chunk compile skip the display list that now holds the shape.
            GrugSheets.endBlock();
            cir.setReturnValue(true);
        }
    }

    /** Puts the game's atlas back after the block, so the next block and the layer draw on it. */
    @Inject(method = "tesselateInWorld", at = @At("RETURN"))
    private void grug$endBlock(
            Block block, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        GrugSheets.endBlock();
    }

    @Inject(method = "tesselateBottomFace", at = @At("HEAD"))
    private void grug$bottomSheet(
            Block block, double x, double y, double z, int sprite, CallbackInfo ci) {
        GrugSheets.bindBlockFace(forcedSprite, block, 0);
    }

    @Inject(method = "tesselateTopFace", at = @At("HEAD"))
    private void grug$topSheet(
            Block block, double x, double y, double z, int sprite, CallbackInfo ci) {
        GrugSheets.bindBlockFace(forcedSprite, block, 1);
    }

    @Inject(method = "tesselateNorthFace", at = @At("HEAD"))
    private void grug$northSheet(
            Block block, double x, double y, double z, int sprite, CallbackInfo ci) {
        GrugSheets.bindBlockFace(forcedSprite, block, 2);
    }

    @Inject(method = "tesselateSouthFace", at = @At("HEAD"))
    private void grug$southSheet(
            Block block, double x, double y, double z, int sprite, CallbackInfo ci) {
        GrugSheets.bindBlockFace(forcedSprite, block, 3);
    }

    @Inject(method = "tesselateWestFace", at = @At("HEAD"))
    private void grug$westSheet(
            Block block, double x, double y, double z, int sprite, CallbackInfo ci) {
        GrugSheets.bindBlockFace(forcedSprite, block, 4);
    }

    @Inject(method = "tesselateEastFace", at = @At("HEAD"))
    private void grug$eastSheet(
            Block block, double x, double y, double z, int sprite, CallbackInfo ci) {
        GrugSheets.bindBlockFace(forcedSprite, block, 5);
    }

    /**
     * Draws a custom-rendered grug block's item form from its item model, in the inventory, in the
     * hand and on the ground, which all draw a block item through here.
     */
    @Inject(method = "renderAsItem", at = @At("HEAD"), cancellable = true)
    private void grug$customItem(Block block, CallbackInfo ci) {
        GrugSheets.beginBlock();
        // Only the GUI shows a block item's far side; in the hand and on the ground the item is
        // drawn into the world the honest way.
        if (GrugModelRenderer.drawItemForm(block, GrugModelRenderer.drawingGuiItem)) {
            GrugSheets.endBlock();
            ci.cancel();
        }
    }

    @Inject(method = "renderAsItem", at = @At("RETURN"))
    private void grug$endItemForm(Block block, CallbackInfo ci) {
        GrugSheets.endBlock();
    }
}
