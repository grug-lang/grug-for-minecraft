package net.grug.minecraft.grug;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The filesystem half of the generated resource pack.
 *
 * <p>Lives in {@code net.grug.*} so Java tests can drive it against a scratch directory instead of
 * a running game; the loaders' {@code ResourcePack} classes are thin adapters over this.
 */
public final class GrugResourceIndex {
    private GrugResourceIndex() {}

    /** The first mod directory that has {@code baseDir/namespace/path}, or null. */
    public static File findResource(File modsDir, String baseDir, String namespace, String path) {
        File[] modDirs = modsDir.listFiles(File::isDirectory);
        if (modDirs == null) return null;
        for (File modDir : modDirs) {
            File file = new File(modDir, baseDir + "/" + namespace + "/" + path);
            if (file.exists()) return file;
        }
        return null;
    }

    /** The first mod directory that has {@code relativePath} directly, or null. */
    public static File findDirectResource(File modsDir, String relativePath) {
        File[] modDirs = modsDir.listFiles(File::isDirectory);
        if (modDirs == null) return null;
        for (File modDir : modDirs) {
            File file = new File(modDir, relativePath);
            if (file.exists()) return file;
        }
        return null;
    }

    /**
     * The file or directory a resource path names under a mod's {@code assets} tree, or null when
     * the path is not one.
     *
     * <p>A resource names its mod first, {@code buildcraft/assets/grug/textures/block/tube.png},
     * and the host joins it onto the mods directory, so the path is the containment rule: a {@code
     * ..} segment or a drive-relative name would leave the tree, and a symbolic link inside it can
     * leave too, so the resolved file has to stay under the named mod's {@code assets} directory. A
     * link that resolves into another mod's tree is refused as well, because the resource named its
     * own mod and a mod reads no file from another one. An absolute path inside that tree is the
     * same file as its relative spelling, which is what a unit test names a model by. A path that
     * names a file the mod does not ship still answers its file, so the caller can say that nothing
     * is there, while a path outside the tree answers null.
     */
    public static File assetsPath(File modsDir, String relativePath) {
        if (relativePath == null || relativePath.isEmpty()) return null;
        String path = relativePath.replace('\\', '/');
        // A drive-relative name such as C:mymod/assets/... is not joined onto the mods directory
        // at all: Windows resolves it against that drive's own current directory. A fully absolute
        // C:/... does reach the containment check, which is the same file as its relative spelling.
        if (path.length() >= 2
                && path.charAt(1) == ':'
                && Character.isLetter(path.charAt(0))
                && (path.length() == 2 || path.charAt(2) != '/')) {
            return null;
        }
        for (String segment : path.split("/")) {
            if (segment.equals("..")) return null;
        }
        int firstSlash = path.indexOf('/');
        if (firstSlash < 0) return null;
        try {
            File mods = modsDir.getCanonicalFile();
            File named = new File(path);
            File file = (named.isAbsolute() ? named : new File(mods, path)).getCanonicalFile();
            Path modsPath = mods.toPath();
            Path filePath = file.toPath();
            if (!filePath.startsWith(modsPath)) return null;
            Path relative = modsPath.relativize(filePath);
            if (relative.getNameCount() < 3 || !relative.getName(1).toString().equals("assets")) {
                return null;
            }
            // A relative name belongs to the mod it starts with, so a link that resolves into
            // another mod's tree is not the file the script named.
            if (!named.isAbsolute()
                    && !relative.getName(0).toString().equals(path.substring(0, firstSlash))) {
                return null;
            }
            return file;
        } catch (IOException e) {
            return null;
        }
    }

    /** Every namespace that has an {@code assets/} or {@code data/} directory under any mod. */
    public static Set<String> findNamespaces(File modsDir) {
        Set<String> namespaces = new HashSet<>();
        File[] modDirs = modsDir.listFiles(File::isDirectory);
        if (modDirs == null) return namespaces;
        for (File modDir : modDirs) {
            namespaces.addAll(namesUnder(new File(modDir, "assets")));
            namespaces.addAll(namesUnder(new File(modDir, "data")));
        }
        return namespaces;
    }

    /**
     * Every texture a model JSON under any mod's {@code assets/<namespace>/models} names, as {@code
     * namespace:path}, for a loader that has to stitch a model's textures itself. A {@code #key}
     * reference names no file, and a file that is not a model is left to whoever draws it to
     * report.
     */
    public static Set<String> modelTextures(File modsDir) {
        Set<String> textures = new HashSet<>();
        for (String namespace : findAssetNamespaces(modsDir)) {
            for (String path : findResources(modsDir, "assets", namespace, "models")) {
                File file = findResource(modsDir, "assets", namespace, path);
                if (path.endsWith(".json")) addTextures(file, textures);
            }
        }
        return textures;
    }

    private static void addTextures(File model, Set<String> textures) {
        try (Reader reader =
                new InputStreamReader(new FileInputStream(model), StandardCharsets.UTF_8)) {
            JsonElement named = JsonParser.parseReader(reader).getAsJsonObject().get("textures");
            if (named == null) return;
            for (Map.Entry<String, JsonElement> entry : named.getAsJsonObject().entrySet()) {
                String texture = entry.getValue().getAsString();
                if (texture.startsWith("#")) continue;
                textures.add(texture.indexOf(':') < 0 ? "minecraft:" + texture : texture);
            }
        } catch (IOException | RuntimeException notAModel) {
            // draw_model and the game's own model loading report a model they cannot read.
        }
    }

    /** Every namespace that has an {@code assets/} directory under any mod. */
    public static Set<String> findAssetNamespaces(File modsDir) {
        Set<String> namespaces = new HashSet<>();
        File[] modDirs = modsDir.listFiles(File::isDirectory);
        if (modDirs == null) return namespaces;
        for (File modDir : modDirs) {
            namespaces.addAll(namesUnder(new File(modDir, "assets")));
        }
        return namespaces;
    }

    private static Set<String> namesUnder(File parent) {
        Set<String> names = new HashSet<>();
        File[] dirs = parent.listFiles(File::isDirectory);
        if (dirs != null) {
            for (File dir : dirs) {
                names.add(dir.getName());
            }
        }
        return names;
    }

    /**
     * The paths, relative to {@code baseDir/namespace}, of every regular file under {@code
     * baseDir/namespace/path} in any mod.
     *
     * <p>A directory that cannot be walked aborts rather than being reported and skipped: the
     * caller is about to hand the game a list of what exists, and a list missing a directory it
     * could not read is one the game cannot tell from a directory that is not there.
     */
    public static List<String> findResources(
            File modsDir, String baseDir, String namespace, String path) {
        List<String> found = new ArrayList<>();
        File[] modDirs = modsDir.listFiles(File::isDirectory);
        if (modDirs == null) return found;
        for (File modDir : modDirs) {
            File targetDir = new File(modDir, baseDir + "/" + namespace + "/" + path);
            if (!isDirectory(targetDir)) continue;

            Path base = new File(modDir, baseDir + "/" + namespace).toPath();
            collectResources(base, targetDir, found);
        }
        return found;
    }

    /** Whether {@code file} is an existing directory. */
    @GrugGenerated("directory check")
    private static boolean isDirectory(File file) {
        return file.exists() && file.isDirectory();
    }

    /** Adds every regular file under {@code targetDir}, relative to {@code base}. */
    @GrugGenerated("resource walk: a directory that cannot be walked is not forceable")
    private static void collectResources(Path base, File targetDir, List<String> found) {
        try (Stream<Path> stream = Files.walk(targetDir.toPath())) {
            stream.filter(Files::isRegularFile)
                    .forEach(p -> found.add(base.relativize(p).toString().replace('\\', '/')));
        } catch (Exception e) {
            throw Grug.fatal("Failed to walk the resource directory " + targetDir, e);
        }
    }

    /**
     * A blockstate file in the format the mods tree ships, which is the game's since the
     * flattening, rewritten to the one before it: the variant with no properties is named {@code
     * normal} rather than the empty string, and a model is named from {@code models/block/}, so the
     * {@code block/} in front of its path goes. A file that is not JSON is reported and left as it
     * is, for the game to refuse.
     */
    public static byte[] legacyBlockstate(File file) {
        String text;
        try {
            text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw Grug.fatal("Failed to read the blockstate file " + file, e);
        }
        try {
            JsonElement json = JsonParser.parseString(text);
            JsonElement variants = json.getAsJsonObject().get("variants");
            if (variants != null && variants.getAsJsonObject().has("")) {
                JsonObject object = variants.getAsJsonObject();
                object.add("normal", object.remove(""));
            }
            legacyModelNames(json);
            return json.toString().getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            GrugModTreeDefect.report("Blockstate file '" + file + "' is not a blockstate: " + e);
            return text.getBytes(StandardCharsets.UTF_8);
        }
    }

    /** Takes {@code block/} off every model name in a blockstate, however deep it is. */
    private static void legacyModelNames(JsonElement json) {
        if (json.isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray()) {
                legacyModelNames(element);
            }
            return;
        }
        if (!json.isJsonObject()) return;

        JsonObject object = json.getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (entry.getKey().equals("model") && entry.getValue().isJsonPrimitive()) {
                String name = entry.getValue().getAsString();
                int path = name.indexOf(':') + 1;
                if (name.startsWith("block/", path)) {
                    entry.setValue(
                            new JsonPrimitive(name.substring(0, path) + name.substring(path + 6)));
                }
            } else {
                legacyModelNames(entry.getValue());
            }
        }
    }

    /**
     * Merges every mod's {@code <langName>.json} (or the lowercased variant) into one legacy {@code
     * .lang} byte stream, rewriting modern {@code block.}/{@code item.} keys. Returns null when no
     * mod ships the language.
     *
     * <p>A language file that cannot be read aborts rather than being skipped: the merge is the
     * only place a translation reaches the game, so dropping the file silently renames whatever it
     * named. A file that parses but gives a key a value that is not a string reports that one key
     * and merges the rest, because the offending key is the only thing the output loses.
     */
    public static byte[] mergeLang(File modsDir, String langName) {
        JsonObject json = new JsonObject();
        List<String> languages = new ArrayList<>();

        File[] modDirs = modsDir.listFiles(File::isDirectory);
        if (modDirs == null) return null;

        for (File modDir : modDirs) {
            File assetsDir = new File(modDir, "assets");
            File[] nsDirs = assetsDir.listFiles(File::isDirectory);
            if (nsDirs == null) continue;

            for (File nsDir : nsDirs) {
                File jsonFile = new File(nsDir, "lang/" + langName.toLowerCase() + ".json");
                if (!jsonFile.exists()) {
                    jsonFile = new File(nsDir, "lang/" + langName + ".json");
                }
                if (!jsonFile.exists()) continue;

                languages.add(jsonFile.getPath());
                mergeLangFile(jsonFile, json);
            }
        }

        if (languages.isEmpty()) return null;

        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue().getAsString();

            if (key.startsWith("block.")) {
                key = "tile." + key.substring(6);
                if (!key.endsWith(".name")) key += ".name";
            } else if (key.startsWith("item.")) {
                if (!key.endsWith(".name")) key += ".name";
            }

            out.append(key).append("=").append(value).append("\n");
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Reads one language file into {@code merged}.
     *
     * <p>Kept apart so the merge above reads as the loop it is, and so the failure path has one
     * message of its own to assert on.
     */
    private static void mergeLangFile(File jsonFile, JsonObject merged) {
        try (Reader reader =
                new InputStreamReader(new FileInputStream(jsonFile), StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                // The merge writes every value as text, so a value that is not a primitive has no
                // line to become. Report that one key and leave it out rather than renaming the
                // whole file's contents or crashing on a JSON shape the format does not use.
                if (!entry.getValue().isJsonPrimitive()) {
                    GrugModTreeDefect.report(
                            "Language file '"
                                    + jsonFile
                                    + "' gives '"
                                    + entry.getKey()
                                    + "' a value that is not a string.");
                    continue;
                }
                merged.add(entry.getKey(), entry.getValue());
            }
        } catch (Exception e) {
            throw Grug.fatal("Failed to read the language file " + jsonFile, e);
        }
    }
}
