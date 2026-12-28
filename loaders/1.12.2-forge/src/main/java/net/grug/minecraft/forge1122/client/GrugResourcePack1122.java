package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugPngImage;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import javax.imageio.ImageIO;

/**
 * Serves the mods tree's {@code assets} to 1.12.2's resource manager (#3168): textures and models
 * as they are, blockstates rewritten to this version's format and the language files merged into
 * its {@code .lang} format.
 */
@GrugGenerated("serves the game's resource loading, which only a real client runs")
public final class GrugResourcePack1122 implements IResourcePack {

    private static final String DOMAIN = "grug";

    private final File modsDir;

    public GrugResourcePack1122(File modsDir) {
        this.modsDir = modsDir;
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        InputStream stream = open(location);
        if (stream == null) {
            throw new FileNotFoundException(location.toString());
        }
        return stream;
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        try (InputStream stream = open(location)) {
            return stream != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** The resource's contents, or null when no mod ships it. */
    private InputStream open(ResourceLocation location) throws IOException {
        String namespace = location.getNamespace();
        String path = location.getPath();
        if (DOMAIN.equals(namespace) && path.startsWith("lang/") && path.endsWith(".lang")) {
            String language = path.substring("lang/".length(), path.length() - ".lang".length());
            byte[] merged = GrugResourceIndex.mergeLang(modsDir, language);
            return merged == null ? null : new ByteArrayInputStream(merged);
        }
        File file =
                GrugResourceIndex.findDirectResource(modsDir, "assets/" + namespace + "/" + path);
        if (file == null || !file.isFile()) return null;
        if (path.startsWith("blockstates/")) {
            return new ByteArrayInputStream(GrugResourceIndex.legacyBlockstate(file));
        }
        if (path.startsWith("textures/block/") && path.endsWith(".png")) {
            byte[] squared = squared(file);
            if (squared != null) return new ByteArrayInputStream(squared);
        }
        return new FileInputStream(file);
    }

    /**
     * A still texture that is not square, stretched to a square, or null to serve the file as it
     * is. This version's block atlas refuses any other shape, and a model addresses a texture by
     * fractions of it, so the stretch leaves every face showing the same texels.
     */
    private static byte[] squared(File file) throws IOException {
        if (new File(file.getPath() + ".mcmeta").isFile()) return null;
        BufferedImage image = GrugPngImage.decode(file);
        if (image == null || image.getWidth() == image.getHeight()) return null;
        int side = Math.max(image.getWidth(), image.getHeight());
        BufferedImage square = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                square.setRGB(
                        x,
                        y,
                        image.getRGB(x * image.getWidth() / side, y * image.getHeight() / side));
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(square, "png", bytes);
        return bytes.toByteArray();
    }

    @Override
    public Set<String> getResourceDomains() {
        // Not a data-only namespace such as minecraft: the game would ask this pack for every
        // vanilla resource, and each ask looks through every mod, which slows a resource reload.
        Set<String> domains = new HashSet<>(GrugResourceIndex.findAssetNamespaces(modsDir));
        domains.add(DOMAIN);
        return domains;
    }

    @Override
    public <T extends IMetadataSection> T getPackMetadata(
            MetadataSerializer serializer, String section) {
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
}
