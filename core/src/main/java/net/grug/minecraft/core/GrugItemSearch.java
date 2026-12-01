package net.grug.minecraft.core;

import net.grug.minecraft.grug.GrugGenerated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reference JEI's search of the item list, apart from the game, so a unit test enters every arm
 * (#865). It follows {@code IngredientFilter}: the text is lower cased and split on {@code |} into
 * alternatives, each alternative is split into tokens that are a quoted run or a run of non-space
 * characters, a token that starts with {@code -} must not match, and an item is listed when it
 * matches every other token of at least one alternative. A token whose first character is one of
 * the reference's prefixes is searched in that prefix's own text: {@code @} in the item's mod
 * names, ids and aliases, {@code #} in its tooltip lines and {@code $} in its tag paths. The
 * reference's {@code ^} colour and {@code &} resource location prefixes are off by default there,
 * so they are no prefixes here: such a token is searched as its own text, as the reference does
 * with its search mode DISABLED. Any other token is searched in the item's name and, because the
 * reference's tooltip search is on by default, its tooltip text as a substring. The list's own
 * order is kept.
 */
public final class GrugItemSearch {
    private static final Pattern TOKEN = Pattern.compile("(-?\".*?(?:\"|$)|\\S+)");
    private static final Pattern SPACE = Pattern.compile("\\s");
    private static final Pattern MOD_NAME_SEPARATOR = Pattern.compile("(?=[A-Z_-])|\\s+");

    @GrugGenerated("utility class: never instantiated")
    private GrugItemSearch() {}

    /**
     * What the search reads of one item: the lower case text of its name, tooltip, tags and mods,
     * each one text so a substring search sees all of its parts, and empty when it has none. The
     * parts are drawn together by {@link #tooltipText}, {@link #tagText} and {@link #modText},
     * which are where the reference's cleaning rules live.
     */
    public interface Fields {
        /** The number of items. */
        int count();

        /** The item's display name, in lower case. */
        String name(int index);

        /** The item's tooltip lines, cleaned and in lower case, joined by newlines. */
        String tooltip(int index);

        /** The paths of the tags the item is in, in lower case, joined by newlines. */
        String tags(int index);

        /**
         * The item's mod names, mod ids, mod aliases and short mod names, in lower case, joined by
         * newlines.
         */
        String mods(int index);
    }

    /** The item text a token is searched in, which is the reference's prefix. */
    private enum Prefix {
        PLAIN,
        MOD,
        TOOLTIP,
        TAG
    }

    /** One token of an alternative: the text to find, and the item text it is searched in. */
    private static final class Token {
        final String text;
        final Prefix prefix;

        Token(String text, Prefix prefix) {
            this.text = text;
            this.prefix = prefix;
        }
    }

    /** The indexes of the items the text lists, in list order. */
    public static List<Integer> search(String text, Fields fields) {
        List<List<Token>> keep = new ArrayList<>();
        List<List<Token>> remove = new ArrayList<>();
        for (String alternative : text.toLowerCase(Locale.ROOT).split("\\|")) {
            List<Token> toSearch = new ArrayList<>();
            List<Token> toRemove = new ArrayList<>();
            Matcher matcher = TOKEN.matcher(alternative);
            while (matcher.find()) {
                String token = matcher.group(1);
                boolean negated = token.startsWith("-");
                if (negated) {
                    token = token.substring(1);
                }
                token = token.replace("\"", "");
                Token parsed = parse(token);
                if (parsed != null) {
                    (negated ? toRemove : toSearch).add(parsed);
                }
            }
            if (!toSearch.isEmpty()) {
                keep.add(toSearch);
                remove.add(toRemove);
            }
        }

        List<Integer> result = new ArrayList<>();
        for (int index = 0; index < fields.count(); index++) {
            if (keep.isEmpty() || listed(index, keep, remove, fields)) {
                result.add(index);
            }
        }
        return result;
    }

    /**
     * The reference's prefix parser: {@code @} is the mod, {@code #} the tooltip and {@code $} the
     * tags, {@code ^} and {@code &} are searched as their own text because their search mode is
     * DISABLED by default, and a lone prefix is no token at all.
     */
    private static Token parse(String token) {
        if (token.isEmpty()) {
            return null;
        }
        Prefix prefix;
        switch (token.charAt(0)) {
            case '@':
                prefix = Prefix.MOD;
                break;
            case '#':
                prefix = Prefix.TOOLTIP;
                break;
            case '$':
                prefix = Prefix.TAG;
                break;
            default:
                return new Token(token, Prefix.PLAIN);
        }
        if (token.length() == 1) {
            return null;
        }
        return new Token(token.substring(1), prefix);
    }

    private static boolean listed(
            int index, List<List<Token>> keep, List<List<Token>> remove, Fields fields) {
        for (int alternative = 0; alternative < keep.size(); alternative++) {
            if (all(index, keep.get(alternative), fields)
                    && !any(index, remove.get(alternative), fields)) {
                return true;
            }
        }
        return false;
    }

    private static boolean all(int index, List<Token> tokens, Fields fields) {
        for (Token token : tokens) {
            if (!matches(index, token, fields)) {
                return false;
            }
        }
        return true;
    }

    private static boolean any(int index, List<Token> tokens, Fields fields) {
        for (Token token : tokens) {
            if (matches(index, token, fields)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(int index, Token token, Fields fields) {
        switch (token.prefix) {
            case MOD:
                return fields.mods(index).contains(token.text);
            case TOOLTIP:
                return fields.tooltip(index).contains(token.text);
            case TAG:
                return fields.tags(index).contains(token.text);
            default:
                return fields.name(index).contains(token.text)
                        || fields.tooltip(index).contains(token.text);
        }
    }

    /**
     * The tooltip text a {@code #} search of one item sees, which is also part of a plain search:
     * each line without the game's formatting, in lower case, with the mod id, the mod name, the
     * item's display name and the resource location's path removed, and an empty line left out
     * ({@code ListElementInfo.getTooltipStrings}). A tooltip whose lines say only the item's own
     * name therefore matches nothing, while a sword's attack damage line or a goat horn's
     * instrument line does.
     */
    public static String tooltipText(
            List<String> lines, String name, String modId, String modName, String registryName) {
        String excludeModId = lower(modId);
        String excludeModName = lower(modName);
        String excludeName = lower(stripFormatting(name));
        String excludePath = lower(pathOf(registryName));
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            String cleaned = stripFormatting(line).toLowerCase(Locale.ROOT);
            cleaned = cleaned.replace(excludeModId, "");
            cleaned = cleaned.replace(excludeModName, "");
            cleaned = cleaned.replace(excludeName, "");
            cleaned = cleaned.replace(excludePath, "");
            if (cleaned.isEmpty()) {
                continue;
            }
            if (text.length() > 0) {
                text.append('\n');
            }
            text.append(cleaned);
        }
        return text.toString();
    }

    /**
     * The mod text an {@code @} search of one item sees: its mod name, the mod ids the item
     * answers, the aliases of those mod ids, and the short names of the mod name ({@code
     * ElementPrefixParser}), each in lower case with all its whitespace removed, so {@code
     * @justenoughitems} and {@code @jei} both find JEI's items and {@code @mc} finds vanilla's.
     */
    public static String modText(String modName, String modId) {
        List<String> names = new ArrayList<>();
        appendModText(names, modName);
        appendModText(names, modId);
        for (String alias : modAliases(modId)) {
            appendModText(names, alias);
        }
        for (String shortName : shortModNames(modName)) {
            appendModText(names, shortName);
        }
        return String.join("\n", names);
    }

    /**
     * The aliases the reference's {@code @} search reads for a mod id, which its plugins register
     * and which it searches while its SearchModAliases setting is on, as it is by default ({@code
     * IngredientFilterConfig.java:28-30}). Only the vanilla plugin registers one unconditionally,
     * {@code minecraft -> mc} ({@code VanillaPlugin.java:175}): the debug plugin's {@code jei ->
     * jei} is loaded only when the reference's debug mode asks for it, and {@code @jei} already
     * finds JEI's items through the mod name and id, so it is no alias here.
     */
    public static List<String> modAliases(String modId) {
        if ("minecraft".equals(modId)) {
            return Collections.singletonList("mc");
        }
        return Collections.emptyList();
    }

    private static void appendModText(List<String> names, String value) {
        if (value == null) {
            return;
        }
        String cleaned = SPACE.matcher(value.toLowerCase(Locale.ROOT)).replaceAll("");
        if (cleaned.isEmpty() || names.contains(cleaned)) {
            return;
        }
        names.add(cleaned);
    }

    /**
     * The short names of a mod name, which are its words' first one and first two letters run
     * together ({@code ElementPrefixParser.getShortModNames}): "Just Enough Items" gives "jei" and
     * "juenit". A one-word name has none, and neither has an empty one.
     */
    public static List<String> shortModNames(String modName) {
        List<String> names = new ArrayList<>();
        if (modName == null) {
            return names;
        }
        String[] words = MOD_NAME_SEPARATOR.split(modName);
        if (words.length <= 1) {
            return names;
        }
        names.add(combineFirstLetters(words, 1).toLowerCase(Locale.ROOT));
        names.add(combineFirstLetters(words, 2).toLowerCase(Locale.ROOT));
        return names;
    }

    private static String combineFirstLetters(String[] words, int count) {
        StringBuilder text = new StringBuilder();
        for (String word : words) {
            text.append(word, 0, Math.min(count, word.length()));
        }
        return text.toString();
    }

    /**
     * The tag text a {@code $} search of one item sees: the path of each tag, without its
     * namespace, in lower case and joined by newlines, which is what the reference searches ({@code
     * ListElementInfo.getTagStrings}).
     */
    public static String tagText(List<String> tagIds) {
        StringBuilder text = new StringBuilder();
        for (String tagId : tagIds) {
            String path = lower(pathOf(tagId));
            if (path.isEmpty()) {
                continue;
            }
            if (text.length() > 0) {
                text.append('\n');
            }
            text.append(path);
        }
        return text.toString();
    }

    /**
     * The mod id of an item from the name its loader gives it: the part before the colon of a
     * registry key, {@code minecraft} for Alpha's {@code vanilla} and for a name with no colon,
     * which is a version that predates registry keys.
     */
    public static String modIdOf(String registryName) {
        if (registryName == null) {
            return "minecraft";
        }
        int colon = registryName.indexOf(':');
        if (colon <= 0) {
            return "minecraft";
        }
        String namespace = registryName.substring(0, colon).toLowerCase(Locale.ROOT);
        return namespace.equals("vanilla") ? "minecraft" : namespace;
    }

    /** The path of a resource location: the part after the colon, or the whole name with none. */
    static String pathOf(String registryName) {
        if (registryName == null) {
            return "";
        }
        int colon = registryName.indexOf(':');
        return colon < 0 ? registryName : registryName.substring(colon + 1);
    }

    /** {@code text} without the {@code §} codes the game's own text may carry. */
    public static String stripFormatting(String text) {
        StringBuilder plain = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == 167) {
                index++;
                continue;
            }
            plain.append(character);
        }
        return plain.toString();
    }

    private static String lower(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }
}
