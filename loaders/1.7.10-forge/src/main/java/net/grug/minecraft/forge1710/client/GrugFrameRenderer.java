package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugBoxDraw;
import net.grug.minecraft.grug.GrugFaceDraw;
import net.grug.minecraft.grug.GrugFrameDraw;
import net.grug.minecraft.grug.GrugFrameGeometry;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemDraw;
import net.grug.minecraft.grug.GrugLiquidDraw;
import net.grug.minecraft.grug.GrugModelDraw;
import net.grug.minecraft.grug.GrugRenderBounds;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.culling.ClippingHelperImpl;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import java.util.Random;

/**
 * Draws what a grug block entity's {@code render_frame()} drew, on top of the chunk geometry, once
 * per frame.
 *
 * <p>The block's own shape is baked into its chunk's geometry by {@code render()}, which is built
 * once per rebuild and does not change with the camera or between ticks. A part that turns to face
 * the player, as BuildCraft's travelling items do, cannot go there, so it is drawn here instead,
 * through the same tile entity renderer hook this version draws signs and chests with. The hook
 * gets the block's position relative to the camera, which is where the frame pass's block-local
 * draws start from, and it runs with the block's own lightmap already set, so nothing here has to
 * work out the brightness.
 *
 * <p>The stack itself is drawn the way the reference's {@code RenderPipe.doRenderItem} draws it: a
 * block as a small cube lifted a quarter of a block, anything else as one flat sprite lifted a
 * tenth and turned to face the camera, with the reference's copy count and scatter. A model the
 * script drew with {@code draw_model} is drawn here too, at the block's camera-relative position,
 * which is how the reference's own tile entity renderers draw their boxes and where an edge that
 * moves every tick lands on the pixel the reference puts it on. Lighting is off for the whole pass,
 * as the reference turns it off around its item loop.
 *
 * <p>Excluded from coverage because the class carries {@link GrugGenerated}: it draws into the
 * game's renderer. What it draws is decided by core's {@code GrugItemDraw}, which is measured
 * there, and by the screenshot tests.
 */
@GrugGenerated(
        "draws during the game's frame, so it is coupled to the renderer rather than to grug")
public final class GrugFrameRenderer extends TileEntitySpecialRenderer {
    private static final RenderItem FACE_ICONS = new RenderItem();

    /** The block renderer the reference uses for a block item, with no world of its own. */
    private final RenderBlocks renderBlocks = new RenderBlocks();

    /**
     * The six planes of the world's frustum, kept as the one array this version writes them into on
     * every frame, so a frame pass reads them without reading the matrices again. The game
     * initializes that array at the start of each world frame, in eye space, whose origin is {@link
     * TileEntityRendererDispatcher#staticPlayerX} and its two neighbours.
     */
    private static float[][] frustumPlanes = null;

    /**
     * The reference's own random, re-seeded per stack, which is what makes every stack's extra
     * copies land in the same places.
     */
    private final Random random = new Random();

    @Override
    public void renderTileEntityAt(
            TileEntity tile, double dx, double dy, double dz, float partialTicks) {
        if (!(tile instanceof GrugBlockEntity)) return;

        GrugBlockEntity blockEntity = (GrugBlockEntity) tile;
        World world = tile.getWorld();
        Block block = world.getBlock(tile.xCoord, tile.yCoord, tile.zCoord);
        if (!(block instanceof GrugBlock) || !((GrugBlock) block).drawsCustomGeometry()) {
            return;
        }

        float yaw = RenderManager.instance.playerViewY;
        GrugFrameGeometry geometry;
        if (((GrugBlock) block).drawsFrameRenderBounds()) {
            // This renderer's own cull: the dispatcher's distance test was bypassed for this tile,
            // so the declared union is tested against the frame's frustum here, and a union that is
            // empty or out of view draws nothing.
            if (frustumPlanes == null) {
                frustumPlanes = ClippingHelperImpl.getInstance().frustum;
            }
            GrugRenderBounds.View view =
                    new GrugRenderBounds.View(
                            frustumPlanes,
                            TileEntityRendererDispatcher.staticPlayerX,
                            TileEntityRendererDispatcher.staticPlayerY,
                            TileEntityRendererDispatcher.staticPlayerZ);
            geometry =
                    GrugBlockGeometry.drawFrame(
                            blockEntity,
                            blockEntity.getBoundsFnId(),
                            blockEntity.getFrameRenderFnId(),
                            partialTicks,
                            yaw,
                            tile.xCoord,
                            tile.yCoord,
                            tile.zCoord,
                            view);
        } else {
            geometry =
                    GrugBlockGeometry.drawFrame(
                            blockEntity.getGrugEntityHandle(),
                            blockEntity.getFrameRenderFnId(),
                            partialTicks,
                            yaw);
        }
        if (geometry.draws().isEmpty()) return;

        GL11.glPushAttrib(
                GL11.GL_ENABLE_BIT
                        | GL11.GL_CURRENT_BIT
                        | GL11.GL_TEXTURE_BIT
                        | GL11.GL_LIGHTING_BIT
                        | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        try {
            for (GrugFrameDraw draw : geometry.draws()) {
                if (draw instanceof GrugModelDraw) {
                    drawModel((GrugModelDraw) draw, dx, dy, dz, world, block, tile);
                } else if (draw instanceof GrugItemDraw) {
                    GrugItemDraw item = (GrugItemDraw) draw;
                    drawItem(item, dx + item.x(), dy + item.y(), dz + item.z(), yaw);
                } else if (draw instanceof GrugFaceDraw) {
                    drawFace((GrugFaceDraw) draw, dx, dy, dz);
                } else if (draw instanceof GrugLiquidDraw) {
                    drawLiquid((GrugLiquidDraw) draw, dx, dy, dz);
                } else if (draw instanceof GrugBoxDraw) {
                    drawBox((GrugBoxDraw) draw, dx, dy, dz, world, tile);
                }
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    /**
     * Draws one model at the block's camera-relative position, moved by the model's own offset,
     * which is the chain {@code RenderEngine.render} builds: the block's position, then the part's
     * offset, then the boxes.
     */
    private void drawModel(
            GrugModelDraw draw,
            double dx,
            double dy,
            double dz,
            World world,
            Block block,
            TileEntity tile) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glTranslatef((float) draw.x(), (float) draw.y(), (float) draw.z());
        GrugModelRenderer.drawInFrame(
                world, block, tile.xCoord, tile.yCoord, tile.zCoord, draw.quads());
        GL11.glPopMatrix();
    }

    /** Draws an icon or a line of text flat on a face, at full brightness. */
    private void drawFace(GrugFaceDraw draw, double dx, double dy, double dz) {
        Minecraft minecraft = Minecraft.getMinecraft();
        double[] point = draw.point();
        GL11.glPushMatrix();
        GL11.glTranslatef(
                (float) (dx + point[0]), (float) (dy + point[1]), (float) (dz + point[2]));
        for (float[] turn : draw.turns()) {
            GL11.glRotatef(turn[0], turn[1], turn[2], turn[3]);
        }
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (draw.text() != null) {
            // The font's line is 8 pixels high and counts them downwards.
            float scale = (float) (draw.size() / 8.0);
            GL11.glScalef(scale, -scale, scale);
            minecraft.fontRendererObj.drawString(
                    draw.text(),
                    -minecraft.fontRendererObj.getStringWidth(draw.text()) / 2,
                    -4,
                    draw.color() & 0xFFFFFF);
        } else {
            drawIcon(minecraft, draw);
        }
        GL11.glPopMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The slot drawing of the game's own GUI, pressed flat. */
    private static void drawIcon(Minecraft minecraft, GrugFaceDraw draw) {
        Item item =
                draw.item() instanceof Block
                        ? Item.getItemFromBlock((Block) draw.item())
                        : (Item) draw.item();
        if (item == null) return;
        float scale = (float) (draw.size() / 16.0);
        GL11.glScalef(scale, -scale, scale * 0.02F);
        FACE_ICONS.renderItemIntoGUI(
                minecraft.fontRendererObj,
                minecraft.getTextureManager(),
                new ItemStack(item, 1, draw.damage()),
                -8,
                -8);
    }

    /**
     * Draws one stack at a camera-relative position, the way the reference's {@code doRenderItem}
     * draws a travelling item.
     */
    private void drawItem(GrugItemDraw draw, double x, double y, double z, float yaw) {
        if (!(draw.item() instanceof Item)) return;
        Item item = (Item) draw.item();
        // Air for an item that is no block's item.
        Block block = Block.getBlockFromItem(item);

        int copies = draw.copies();
        if (copies == 0) return;

        ItemStack stack = new ItemStack(item, 1, draw.damage());

        // The reference re-seeds its random for every stack, before any copy is drawn.
        random.setSeed(187L);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);

        if (block != Blocks.air && RenderBlocks.renderItemIn3d(block.getRenderType())) {
            double lift = 0.25;
            double scale = isFullSizeItemRenderType(block.getRenderType()) ? 0.5 : 0.25;
            GL11.glTranslatef(0.0F, (float) lift, 0.0F);
            bindTexture(TextureMap.locationBlocksTexture);
            GL11.glScalef((float) scale, (float) scale, (float) scale);

            for (int copy = 0; copy < copies; copy++) {
                GL11.glPushMatrix();
                if (copy > 0) {
                    double[] scatter = GrugItemDraw.scatter(copy);
                    // The reference scatters a block inside the already-scaled matrix, so the
                    // divide by the scale is what makes every block move the same distance on
                    // screen whatever its size.
                    GL11.glTranslatef(
                            (float) (scatter[0] * 0.2 / scale),
                            (float) (scatter[1] * 0.2 / scale),
                            (float) (scatter[2] * 0.2 / scale));
                }
                renderBlocks.renderBlockAsItem(block, draw.damage(), 1.0F);
                GL11.glPopMatrix();
            }
        } else {
            double lift = 0.1;
            double scale = 0.5;
            IIcon icon = stack.getIconIndex();
            GL11.glTranslatef(0.0F, (float) lift, 0.0F);
            GL11.glScalef((float) scale, (float) scale, (float) scale);
            // Sprite number 0 is a block's icon on the block atlas, 1 an item's on the item atlas.
            bindTexture(
                    item.getSpriteNumber() == 0
                            ? TextureMap.locationBlocksTexture
                            : TextureMap.locationItemsTexture);
            float u0 = icon.getMinU();
            float u1 = icon.getMaxU();
            float v0 = icon.getMinV();
            float v1 = icon.getMaxV();
            for (int copy = 0; copy < copies; copy++) {
                GL11.glPushMatrix();
                if (copy > 0) {
                    double[] scatter = GrugItemDraw.scatter(copy);
                    GL11.glTranslatef(
                            (float) (scatter[0] * 0.3),
                            (float) (scatter[1] * 0.3),
                            (float) (scatter[2] * 0.3));
                }
                GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
                Tessellator tessellator = Tessellator.instance;
                tessellator.startDrawingQuads();
                tessellator.setNormal(0.0F, 1.0F, 0.0F);
                tessellator.addVertexWithUV(-0.5, -0.25, 0.0, u0, v1);
                tessellator.addVertexWithUV(0.5, -0.25, 0.0, u1, v1);
                tessellator.addVertexWithUV(0.5, 0.75, 0.0, u1, v0);
                tessellator.addVertexWithUV(-0.5, 0.75, 0.0, u0, v0);
                tessellator.draw();
                GL11.glPopMatrix();
            }
        }

        GL11.glPopMatrix();
    }

    /**
     * Whether a block's inventory shape fills an inventory slot, which the reference draws at twice
     * the size of the other blocks: render types 1, 19, 12 and 2 are the ones its own {@code
     * doRenderItem} names.
     */
    private static boolean isFullSizeItemRenderType(int renderType) {
        return renderType == 1 || renderType == 19 || renderType == 12 || renderType == 2;
    }

    /**
     * Draws the box a frame recorded with {@code draw_box}, the way the reference's {@code
     * RenderEntityBlock} draws an {@code EntityBlock}: split into the unit cubes it covers, each
     * cube showing the part of the image its fraction covers on each axis, every face taking the
     * game's own shade for its direction times the brightness of the cube's own world cell.
     *
     * <p>The reference draws each cube from its own minimum corner and repeats the whole image once
     * per block, so a shaft half a block across shows half the tile across and a whole tile per
     * block of height. The light comes from the cell the cube starts in, which is the block's
     * position plus the box's minimum corner, floored, plus the cube's index along the axis. Its
     * {@code f4} floor is the same cell's brightness on every face of the cube, because the
     * renderer is called once per cube.
     *
     * <p>The box is also multiplied by a lightmap, and the reference's box is an {@code
     * EntityBlock} drawn by the entity renderer, so that lightmap is the one {@code
     * Entity.getBrightnessForRender} asks for: the light at the entity's own position lifted by
     * 0.66 of its height, not the light of the cell the box starts in. This pass is a tile entity
     * renderer, whose inherited lightmap is the block entity's own cell; an opaque block leaves
     * that cell dark, so a box inside one (the pump's tube, #2080) drew black while the reference
     * drew it lit. Each cube's own cell is still the colour below, as the reference's {@code f4}
     * multiplies it in on top.
     */
    private void drawBox(
            GrugBoxDraw draw, double dx, double dy, double dz, World world, TileEntity tile) {
        String texture = draw.texture();
        int textureId = GrugModelRenderer.frameTexture(texture);
        if (textureId < 0) return;

        int cubesX = draw.cubesX();
        int cubesY = draw.cubesY();
        int cubesZ = draw.cubesZ();
        if (cubesX == 0 || cubesY == 0 || cubesZ == 0) return;

        double x1 = draw.x1();
        double y1 = draw.y1();
        double z1 = draw.z1();
        double sizeX = draw.x2() - x1;
        double sizeY = draw.y2() - y1;
        double sizeZ = draw.z2() - z1;

        int cellX = (int) Math.floor(tile.xCoord + x1);
        int cellY = (int) Math.floor(tile.yCoord + y1);
        int cellZ = (int) Math.floor(tile.zCoord + z1);

        // The lightmap RenderManager sets for the EntityBlock the reference's box is.
        int light =
                world.getLightBrightnessForSkyBlocks(
                        cellX, frameLightY(tile.yCoord, y1, sizeY), cellZ, 0);

        Tessellator tessellator = Tessellator.instance;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        // The reference's renderer leaves the game's own cull state, which draws the outside of
        // its boxes and is what an entity is drawn with. Stating it keeps a liquid drawn earlier
        // in this pass, which turns culling off so both sides of its column show, from changing
        // which faces of this box survive.
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        tessellator.startDrawingQuads();
        // The lightmap for every vertex of this box, overriding the tile entity pass's own.
        tessellator.setBrightness(light);
        double u0 = GrugModelRenderer.frameU(0.0, 0.0);
        double v0 = GrugModelRenderer.frameV(0.0, 0.0);
        for (int ix = 0; ix < cubesX; ix++) {
            double lx = x1 + ix;
            double hx = lx + Math.min(1.0, sizeX - ix);
            double fx = Math.min(1.0, sizeX - ix);
            for (int iy = 0; iy < cubesY; iy++) {
                double ly = y1 + iy;
                double hy = ly + Math.min(1.0, sizeY - iy);
                double fy = Math.min(1.0, sizeY - iy);
                for (int iz = 0; iz < cubesZ; iz++) {
                    double lz = z1 + iz;
                    double hz = lz + Math.min(1.0, sizeZ - iz);
                    double fz = Math.min(1.0, sizeZ - iz);
                    float brightness = world.getLightBrightness(cellX + ix, cellY + iy, cellZ + iz);

                    // The reference's own coordinates for a cube: min 0 and max the cube's
                    // fraction on each axis, with the larger edge pulled in 0.01 of a texel.
                    double ux = GrugModelRenderer.frameU(fx, 0.01);
                    double uz = GrugModelRenderer.frameU(fz, 0.01);
                    double vy = GrugModelRenderer.frameV(fy, 0.01);
                    double vz = GrugModelRenderer.frameV(fz, 0.01);

                    tessellator.setNormal(0.0F, -1.0F, 0.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[0], brightness);
                    tessellator.addVertexWithUV(lx, ly, hz, u0, vz);
                    tessellator.addVertexWithUV(lx, ly, lz, u0, v0);
                    tessellator.addVertexWithUV(hx, ly, lz, ux, v0);
                    tessellator.addVertexWithUV(hx, ly, hz, ux, vz);

                    tessellator.setNormal(0.0F, 1.0F, 0.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[1], brightness);
                    tessellator.addVertexWithUV(hx, hy, hz, ux, vz);
                    tessellator.addVertexWithUV(hx, hy, lz, ux, v0);
                    tessellator.addVertexWithUV(lx, hy, lz, u0, v0);
                    tessellator.addVertexWithUV(lx, hy, hz, u0, vz);

                    tessellator.setNormal(0.0F, 0.0F, -1.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[2], brightness);
                    tessellator.addVertexWithUV(lx, hy, lz, ux, v0);
                    tessellator.addVertexWithUV(hx, hy, lz, u0, v0);
                    tessellator.addVertexWithUV(hx, ly, lz, u0, vy);
                    tessellator.addVertexWithUV(lx, ly, lz, ux, vy);

                    tessellator.setNormal(0.0F, 0.0F, 1.0F);
                    // The reference's west face reads the image along +x where the east face
                    // reads it along -x, so this tile is not mirrored.
                    shade(tessellator, GrugModelRenderer.SHADE[3], brightness);
                    tessellator.addVertexWithUV(lx, hy, hz, u0, v0);
                    tessellator.addVertexWithUV(lx, ly, hz, u0, vy);
                    tessellator.addVertexWithUV(hx, ly, hz, ux, vy);
                    tessellator.addVertexWithUV(hx, hy, hz, ux, v0);

                    tessellator.setNormal(-1.0F, 0.0F, 0.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[4], brightness);
                    tessellator.addVertexWithUV(lx, hy, hz, uz, v0);
                    tessellator.addVertexWithUV(lx, hy, lz, u0, v0);
                    tessellator.addVertexWithUV(lx, ly, lz, u0, vy);
                    tessellator.addVertexWithUV(lx, ly, hz, uz, vy);

                    tessellator.setNormal(1.0F, 0.0F, 0.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[5], brightness);
                    tessellator.addVertexWithUV(hx, ly, hz, u0, vy);
                    tessellator.addVertexWithUV(hx, ly, lz, uz, vy);
                    tessellator.addVertexWithUV(hx, hy, lz, uz, v0);
                    tessellator.addVertexWithUV(hx, hy, hz, u0, v0);
                }
            }
        }
        tessellator.draw();
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    /**
     * The y cell of the lightmap {@code Entity.getBrightnessForRender} gives a frame's box: the
     * box's own position lifted by 0.66 of the box's whole height. The reference's box is an {@code
     * EntityBlock} drawn by the entity renderer, which takes the light of that cell, while this
     * pass is a tile entity renderer whose inherited lightmap is the block entity's own cell. The
     * two agree for a box inside an open block, and differ once the block is opaque: the pump's
     * tube hangs in the lit cell below its pump, and the pump's own cell is dark (#2080). The box's
     * x and z cells are the same either way, so only y needs its own answer.
     */
    static int frameLightY(int tileY, double y1, double sizeY) {
        return (int) Math.floor(tileY + y1 + 0.66 * sizeY);
    }

    /** One face's colour: the game's shade for its side times the brightness of its cube. */
    private static void shade(Tessellator tessellator, float side, float brightness) {
        float colour = side * brightness;
        tessellator.setColorOpaque_F(colour, colour, colour);
    }

    /**
     * Draws the liquid a frame recorded as a box, with the still liquid's own terrain sprite, the
     * way the reference's {@code RenderEntityBlock} draws a tank's column: unlit, every face of the
     * box drawn, from the liquid's own texture rather than a texture the mod ships. The reference
     * builds that box once per stage into a display list; it is drawn here each frame, which is
     * simpler and costs a few quads.
     *
     * <p>A liquid this version has no still block for, such as BuildCraft's oil, draws nothing
     * rather than a box in another liquid's colours.
     */
    private void drawLiquid(GrugLiquidDraw draw, double dx, double dy, double dz) {
        IIcon icon = stillIcon(draw.liquid());
        if (icon == null) return;

        bindTexture(TextureMap.locationBlocksTexture);

        double x1 = draw.x1();
        double y1 = draw.y1();
        double z1 = draw.z1();
        double x2 = draw.x2();
        double y2 = draw.y2();
        double z2 = draw.z2();

        // RenderEntityBlock maps the box's own extent onto the sprite's sub-rectangle rather
        // than stretching the whole tile across it: a column 0.135 to 0.865 across shows the
        // sprite's columns 2.16 to 13.84, with 0.01 of a texel off the larger edge the way
        // RenderBlocks does, so every texel lands where the reference puts it.
        double uX1 = icon.getInterpolatedU(x1 * 16.0);
        double uX2 = icon.getInterpolatedU(x2 * 16.0 - 0.01);
        double uZ1 = icon.getInterpolatedU(z1 * 16.0);
        double uZ2 = icon.getInterpolatedU(z2 * 16.0 - 0.01);
        double vY1 = icon.getInterpolatedV(y1 * 16.0);
        double vY2 = icon.getInterpolatedV(y2 * 16.0 - 0.01);
        double vZ1 = icon.getInterpolatedV(z1 * 16.0);
        double vZ2 = icon.getInterpolatedV(z2 * 16.0 - 0.01);

        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        // The column is seen through the tank's own glass faces, so both sides of the box are
        // drawn, as the reference's own box renderer draws every face of its box.
        GL11.glDisable(GL11.GL_CULL_FACE);
        // RenderTank never turns blending on, so its column is opaque however transparent the
        // liquid's sprite is.
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();

        // The six faces in RenderEntityBlock's own order and with its own corner and UV
        // mapping, including the faces that are mirrored against the world axes.
        tessellator.setNormal(0.0F, -1.0F, 0.0F);
        tessellator.addVertexWithUV(x1, y1, z2, uX1, vZ2);
        tessellator.addVertexWithUV(x1, y1, z1, uX1, vZ1);
        tessellator.addVertexWithUV(x2, y1, z1, uX2, vZ1);
        tessellator.addVertexWithUV(x2, y1, z2, uX2, vZ2);

        tessellator.setNormal(0.0F, 1.0F, 0.0F);
        tessellator.addVertexWithUV(x2, y2, z2, uX2, vZ2);
        tessellator.addVertexWithUV(x2, y2, z1, uX2, vZ1);
        tessellator.addVertexWithUV(x1, y2, z1, uX1, vZ1);
        tessellator.addVertexWithUV(x1, y2, z2, uX1, vZ2);

        tessellator.setNormal(0.0F, 0.0F, -1.0F);
        tessellator.addVertexWithUV(x1, y2, z1, uX2, vY1);
        tessellator.addVertexWithUV(x2, y2, z1, uX1, vY1);
        tessellator.addVertexWithUV(x2, y1, z1, uX1, vY2);
        tessellator.addVertexWithUV(x1, y1, z1, uX2, vY2);

        tessellator.setNormal(0.0F, 0.0F, 1.0F);
        tessellator.addVertexWithUV(x1, y2, z2, uX1, vY1);
        tessellator.addVertexWithUV(x1, y1, z2, uX1, vY2);
        tessellator.addVertexWithUV(x2, y1, z2, uX2, vY2);
        tessellator.addVertexWithUV(x2, y2, z2, uX2, vY1);

        tessellator.setNormal(-1.0F, 0.0F, 0.0F);
        tessellator.addVertexWithUV(x1, y2, z2, uZ2, vY1);
        tessellator.addVertexWithUV(x1, y2, z1, uZ1, vY1);
        tessellator.addVertexWithUV(x1, y1, z1, uZ1, vY2);
        tessellator.addVertexWithUV(x1, y1, z2, uZ2, vY2);

        tessellator.setNormal(1.0F, 0.0F, 0.0F);
        tessellator.addVertexWithUV(x2, y1, z2, uZ1, vY2);
        tessellator.addVertexWithUV(x2, y1, z1, uZ2, vY2);
        tessellator.addVertexWithUV(x2, y2, z1, uZ2, vY1);
        tessellator.addVertexWithUV(x2, y2, z2, uZ1, vY1);

        tessellator.draw();
        GL11.glPopMatrix();
    }

    /**
     * The atlas icon of a still liquid, or null for a liquid this version does not have. A liquid
     * block's top face is its still texture.
     */
    private static IIcon stillIcon(String liquid) {
        if ("minecraft:water".equals(liquid)) return Blocks.water.getIcon(1, 0);
        if ("minecraft:lava".equals(liquid)) return Blocks.lava.getIcon(1, 0);
        return null;
    }
}
