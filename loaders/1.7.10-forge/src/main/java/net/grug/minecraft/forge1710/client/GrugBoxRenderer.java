package net.grug.minecraft.forge1710.client;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;

import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.GrugBlockBox;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugBox;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugGeometry;
import net.grug.minecraft.grug.GrugRenderPass;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;

/**
 * Draws the boxes a grug block entity's render pass recorded, through 1.7.10's own block
 * tesselation, for a block whose render type is the one the client registered (#3085).
 *
 * <p>Each box is drawn by setting the block's and the renderer's bounds to the box and handing it
 * to {@code renderStandardBlock}, so the game works out the atlas coordinates, the lighting and
 * which faces a neighbour hides, with no second rule to keep in step with the game's. A block that
 * declared set_flat_lighting is submitted face by face instead, every face white at the light of
 * the block's own position, the way the reference's engine renderer draws with GL lighting off.
 *
 * <p>1.7.10 keeps the bounds on the shared {@code Block} instance, so they go back to a full cube
 * before this returns.
 */
@GrugGenerated("draws into a chunk compile, so it is coupled to the renderer rather than to grug")
public final class GrugBoxRenderer implements ISimpleBlockRenderingHandler {

    private final int renderId;

    /** Whether the mining overlay drew a box since the last reset. */
    private static boolean overlayDrew;

    public static void resetOverlayProbe() {
        overlayDrew = false;
    }

    public static boolean overlayDrew() {
        return overlayDrew;
    }

    GrugBoxRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }

    /**
     * False, so the game draws a grug block's item as its flat icon unless {@link GrugItemRenderer}
     * takes it, which is how the 1.2.5 loader registers its render id too.
     */
    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return false;
    }

    @Override
    public void renderInventoryBlock(
            Block block, int metadata, int modelId, RenderBlocks renderer) {
        GrugModelRenderer.drawItemForm(block);
    }

    @Override
    public boolean renderWorldBlock(
            IBlockAccess world,
            int x,
            int y,
            int z,
            Block block,
            int modelId,
            RenderBlocks renderer) {
        if (!(block instanceof GrugBlock)) return false;
        GrugBlock grugBlock = (GrugBlock) block;

        // A slab or stair draws the boxes of its own half block shape, with no script geometry.
        if (grugBlock.isSlabOrStairs()) {
            try {
                for (GrugBox box : grugBlock.slabOrStairBoxes(world, x, y, z)) {
                    grugBlock.setRenderBounds(
                            box.x1(), box.y1(), box.z1(), box.x2(), box.y2(), box.z2());
                    renderer.setRenderBoundsFromBlock(block);
                    renderer.renderStandardBlock(block, x, y, z);
                }
            } finally {
                grugBlock.setRenderBounds(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
                renderer.setRenderBoundsFromBlock(block);
            }
            return true;
        }

        // A block that declared set_frame_render draws all of its geometry per frame, so its chunk
        // holds none of it. That is a block that drew what it declared, not one that drew nothing.
        if (!grugBlock.drawsChunkGeometry()) return true;

        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof GrugBlockEntity)) return false;
        GrugBlockEntity blockEntity = (GrugBlockEntity) tile;

        // A joined client's copy has no saved data until its first packet, so it draws nothing and
        // reports nothing until then; that packet asks for this section to be built again.
        if (GrugSavedDataSync.awaitingFirstData(blockEntity)) {
            return true;
        }

        GrugGeometry geometry =
                GrugBlockGeometry.draw(
                        blockEntity.getGrugEntityHandle(),
                        blockEntity.getRenderFnId(),
                        describe(grugBlock, x, y, z));
        if (GrugRenderPass.viewerAsked()) {
            GrugViewerRedraw1710.asked(x, y, z);
        }

        try {
            for (GrugBox box : geometry.boxes()) {
                if (renderer.hasOverrideBlockTexture()) overlayDrew = true;
                grugBlock.setRenderBounds(
                        box.x1(), box.y1(), box.z1(), box.x2(), box.y2(), box.z2());
                renderer.setRenderBoundsFromBlock(block);
                if (grugBlock.drawsFlatLighting()) {
                    renderFlat(renderer, world, block, x, y, z);
                } else {
                    renderer.renderStandardBlock(block, x, y, z);
                }
            }
        } finally {
            grugBlock.setRenderBounds(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
            renderer.setRenderBoundsFromBlock(block);
        }

        for (GrugBlockBox drawn : geometry.blockBoxes()) {
            drawBlockBox(renderer, drawn, x, y, z);
        }

        // The mining overlay replaces every texture with the crack, which a model face bound to its
        // own texture cannot take, so the overlay shows the boxes alone.
        if (!renderer.hasOverrideBlockTexture()) {
            GrugModelRenderer.drawInWorld(world, block, x, y, z, geometry.quads());
        }

        return true;
    }

    /** Draws the box with another block's textures, as render()'s draw_block_box asks. */
    private static void drawBlockBox(
            RenderBlocks renderer, GrugBlockBox drawn, int x, int y, int z) {
        Block other = (Block) drawn.block();
        GrugBox box = drawn.box();
        if (renderer.hasOverrideBlockTexture()) overlayDrew = true;
        try {
            renderer.overrideBlockBounds(
                    box.x1(), box.y1(), box.z1(), box.x2(), box.y2(), box.z2());
            renderer.renderStandardBlock(other, x, y, z);
        } finally {
            renderer.unlockBlockBounds();
        }
    }

    /** The block and where it is, for a report to name. */
    private static String describe(GrugBlock grugBlock, int x, int y, int z) {
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(grugBlock.blockFileId);
        String name = data != null ? data.id : "an unknown grug block";
        return name + " at " + x + ", " + y + ", " + z;
    }

    private static void renderFlat(
            RenderBlocks renderer, IBlockAccess world, Block block, int x, int y, int z) {
        Tessellator tessellator = Tessellator.instance;
        tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
        tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
        if (block.shouldSideBeRendered(world, x, y - 1, z, 0)) {
            renderer.renderFaceYNeg(
                    block, x, y, z, renderer.getBlockIcon(block, world, x, y, z, 0));
        }
        if (block.shouldSideBeRendered(world, x, y + 1, z, 1)) {
            renderer.renderFaceYPos(
                    block, x, y, z, renderer.getBlockIcon(block, world, x, y, z, 1));
        }
        if (block.shouldSideBeRendered(world, x, y, z - 1, 2)) {
            renderer.renderFaceZNeg(
                    block, x, y, z, renderer.getBlockIcon(block, world, x, y, z, 2));
        }
        if (block.shouldSideBeRendered(world, x, y, z + 1, 3)) {
            renderer.renderFaceZPos(
                    block, x, y, z, renderer.getBlockIcon(block, world, x, y, z, 3));
        }
        if (block.shouldSideBeRendered(world, x - 1, y, z, 4)) {
            renderer.renderFaceXNeg(
                    block, x, y, z, renderer.getBlockIcon(block, world, x, y, z, 4));
        }
        if (block.shouldSideBeRendered(world, x + 1, y, z, 5)) {
            renderer.renderFaceXPos(
                    block, x, y, z, renderer.getBlockIcon(block, world, x, y, z, 5));
        }
    }
}
