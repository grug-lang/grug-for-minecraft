package net.grug.minecraft.ornithe.block;

import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.grug.GrugBlockBox;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugBox;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugGeometry;
import net.grug.minecraft.grug.GrugRenderPass;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.grug.minecraft.ornithe.client.GrugViewerRedraw;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.world.WorldView;

import org.lwjgl.opengl.GL11;

/**
 * Draws the boxes a grug block entity's render pass recorded, through Alpha's own block
 * tesselation.
 *
 * <p>Each box is drawn by setting the block's shape to the box and handing it back to {@code
 * tesselateBlock}, which is what Alpha's fences and stairs do too: the block's shape says where the
 * geometry is, and the renderer works out the atlas coordinates, the lighting and which faces a
 * neighbouring block hides. A grug-drawn box is therefore lit and culled exactly like the cube it
 * stands in for, with no second lighting rule to keep in step with the game's.
 *
 * <p>Going through the block's own texture is deliberate. The blockstate and model JSONs still
 * decide which texture each face uses, so declaring custom rendering changes the shape and nothing
 * else, which is what a mod author expects of the assets that already work.
 *
 * <p>Excluded from coverage because the class carries {@link GrugGenerated}, which JaCoCo drops
 * whole (see that annotation). The pass bookkeeping and box this works from are game-independent,
 * and are measured in core's GrugRenderPass and GrugBox.
 */
@GrugGenerated("draws into a chunk compile, so it is coupled to the renderer rather than to grug")
public final class GrugBoxRenderer {

    @GrugGenerated("utility class: never instantiated")
    private GrugBoxRenderer() {}

    /** Whether the last overlay pass drew one of this block's boxes. See {@link #render}. */
    private static boolean overlayDrew;

    /** Forgets the last overlay pass, so a test can tell whether its own pass drew anything. */
    public static void resetOverlayProbe() {
        overlayDrew = false;
    }

    /** Whether the last overlay pass drew this block's own geometry rather than nothing. */
    public static boolean overlayDrew() {
        return overlayDrew;
    }

    /**
     * Draws a custom-rendered block's geometry, or reports that this block does not draw its own.
     *
     * <p>Called from BlockRenderer's tesselation entry point, so the Tesselator is already begun
     * and the chunk's translation is already pushed.
     *
     * @param renderer the renderer whose world, lighting and texture atlas to use
     * @param world the world the renderer is drawing, which is where the block entity comes from
     * @param block the block being drawn, whose shape each box is set on
     * @param crack the destroy stage sprite when this is the mining overlay's pass, which is
     *     recorded for a test to ask about, and -1 otherwise
     * @return false when the block does not draw its own geometry, so the caller draws its cube
     */
    public static boolean render(
            BlockRenderer renderer, WorldView world, Block block, int x, int y, int z, int crack) {
        boolean overlay = crack >= 0;
        if (!(block instanceof GrugBlock)) return false;
        GrugBlock grugBlock = (GrugBlock) block;
        if (grugBlock.isSlabOrStairs()) {
            try {
                for (GrugBox box : grugBlock.slabOrStairsBoxes(world, x, y, z)) {
                    setShape(block, box);
                    renderer.tesselateBlock(block, x, y, z);
                }
            } finally {
                block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            }
            return true;
        }
        if (!grugBlock.drawsCustomGeometry()) return false;

        // A block that declared set_frame_render draws all of its geometry per frame, so its chunk
        // holds none of it. That is a block that drew what it declared, not one that drew nothing.
        if (!grugBlock.drawsChunkGeometry()) return true;

        BlockEntity blockEntity = world.getBlockEntity(x, y, z);
        if (!(blockEntity instanceof GrugBlockEntity)) return false;
        GrugBlockEntity grugBlockEntity = (GrugBlockEntity) blockEntity;

        // A joined client's copy has no saved data until the server's block entity update arrives,
        // so a block whose geometry reads that data would draw nothing and be reported as a
        // defect. Nothing is drawn or reported until the first update arrives, which rebuilds this
        // section (#1053).
        if (GrugSavedDataSync.awaitingFirstData(grugBlockEntity)) {
            return true;
        }

        GrugGeometry geometry = drawGeometry(grugBlock, grugBlockEntity, x, y, z);
        if (GrugRenderPass.viewerAsked()) {
            GrugViewerRedraw.asked(x, y, z);
        }

        // The shape has to be back to a full cube before this returns. Alpha keeps min/max on the
        // shared Block instance rather than per position, so leaving a box behind would reshape
        // every later block of the same type in this chunk compile, and the frame after it.
        try {
            for (GrugBox box : geometry.boxes()) {
                setShape(block, box);
                if (grugBlock.drawsFlatLighting()) {
                    GrugModelRenderer.tesselateFlat(renderer, world, block, x, y, z);
                } else {
                    renderer.tesselateBlock(block, x, y, z);
                }
                if (overlay) overlayDrew = true;
            }
        } finally {
            block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        for (GrugBlockBox drawn : geometry.blockBoxes()) {
            Block other = (Block) drawn.block();
            try {
                setShape(other, drawn.box());
                renderer.tesselateBlock(other, x, y, z);
            } finally {
                other.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            }
            if (overlay) overlayDrew = true;
        }

        // After the boxes, with the shape back to a full cube, because a model face's cullface asks
        // the block whether the neighbour hides a full face.
        if (!overlay) {
            GrugModelRenderer.drawInWorld(renderer, world, block, x, y, z, geometry.quads());
        } else if (!geometry.quads().isEmpty()) {
            GrugModelRenderer.drawCrack(world, block, x, y, z, geometry.quads(), crack);
            overlayDrew = true;
        }

        return true;
    }

    /**
     * Runs the block entity's render pass.
     *
     * <p>A block entity with no render function is handed to core rather than special-cased here:
     * core is what reports it, and it reports it as a block that declared custom rendering and then
     * drew nothing, which is what the author wrote.
     *
     * <p>The block and its position go with the call so the report can name them. A mod with a
     * machine that renders as nothing has one of those among a hundred blocks in a chunk, and a
     * report that cannot say which is a report the author has to search for.
     */
    private static GrugGeometry drawGeometry(
            GrugBlock grugBlock, GrugBlockEntity blockEntity, int x, int y, int z) {
        return GrugBlockGeometry.draw(
                blockEntity.getGrugEntityHandle(),
                blockEntity.getRenderFnId(),
                describe(grugBlock, x, y, z));
    }

    /**
     * The block and where it is, for a report to name.
     *
     * <p>The id the block was registered under, which is the name a mod author wrote, rather than
     * the number the game knows it by. Taken from the block's own grug data rather than from the
     * world, so it costs nothing here: this runs inside a chunk compile.
     */
    private static String describe(GrugBlock grugBlock, int x, int y, int z) {
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(grugBlock.blockFileId);
        String name = data != null ? data.id : "an unknown grug block";
        return name + " at " + x + ", " + y + ", " + z;
    }

    private static void setShape(Block block, GrugBox box) {
        block.setShape(
                (float) box.x1(),
                (float) box.y1(),
                (float) box.z1(),
                (float) box.x2(),
                (float) box.y2(),
                (float) box.z2());
    }

    /**
     * The block renderer a block item is drawn with.
     *
     * <p>A block drawn as an item needs no world of its own: the reference's own dropped-item
     * renderer constructs one the same way.
     */
    private static final BlockRenderer BLOCK_ITEM_RENDERER = new BlockRenderer();

    /** Whether {@code block} has a 3D inventory shape rather than a flat icon. */
    public static boolean isFullItem(Block block) {
        return BlockRenderer.isItem3d(block.getRenderType());
    }

    /**
     * Whether {@code block}'s inventory shape fills an inventory slot, which the reference draws at
     * twice the size of the other blocks: render types 1, 19, 12 and 2.
     */
    public static boolean isFullSizeItemRenderType(Block block) {
        int renderType = block.getRenderType();
        return renderType == 1 || renderType == 19 || renderType == 12 || renderType == 2;
    }

    /**
     * Draws {@code block} as an item at the origin, with the terrain atlas bound. Alpha's renderer
     * takes no metadata or brightness, because it has no block metadata or item brightness to give
     * it.
     */
    public static void drawBlockAsItem(Block block, int damage, float brightness) {
        GL11.glColor3f(brightness, brightness, brightness);
        BLOCK_ITEM_RENDERER.renderAsItem(block);
    }
}
