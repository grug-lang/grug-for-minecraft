package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.IMetadataSerializer;
import net.minecraft.util.ResourceLocation;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Set;

/**
 * Serves the grug mods tree's block and item textures to 1.7.10's stitched atlases (#3085).
 *
 * <p>1.7.10 stitches one block atlas and one item atlas from the names the blocks and items
 * register, and resolves each name through the resource packs of its domain. A grug block's
 * textures live in the mods tree under {@code assets/grug/textures/block} and {@code
 * assets/grug/textures/item}, singular, while the atlas asks for {@code textures/blocks} and {@code
 * textures/items}, plural, under the {@code grug} domain. This pack is the bridge: it declares the
 * {@code grug} domain and maps the plural atlas directory onto the singular mods directory,
 * resolving the file the same way a model texture is resolved, across every mod that ships one.
 *
 * <p>The atlas asks a name without a mip level first, then {@code .../mipmaps/<name>.<n>.png} for
 * each level. The mods tree ships no mipmaps, so those answer absent and the atlas logs and skips
 * them, exactly as it does for any mod without mipmaps.
 *
 * <p>A dedicated server never loads this: it is a client resource pack, installed by {@link
 * GrugClientSetup} only on a client, and it names no class a server lacks.
 */
@GrugGenerated("serves the game's stitched atlases, which only a real client builds")
public final class GrugResourcePack implements IResourcePack {

    /** The domain this pack serves, the one every grug texture and model is namespaced under. */
    public static final String DOMAIN = "grug";

    private static final String BLOCKS = "textures/blocks/";
    private static final String ITEMS = "textures/items/";
    private static final String MOD_BLOCKS = "assets/grug/textures/block/";
    private static final String MOD_ITEMS = "assets/grug/textures/item/";

    private final File modsDir;

    public GrugResourcePack(File modsDir) {
        this.modsDir = modsDir;
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) {
        File file = textureFile(location);
        if (file == null) {
            // FallbackResourceManager only asks for a stream after resourceExists answered true,
            // so this is a file that left the mods tree between the two calls. A bounded defect:
            // the atlas logs it and draws the missing icon rather than the launch failing.
            throw new RuntimeException(
                    "The grug texture " + location + " is no longer in the mods tree.");
        }
        try {
            return new FileInputStream(file);
        } catch (FileNotFoundException e) {
            throw new RuntimeException("The grug texture " + location + " could not be opened.", e);
        }
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return textureFile(location) != null;
    }

    @Override
    public Set<String> getResourceDomains() {
        return Collections.singleton(DOMAIN);
    }

    @Override
    public IMetadataSection getPackMetadata(
            IMetadataSerializer metadataSerializer, String metadataType) {
        // No pack.mcmeta: the mods tree ships no metadata section, so the atlas reads none.
        return null;
    }

    @Override
    public BufferedImage getPackImage() {
        return null;
    }

    @Override
    public String getPackName() {
        return "grug mods tree";
    }

    /**
     * The mods-tree file this location names, or null when it is not a grug block or item texture
     * the mods tree ships. The atlas's plural {@code textures/blocks} and {@code textures/items}
     * map onto the mods tree's singular {@code textures/block} and {@code textures/item}, and the
     * file is resolved across every mod that ships one, the way a model texture is.
     */
    private File textureFile(ResourceLocation location) {
        if (!DOMAIN.equals(location.getResourceDomain())) return null;
        String path = location.getResourcePath();
        String modsPath;
        if (path.startsWith(BLOCKS)) {
            modsPath = MOD_BLOCKS + path.substring(BLOCKS.length());
        } else if (path.startsWith(ITEMS)) {
            modsPath = MOD_ITEMS + path.substring(ITEMS.length());
        } else {
            // The mipmap levels and anything else the atlas asks for that is not a block or item
            // sprite: the mods tree ships none of them.
            return null;
        }
        return GrugResourceIndex.findDirectResource(modsDir, modsPath);
    }
}
