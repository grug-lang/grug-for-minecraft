package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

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
        return new FileInputStream(file);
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
