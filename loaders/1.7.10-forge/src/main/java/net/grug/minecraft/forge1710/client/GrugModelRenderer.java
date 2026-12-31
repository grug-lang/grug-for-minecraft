package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugPendingUploads;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModels;
import net.grug.minecraft.grug.GrugPngImage;
import net.grug.minecraft.grug.GrugQuad;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.world.IBlockAccess;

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
 * Draws the model faces a grug render pass recorded with draw_model, each from its own texture
 * (#3085).
 *
 * <p>1.7.10 draws every block from one stitched atlas of 16x16 sprites, and a model's texture is a
 * file of any size addressed by its own texture coordinates, so the faces cannot come from the
 * atlas. Each texture is uploaded as a texture of its own with {@link TextureUtil} and bound with
 * {@code glBindTexture} for the faces that use it. A chunk compile switches to it mid-pass: the
 * Tessellator is flushed, the texture bound, the faces drawn and flushed, and the binding put back
 * with {@code glPushAttrib}/{@code glPopAttrib}, so the chunk's display list draws the faces with
 * their texture every frame.
 *
 * <p>1.7.10's {@code Tessellator.instance} is a static final, so there is no {@code FaceRecorder}
 * subclass to record the corners {@code renderStandardBlock} would light a face with, as 1.2.5 has.
 * A face is therefore lit the way the game lights a block face it cannot smooth-light: the game's
 * per-side shade times the mixed brightness of the block the face looks towards, and a flat-lit
 * face takes the block's own light with no shade. That is the same light a standard block face gets
 * with smooth lighting off, with no second rule to keep in step with the game's.
 *
 * <p>A texture first met inside a chunk compile only takes a name there, and is queued in {@link
 * GrugPendingUploads} to be uploaded at the start of a frame, outside every list, by {@link
 * #flushPendingUploads}. Uploading inside the compile would give every texture of it one name:
 * 1.7.10's {@link TextureUtil} deletes a name before it binds it, the delete runs at once while the
 * bind is only recorded, and the freed name is the next one the game hands out.
 *
 * <p>Excluded from coverage because the class carries {@link GrugGenerated}: it draws into the
 * game's renderer. What it draws is core's {@code GrugModels}, which is measured there.
 */
@GrugGenerated("draws into a chunk compile and the item renderer, so it is coupled to the renderer")
public final class GrugModelRenderer {

    /** The game's own shade per side, from RenderBlocks: 0 down, 1 up, 2 north ... 5 east. */
    static final float[] SHADE = {0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F};

    /** The normal per side, for the item form, which the game lights with OpenGL. */
    private static final float[][] NORMAL = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    /** The offset to the neighbour per side, in x, y and z. */
    private static final int[][] OFFSET = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    /** The rotation point of a model box, the block's centre, as drawInFrame's coordinates are. */
    private static final float ROTATION_POINT = 0.5F;

    /**
     * How far RenderBlocks pulls a block face's larger u and larger v in, as a fraction of the
     * texture: every face method there takes 0.01 of a terrain texel, which is 0.01 of a model's 16
     * units, off both. Where a texel edge lands on a pixel's centre, that decides which texel the
     * pixel shows, so a model face lit as a block face is pulled in the same way. A flat-lit face
     * is drawn the way the reference's engine renderer draws its model boxes, which has no inset.
     */
    private static final double BLOCK_FACE_INSET = 0.01 / 16.0;

    /** The texture each model or box texture path was uploaded as, by GL texture id. */
    private static final Map<String, Integer> TEXTURES = new HashMap<String, Integer>();

    /** The texture paths already reported missing, so a chunk rebuild does not report again. */
    private static final Set<String> REPORTED = new HashSet<String>();

    private static final GrugPendingUploads PENDING_UPLOADS = new GrugPendingUploads();

    @GrugGenerated("utility class: never instantiated")
    private GrugModelRenderer() {}

    /**
     * Draws {@code quads} for the block at x, y and z into the chunk being compiled.
     *
     * <p>Called with the chunk's Tessellator batch begun and the block atlas bound, and leaves it
     * the same way, so the blocks after this one carry on into the same display list.
     */
    public static void drawInWorld(
            IBlockAccess world, Block block, int x, int y, int z, List<GrugQuad> quads) {
        if (quads.isEmpty()) return;

        boolean flat = block instanceof GrugBlock && ((GrugBlock) block).drawsFlatLighting();
        Tessellator tessellator = Tessellator.instance;
        // Flush whatever the chunk compile has recorded so far, with the atlas still bound, before
        // binding a model texture over it.
        tessellator.draw();
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT);
        try {
            for (Map.Entry<String, List<GrugQuad>> group : byTexture(quads).entrySet()) {
                int id = texture(group.getKey());
                if (id < 0) continue;

                GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
                tessellator.startDrawingQuads();
                for (GrugQuad quad : group.getValue()) {
                    int side = quad.side();
                    int cull = quad.cullSide();
                    if (cull >= 0
                            && !block.shouldSideBeRendered(
                                    world,
                                    x + OFFSET[cull][0],
                                    y + OFFSET[cull][1],
                                    z + OFFSET[cull][2],
                                    cull)) {
                        continue;
                    }
                    if (quad.bright()) {
                        tessellator.setBrightness(FULL_BRIGHT);
                        colour(tessellator, quad, 1.0F);
                    } else if (flat) {
                        tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
                        colour(tessellator, quad, 1.0F);
                    } else {
                        tessellator.setBrightness(
                                block.getMixedBrightnessForBlock(
                                        world,
                                        x + OFFSET[side][0],
                                        y + OFFSET[side][1],
                                        z + OFFSET[side][2]));
                        colour(tessellator, quad, SHADE[side]);
                    }
                    double maxU =
                            Math.max(
                                    Math.max(quad.u(0), quad.u(1)), Math.max(quad.u(2), quad.u(3)));
                    double maxV =
                            Math.max(
                                    Math.max(quad.v(0), quad.v(1)), Math.max(quad.v(2), quad.v(3)));
                    double inset = flat ? 0.0 : BLOCK_FACE_INSET;
                    for (int corner = 0; corner < 4; corner++) {
                        tessellator.addVertexWithUV(
                                x + quad.x(corner),
                                y + quad.y(corner),
                                z + quad.z(corner),
                                quad.u(corner) == maxU ? quad.u(corner) - inset : quad.u(corner),
                                quad.v(corner) == maxV ? quad.v(corner) - inset : quad.v(corner));
                    }
                }
                tessellator.draw();
            }
        } finally {
            GL11.glPopAttrib();
        }
        // Put the batch back open for the blocks after this one, with the atlas bound again.
        tessellator.startDrawingQuads();
    }

    /** The brightness of a face that a full block light and sky light reach. */
    private static final int FULL_BRIGHT = 0xF000F0;

    private static void colour(Tessellator tessellator, GrugQuad quad, float light) {
        int tint = quad.tint();
        tessellator.setColorOpaque_F(
                light * ((tint >> 16 & 255) / 255.0F),
                light * ((tint >> 8 & 255) / 255.0F),
                light * ((tint & 255) / 255.0F));
    }

    /**
     * Draws {@code quads} at the camera-relative block origin the frame renderer was handed, with
     * the model's own offset already applied to the matrix.
     *
     * <p>This is the per-frame half of {@link #drawInWorld}: the vertices are submitted beside the
     * block instead of at its place in the world, which is what keeps an edge that moves every tick
     * on the pixel the reference puts it on. Every face takes the block's own light with no
     * per-side shade, which is how the reference's engine renderer draws a model with GL lighting
     * off.
     *
     * <p>Each face is submitted on its own, starting at the corner the reference's box renderer
     * starts it at: see {@link GrugQuad#submittedCorner}. The box is drawn around its own rotation
     * point, the block's centre, the way the reference translates to before drawing a box's
     * coordinates.
     */
    public static void drawInFrame(
            IBlockAccess world, Block block, int x, int y, int z, List<GrugQuad> quads) {
        if (quads.isEmpty()) return;

        Tessellator tessellator = Tessellator.instance;
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        GL11.glPushMatrix();
        GL11.glTranslatef(ROTATION_POINT, ROTATION_POINT, ROTATION_POINT);
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT);
        try {
            for (Map.Entry<String, List<GrugQuad>> group : byTexture(quads).entrySet()) {
                int id = texture(group.getKey());
                if (id < 0) continue;

                GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
                for (GrugQuad quad : group.getValue()) {
                    int cull = quad.cullSide();
                    if (cull >= 0
                            && !block.shouldSideBeRendered(
                                    world,
                                    x + OFFSET[cull][0],
                                    y + OFFSET[cull][1],
                                    z + OFFSET[cull][2],
                                    cull)) {
                        continue;
                    }
                    tessellator.startDrawingQuads();
                    tessellator.setBrightness(quad.bright() ? FULL_BRIGHT : brightness);
                    colour(tessellator, quad, 1.0F);
                    for (int corner = 0; corner < 4; corner++) {
                        int submitted = quad.submittedCorner(corner);
                        tessellator.addVertexWithUV(
                                quad.x(submitted) - ROTATION_POINT,
                                quad.y(submitted) - ROTATION_POINT,
                                quad.z(submitted) - ROTATION_POINT,
                                quad.u(submitted),
                                quad.v(submitted));
                    }
                    tessellator.draw();
                }
            }
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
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
     * The quads of {@code block}'s item model, or null if it does not draw its own geometry or its
     * model cannot be drawn, which core has reported.
     */
    static List<GrugQuad> itemQuads(Block block) {
        if (!(block instanceof GrugBlock)) return null;
        GrugBlock grugBlock = (GrugBlock) block;
        if (!grugBlock.drawsCustomGeometry()) return null;

        return GrugModels.itemModel(
                GrugCore.getAdapter().getGrugModsDirectory(),
                GrugDeclarations.blockDataByFileId.get(grugBlock.blockFileId).id);
    }

    /**
     * Whether {@code block}'s item form is a flat sprite, such as the Land Mark's 16 by 16 icon.
     * The game draws such an item as its own icon, so {@link GrugItemRenderer} stays out of its
     * way.
     */
    static boolean itemIsFlatSprite(Block block) {
        return GrugModels.isSprite(itemQuads(block));
    }

    /**
     * Draws {@code quads} as an item, centred on the origin the way the game draws a block item.
     *
     * <p>A block that declared set_flat_lighting is drawn with OpenGL lighting off, every face at
     * texture brightness times the current GL colour, the way the reference's engine renderer draws
     * with GL lighting disabled. Every other block is lit from each face's normal.
     */
    public static void drawAsItem(List<GrugQuad> quads, boolean flat) {
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT | GL11.GL_ENABLE_BIT);
        if (flat) {
            GL11.glDisable(GL11.GL_LIGHTING);
        }
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        Tessellator tessellator = Tessellator.instance;
        try {
            for (Map.Entry<String, List<GrugQuad>> group : byTexture(quads).entrySet()) {
                int id = texture(group.getKey());
                if (id < 0) continue;

                GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
                for (GrugQuad quad : group.getValue()) {
                    tessellator.startDrawingQuads();
                    // A flat face carries neither a normal nor a colour of its own, so with
                    // lighting
                    // off it takes the current GL colour as it is: white in the GUI, and the
                    // world's
                    // brightness where the game darkens a held or dropped item through glColor.
                    if (!flat) {
                        float[] normal = NORMAL[quad.side()];
                        tessellator.setNormal(normal[0], normal[1], normal[2]);
                    }
                    for (int corner = 0; corner < 4; corner++) {
                        tessellator.addVertexWithUV(
                                quad.x(corner),
                                quad.y(corner),
                                quad.z(corner),
                                quad.u(corner),
                                quad.v(corner));
                    }
                    tessellator.draw();
                }
            }
        } finally {
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            GL11.glPopAttrib();
        }
    }

    /**
     * Uploads the textures a chunk compile created, for real. Called at the start of a frame,
     * outside every display list.
     */
    public static void flushPendingUploads() {
        for (String path : PENDING_UPLOADS.drain()) {
            Integer id = TEXTURES.get(path);
            BufferedImage image = read(path);
            if (id != null && image != null) {
                TextureUtil.uploadTextureImageAllocate(id, image, false, false);
            }
        }
    }

    /**
     * Reads every model texture again into the texture it was uploaded as, so a hot reload of one
     * shows without the chunk being compiled again: the display list refers to the texture, not to
     * its pixels.
     */
    public static void reload() {
        for (Map.Entry<String, Integer> entry : TEXTURES.entrySet()) {
            BufferedImage image = read(entry.getKey());
            if (image != null) {
                TextureUtil.uploadTextureImageAllocate(entry.getValue(), image, false, false);
            }
        }
    }

    /** The quads grouped by texture, keeping the order each texture first appears in. */
    private static Map<String, List<GrugQuad>> byTexture(List<GrugQuad> quads) {
        Map<String, List<GrugQuad>> groups = new LinkedHashMap<String, List<GrugQuad>>();
        for (GrugQuad quad : quads) {
            List<GrugQuad> group = groups.get(quad.texturePath());
            if (group == null) {
                group = new ArrayList<GrugQuad>();
                groups.put(quad.texturePath(), group);
            }
            group.add(quad);
        }
        return groups;
    }

    /**
     * The GL texture id of {@code path}, or -1 when no mod ships it. The first call uploads it,
     * unless it runs inside a chunk compile, which only queues the upload.
     */
    private static int texture(String path) {
        Integer cached = TEXTURES.get(path);
        if (cached != null) return cached;

        BufferedImage image = read(path);
        if (image == null) return -1;

        int id = GL11.glGenTextures();
        TEXTURES.put(path, id);
        if (GL11.glGetInteger(GL11.GL_LIST_INDEX) == 0) {
            TextureUtil.uploadTextureImageAllocate(id, image, false, false);
        } else {
            PENDING_UPLOADS.add(path);
        }
        return id;
    }

    /**
     * The texture id a frame draw's box is drawn with, uploading it the first time, or -1 when the
     * file cannot be read.
     *
     * <p>The path is the one {@code draw_box} was handed, which names the mod first, so it is
     * resolved by {@link GrugResourceIndex#assetsPath} rather than searched for among the mods as a
     * model's own texture is. A frame draws immediately, outside every display list, so the upload
     * is made here rather than queued like a chunk compile's.
     */
    public static int frameTexture(String path) {
        Integer cached = TEXTURES.get(path);
        if (cached != null) return cached;
        File file =
                GrugResourceIndex.assetsPath(GrugCore.getAdapter().getGrugModsDirectory(), path);
        if (file == null || !file.isFile()) {
            if (REPORTED.add(path)) {
                GrugModTreeDefect.report(
                        "The texture " + path + ", which no mod ships, was not drawn.");
            }
            return -1;
        }
        BufferedImage image = read(file, path);
        if (image == null) return -1;
        int id = GL11.glGenTextures();
        TextureUtil.uploadTextureImageAllocate(id, image, false, false);
        TEXTURES.put(path, id);
        return id;
    }

    /**
     * A frame texture's u for a point at {@code fraction} of its width, pulled in by {@code inset}
     * texels the way the game's face methods pull in a face's larger edge.
     */
    public static double frameU(double fraction, double inset) {
        return fraction - inset / 16.0;
    }

    /** A frame texture's v for a point at {@code fraction} of its height, see {@link #frameU}. */
    public static double frameV(double fraction, double inset) {
        return fraction - inset / 16.0;
    }

    /**
     * The image at {@code path} in the mods tree, or null once a missing one has been reported.
     *
     * <p>A model names a texture under its namespace, {@code assets/grug/textures/block/foo.png},
     * and the first mod that ships it is drawn, so the path is searched for among the mods. A
     * frame's {@code draw_box} texture names its mod first and is resolved by {@link
     * #frameTexture}, but a path of either form that reaches here is joined onto the mods directory
     * as well, so a reload of a frame texture reads the same file. A path neither form resolves is
     * a mod-tree defect.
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
     * frame.
     */
    private static BufferedImage read(File file, String path) {
        BufferedImage image = GrugPngImage.decode(file);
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
