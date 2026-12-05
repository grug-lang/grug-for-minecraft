package net.grug.minecraft.grug;

import java.util.regex.Pattern;

/**
 * The two per-world strings a mod keys its files on, decided in one place so every loader answers
 * the same way and so every arm is a unit test's to force: a dimension's key and a world's name.
 *
 * <p>A loader passes what its own game gives it, which is a numbered dimension on Alpha, 1.2.5 and
 * b1.7.3 and a resource location on 1.20.6, and this class turns that into the key {@link
 * net.grug.minecraft.core.ModLoaderAdapter#levelDimension} promises. Neither part of a resource
 * location may hold {@code ~} or {@code +}, so the encoding of a named dimension is injective: two
 * different dimensions never answer the same string. The name falls back to {@code world} when the
 * game holds none, so a call never throws and never answers an empty string.
 */
public final class GrugLevelKey {

    /**
     * The characters a resource location's namespace may hold, and its path's, which is the charset
     * {@code ResourceLocation.tryBuild} enforces on 1.20.6. Neither allows an uppercase letter, a
     * space or a {@code +}, and only the path allows {@code /}.
     */
    private static final Pattern NAMESPACE_CHARS = Pattern.compile("[a-z0-9_.-]+");

    private static final Pattern PATH_CHARS = Pattern.compile("[a-z0-9/._-]+");

    private GrugLevelKey() {}

    /**
     * The key of a dimension the game numbers: the three the game ships, and any other number a
     * provider reports, which is what Alpha, 1.2.5 and b1.7.3 report.
     */
    public static String ofNumber(int id) {
        if (id == 0) {
            return "overworld";
        }
        if (id == -1) {
            return "the_nether";
        }
        if (id == 1) {
            return "the_end";
        }
        return "dimension_" + id;
    }

    /**
     * The key of a dimension named by a resource location's parts, which is what 1.20.6 reports.
     * The namespace and the path are joined with {@code ~}, and the path's {@code /} becomes {@code
     * +}, so the pair is recoverable and two different dimensions never share a key.
     */
    public static String ofKey(String namespace, String path) {
        if ("minecraft".equals(namespace)
                && ("overworld".equals(path)
                        || "the_nether".equals(path)
                        || "the_end".equals(path))) {
            return path;
        }
        return "dimension_" + namespace + "~" + path.replace('/', '+');
    }

    /**
     * A dimension key taken apart again, in the form the loader's own game takes it: a number for
     * Alpha, 1.2.5 and b1.7.3, or a resource location's namespace and path for 1.20.6. A key the
     * game ships fills both forms, because the three names have a fixed number on the numbered
     * versions and a fixed location on 1.20.6. A number this game has no name for has no location,
     * and a location this game has no number for has no number.
     */
    public static final class Parsed {
        private final boolean numbered;
        private final int number;
        private final String namespace;
        private final String path;

        private Parsed(boolean numbered, int number, String namespace, String path) {
            this.numbered = numbered;
            this.number = number;
            this.namespace = namespace;
            this.path = path;
        }

        /** True when the key names a dimension the numbered versions can address. */
        public boolean numbered() {
            return numbered;
        }

        /** The number a numbered key names; only meaningful while {@link #numbered}. */
        public int number() {
            return number;
        }

        /** The resource location's namespace, or null when the key names no location. */
        public String namespace() {
            return namespace;
        }

        /** The resource location's path, or null when the key names no location. */
        public String path() {
            return path;
        }
    }

    /**
     * The key taken apart, or null when the string is no key at all. The numbered arm accepts any
     * integer spelling the game's own parser accepts after {@code dimension_}, a leading sign and
     * leading zeros included, so {@code dimension_00} and {@code dimension_-0} name the overworld
     * rather than being refused as a typo. A named form this class never writes is refused: an
     * empty namespace or path, a second {@code ~}, or a part that is not a charset a resource
     * location can hold (an uppercase letter, a space, a {@code +} in the namespace). A path's
     * {@code +} is the encoded {@code /} and is read as one, so {@code dimension_minecraft~a+b}
     * names the path {@code a/b}.
     */
    public static Parsed parse(String key) {
        if ("overworld".equals(key)) {
            return new Parsed(true, 0, "minecraft", "overworld");
        }
        if ("the_nether".equals(key)) {
            return new Parsed(true, -1, "minecraft", "the_nether");
        }
        if ("the_end".equals(key)) {
            return new Parsed(true, 1, "minecraft", "the_end");
        }
        if (key == null || !key.startsWith("dimension_")) {
            return null;
        }
        String rest = key.substring("dimension_".length());
        int tilde = rest.indexOf('~');
        if (tilde < 0) {
            try {
                return new Parsed(true, Integer.parseInt(rest), null, null);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        String namespace = rest.substring(0, tilde);
        String encodedPath = rest.substring(tilde + 1);
        // Neither part of a resource location may hold ~ or +, which is what makes ofKey
        // injective, so a key with a second ~ or an empty part is not one this class wrote. A part
        // outside a resource location's charset is the same kind of typo: no dimension this host
        // can name has it, and a false here would let a test read the typo as a missing dimension.
        if (namespace.isEmpty() || encodedPath.isEmpty() || encodedPath.indexOf('~') >= 0) {
            return null;
        }
        String path = encodedPath.replace('+', '/');
        if (!NAMESPACE_CHARS.matcher(namespace).matches() || !PATH_CHARS.matcher(path).matches()) {
            return null;
        }
        return new Parsed(false, 0, namespace, path);
    }

    /**
     * The level's name: the address the join this world came from dialled, else the name the game
     * gives the level, else {@code world} when the game holds no name at all.
     *
     * <p>A loader passes only the address of the join this world came from. A later join replaces
     * an earlier launch's address, and a loader whose version also starts singleplayer worlds
     * clears the record when one starts, so a world the join did not produce answers its own save's
     * name. Every arm is a unit test's to force, which no CI run can reach for a joined client on
     * its own.
     */
    public static String name(String address, String saveName) {
        if (address != null && !address.isEmpty()) {
            return address;
        }
        return saveName == null || saveName.isEmpty() ? "world" : saveName;
    }

    /**
     * The one address string of the host and port a join path passes separately, or empty when the
     * host is empty. The port is always written, defaulting to the game's own 25565 when a path
     * gives none, so the same server answers the same string on every path that dials it and a
     * player who types a bare hostname and one who types it with the port agree.
     */
    public static String address(String host, int port) {
        if (host == null || host.isEmpty()) {
            return "";
        }
        return host + ":" + (port > 0 ? port : 25565);
    }
}
