package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The blocks the running test placed with {@code TestTickContext.place_temporary_block}, which the
 * runner puts back when the test ends. A test runs no code after a failed assertion, so a block it
 * meant to remove itself, outside the area the next room build clears, would stay in the world
 * (#3201).
 */
public final class GrugTemporaryBlocks {
    private static final class Replaced {
        private final double x;
        private final double y;
        private final double z;
        private final String blockName;

        private Replaced(double x, double y, double z, String blockName) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.blockName = blockName;
        }
    }

    private static final List<Replaced> replaced = new ArrayList<>();

    private GrugTemporaryBlocks() {}

    /** Places a block in the adapter's level, remembering the one it replaces. */
    public static void place(
            ModLoaderAdapter adapter, double x, double y, double z, String blockName) {
        Object level = adapter.getLevel();
        replaced.add(new Replaced(x, y, z, adapter.getBlock(level, x, y, z)));
        adapter.placeBlock(level, x, y, z, blockName);
    }

    /**
     * Puts the replaced blocks back, the last placement first, so a cell placed in twice ends with
     * what it held before the first. The level is asked for again, because a test that travelled
     * has left the one it placed in.
     */
    static void restore() {
        for (int i = replaced.size() - 1; i >= 0; i--) {
            Replaced block = replaced.get(i);
            ModLoaderAdapter adapter = GrugCore.getAdapter();
            adapter.placeBlock(adapter.getLevel(), block.x, block.y, block.z, block.blockName);
        }
        replaced.clear();
    }

    /** Drops what an abandoned run left, so it is never written into another world. */
    static void forget() {
        replaced.clear();
    }
}
