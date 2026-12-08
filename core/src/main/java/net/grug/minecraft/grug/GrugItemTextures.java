package net.grug.minecraft.grug;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * The texture an item's model draws its icon from, which is the model's {@code layer0} after its
 * {@code parent} chain (#3033).
 *
 * <p>An item whose model names a texture and an item that ships the texture under its own name are
 * two different answers, and only the second is a search. Two items whose models name the same
 * texture therefore draw the same icon, which is what lets them share one slot of the fixed item
 * grid the Alpha and Beta loaders have.
 *
 * <p>The walk is the block model's, without the faces: start at {@code grug:item/<name>}, merge
 * each model's {@code textures} with the child winning, and stop at a vanilla parent or at the end
 * of the chain. A missing model is an answer rather than a failure, because an item may ship only a
 * texture, and a model that cannot be read stops the run the way a broken block model does.
 */
public final class GrugItemTextures {

    @GrugGenerated("utility class: never instantiated")
    private GrugItemTextures() {}

    /**
     * The texture reference the item's model names, such as {@code grug:item/gear}, or null when
     * the item ships no model or its model names none.
     *
     * @param modsDir the grug mods directory the model is looked for in
     */
    public static String resolve(File modsDir, String itemName) {
        Map<String, String> textures = new HashMap<>();
        String current = "grug:item/" + itemName;

        for (int depth = 0; depth < GrugFaceTextures.MAX_DEPTH; depth++) {
            File file = GrugResourceIndex.findDirectResource(modsDir, modelPath(current));
            if (file == null) {
                return null;
            }

            JsonObject model = read(file, current);
            JsonElement texturesElement = model.get("textures");
            if (texturesElement != null) {
                if (!mergeTextures(itemName, texturesElement, textures)) return null;
            }

            JsonElement parentElement = model.get("parent");
            if (parentElement == null) break;
            if (!parentElement.isJsonPrimitive()
                    || !parentElement.getAsJsonPrimitive().isString()) {
                GrugModTreeDefect.report(
                        "Item '" + itemName + "' names a model 'parent' that is not a string.");
                return null;
            }
            String parent = parentElement.getAsString();
            if (parent.indexOf(':') < 0 || parent.startsWith("minecraft:")) {
                // A vanilla parent is not a file any mod ships, so the chain ends here, and the
                // textures gathered so far are what the model names.
                break;
            }
            current = parent;
        }

        return GrugFaceTextures.followKey(textures, "layer0");
    }

    /** The file a model id names. Every id the walk builds carries a namespace. */
    private static String modelPath(String modelId) {
        int colon = modelId.indexOf(':');
        return "assets/"
                + modelId.substring(0, colon)
                + "/models/"
                + modelId.substring(colon + 1)
                + ".json";
    }

    private static JsonObject read(File file, String modelId) {
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (Exception e) {
            throw Grug.fatal("Failed to read the model " + modelId + " at " + file, e);
        }
    }

    /**
     * Merges a model's {@code textures} into {@code into}, the child's entries winning, and answers
     * false for a value that is not a string.
     */
    private static boolean mergeTextures(
            String itemName, JsonElement texturesElement, Map<String, String> into) {
        if (!texturesElement.isJsonObject()) {
            GrugModTreeDefect.report(
                    "Item '" + itemName + "' has model 'textures' that is not an object.");
            return false;
        }
        for (Map.Entry<String, JsonElement> entry : texturesElement.getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                GrugModTreeDefect.report(
                        "Item '"
                                + itemName
                                + "' gives the model texture key '"
                                + entry.getKey()
                                + "' a value that is not a string.");
                return false;
            }
            into.putIfAbsent(entry.getKey(), value.getAsString());
        }
        return true;
    }
}
