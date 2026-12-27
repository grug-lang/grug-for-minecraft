package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugFrameDraw;
import net.grug.minecraft.grug.GrugFrameGeometry;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemDraw;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModelDraw;
import net.grug.minecraft.grug.GrugQuad;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Draws what a grug block entity's {@code render_frame()} drew, on top of the chunk geometry, once
 * per frame (#3168). It follows the 1.7.10 layer's: a model at the block's camera-relative
 * position, a block item as a small cube and any other item as one flat sprite turned towards the
 * camera, all with lighting off and the block entity's own light, which the dispatcher has set.
 *
 * <p>{@code draw_box}, {@code draw_liquid} and {@code set_frame_render_bounds} land with the tests
 * that read them.
 */
@GrugGenerated(
        "draws during the game's frame, so it is coupled to the renderer rather than to grug")
public final class GrugFrameRenderer extends TileEntitySpecialRenderer<GrugBlockEntity> {

    /** The rotation point of a model box, the block's centre. */
    private static final float ROTATION_POINT = 0.5F;

    /** Re-seeded per stack, which puts every stack's extra copies in the same places. */
    private final Random random = new Random();

    /** The draw kinds already reported as not drawn. */
    private final Set<Class<?>> reported = new HashSet<Class<?>>();

    @Override
    public void render(
            GrugBlockEntity tile,
            double dx,
            double dy,
            double dz,
            float partialTicks,
            int destroyStage,
            float alpha) {
        World world = tile.getWorld();
        BlockPos pos = tile.getPos();
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (!(block instanceof GrugBlock) || !((GrugBlock) block).drawsCustomGeometry()) {
            return;
        }

        float yaw = Minecraft.getMinecraft().getRenderManager().playerViewY;
        GrugFrameGeometry geometry =
                GrugBlockGeometry.drawFrame(
                        tile.getGrugEntityHandle(),
                        Grug.getExportFnId("BlockEntity", "render_frame"),
                        partialTicks,
                        yaw);
        if (geometry.draws().isEmpty()) return;

        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            for (GrugFrameDraw draw : geometry.draws()) {
                if (draw instanceof GrugModelDraw) {
                    GrugModelDraw model = (GrugModelDraw) draw;
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(
                            dx + model.x() + ROTATION_POINT,
                            dy + model.y() + ROTATION_POINT,
                            dz + model.z() + ROTATION_POINT);
                    drawQuads(model.quads(), state, world, pos);
                    GlStateManager.popMatrix();
                } else if (draw instanceof GrugItemDraw) {
                    GrugItemDraw item = (GrugItemDraw) draw;
                    drawItem(item, dx + item.x(), dy + item.y(), dz + item.z(), yaw, world);
                } else if (reported.add(draw.getClass())) {
                    GrugModTreeDefect.report(
                            "The 1.12.2 loader cannot draw "
                                    + draw.getClass().getSimpleName()
                                    + " yet.");
                }
            }
        } finally {
            GlStateManager.enableLighting();
        }
    }

    /**
     * Draws a model's faces around its rotation point, each starting at the corner the reference's
     * box renderer starts it at: see {@link GrugQuad#submittedCorner}.
     */
    private static void drawQuads(
            List<GrugQuad> quads, IBlockState state, World world, BlockPos pos) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        for (GrugQuad quad : quads) {
            int cull = quad.cullSide();
            // The culled sides are numbered as EnumFacing's indices are.
            if (cull >= 0 && !state.shouldSideBeRendered(world, pos, EnumFacing.byIndex(cull))) {
                continue;
            }
            int texture = GrugModelTextures.texture(quad.texturePath());
            if (texture < 0) continue;

            GlStateManager.bindTexture(texture);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            for (int corner = 0; corner < 4; corner++) {
                int submitted = quad.submittedCorner(corner);
                buffer.pos(
                                quad.x(submitted) - ROTATION_POINT,
                                quad.y(submitted) - ROTATION_POINT,
                                quad.z(submitted) - ROTATION_POINT)
                        .tex(quad.u(submitted), quad.v(submitted))
                        .endVertex();
            }
            tessellator.draw();
        }
    }

    /**
     * Draws one stack at a camera-relative position, the way the reference's {@code doRenderItem}
     * draws a travelling item.
     */
    private void drawItem(GrugItemDraw draw, double x, double y, double z, float yaw, World world) {
        if (!(draw.item() instanceof Item)) return;
        Item item = (Item) draw.item();
        int copies = draw.copies();
        if (copies == 0) return;

        Minecraft minecraft = Minecraft.getMinecraft();
        ItemStack stack = new ItemStack(item, 1, draw.damage());
        IBakedModel model = minecraft.getRenderItem().getItemModelWithOverrides(stack, world, null);
        // Air for an item that is no block's item.
        Block block = Block.getBlockFromItem(item);

        random.setSeed(187L);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);

        if (block != Blocks.AIR && model.isGui3d()) {
            // The reference's full-size render types are flat shapes on this version, so every
            // cube is a quarter of a block.
            float scale = 0.25F;
            GlStateManager.translate(0.0F, 0.25F, 0.0F);
            GlStateManager.scale(scale, scale, scale);
            IBlockState state = block.getStateFromMeta(draw.damage());
            for (int copy = 0; copy < copies; copy++) {
                GlStateManager.pushMatrix();
                if (copy > 0) {
                    double[] scatter = GrugItemDraw.scatter(copy);
                    // Scattered inside the scaled matrix, so every size moves the same distance.
                    GlStateManager.translate(
                            scatter[0] * 0.2 / scale,
                            scatter[1] * 0.2 / scale,
                            scatter[2] * 0.2 / scale);
                }
                // The call turns the model a quarter about y and draws it from a corner, so this
                // centres it, as the reference's block renderer does.
                GlStateManager.translate(-0.5F, -0.5F, 0.5F);
                minecraft.getBlockRendererDispatcher().renderBlockBrightness(state, 1.0F);
                GlStateManager.popMatrix();
            }
        } else {
            TextureAtlasSprite sprite = model.getParticleTexture();
            GlStateManager.translate(0.0F, 0.1F, 0.0F);
            GlStateManager.scale(0.5F, 0.5F, 0.5F);
            for (int copy = 0; copy < copies; copy++) {
                GlStateManager.pushMatrix();
                if (copy > 0) {
                    double[] scatter = GrugItemDraw.scatter(copy);
                    GlStateManager.translate(scatter[0] * 0.3, scatter[1] * 0.3, scatter[2] * 0.3);
                }
                GlStateManager.rotate(180.0F - yaw, 0.0F, 1.0F, 0.0F);
                Tessellator tessellator = Tessellator.getInstance();
                BufferBuilder buffer = tessellator.getBuffer();
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
                buffer.pos(-0.5, -0.25, 0.0).tex(sprite.getMinU(), sprite.getMaxV()).endVertex();
                buffer.pos(0.5, -0.25, 0.0).tex(sprite.getMaxU(), sprite.getMaxV()).endVertex();
                buffer.pos(0.5, 0.75, 0.0).tex(sprite.getMaxU(), sprite.getMinV()).endVertex();
                buffer.pos(-0.5, 0.75, 0.0).tex(sprite.getMinU(), sprite.getMinV()).endVertex();
                tessellator.draw();
                GlStateManager.popMatrix();
            }
        }

        GlStateManager.popMatrix();
    }
}
