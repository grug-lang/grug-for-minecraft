package net.grug.minecraft.core;

/**
 * The sealed room the runner builds around the player before every test.
 *
 * <p>Why a room at all: the sky is not a reproducible light source. Its brightness moves with the
 * time of day, which a run reaches at a different tick every time, and the terrain and canopy above
 * a fixture shade it unevenly, so a world screenshot taken under it lands on different lighting
 * bands from run to run. Inside the room there is no sky light at all: the torches are the only
 * light, and block light does not change with the world clock. See #253.
 *
 * <p>The room is a hollow box of stone with a torch on every floor tile but the player's column, so
 * the light level is the same across the whole floor. The floor itself sits three blocks below the
 * player's feet and the player stands on a single block at their own level: a torch's smoke rises a
 * couple of blocks, and from a floor at the player's feet it would drift into a capture, while from
 * three blocks down it stays out of frame and its light still reaches the fixture around the block
 * the player stands on.
 *
 * <p>The whole box the room occupies is cleared to air first, so whatever terrain, leaves or
 * earlier fixtures were there do not block the torch light or show in a capture. That is the inside
 * plus the one-block ring the shell is built in: the shell replaces a ring column from the bottom
 * up, so a plant standing on one would otherwise see the block under it replaced first and drop as
 * an item the player can pick up. It is all cleared top down, so a plant goes before the block it
 * stands on, and so does one on the ceiling layer. The walls reach below the floor, so no sky light
 * leaks in under them.
 *
 * <p>It is built before every test with {@link #DEFAULT_RADIUS}, and again whenever a test asks for
 * a different one through {@code TestTickContext.set_box_radius}, because a fixture that reaches
 * further than the default room needs a bigger one around it.
 *
 * <p>The build clears the whole test area, {@link #AREA_RADIUS} blocks around the player and {@link
 * #AREA_TOP} above their feet, which covers the bands the tests build their fixtures in, and the
 * room's own box wherever that reaches past the area. That is what lets every test start from the
 * same empty world instead of from what an earlier test, or an earlier suite pass, left behind. See
 * #254. The mobs standing in that area go with it, silently, because the clearing takes the ground
 * out from under them: one that falls or suffocates on a later tick dies there and drops its loot
 * onto the room's floor, long after the sweep that ran while it was still alive (#1752).
 *
 * <p>The one block a caller may ask to keep is the one at the player's feet, which is where a
 * non-full floor such as a slab sits. Only the b1.7.3-ornithe server asks, and only for a block
 * whose collision shape the hold reads, so every other loader clears that block exactly as before
 * (#1102).
 */
public final class GrugTestBox {
    /**
     * The room's half-size in blocks. The default is a 7x7x7 room, small enough that rebuilding it
     * before every test is cheap and that a test's fixture at one of the usual offsets lands
     * outside it.
     */
    public static final int DEFAULT_RADIUS = 3;

    /**
     * The test area's half-size in blocks. Every fixture the suite builds is within this of the
     * player, so clearing the area removes what an earlier test left and no test has to compensate.
     */
    private static final int AREA_RADIUS = 16;

    /**
     * How far above the player's feet the test area reaches: the top band's fixtures are at +50,
     * and an item dropped on one of them rests a fraction of a block above it, so the top has to
     * clear the fixture's own block, not just the band.
     */
    private static final int AREA_TOP = 56;

    /** How far below the player's feet the torch floor sits, in blocks. */
    private static final int TORCH_FLOOR_DEPTH = 4;

    private GrugTestBox() {}

    /**
     * Builds the room, centred on the player's feet.
     *
     * <p>The feet, rather than the eye, are the anchor: the block the player stands on goes in the
     * block under them, so the player does not move when it replaces the ground they were standing
     * on. A caller that knows only the eye height has to subtract it first, which is what each
     * adapter's version of {@link ModLoaderAdapter#buildTestBox(int)} does.
     *
     * <p>{@code keepFeetBlock} leaves the block the feet are in in place, which the b1.7.3-ornithe
     * server asks for a collision shape the hold reads: a slab's top is the surface the hold puts
     * the player on, so clearing it would drop them onto the stand block below by the missing part
     * of the block. Every other caller passes false and clears it as before, so a plant, water or a
     * wall torch at the feet never survives the build (#1102).
     *
     * <p>A build that writes a block forgets the settle frames through {@link
     * ModLoaderAdapter#forgetSettledFrames}, because it changes what the next frame draws. A build
     * that finds the room whole and its area clear writes nothing and keeps them: a test that calls
     * {@code TestTickContext.set_box_radius} on every tick of a settle wait would otherwise push
     * the two frames the answer needs out of reach forever (#1956).
     */
    public static void build(
            ModLoaderAdapter adapter,
            Object level,
            double feetX,
            double feetY,
            double feetZ,
            int radius,
            boolean keepFeetBlock) {
        // The room replaces what the previous test left, so a settle answer a server remembered for
        // an older world no longer holds. See GrugWorldRevision.
        GrugWorldRevision.bump();
        int px = (int) Math.floor(feetX);
        int py = (int) Math.floor(feetY);
        int pz = (int) Math.floor(feetZ);

        int minX = px - radius;
        int maxX = px + radius;
        int minZ = pz - radius;
        int maxZ = pz + radius;
        int ceilingY = py + 2 * radius + 1;
        int torchFloorY = py - TORCH_FLOOR_DEPTH;
        int torchY = torchFloorY + 1;
        // Below the floor by more than the room is wide, so a slope or a dip just outside the wall
        // cannot leave a gap under it for the sky light to pour through.
        //
        // The walls and the clear reach one block below the bottom of the cube a scan of radius + 1
        // around the feet covers, so the cleared shaft's own bottom is not a standable layer: such
        // a scan reaches radius + 1 below the feet (SafeSquares' default 16 around a radius-15
        // room), and ground the clear left under the shaft would read as a row of dark spawn
        // squares the room is meant to hide. See #1255.
        int wallBottomY = Math.min(py - radius - 2, torchFloorY);

        // The whole test area is cleared first, top down, so a plant is cleared before the block it
        // stands on: the other order pops it off as an item, which the player then picks up and
        // carries into later captures. The area reaches past the room's box to the bands the tests
        // build their fixtures in, so every test starts from the same empty world. Only blocks that
        // are not already air are replaced.
        int areaMinX = px - AREA_RADIUS;
        int areaMaxX = px + AREA_RADIUS;
        int areaMinZ = pz - AREA_RADIUS;
        int areaMaxZ = pz + AREA_RADIUS;
        int areaTopY = py + AREA_TOP;
        // The room's own box is cleared too, which the test area alone does not reach once a test
        // asks for a room wider or taller than it (radius 27 in the far-wall tests). A hill, a tree
        // or a fixture left standing inside a bigger room would fill the capture in front of the
        // wall, block the torch floor's light from reaching it, and leave the crop showing unlit
        // terrain instead of the room the test means to pin. The ring the shell is built in is
        // cleared as well, so nothing stands on the block a wall replaces. The top is the ceiling
        // layer, one past the last interior layer the box has, and the block above the ceiling is
        // left alone. See #2078.
        int clearMinX = Math.min(areaMinX, minX - 1);
        int clearMaxX = Math.max(areaMaxX, maxX + 1);
        int clearMinZ = Math.min(areaMinZ, minZ - 1);
        int clearMaxZ = Math.max(areaMaxZ, maxZ + 1);
        int clearMaxY = Math.max(areaTopY, ceilingY);
        //
        // A room that is already whole is left in place and only what is not the room is cleared,
        // for a loader that can tell (see ModLoaderAdapter#isBlock), because rebuilding a room is
        // the cost of a test there. The end state is the one the full rebuild reaches.
        Room room =
                new Room(
                        px,
                        py,
                        pz,
                        minX,
                        maxX,
                        minZ,
                        maxZ,
                        torchFloorY,
                        torchY,
                        wallBottomY,
                        ceilingY);
        boolean roomIsWhole = room.isWhole(adapter, level);
        // Only a build that writes a block is work for the renderer, so only that one forgets the
        // frames counted before it. A test that calls set_box_radius on every tick of a settle wait
        // asks for the same whole room again and again, and forgetting the frames on each ask left
        // the two idle frames the answer needs forever out of reach (#1956).
        boolean changed = !roomIsWhole;
        // The clear and the placements each run as a batch: a loader that relights the world per
        // block (1.2.5) then relights once at the end of each instead of after every block. See
        // ModLoaderAdapter#beginBatch. The end state is the same, block for block.
        adapter.beginBatch(level);
        try {
            for (int y = clearMaxY; y >= wallBottomY; y--) {
                for (int z = clearMinZ; z <= clearMaxZ; z++) {
                    for (int x = clearMinX; x <= clearMaxX; x++) {
                        if (roomIsWhole && room.blockAt(x, y, z) != null) {
                            continue;
                        }
                        // The block the player's feet are in is the one block a caller may keep:
                        // on a non-full floor such as a slab it is the surface the server holds the
                        // feet on, so clearing it would drop them onto the stand block below by
                        // the missing part of the block (#1102).
                        if (keepFeetBlock && x == px && y == py && z == pz) {
                            continue;
                        }
                        changed |= clearBlock(adapter, level, x, y, z);
                    }
                }
            }
        } finally {
            adapter.endBatch(level);
        }
        if (roomIsWhole) {
            clearMobs(
                    adapter, level, areaMinX, wallBottomY, areaMinZ, areaMaxX, areaTopY, areaMaxZ);
            clearItems(
                    adapter,
                    level,
                    clearMinX,
                    wallBottomY,
                    clearMinZ,
                    clearMaxX,
                    clearMaxY,
                    clearMaxZ);
            oweLight(adapter, minX, wallBottomY, minZ, maxX, ceilingY, maxZ);
            if (changed) {
                adapter.forgetSettledFrames();
            }
            return;
        }

        adapter.beginBatch(level);
        try {
            // The torch floor, and the single block the player stands on. The floor goes in below
            // the player's feet, so the light comes up around the block they stand on and their
            // feet stay where they are.
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    adapter.placeBlock(level, x, torchFloorY, z, "minecraft:stone");
                }
            }
            adapter.placeBlock(level, px, py - 1, pz, "minecraft:stone");

            // A torch on every floor tile, so the floor's light level is the same everywhere. The
            // player's column is left clear: a torch under the block they stand on would be boxed
            // in. The torches go in before the shell: the ring is clear then, so every torch is
            // placed on its floor and none attaches to a wall. That matters on 1.2.5, where a torch
            // attaches to a solid side when it has one and a torch whose attachment is cleared
            // drops even while its floor still supports it.
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    if (x != px || z != pz) {
                        adapter.placeBlock(level, x, torchY, z, "minecraft:torch");
                    }
                }
            }

            for (int y = wallBottomY; y <= ceilingY; y++) {
                for (int z = minZ - 1; z <= maxZ + 1; z++) {
                    adapter.placeBlock(level, minX - 1, y, z, "minecraft:stone");
                    adapter.placeBlock(level, maxX + 1, y, z, "minecraft:stone");
                }
                for (int x = minX - 1; x <= maxX + 1; x++) {
                    adapter.placeBlock(level, x, y, minZ - 1, "minecraft:stone");
                    adapter.placeBlock(level, x, y, maxZ + 1, "minecraft:stone");
                }
            }

            for (int z = minZ - 1; z <= maxZ + 1; z++) {
                for (int x = minX - 1; x <= maxX + 1; x++) {
                    adapter.placeBlock(level, x, ceilingY, z, "minecraft:stone");
                }
            }
        } finally {
            adapter.endBatch(level);
        }

        // The mobs go first, silently, before the items: the block clearing above took the ground
        // out from under whatever stood in it, and a mob that falls or suffocates after the build
        // dies on a later tick and drops its loot onto the room's floor, after this sweep. A bone
        // landed in the Build Guide's sphere capture that way (#1752).
        clearMobs(adapter, level, areaMinX, wallBottomY, areaMinZ, areaMaxX, areaTopY, areaMaxZ);

        // The items go last, once the room is sealed again: whatever the block clearing freed and
        // whatever else is in the area. The player picks up anything that lands near them, and an
        // item in the hotbar shows in every capture that has one in frame. See #254.
        clearItems(
                adapter, level, clearMinX, wallBottomY, clearMinZ, clearMaxX, clearMaxY, clearMaxZ);

        // The light of a room built over the remains of another depends on the order the changes
        // came in, so a loader that lights incrementally settles it to the one field the blocks
        // define. A whole room that was left in place needs none: it was settled when it was built.
        adapter.relightRoom(level, minX - 1, wallBottomY, minZ - 1, maxX + 1, ceilingY, maxZ + 1);
        oweLight(adapter, minX, wallBottomY, minZ, maxX, ceilingY, maxZ);
        adapter.forgetSettledFrames();
    }

    /**
     * Records that the client owes this rebuild the light of the room's box, and the block around
     * it that the torches' light reaches, on a loader whose client holds its own copy of the
     * server's light. See {@link GrugLightSync} and #686.
     */
    private static void oweLight(
            ModLoaderAdapter adapter, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (!adapter.separatesClientLight()) {
            return;
        }
        GrugLightSync.oweRoom(minX - 2, minY - 1, minZ - 2, maxX + 2, maxY + 1, maxZ + 2);
    }

    /**
     * Sweeps the item entities out of the test area without touching a block, which is what the
     * runner does in the tick a test ends. The room build's sweep runs only when the next test
     * starts, and the gap before that is not bounded: around a resource reload it reached about six
     * ticks, long enough for an item spawned above the player to fall into their pick-up box. Doing
     * it at the end of the test means no gap can let the player pick up what the test dropped. See
     * #321 and #323.
     *
     * <p>The mobs go first, over the same box and for the reason the build does it: the item sweep
     * leaves a mob the box holds to the mob sweep, so this sweep has to take that half itself or a
     * mob the test spawned inside it would outlive the test. What the item sweep keeps is the mobs
     * {@code spawn_mob} added outside the box, wherever they stand, so it removes those wherever
     * they are.
     *
     * <p>The bottom is the lowest the room's walls can reach, since a test can rebuild the room
     * with a bigger radius and this does not know which one it asked for.
     */
    public static void sweepItems(
            ModLoaderAdapter adapter, Object level, double feetX, double feetY, double feetZ) {
        int px = (int) Math.floor(feetX);
        int py = (int) Math.floor(feetY);
        int pz = (int) Math.floor(feetZ);
        clearMobs(
                adapter,
                level,
                px - AREA_RADIUS,
                py - AREA_RADIUS - 1,
                pz - AREA_RADIUS,
                px + AREA_RADIUS,
                py + AREA_TOP,
                pz + AREA_RADIUS);
        clearItems(
                adapter,
                level,
                px - AREA_RADIUS,
                py - AREA_RADIUS - 1,
                pz - AREA_RADIUS,
                px + AREA_RADIUS,
                py + AREA_TOP,
                pz + AREA_RADIUS);
    }

    /**
     * Whether the block at {@code (x, y, z)} is inside the area the room build clears around a
     * player whose feet are at the given position, which is where a test starts with nothing of an
     * earlier test's. The bottom is the lowest the room's walls can reach, as in {@link
     * #sweepItems}, since this does not know which radius the room was built with. See #583.
     */
    public static boolean inClearedArea(
            double feetX, double feetY, double feetZ, int x, int y, int z) {
        int px = (int) Math.floor(feetX);
        int py = (int) Math.floor(feetY);
        int pz = (int) Math.floor(feetZ);
        return Math.abs(x - px) <= AREA_RADIUS
                && Math.abs(z - pz) <= AREA_RADIUS
                && y >= py - AREA_RADIUS - 1
                && y <= py + AREA_TOP;
    }

    /** The area's half-size in blocks, for a caller that walks the chunks it covers. */
    public static int areaRadius() {
        return AREA_RADIUS;
    }

    /**
     * Whether a mob standing at {@code (x, y, z)} is inside the box a sweep hands a loader. The
     * room build and the end-of-test sweep both call the mob sweep first with the box the item
     * sweep then takes, and the game's own query finds every mob inside it, so the item sweep
     * leaves those alone: it holds only the mobs {@code spawn_mob} added that stand outside the
     * box, wherever they are, and the two halves together leave none alive past the test. The split
     * also means a test can prove the mob sweep ran, because a missing one leaves a mob inside the
     * box for the count to see (#1752, #2066).
     */
    public static boolean insideSweepBox(
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2,
            double x,
            double y,
            double z) {
        return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
    }

    /** Removes the mob entities from the area whose last cleared block is the max corner. */
    private static void clearMobs(
            ModLoaderAdapter adapter,
            Object level,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ) {
        // The same bounds as the item sweep, for the same reason: a block at maxX covers
        // [maxX, maxX + 1), so a mob standing in that block has a position past its own
        // coordinate.
        adapter.clearMobEntities(level, minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }

    /** Removes the item entities from the area whose last cleared block is the max corner. */
    private static void clearItems(
            ModLoaderAdapter adapter,
            Object level,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ) {
        // The upper bounds are one past the last cleared block: a block at maxX covers
        // [maxX, maxX + 1), so an item resting in that block has a position past its own
        // coordinate and the sweep would leave it behind. The lower bounds need no adjustment,
        // because a block's interior starts at its coordinate.
        adapter.clearItemEntities(level, minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }

    /**
     * Where the room's blocks are, as a function of a position, so a room that is already there can
     * be recognised without being rebuilt. It mirrors the order {@link #build} places them in: the
     * floor and the player's block, a torch on every floor tile but the player's column, the shell
     * and the ceiling.
     */
    private static final class Room {
        private static final String STONE = "minecraft:stone";
        private static final String TORCH = "minecraft:torch";

        private final int px;
        private final int py;
        private final int pz;
        private final int minX;
        private final int maxX;
        private final int minZ;
        private final int maxZ;
        private final int torchFloorY;
        private final int torchY;
        private final int wallBottomY;
        private final int ceilingY;

        Room(
                int px,
                int py,
                int pz,
                int minX,
                int maxX,
                int minZ,
                int maxZ,
                int torchFloorY,
                int torchY,
                int wallBottomY,
                int ceilingY) {
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.minX = minX;
            this.maxX = maxX;
            this.minZ = minZ;
            this.maxZ = maxZ;
            this.torchFloorY = torchFloorY;
            this.torchY = torchY;
            this.wallBottomY = wallBottomY;
            this.ceilingY = ceilingY;
        }

        /**
         * The block the room has at the position, or null where the room has none. Both callers
         * stay at or above the bottom of the walls, so only the top is checked.
         */
        String blockAt(int x, int y, int z) {
            if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
                if (y == torchFloorY || y == ceilingY) {
                    return STONE;
                }
                if (y == py - 1 && x == px && z == pz) {
                    return STONE;
                }
                if (y == torchY && (x != px || z != pz)) {
                    return TORCH;
                }
                return null;
            }
            boolean inShell = x >= minX - 1 && x <= maxX + 1 && z >= minZ - 1 && z <= maxZ + 1;
            return inShell && y <= ceilingY ? STONE : null;
        }

        /** Whether every block of the room is in place, which a loader that cannot tell denies. */
        boolean isWhole(ModLoaderAdapter adapter, Object level) {
            for (int y = wallBottomY; y <= ceilingY; y++) {
                for (int z = minZ - 1; z <= maxZ + 1; z++) {
                    for (int x = minX - 1; x <= maxX + 1; x++) {
                        String block = blockAt(x, y, z);
                        if (block != null && !adapter.isBlock(level, x, y, z, block)) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }
    }

    /** Clears one block to air, unless it is already air, and says whether it wrote one. */
    private static boolean clearBlock(ModLoaderAdapter adapter, Object level, int x, int y, int z) {
        if (adapter.isAir(level, x, y, z)) {
            return false;
        }
        adapter.placeBlock(level, x, y, z, "minecraft:air");
        return true;
    }
}
