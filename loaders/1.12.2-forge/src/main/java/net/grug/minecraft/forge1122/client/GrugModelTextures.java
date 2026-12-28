package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugPngImage;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureUtil;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The textures a model names, each uploaded as a texture of its own the first time a frame draws it
 * (#3168). A model's texture is a file of any size addressed by its own coordinates, so its faces
 * cannot come from the block atlas. A frame draws outside every display list, so the upload is made
 * at once, unlike 1.7.10's chunk compile.
 */
@GrugGenerated("uploads to the game's GL context, which only a real client has")
public final class GrugModelTextures {

    /** The GL texture id of each texture path uploaded so far. */
    private static final Map<String, Integer> TEXTURES = new HashMap<String, Integer>();

    /** The texture paths already reported missing, so a frame does not report again. */
    private static final Set<String> REPORTED = new HashSet<String>();

    @GrugGenerated("utility class: never instantiated")
    private GrugModelTextures() {}

    /** Forgets every upload, so that a hot reloaded PNG is read again. */
    public static void clear() {
        for (int id : TEXTURES.values()) {
            GlStateManager.deleteTexture(id);
        }
        TEXTURES.clear();
        REPORTED.clear();
    }

    /** The GL texture id of {@code path}, or -1 once a missing or broken one has been reported. */
    static int texture(String path) {
        Integer cached = TEXTURES.get(path);
        if (cached != null) return cached;

        File modsDir = GrugCore.getAdapter().getGrugModsDirectory();
        File file = GrugResourceIndex.findDirectResource(modsDir, path);
        BufferedImage image = file == null ? null : GrugPngImage.decode(file);
        if (image == null) {
            if (REPORTED.add(path)) {
                GrugModTreeDefect.report(
                        "The texture "
                                + path
                                + ", which no mod ships or the game cannot decode, was not drawn.");
            }
            return -1;
        }
        int id = GlStateManager.generateTexture();
        TextureUtil.uploadTextureImageAllocate(id, image, false, false);
        TEXTURES.put(path, id);
        return id;
    }

    /** A frame's {@code draw_box} texture names its mod first, unlike a model's. */
    static int frameTexture(String path) {
        Integer cached = TEXTURES.get(path);
        if (cached != null) return cached;

        File file =
                GrugResourceIndex.assetsPath(GrugCore.getAdapter().getGrugModsDirectory(), path);
        BufferedImage image = file == null || !file.isFile() ? null : GrugPngImage.decode(file);
        if (image == null) {
            if (REPORTED.add(path)) {
                GrugModTreeDefect.report(
                        "The texture "
                                + path
                                + ", which no mod ships or the game cannot decode, was not drawn.");
            }
            return -1;
        }
        int id = GlStateManager.generateTexture();
        TextureUtil.uploadTextureImageAllocate(id, image, false, false);
        TEXTURES.put(path, id);
        return id;
    }
}
