package net.grug.minecraft.ornithe.client;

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
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.block.GrugBoxRenderer;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;

import org.lwjgl.opengl.GL11;

/**
 * Draws what a grug block entity's {@code render_frame()} drew, on top of the chunk geometry, once
 * per frame.
 *
 * <p>The block's own shape is baked into its chunk's geometry by {@code render()}, which is built
 * once per rebuild and does not change with the camera or between ticks. A part that turns to face
 * the player, as BuildCraft's travelling items do, cannot go there, so it is drawn here instead,
 * through the same block entity renderer this version draws signs and chests with. The hook gets
 * the block's position relative to the camera, which is where the frame pass's block-local draws
 * start from. Beta's dispatcher sets the block's brightness as the colour rather than through the
 * lightmap, and the block-as-item renderer would otherwise leave it white, so the frame pass reads
 * the brightness itself and applies it to both the cube and the sprite.
 *
 * <p>The stack itself is drawn the way the reference's {@code RenderPipe.doRenderItem} draws it: a
 * block as a small cube lifted a quarter of a block, anything else as one flat sprite lifted a
 * tenth and turned to face the camera, with the reference's copy count and scatter. Lighting is off
 * for the whole pass, as the reference turns it off around its item loop. Alpha and Beta differ
 * only in how the game draws a block as an item, which {@link GrugBoxRenderer} answers for each of
 * them.
 *
 * <p>Excluded from coverage because the class carries {@link GrugGenerated}: it draws into the
 * game's renderer. What it draws is decided by core's {@code GrugItemDraw}, which is measured
 * there, and by the screenshot tests.
 */
@GrugGenerated(
        "draws during the game's frame, so it is coupled to the renderer rather than to grug")
public class GrugFrameRenderer extends BlockEntityRenderer {

    /** The atlas an item that is not a block draws its sprite from. */
    private static final String ITEMS_ATLAS = "/gui/items.png";

    /** The atlas a block that is not a cube draws its sprite from. */
    private static final String TERRAIN_ATLAS = "/terrain.png";

    /**
     * The six planes of the world's frustum, kept as the one array this version writes them into on
     * every frame, so a frame pass reads them without reading the matrices again. The game
     * initializes that array at the start of each world frame, in eye space, whose origin is the
     * dispatcher's camera position.
     */
    private static float[][] frustumPlanes = null;

    @Override
    public void render(BlockEntity blockEntity, double dx, double dy, double dz, float tickDelta) {
        if (!(blockEntity instanceof GrugBlockEntity)) return;

        GrugBlockEntity grugBlockEntity = (GrugBlockEntity) blockEntity;
        if (grugBlockEntity.world == null) return;

        // The dispatcher hands over the tile its render chunk collected when the section was last
        // meshed, which is not always the world's tile at that position: a block update replaces
        // the tile, and a saved-data packet that only writes the tile does not remesh the section.
        // The frame pass reads the world's tile, so a client still drawing the replaced one never
        // sees a value saved after the update. See #1093.
        BlockEntity current =
                grugBlockEntity.world.getBlockEntity(
                        grugBlockEntity.x, grugBlockEntity.y, grugBlockEntity.z);
        if (current instanceof GrugBlockEntity) {
            grugBlockEntity = (GrugBlockEntity) current;
        }

        Block block =
                Block.BY_ID[
                        grugBlockEntity.world.getBlock(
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

        GL11.glPushAttrib(
                GL11.GL_ENABLE_BIT
                        | GL11.GL_CURRENT_BIT
                        | GL11.GL_TEXTURE_BIT
                        | GL11.GL_LIGHTING_BIT
                        | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        try {
            float brightness =
                    grugBlockEntity.world.getBrightness(
                            grugBlockEntity.x, grugBlockEntity.y, grugBlockEntity.z);
            for (GrugFrameDraw draw : geometry.draws()) {
                if (draw instanceof GrugModelDraw) {
                    drawModel(
                            (GrugModelDraw) draw,
                            dx,
                            dy,
                            dz,
                            grugBlockEntity.world,
                            block,
                            grugBlockEntity);
                } else if (draw instanceof GrugItemDraw) {
                    GrugItemDraw item = (GrugItemDraw) draw;
                    drawItem(item, dx + item.x(), dy + item.y(), dz + item.z(), yaw, brightness);
                } else if (draw instanceof GrugFaceDraw) {
                    drawFace((GrugFaceDraw) draw, dx, dy, dz);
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

    /** Draws an icon or a line of text flat on a face, at full brightness. */
    private static void drawFace(GrugFaceDraw draw, double dx, double dy, double dz) {
        Minecraft minecraft = MinecraftInstance.get();
        double[] point = draw.point();
        GL11.glPushMatrix();
        GL11.glTranslatef(
                (float) (dx + point[0]), (float) (dy + point[1]), (float) (dz + point[2]));
        for (float[] turn : draw.turns()) {
            GL11.glRotatef(turn[0], turn[1], turn[2], turn[3]);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (draw.text() != null) {
            // The font's line is 8 pixels high and counts them downwards.
            float scale = (float) (draw.size() / 8.0);
            GL11.glScalef(scale, -scale, scale);
            minecraft.textRenderer.draw(
                    draw.text(),
                    -minecraft.textRenderer.getWidth(draw.text()) / 2,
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
                        ? Item.BY_ID[((Block) draw.item()).id]
                        : (Item) draw.item();
        if (item == null) return;
        float scale = (float) (draw.size() / 16.0);
        GL11.glScalef(scale, -scale, scale * 0.02F);
        GrugFaceIcon.draw(minecraft, new ItemStack(item.id, 1, draw.damage()), -8, -8);
    }

    /**
     * Draws one model at the block's camera-relative position, moved by the model's own offset,
     * which is the chain a reference's block entity renderer builds: the block's position, then the
     * part's offset, then the boxes.
     */
    private static void drawModel(
            GrugModelDraw draw,
            double dx,
            double dy,
            double dz,
            WorldView world,
            Block block,
            GrugBlockEntity blockEntity) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        GL11.glTranslatef((float) draw.x(), (float) draw.y(), (float) draw.z());
        GrugModelRenderer.drawInFrame(
                world, block, blockEntity.x, blockEntity.y, blockEntity.z, draw.quads());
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
        Minecraft minecraft = MinecraftInstance.get();
        Entity player = minecraft == null ? null : minecraft.player;
        if (player == null) return 0.0F;
        return player.lastYaw + (player.yaw - player.lastYaw) * tickDelta;
    }

    /**
     * Draws one stack at a camera-relative position, the way the reference's {@code doRenderItem}
     * draws a travelling item.
     */
    private void drawItem(
            GrugItemDraw draw, double x, double y, double z, float yaw, float brightness) {
        // A mod may name a block rather than its item, which this version's item lookup answers
        // with the block itself. Drawing its item form is what the name means here, so both are
        // accepted.
        Item item = null;
        Block block = null;
        if (draw.item() instanceof Item) {
            item = (Item) draw.item();
            block = item.id >= 0 && item.id < Block.BY_ID.length ? Block.BY_ID[item.id] : null;
        } else if (draw.item() instanceof Block) {
            block = (Block) draw.item();
            item = Item.BY_ID[block.id];
        }
        if (item == null) return;

        int copies = draw.copies();
        if (copies == 0) return;

        ItemStack stack = new ItemStack(item.id, 1, draw.damage());
        TextureManager textures = MinecraftInstance.get().textureManager;

        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);

        if (block != null && GrugBoxRenderer.isFullItem(block)) {
            double lift = 0.25;
            double scale = GrugBoxRenderer.isFullSizeItemRenderType(block) ? 0.5 : 0.25;
            GL11.glTranslatef(0.0F, (float) lift, 0.0F);
            textures.bind(textures.load(TERRAIN_ATLAS));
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
                GrugBoxRenderer.drawBlockAsItem(block, draw.damage(), brightness);
                GL11.glPopMatrix();
            }
        } else {
            double lift = 0.1;
            double scale = 0.5;
            int icon = stack.getSprite();
            GL11.glColor3f(brightness, brightness, brightness);
            GL11.glTranslatef(0.0F, (float) lift, 0.0F);
            GL11.glScalef((float) scale, (float) scale, (float) scale);
            // A grug icon lives on a sheet of its own, so the frame binds that sheet rather than
            // the atlas the sprite's index would otherwise be read from (#3035).
            int sheet = GrugSheets.itemSheet(stack.id);
            textures.bind(
                    sheet != 0
                            ? sheet
                            : textures.load(block != null ? TERRAIN_ATLAS : ITEMS_ATLAS));

            // The sprite index is a slot in a 16-column grid. A texture pack may scale every
            // sprite, so the tile size comes from the bound atlas rather than being 16 pixels:
            // one sixteenth of each axis, with the grid still 16 columns.
            int atlasWidth =
                    GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int atlasHeight =
                    GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            int tileWidth = atlasWidth / 16;
            int tileHeight = atlasHeight / 16;
            float u0 = (float) (icon % 16 * tileWidth) / atlasWidth;
            float u1 = (float) (icon % 16 * tileWidth + tileWidth) / atlasWidth;
            float v0 = (float) (icon / 16 * tileHeight) / atlasHeight;
            float v1 = (float) (icon / 16 * tileHeight + tileHeight) / atlasHeight;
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
                Tesselator tesselator = Tesselator.INSTANCE;
                tesselator.begin();
                tesselator.normal(0.0F, 1.0F, 0.0F);
                tesselator.vertex(-0.5, -0.25, 0.0, u0, v1);
                tesselator.vertex(0.5, -0.25, 0.0, u1, v1);
                tesselator.vertex(0.5, 0.75, 0.0, u1, v0);
                tesselator.vertex(-0.5, 0.75, 0.0, u0, v0);
                tesselator.end();
                GL11.glPopMatrix();
            }
        }

        GL11.glPopMatrix();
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
            World world,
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

        TextureManager textures = MinecraftInstance.get().textureManager;
        Tesselator tesselator = Tesselator.INSTANCE;
        // The reference's renderer leaves the game's own cull state, which draws the outside of
        // its boxes. Stating it keeps a liquid drawn earlier in this pass, which turns culling off
        // so both sides of its column show, from changing which faces of this box survive.
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        textures.bind(texture);
        // The face colour carries the brightness, because the frame pass has GL lighting off, as
        // the reference turns it off around its box renderer and lights every face itself.
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        tesselator.begin();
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
                    float brightness = world.getBrightness(cellX + ix, cellY + iy, cellZ + iz);

                    // The reference's own coordinates for a cube: min 0 and max the cube's
                    // fraction on each axis, with the larger edge pulled in 0.01 of a texel.
                    double ux = frameU(fx, 0.01);
                    double uz = frameU(fz, 0.01);
                    double vy = frameV(fy, 0.01);
                    double vz = frameV(fz, 0.01);

                    tesselator.normal(0.0F, -1.0F, 0.0F);
                    shade(tesselator, GrugModelRenderer.SHADE[0], brightness);
                    tesselator.vertex(lx, ly, hz, 0.0, vz);
                    tesselator.vertex(lx, ly, lz, 0.0, 0.0);
                    tesselator.vertex(hx, ly, lz, ux, 0.0);
                    tesselator.vertex(hx, ly, hz, ux, vz);

                    tesselator.normal(0.0F, 1.0F, 0.0F);
                    shade(tesselator, GrugModelRenderer.SHADE[1], brightness);
                    tesselator.vertex(hx, hy, hz, ux, vz);
                    tesselator.vertex(hx, hy, lz, ux, 0.0);
                    tesselator.vertex(lx, hy, lz, 0.0, 0.0);
                    tesselator.vertex(lx, hy, hz, 0.0, vz);

                    tesselator.normal(0.0F, 0.0F, -1.0F);
                    shade(tesselator, GrugModelRenderer.SHADE[2], brightness);
                    tesselator.vertex(lx, hy, lz, ux, 0.0);
                    tesselator.vertex(hx, hy, lz, 0.0, 0.0);
                    tesselator.vertex(hx, ly, lz, 0.0, vy);
                    tesselator.vertex(lx, ly, lz, ux, vy);

                    tesselator.normal(0.0F, 0.0F, 1.0F);
                    // The reference's west face reads the image along +x where the east face
                    // reads it along -x, so this tile is not mirrored.
                    shade(tesselator, GrugModelRenderer.SHADE[3], brightness);
                    tesselator.vertex(lx, hy, hz, 0.0, 0.0);
                    tesselator.vertex(lx, ly, hz, 0.0, vy);
                    tesselator.vertex(hx, ly, hz, ux, vy);
                    tesselator.vertex(hx, hy, hz, ux, 0.0);

                    tesselator.normal(-1.0F, 0.0F, 0.0F);
                    shade(tesselator, GrugModelRenderer.SHADE[4], brightness);
                    tesselator.vertex(lx, hy, hz, uz, 0.0);
                    tesselator.vertex(lx, hy, lz, 0.0, 0.0);
                    tesselator.vertex(lx, ly, lz, 0.0, vy);
                    tesselator.vertex(lx, ly, hz, uz, vy);

                    tesselator.normal(1.0F, 0.0F, 0.0F);
                    shade(tesselator, GrugModelRenderer.SHADE[5], brightness);
                    tesselator.vertex(hx, ly, hz, 0.0, vy);
                    tesselator.vertex(hx, ly, lz, uz, vy);
                    tesselator.vertex(hx, hy, lz, uz, 0.0);
                    tesselator.vertex(hx, hy, hz, 0.0, 0.0);
                }
            }
        }
        tesselator.end();
        GL11.glPopMatrix();
    }

    /** One face's colour: the game's shade for its side times the brightness of its cube. */
    private static void shade(Tesselator tesselator, float side, float brightness) {
        float colour = side * brightness;
        tesselator.color(colour, colour, colour);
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
    private static void drawLiquid(GrugLiquidDraw draw, double dx, double dy, double dz) {
        int sprite = stillSprite(draw.liquid());
        if (sprite < 0) return;

        TextureManager textures = MinecraftInstance.get().textureManager;
        textures.bind(textures.load(TERRAIN_ATLAS));

        // The sprite index is a slot in a 16-column grid, and a texture pack may scale every
        // sprite, so the tile size comes from the bound atlas rather than being 16 pixels.
        int atlasWidth = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int atlasHeight =
                GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        int tileWidth = atlasWidth / 16;
        int tileHeight = atlasHeight / 16;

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
        float u0 = (float) (sprite % 16 * tileWidth) / atlasWidth;
        float v0 = (float) (sprite / 16 * tileHeight) / atlasHeight;
        float du = (float) tileWidth / 16.0F / atlasWidth;
        float dv = (float) tileHeight / 16.0F / atlasHeight;
        float uX1 = u0 + x1 * 16.0F * du;
        float uX2 = u0 + (x2 * 16.0F - 0.01F) * du;
        float uZ1 = u0 + z1 * 16.0F * du;
        float uZ2 = u0 + (z2 * 16.0F - 0.01F) * du;
        float vY1 = v0 + y1 * 16.0F * dv;
        float vY2 = v0 + (y2 * 16.0F - 0.01F) * dv;
        float vZ1 = v0 + z1 * 16.0F * dv;
        float vZ2 = v0 + (z2 * 16.0F - 0.01F) * dv;

        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) dy, (float) dz);
        // The column is seen through the tank's own glass faces, so both sides of the box are
        // drawn, as the reference's own box renderer draws every face of its box.
        GL11.glDisable(GL11.GL_CULL_FACE);
        // RenderTank never turns blending on, so its column is opaque however transparent the
        // liquid's sprite is.
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        Tesselator tesselator = Tesselator.INSTANCE;
        tesselator.begin();

        // The six faces in RenderEntityBlock's own order and with its own corner and UV
        // mapping, including the faces that are mirrored against the world axes.
        tesselator.normal(0.0F, -1.0F, 0.0F);
        tesselator.vertex(x1, y1, z2, uX1, vZ2);
        tesselator.vertex(x1, y1, z1, uX1, vZ1);
        tesselator.vertex(x2, y1, z1, uX2, vZ1);
        tesselator.vertex(x2, y1, z2, uX2, vZ2);

        tesselator.normal(0.0F, 1.0F, 0.0F);
        tesselator.vertex(x2, y2, z2, uX2, vZ2);
        tesselator.vertex(x2, y2, z1, uX2, vZ1);
        tesselator.vertex(x1, y2, z1, uX1, vZ1);
        tesselator.vertex(x1, y2, z2, uX1, vZ2);

        tesselator.normal(0.0F, 0.0F, -1.0F);
        tesselator.vertex(x1, y2, z1, uX2, vY1);
        tesselator.vertex(x2, y2, z1, uX1, vY1);
        tesselator.vertex(x2, y1, z1, uX1, vY2);
        tesselator.vertex(x1, y1, z1, uX2, vY2);

        tesselator.normal(0.0F, 0.0F, 1.0F);
        tesselator.vertex(x1, y2, z2, uX1, vY1);
        tesselator.vertex(x1, y1, z2, uX1, vY2);
        tesselator.vertex(x2, y1, z2, uX2, vY2);
        tesselator.vertex(x2, y2, z2, uX2, vY1);

        tesselator.normal(-1.0F, 0.0F, 0.0F);
        tesselator.vertex(x1, y2, z2, uZ2, vY1);
        tesselator.vertex(x1, y2, z1, uZ1, vY1);
        tesselator.vertex(x1, y1, z1, uZ1, vY2);
        tesselator.vertex(x1, y1, z2, uZ2, vY2);

        tesselator.normal(1.0F, 0.0F, 0.0F);
        tesselator.vertex(x2, y1, z2, uZ1, vY2);
        tesselator.vertex(x2, y1, z1, uZ2, vY2);
        tesselator.vertex(x2, y2, z1, uZ2, vY1);
        tesselator.vertex(x2, y2, z2, uZ1, vY1);

        tesselator.end();
        GL11.glPopMatrix();
    }

    /**
     * The terrain sprite of a still liquid, or -1 for a liquid these versions do not have. The
     * still block is the source block, WATER and LAVA, whose sprite is the still texture; the
     * flowing block's sprite is the animation's next frame.
     */
    private static int stillSprite(String liquid) {
        if ("minecraft:water".equals(liquid)) return Block.WATER.sprite;
        if ("minecraft:lava".equals(liquid)) return Block.LAVA.sprite;
        return -1;
    }
}
