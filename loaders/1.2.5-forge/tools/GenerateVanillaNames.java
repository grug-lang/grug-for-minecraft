import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Dumps the vanilla block and item names to ids, so the obfuscated 1.2.5 runtime can resolve a
 * resource name like {@code minecraft:chest} without reflecting on obfuscated field names.
 *
 * <p>This runs against the MCP-named dev classes, where the static fields still carry their human
 * names, and prints {@code B <normalised name> <block id>} and {@code I <normalised name> <item
 * id>} lines. The normalisation is {@link #key}, which the adapter's reader ({@code
 * GrugVanillaIds}) applies to the name a mod wrote as well.
 */
public final class GenerateVanillaNames {
    public static void main(String[] args) throws Exception {
        for (Field field : net.minecraft.src.Block.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers())) continue;
            if (!net.minecraft.src.Block.class.isAssignableFrom(field.getType())) continue;
            net.minecraft.src.Block block = (net.minecraft.src.Block) field.get(null);
            if (block == null) continue;
            System.out.println("B " + key(field.getName()) + " " + block.blockID);
        }

        for (Field field : net.minecraft.src.Item.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers())) continue;
            if (!net.minecraft.src.Item.class.isAssignableFrom(field.getType())) continue;
            net.minecraft.src.Item item = (net.minecraft.src.Item) field.get(null);
            if (item == null) continue;
            System.out.println("I " + key(field.getName()) + " " + item.shiftedIndex);
        }
    }

    /**
     * A canonical key that ignores word order, so {@code iron_ingot} and {@code ingotIron} both
     * become {@code ingotiron}. Splits camel case and underscores, lower-cases, folds the old
     * material words and then sorts: this game's MCP names call the iron tier {@code steel}, the
     * golden tier {@code gold} and the wooden family {@code wood}, so a modern {@code
     * iron_pickaxe}, {@code golden_apple} and {@code wooden_sword} have to match {@code
     * pickaxeSteel}, {@code appleGold} and {@code swordWood}.
     *
     * <p>This must stay the same rule as {@code GrugVanillaIds.key}, which reads this table back: a
     * key the two disagree on resolves to nothing at run time.
     */
    private static String key(String name) {
        String spaced = name.replaceAll("([a-z0-9])([A-Z])", "$1 $2");
        String[] tokens = spaced.toLowerCase().split("[\\s_]+");
        for (int i = 0; i < tokens.length; i++) {
            if (tokens[i].equals("steel")) {
                tokens[i] = "iron";
            } else if (tokens[i].equals("golden")) {
                tokens[i] = "gold";
            } else if (tokens[i].equals("wooden")) {
                tokens[i] = "wood";
            }
        }
        java.util.Arrays.sort(tokens);
        return String.join("", tokens);
    }

    private GenerateVanillaNames() {}
}
