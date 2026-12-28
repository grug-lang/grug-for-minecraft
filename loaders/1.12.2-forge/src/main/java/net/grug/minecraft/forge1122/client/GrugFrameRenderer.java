package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugBoxDraw;
import net.grug.minecraft.grug.GrugFrameDraw;
import net.grug.minecraft.grug.GrugFrameGeometry;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemDraw;
import net.grug.minecraft.grug.GrugLiquidDraw;
import net.grug.minecraft.grug.GrugModelDraw;
import net.grug.minecraft.grug.GrugQuad;
import net.grug.minecraft.grug.GrugRenderBounds;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.culling.ClippingHelperImpl;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.Random;

/**
 * Draws what a grug block entity's {@code render_frame()} drew, on top of the chunk geometry, once
 * per frame (#3168). It follows the 1.7.10 layer's: a model at the block's camera-relative
 * position, a block item as a small cube and any other item as one flat sprite turned towards the
 * camera, all with lighting off and the block entity's own light, which the dispatcher has set.
 */
@GrugGenerated(
        "draws during the game's frame, so it is coupled to the renderer rather than to grug")
public final class GrugFrameRenderer extends TileEntitySpecialRenderer<GrugBlockEntity> {

    /** The rotation point of a model box, the block's centre. */
    private static final float ROTATION_POINT = 0.5F;

    /** Re-seeded per stack, which puts every stack's extra copies in the same places. */
    private final Random random = new Random();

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
        GrugFrameGeometry geometry;
        if (((GrugBlock) block).drawsFrameRenderBounds()) {
            // The dispatcher's own culls let this block through, so the declared union is tested
            // against the frustum here.
            GrugRenderBounds.View view =
                    new GrugRenderBounds.View(
                            ClippingHelperImpl.getInstance().frustum,
                            TileEntityRendererDispatcher.staticPlayerX,
                            TileEntityRendererDispatcher.staticPlayerY,
                            TileEntityRendererDispatcher.staticPlayerZ);
            geometry =
                    GrugBlockGeometry.drawFrame(
                            tile,
                            tile.getBoundsFnId(),
                            tile.getFrameRenderFnId(),
                            partialTicks,
                            yaw,
                            pos.getX(),
                            pos.getY(),
                            pos.getZ(),
                            view);
        } else {
            geometry =
                    GrugBlockGeometry.drawFrame(
                            tile.getGrugEntityHandle(),
                            tile.getFrameRenderFnId(),
                            partialTicks,
                            yaw);
        }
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
                } else if (draw instanceof GrugLiquidDraw) {
                    drawLiquid((GrugLiquidDraw) draw, dx, dy, dz);
                } else if (draw instanceof GrugBoxDraw) {
                    drawBox((GrugBoxDraw) draw, dx, dy, dz, world, pos);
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

    /**
     * Draws the box a frame recorded with {@code draw_box}, split into the unit cubes it covers as
     * the 1.7.10 layer does: each cube shows its part of the image, shaded by its side and by the
     * brightness of its own cell.
     */
    private static void drawBox(
            GrugBoxDraw draw, double dx, double dy, double dz, World world, BlockPos pos) {
        int texture = GrugModelTextures.frameTexture(draw.texture());
        if (texture < 0) return;
        int cubesX = draw.cubesX();
        int cubesY = draw.cubesY();
        int cubesZ = draw.cubesZ();
        if (cubesX == 0 || cubesY == 0 || cubesZ == 0) return;

        double sizeX = draw.x2() - draw.x1();
        double sizeY = draw.y2() - draw.y1();
        double sizeZ = draw.z2() - draw.z1();
        int cellX = (int) Math.floor(pos.getX() + draw.x1());
        int cellY = (int) Math.floor(pos.getY() + draw.y1());
        int cellZ = (int) Math.floor(pos.getZ() + draw.z1());

        float oldX = OpenGlHelper.lastBrightnessX;
        float oldY = OpenGlHelper.lastBrightnessY;
        // The light of the point 0.66 of the way up the box, which for a box in an opaque block is
        // not the block's own dark cell (#2080).
        int lightY = (int) Math.floor(pos.getY() + draw.y1() + 0.66 * sizeY);
        int light = world.getCombinedLight(new BlockPos(cellX, lightY, cellZ), 0);
        OpenGlHelper.setLightmapTextureCoords(
                OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);

        GlStateManager.enableCull();
        GlStateManager.pushMatrix();
        GlStateManager.translate(dx, dy, dz);
        GlStateManager.bindTexture(texture);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (int ix = 0; ix < cubesX; ix++) {
            double fx = Math.min(1.0, sizeX - ix);
            double lx = draw.x1() + ix;
            double hx = lx + fx;
            for (int iy = 0; iy < cubesY; iy++) {
                double fy = Math.min(1.0, sizeY - iy);
                double ly = draw.y1() + iy;
                double hy = ly + fy;
                for (int iz = 0; iz < cubesZ; iz++) {
                    double fz = Math.min(1.0, sizeZ - iz);
                    double lz = draw.z1() + iz;
                    double hz = lz + fz;
                    float brightness =
                            world.getLightBrightness(
                                    new BlockPos(cellX + ix, cellY + iy, cellZ + iz));
                    // The larger edge is pulled in 0.01 of a texel.
                    double ux = fx - 0.01 / 16.0;
                    double uz = fz - 0.01 / 16.0;
                    double vy = fy - 0.01 / 16.0;
                    double vz = fz - 0.01 / 16.0;

                    float c = 0.5F * brightness;
                    vertex(buffer, lx, ly, hz, 0, vz, c);
                    vertex(buffer, lx, ly, lz, 0, 0, c);
                    vertex(buffer, hx, ly, lz, ux, 0, c);
                    vertex(buffer, hx, ly, hz, ux, vz, c);

                    c = brightness;
                    vertex(buffer, hx, hy, hz, ux, vz, c);
                    vertex(buffer, hx, hy, lz, ux, 0, c);
                    vertex(buffer, lx, hy, lz, 0, 0, c);
                    vertex(buffer, lx, hy, hz, 0, vz, c);

                    c = 0.8F * brightness;
                    vertex(buffer, lx, hy, lz, ux, 0, c);
                    vertex(buffer, hx, hy, lz, 0, 0, c);
                    vertex(buffer, hx, ly, lz, 0, vy, c);
                    vertex(buffer, lx, ly, lz, ux, vy, c);

                    vertex(buffer, lx, hy, hz, 0, 0, c);
                    vertex(buffer, lx, ly, hz, 0, vy, c);
                    vertex(buffer, hx, ly, hz, ux, vy, c);
                    vertex(buffer, hx, hy, hz, ux, 0, c);

                    c = 0.6F * brightness;
                    vertex(buffer, lx, hy, hz, uz, 0, c);
                    vertex(buffer, lx, hy, lz, 0, 0, c);
                    vertex(buffer, lx, ly, lz, 0, vy, c);
                    vertex(buffer, lx, ly, hz, uz, vy, c);

                    vertex(buffer, hx, ly, hz, 0, vy, c);
                    vertex(buffer, hx, ly, lz, uz, vy, c);
                    vertex(buffer, hx, hy, lz, uz, 0, c);
                    vertex(buffer, hx, hy, hz, 0, 0, c);
                }
            }
        }
        tessellator.draw();
        GlStateManager.popMatrix();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldX, oldY);
    }

    private static void vertex(
            BufferBuilder buffer, double x, double y, double z, double u, double v, float colour) {
        buffer.pos(x, y, z).tex(u, v).color(colour, colour, colour, 1.0F).endVertex();
    }

    /**
     * Draws the liquid a frame recorded as a box with the still liquid's sprite, unlit and with
     * every face, as the 1.7.10 layer does. A liquid this version lacks draws nothing.
     */
    private void drawLiquid(GrugLiquidDraw draw, double dx, double dy, double dz) {
        String name;
        if ("minecraft:water".equals(draw.liquid())) {
            name = "minecraft:blocks/water_still";
        } else if ("minecraft:lava".equals(draw.liquid())) {
            name = "minecraft:blocks/lava_still";
        } else {
            return;
        }
        TextureAtlasSprite icon =
                Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(name);
        bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);

        double x1 = draw.x1();
        double y1 = draw.y1();
        double z1 = draw.z1();
        double x2 = draw.x2();
        double y2 = draw.y2();
        double z2 = draw.z2();
        float uX1 = icon.getInterpolatedU(x1 * 16.0);
        float uX2 = icon.getInterpolatedU(x2 * 16.0 - 0.01);
        float uZ1 = icon.getInterpolatedU(z1 * 16.0);
        float uZ2 = icon.getInterpolatedU(z2 * 16.0 - 0.01);
        float vY1 = icon.getInterpolatedV(y1 * 16.0);
        float vY2 = icon.getInterpolatedV(y2 * 16.0 - 0.01);
        float vZ1 = icon.getInterpolatedV(z1 * 16.0);
        float vZ2 = icon.getInterpolatedV(z2 * 16.0 - 0.01);

        GlStateManager.pushMatrix();
        GlStateManager.translate(dx, dy, dz);
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);

        buffer.pos(x1, y1, z2).tex(uX1, vZ2).endVertex();
        buffer.pos(x1, y1, z1).tex(uX1, vZ1).endVertex();
        buffer.pos(x2, y1, z1).tex(uX2, vZ1).endVertex();
        buffer.pos(x2, y1, z2).tex(uX2, vZ2).endVertex();

        buffer.pos(x2, y2, z2).tex(uX2, vZ2).endVertex();
        buffer.pos(x2, y2, z1).tex(uX2, vZ1).endVertex();
        buffer.pos(x1, y2, z1).tex(uX1, vZ1).endVertex();
        buffer.pos(x1, y2, z2).tex(uX1, vZ2).endVertex();

        buffer.pos(x1, y2, z1).tex(uX2, vY1).endVertex();
        buffer.pos(x2, y2, z1).tex(uX1, vY1).endVertex();
        buffer.pos(x2, y1, z1).tex(uX1, vY2).endVertex();
        buffer.pos(x1, y1, z1).tex(uX2, vY2).endVertex();

        buffer.pos(x1, y2, z2).tex(uX1, vY1).endVertex();
        buffer.pos(x1, y1, z2).tex(uX1, vY2).endVertex();
        buffer.pos(x2, y1, z2).tex(uX2, vY2).endVertex();
        buffer.pos(x2, y2, z2).tex(uX2, vY1).endVertex();

        buffer.pos(x1, y2, z2).tex(uZ2, vY1).endVertex();
        buffer.pos(x1, y2, z1).tex(uZ1, vY1).endVertex();
        buffer.pos(x1, y1, z1).tex(uZ1, vY2).endVertex();
        buffer.pos(x1, y1, z2).tex(uZ2, vY2).endVertex();

        buffer.pos(x2, y1, z2).tex(uZ1, vY2).endVertex();
        buffer.pos(x2, y1, z1).tex(uZ2, vY2).endVertex();
        buffer.pos(x2, y2, z1).tex(uZ2, vY1).endVertex();
        buffer.pos(x2, y2, z2).tex(uZ1, vY1).endVertex();

        tessellator.draw();
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
    }
}
