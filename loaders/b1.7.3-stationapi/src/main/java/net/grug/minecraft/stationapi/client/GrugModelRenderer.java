package net.grug.minecraft.stationapi.client;

import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModels;
import net.grug.minecraft.grug.GrugPngImage;
import net.grug.minecraft.grug.GrugQuad;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.grug.minecraft.stationapi.block.GrugBlock;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.item.ItemStack;
import net.minecraft.world.BlockView;
import net.modificationstation.stationapi.api.item.BlockItemForm;

import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws the model faces a grug render pass recorded with draw_model, each from its own texture.
 *
 * <p>Beta draws every block from one terrain atlas, and a model's texture is a file of any size
 * addressed by its own texture coordinates, so the faces cannot come from the atlas. Each texture
 * is uploaded as a texture of its own instead, and a chunk compile switches to it for the faces
 * that use it: the Tessellator is flushed, the texture bound, the faces drawn and flushed, and the
 * binding put back. A chunk is compiled into a display list, which records the binds along with the
 * geometry, so the list draws the faces with their texture every frame. The binding is put back
 * with glPushAttrib and glPopAttrib rather than by binding the atlas by name, so whatever the
 * renderer had bound when it called the list is what the rest of the list draws with.
 *
 * <p>A face is lit by the game itself: the block's bounding box is set to the box the face covers,
 * {@code renderBlock} draws that box while TessellatorMixin records its corners instead of drawing
 * them, and each corner of the face takes the colour the game gave the same corner of the box's
 * face. That is Beta's smooth lighting, a light per corner from the blocks around it, when it is
 * on, and the flat light per face the game gives its own blocks otherwise, with no second lighting
 * rule to keep in step with the game's. A face the game would not draw for that box, or one that is
 * not an axis-aligned rectangle, has no recorded corners, and falls back to the light of the block
 * the face looks towards, scaled by the game's per-side shade.
 *
 * <p>Excluded from coverage because the class carries {@link GrugGenerated}: it draws into the
 * game's renderer. What it draws is core's {@code GrugModels}, which is measured there.
 */
@GrugGenerated("draws into a chunk compile and the item renderer, so it is coupled to the renderer")
public final class GrugModelRenderer {

    /** The game's own shade per side, from BlockRenderer: 0 down, 1 up, 2 north ... 5 east. */
    static final float[] SHADE = {0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F};

    /** The normal per side, for the item form, which the game lights with OpenGL. */
    private static final float[][] NORMAL = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    /** The offset to the neighbour per side, in x, y and z. */
    private static final int[][] OFFSET = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    /**
     * How far the block renderer pulls a block face's larger u and larger v in, as a fraction of
     * the texture: every face method there takes 0.01 of a terrain texel, which is 0.01 of a
     * model's 16 units, off both. Where a texel edge lands on a pixel's centre, that decides which
     * texel the pixel shows, so a model face lit as a block face is pulled in the same way. A
     * flat-lit face is drawn the way BuildCraft's engine renderer draws its ModelRenderer boxes,
     * which has no inset.
     */
    private static final double BLOCK_FACE_INSET = 0.01 / 16.0;

    /** How far apart a recorded corner and a face's corner may be and still be the same corner. */
    private static final double SAME_CORNER = 1.0E-5;

    /** Whether TessellatorMixin is recording corners for {@link #litCorners} right now. */
    public static boolean recordingFaces = false;

    /** x, y, z, red, green and blue of every corner recorded since recording began. */
    private static final List<double[]> RECORDED = new ArrayList<>();

    private static float recordedRed;
    private static float recordedGreen;
    private static float recordedBlue;

    /** Keeps the colour the block renderer sets for the corners after it. See TessellatorMixin. */
    public static void recordColor(float red, float green, float blue) {
        recordedRed = red;
        recordedGreen = green;
        recordedBlue = blue;
    }

    /** Keeps a corner the block renderer draws, with its colour. See TessellatorMixin. */
    public static void recordCorner(double x, double y, double z) {
        RECORDED.add(new double[] {x, y, z, recordedRed, recordedGreen, recordedBlue});
    }

    /** The texture each model texture path was uploaded as. */
    private static final Map<String, Integer> TEXTURES = new HashMap<>();

    /** The texture paths already reported missing, so a chunk rebuild does not report again. */
    private static final Set<String> REPORTED = new HashSet<>();

    private GrugModelRenderer() {}

    /**
     * Draws {@code quads} for the block at x, y and z into the chunk being compiled.
     *
     * <p>Called with the Tessellator begun and the chunk's offset set, and leaves it the same way,
     * so the blocks after this one carry on into the same display list.
     */
    public static void drawInWorld(
            BlockRenderManager renderer,
            BlockView world,
            Block block,
            int x,
            int y,
            int z,
            List<GrugQuad> quads) {
        if (quads.isEmpty()) return;

        boolean flat = block instanceof GrugBlock grugBlock && grugBlock.drawsFlatLighting();

        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;
        Tessellator tesselator = Tessellator.INSTANCE;
        tesselator.draw();
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT);

        for (Map.Entry<String, List<GrugQuad>> group : byTexture(quads).entrySet()) {
            Integer texture = texture(textures, group.getKey());
            if (texture == null) continue;

            textures.bindTexture(texture);
            tesselator.startQuads();
            for (GrugQuad quad : group.getValue()) {
                int side = quad.side();
                int nx = x + OFFSET[side][0];
                int ny = y + OFFSET[side][1];
                int nz = z + OFFSET[side][2];
                if (quad.cullSide() >= 0
                        && !block.isSideVisible(
                                world,
                                x + OFFSET[quad.cullSide()][0],
                                y + OFFSET[quad.cullSide()][1],
                                z + OFFSET[quad.cullSide()][2],
                                quad.cullSide())) {
                    continue;
                }
                float[][] lit = flat ? null : litCorners(renderer, block, x, y, z, quad);
                if (lit == null) {
                    float light =
                            flat
                                    ? block.getLuminance(world, x, y, z)
                                    : block.getLuminance(world, nx, ny, nz) * SHADE[side];
                    tesselator.color(light, light, light);
                }
                double maxU =
                        Math.max(Math.max(quad.u(0), quad.u(1)), Math.max(quad.u(2), quad.u(3)));
                double maxV =
                        Math.max(Math.max(quad.v(0), quad.v(1)), Math.max(quad.v(2), quad.v(3)));
                double inset = flat ? 0.0 : BLOCK_FACE_INSET;
                for (int corner = 0; corner < 4; corner++) {
                    if (lit != null) {
                        tesselator.color(lit[corner][0], lit[corner][1], lit[corner][2]);
                    }
                    tesselator.vertex(
                            x + quad.x(corner),
                            y + quad.y(corner),
                            z + quad.z(corner),
                            quad.u(corner) == maxU ? quad.u(corner) - inset : quad.u(corner),
                            quad.v(corner) == maxV ? quad.v(corner) - inset : quad.v(corner));
                }
            }
            tesselator.draw();
        }

        GL11.glPopAttrib();
        tesselator.startQuads();
    }

    /**
     * Draws {@code quads} at the camera-relative block origin the frame renderer was handed, with
     * the model's own offset already applied to the matrix, the way a reference's block entity
     * renderer draws its model boxes.
     *
     * <p>This is the per-frame half of {@link #drawInWorld}: the vertices stay beside the block
     * instead of at its place in the world, which is what keeps an edge that moves every tick on
     * the pixel the reference puts it on. Every face takes {@code brightness}, with no shade per
     * side, which is how a block that declared set_flat_lighting is drawn.
     *
     * <p>The brightness is the caller's, read once for the frame from the world at the block's
     * position, and never this block's {@code getLuminance}: StationAPI patches that to answer the
     * static a vanilla block render last left, which reads the light of some other block once the
     * frame pass reaches a block entity. A model drawn in the block-entity pass would otherwise be
     * brightened by whatever the vanilla pass rendered last (#1695).
     *
     * <p>Each face is submitted on its own, starting at the corner the game's box renderer starts
     * it at: see {@link GrugQuad#submittedCorner}. Two surfaces that cross at one depth are decided
     * by the triangles the rasteriser splits them into, so the split is that renderer's.
     */
    public static void drawInFrame(
            BlockView world,
            Block block,
            int x,
            int y,
            int z,
            float brightness,
            List<GrugQuad> quads) {
        if (quads.isEmpty()) return;

        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;
        Tessellator tesselator = Tessellator.INSTANCE;
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT);

        for (Map.Entry<String, List<GrugQuad>> group : byTexture(quads).entrySet()) {
            Integer texture = texture(textures, group.getKey());
            if (texture == null) continue;

            textures.bindTexture(texture);
            for (GrugQuad quad : group.getValue()) {
                if (quad.cullSide() >= 0
                        && !block.isSideVisible(
                                world,
                                x + OFFSET[quad.cullSide()][0],
                                y + OFFSET[quad.cullSide()][1],
                                z + OFFSET[quad.cullSide()][2],
                                quad.cullSide())) {
                    continue;
                }
                tesselator.startQuads();
                tesselator.color(brightness, brightness, brightness);
                for (int corner = 0; corner < 4; corner++) {
                    int submitted = quad.submittedCorner(corner);
                    tesselator.vertex(
                            quad.x(submitted),
                            quad.y(submitted),
                            quad.z(submitted),
                            quad.u(submitted),
                            quad.v(submitted));
                }
                tesselator.draw();
            }
        }

        GL11.glPopAttrib();
    }

    /**
     * The colour the game gives each corner of {@code quad}, as red, green and blue, or null when
     * the game draws no face with the same corners.
     *
     * <p>The block's bounding box is set to the quad's own box, which is flat along the quad's
     * normal, and {@code renderBlock} draws it while TessellatorMixin records. A flat box gives two
     * faces in the quad's plane, one each way, so the face is told apart by the way it winds: the
     * game winds every face counter-clockwise seen from outside, which makes its normal point the
     * way it faces. The bounding box goes back to a full cube before this returns, as
     * GrugBoxRenderer's does.
     */
    private static float[][] litCorners(
            BlockRenderManager renderer, Block block, int x, int y, int z, GrugQuad quad) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int corner = 0; corner < 4; corner++) {
            minX = Math.min(minX, quad.x(corner));
            minY = Math.min(minY, quad.y(corner));
            minZ = Math.min(minZ, quad.z(corner));
            maxX = Math.max(maxX, quad.x(corner));
            maxY = Math.max(maxY, quad.y(corner));
            maxZ = Math.max(maxZ, quad.z(corner));
        }

        RECORDED.clear();
        recordingFaces = true;
        try {
            block.setBoundingBox(
                    (float) minX,
                    (float) minY,
                    (float) minZ,
                    (float) maxX,
                    (float) maxY,
                    (float) maxZ);
            renderer.renderBlock(block, x, y, z);
        } finally {
            recordingFaces = false;
            block.setBoundingBox(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        int[] normal = OFFSET[quad.side()];
        for (int face = 0; face + 3 < RECORDED.size(); face += 4) {
            double[] a = RECORDED.get(face);
            double[] b = RECORDED.get(face + 1);
            double[] c = RECORDED.get(face + 2);
            // (b - a) x (c - b), the face's normal for a counter-clockwise winding.
            double nx = (b[1] - a[1]) * (c[2] - b[2]) - (b[2] - a[2]) * (c[1] - b[1]);
            double ny = (b[2] - a[2]) * (c[0] - b[0]) - (b[0] - a[0]) * (c[2] - b[2]);
            double nz = (b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0]);
            if (nx * normal[0] + ny * normal[1] + nz * normal[2] <= 0) continue;

            float[][] lit = new float[4][];
            for (int corner = 0; corner < 4; corner++) {
                lit[corner] =
                        recordedAt(
                                face, x + quad.x(corner), y + quad.y(corner), z + quad.z(corner));
                if (lit[corner] == null) return null;
            }
            return lit;
        }
        return null;
    }

    /**
     * The colour of the corner of the recorded face starting at {@code face} that is at x, y, z.
     */
    private static float[] recordedAt(int face, double x, double y, double z) {
        for (int i = face; i < face + 4; i++) {
            double[] corner = RECORDED.get(i);
            if (Math.abs(corner[0] - x) < SAME_CORNER
                    && Math.abs(corner[1] - y) < SAME_CORNER
                    && Math.abs(corner[2] - z) < SAME_CORNER) {
                return new float[] {(float) corner[3], (float) corner[4], (float) corner[5]};
            }
        }
        return null;
    }

    /**
     * Draws the box the block's bounding box is set to with no per-side shade, every face at the
     * light of the block's own position: the flat look BuildCraft's engine renderer has with GL
     * lighting off.
     *
     * <p>A face is still left out when a neighbour hides it, as {@code renderBlock} does, but its
     * brightness is never the neighbour's: the block is not opaque, so its own position holds real
     * light.
     */
    public static void renderFlat(
            BlockRenderManager renderer, BlockView world, Block block, int x, int y, int z) {
        float light = block.getLuminance(world, x, y, z);
        Tessellator.INSTANCE.color(light, light, light);
        if (block.isSideVisible(world, x, y - 1, z, 0)) {
            renderer.renderBottomFace(block, x, y, z, block.getTextureId(world, x, y, z, 0));
        }
        if (block.isSideVisible(world, x, y + 1, z, 1)) {
            renderer.renderTopFace(block, x, y, z, block.getTextureId(world, x, y, z, 1));
        }
        if (block.isSideVisible(world, x, y, z - 1, 2)) {
            renderer.renderEastFace(block, x, y, z, block.getTextureId(world, x, y, z, 2));
        }
        if (block.isSideVisible(world, x, y, z + 1, 3)) {
            renderer.renderWestFace(block, x, y, z, block.getTextureId(world, x, y, z, 3));
        }
        if (block.isSideVisible(world, x - 1, y, z, 4)) {
            renderer.renderNorthFace(block, x, y, z, block.getTextureId(world, x, y, z, 4));
        }
        if (block.isSideVisible(world, x + 1, y, z, 5)) {
            renderer.renderSouthFace(block, x, y, z, block.getTextureId(world, x, y, z, 5));
        }
    }

    /**
     * Draws a custom-rendered grug block's item form from its item model, and answers whether it
     * did. A block that does not draw its own geometry is drawn by the game as its cube, and so is
     * one whose item model cannot be drawn, which core has reported.
     */
    public static boolean drawItemForm(Block block) {
        List<GrugQuad> quads = itemQuads(block);
        if (quads == null) return false;

        drawAsItem(quads, ((GrugBlock) block).drawsFlatLighting());
        return true;
    }

    /**
     * Draws a custom-rendered grug block's item form into the GUI slot at {@code x} and {@code y},
     * turned the way this version turns a block item there, and answers whether it did.
     *
     * <p>StationAPI draws a block item itself, from the model its bake produced, and turns
     * fixed-function lighting off only for a model whose GUI light is front. The engine's item is
     * side lit, so the game shades each of its faces, where 2.2.14's {@code RenderEngine} turns
     * lighting off for the item and this port's other loaders do the same. Marking the model front
     * lit instead would make the game draw only its south quads on the ground, where a block item's
     * dropped form is drawn, so the item is drawn here instead. Drawing the quads also keeps each
     * face on its own texture file rather than an atlas sprite, as on every other loader. Every
     * other block keeps StationAPI's own draw, so its slot stays the one its reference image was
     * made for. See #386.
     *
     * <p>The transform is the one this version's item renderer applies to a block item, so the item
     * stands where its neighbours in a slot do. It reflects the model through the plane of the
     * screen, which is how a GUI slot shows the far side of a box, and back faces are therefore not
     * culled for it.
     */
    public static boolean drawItemFormInGui(Block block, int x, int y) {
        List<GrugQuad> quads = itemQuads(block);
        if (quads == null) return false;

        // A sprite item model is not a shape: the reference draws such an item as its own flat 16
        // by 16 icon, and the block item's transform would shear the plane into a parallelogram.
        // This comes before the flat-lighting test, so a sprite is drawn as its icon whether or not
        // the block asked for flat lighting, as the Ornithe renderers draw it.
        if (GrugModels.isSprite(quads)) {
            return drawSpriteInGui(quads, x, y);
        }

        if (!itemIsFlat(block)) return false;

        GL11.glPushMatrix();
        GL11.glTranslatef((float) (x - 2), (float) (y + 3), -3.0F);
        GL11.glScalef(10.0F, 10.0F, 10.0F);
        GL11.glTranslatef(1.0F, 0.5F, 1.0F);
        GL11.glScalef(1.0F, 1.0F, -1.0F);
        GL11.glRotatef(210.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        drawAsItem(quads, true);
        // The item renderer leaves culling on for whatever draws next.
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPopMatrix();
        return true;
    }

    /**
     * Draws every face of the sprite {@code quads} names as a full 16 by 16 icon at {@code x} and
     * {@code y}, the way this version's own flat item path draws a block item's icon, and answers
     * whether it found every texture to draw.
     *
     * <p>A whole-icon composite, such as the Land Mark's north and south planes, is more than one
     * face of the same icon, so each is drawn rather than only the first: a face after the first
     * would otherwise be missing from the slot. The faces are coplanar in the GUI, so the later one
     * lands on the earlier one and a translucent layer composes over what is under it.
     *
     * <p>The baker's corners run counter-clockwise seen from outside the face, so corner 0 is the
     * icon's top left, 1 its bottom left, 2 its bottom right and 3 its top right. Each corner keeps
     * its own u and v, so a face whose uv runs right to left or bottom to top is mirrored, as the
     * game draws it, rather than folded back on itself by a min and max.
     */
    private static boolean drawSpriteInGui(List<GrugQuad> quads, int x, int y) {
        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;
        int[] found = new int[quads.size()];
        for (int i = 0; i < quads.size(); i++) {
            Integer texture = texture(textures, quads.get(i).texturePath());
            if (texture == null) return false;
            found[i] = texture;
        }

        Tessellator tesselator = Tessellator.INSTANCE;
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT | GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        for (int i = 0; i < quads.size(); i++) {
            GrugQuad quad = quads.get(i);
            textures.bindTexture(found[i]);
            tesselator.startQuads();
            tesselator.vertex(x, y, 0.0, quad.u(0), quad.v(0));
            tesselator.vertex(x, y + 16, 0.0, quad.u(1), quad.v(1));
            tesselator.vertex(x + 16, y + 16, 0.0, quad.u(2), quad.v(2));
            tesselator.vertex(x + 16, y, 0.0, quad.u(3), quad.v(3));
            tesselator.draw();
        }
        GL11.glPopAttrib();
        // Every path of the game's own renderGuiItem ends with the depth test on, and a caller that
        // left it off must not have that leak past the icon this call drew.
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        return true;
    }

    /**
     * The quads of {@code block}'s item model, or null if it does not draw its own geometry or its
     * model cannot be drawn, which core has reported.
     */
    private static List<GrugQuad> itemQuads(Block block) {
        if (!(block instanceof GrugBlock)) return null;
        GrugBlock grugBlock = (GrugBlock) block;
        if (!grugBlock.drawsCustomGeometry()) return null;

        return GrugModels.itemModel(
                GrugCore.getAdapter().getGrugModsDirectory(),
                GrugDeclarations.blockDataByFileId.get(grugBlock.blockFileId).id);
    }

    /**
     * Whether {@code block} declares set_flat_lighting, which is what makes 2.2.14 draw its item
     * form with OpenGL lighting off.
     */
    private static boolean itemIsFlat(Block block) {
        return block instanceof GrugBlock && ((GrugBlock) block).drawsFlatLighting();
    }

    /**
     * Whether {@code stack} is the item form of a grug block that 2.2.14 draws with OpenGL lighting
     * off in every item render type.
     *
     * <p>2.2.14's {@code RenderEngine.render}, which its inventory, hand and ground drawing all go
     * through, turns lighting off for every item render type but a first-person map. This loader's
     * item renderer lights a side lit model from each face's normal as it flushes the quads, so the
     * mixins around that flush ask this before it and turn lighting off across it. The GUI slot is
     * drawn from the model directly by {@link #drawItemFormInGui} and does not ask.
     *
     * <p>The answer costs one type test and the block's own data lookup, so it stays out of the
     * model: it runs for every block item the hand and the ground draw, not only for the one the
     * rule is about today. A model that cannot be drawn is core's reported defect, and the game's
     * cube for it is then unlit here rather than shaded, which is the reference's look anyway.
     */
    public static boolean drawsUnlitItem(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof BlockItemForm)) return false;

        return itemIsFlat(((BlockItemForm) stack.getItem()).getBlock());
    }

    /**
     * Draws {@code quads} as an item, centred on the origin the way the game draws a block item.
     *
     * <p>A block that declared set_flat_lighting is drawn with OpenGL lighting off, every face at
     * texture brightness times the current GL colour, the way BuildCraft 2.2.14's engine renderer
     * draws with GL lighting disabled. Every other block is lit from each face's normal.
     */
    public static void drawAsItem(List<GrugQuad> quads, boolean flat) {
        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;
        Tessellator tesselator = Tessellator.INSTANCE;

        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT | GL11.GL_ENABLE_BIT);
        if (flat) {
            GL11.glDisable(GL11.GL_LIGHTING);
        }
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        for (Map.Entry<String, List<GrugQuad>> group : byTexture(quads).entrySet()) {
            Integer texture = texture(textures, group.getKey());
            if (texture == null) continue;

            textures.bindTexture(texture);
            for (GrugQuad quad : group.getValue()) {
                tesselator.startQuads();
                // A flat face carries neither a normal nor a colour of its own, so with lighting
                // off it takes the current GL colour as it is: white in the GUI, and the world's
                // brightness where the game darkens a held or dropped item through glColor.
                if (!flat) {
                    float[] normal = NORMAL[quad.side()];
                    tesselator.normal(normal[0], normal[1], normal[2]);
                }
                for (int corner = 0; corner < 4; corner++) {
                    tesselator.vertex(
                            quad.x(corner),
                            quad.y(corner),
                            quad.z(corner),
                            quad.u(corner),
                            quad.v(corner));
                }
                tesselator.draw();
            }
        }
        GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        GL11.glPopAttrib();
    }

    private static final net.grug.minecraft.core.GrugPendingUploads PENDING_UPLOADS =
            new net.grug.minecraft.core.GrugPendingUploads();

    /**
     * Uploads the textures a chunk compile created, for real. Called at the start of a frame,
     * outside every display list.
     */
    public static void flushPendingUploads() {
        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;
        for (String path : PENDING_UPLOADS.drain()) {
            Integer id = TEXTURES.get(path);
            BufferedImage image = read(path);
            if (id != null && image != null) {
                textures.load(image, id);
            }
        }
    }

    /**
     * Reads every model texture again into the texture it was uploaded as, so a hot reload of one
     * shows without the chunk being compiled again: the display list refers to the texture, not to
     * its pixels.
     */
    public static void reload() {
        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;
        for (Map.Entry<String, Integer> entry : TEXTURES.entrySet()) {
            BufferedImage image = read(entry.getKey());
            if (image != null) {
                textures.load(image, entry.getValue());
            }
        }
    }

    /** The quads grouped by texture, keeping the order each texture first appears in. */
    private static Map<String, List<GrugQuad>> byTexture(List<GrugQuad> quads) {
        Map<String, List<GrugQuad>> groups = new LinkedHashMap<>();
        for (GrugQuad quad : quads) {
            groups.computeIfAbsent(quad.texturePath(), path -> new java.util.ArrayList<>())
                    .add(quad);
        }
        return groups;
    }

    /**
     * The texture {@code path} was uploaded as, uploading it the first time, or null if no mod
     * ships it.
     */
    private static Integer texture(TextureManager textures, String path) {
        Integer texture = TEXTURES.get(path);
        if (texture != null) return texture;

        BufferedImage image = read(path);
        if (image == null) return null;

        texture = textures.load(image);
        TEXTURES.put(path, texture);
        // This runs inside a chunk compile, where the upload above is only recorded into that
        // display list (see GrugPendingUploads), so it is made again outside every list.
        PENDING_UPLOADS.add(path);
        return texture;
    }

    /**
     * The texture a frame draw's box is drawn with, uploading it the first time, or null when the
     * file cannot be read.
     *
     * <p>The path is the one {@code draw_box} was handed, which names the mod first, so it is
     * joined onto the mods directory rather than searched for among the mods as a model's own
     * texture is. A frame draws immediately, outside every display list, so the upload is made here
     * rather than queued like a chunk compile's.
     */
    public static Integer frameTexture(String path) {
        Integer cached = TEXTURES.get(path);
        if (cached != null) return cached;
        File file =
                GrugResourceIndex.assetsPath(GrugCore.getAdapter().getGrugModsDirectory(), path);
        if (file == null || !file.isFile()) {
            if (REPORTED.add(path)) {
                GrugModTreeDefect.report(
                        "The texture " + path + ", which no mod ships, was not drawn.");
            }
            return null;
        }
        BufferedImage image = read(file, path);
        if (image == null) return null;
        TextureManager textures =
                ((Minecraft) FabricLoader.getInstance().getGameInstance()).textureManager;
        Integer texture = textures.load(image);
        TEXTURES.put(path, texture);
        return texture;
    }

    /**
     * The image at {@code path} in the mods tree, or null once a missing one has been reported.
     *
     * <p>A model names a texture under its mod's assets directory and the first mod that ships it
     * is drawn. A frame's {@code draw_box} texture is named differently, its own mod first, and is
     * resolved by {@link GrugResourceIndex#assetsPath} so that it reads no other mod's file. A path
     * neither form resolves is a mod-tree defect: the faces would draw with whatever texture was
     * bound last, which is a picture nobody chose. It is reported once and the faces are left out.
     */
    private static BufferedImage read(String path) {
        File modsDir = GrugCore.getAdapter().getGrugModsDirectory();
        File file = GrugResourceIndex.findDirectResource(modsDir, path);
        if (file == null) {
            File resource = new File(modsDir, path);
            if (!resource.isFile()) {
                if (REPORTED.add(path)) {
                    GrugModTreeDefect.report(
                            "The texture " + path + ", which no mod ships, was not drawn.");
                }
                return null;
            }
            file = resource;
        }
        return read(file, path);
    }

    /**
     * The image in {@code file}, or null once a file the game cannot decode has been reported.
     *
     * <p>The header alone does not prove an image, so the whole PNG is decoded here. A failed
     * decode is a mod-tree defect like a missing file rather than an invariant that aborts the
     * frame, which is what a fatal here did to the client before.
     */
    private static BufferedImage read(File file, String path) {
        // The readability answer is kept per file, so a broken texture a frame asks about on every
        // tick is decoded once rather than once a frame.
        BufferedImage image = GrugPngImage.readable(file) ? GrugPngImage.decode(file) : null;
        if (image == null) {
            if (REPORTED.add(path)) {
                GrugModTreeDefect.report(
                        "The texture " + path + ", which the game cannot decode, was not drawn.");
            }
            return null;
        }
        return image;
    }
}
