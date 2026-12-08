package net.grug.minecraft.stationapi.client;

import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugBoxDraw;
import net.grug.minecraft.grug.GrugFrameDraw;
import net.grug.minecraft.grug.GrugFrameGeometry;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemDraw;
import net.grug.minecraft.grug.GrugLiquidDraw;
import net.grug.minecraft.grug.GrugModelDraw;
import net.grug.minecraft.grug.GrugRenderBounds;
import net.grug.minecraft.stationapi.block.GrugBlock;
import net.grug.minecraft.stationapi.block.GrugBoxRenderer;
import net.grug.minecraft.stationapi.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.BlockView;
import net.modificationstation.stationapi.api.client.StationRenderAPI;
import net.modificationstation.stationapi.api.client.texture.Sprite;
import net.modificationstation.stationapi.api.client.texture.SpriteAtlasTexture;
import net.modificationstation.stationapi.api.client.texture.atlas.Atlases;
import net.modificationstation.stationapi.api.client.texture.atlas.CustomAtlasProvider;

import org.lwjgl.opengl.GL11;

/**
 * Draws what a grug block entity's {@code render_frame()} drew, on top of the chunk geometry, once
 * per frame.
 *
 * <p>The block's own shape is baked into its chunk's geometry by {@code render()}, which is built
 * once per rebuild and does not change with the camera or between ticks. A part that turns to face
 * the player, as BuildCraft's travelling items do, cannot go there, so it is drawn here instead,
 * through StationAPI's block entity renderer, which is the same hook this version draws signs and
 * chests with. The hook gets the block's position relative to the camera, which is where the frame
 * pass's block-local draws start from. The block-as-item renderer would otherwise draw at full
 * brightness, so the frame pass reads the block's brightness itself and applies it to both the cube
 * and the sprite.
 *
 * <p>The stack itself is drawn the way the reference's {@code RenderPipe.doRenderItem} draws it: a
 * block as a small cube lifted a quarter of a block, anything else as one flat sprite lifted a
 * tenth and turned to face the camera, with the reference's copy count and scatter. Lighting is off
 * for the whole pass, as the reference turns it off around its item loop.
 *
 * <p>Excluded from coverage because the class carries {@link GrugGenerated}: it draws into the
 * game's renderer. What it draws is decided by core's {@code GrugItemDraw}, which is measured
 * there, and by the screenshot tests.
 */
@GrugGenerated(
        "draws during the game's frame, so it is coupled to the renderer rather than to grug")
public class GrugFrameRenderer extends BlockEntityRenderer {

    /** The atlas a block item drawn as a cube samples its faces from. */
    private static final String TERRAIN_ATLAS = "/terrain.png";

    /**
     * The six planes of the world's frustum, kept as the one array this version writes them into on
     * every frame, so a frame pass reads them without reading the matrices again. The game
     * initializes that array at the start of each world frame, in eye space, whose origin is the
     * dispatcher's camera position.
     */
    private static float[][] frustumPlanes = null;

    /** The world the cached block renderer belongs to, or null before the first frame. */
    private BlockView renderedWorld = null;

    /**
     * The renderer a block item is drawn with. It holds the world it reads block shapes from, so it
     * is rebuilt when the world changes rather than once per item drawn.
     */
    private BlockRenderManager blockItemRenderer = null;

    @Override
    public void render(BlockEntity blockEntity, double dx, double dy, double dz, float tickDelta) {
        if (!(blockEntity instanceof GrugBlockEntity)) return;

        GrugBlockEntity grugBlockEntity = (GrugBlockEntity) blockEntity;
        if (grugBlockEntity.world == null) return;

        Block block =
                Block.BLOCKS[
                        grugBlockEntity.world.getBlockId(
                                grugBlockEntity.x, grugBlockEntity.y, grugBlockEntity.z)];
        if (!(block instanceof GrugBlock) || !((GrugBlock) block).drawsCustomGeometry()) {
            return;
        }

        float yaw = cameraYaw(tickDelta);
        GrugFrameGeometry geometry;
        if (((GrugBlock) block).drawsFrameRenderBounds()) {
            // This renderer's own cull: the dispatcher's distance test was bypassed for this tile,
            // so the declared union is tested against the frame's frustum here, and a union that is
            // empty or out of view draws nothing.
            if (frustumPlanes == null) {
                frustumPlanes = Frustum.getInstance().frustum;
            }
            GrugRenderBounds.View view =
                    new GrugRenderBounds.View(
                            frustumPlanes,
                            BlockEntityRenderDispatcher.INSTANCE.cameraX,
                            BlockEntityRenderDispatcher.INSTANCE.cameraY,
                            BlockEntityRenderDispatcher.INSTANCE.cameraZ);
            geometry =
                    GrugBlockGeometry.drawFrame(
                            grugBlockEntity.getGrugEntityHandle(),
                            grugBlockEntity,
                            grugBlockEntity.getBoundsFnId(),
                            grugBlockEntity.getFrameRenderFnId(),
                            tickDelta,
                            yaw,
                            grugBlockEntity.x,
                            grugBlockEntity.y,
                            grugBlockEntity.z,
                            view);
        } else {
            geometry =
                    GrugBlockGeometry.drawFrame(
                            grugBlockEntity.getGrugEntityHandle(),
                            grugBlockEntity.getFrameRenderFnId(),
                            tickDelta,
                            yaw);
        }
        if (geometry.draws().isEmpty()) return;

        // The dispatcher colours a block entity with method_1782, which this mapping leaves under
        // its intermediary name. World.getBrightness is the integer light level instead, so using
        // it here overflows the 0..1 colour and draws the items full bright. The model path takes
        // the same value: one light read per frame, from the position the frame is drawn at, rather
        // than a per-block read that StationAPI answers from a static (#1695).
        float brightness =
                grugBlockEntity.world.method_1782(
                        grugBlockEntity.x, grugBlockEntity.y, grugBlockEntity.z);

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
                    drawModel(
                            (GrugModelDraw) draw,
                            dx,
                            dy,
                            dz,
                            grugBlockEntity.world,
                            block,
                            grugBlockEntity,
                            brightness);
                } else if (draw instanceof GrugItemDraw) {
                    GrugItemDraw item = (GrugItemDraw) draw;
                    drawItem(
                            grugBlockEntity.world,
                            item,
                            dx + item.x(),
                            dy + item.y(),
                            dz + item.z(),
                            yaw,
                            brightness);
                } else if (draw instanceof GrugLiquidDraw) {
                    drawLiquid((GrugLiquidDraw) draw, dx, dy, dz);
                } else if (draw instanceof GrugBoxDraw) {
                    drawBox(
                            (GrugBoxDraw) draw,
                            dx,
                            dy,
                            dz,
                            grugBlockEntity.world,
                            grugBlockEntity.x,
                            grugBlockEntity.y,
                            grugBlockEntity.z);
                }
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    /**
     * Draws one model at the block's camera-relative position, moved by the model's own offset,
     * which is the chain a reference's block entity renderer builds: the block's position, then the
     * part's offset, then the boxes.
     *
     * <p>The brightness is the frame's, read once from the world at the block's position, so the
     * model is drawn with the light of its own cell rather than with whatever a vanilla block
     * render left behind for the block-entity pass to read (#1695).
     */
    private static void drawModel(
            GrugModelDraw draw,
            double dx,
            double dy,
            double dz,
            BlockView world,
            Block block,
            GrugBlockEntity blockEntity,
            float brightness) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glTranslatef((float) draw.x(), (float) draw.y(), (float) draw.z());
        GrugModelRenderer.drawInFrame(
                world,
                block,
                blockEntity.x,
                blockEntity.y,
                blockEntity.z,
                brightness,
                draw.quads());
        GL11.glPopMatrix();
    }

    /**
     * The direction the camera looks in, interpolated between the previous tick and this one, as
     * the reference's render manager publishes it.
     *
     * <p>The player is the render view entity in first person, which is where every test draws
     * from. A frame with no player yet is drawn facing positive z rather than not at all, so a
     * sprite is never left at whatever rotation the last one used.
     */
    private static float cameraYaw(float tickDelta) {
        Minecraft minecraft = (Minecraft) FabricLoader.getInstance().getGameInstance();
        ClientPlayerEntity player = minecraft == null ? null : minecraft.player;
        if (player == null) return 0.0F;
        return player.prevYaw + (player.yaw - player.prevYaw) * tickDelta;
    }

    /**
     * Draws one stack at a camera-relative position, the way the reference's {@code doRenderItem}
     * draws a travelling item.
     */
    private void drawItem(
            BlockView world,
            GrugItemDraw draw,
            double x,
            double y,
            double z,
            float yaw,
            float brightness) {
        // A mod may name a block rather than its item, which this version's item lookup answers
        // with the block itself. Drawing its item form is what the name means here, so both are
        // accepted.
        Item item = null;
        Block block = null;
        if (draw.item() instanceof Item) {
            item = (Item) draw.item();
            // StationAPI gives items their own id space, so an item's id is not the id of the
            // block it places. A block item names its block directly.
            if (item instanceof net.minecraft.item.BlockItem) {
                block =
                        Block.BLOCKS[
                                ((net.grug.minecraft.stationapi.mixin.BlockItemMixin) item)
                                        .grug$blockId()];
            }
        } else if (draw.item() instanceof Block) {
            block = (Block) draw.item();
            item = Item.ITEMS[block.id];
        }
        if (item == null) return;

        int copies = draw.copies();
        if (copies == 0) return;

        ItemStack stack = new ItemStack(item.id, 1, draw.damage());
        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;

        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);

        if (block != null && GrugBoxRenderer.isFullItem(block)) {
            double lift = 0.25;
            double scale = GrugBoxRenderer.isFullSizeItemRenderType(block) ? 0.5 : 0.25;
            GL11.glTranslatef(0.0F, (float) lift, 0.0F);
            textures.bindTexture(textures.getTextureId(TERRAIN_ATLAS));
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
                GrugBoxRenderer.drawBlockAsItem(
                        blockItemRenderer(world), block, draw.damage(), brightness);
                GL11.glPopMatrix();
            }
        } else {
            double lift = 0.1;
            double scale = 0.5;
            int icon = stack.getTextureId();
            GL11.glColor3f(brightness, brightness, brightness);
            GL11.glTranslatef(0.0F, (float) lift, 0.0F);
            GL11.glScalef((float) scale, (float) scale, (float) scale);

            // StationAPI stitches the pack's sprites into one game atlas, so an item's texture
            // index is not a slot in a 256x256 items.png. Ask the same atlas the reference's item
            // entity renderer asks for the sprite the index names, rather than recomputing UVs
            // from the index.
            SpriteAtlasTexture atlas =
                    StationRenderAPI.getBakedModelManager().getAtlas(Atlases.GAME_ATLAS_TEXTURE);
            atlas.bindTexture();
            Sprite sprite =
                    atlas.getSprite(
                            ((CustomAtlasProvider) item).getAtlas().getTexture(icon).getId());
            float u0 = sprite.getMinU();
            float u1 = sprite.getMaxU();
            float v0 = sprite.getMinV();
            float v1 = sprite.getMaxV();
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
                Tessellator tessellator = Tessellator.INSTANCE;
                tessellator.startQuads();
                tessellator.normal(0.0F, 1.0F, 0.0F);
                tessellator.vertex(-0.5, -0.25, 0.0, u0, v1);
                tessellator.vertex(0.5, -0.25, 0.0, u1, v1);
                tessellator.vertex(0.5, 0.75, 0.0, u1, v0);
                tessellator.vertex(-0.5, 0.75, 0.0, u0, v0);
                tessellator.draw();
                GL11.glPopMatrix();
            }
        }

        GL11.glPopMatrix();
    }

    /** The block item renderer for {@code world}, rebuilding it when the world changed. */
    private BlockRenderManager blockItemRenderer(BlockView world) {
        if (blockItemRenderer == null || renderedWorld != world) {
            renderedWorld = world;
            blockItemRenderer = new BlockRenderManager(world);
        }
        return blockItemRenderer;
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
     */
    private static void drawBox(
            GrugBoxDraw draw,
            double dx,
            double dy,
            double dz,
            BlockView world,
            int bx,
            int by,
            int bz) {
        Integer texture = GrugModelRenderer.frameTexture(draw.texture());
        if (texture == null) return;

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

        int cellX = (int) Math.floor(bx + x1);
        int cellY = (int) Math.floor(by + y1);
        int cellZ = (int) Math.floor(bz + z1);

        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;
        Tessellator tessellator = Tessellator.INSTANCE;
        // The reference's renderer leaves the game's own cull state, which draws the outside of
        // its boxes. Stating it keeps a liquid drawn earlier in this pass, which turns culling off
        // so both sides of its column show, from changing which faces of this box survive.
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        textures.bindTexture(texture);
        // The face colour carries the brightness, because the frame pass has GL lighting off, as
        // the reference turns it off around its box renderer and lights every face itself.
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        tessellator.startQuads();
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
                    float brightness = world.method_1782(cellX + ix, cellY + iy, cellZ + iz);

                    // The reference's own coordinates for a cube: min 0 and max the cube's
                    // fraction on each axis, with the larger edge pulled in 0.01 of a texel.
                    double ux = frameU(fx, 0.01);
                    double uz = frameU(fz, 0.01);
                    double vy = frameV(fy, 0.01);
                    double vz = frameV(fz, 0.01);

                    tessellator.normal(0.0F, -1.0F, 0.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[0], brightness);
                    tessellator.vertex(lx, ly, hz, 0.0, vz);
                    tessellator.vertex(lx, ly, lz, 0.0, 0.0);
                    tessellator.vertex(hx, ly, lz, ux, 0.0);
                    tessellator.vertex(hx, ly, hz, ux, vz);

                    tessellator.normal(0.0F, 1.0F, 0.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[1], brightness);
                    tessellator.vertex(hx, hy, hz, ux, vz);
                    tessellator.vertex(hx, hy, lz, ux, 0.0);
                    tessellator.vertex(lx, hy, lz, 0.0, 0.0);
                    tessellator.vertex(lx, hy, hz, 0.0, vz);

                    tessellator.normal(0.0F, 0.0F, -1.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[2], brightness);
                    tessellator.vertex(lx, hy, lz, ux, 0.0);
                    tessellator.vertex(hx, hy, lz, 0.0, 0.0);
                    tessellator.vertex(hx, ly, lz, 0.0, vy);
                    tessellator.vertex(lx, ly, lz, ux, vy);

                    tessellator.normal(0.0F, 0.0F, 1.0F);
                    // The reference's west face reads the image along +x where the east face
                    // reads it along -x, so this tile is not mirrored.
                    shade(tessellator, GrugModelRenderer.SHADE[3], brightness);
                    tessellator.vertex(lx, hy, hz, 0.0, 0.0);
                    tessellator.vertex(lx, ly, hz, 0.0, vy);
                    tessellator.vertex(hx, ly, hz, ux, vy);
                    tessellator.vertex(hx, hy, hz, ux, 0.0);

                    tessellator.normal(-1.0F, 0.0F, 0.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[4], brightness);
                    tessellator.vertex(lx, hy, hz, uz, 0.0);
                    tessellator.vertex(lx, hy, lz, 0.0, 0.0);
                    tessellator.vertex(lx, ly, lz, 0.0, vy);
                    tessellator.vertex(lx, ly, hz, uz, vy);

                    tessellator.normal(1.0F, 0.0F, 0.0F);
                    shade(tessellator, GrugModelRenderer.SHADE[5], brightness);
                    tessellator.vertex(hx, ly, hz, 0.0, vy);
                    tessellator.vertex(hx, ly, lz, uz, vy);
                    tessellator.vertex(hx, hy, lz, uz, 0.0);
                    tessellator.vertex(hx, hy, hz, 0.0, 0.0);
                }
            }
        }
        tessellator.draw();
        GL11.glPopMatrix();
    }

    /** One face's colour: the game's shade for its side times the brightness of its cube. */
    private static void shade(Tessellator tessellator, float side, float brightness) {
        float colour = side * brightness;
        tessellator.color(colour, colour, colour);
    }

    /** A frame texture's u at {@code fraction} of its width, pulled in by {@code inset} texels. */
    private static double frameU(double fraction, double inset) {
        return (fraction * 16.0 - inset) / 16.0;
    }

    /** A frame texture's v at {@code fraction} of its height, see {@link #frameU}. */
    private static double frameV(double fraction, double inset) {
        return (fraction * 16.0 - inset) / 16.0;
    }

    /**
     * Draws the liquid a frame recorded as a box, with the still liquid's own terrain sprite, the
     * way the reference's {@code RenderEntityBlock} draws a tank's column: unlit, every face of the
     * box drawn, from the liquid's own texture rather than a texture the mod ships.
     *
     * <p>A liquid this version has no still block for, such as BuildCraft's oil, draws nothing
     * rather than a box in another liquid's colours.
     */
    private void drawLiquid(GrugLiquidDraw draw, double dx, double dy, double dz) {
        int index = stillTexture(draw.liquid());
        if (index < 0) return;

        // The block's texture index names a sprite in StationAPI's stitched terrain atlas, so the
        // box's corners take the sprite's own bounds rather than UVs computed from the index.
        SpriteAtlasTexture atlas =
                StationRenderAPI.getBakedModelManager().getAtlas(Atlases.GAME_ATLAS_TEXTURE);
        atlas.bindTexture();
        Sprite sprite = atlas.getSprite(Atlases.getTerrain().getTexture(index).getId());
        float u0 = sprite.getMinU();
        float u1 = sprite.getMaxU();
        float v0 = sprite.getMinV();
        float v1 = sprite.getMaxV();

        float x1 = (float) draw.x1();
        float y1 = (float) draw.y1();
        float z1 = (float) draw.z1();
        float x2 = (float) draw.x2();
        float y2 = (float) draw.y2();
        float z2 = (float) draw.z2();

        // RenderEntityBlock maps the box's own extent onto the sprite's sub-rectangle rather
        // than stretching the whole tile across it: a column 0.135 to 0.865 across shows the
        // sprite's columns 2.16 to 13.84, with 0.01 of a texel off the larger edge the way
        // RenderBlocks does, so every texel lands where the reference puts it.
        float spanU = u1 - u0;
        float spanV = v1 - v0;
        float uX1 = u0 + x1 * spanU;
        float uX2 = u0 + (x2 - 0.01F / 16.0F) * spanU;
        float uZ1 = u0 + z1 * spanU;
        float uZ2 = u0 + (z2 - 0.01F / 16.0F) * spanU;
        float vY1 = v0 + y1 * spanV;
        float vY2 = v0 + (y2 - 0.01F / 16.0F) * spanV;
        float vZ1 = v0 + z1 * spanV;
        float vZ2 = v0 + (z2 - 0.01F / 16.0F) * spanV;

        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        // The column is seen through the tank's own glass faces, so both sides of the box are
        // drawn, as the reference's own box renderer draws every face of its box.
        GL11.glDisable(GL11.GL_CULL_FACE);
        // RenderTank never turns blending on, so its column is opaque however transparent the
        // liquid's sprite is.
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        Tessellator tessellator = Tessellator.INSTANCE;
        tessellator.startQuads();

        // The six faces in RenderEntityBlock's own order and with its own corner and UV
        // mapping, including the faces that are mirrored against the world axes.
        tessellator.normal(0.0F, -1.0F, 0.0F);
        tessellator.vertex(x1, y1, z2, uX1, vZ2);
        tessellator.vertex(x1, y1, z1, uX1, vZ1);
        tessellator.vertex(x2, y1, z1, uX2, vZ1);
        tessellator.vertex(x2, y1, z2, uX2, vZ2);

        tessellator.normal(0.0F, 1.0F, 0.0F);
        tessellator.vertex(x2, y2, z2, uX2, vZ2);
        tessellator.vertex(x2, y2, z1, uX2, vZ1);
        tessellator.vertex(x1, y2, z1, uX1, vZ1);
        tessellator.vertex(x1, y2, z2, uX1, vZ2);

        tessellator.normal(0.0F, 0.0F, -1.0F);
        tessellator.vertex(x1, y2, z1, uX2, vY1);
        tessellator.vertex(x2, y2, z1, uX1, vY1);
        tessellator.vertex(x2, y1, z1, uX1, vY2);
        tessellator.vertex(x1, y1, z1, uX2, vY2);

        tessellator.normal(0.0F, 0.0F, 1.0F);
        tessellator.vertex(x1, y2, z2, uX1, vY1);
        tessellator.vertex(x1, y1, z2, uX1, vY2);
        tessellator.vertex(x2, y1, z2, uX2, vY2);
        tessellator.vertex(x2, y2, z2, uX2, vY1);

        tessellator.normal(-1.0F, 0.0F, 0.0F);
        tessellator.vertex(x1, y2, z2, uZ2, vY1);
        tessellator.vertex(x1, y2, z1, uZ1, vY1);
        tessellator.vertex(x1, y1, z1, uZ1, vY2);
        tessellator.vertex(x1, y1, z2, uZ2, vY2);

        tessellator.normal(1.0F, 0.0F, 0.0F);
        tessellator.vertex(x2, y1, z2, uZ1, vY2);
        tessellator.vertex(x2, y1, z1, uZ2, vY2);
        tessellator.vertex(x2, y2, z1, uZ2, vY1);
        tessellator.vertex(x2, y2, z2, uZ1, vY1);

        tessellator.draw();
        GL11.glPopMatrix();
    }

    /**
     * The terrain texture index of a still liquid, or -1 for a liquid this version does not have.
     * The still block is the source block, WATER and LAVA, whose texture is the still texture; the
     * flowing block's is the animation's next frame.
     */
    private static int stillTexture(String liquid) {
        if ("minecraft:water".equals(liquid)) return Block.WATER.textureId;
        if ("minecraft:lava".equals(liquid)) return Block.LAVA.textureId;
        return -1;
    }
}
