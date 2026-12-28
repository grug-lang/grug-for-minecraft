package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Covers the filesystem half of the generated resource pack. */
class GrugResourceIndexTest {

    @TempDir Path mods;

    /**
     * Drains the fatal a malformed language file provokes, and the defects a language value
     * provokes. {@code Grug.fatal} remembers the first error per thread and rethrows it at the next
     * native call boundary, so leaving one set would fail the next test on this JVM that drives an
     * export function, for an unrelated reason.
     */
    @BeforeEach
    @AfterEach
    void drainPendingFatal() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
        try {
            GrugErrors.throwPendingFatal();
        } catch (IllegalStateException expected) {
            // The fatal the test provoked, cleared so it cannot outlive it.
        }
    }

    private void write(String relativePath, String content) throws IOException {
        Path path = mods.resolve(relativePath);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    @Test
    void findResourceReturnsTheFirstMatchingFile() throws IOException {
        write("mymod/assets/grug/models/block/foo.json", "{}");
        File found =
                GrugResourceIndex.findResource(
                        mods.toFile(), "assets", "grug", "models/block/foo.json");
        assertEquals(mods.resolve("mymod/assets/grug/models/block/foo.json").toFile(), found);
    }

    @Test
    void findResourceReturnsNullWhenMissing() {
        assertNull(GrugResourceIndex.findResource(mods.toFile(), "assets", "grug", "nope.json"));
    }

    @Test
    void findResourceReturnsNullForANonDirectory() {
        assertNull(
                GrugResourceIndex.findResource(
                        new File(mods.toFile(), "missing"), "assets", "grug", "x"));
    }

    @Test
    void findResourceScansPastAModWithoutTheFile() throws IOException {
        Files.createDirectories(mods.resolve("aamod"));
        write("zzmod/assets/grug/models/block/foo.json", "{}");
        File found =
                GrugResourceIndex.findResource(
                        mods.toFile(), "assets", "grug", "models/block/foo.json");
        assertEquals(mods.resolve("zzmod/assets/grug/models/block/foo.json").toFile(), found);
    }

    @Test
    void findDirectResourceLooksRelativeToTheModDirectory() throws IOException {
        write("mymod/assets/grug/lang/en_us.json", "{}");
        File found =
                GrugResourceIndex.findDirectResource(mods.toFile(), "assets/grug/lang/en_us.json");
        assertEquals(mods.resolve("mymod/assets/grug/lang/en_us.json").toFile(), found);
    }

    @Test
    void findDirectResourceReturnsNullWhenMissing() {
        assertNull(GrugResourceIndex.findDirectResource(mods.toFile(), "nope.txt"));
    }

    @Test
    void findDirectResourceScansPastAModWithoutTheFile() throws IOException {
        Files.createDirectories(mods.resolve("aamod"));
        write("zzmod/assets/grug/lang/en_us.json", "{}");
        File found =
                GrugResourceIndex.findDirectResource(mods.toFile(), "assets/grug/lang/en_us.json");
        assertEquals(mods.resolve("zzmod/assets/grug/lang/en_us.json").toFile(), found);
    }

    @Test
    void findDirectResourceReturnsNullForANonDirectory() {
        assertNull(GrugResourceIndex.findDirectResource(new File(mods.toFile(), "missing"), "x"));
    }

    @Test
    void findNamespacesIgnoresModsWithoutAssetsOrData() throws IOException {
        Files.createDirectories(mods.resolve("baremod"));
        assertTrue(GrugResourceIndex.findNamespaces(mods.toFile()).isEmpty());
    }

    @Test
    void findNamespacesCollectsFromBothAssetsAndData() throws IOException {
        write("assets_only/assets/grug/x.json", "{}");
        write("data_only/data/grug/x.json", "{}");
        Set<String> namespaces = GrugResourceIndex.findNamespaces(mods.toFile());
        assertTrue(namespaces.contains("grug"), namespaces.toString());
    }

    @Test
    void findResourcesSkipsAPathThatIsAFile() throws IOException {
        write("mymod/assets/grug/models", "not a directory");
        assertTrue(
                GrugResourceIndex.findResources(mods.toFile(), "assets", "grug", "models")
                        .isEmpty());
    }

    @Test
    void findResourcesScansEveryMod() throws IOException {
        write("aamod/assets/grug/models/a.json", "{}");
        write("zzmod/assets/grug/models/b.json", "{}");
        List<String> found =
                GrugResourceIndex.findResources(mods.toFile(), "assets", "grug", "models");
        assertTrue(found.contains("models/a.json"), found.toString());
        assertTrue(found.contains("models/b.json"), found.toString());
    }

    @Test
    void findResourcesReturnsEmptyForANonDirectory() {
        assertTrue(
                GrugResourceIndex.findResources(
                                new File(mods.toFile(), "missing"), "assets", "grug", "x")
                        .isEmpty());
    }

    @Test
    void findNamespacesCollectsAssetsAndData() throws IOException {
        write("mymod/assets/grug/lang/en_us.json", "{}");
        write("mymod/data/other/thing.json", "{}");
        Set<String> namespaces = GrugResourceIndex.findNamespaces(mods.toFile());
        assertTrue(namespaces.contains("grug"), namespaces.toString());
        assertTrue(namespaces.contains("other"), namespaces.toString());
    }

    @Test
    void findNamespacesIsEmptyWithoutModDirectories() {
        assertTrue(GrugResourceIndex.findNamespaces(mods.toFile()).isEmpty());
    }

    @Test
    void findResourcesListsRelativePaths() throws IOException {
        write("mymod/assets/grug/models/block/foo.json", "{}");
        write("mymod/assets/grug/models/block/sub/bar.json", "{}");
        List<String> found =
                GrugResourceIndex.findResources(mods.toFile(), "assets", "grug", "models/block");
        assertTrue(found.contains("models/block/foo.json"), found.toString());
        assertTrue(found.contains("models/block/sub/bar.json"), found.toString());
    }

    @Test
    void findResourcesReturnsEmptyWhenMissing() {
        assertTrue(
                GrugResourceIndex.findResources(mods.toFile(), "assets", "grug", "nope").isEmpty());
    }

    @Test
    void mergeLangRewritesAndMergesEveryMod() throws IOException {
        write(
                "onemod/assets/grug/lang/en_us.json",
                "{\"block.grug.foo\": \"Foo\", \"item.grug.bar\": \"Bar\"}");
        write("twomod/assets/grug/lang/en_us.json", "{\"tile.grug.baz.name\": \"Baz\"}");
        String merged =
                new String(
                        GrugResourceIndex.mergeLang(mods.toFile(), "en_us"),
                        StandardCharsets.UTF_8);
        assertTrue(merged.contains("tile.grug.foo.name=Foo"), merged);
        assertTrue(merged.contains("item.grug.bar.name=Bar"), merged);
        assertTrue(merged.contains("tile.grug.baz.name=Baz"), merged);
    }

    @Test
    void mergeLangFallsBackToTheExactFilename() throws IOException {
        write("mymod/assets/grug/lang/en_US.json", "{\"key\": \"Value\"}");
        String merged =
                new String(
                        GrugResourceIndex.mergeLang(mods.toFile(), "en_US"),
                        StandardCharsets.UTF_8);
        assertTrue(merged.contains("key=Value"), merged);
    }

    @Test
    void mergeLangReturnsNullWhenNoModShipsTheLanguage() {
        assertNull(GrugResourceIndex.mergeLang(mods.toFile(), "en_us"));
    }

    @Test
    void mergeLangFailsOnAMalformedFile() throws IOException {
        // Dropping the file would rename whatever it named, with nothing to say so.
        write("mymod/assets/grug/lang/en_us.json", "{ not json");

        IllegalStateException fatal =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugResourceIndex.mergeLang(mods.toFile(), "en_us"));
        assertTrue(
                fatal.getMessage().contains("Failed to read the language file"),
                fatal.getMessage());
    }

    @Test
    void mergeLangReportsAValueThatIsNotAStringAndKeepsTheRest() throws IOException {
        write(
                "mymod/assets/grug/lang/en_us.json",
                "{\"block.grug.foo\": \"Foo\", \"block.grug.bad\": {\"text\": \"Bad\"}}");

        String merged =
                new String(
                        GrugResourceIndex.mergeLang(mods.toFile(), "en_us"),
                        StandardCharsets.UTF_8);

        assertTrue(merged.contains("tile.grug.foo.name=Foo"), merged);
        assertFalse(merged.contains("bad"), merged);
        synchronized (GrugErrors.runtimeErrorQueue) {
            assertEquals(
                    1,
                    GrugErrors.runtimeErrorQueue.size(),
                    GrugErrors.runtimeErrorQueue.toString());
            assertTrue(
                    GrugErrors.runtimeErrorQueue.peek().contains("block.grug.bad"),
                    GrugErrors.runtimeErrorQueue.peek());
        }
    }

    @Test
    void mergeLangIgnoresAModWithoutAssets() throws IOException {
        Files.createDirectories(mods.resolve("nomoddir"));
        assertNull(GrugResourceIndex.mergeLang(mods.toFile(), "en_us"));
    }

    @Test
    void mergeLangReturnsNullForANonDirectory() {
        assertNull(GrugResourceIndex.mergeLang(new File(mods.toFile(), "missing"), "en_us"));
    }

    @Test
    void mergeLangIgnoresAnAssetsDirectoryWithNoNamespaces() throws IOException {
        Files.createDirectories(mods.resolve("mymod/assets"));
        assertNull(GrugResourceIndex.mergeLang(mods.toFile(), "en_us"));
    }

    @Test
    void mergeLangFailsOnAFileThatIsNotJson() throws IOException {
        write("mymod/assets/grug/lang/en_us.json", "not an object");

        assertThrows(
                IllegalStateException.class,
                () -> GrugResourceIndex.mergeLang(mods.toFile(), "en_us"));
    }

    @Test
    void mergeLangKeepsKeysThatAlreadyEndInName() throws IOException {
        write(
                "mymod/assets/grug/lang/en_us.json",
                "{\"block.grug.foo.name\": \"Foo\", \"item.grug.bar.name\": \"Bar\"}");
        String merged =
                new String(
                        GrugResourceIndex.mergeLang(mods.toFile(), "en_us"),
                        StandardCharsets.UTF_8);
        assertTrue(merged.contains("tile.grug.foo.name=Foo"), merged);
        assertTrue(merged.contains("item.grug.bar.name=Bar"), merged);
    }

    @Test
    void assetsPathAcceptsAFileUnderAModsAssetsTree() throws IOException {
        write("mymod/assets/grug/textures/block/tube.png", "png");

        assertEquals(
                mods.resolve("mymod/assets/grug/textures/block/tube.png").toFile(),
                GrugResourceIndex.assetsPath(
                        mods.toFile(), "mymod/assets/grug/textures/block/tube.png"),
                "a resource names its mod first, so its own path finds the file");
        assertEquals(
                mods.resolve("mymod/assets/grug/textures/block/tube.png").toFile(),
                GrugResourceIndex.assetsPath(
                        mods.toFile(), "mymod\\assets\\grug\\textures\\block\\tube.png"),
                "a backslash is a separator on the platforms that write it");
        assertEquals(
                mods.resolve("mymod/assets/grug/textures/block/tube.png").toFile(),
                GrugResourceIndex.assetsPath(
                        mods.toFile(),
                        mods.resolve("mymod/assets/grug/textures/block/tube.png").toString()),
                "a unit test names the same file by its absolute path");
    }

    @Test
    void assetsPathAnswersAFileTheModDoesNotShip() {
        // The caller still has to say that nothing is there, which is a different report from a
        // path outside the tree.
        assertEquals(
                mods.resolve("mymod/assets/grug/textures/block/absent.png").toFile(),
                GrugResourceIndex.assetsPath(
                        mods.toFile(), "mymod/assets/grug/textures/block/absent.png"));
    }

    @Test
    void assetsPathRefusesAPathThatLeavesTheTree() {
        assertNull(GrugResourceIndex.assetsPath(mods.toFile(), null), "no path is no file");
        assertNull(GrugResourceIndex.assetsPath(mods.toFile(), ""), "an empty path is no file");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "mymod/assets/../../secret.png"),
                "a .. segment leaves the tree");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "/mymod/assets/secret.png"),
                "an absolute path is not joined onto the mods directory");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "C:/mymod/assets/secret.png"),
                "an absolute drive path outside the mods directory is not joined onto it");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "C:mymod/assets/secret.png"),
                "a drive-relative path is resolved against that drive, not the mods directory");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "C:"),
                "a drive on its own names that drive's current directory, not a resource");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "mymod/secret.png"),
                "a path outside a mod's assets directory is not a resource");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "assets/secret.png"),
                "the mod directory comes first");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "assets"),
                "a path shorter than a mod and its assets directory is no resource");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "x"),
                "a one-character path names no resource");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "1:/mymod/assets/secret.png"),
                "a colon is only a drive letter after a letter");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "/tmp/elsewhere/secret.png"),
                "an absolute path outside the mods directory is no resource");
        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "mymod/assets/secret\u0000.png"),
                "a path the filesystem cannot resolve is no file");
    }

    @Test
    void assetsPathRefusesALinkThatPointsOutOfTheTree() throws IOException {
        Path secret = mods.resolve("secret.png");
        Files.writeString(secret, "png");
        Path link = mods.resolve("mymod/assets/grug/link.png");
        Files.createDirectories(link.getParent());
        Files.createSymbolicLink(link, secret);

        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "mymod/assets/grug/link.png"),
                "a link inside the tree that names a file outside it is no resource");
    }

    @Test
    void assetsPathRefusesALinkIntoAnotherModsTree() throws IOException {
        write("other/assets/grug/private.png", "png");
        Path link = mods.resolve("mymod/assets/grug/borrowed.png");
        Files.createDirectories(link.getParent());
        Files.createSymbolicLink(link, mods.resolve("other/assets/grug/private.png"));

        assertNull(
                GrugResourceIndex.assetsPath(mods.toFile(), "mymod/assets/grug/borrowed.png"),
                "a resource names its own mod, so a link into another mod's tree names no file");
        assertEquals(
                mods.resolve("other/assets/grug/private.png").toFile(),
                GrugResourceIndex.assetsPath(mods.toFile(), "other/assets/grug/private.png"),
                "the other mod still finds its own file by its own name");
    }

    @Test
    void findNamespacesReturnsEmptyForANonDirectory() {
        assertTrue(GrugResourceIndex.findNamespaces(new File(mods.toFile(), "missing")).isEmpty());
    }

    @Test
    void mergeLangSkipsALangDirectoryWithoutTheLanguage() throws IOException {
        Files.createDirectories(mods.resolve("mymod/assets/grug/lang"));
        write("zzmod/assets/grug/lang/en_us.json", "{\"key\": \"Value\"}");
        String merged =
                new String(
                        GrugResourceIndex.mergeLang(mods.toFile(), "en_us"),
                        StandardCharsets.UTF_8);
        assertTrue(merged.contains("key=Value"), merged);
    }

    private String legacy(String json) throws IOException {
        File file = mods.resolve("blockstate.json").toFile();
        Files.write(file.toPath(), json.getBytes(StandardCharsets.UTF_8));
        return new String(GrugResourceIndex.legacyBlockstate(file), StandardCharsets.UTF_8);
    }

    @Test
    void legacyBlockstateRenamesTheEmptyVariantAndItsModel() throws IOException {
        assertEquals(
                "{\"variants\":{\"normal\":{\"model\":\"grug:pipe\"}}}",
                legacy("{\"variants\":{\"\":{\"model\":\"grug:block/pipe\"}}}"));
    }

    @Test
    void legacyBlockstateReachesEveryModelAndLeavesOtherNames() throws IOException {
        assertEquals(
                "{\"variants\":{\"a=1\":[{\"model\":\"pipe\"},{\"model\":\"grug:custom/pipe\"}]},"
                        + "\"multipart\":[{\"apply\":{\"model\":{}}},1]}",
                legacy(
                        "{\"variants\":{\"a=1\":[{\"model\":\"block/pipe\"},"
                                + "{\"model\":\"grug:custom/pipe\"}]},"
                                + "\"multipart\":[{\"apply\":{\"model\":{}}},1]}"));
        assertEquals("{}", legacy("{}"));
    }

    @Test
    void legacyBlockstateReportsAFileThatIsNotOneAndKeepsIt() throws IOException {
        assertEquals("[1]", legacy("[1]"));
    }

    @Test
    void legacyBlockstateOfAMissingFileIsFatal() {
        assertThrows(
                RuntimeException.class,
                () -> GrugResourceIndex.legacyBlockstate(mods.resolve("absent").toFile()));
    }

    @Test
    void modelTexturesNamesEveryTextureAModelNames() throws IOException {
        Path models = Files.createDirectories(mods.resolve("a/assets/ns/models/block"));
        Files.write(
                models.resolve("part.json"),
                ("{\"textures\":{\"all\":\"ns:gui/part\",\"side\":\"blocks/stone\","
                                + "\"particle\":\"#all\"}}")
                        .getBytes(StandardCharsets.UTF_8));
        Files.write(models.resolve("bare.json"), "{}".getBytes(StandardCharsets.UTF_8));
        Files.write(models.resolve("broken.json"), "[".getBytes(StandardCharsets.UTF_8));
        Files.write(models.resolve("notes.txt"), "x".getBytes(StandardCharsets.UTF_8));

        assertEquals(
                new HashSet<>(Arrays.asList("ns:gui/part", "minecraft:blocks/stone")),
                GrugResourceIndex.modelTextures(mods.toFile()));
    }

    @Test
    void assetNamespacesLeavesOutADataOnlyNamespace() throws IOException {
        Files.createDirectories(mods.resolve("a/assets/ns"));
        Files.createDirectories(mods.resolve("a/data/minecraft"));

        assertEquals(
                Collections.singleton("ns"), GrugResourceIndex.findAssetNamespaces(mods.toFile()));
        assertEquals(
                Collections.emptySet(),
                GrugResourceIndex.findAssetNamespaces(mods.resolve("absent").toFile()));
    }
}
