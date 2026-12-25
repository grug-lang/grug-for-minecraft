#include "host.h"

// =============================================================================================
// SECTION: World storage
// =============================================================================================
struct block* world;
size_t nworld, capworld;
// The origin a test reads is the eye plus GrugTestOrigin's 3 block lift, and the eye is the game's own
// 1.62 float above feet that stand on a block, so a room's anchor is a whole block of its own: the
// real runner's player stands on the floor (feet 65) and every fixture's `origin.y() - 4.12` lands on
// the feet block, as the tests' comments say. A player left at a fractional feet puts that arithmetic
// one block off, which the room's ceiling then hides (set_time-Test, #1586).
double origin_x = 8.5, origin_y = 65.0 + 1.62F + 3.0, origin_z = 8.5;
long world_rev;
const long world_height = 256;

// An open-addressing index from a cell to its place in world plus one, so a test that writes tens of
// thousands of blocks (world generation) reads them back without a walk. Cells are only ever
// appended or cleared all at once.
static size_t* cells;
static size_t ncells;
static size_t cell_slot(long x, long y, long z) {
    size_t at = ((size_t)x * 73856093u ^ (size_t)y * 19349663u ^ (size_t)z * 83492791u) & (ncells - 1);
    while (cells[at] && (world[cells[at] - 1].x != x || world[cells[at] - 1].y != y || world[cells[at] - 1].z != z))
        at = (at + 1) & (ncells - 1);
    return at;
}
static void index_cell(size_t i) {
    if (2 * (i + 1) > ncells) {
        free(cells);
        ncells = ncells ? ncells * 2 : 1024;
        cells = xmalloc(ncells * sizeof *cells);
        memset(cells, 0, ncells * sizeof *cells);
        for (size_t k = 0; k < i; k++) cells[cell_slot(world[k].x, world[k].y, world[k].z)] = k + 1;
    }
    cells[cell_slot(world[i].x, world[i].y, world[i].z)] = i + 1;
}
struct block* find_block(long x, long y, long z) {
    if (!ncells) return NULL;
    size_t at = cells[cell_slot(x, y, z)];
    return at ? &world[at - 1] : NULL;
}
// A write of what a cell already holds changes nothing the world reads, so it leaves world_rev alone
// and only clears a pending fall: the level is part of the world the light field rebuilds from, so a
// write that changes it is a change. A placed block is level 0 (set_block): a still liquid put down
// is a source, and a flowing block a test places directly is what the game's default state gives it.
void set_block_level(long x, long y, long z, const char* name, int level) {
    struct block* b = find_block(x, y, z);
    // The host follows the two loaders that write a default lever on placement: 1.2.5's
    // setBlockWithNotify with metadata 0 and 1.20.6's setBlockAndUpdate with the block's default
    // state both leave a fresh, off lever, so a write of a lever a test clicked is a change here.
    // Alpha and both b1.7.3 loaders return early from a chunk write of the block id already there
    // and keep the clicked state, which is why lever_settle-Test skips the re-placement on them.
    // place_block itself promises no state reset, so the reset is the host's modelling choice for
    // the two loaders above, not a fact about every version.
    if (b && !strcmp(b->name, name) && b->level == level && !b->powered) { b->falls = 0; b->meta = 0; return; }
    if (!b) {
        if (nworld == capworld) {
            capworld = capworld ? capworld * 2 : 256;
            world = xrealloc(world, capworld * sizeof *world);
        }
        b = &world[nworld++];
        b->x = x; b->y = y; b->z = z; b->name = NULL;
        // A cell a test has not written is loaded: the flag stays with the cell, so a block broken
        // and replaced at a marked position is hidden again, as the Java host keys it by position.
        b->unloaded = false;
        index_cell(nworld - 1);
    }
    free(b->name);
    b->name = xstrdup(name);
    b->level = level;
    b->falls = 0;
    b->powered = false;
    b->meta = 0;
    world_rev++;
}
void set_block(long x, long y, long z, const char* name) {
    set_block_level(x, y, z, name, 0);
}
void clear_world(void) {
    for (size_t i = 0; i < nworld; i++) free(world[i].name);
    nworld = 0;
    if (ncells) memset(cells, 0, ncells * sizeof *cells);
    world_rev++;
}

static int toy_emission(const char* name) {
    if (!name) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the only caller passes the toy world's block name, a fixed array that is never NULL
    int declared = declared_emission(name);
    if (declared) return declared;
    if (!strcmp(name, "minecraft:torch")) return 14;
    if (!strcmp(name, "minecraft:redstone_torch")) return 7;
    if (!strcmp(name, "minecraft:glowstone")) return 15;
    if (!strcmp(name, "minecraft:lava")) return 15;
    if (!strcmp(name, "minecraft:flowing_lava")) return 15;
    if (!strcmp(name, "minecraft:jack_o_lantern")) return 15;
    return 0;
}
// Whether a block is one a mob cannot stand in or on: everything but air, the torches, the thin
// blocks a mob has room in and the liquids. A plant, a rail, a snow layer and fire are neither a
// solid block nor a liquid, which is what the reference's spawn test asks of a space (level_light-Test,
// #1586). Leaves count as solid, as they do before 1.20.6. A flowing liquid is the same liquid as
// the still one, so a notified block that became the flowing name is not solid either (#2039).
bool toy_solid(const char* name) {
    if (!name || !strcmp(name, "minecraft:air")) return false;
    if (!strcmp(name, "minecraft:torch")) return false;
    if (!strcmp(name, "minecraft:redstone_torch")) return false;
    if (!strcmp(name, "minecraft:short_grass")) return false;
    if (!strcmp(name, "minecraft:rail")) return false;
    if (!strcmp(name, "minecraft:snow")) return false;
    if (!strcmp(name, "minecraft:fire")) return false;
    if (!strcmp(name, "minecraft:lava")) return false;
    if (!strcmp(name, "minecraft:flowing_lava")) return false;
    if (!strcmp(name, "minecraft:water")) return false;
    if (!strcmp(name, "minecraft:flowing_water")) return false;
    return !block_liquid(name);
}
static bool toy_liquid(const char* name) {
    return name && block_liquid(name) != NULL;
}
// Whether a liquid cell is a source rather than a liquid that only flows (#2035). The four loaders
// before 1.20.6 answer from the block's metadata and not its block id: TilePump.isPumpableLiquid's
// rule is 0, a neighbour change leaves a just-converted flowing block at 0 for its first tick, and
// a spread or fallen liquid carries a level from 1 to 8 (Grug125Adapter.isLiquidSource). The toy
// world's level is that metadata, so a still block and a flowing block of level 0 are sources and a
// flowing block of level 1 is not. A block that is not a liquid is never one.
bool liquid_is_source(const char* name, int level) {
    return toy_liquid(name) && level == 0;
}
// Whether a liquid above this cell flows down into it. Vanilla fills an air cell below a source
// with the flowing liquid, and a cell holding anything a liquid cannot replace, which is a solid
// block or another liquid, keeps what it has. A missing cell is air, as the toy world's reads say.
bool liquid_falls_into(const char* name) {
    return !toy_solid(name) && !toy_liquid(name);
}
signed char* light_field;
size_t* light_bucket[LIGHT_RADIUS + 1];
static size_t light_bucket_len[LIGHT_RADIUS + 1], light_bucket_cap[LIGHT_RADIUS + 1];
static long light_x0, light_y0, light_z0, light_nx, light_ny, light_nz;
static long light_field_rev = -1;
static size_t light_index(long x, long y, long z) {
    return ((size_t)(y - light_y0) * (size_t)light_nx + (size_t)(x - light_x0)) * (size_t)light_nz + (size_t)(z - light_z0);
}
static void light_push(int level, size_t cell) {
    if (light_bucket_len[level] == light_bucket_cap[level]) {
        light_bucket_cap[level] = light_bucket_cap[level] ? light_bucket_cap[level] * 2 : 64;
        light_bucket[level] = xrealloc(light_bucket[level], light_bucket_cap[level] * sizeof *light_bucket[level]);
    }
    light_bucket[level][light_bucket_len[level]++] = cell;
}
static void light_field_rebuild(void) {
    light_field_rev = world_rev;
    if (nworld == 0) { light_nx = light_ny = light_nz = 0; return; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test runs in a world with blocks, so light_field_rebuild never sees a world of no blocks
    long min_x = world[0].x, max_x = world[0].x;
    long min_y = world[0].y, max_y = world[0].y;
    long min_z = world[0].z, max_z = world[0].z;
    for (size_t i = 1; i < nworld; i++) {
        if (world[i].x < min_x) min_x = world[i].x;
        if (world[i].x > max_x) max_x = world[i].x;
        if (world[i].y < min_y) min_y = world[i].y;
        if (world[i].y > max_y) max_y = world[i].y;
        if (world[i].z < min_z) min_z = world[i].z;
        if (world[i].z > max_z) max_z = world[i].z;
    }
    light_x0 = min_x - LIGHT_RADIUS; light_y0 = min_y - LIGHT_RADIUS; light_z0 = min_z - LIGHT_RADIUS;
    light_nx = max_x - min_x + 2 * LIGHT_RADIUS + 1;
    light_ny = max_y - min_y + 2 * LIGHT_RADIUS + 1;
    light_nz = max_z - min_z + 2 * LIGHT_RADIUS + 1;
    size_t cells = (size_t)light_nx * (size_t)light_ny * (size_t)light_nz;
    light_field = xrealloc(light_field, cells);
    memset(light_field, 0, cells);
    // One bucket per level: the cells the field reached at that level. The buckets are read from 15
    // down, so a cell is first reached at the highest level any emitter gives it, and a cell only
    // ever rises from there. A cell that is itself an emitter enters at its own level first and is
    // raised into a higher bucket if a brighter emitter reaches it; reading it again at the lower
    // level finds its neighbours already lit and changes nothing.
    for (int l = 0; l <= LIGHT_RADIUS; l++) light_bucket_len[l] = 0;
    for (size_t i = 0; i < nworld; i++) {
        size_t c = light_index(world[i].x, world[i].y, world[i].z);
        int emission = toy_emission(world[i].name);
        int set = block_entity_emission(world[i].x, world[i].y, world[i].z);
        if (set > emission) emission = set;
        if (toy_light_blocking(world[i].name)) {
            // A cell that blocks light is dark, which is what a read of it answers; an emitter that
            // is itself such a block (glowstone) still lights its neighbours, so its bucket starts
            // here.
            light_field[c] = -1;
            if (!emission) continue;
        } else if (emission) {
            light_field[c] = (signed char)emission;
        } else {
            continue;
        }
        light_push(emission, c);
    }
    for (int l = LIGHT_RADIUS; l >= 1; l--) {
        size_t reached = light_bucket_len[l];
        for (size_t i = 0; i < reached; i++) {
            size_t c = light_bucket[l][i];
            long y = (long)c / (light_nx * light_nz);
            long rest = (long)c % (light_nx * light_nz);
            long x = rest / light_nz, z = rest % light_nz;
            long wx = light_x0 + x, wy = light_y0 + y, wz = light_z0 + z;
            for (int d = 0; d < 6; d++) {
                long ax = wx + (d == 0) - (d == 1);
                long ay = wy + (d == 2) - (d == 3);
                long az = wz + (d == 4) - (d == 5);
                if (ax < light_x0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the field is rebuilt with LIGHT_RADIUS of margin around every block, so a lit cell's neighbour is never below its lower bound
                    || ax >= light_x0 + light_nx) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the field is rebuilt with LIGHT_RADIUS of margin around every block, so a lit cell's neighbour is never at or above its upper bound
                if (ay < light_y0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the field is rebuilt with LIGHT_RADIUS of margin around every block, so a lit cell's neighbour is never below its lower bound
                    || ay >= light_y0 + light_ny) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the field is rebuilt with LIGHT_RADIUS of margin around every block, so a lit cell's neighbour is never at or above its upper bound
                if (az < light_z0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the field is rebuilt with LIGHT_RADIUS of margin around every block, so a lit cell's neighbour is never below its lower bound
                    || az >= light_z0 + light_nz) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the field is rebuilt with LIGHT_RADIUS of margin around every block, so a lit cell's neighbour is never at or above its upper bound
                size_t n = light_index(ax, ay, az);
                if (light_field[n] < 0) continue;
                if (light_field[n] < l - 1) {
                    light_field[n] = (signed char)(l - 1);
                    light_push(l - 1, n);
                }
            }
        }
        light_bucket_len[l] = 0;
    }
}
int toy_block_light(long x, long y, long z) {
    if (light_field_rev != world_rev) light_field_rebuild();
    if (light_nx == 0) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test's world has blocks, so the light field is never empty when a light is read
    if (x < light_x0 || x >= light_x0 + light_nx) return 0;
    if (y < light_y0 || y >= light_y0 + light_ny) return 0;
    if (z < light_z0 || z >= light_z0 + light_nz) return 0;
    int light = light_field[light_index(x, y, z)];
    return light > 0 ? light : 0;
}
int toy_sky_light(long x, long y, long z) {
    struct block* here = find_block(x, y, z);
    if (here && toy_light_blocking(here->name)) return 0;
    for (size_t i = 0; i < nworld; i++)
        if (world[i].x == x && world[i].z == z && world[i].y > y && toy_light_blocking(world[i].name)) return 0;
    return 15;
}
bool toy_spawn_space(long x, long y, long z) {
    if (y < 0 || y >= world_height) return false;
    struct block* here = find_block(x, y, z);
    if (here && toy_solid(here->name)) return false;
    if (toy_liquid(here ? here->name : NULL)) return false;
    struct block* above = find_block(x, y + 1, z);
    if (above && toy_solid(above->name)) return false;
    struct block* below = find_block(x, y - 1, z);
    return below && toy_solid(below->name);
}

// The sealed room GrugTestBox.build makes around the player's feet (#253, #1586): a hollow box of
// stone whose floor sits TORCH_FLOOR_DEPTH below the feet, with a torch on every floor tile but the
// player's column, so the room is lit by its torches and not by the sky. The cells are
// GrugTestBox.Room.blockAt's and the two radii are build's AREA_RADIUS and AREA_TOP, so a test that
// reads the room here reads what the game builds at that radius. This is the build's end state
// rather than a replay of its batch and relight calls: the toy store applies every write at the
// call, and the light a build owes is this model's on-read answer. Set_box_radius is the only
// caller here, so build's keepFeetBlock stays out: only the b1.7.3-ornithe server asks for it, for
// a collision shape no test in this host reads (#1102).
#define BOX_AREA_RADIUS 16
#define BOX_AREA_TOP 57
#define BOX_TORCH_FLOOR_DEPTH 4

void test_box_init(struct test_box* room, long px, long py, long pz, long radius) {
    room->px = px;
    room->py = py;
    room->pz = pz;
    room->min_x = px - radius;
    room->max_x = px + radius;
    room->min_z = pz - radius;
    room->max_z = pz + radius;
    room->ceiling_y = py + 2 * radius + 1;
    room->torch_floor_y = py - BOX_TORCH_FLOOR_DEPTH;
    room->torch_y = room->torch_floor_y + 1;
    // Below the floor by more than the room is wide, so a slope just outside the wall cannot leave a
    // gap under it for the sky light (#1255). The walls also reach one below the bottom of the cube
    // a scan of radius + 1 around the feet covers, which is why torchFloorY caps it.
    room->wall_bottom_y = py - radius - 2;
    if (room->torch_floor_y < room->wall_bottom_y) room->wall_bottom_y = room->torch_floor_y;
}

// GrugTestBox.Room.blockAt: the block the room holds at a cell, or NULL where the room has none.
// Both Java callers stay at or above the bottom of the walls, so only the top is checked.
const char* test_box_block_at(const struct test_box* room, long x, long y, long z) {
    if (x >= room->min_x && x <= room->max_x && z >= room->min_z && z <= room->max_z) {
        if (y == room->torch_floor_y || y == room->ceiling_y) return "minecraft:stone";
        if (y == room->py - 1 && x == room->px && z == room->pz) return "minecraft:stone";
        if (y == room->torch_y && (x != room->px || z != room->pz)) return "minecraft:torch";
        return NULL;
    }
    bool in_shell = x >= room->min_x - 1 && x <= room->max_x + 1 && z >= room->min_z - 1 && z <= room->max_z + 1;
    return in_shell && y <= room->ceiling_y ? "minecraft:stone" : NULL;
}

// GrugTestBox.Room.isWhole: every block the room has is in place. A loader that cannot tell answers
// false in the game; this store can, so a room that already stands is left alone here as the loaders
// that answer isBlock leave it (#1255).
bool test_box_is_whole(const struct test_box* room) {
    for (long y = room->wall_bottom_y; y <= room->ceiling_y; y++)
        for (long z = room->min_z - 1; z <= room->max_z + 1; z++)
            for (long x = room->min_x - 1; x <= room->max_x + 1; x++) {
                const char* block = test_box_block_at(room, x, y, z);
                if (!block) continue;
                struct block* here = find_block(x, y, z);
                if (!here || strcmp(here->name, block) != 0) return false;
            }
    return true;
}

// Build's clear: every block of the test area that is not the whole room's own goes to air. The Java
// build walks the area top down and skips the room's cells when it is whole; this store needs only
// its end state, because an air cell here is an absent or "minecraft:air" entry and clearing writes
// nothing else. Clearing the entries the area holds therefore leaves the same world. The area is
// px +- AREA_RADIUS up to py + AREA_TOP and down to the new room's wall bottom, as build has it.
static void test_box_clear(const struct test_box* room, bool room_is_whole) {
    long min_x = room->px - BOX_AREA_RADIUS, max_x = room->px + BOX_AREA_RADIUS;
    long min_z = room->pz - BOX_AREA_RADIUS, max_z = room->pz + BOX_AREA_RADIUS;
    long top_y = room->py + BOX_AREA_TOP;
    for (size_t i = 0; i < nworld; i++) {
        long x = world[i].x, y = world[i].y, z = world[i].z;
        if (x < min_x || x > max_x || z < min_z || z > max_z) continue;
        if (y < room->wall_bottom_y || y > top_y) continue;
        if (room_is_whole && test_box_block_at(room, x, y, z) != NULL) continue;
        if (!strcmp(world[i].name, "minecraft:air")) continue;
        set_block(x, y, z, "minecraft:air");
    }
}

// GrugTestBox.build's placements, in its order: the torch floor and the block the player stands on,
// a torch on every floor tile but the player's column, the four walls, then the ceiling. A whole
// room keeps its blocks: build leaves it in place and only clears what is not the room.
void test_box_build(long feet_x, long feet_y, long feet_z, long radius) {
    struct test_box room;
    test_box_init(&room, feet_x, feet_y, feet_z, radius);
    bool room_is_whole = test_box_is_whole(&room);
    test_box_clear(&room, room_is_whole);
    if (!room_is_whole) {
        for (long z = room.min_z; z <= room.max_z; z++)
            for (long x = room.min_x; x <= room.max_x; x++)
                set_block(x, room.torch_floor_y, z, "minecraft:stone");
        set_block(room.px, room.py - 1, room.pz, "minecraft:stone");
        for (long z = room.min_z; z <= room.max_z; z++)
            for (long x = room.min_x; x <= room.max_x; x++)
                if (x != room.px || z != room.pz) set_block(x, room.torch_y, z, "minecraft:torch");
        for (long y = room.wall_bottom_y; y <= room.ceiling_y; y++) {
            for (long z = room.min_z - 1; z <= room.max_z + 1; z++) {
                set_block(room.min_x - 1, y, z, "minecraft:stone");
                set_block(room.max_x + 1, y, z, "minecraft:stone");
            }
            for (long x = room.min_x - 1; x <= room.max_x + 1; x++) {
                set_block(x, y, room.min_z - 1, "minecraft:stone");
                set_block(x, y, room.max_z + 1, "minecraft:stone");
            }
        }
        for (long z = room.min_z - 1; z <= room.max_z + 1; z++)
            for (long x = room.min_x - 1; x <= room.max_x + 1; x++)
                set_block(x, room.ceiling_y, z, "minecraft:stone");
    }
    // GrugTestBox.build's clearMobs, before its clearItems: every mob standing in the area goes,
    // whatever spawned it, because the build is about to take the ground out from under it.
    remove_mob_entities_in(
            room.px - BOX_AREA_RADIUS, room.wall_bottom_y, room.pz - BOX_AREA_RADIUS,
            room.px + BOX_AREA_RADIUS + 1, room.py + BOX_AREA_TOP + 1, room.pz + BOX_AREA_RADIUS + 1);
    // GrugTestBox.build's clearItems, last so the room is sealed again: whatever the clearing freed
    // and whatever else is in the area. The player picks up anything that lands near them, and an
    // item in the hotbar shows in every capture that has one in frame (#254). The same sweep takes
    // every mob spawn_mob added, wherever it stands, which is why spawn_world_mob exists (#2128).
    remove_item_entities_in(
            room.px - BOX_AREA_RADIUS, room.wall_bottom_y, room.pz - BOX_AREA_RADIUS,
            room.px + BOX_AREA_RADIUS + 1, room.py + BOX_AREA_TOP + 1, room.pz + BOX_AREA_RADIUS + 1);
    remove_tracked_mobs();
    // The build dirties the renderer and resets the frames a settle answer counted (buildTestBox), so
    // the world is not settled until two frames after it, which is two ticks here.
    world_written(2);
}
struct square_scan* scans;
size_t nscans, capscans;
void clear_scans(void) {
    for (size_t i = 0; i < nscans; i++) free(scans[i].squares);
    nscans = 0;
}
// The camera and the local player's feet a world frame draws from (#1255). A test moves the feet
// with TestTickContext.set_player_position; run_test puts them back around the room before every
// test, the way the room is put back: the origin less the 3 block lift and the eye's 1.62, which is
// the room's floor block. The initializer is that same feet, so a read before the first run_test
// agrees with the reset.
double player_x = 8.5, player_y = 65.0, player_z = 8.5;
// The player's view, in the game's own sign: yaw 0 faces south (+z) and grows to the left, pitch is
// positive looking down. TestTickContext.set_player_rotation turns them, and run_test puts them back
// before every test, so the initializer is the reset's values too: a level view down +z.
double player_yaw = 0.0, player_pitch = 0.0;
// Whether the test player holds sneak, which TestTickContext.set_sneaking sets and
// ItemUseContext.is_sneaking reports. run_test clears it before every test, so a test that sneaks
// leaves nothing for the next one.
bool player_sneaking = false;
// Whether a test holds shift down (TestTickContext.set_shift_down), which Player.is_shift_down reports.
bool player_shift = false;
// The stack on the screen's cursor.
bool carried_has;
uint64_t carried_item;
double carried_count, carried_damage;
size_t carried_data;  // the carried stack's item data bag, as struct slot keeps it
// The dimension the test player is in. The toy world is a Beta 1.7.3 world: the overworld and the
// nether exist, and the end and every named datapack dimension do not, so TestTickContext.set_dimension
// moves between the first two and answers false for the rest. run_test puts it back before every
// test, so a test that switches dimensions leaves nothing for the next one.
const char* player_dimension = "overworld";
// The drawn mark a world frame sets and the passes' exports, which main() looks up once. The
// overlays themselves are the one entity per file that make_overlays creates: the host gives each
// overlay file one handle for every export, so a member render_hud sets is the one render_world and
// world_binding read (#1749's review).
uint64_t world_render_fn, hud_render_fn, world_key_fn, world_binding_fn;
bool world_overlay_drawn_flag;
const char* world_pass_mod;
// The overlay script whose world export is running, which screen_closed_missed answers for: a
// script is what a covered screen is reported to, because one mod may have more than one script.
void* world_pass_script;
struct overlay* overlays;
size_t noverlays, capoverlays;
long column_height(long x, long z) {
    long top = 0;
    for (size_t i = 0; i < nworld; i++)
        if (world[i].x == x && world[i].z == z && world[i].y + 1 > top && strcmp(world[i].name, "minecraft:air")) top = world[i].y + 1;
    return top;
}
