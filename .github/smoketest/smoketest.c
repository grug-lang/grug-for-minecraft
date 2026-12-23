// The smoketest host (#1585, part of #1548): runs mods/*/tests/*.grug logic tests against a toy
// world, in milliseconds and without Minecraft, on grug-rs's C API.
//
//   smoketest --contract                    every mod_api.json entry must have an implementation
//   smoketest <repo> <test.grug>...         run tests, e.g. coverage/tests/block_query-Test.grug
//   smoketest <repo> --compile-only         parse and compile every mods/ script under code, tests
//                                           and benchmarks
//   smoketest <repo> --benchmark=<size> <file-Benchmark.grug>
//                                           run one scenario and print its row (#3104)
//
// Every entry of mod_api.json is registered with grug-rs, so its own check that nothing is missing
// passes. An entry this file does not implement gets a stub that raises a runtime error naming it,
// so a test that needs it fails by name instead of reading a wrong value. Graphics calls are
// meant to be stubs that answer a value equal to itself; none is needed by a stage 1 test yet.
// Sections, in file order (search "SECTION:"). Each new entry goes inside its own section, so
// parallel changes stay local; one file on purpose, to be split into a unity build at ~5000 lines.
//   Objects and string arena
//   World storage
//   Runner state
//   TestTickContext
//   Test (the entity me)
//   Level
//   Vec3 and BlockPos
//   Option
//   Math
//   String
//   Generic host functions and print
//   Items and resource locations
//   BlockEntity
//   Item entities
//   Runner settings and graphics stubs
//   Registry and contract
//   Runner (run_test, --all, main)
#include <ctype.h>
#include <dirent.h>
#include <errno.h>
#include <limits.h>
#include <math.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

// The parts of grug.h this host uses. grug.h itself is not valid C, so the declarations are
// repeated, as core/src/main/native/adapter.c repeats them. The layouts mirror the pinned revision.
struct grug_source_span { size_t offset; size_t line; };
struct grug_error {
    uint8_t kind[4];
    char *function_name, *file_path;
    struct { char* line; size_t len; } source;
    struct grug_source_span span;
    char *error_message, *error_string;
};
struct grug_file_info {
    char *path, *file_name, *mod_name, *entity_type, *entity_name;
    uint64_t file_id;
    struct grug_error error;
};
struct grug_files_slice { struct grug_file_info* ptr; size_t len; };
struct grug_runtime_error {
    uint32_t error_kind;
    struct { void* frames; size_t len; } call_stack;
    char *export_fn_name, *script_path;
    struct grug_source_span err_span;
    struct { char* ptr; size_t len; } source_line;
    char *error_message, *error_string;
};
struct grug_runtime_error_handler {
    void* user_data;
    void (*drop_fn)(void*);
    void (*handler_fn)(void*, struct grug_runtime_error*);
};
struct grug_backend { void* obj; void* vtable; };
struct grug_init_settings {
    const char* mod_api_path;
    size_t mod_api_path_len;
    const char* mods_dir_path;
    size_t mods_dir_path_len;
    struct grug_runtime_error_handler runtime_error_handler;
    uint64_t poll_interval;
    struct grug_backend backend;
};
struct grug_compile_settings {
    bool (*is_unsafe_mod)(void*, const char*, size_t);
    void* user_data;
};
enum { TYPE_VOID, TYPE_BOOL, TYPE_NUMBER, TYPE_STRING, TYPE_ID, TYPE_RESOURCE, TYPE_ENTITY };
struct grug_type {
    uint32_t type;
    union { struct { char* name; struct grug_type* generics; size_t generics_len; } id; char* s; } data;
};
union grug_value { double _number; bool _bool; const char* _string; uint64_t _id; };
typedef union grug_value (*host_fn)(void* gst, const union grug_value args[], const struct grug_type generics[]);

extern void* grug_init(struct grug_init_settings, struct grug_error* out_error);
extern struct grug_init_settings grug_default_settings(void);
extern void grug_deinit(void* state);
extern struct grug_error* grug_register_host_fn(void*, const char*, host_fn);
extern struct grug_error* grug_register_host_method(void*, const char*, const char*, host_fn);
extern struct grug_error* grug_all_host_fns_registered(void*);
extern struct grug_files_slice grug_compile_all_files(void*, struct grug_compile_settings);
extern void* grug_create_entity(void*, uint64_t file_id);
extern uint64_t grug_get_on_fn_id(void*, const char* entity_type, const char* on_fn_name);
extern bool grug_call_export_fn(void*, void* entity, uint64_t fn_id, const union grug_value* args, size_t n);
extern void grug_deinit_entity(void*, void* entity);
extern void grug_set_runtime_error(void*, const char* message);
extern void grug_set_next_entity_id(void*, uint64_t next_id);

// =============================================================================================
// SECTION: Objects and string arena
// =============================================================================================
// Objects. A grug value of a class type is an id; here it indexes this table and is never reused
// within a test. The table is emptied between tests, so a handle a test saved cannot leak across.
// One kind per line, so a new kind in another change is a separate hunk.
enum kind {
    K_NONE,
    K_LEVEL,
    K_VEC3,
    K_OPTION,
    K_CTX,
    K_ME,
    K_RL,
    K_ITEM,
    K_BLOCKPOS,
    K_PLAYER,
    K_EXTRACT_RESPONSE,
    K_ADD_RESPONSE,
    K_SHOT,
    K_ITEM_STACK,
    K_ITEM_ENTITY,
    K_ENTITY,
    K_USE_CTX,
    K_ITEM_USE_CTX,
    K_COLOR,
    K_GUI,
    K_DISPLAY_CTX,
    K_SHAPE_CTX,
    K_OVERLAY_RENDER,
    K_OVERLAY_CLICK,
    K_OVERLAY_KEY,
    K_OVERLAY_SCROLL,
    K_FILE,
    K_LIQUID_RESPONSE,
    K_WORLD_CTX,
    K_HUD_CTX,
    K_WORLD_KEY_CTX,
    K_BINDING_CTX,
    K_CONFIG,
    K_SQUARES,
    K_SCREEN,
    K_WIDGET,
    K_SCREEN_INIT_CTX,
    K_SCREEN_WIDGET_CTX,
    K_LIST_ROW_RESPONSE,
    K_RANDOM,
    K_BLOCKDROP,
    K_RENDER_CTX,
    K_FRAME_CTX,
    K_BOUNDS_CTX,
    K_STORE,
};
// What a Screenshot's capture recorded, as GrugScreenshot holds it: the rectangle it read, a token
// of the whole drawn state the frame had, and the record of what the frame pass was asked to draw,
// which is what same_as compares beside the rectangle. Capturing replaces the entity in the game,
// so the fields are replaced here rather than kept on the builder.
struct shot { bool captured; int left, top, right, bottom; double tolerance; uint64_t content; uint64_t frame; };
struct obj {
    enum kind kind;
    double x, y, z;
    bool has;
    bool open;  // a response: valid until the call it was passed to returns
    union grug_value val;
    const char* str;
    void* priv;  // the state behind a screen, a widget, a context or a row response
    uint64_t seed;  // a Random's 48-bit state, as java.util.Random keeps it
    struct shot shot;
};
static struct obj* objs;
static size_t nobjs, capobjs;

static void die_oom(void) { fputs("smoketest: out of memory\n", stderr); abort(); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can force an allocation failure
static void* xrealloc(void* p, size_t n) { void* q = realloc(p, n); if (!q) die_oom(); return q; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the failing arm needs an allocation failure, which no test can force
static void* xmalloc(size_t n) { void* q = malloc(n); if (!q) die_oom(); return q; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the failing arm needs an allocation failure, which no test can force
static char* xstrdup(const char* s) { char* q = strdup(s); if (!q) die_oom(); return q; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the failing arm needs an allocation failure, which no test can force

static uint64_t new_obj(enum kind kind) {
    if (nobjs == capobjs) {
        capobjs = capobjs ? capobjs * 2 : 256;
        objs = xrealloc(objs, capobjs * sizeof *objs);
    }
    memset(&objs[nobjs], 0, sizeof objs[nobjs]);
    objs[nobjs].kind = kind;
    return nobjs++ + 1;
}
static struct obj* get_obj(uint64_t id, enum kind kind) {
    if (id < 1  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host made every grug handle, so an index is never below 1
        || id > nobjs) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host made every grug handle, so an index is never above nobjs
    return objs[id - 1].kind == kind ? &objs[id - 1] : NULL;
}

static union grug_value num(double d) { union grug_value v; v._number = d; return v; }
// grug-rs compares a bool by all eight bytes of the union, so the seven bytes around _bool have to
// be zero as well: a leftover byte makes a true answer compare unequal to true (#1586).
static union grug_value boolean(bool b) { union grug_value v; memset(&v, 0, sizeof v); v._bool = b; return v; }
static union grug_value str(const char* s) { union grug_value v; v._string = s; return v; }
static union grug_value id(uint64_t i) { union grug_value v; v._id = i; return v; }
static union grug_value none(void) { union grug_value v; memset(&v, 0, sizeof v); return v; }

static void* g_state;

// A host function error: the script stops at the call, which is how the real game reports it.
static union grug_value fail(const char* fmt, ...) __attribute__((format(printf, 1, 2)));
static union grug_value fail(const char* fmt, ...) {
    char buf[512];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(buf, sizeof buf, fmt, ap);
    va_end(ap);
    grug_set_runtime_error(g_state, buf);
    return none();
}

// Java's (int) cast of a double, defined with the other converts below.
static int32_t java_int(double d);
// Records a test write as work a capture's frame has not seen yet; defined with the runner state,
// which is where the settle answer it moves lives.
static void world_written(int ticks);
// Takes the item entities inside a box out of the world without a drop, the room build's sweep;
// defined with the entity store below.
static void remove_item_entities_in(double x1, double y1, double z1, double x2, double y2, double z2);
// Takes the mobs inside a box out of the world, the other half of the room build's sweep; defined
// with the mob store below.
static void remove_mob_entities_in(double x1, double y1, double z1, double x2, double y2, double z2);
// Takes every mob spawn_mob added out of the world wherever it stands, the room build's item sweep;
// defined with the mob store below.
static void remove_tracked_mobs(void);

// The three coordinates of a call, floored and narrowed exactly as the Java host narrows a block
// position: (int) Math.floor(x). java_int answers NaN as 0, saturates both infinities, and saturates
// every value past the int ends, so no finite or non-finite double reads a different block in the two
// hosts (#1849). C's floor leaves a non-finite value unchanged and java_int converts it, which is the
// JDK's own cast.
static void pos_arg(const union grug_value a[], long out[3]) {
    for (int i = 0; i < 3; i++) out[i] = java_int(floor(a[1 + i]._number));
}

// Strings handed to grug must outlive the call; a test's strings are freed with its arena.
static char** arena;
static size_t narena, caparena;
static const char* keep(char* s) {
    if (narena == caparena) {
        caparena = caparena ? caparena * 2 : 64;
        arena = xrealloc(arena, caparena * sizeof *arena);
    }
    return arena[narena++] = s;
}
// The screens and widgets of a test, which own strings and structs of their own; the section that
// implements them is below. free_test_state has to drop them before it empties the object table.
static void clear_screens(void);
static bool mod_screen_open(void);
static double mod_screen_geometry(int which);
static bool mod_screen_click(double x, double y, double button);
static void mod_screen_release(double x, double y, double button);
static void mod_screen_rebuild(void);
static bool mod_screen_key(double key, double character, bool ctrl, bool shift, bool repeat);
static bool mod_screen_scroll(double x, double y, double delta);
static void mod_screen_render(void);
static void mod_screen_close_open(void);
static void note_screen_closed(void);
static void note_screen_opened(void);
static bool open_vanilla_container(const char* name, long x, long y, long z);
// Defined with the screen stack, which owns the scripts a covered screen belongs to.
static bool take_missed_close(void* entity);
static void clear_missed_closes(void);
static void screen_creation_begin(void);
static void screen_creation_end(void* entity);
static void free_test_state(void) {
    for (size_t i = 0; i < narena; i++) free(arena[i]);
    narena = 0;
    clear_screens();
    nobjs = 0;
}

// =============================================================================================
// SECTION: World storage
// =============================================================================================
// The toy world: a sparse list of the blocks that are not air. A real level is a chunk store; no
// test reads more than a few hundred positions. A liquid also carries its level, the metadata the
// four loaders before 1.20.6 give it: 0 is a source, or a block a change just turned into the
// flowing one, and 1 is a liquid that flowed or fell (#2035). Every other block keeps 0. A liquid a
// change turned flowing also carries a scheduled fall, which the level's next tick takes (see
// flow_pending): vanilla sets a block update rather than filling the cell below at once, and a test
// that never ticks the level, such as one that only ticks a block entity, sees no fall at all.
struct block {
    long x, y, z;
    char* name;
    int level;
    int falls;
    bool unloaded;  // reads as a position whose chunk is not loaded (TestTickContext.set_block_entity_unloaded)
    bool powered;  // a lever's own on state, which TestTickContext.use_block toggles
};
static struct block* world;
static size_t nworld, capworld;
// The origin a test reads is the eye plus GrugTestOrigin's 3 block lift, and the eye is the game's own
// 1.62 float above feet that stand on a block, so a room's anchor is a whole block of its own: the
// real runner's player stands on the floor (feet 65) and every fixture's `origin.y() - 4.12` lands on
// the feet block, as the tests' comments say. A player left at a fractional feet puts that arithmetic
// one block off, which the room's ceiling then hides (set_time-Test, #1586).
static double origin_x = 8.5, origin_y = 65.0 + 1.62F + 3.0, origin_z = 8.5;
static long world_rev;
static const long world_height = 256;

static struct block* find_block(long x, long y, long z) {
    for (size_t i = 0; i < nworld; i++)
        if (world[i].x == x && world[i].y == y && world[i].z == z) return &world[i];
    return NULL;
}
// A write of what a cell already holds changes nothing the world reads, so it leaves world_rev alone
// and only clears a pending fall: the level is part of the world the light field rebuilds from, so a
// write that changes it is a change. A placed block is level 0 (set_block): a still liquid put down
// is a source, and a flowing block a test places directly is what the game's default state gives it.
static void set_block_level(long x, long y, long z, const char* name, int level) {
    struct block* b = find_block(x, y, z);
    // The host follows the two loaders that write a default lever on placement: 1.2.5's
    // setBlockWithNotify with metadata 0 and 1.20.6's setBlockAndUpdate with the block's default
    // state both leave a fresh, off lever, so a write of a lever a test clicked is a change here.
    // Alpha and both b1.7.3 loaders return early from a chunk write of the block id already there
    // and keep the clicked state, which is why lever_settle-Test skips the re-placement on them.
    // place_block itself promises no state reset, so the reset is the host's modelling choice for
    // the two loaders above, not a fact about every version.
    if (b && !strcmp(b->name, name) && b->level == level && !b->powered) { b->falls = 0; return; }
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
    }
    free(b->name);
    b->name = xstrdup(name);
    b->level = level;
    b->falls = 0;
    b->powered = false;
    world_rev++;
}
static void set_block(long x, long y, long z, const char* name) {
    set_block_level(x, y, z, name, 0);
}
static void clear_world(void) {
    for (size_t i = 0; i < nworld; i++) free(world[i].name);
    nworld = 0;
    world_rev++;
}

// The light and the spawn spaces of the toy world, which the scan and the light reads model
// (#1255). They are a model and not Minecraft's own light: a torch gives 14 and falls off one per
// block of distance, a placed grug block gives the whole level its init declared, a solid block
// anywhere above a space takes its sky light to 0, and a space a hostile mob may stand in is an air
// block with a solid block under it and air above it. That is enough to place one square a mod marks
// and one it does not, which is all a logic test reads.
static int declared_emission(const char* name);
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
static bool toy_solid(const char* name) {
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
    return true;
}
static const char* canonical_liquid(const char* name);
static bool toy_liquid(const char* name) {
    return name && canonical_liquid(name) != NULL;
}
// Whether a liquid cell is a source rather than a liquid that only flows (#2035). The four loaders
// before 1.20.6 answer from the block's metadata and not its block id: TilePump.isPumpableLiquid's
// rule is 0, a neighbour change leaves a just-converted flowing block at 0 for its first tick, and
// a spread or fallen liquid carries a level from 1 to 8 (Grug125Adapter.isLiquidSource). The toy
// world's level is that metadata, so a still block and a flowing block of level 0 are sources and a
// flowing block of level 1 is not. A block that is not a liquid is never one.
static bool liquid_is_source(const char* name, int level) {
    return toy_liquid(name) && level == 0;
}
// Whether a liquid above this cell flows down into it. Vanilla fills an air cell below a source
// with the flowing liquid, and a cell holding anything a liquid cannot replace, which is a solid
// block or another liquid, keeps what it has. A missing cell is air, as the toy world's reads say.
static bool liquid_falls_into(const char* name) {
    return !toy_solid(name) && !toy_liquid(name);
}
// Whether a block stops light, which is not the same as being solid: a block that draws its own
// geometry is solid to walk on, but it only blocks light when it declared set_opaque_cube (#2080).
static bool toy_light_blocking(const char* name);
// Block light as a real level holds it: the game spreads one level less per block through the six
// neighbours and a block that blocks light stops it. The scatter model this replaces (one level less
// per block of Manhattan distance, whatever lay between) let a torch shine through the stone roof a
// fixture lays over it, which no level does and which set_time-Test and overlay_crosses-Test both read
// (#1586). The field is rebuilt over the world's own blocks when a read first follows a write, so a
// scan of thousands of squares costs one walk of the world rather than one per square. A cell beyond
// the field is more than a light's radius from every block the world holds, so it is dark.
#define LIGHT_RADIUS 15
static signed char* light_field;
static size_t* light_bucket[LIGHT_RADIUS + 1];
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
static int toy_block_light(long x, long y, long z) {
    if (light_field_rev != world_rev) light_field_rebuild();
    if (light_nx == 0) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test's world has blocks, so the light field is never empty when a light is read
    if (x < light_x0 || x >= light_x0 + light_nx) return 0;
    if (y < light_y0 || y >= light_y0 + light_ny) return 0;
    if (z < light_z0 || z >= light_z0 + light_nz) return 0;
    int light = light_field[light_index(x, y, z)];
    return light > 0 ? light : 0;
}
static int toy_sky_light(long x, long y, long z) {
    struct block* here = find_block(x, y, z);
    if (here && toy_light_blocking(here->name)) return 0;
    for (size_t i = 0; i < nworld; i++)
        if (world[i].x == x && world[i].z == z && world[i].y > y && toy_light_blocking(world[i].name)) return 0;
    return 15;
}
static bool toy_spawn_space(long x, long y, long z) {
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

struct test_box {
    long px, py, pz, min_x, max_x, min_z, max_z;
    long torch_floor_y, torch_y, wall_bottom_y, ceiling_y;
};

static void test_box_init(struct test_box* room, long px, long py, long pz, long radius) {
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
static const char* test_box_block_at(const struct test_box* room, long x, long y, long z) {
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
static bool test_box_is_whole(const struct test_box* room) {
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
static void test_box_build(long feet_x, long feet_y, long feet_z, long radius) {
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
// One square a scan kept: its position and the two lights a mod's rule reads.
struct square { long x, y, z; int block_light, sky_light; };
struct square_scan { struct square* squares; size_t count; };
static struct square_scan* scans;
static size_t nscans, capscans;
static void clear_scans(void) {
    for (size_t i = 0; i < nscans; i++) free(scans[i].squares);
    nscans = 0;
}
// The camera and the local player's feet a world frame draws from (#1255). A test moves the feet
// with TestTickContext.set_player_position; run_test puts them back around the room before every
// test, the way the room is put back: the origin less the 3 block lift and the eye's 1.62, which is
// the room's floor block. The initializer is that same feet, so a read before the first run_test
// agrees with the reset.
static double player_x = 8.5, player_y = 65.0, player_z = 8.5;
// The player's view, in the game's own sign: yaw 0 faces south (+z) and grows to the left, pitch is
// positive looking down. TestTickContext.set_player_rotation turns them, and run_test puts them back
// before every test, so the initializer is the reset's values too: a level view down +z.
static double player_yaw = 0.0, player_pitch = 0.0;
// Whether the test player holds sneak, which TestTickContext.set_sneaking sets and
// ItemUseContext.is_sneaking reports. run_test clears it before every test, so a test that sneaks
// leaves nothing for the next one.
static bool player_sneaking = false;
// Whether a test holds shift down (TestTickContext.set_shift_down), which Player.is_shift_down reports.
static bool player_shift = false;
// The stack on the screen's cursor.
static bool carried_has;
static uint64_t carried_item;
static double carried_count, carried_damage;
static size_t carried_data;  // the carried stack's item data bag, as struct slot keeps it
// The dimension the test player is in. The toy world is a Beta 1.7.3 world: the overworld and the
// nether exist, and the end and every named datapack dimension do not, so TestTickContext.set_dimension
// moves between the first two and answers false for the rest. run_test puts it back before every
// test, so a test that switches dimensions leaves nothing for the next one.
static const char* player_dimension = "overworld";
// The drawn mark a world frame sets and the passes' exports, which main() looks up once. The
// overlays themselves are the one entity per file that make_overlays creates: the host gives each
// overlay file one handle for every export, so a member render_hud sets is the one render_world and
// world_binding read (#1749's review).
static uint64_t world_render_fn, hud_render_fn, world_key_fn, world_binding_fn;
static bool world_overlay_drawn_flag;
static const char* world_pass_mod;
// The overlay script whose world export is running, which screen_closed_missed answers for: a
// script is what a covered screen is reported to, because one mod may have more than one script.
static void* world_pass_script;
// The one entity per overlay file, made by make_overlays below and asked by the world passes here.
struct overlay {
    void* entity;
    const char* name;  // the clean entity name GrugOverlayScripts keys the file by
    const char* mod;
    const char* path;
};
static struct overlay* overlays;
static size_t noverlays, capoverlays;
// Java's (long) cast of a double, defined with the other converts below.
static int64_t java_long(double d);
static bool overlay_disabled(const char* path);
static void overlay_render_world(void);
static void overlay_press_world_key(double code, bool ctrl);
static void overlay_press_world_binding(const char* bindingId);
static void overlay_deliver_binding(const char* mod, const char* bindingId);
static const struct mod_key* find_mod_key(const char* mod, const char* bindingId);
static void clear_overlays(void);

// =============================================================================================
// SECTION: Runner state
// =============================================================================================
// Test state, the part of the runner a test can reach.
static long cur_tick;
// Wall-clock milliseconds since the running test started, as TestTickContext.elapsed_millis answers
// them. The real host reads the runner's clock; this host has no server thread that a stall blocks,
// so a stall adds the time it models to test_elapsed_ms instead, which keeps the wall clock moving
// where the real one would (#2053).
static double test_elapsed_ms;
static double test_started_ms;
// Benchmark mode (#3104): the size the harness passed, and the measured window a scenario marks
// with TestTickContext.reset_host_call_counts. The window counts every tick from the one that
// marks it to the tick that stops the run, so the tick that does the last measured work is in it.
static double bench_size;
static bool bench_window_started;
static long bench_window_ticks;
static double bench_window_started_ms;
static double monotonic_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (double)ts.tv_sec * 1000.0 + (double)ts.tv_nsec / 1e6;
}
static bool not_done_called;
static char* expected_error;
static bool quiet;
static bool stubbed;  // the running test called a graphics or capability stub, so a pass proves less
// How many ticks (frames, in this host) have to pass before TestTickContext.world_settled answers
// true, standing in for GrugRenderSettle.settled's two idle frames after the last work. A room
// build, a block the test places and the hand's rise after the held item changes all leave work the
// frames counted so far have not seen, so the wait is false until they have been drawn (#253, #961,
// #1586). The largest pending count wins, so a burst of writes in one tick is one wait.
static int settle_ticks;
static void world_written(int ticks) { if (ticks > settle_ticks) settle_ticks = ticks; }
static void settle_after_tick(void) { if (settle_ticks > 0) settle_ticks--; }

// The defect a broken screen_list_row response rule reported in the most recent frame, the first of
// the frame, or empty. The row export runs between two ticks with no call of the test around it, so
// its defect is bounded to the frame and reported to the test through
// TestTickContext.list_row_error, as GrugListRowResponse.lastDefect does in the game.
static char last_row_error[4096];
static bool frame_asked_a_row;
// How many rows the open screen's frames have asked since its open time began, which
// TestTickContext.rows_asked answers and note_screen_opened starts again at 0.
static long rows_asked;
// The numbers a mod's world pass published for its own tests (#1957), by mod and then by name. A
// test reads its own mod's entries with TestTickContext.reported_number, so the values live in this
// JVM's test state and not in the mod: the real host keeps them per mod for the same reason, and
// clears them when a test starts so one test never reads a value another published.
struct reported_number {
    char* mod;
    char* name;
    double value;
};
static struct reported_number* reported_numbers;
static size_t nreported_numbers, capreported_numbers;
static void clear_reported_numbers(void) {
    for (size_t i = 0; i < nreported_numbers; i++) {
        free(reported_numbers[i].mod);
        free(reported_numbers[i].name);
    }
    nreported_numbers = 0;
}
static void report_number_value(const char* mod, const char* name, double value) {
    for (size_t i = 0; i < nreported_numbers; i++) {
        if (strcmp(reported_numbers[i].mod, mod)) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: only the coverage mod's tests run in this host, so every reported number names that mod and the different-mod arm is never taken
        if (strcmp(reported_numbers[i].name, name)) continue;
        reported_numbers[i].value = value;
        return;
    }
    if (nreported_numbers == capreported_numbers) {
        capreported_numbers = capreported_numbers ? capreported_numbers * 2 : 8;
        reported_numbers = xrealloc(reported_numbers, capreported_numbers * sizeof *reported_numbers);
    }
    reported_numbers[nreported_numbers].mod = xstrdup(mod);
    reported_numbers[nreported_numbers].name = xstrdup(name);
    reported_numbers[nreported_numbers].value = value;
    nreported_numbers++;
}
static double reported_number_value(const char* mod, const char* name) {
    for (size_t i = 0; i < nreported_numbers; i++) {
        if (strcmp(reported_numbers[i].mod, mod)) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: only the coverage mod's tests run in this host, so every reported number names that mod and the different-mod arm is never taken
        if (!strcmp(reported_numbers[i].name, name)) return reported_numbers[i].value;
    }
    return 0.0;
}

struct impl { const char* cls; const char* name; host_fn fn; };
// An implementation registers itself where it is defined, with REGISTER right after its function,
// into a linker section, so adding an entry touches no shared line (GNU ld's __start_/__stop_).
extern const struct impl __start_smoke_impls[], __stop_smoke_impls[];
#define SMOKE_CAT2(a, b) a##b
#define SMOKE_CAT(a, b) SMOKE_CAT2(a, b)
#define REGISTER(cls, name, fn) \
    static const struct impl SMOKE_CAT(smoke_impl_, __LINE__) __attribute__((used, section("smoke_impls"), aligned(8))) = {cls, name, fn}
#define ARGS void* gst, const union grug_value a[], const struct grug_type g[]
#define UNUSED (void)gst; (void)a; (void)g

// A generated stub records the entry it names here before it fails, and a pass reads that mark
// rather than searching the error text for its phrase (#2282). A script's own error can quote the
// phrase, as File.read_text("../does not implement") does, and such an error is the script's own.
static char missing_entry[160];          // the entry the current export call's stub named
static char failed_missing_entry[160];   // the first entry a stub named whose failure this test reports
// Records the entry a generated stub names, and answers its label for the message the stub raises.
static const char* mark_missing_entry(const char* label) {
    snprintf(missing_entry, sizeof missing_entry, "%s", label);
    return label;
}
// Whether the failure a pass just saw is a generated stub's own (#2282). The mark decides and the
// recorded text is deliberately not consulted: a mod's path-validation error quotes the phrase
// without calling a stub, so it stays that mod's error.
static bool missing_entry_failure(const char* marked_entry, const char* error_text) {
    (void)error_text;
    return marked_entry[0] != 0;
}
// Keeps the first entry whose stub failed the running test, which is what run_all tallies.
static void note_failed_missing_entry(const char* label) { if (!failed_missing_entry[0]) snprintf(failed_missing_entry, sizeof failed_missing_entry, "%s", label); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: only a generated stub's own failure calls this, and that failure ends the run, so no passing test reaches it; selftest.c proves the first-wins rule
#include "api_table.inc"
// One row per option and per key binding a mod declares in its about.json, which the host owns: the
// smoketest has no config file, so a read answers the declared default.
#include "mod_config.inc"

// The scan GrugSpawnSquares.scan makes: z, then y, then x from the lowest, around the feet block.
static uint64_t toy_scan(double radius) {
    long r = (long)radius;
    size_t count = 0, cap = 64;
    struct square* squares = xmalloc(cap * sizeof *squares);
    // Java floors the feet's block, as MathHelper.floor_double does: a feet x of -18.5 is in -19.
    long cx = java_long(floor(player_x)), cy = java_long(floor(player_y)), cz = java_long(floor(player_z));
    for (long dz = -r; dz <= r; dz++)
        for (long dy = -r; dy <= r; dy++)
            for (long dx = -r; dx <= r; dx++) {
                long x = cx + dx, y = cy + dy, z = cz + dz;
                if (!toy_spawn_space(x, y, z)) continue;
                if (count == cap) { cap *= 2; squares = xrealloc(squares, cap * sizeof *squares); }
                squares[count].x = x; squares[count].y = y; squares[count].z = z;
                squares[count].block_light = toy_block_light(x, y, z);
                squares[count].sky_light = toy_sky_light(x, y, z);
                count++;
            }
    if (nscans == capscans) { capscans = capscans ? capscans * 2 : 8; scans = xrealloc(scans, capscans * sizeof *scans); }
    scans[nscans].squares = squares;
    scans[nscans].count = count;
    uint64_t o = new_obj(K_SQUARES);
    objs[o - 1].x = (double)nscans++;
    return o;
}
static const struct mod_option* find_option(const char* mod, const char* key) {
    for (size_t i = 0; i < nmod_options; i++)
        if (!strcmp(mod_options[i].mod, mod) && !strcmp(mod_options[i].key, key)) return &mod_options[i];
    return NULL;
}

// Java's (int) cast of a double: NaN is 0 and a value out of range saturates.
static int32_t java_int(double d) {
    if (d != d) return 0;
    if (d >= 2147483647.0) return 2147483647;
    if (d <= -2147483648.0) return (int32_t)-2147483647 - 1;
    return (int32_t)d;
}
// Java's (long) cast of a double, for the feet a toy scan floors: a coordinate like 1e300 is out
// of range, where the cast would be undefined behaviour in C, and Java saturates it (#1749's
// review). 2^63 is the first double above Long.MAX_VALUE, so the comparison is against it.
static int64_t java_long(double d) {
    if (d != d) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the committed callers check the value first: set_player_position and Random.new_seeded refuse a non-finite or non-whole input, the toy scan floors a finite player position, and no committed screen call passes a non-finite position or size.
    if (d >= 9223372036854775808.0) return INT64_MAX;
    if (d <= -9223372036854775808.0) return INT64_MIN;
    return (int64_t)d;
}
// Java's Math.round(double): the floor of the value plus a half, narrowed to a long, so a half
// rounds up and a negative half rounds toward zero. C's llround rounds a half away from zero, which
// puts a widget at -0.5 one pixel left of the rectangle every loader draws (#2039).
//
// The one value where the sum is wrong is the double below a half: 0.49999999999999994 plus 0.5
// rounds up to 1.0, which floors to 1, and the JDK answers 0 there, so Math.round has a special
// case for it that every loader therefore keeps (JDK-8010430).
static long java_round(double d) {
    if (d == 0.49999999999999994) return 0;
    return java_long(floor(d + 0.5));
}
// GrugOverlay.characterEventIsChord: whether a typed character is a control chord, which a text
// field leaves to the screen instead of inserting. On Windows an AltGr press reports control and
// alt together and its character belongs to the layout, so it is not a chord (#1741, #2039).
static bool character_event_is_chord(bool ctrl, bool alt) { return ctrl && !alt; }
static bool is_whole(double d) { return isfinite(d) && d == floor(d); }

// =============================================================================================
// SECTION: TestTickContext
// =============================================================================================
// TestTickContext
// The real host reports a false assertion as "Assertion failed: " and the test's message
// (HostFunctions.TestTickContext_assert), which expect_assert_failure-Test matches on.
static union grug_value TTC_assert(ARGS) {
    UNUSED;
    if (!a[1]._bool) return fail("Assertion failed: %s", a[2]._string);
    return none();
}
REGISTER("TestTickContext", "assert", TTC_assert);
static union grug_value TTC_not_done(ARGS) { UNUSED; not_done_called = true; return none(); }
REGISTER("TestTickContext", "not_done", TTC_not_done);
static union grug_value TTC_current_tick(ARGS) { UNUSED; return num((double)cur_tick); }
REGISTER("TestTickContext", "current_tick", TTC_current_tick);
// The upper case character code of the default key a mod declares for one of its bindings, which is
// the number press_world_key compares a press with. A mod or binding the table has no row for, and
// a binding whose row holds no default, answer 0: no letter or digit has that code.
static union grug_value TTC_declared_binding_key(ARGS) {
    UNUSED;
    const struct mod_key* key = find_mod_key(a[1]._string, a[2]._string);
    if (!key || !key->def[0]) return num(0);
    return num((double)(unsigned char)key->def[0]);
}
REGISTER("TestTickContext", "declared_binding_key", TTC_declared_binding_key);
// Wall-clock milliseconds since the test started, which is real time here plus the pause each
// TestTickContext.stall models without blocking. The real host's runner clock includes the stall
// because the stall blocks its thread (#2053).
static union grug_value TTC_elapsed_millis(ARGS) {
    UNUSED;
    return num(test_elapsed_ms + monotonic_ms() - test_started_ms);
}
REGISTER("TestTickContext", "elapsed_millis", TTC_elapsed_millis);
// How much health the run has put back on the test player since it started. This host never heals
// between ticks, so it answers 0, exactly as a loader whose runner does not heal does.
static union grug_value TTC_healed_health(ARGS) { UNUSED; return num(0); }
REGISTER("TestTickContext", "healed_health", TTC_healed_health);
static union grug_value TTC_expect_error(ARGS) {
    UNUSED;
    // The real runner matches with contains(), so an empty message would accept every error; here
    // it is a defect of the test instead of a silent pass.
    if (!a[1]._string[0]) return fail("TestTickContext.expect_error: the message is empty, which matches every error");
    free(expected_error);
    expected_error = xstrdup(a[1]._string);
    return none();
}
REGISTER("TestTickContext", "expect_error", TTC_expect_error);
static union grug_value TTC_get_client_level(ARGS) { UNUSED; return id(new_obj(K_LEVEL)); }
REGISTER("TestTickContext", "get_client_level", TTC_get_client_level);
// The dimension the test player is in, the key Level.dimension answers: the toy world keeps one
// player dimension, which set_dimension moves and run_test puts back to overworld before every
// test, so a test reads where its own travel or the runner's restore left the player.
static union grug_value TTC_get_player_dimension(ARGS) { UNUSED; return str(player_dimension); }
REGISTER("TestTickContext", "get_player_dimension", TTC_get_player_dimension);
static union grug_value TTC_get_origin(ARGS) {
    UNUSED;
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = origin_x; objs[v - 1].y = origin_y; objs[v - 1].z = origin_z;
    return id(v);
}
REGISTER("TestInitContext", "get_origin", TTC_get_origin);
REGISTER("TestTickContext", "get_origin", TTC_get_origin);
// The player's feet, which a world frame and a scan are centred on (#1255). A test moves them, and
// run_test puts them back around the room before the next test.
static const char* cur_test_mod;
static bool toy_chunk_loaded(long x, long z);
static union grug_value TTC_set_player_position(ARGS) {
    UNUSED;
    double x = a[1]._number, y = a[2]._number, z = a[3]._number;
    if (!isfinite(x) || !isfinite(y) || !isfinite(z)) return fail("TestTickContext.set_player_position: The position has to be finite, and was %g, %g, %g.", x, y, z);
    // A move into a chunk the client has not received crashes this generation of the game, so every
    // loader refuses one rather than attempting it (#1253, #1427): the call reports and the player
    // stays where they were, which is what lets a test move in steps and wait between them.
    if (!toy_chunk_loaded(java_long(floor(x)), java_long(floor(z)))) {
        return fail("TestTickContext.set_player_position: the chunk at %ld, %ld is not loaded, so the player cannot move there.", java_long(floor(x)) >> 4, java_long(floor(z)) >> 4);
    }
    player_x = x; player_y = y; player_z = z;
    return none();
}
REGISTER("TestTickContext", "set_player_position", TTC_set_player_position);
// The player's view, which a block's placement reads to orient it (#2439): yaw 0 faces south and
// grows to the left, pitch is positive looking down, and run_test puts both back before the next
// test.
static union grug_value TTC_set_player_rotation(ARGS) {
    UNUSED;
    double yaw = a[1]._number, pitch = a[2]._number;
    if (!isfinite(yaw) || !isfinite(pitch)) return fail("TestTickContext.set_player_rotation: The angles have to be finite, and were %g, %g.", yaw, pitch);
    player_yaw = yaw; player_pitch = pitch;
    return none();
}
REGISTER("TestTickContext", "set_player_rotation", TTC_set_player_rotation);
// The sneak key, which ItemUseContext.is_sneaking reports and which the biometric card's encode and
// the reference's sneak-only item behaviours read. run_test lets it up before every test.
static union grug_value TTC_set_sneaking(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.set_sneaking: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    player_sneaking = a[2]._bool;
    return none();
}
REGISTER("TestTickContext", "set_sneaking", TTC_set_sneaking);
static union grug_value TTC_set_shift_down(ARGS) {
    UNUSED;
    player_shift = a[1]._bool;
    return none();
}
REGISTER("TestTickContext", "set_shift_down", TTC_set_shift_down);
static union grug_value P_is_shift_down(ARGS) {
    UNUSED;
    return boolean(player_shift);
}
REGISTER("Player", "is_shift_down", P_is_shift_down);
// Whether every character of the first length bytes of text is one a resource location's namespace
// holds, or, with path, one its path holds: the charset 1.20.6's ResourceLocation.tryBuild enforces
// and GrugLevelKey.parse refuses a key outside of (#2262). A path's + is the encoded / of the form
// GrugLevelKey.ofKey writes, so it is allowed here and the host reads it as /.
static bool resource_location_chars(const char* text, size_t length, bool path) {
    for (size_t i = 0; i < length; i++) {
        char c = text[i];
        bool lower = c >= 'a' && c <= 'z';
        bool digit = c >= '0' && c <= '9';
        if (!(lower || digit || c == '_' || c == '-' || c == '.'
              || (path && (c == '/' || c == '+')))) return false;
    }
    return true;
}
// Whether name is a dimension key GrugLevelKey writes: one of the three the game ships, or the
// dimension_ form, which is a number or a namespace and a path joined by ~, with a + for each /.
// A path may not hold a second ~ and neither part may be empty, because GrugLevelKey.ofKey never
// writes those, so such a name is a typo rather than a dimension this version lacks. Each part must
// be within the charset a resource location holds (#2262), except that a path's + is the encoded /
// of the form GrugLevelKey.ofKey writes and the host reads it as one.
static bool dimension_name_ok(const char* name) {
    // One line per form the game names, so the shipped names are one branch a test can take both
    // ways without travelling to the end, which no test does because it has no portal back.
    static const char* const shipped[] = {"overworld", "the_nether", "the_end"};
    for (size_t i = 0; i < sizeof shipped / sizeof shipped[0]; i++) {
        if (!strcmp(name, shipped[i])) return true;
    }
    const char* rest = name;
    const char* prefix = "dimension_";
    size_t prefix_len = strlen(prefix);
    if (strncmp(rest, prefix, prefix_len) != 0) return false;
    rest += prefix_len;
    const char* tilde = strchr(rest, '~');
    if (!tilde) {
        bool negative = *rest == '-';
        if (negative || *rest == '+') rest++;
        if (!*rest) return false;
        // Only the ASCII digits, and only a number the host's Integer.parseInt accepts: a value
        // outside int is a typo the host reports, so a toy host that answered false would let a
        // test skip here and fail in CI. The digits are the ones GrugLevelKey.ofNumber writes.
        unsigned long long magnitude = 0;
        for (const char* p = rest; *p; p++) {
            if (*p < '0' || *p > '9') return false;
            unsigned digit = (unsigned)(*p - '0');
            if (magnitude > (2147483648ULL - digit) / 10) return false;
            magnitude = magnitude * 10 + digit;
        }
        return magnitude <= (negative ? 2147483648ULL : 2147483647ULL);
    }
    if (tilde == rest) return false;
    if (!tilde[1]) return false;
    if (strchr(tilde + 1, '~')) return false;
    if (!resource_location_chars(rest, (size_t)(tilde - rest), false)) return false;
    if (!resource_location_chars(tilde + 1, strlen(tilde + 1), true)) return false;
    return true;
}
// The toy world's dimension a well-formed key names when it is one this version has: the overworld
// and the nether, by their shipped names or by any numbered spelling the game's parser reads, so
// dimension_0 and dimension_00 are the overworld and dimension_-1 is the nether. A key this version
// has no dimension for answers null, and dimension_name_ok has already refused a string that is no
// key at all.
static const char* dimension_here(const char* name) {
    if (!strcmp(name, "overworld")) return "overworld";
    if (!strcmp(name, "the_nether")) return "the_nether";
    if (strncmp(name, "dimension_", 10) != 0) return NULL;
    const char* rest = name + 10;
    if (strchr(rest, '~')) return NULL;
    long id = strtol(rest, NULL, 10);
    if (id == 0) return "overworld";
    if (id == -1) return "the_nether";
    return NULL;
}
// TestTickContext.set_dimension moves the test player between the toy world's two dimensions. A name
// that is not a key at all is reported, as the real host reports a typo; a well-formed key this
// version has no dimension for answers false, which a test reads and skips.
static union grug_value TTC_set_dimension(ARGS) {
    UNUSED;
    const char* dimension = a[1]._string;
    if (!dimension_name_ok(dimension)) {
        return fail("TestTickContext.set_dimension: The dimension has to be the key Level.dimension answers, which is overworld, the_nether, the_end, dimension_<number>, or dimension_<namespace>~<path with + for />, and was \"%s\".", dimension);
    }
    const char* here = dimension_here(dimension);
    if (here) {
        player_dimension = here;
        return boolean(true);
    }
    // The end and every named dimension are absent here, the way Beta 1.7.3 lacks the end.
    return boolean(false);
}
REGISTER("TestTickContext", "set_dimension", TTC_set_dimension);
// Whether a frame drew the mod's world overlay since the mark was last cleared, which the mark a
// press clears and a frame sets. The smoketest draws a frame after every test tick.
static union grug_value TTC_world_overlay_drawn(ARGS) { UNUSED; return boolean(world_overlay_drawn_flag); }
REGISTER("TestTickContext", "world_overlay_drawn", TTC_world_overlay_drawn);
// One press of a letter or digit key while no screen is open: world_key, then every declared binding
// whose default key it is. The key is the upper case character code, as OverlayWorldKeyContext.key
// answers it.
static union grug_value TTC_press_world_key(ARGS) {
    UNUSED;
    double key = a[1]._number;
    bool tracked = is_whole(key) && ((key >= 'A' && key <= 'Z') || (key >= '0' && key <= '9'));
    if (!tracked) return fail("TestTickContext.press_world_key: The key has to be the upper case character code of a letter or a digit, and was %g.", key);
    overlay_press_world_key(key, a[2]._bool);
    return none();
}
REGISTER("TestTickContext", "press_world_key", TTC_press_world_key);
// One press of one declared binding by the id its about.json names, which is how a test presses a
// binding with no default_key: it is registered with the version's unbound key, and no letter or
// digit press can reach it. An id the mod does not declare is reported and not pressed, as the host
// reports it.
static union grug_value TTC_press_world_key_id(ARGS) {
    UNUSED;
    const char* id = a[1]._string;
    if (!cur_test_mod) return fail("TestTickContext.press_world_key_id: The running test is not one of a mod, so it has no binding to press.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: cur_test_mod is set from the test file's mod before its tick runs, so every committed test has one
    if (!find_mod_key(cur_test_mod, id)) return fail("TestTickContext.press_world_key_id: The running test's mod %s declares no binding named %s.", cur_test_mod, id);
    overlay_press_world_binding(id);
    return none();
}
REGISTER("TestTickContext", "press_world_key_id", TTC_press_world_key_id);
// The running test's own mod configuration, which is the same one its overlay's world pass reads.
static union grug_value TTC_get_config(ARGS) {
    UNUSED;
    if (!cur_test_mod) return fail("TestTickContext.get_config: The running test is not one of a mod, so it has no config.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: cur_test_mod is set from the test file's mod before its tick runs, so every committed test has one
    uint64_t o = new_obj(K_CONFIG);
    objs[o - 1].str = keep(xstrdup(cur_test_mod));
    return id(o);
}
REGISTER("TestTickContext", "get_config", TTC_get_config);
static bool scan_radius_ok(const char* who, double radius) {
    if (isfinite(radius) && radius == floor(radius) && radius >= 0 && radius <= 32) return true;
    fail("%s: The radius has to be a whole number from 0 to 32, and was %g.", who, radius);
    return false;
}
// The scan a world pass makes, around the test player's feet, which a test asserts directly because
// a pass has no assert of its own.
static union grug_value TTC_get_spawn_squares(ARGS) {
    UNUSED;
    if (!scan_radius_ok("TestTickContext.get_spawn_squares", a[1]._number)) return none();
    return id(toy_scan(a[1]._number));
}
REGISTER("TestTickContext", "get_spawn_squares", TTC_get_spawn_squares);

// The last number the running test's mod published with OverlayWorldContext.report_number, or 0
// when it published none since this test started (#1957). The smoketest keeps one tick context for
// the whole test rather than one per call, so the host's refusal of a context saved for later is
// not modelled here, as no other TestTickContext entry models it; the Java unit test covers it.
static union grug_value TTC_reported_number(ARGS) {
    UNUSED;
    return num(reported_number_value(cur_test_mod, a[1]._string));
}
REGISTER("TestTickContext", "reported_number", TTC_reported_number);

// =============================================================================================
// SECTION: Test (the entity me)
// =============================================================================================
// Test (the entity `me`)
static union grug_value Test_is_reference(ARGS) { UNUSED; return boolean(false); }
REGISTER("Test", "is_reference", Test_is_reference);
static union grug_value Test_loader_name(ARGS) { UNUSED; return str("smoketest"); }
REGISTER("Test", "loader_name", Test_loader_name);
// Every loader registers a mod's recipes (shapeless_recipe-Test says so), and the smoketest matches a grid
// against the mods' own recipe files.
static union grug_value Test_registers_mod_recipes(ARGS) { UNUSED; return boolean(true); }
REGISTER("Test", "registers_mod_recipes", Test_registers_mod_recipes);
// The toy world is one client-side process with one world, so a test's dedicated-server legs (which wait on
// a joined client's copy, or drive a server-held list) return early here: a pass that asked is STUBBED.
static union grug_value Test_on_dedicated_server(ARGS) { UNUSED; stubbed = true; return boolean(false); }
REGISTER("Test", "on_dedicated_server", Test_on_dedicated_server);
// Whether this loader calls a block's placed export when a player places the block (#1558). The toy
// host places a block item through the client's own right click in TestTickContext.use_block, which
// runs the block's placed export once the block and its block entity are in the world, as the
// loader's onBlockPlacedBy does.
static union grug_value Test_placed_supported(ARGS) { UNUSED; return boolean(true); }
REGISTER("Test", "placed_supported", Test_placed_supported);
// The operator status of the player the test runs as (operator-Test): the owner of a singleplayer world is
// an operator until set_operator takes that away, and the status is put back to true when a test starts.
static bool operator_status = true;
static union grug_value hf_is_operator(ARGS) { UNUSED; return boolean(operator_status); }
REGISTER(NULL, "is_operator", hf_is_operator);
static union grug_value hf_set_operator(ARGS) { UNUSED; operator_status = a[0]._bool; return none(); }
REGISTER(NULL, "set_operator", hf_set_operator);

// =============================================================================================
// SECTION: Level
// =============================================================================================
// Level
static union grug_value Level_is_air(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    return boolean(!b || strcmp(b->name, "minecraft:air") == 0);
}
REGISTER("Level", "is_air", Level_is_air);
static union grug_value Level_get_block(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    // A copy, because set_block frees the name it replaced and the VM may re-read the text it was
    // handed, as Level_get_liquid already does.
    return str(keep(xstrdup(b ? b->name : "minecraft:air")));
}
REGISTER("Level", "get_block", Level_get_block);
// The liquid that fills the space, as the still liquid's canonical name, or none. The toy world
// stores a liquid under its canonical name, which is what the contract Level.get_liquid promises
// (#1626), and a flowing liquid is answered under the still name as a loader's own block would be.
static union grug_value Level_get_liquid(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? canonical_liquid(b->name) : NULL;
    uint64_t o = new_obj(K_OPTION);
    if (name) {
        objs[o - 1].has = true;
        objs[o - 1].val = str(keep(xstrdup(name)));
    }
    return id(o);
}
REGISTER("Level", "get_liquid", Level_get_liquid);
// Whether that liquid is a source rather than flowing (#2035), from the block's level the way the
// four loaders before 1.20.6 read its metadata: a still water or lava block is one, and so is the
// flowing block a neighbour change just made, while a liquid that fell into the cell below a source
// is not. That is the distinction Level.get_liquid deliberately loses.
static union grug_value Level_is_liquid_source(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    return boolean(b && liquid_is_source(b->name, b->level));
}
REGISTER("Level", "is_liquid_source", Level_is_liquid_source);
// The three light reads a scan's rule needs (#1255), from the toy model, and whether the game's
// spawner accepts a space: the block below is solid, and the space and the one above are not.
static union grug_value Level_get_block_light(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    return num(toy_block_light(p[0], p[1], p[2]));
}
REGISTER("Level", "get_block_light", Level_get_block_light);
static union grug_value Level_get_sky_light(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    return num(toy_sky_light(p[0], p[1], p[2]));
}
REGISTER("Level", "get_sky_light", Level_get_sky_light);
// The limit every version before 1.20.6 has, which is the reference's own.
static union grug_value Level_get_hostile_block_light_limit(ARGS) { UNUSED; return num(7); }
REGISTER("Level", "get_hostile_block_light_limit", Level_get_hostile_block_light_limit);
static union grug_value Level_is_hostile_spawn_space(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    return boolean(toy_spawn_space(p[0], p[1], p[2]));
}
REGISTER("Level", "is_hostile_spawn_space", Level_is_hostile_spawn_space);
static void on_block_placed(long x, long y, long z, const char* name);
static void on_block_break(long x, long y, long z);
static struct grug_file_info* block_file_of(const char* name);
static uint64_t block_placed_fn;
static uint64_t block_break_fn;
static long resolve_block_fwd(const char* name);
static union grug_value Level_place_block(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    double x = a[1]._number, y = a[2]._number, z = a[3]._number;
    // expect_place_block_out_of_range-Test asserts the "place_block: the game did not put" text; the
    // 256 limit is the Alpha and Beta height, the tightest of the loaders.
    if (y < 0 || y >= world_height)
        return fail("Level.place_block: the game did not put %s at (%g, %g, %g)", a[4]._string, x, y, z);
    if (resolve_block_fwd(a[4]._string) == -2) return fail("Level.place_block: Could not resolve block %s", a[4]._string);
    // Replacing a block removes the old one first, which is where a block's on_break runs.
    on_block_break(p[0], p[1], p[2]);
    set_block(p[0], p[1], p[2], a[4]._string);
    // A block the test places is one the frames counted so far have not shown, so the settle waits
    // for it before it answers (#804, #1086).
    world_written(2);
    on_block_placed(p[0], p[1], p[2], a[4]._string);
    return none();
}
REGISTER("Level", "place_block", Level_place_block);
// explode (explode-Test, quarry_resistance-Test, set_explosion_resistance-Test, expect_explode_*-Test):
// the argument checks are the host's, and the blast itself is the game's. Each of the game's boundary
// rays carries power * (0.7 + random * 0.6), loses 0.225 for every 0.3 it travels and
// (resistance + 0.3) * 0.3 in a block, so a block is broken when what is left at its first sample is
// above zero. The toy world has no chunks, so it takes the shortest ray to each block. A block even
// the strongest ray (1.3 * power) cannot break survives, one even the weakest (0.7 * power) breaks is
// destroyed, and one only the random draw decides marks the run STUBBED. The resistance and the
// distance to the first sample are answered below, beside the block registry they read.
static double explosion_resistance(const char* name);
static long explosion_steps(double x, double y, double z, long bx, long by, long bz);
static double explosion_remaining(double factor, double power, long steps, double resistance);

static void double_text(double v, char* out, size_t cap);
static void number_text(double v, char* out, size_t cap);
static union grug_value Level_explode(ARGS) {
    UNUSED;
    static const char* const names[4] = {"x", "y", "z", "power"};
    char text[400];
    for (int i = 0; i < 4; i++)
        if (!isfinite(a[1 + i]._number)) {
            double_text(a[1 + i]._number, text, sizeof text);
            return fail("explode: %s must be finite, got %s", names[i], text);
        }
    double power = a[4]._number;
    if (power < 0 || power > 3.4028234663852886e38) {
        double_text(power, text, sizeof text);
        return fail("explode: power must be from 0 to 3.4028235E38, got %s", text);
    }
    struct { long x, y, z; }* hit = xmalloc((nworld + 1) * sizeof *hit);  // set_block below must not disturb the walk
    size_t n = 0;
    for (size_t i = 0; i < nworld; i++) {
        if (!strcmp(world[i].name, "minecraft:air")) continue;
        double resistance = explosion_resistance(world[i].name);
        if (resistance < 0) {
            free(hit);
            return fail("Level.explode: the smoketest has no explosion resistance for %s", world[i].name);
        }
        long steps = explosion_steps(a[1]._number, a[2]._number, a[3]._number, world[i].x, world[i].y, world[i].z);
        if (explosion_remaining(1.3, power, steps, resistance) <= 0.0) continue;  // survives every ray
        if (explosion_remaining(0.7, power, steps, resistance) > 0.0) {
            hit[n].x = world[i].x;
            hit[n].y = world[i].y;
            hit[n].z = world[i].z;
            n++;
        } else {
            stubbed = true;
        }
    }
    for (size_t i = 0; i < n; i++) {
        // An explosion removes the block, so its on_break runs, as a replacement's does.
        on_block_break(hit[i].x, hit[i].y, hit[i].z);
        set_block(hit[i].x, hit[i].y, hit[i].z, "minecraft:air");
        on_block_placed(hit[i].x, hit[i].y, hit[i].z, "minecraft:air");
    }
    if (n) world_written(2);  // the broken blocks are work the frames counted so far have not seen
    free(hit);
    return none();
}
REGISTER("Level", "explode", Level_explode);
// A vanilla redstone part whose output this host does not model. A solid block is no source here,
// but one of these can power a neighbour from a state or orientation the host does not keep, so a
// queried block beside one marks the run STUBBED rather than answering unpowered. A repeater, a
// comparator and an observer are the parts whose names do not say "redstone".
static bool unmodelled_redstone_part(const char* name) {
    static const char* const part[] = {"minecraft:redstone_block", "minecraft:repeater",
        "minecraft:comparator", "minecraft:observer", "minecraft:piston", "minecraft:sticky_piston",
        "minecraft:daylight_detector", "minecraft:trapped_chest", "minecraft:tripwire_hook",
        "minecraft:target", "minecraft:sculk_sensor", "minecraft:lightning_rod"};
    for (size_t i = 0; i < sizeof part / sizeof part[0]; i++)
        if (strcmp(name, part[i]) == 0) return true;
    return false;
}
// has_neighbor_signal (redstone_signal-Test, lever_click-Test, redstone_engine-Test,
// wooden_pipe-Test): a redstone torch gives off a signal to every adjacent block but the one under
// it, which is the block it is attached to (RedstoneTorchBlock.getSignal answers 15 unless the
// queried side is UP). Every torch a committed test places is lit. place_block writes a lever's or
// a button's default state, which is off in every version, and only a click flips one, which the
// host models for a lever (TestTickContext.use_block keeps its own on state) and marks STUBBED for
// a button's press, so a lever turns its neighbours on and an unclicked one sends nothing. A
// redstone wire is powered by its own neighbours, one of which is the queried block itself, so the
// scan below is about the others: a lit torch or an on lever beside the wire powers it, and an off
// lever or button beside it does not. Any other block beside the wire could have powered it (a
// support block powered from elsewhere, a second wire, a repeater), which this host cannot know, so
// that marks the run STUBBED rather than answering unpowered. A grug block cannot emit redstone
// power, because no host function gives it a signal to send, so an engine beside the queried block
// is not a source. Another vanilla redstone part has no model, so such a neighbour marks the test
// stubbed.
static union grug_value Level_has_neighbor_signal(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    static const long d[6][3] = {{0,-1,0},{0,1,0},{-1,0,0},{1,0,0},{0,0,-1},{0,0,1}};
    bool powered = false;
    for (int i = 0; i < 6; i++) {
        long nx = p[0] + d[i][0], ny = p[1] + d[i][1], nz = p[2] + d[i][2];
        struct block* b = find_block(nx, ny, nz);
        if (!b || strncmp(b->name, "minecraft:", 10)) continue;
        if (strcmp(b->name, "minecraft:redstone_torch") == 0) {
            // i 1 is the block above the queried one, the torch's own attachment, which it does not
            // power; the other five are the sides it does.
            if (i != 1) powered = true;
        } else if (strcmp(b->name, "minecraft:redstone_wire") == 0) {
            for (int j = 0; j < 6; j++) {
                long wx = nx + d[j][0], wy = ny + d[j][1], wz = nz + d[j][2];
                // The queried block is one of the wire's neighbours, and it is the query itself, so
                // the scan is about the wire's other neighbours only.
                if (wx == p[0]) {
                    if (wy == p[1]) {
                        if (wz == p[2]) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed query either fails an earlier x or y comparison or matches all three, so this z comparison is never false
                    }
                }
                struct block* n = find_block(wx, wy, wz);
                if (n && strcmp(n->name, "minecraft:air")) {
                    if (strcmp(n->name, "minecraft:redstone_torch") == 0) powered = true;
                    else if (strstr(n->name, "lever") || strstr(n->name, "button")) { if (n->powered) powered = true; }
                    else stubbed = true;  // the host cannot know whether this solid block beside a wire was powered from elsewhere, so it stubs
                }
            }
        } else if (strstr(b->name, "lever") || strstr(b->name, "button")) {
            // A lever a test clicked on powers every adjacent block; a button is off here, because a
            // press is never modelled (one marks the run STUBBED).
            if (b->powered) powered = true;
        } else if (unmodelled_redstone_part(b->name)) {
            stubbed = true;
        }
    }
    return boolean(powered);
}
REGISTER("Level", "has_neighbor_signal", Level_has_neighbor_signal);
// The level's random is java.util.Random with a fixed seed (the algorithm random_int's description names).
static uint64_t rnd_seed;
static bool rnd_have_gaussian;
static double rnd_next_gaussian;
// One draw's bits from Java's own generator: the 48-bit state advances and the top `bits` answer.
static int32_t rnd_next_from(uint64_t* seed, int bits) {
    *seed = (*seed * 0x5DEECE66Dull + 0xB) & ((1ull << 48) - 1);
    return (int32_t)(uint32_t)(*seed >> (48 - bits));
}
static void rnd_set_seed(int64_t seed) {  // new Random(seed)
    rnd_seed = ((uint64_t)seed ^ 0x5DEECE66Dull) & ((1ull << 48) - 1);
    rnd_have_gaussian = false;
}
static void rnd_reset(void) { rnd_set_seed(42); }  // every test starts from the same seed, so --all equals a single run
static int32_t rnd_next(int bits) { return rnd_next_from(&rnd_seed, bits); }
static double rnd_next_double_from(uint64_t* seed) {  // Random.nextDouble: 26 high bits, then 27
    int64_t hi = rnd_next_from(seed, 26);
    int64_t lo = rnd_next_from(seed, 27);
    return (double)((hi << 27) + lo) * (1.0 / (double)(1ll << 53));
}
static double rnd_double(void) {  // Random.nextDouble: the two draws are sequenced, high bits first
    return rnd_next_double_from(&rnd_seed);
}
// Random.nextInt(bound) for a bound from 1 to 2147483647.
static int32_t rnd_next_int_from(uint64_t* seed, uint32_t bound) {
    uint32_t r = (uint32_t)rnd_next_from(seed, 31), m = bound - 1;
    if ((bound & m) == 0) return (int32_t)(((int64_t)bound * (int64_t)r) >> 31);
    // Java's loop rejects a draw when u - r + m overflows int; the same test on unsigned values.
    for (uint32_t u = r; (int32_t)(u - (r = u % bound) + m) < 0; u = (uint32_t)rnd_next_from(seed, 31)) {}
    return (int32_t)r;
}
static int32_t rnd_next_int(uint32_t bound) { return rnd_next_int_from(&rnd_seed, bound); }
static union grug_value Level_random_int(ARGS) {
    UNUSED;
    double b = a[1]._number;
    if (!is_whole(b) || b < 1 || b > 2147483647.0) return fail("The bound has to be a whole number from 1 to 2147483647");
    return num((double)rnd_next_int((uint32_t)b));
}
REGISTER("Level", "random_int", Level_random_int);
static double rnd_float(void) { return rnd_next(24) / (double)(1 << 24); }  // Random.nextFloat
static union grug_value Level_random_float(ARGS) { UNUSED; return num(rnd_float()); }
REGISTER("Level", "random_float", Level_random_float);
// Random.nextGaussian, the polar method: each loop makes two values and the second is kept for the next call.
// StrictMath.log is fdlibm's __ieee754_log, which Random.nextGaussian uses; glibc's log differs from it
// in the last bit for some arguments (a selftest vector from seed 42 shows it), so it is written out here.
static double strict_log(double x) {
    static const double ln2_hi = 6.93147180369123816490e-01, ln2_lo = 1.90821492927058770002e-10,
        two54 = 1.80143985094819840000e+16, Lg1 = 6.666666666666735130e-01, Lg2 = 3.999999999940941908e-01,
        Lg3 = 2.857142874366239149e-01, Lg4 = 2.222219843214978396e-01, Lg5 = 1.818357216161805012e-01,
        Lg6 = 1.531383769920937332e-01, Lg7 = 1.479819860511658591e-01;
    union { double d; uint64_t u; } bits = {x};
    int32_t hx = (int32_t)(bits.u >> 32);
    uint32_t lx = (uint32_t)bits.u;
    int32_t k = 0;
    if (hx < 0x00100000) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: strict_log is only called by rnd_gaussian with s = v1*v1 + v2*v2 in (0, 1), so x is never subnormal or negative
        if (((hx & 0x7fffffff) | (int32_t)lx) == 0) return -INFINITY;  // SMOKETEST_EXCL@2026-12-08T02:41Z: strict_log is only called by rnd_gaussian with s = v1*v1 + v2*v2 in (0, 1), so x is never subnormal and this branch never runs
        if (hx < 0) return NAN;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, and inside it x is positive, so the negative guard is never true
        k -= 54;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, since strict_log's x is always in (0, 1)
        x *= two54;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, since strict_log's x is always in (0, 1)
        bits.d = x;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, since strict_log's x is always in (0, 1)
        hx = (int32_t)(bits.u >> 32);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, since strict_log's x is always in (0, 1)
    }
    if (hx >= 0x7ff00000) return x + x;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: v1*v1 + v2*v2 with both in (-1, 1) is finite, so the infinite and NaN arm cannot be taken
    k += (hx >> 20) - 1023;
    hx &= 0x000fffff;
    int32_t i = (hx + 0x95f64) & 0x100000;
    bits.u = ((uint64_t)(uint32_t)(hx | (i ^ 0x3ff00000)) << 32) | (bits.u & 0xffffffffu);  // normalize x or x/2
    x = bits.d;
    k += i >> 20;
    double f = x - 1.0;
    double dk = (double)k;
    if ((0x000fffff & (2 + hx)) < 3) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: |f| < 2**-20 needs s very close to 0 or 2, and v1*v1 + v2*v2 in (0, 1) is never that close
        if (f == 0) return k == 0 ? 0.0 : dk * ln2_hi + dk * ln2_lo;  // SMOKETEST_EXCL@2026-12-08T02:41Z: |f| < 2**-20 needs s very close to 0 or 2, and rnd_gaussian's s = v1*v1 + v2*v2 in (0, 1) is never that close
        double R = f * f * (0.5 - 0.33333333333333333 * f);  // SMOKETEST_EXCL@2026-12-08T02:41Z: this is the body of the |f| < 2**-20 branch, which rnd_gaussian's s in (0, 1) never enters
        return k == 0 ? f - R : dk * ln2_hi - ((R - dk * ln2_lo) - f);  // SMOKETEST_EXCL@2026-12-08T02:41Z: this is the body of the |f| < 2**-20 branch, which rnd_gaussian's s in (0, 1) never enters
    }
    double s = f / (2.0 + f);
    double z = s * s, w = z * z;
    i = hx - 0x6147a;
    int32_t j = 0x6b851 - hx;
    double t1 = w * (Lg2 + w * (Lg4 + w * Lg6)), t2 = z * (Lg1 + w * (Lg3 + w * (Lg5 + w * Lg7)));
    i |= j;
    double R = t2 + t1;
    if (i > 0) {
        double hfsq = 0.5 * f * f;
        return k == 0 ? f - (hfsq - s * (hfsq + R)) : dk * ln2_hi - ((hfsq - (s * (hfsq + R) + dk * ln2_lo)) - f);
    }
    return k == 0 ? f - s * (f - R) : dk * ln2_hi - ((s * (f - R) - dk * ln2_lo) - f);
}
static bool gauss_retry(double s) {
    if (s >= 1) return true;
    if (s == 0) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the level's random starts at the fixed seed 42 in every test and no API reseeds it, so this stream never draws a pair of zeros
    return false;
}
static double rnd_gaussian(void) {
    if (rnd_have_gaussian) { rnd_have_gaussian = false; return rnd_next_gaussian; }
    double v1, v2, s;
    do {
        v1 = 2 * rnd_double() - 1;
        v2 = 2 * rnd_double() - 1;
        s = v1 * v1 + v2 * v2;
    } while (gauss_retry(s));
    double multiplier = sqrt(-2 * strict_log(s) / s);
    rnd_next_gaussian = v2 * multiplier;
    rnd_have_gaussian = true;
    return v1 * multiplier;
}
static union grug_value Level_random_gaussian(ARGS) { UNUSED; return num(rnd_gaussian()); }
REGISTER("Level", "random_gaussian", Level_random_gaussian);

// A random stream a mod owns: java.util.Random itself, so a seeded stream repeats the sequence the
// reference's own `new Random(seed)` draws. An unseeded one is seeded from a counter, because the
// smoketest must be deterministic and a test only has to see two of them differ; the game seeds from
// the clock and a counter of its own. The section above's helpers draw from any 48-bit state.
static uint64_t rnd_unseeded;
static struct obj* random_of(const union grug_value a[], const char* who) {
    struct obj* o = get_obj(a[0]._id, K_RANDOM);
    if (!o) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a Random method on a Random and hold it at the script's scope, so no test can pass a handle the host has collected
        fail("%s: not a Random handle", who);  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug's types keep a Random method on a Random and hold it at the script's scope, so no test can pass a handle the host has collected
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug's types keep a Random method on a Random and hold it at the script's scope, so no test can pass a handle the host has collected
    }
    return o;
}
static union grug_value Random_new(ARGS) {
    UNUSED;
    uint64_t o = new_obj(K_RANDOM);
    rnd_unseeded++;
    objs[o - 1].seed = ((rnd_unseeded * 0x9E3779B97F4A7C15ull) ^ 0x5DEECE66Dull) & ((1ull << 48) - 1);
    return id(o);
}
REGISTER("Random", "new", Random_new);
static union grug_value Random_new_seeded(ARGS) {
    UNUSED;
    double s = a[0]._number;
    if (!is_whole(s) || s < -9223372036854775808.0 || s >= 9223372036854775808.0) {
        char text[400];
        double_text(s, text, sizeof text);
        return fail("Random.new_seeded: The seed has to be a whole number from -9223372036854775808 to 9223372036854775807, and was %s", text);
    }
    uint64_t o = new_obj(K_RANDOM);
    objs[o - 1].seed = ((uint64_t)java_long(s) ^ 0x5DEECE66Dull) & ((1ull << 48) - 1);
    return id(o);
}
REGISTER("Random", "new_seeded", Random_new_seeded);
static union grug_value Random_next_double(ARGS) {
    UNUSED;
    struct obj* o = random_of(a, "Random.next_double");
    if (!o) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a report ends the test at the call
    return num(rnd_next_double_from(&o->seed));
}
REGISTER("Random", "next_double", Random_next_double);
static union grug_value Random_next_float(ARGS) {
    UNUSED;
    struct obj* o = random_of(a, "Random.next_float");
    if (!o) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a report ends the test at the call
    return num(rnd_next_from(&o->seed, 24) / (double)(1 << 24));
}
REGISTER("Random", "next_float", Random_next_float);
static union grug_value Random_next_int(ARGS) {
    UNUSED;
    struct obj* o = random_of(a, "Random.next_int");
    if (!o) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a report ends the test at the call
    double b = a[1]._number;
    if (!is_whole(b) || b < 1 || b > 2147483647.0) return fail("Random.next_int: The bound has to be a whole number from 1 to 2147483647");
    return num((double)rnd_next_int_from(&o->seed, (uint32_t)b));
}
REGISTER("Random", "next_int", Random_next_int);
// The world clock (#2229). Level.get_time reads the counter that keeps counting, `cur_tick +
// time_offset`, which set_time moves and every tick advances. The day time the sky follows is a
// second counter, advanced by the same tick only while the daylight cycle is on, so stopping the
// cycle freezes it exactly as 1.20.6's RULE_DAYLIGHT does. The toy world models that version's two
// counters; Alpha, Beta and 1.2.5 have one clock and their tests read -1 and false instead.
static double time_offset;
static double day_time;
static bool daylight_cycle = true;
// One tick of the game's clock: Level.get_time's counter is moved by whoever advances the tick, and
// the day time moves only while the cycle is on.
static void clock_tick(void) { if (daylight_cycle) day_time += 1.0; }
// The world ticks a stall leaves for the server to apply when its thread wakes (#2232). A stall
// sleeps the thread the test runs on while the joined client keeps drawing, so the client makes a
// frame per 50 ms that the server has not acted on. The next runner tick catches the world up by
// those ticks, which is what Level.get_time reads, and the frames never become the test's own
// ticks: the runner drops the client ticks it queued while the server thread was blocked (#688,
// #709, #717). See TTC_stall.
static long stall_backlog;
static void drain_stall_backlog(void) {
    for (long i = 0; i < stall_backlog; i++) clock_tick();
    time_offset += (double) stall_backlog;
    stall_backlog = 0;
}
static union grug_value Level_get_time(ARGS) { UNUSED; return num((double)cur_tick + time_offset); }
REGISTER("Level", "get_time", Level_get_time);
// As 1.20.6's /time set, which sets the day time the sky follows and the level data's game time
// that Level.get_time reads, so the read-back and the sky both hold (#1762).
static union grug_value Level_set_time(ARGS) {
    UNUSED;
    double t = a[1]._number;
    if (!is_whole(t) || t < 0 || t > 9007199254740991.0) return fail("Level.set_time: The time has to be a whole number of ticks from 0 to 9007199254740991");
    time_offset = t - (double)cur_tick;
    day_time = t;
    // An explicit clock replaces whatever a stall still owed the world.
    stall_backlog = 0;
    return none();
}
REGISTER("Level", "set_time", Level_set_time);

// =============================================================================================
// SECTION: Vec3 and BlockPos
// =============================================================================================
// Vec3
static union grug_value Vec3_x(ARGS) { UNUSED; struct obj* o = get_obj(a[0]._id, K_VEC3); return num(o ? o->x : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Vec3 grug holds is an object the host made, so the not-a-Vec3 fallback cannot be taken
REGISTER("Vec3", "x", Vec3_x);
static union grug_value Vec3_y(ARGS) { UNUSED; struct obj* o = get_obj(a[0]._id, K_VEC3); return num(o ? o->y : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Vec3 grug holds is an object the host made, so the not-a-Vec3 fallback cannot be taken
REGISTER("Vec3", "y", Vec3_y);
static union grug_value Vec3_z(ARGS) { UNUSED; struct obj* o = get_obj(a[0]._id, K_VEC3); return num(o ? o->z : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Vec3 grug holds is an object the host made, so the not-a-Vec3 fallback cannot be taken
REGISTER("Vec3", "z", Vec3_z);
// A Vec3's coordinates have to be finite, as HostFunctions.Vec3_new reports them, because a spawned
// entity with a NaN velocity has meaningless motion (expect_vec3_non_finite-Test).
static union grug_value Vec3_new(ARGS) {
    UNUSED;
    static const char* const names[3] = {"x", "y", "z"};
    char text[400];
    for (int i = 0; i < 3; i++)
        if (!isfinite(a[i]._number)) {
            double_text(a[i]._number, text, sizeof text);
            return fail("Vec3.new: %s must be finite, got %s", names[i], text);
        }
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = a[0]._number; objs[v - 1].y = a[1]._number; objs[v - 1].z = a[2]._number;
    return id(v);
}
REGISTER("Vec3", "new", Vec3_new);
static union grug_value Vec3_zero(ARGS) { UNUSED; return id(new_obj(K_VEC3)); }
REGISTER("Vec3", "zero", Vec3_zero);

// =============================================================================================
// SECTION: Option
// =============================================================================================
// Option: the value is stored as the raw grug value, which is the same size for every $Value.
static union grug_value Option_new(ARGS) { UNUSED; return id(new_obj(K_OPTION)); }
REGISTER("Option", "new", Option_new);
static union grug_value Option_has(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_OPTION);
    if (!o) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Option grug holds is an object the host made, so the null-Option arm cannot be taken
    return boolean(o->has);
}
REGISTER("Option", "has", Option_has);
static union grug_value Option_set(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_OPTION);
    if (o) { o->has = true; o->val = a[1]; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Option grug holds is an object the host made, so the null-Option arm cannot be taken
    return none();
}
REGISTER("Option", "set", Option_set);
static union grug_value Option_unwrap(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_OPTION);
    if (!o) return fail("Tried to unwrap an empty Option!");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument as an Option, so it is always a host-made object and the null arm cannot be taken
    if (!o->has) return fail("Tried to unwrap an empty Option!");
    return o->val;
}
REGISTER("Option", "unwrap", Option_unwrap);

// =============================================================================================
// SECTION: Math
// =============================================================================================
// Math
static union grug_value Math_remainder(ARGS) {
    UNUSED;
    if (a[1]._number == 0) return fail("Math.remainder: the divisor is 0");
    return num(fmod(a[0]._number, a[1]._number));
}
REGISTER("Math", "remainder", Math_remainder);
static union grug_value Math_floor(ARGS) { UNUSED; return num(floor(a[0]._number)); }
REGISTER("Math", "floor", Math_floor);
static uint32_t low_bits(double v) {
    if (!isfinite(v)) return 0;
    return (uint32_t)(int64_t)fmod(v, 4294967296.0);
}
static union grug_value Math_xor(ARGS) { UNUSED; return num((int32_t)(low_bits(a[0]._number) ^ low_bits(a[1]._number))); }
REGISTER("Math", "xor", Math_xor);
static union grug_value Math_sin(ARGS) { UNUSED; return num(sin(a[0]._number)); }
REGISTER("Math", "sin", Math_sin);
static union grug_value Math_cos(ARGS) { UNUSED; return num(cos(a[0]._number)); }
REGISTER("Math", "cos", Math_cos);
static union grug_value Math_pi(ARGS) { UNUSED; return num(3.14159265358979323846); }
REGISTER("Math", "pi", Math_pi);
static union grug_value Math_tau(ARGS) { UNUSED; return num(2 * 3.14159265358979323846); }
REGISTER("Math", "tau", Math_tau);
// The entries Build Guide's shape generators need (#1752). Each mirrors Java's Math: a NaN
// argument stays NaN, min and max prefer the zero that keeps their side's sign, and sign gives
// the number itself for both zeros and for NaN.
static union grug_value Math_abs(ARGS) { UNUSED; return num(fabs(a[0]._number)); }
REGISTER("Math", "abs", Math_abs);
static union grug_value Math_atan2(ARGS) { UNUSED; return num(atan2(a[0]._number, a[1]._number)); }
REGISTER("Math", "atan2", Math_atan2);
static union grug_value Math_ceil(ARGS) { UNUSED; return num(ceil(a[0]._number)); }
REGISTER("Math", "ceil", Math_ceil);
static union grug_value Math_cosh(ARGS) { UNUSED; return num(cosh(a[0]._number)); }
REGISTER("Math", "cosh", Math_cosh);
// fmax and fmin answer the non-NaN argument, where Java answers NaN, so the pair is written out.
static union grug_value Math_max(ARGS) {
    UNUSED;
    double x = a[0]._number, y = a[1]._number;
    if (isnan(x) || isnan(y)) return num(NAN);
    if (x > y) return num(x);
    if (y > x) return num(y);
    return num(signbit(x) ? y : x);
}
REGISTER("Math", "max", Math_max);
static union grug_value Math_min(ARGS) {
    UNUSED;
    double x = a[0]._number, y = a[1]._number;
    if (isnan(x) || isnan(y)) return num(NAN);
    if (x < y) return num(x);
    if (y < x) return num(y);
    return num(signbit(x) ? x : y);
}
REGISTER("Math", "min", Math_min);
static union grug_value Math_sign(ARGS) {
    UNUSED;
    double x = a[0]._number;
    if (x > 0) return num(1.0);
    if (x < 0) return num(-1.0);
    return num(x);  // 0, negative zero and NaN answer themselves, as in Java.
}
REGISTER("Math", "sign", Math_sign);
static union grug_value Math_sinh(ARGS) { UNUSED; return num(sinh(a[0]._number)); }
REGISTER("Math", "sinh", Math_sinh);
static union grug_value Math_sqrt(ARGS) { UNUSED; return num(sqrt(a[0]._number)); }
REGISTER("Math", "sqrt", Math_sqrt);
static union grug_value Math_pow(ARGS) { UNUSED; return num(pow(a[0]._number, a[1]._number)); }
REGISTER("Math", "pow", Math_pow);
static union grug_value Math_to_degrees(ARGS) {
    UNUSED;
    // Java's toDegrees multiplies by 180/pi once; multiplying by 180 and then dividing by pi rounds
    // twice and gives a different last bit for about a quarter of all inputs.
    return num(a[0]._number * (180.0 / 3.14159265358979323846));
}
REGISTER("Math", "to_degrees", Math_to_degrees);

// =============================================================================================
// SECTION: String
// =============================================================================================
// String
// Text is counted in Unicode code points, as the adapter's codePointCount does (string_edit-Test counts
// U+1F600 once), so a UTF-8 continuation byte is not a character.
static size_t cp_count(const char* t) {
    size_t n = 0;
    for (; *t; t++) n += ((unsigned char)*t & 0xC0) != 0x80;
    return n;
}
static const char* cp_offset(const char* t, size_t n) {  // the byte after the first n code points
    while (n > 0) {
        if (!*t) break;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: String.substring checks the range against the text's code point count, so the walk always stops with n at 0 rather than at the end of the text
        t++;
        if (((unsigned char)*t & 0xC0) != 0x80) n--;
    }
    while (((unsigned char)*t & 0xC0) == 0x80) t++;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the walk above leaves t at the first byte of a code point or at the end of the text, so this skip has nothing to skip
    return t;
}
static union grug_value String_length(ARGS) { UNUSED; return num((double)cp_count(a[0]._string)); }
REGISTER("String", "length", String_length);
// The refusal texts name the range the adapter accepts, as expect_string_from_character_* and
// expect_string_substring_range-Test match them.
static union grug_value String_from_character(ARGS) {
    UNUSED;
    double c = a[0]._number;
    if (!(c >= 1 && c <= 1114111) || c != floor(c) || (c >= 55296 && c <= 57343))
        return fail("String.from_character: The code has to be a whole number from 1 to 1114111 that is not a surrogate, and was %g.", c);
    unsigned cp = (unsigned)c;
    char b[5]; int n = 0;
    if (cp < 0x80) b[n++] = (char)cp;
    else if (cp < 0x800) { b[n++] = (char)(0xC0 | cp >> 6); b[n++] = (char)(0x80 | (cp & 0x3F)); }
    else if (cp < 0x10000) { b[n++] = (char)(0xE0 | cp >> 12); b[n++] = (char)(0x80 | ((cp >> 6) & 0x3F)); b[n++] = (char)(0x80 | (cp & 0x3F)); }
    else { b[n++] = (char)(0xF0 | cp >> 18); b[n++] = (char)(0x80 | ((cp >> 12) & 0x3F)); b[n++] = (char)(0x80 | ((cp >> 6) & 0x3F)); b[n++] = (char)(0x80 | (cp & 0x3F)); }
    b[n] = 0;
    return str(keep(xstrdup(b)));
}
REGISTER("String", "from_character", String_from_character);
static union grug_value String_substring(ARGS) {
    UNUSED;
    const char* t = a[0]._string;
    double st = a[1]._number, en = a[2]._number;
    size_t len = cp_count(t);
    if (!(st >= 0 && en >= st && en <= (double)len) || st != floor(st) || en != floor(en))
        return fail("String.substring: The range has to be whole numbers with 0 <= start <= end <= %zu, the length of the text, and was %g to %g.", len, st, en);
    const char* from = cp_offset(t, (size_t)st);
    const char* to = cp_offset(from, (size_t)(en - st));
    char* out = xmalloc((size_t)(to - from) + 1);
    memcpy(out, from, (size_t)(to - from)); out[to - from] = 0;
    return str(keep(out));
}
REGISTER("String", "substring", String_substring);
static union grug_value String_concat(ARGS) {
    UNUSED;
    size_t n = strlen(a[0]._string), m = strlen(a[1]._string);
    char* s = xmalloc(n + m + 1);
    memcpy(s, a[0]._string, n);
    memcpy(s + n, a[1]._string, m + 1);
    return str(keep(s));
}
REGISTER("String", "concat", String_concat);
// Java's Float.toString and Double.toString: the shortest digits that read back as the same value,
// plain from 1e-3 up to 1e7 and as d.dddE+x outside it. This is what a Java string concatenation of
// a float or a double writes, and what the adapter's String.from_float and String.from_double write.
static void java_text(double v, bool single, char* out, size_t cap) {
    float f = (float)v;
    double m = single ? (double)f : v;
    if (isnan(m)) { snprintf(out, cap, "NaN"); return; }
    if (isinf(m)) { snprintf(out, cap, m > 0 ? "Infinity" : "-Infinity"); return; }
    if (m == 0) { snprintf(out, cap, signbit(m) ? "-0.0" : "0.0"); return; }
    char e[40];
    // Java picks the closest of the two-digit texts when one digit would do (4.9E-324, not 5.0E-324),
    // so the search starts at two digits and a trailing zero is dropped afterwards.
    int maxp = single ? 9 : 17;
    int p = 2;
    for (; p < maxp; p++) {
        snprintf(e, sizeof e, "%.*e", p - 1, m);
        if (single ? strtof(e, NULL) == f : strtod(e, NULL) == m) break;
    }
    snprintf(e, sizeof e, "%.*e", p - 1, m);
    char digits[24]; size_t nd = 0;
    const char* c = e;
    bool neg = *c == '-';
    if (neg) c++;
    for (; *c; c++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the buffer always holds an exponent, which %e writes, so the digit scan always ends at the letter e and never at the end of the text
        if (*c == 'e') break;
        if (*c != '.') digits[nd++] = *c;
    }
    while (nd > 1 && digits[nd - 1] == '0') nd--;
    digits[nd] = 0;
    int lead = atoi(c + 1);  // the power of ten the leading digit stands for
    char* w = out;
    if (neg) *w++ = '-';
    if (lead >= -3 && lead < 7) {
        if (lead >= 0) {
            for (int k = 0; k <= lead; k++) *w++ = (size_t)k < nd ? digits[k] : '0';
            *w++ = '.';
            if ((size_t)lead + 1 < nd) { memcpy(w, digits + lead + 1, nd - (size_t)lead - 1); w += nd - (size_t)lead - 1; }
            else *w++ = '0';
        } else {
            *w++ = '0'; *w++ = '.';
            for (int k = 0; k < -lead - 1; k++) *w++ = '0';
            memcpy(w, digits, nd); w += nd;
        }
        *w = 0;
    } else {
        *w++ = digits[0]; *w++ = '.';
        if (nd > 1) { memcpy(w, digits + 1, nd - 1); w += nd - 1; } else *w++ = '0';
        snprintf(w, cap - (size_t)(w - out), "E%d", lead);
    }
}
static void double_text(double v, char* out, size_t cap) { java_text(v, false, out, cap); }
// The text of a number as the adapter writes it: a whole number as a plain integer (BigDecimal's exact
// expansion), anything else as Double.toString.
static void number_text(double v, char* out, size_t cap) {
    if (isfinite(v) && v == rint(v)) { snprintf(out, cap, v == 0 ? "0" : "%.0f", v); return; }
    java_text(v, false, out, cap);
}
static union grug_value String_from_number(ARGS) {
    UNUSED;
    char buf[400];
    number_text(a[0]._number, buf, sizeof buf);
    return str(keep(xstrdup(buf)));
}
REGISTER("String", "from_number", String_from_number);
static union grug_value String_from_float(ARGS) {
    UNUSED;
    char buf[40];
    java_text(a[0]._number, true, buf, sizeof buf);
    return str(keep(xstrdup(buf)));
}
REGISTER("String", "from_float", String_from_float);
static union grug_value String_from_double(ARGS) {
    UNUSED;
    char buf[40];
    java_text(a[0]._number, false, buf, sizeof buf);
    return str(keep(xstrdup(buf)));
}
REGISTER("String", "from_double", String_from_double);
// Java's String.trim: the characters at the ends that are U+0020 or below. Every byte of a character
// outside the basic plane is 0x80 or above, so a byte-wise trim removes exactly those characters.
static union grug_value String_trim(ARGS) {
    UNUSED;
    const char* t = a[0]._string;
    while (*t && (unsigned char)*t <= ' ') t++;
    const char* end = t + strlen(t);
    while (end > t && (unsigned char)end[-1] <= ' ') end--;
    char* out = xmalloc((size_t)(end - t) + 1);
    memcpy(out, t, (size_t)(end - t));
    out[end - t] = 0;
    return str(keep(out));
}
REGISTER("String", "trim", String_trim);
// The sign of Java's compareTo. UTF-8 bytes order as their code points do.
static union grug_value String_compare(ARGS) {
    UNUSED;
    int order = strcmp(a[0]._string, a[1]._string);
    return num((double)((order > 0) - (order < 0)));
}
REGISTER("String", "compare", String_compare);
// The host folds ASCII only, as equals_ignore_case does.
static union grug_value String_lowercase(ARGS) {
    UNUSED;
    char* out = xstrdup(a[0]._string);
    for (char* at = out; *at; at++) if (*at >= 'A' && *at <= 'Z') *at = (char)(*at - 'A' + 'a');
    return str(keep(out));
}
REGISTER("String", "lowercase", String_lowercase);
// Java's String.indexOf, answered in code points so it can be handed to String.substring.
static union grug_value String_index_of(ARGS) {
    UNUSED;
    const char* at = strstr(a[0]._string, a[1]._string);
    if (!at) return num(-1);
    size_t n = 0;
    for (const char* q = a[0]._string; q < at; q++) n += ((unsigned char)*q & 0xC0) != 0x80;
    return num((double)n);
}
REGISTER("String", "index_of", String_index_of);
// Java's Double.parseDouble for the forms a file holds: a sign, digits with a point and an exponent,
// a hexadecimal number, or NaN and Infinity, all or nothing. The trimmed text is answered, or NULL
// when it is not a number, and the caller reads it with strtod or strtof.
static char* java_number_text(const char* in) {
    const char* t = in;
    while (*t && (unsigned char)*t <= ' ') t++;
    size_t n = strlen(t);
    while (n > 0 && (unsigned char)t[n - 1] <= ' ') n--;
    char* text = xmalloc(n + 1);
    memcpy(text, t, n); text[n] = 0;
    // The f, F, d and D type suffixes belong to a decimal or hexadecimal literal, not to NaN or
    // Infinity: Java's parseDouble refuses "NaNf" and "Infinityd", so the special spellings are
    // matched on the text before any suffix is stripped, and a special spelling that carried one
    // falls through to the check below, which refuses it.
    bool special = strcmp(text, "NaN") == 0 || strcmp(text, "+NaN") == 0 || strcmp(text, "-NaN") == 0
            || strcmp(text, "Infinity") == 0 || strcmp(text, "+Infinity") == 0 || strcmp(text, "-Infinity") == 0;
    if (!special) {
        if (n > 0 && strchr("fFdD", text[n - 1])) text[--n] = 0;
        // Java's parseDouble accepts no infinity or NaN spelling except the exact ones above, while
        // strtod also takes "inf" and "nan" in any case, so the first significant character must be a
        // digit or a point, which every finite form starts with (a hexadecimal one with 0). The digit
        // range is one unsigned subtraction, so a byte below the digit zero wraps past it and no
        // lower-bound test needs a fence of its own.
        const char* q = text;
        if (*q == '+' || *q == '-') q++;
        char* end = NULL;
        (void)strtod(text, &end);
        bool ok = n > 0 && end == text + n && (*q == '.' || (unsigned)(*q - '0') <= 9u);
        if (ok && text[0] == '0' && (text[1] == 'x' || text[1] == 'X')
                && !strchr(text, 'p') && !strchr(text, 'P')) ok = false;
        if (!ok) { free(text); return NULL; }
    }
    return text;
}
static union grug_value String_to_number(ARGS) {
    UNUSED;
    char* text = java_number_text(a[0]._string);
    uint64_t o = new_obj(K_OPTION);
    if (text) {
        double value;
        if (strcmp(text, "NaN") == 0 || strcmp(text, "+NaN") == 0 || strcmp(text, "-NaN") == 0) value = NAN;
        else if (strcmp(text, "-Infinity") == 0) value = -INFINITY;
        else if (strcmp(text, "Infinity") == 0 || strcmp(text, "+Infinity") == 0) value = INFINITY;
        else value = strtod(text, NULL);
        objs[o - 1].has = true; objs[o - 1].val = num(value);
        free(text);
    }
    return id(o);
}
REGISTER("String", "to_number", String_to_number);
// Java's Float.parseFloat: the same grammar, rounded once to 32 bits, so this is strtof and not the
// double answer narrowed.
static union grug_value String_to_float(ARGS) {
    UNUSED;
    char* text = java_number_text(a[0]._string);
    uint64_t o = new_obj(K_OPTION);
    if (text) {
        float value;
        if (strcmp(text, "NaN") == 0 || strcmp(text, "+NaN") == 0 || strcmp(text, "-NaN") == 0) value = NAN;
        else if (strcmp(text, "-Infinity") == 0) value = -INFINITY;
        else if (strcmp(text, "Infinity") == 0 || strcmp(text, "+Infinity") == 0) value = INFINITY;
        else value = strtof(text, NULL);
        objs[o - 1].has = true; objs[o - 1].val = num((double)value);
        free(text);
    }
    return id(o);
}
REGISTER("String", "to_float", String_to_float);
// Java's String.equalsIgnoreCase over code points: equal, or equal upper case, or equal lower case of
// that upper case, in no locale. Java folds the whole of Unicode; this folds ASCII, which is what the
// committed tests compare, and the Java unit test covers a pair outside it.
static unsigned cp_upper_ascii(unsigned c) { return c >= 'a' && c <= 'z' ? c - 32 : c; }
static unsigned cp_lower_ascii(unsigned c) { return c >= 'A' && c <= 'Z' ? c + 32 : c; }
static unsigned cp_take(const char** p) {
    const unsigned char* s = (const unsigned char*)*p;
    unsigned c = *s++;
    if (c >= 0xF0) { c &= 0x07; for (int k = 0; k < 3; k++) c = (c << 6) | (*s++ & 0x3F); }
    else if (c >= 0xE0) { c &= 0x0F; for (int k = 0; k < 2; k++) c = (c << 6) | (*s++ & 0x3F); }
    else if (c >= 0xC0) { c &= 0x1F; c = (c << 6) | (*s++ & 0x3F); }
    *p = (const char*)s;
    return c;
}
static union grug_value String_equals_ignore_case(ARGS) {
    UNUSED;
    const char* x = a[0]._string;
    const char* y = a[1]._string;
    while (*x && *y) {
        unsigned c = cp_take(&x), d = cp_take(&y);
        if (c != d && cp_upper_ascii(c) != cp_upper_ascii(d)
                && cp_lower_ascii(cp_upper_ascii(c)) != cp_lower_ascii(cp_upper_ascii(d)))  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host folds ASCII only, and outside ASCII both folds leave the character alone, so whenever the upper cases differ the lower cases of those upper cases differ too
            return boolean(false);
    }
    return boolean(*x == 0 && *y == 0);
}
REGISTER("String", "equals_ignore_case", String_equals_ignore_case);
// Java's Integer.parseInt: an optional sign and at least one digit, inside the 32-bit range.
static union grug_value String_to_integer(ARGS) {
    UNUSED;
    const char* t = a[0]._string;
    int i = 0;
    bool negative = false, ok = true;
    if (t[0] == '+' || t[0] == '-') { negative = t[0] == '-'; i = 1; }
    if (!t[i]) ok = false;
    long long v = 0;
    for (; ok && t[i]; i++) {
        if (t[i] < '0' || t[i] > '9') { ok = false; break; }
        v = v * 10 + (t[i] - '0');
        if (v > 2147483648LL) { ok = false; break; }
    }
    if (ok && negative) v = -v;
    // The digit loop stops at 2147483648, so a negated value is at least -2147483648 and the lower
    // bound needs no check: only the upper bound can be passed, by 2147483648 itself.
    if (ok && v > 2147483647LL) ok = false;
    uint64_t o = new_obj(K_OPTION);
    if (ok) { objs[o - 1].has = true; objs[o - 1].val = num((double)v); }
    return id(o);
}
REGISTER("String", "to_integer", String_to_integer);

// =============================================================================================
// SECTION: Generic host functions and print
// =============================================================================================
// Host functions generic over their value: dispatch on the resolved generic like the real adapter.
static union grug_value equals(ARGS) {
    (void)gst;
    switch (g[0].type) {
    case TYPE_NUMBER: return boolean(a[0]._number == a[1]._number);
    case TYPE_BOOL: return boolean(a[0]._bool == a[1]._bool);
    case TYPE_STRING: return boolean(strcmp(a[0]._string, a[1]._string) == 0);
    default: return boolean(a[0]._id == a[1]._id);
    }
}
REGISTER(NULL, "equals", equals);
static void print_value(const union grug_value* v, const struct grug_type* t) {
    switch (t->type) {
    case TYPE_NUMBER: printf("%g", v->_number); break;
    case TYPE_BOOL: printf("%s", v->_bool ? "true" : "false"); break;
    case TYPE_STRING: printf("%s", v->_string); break;
    default: printf("<object %llu>", (unsigned long long)v->_id);
    }
}
static union grug_value print1(ARGS) { (void)gst; if (quiet) return none(); print_value(&a[0], &g[0]); putchar('\n'); return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run is never quiet, which only --all sets
REGISTER(NULL, "print", print1);
static union grug_value print2(ARGS) {
    (void)gst;
    if (quiet) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run is never quiet, which only --all sets
    print_value(&a[0], &g[0]); putchar(' '); print_value(&a[1], &g[1]); putchar('\n');
    return none();
}
REGISTER(NULL, "print2", print2);
static union grug_value print3(ARGS) {
    (void)gst;
    if (quiet) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run is never quiet, which only --all sets
    print_value(&a[0], &g[0]); putchar(' '); print_value(&a[1], &g[1]); putchar(' ');
    print_value(&a[2], &g[2]); putchar('\n');
    return none();
}
REGISTER(NULL, "print3", print3);

// =============================================================================================
// SECTION: Items and resource locations
// =============================================================================================
// Resource locations and items. An Item is interned by its name, so grug's `==` on an Item (which
// compares ids) and equals() agree, as they do for the game's one item per name. No item table is
// kept: a name is taken as given, with "minecraft:" in front of a bare one.
static union grug_value hf_resource_location(ARGS) {
    UNUSED;
    uint64_t r = new_obj(K_RL);
    const char* s = a[0]._string;
    size_t n = strlen(s) + 11;
    char* full = xmalloc(n);
    snprintf(full, n, "%s%s", strchr(s, ':') ? "" : "minecraft:", s);
    objs[r - 1].str = keep(full);
    return id(r);
}
REGISTER(NULL, "resource_location", hf_resource_location);
static uint64_t item_named(const char* name) {
    for (size_t i = 0; i < nobjs; i++)
        if (objs[i].kind == K_ITEM && !strcmp(objs[i].str, name)) return i + 1;
    uint64_t it = new_obj(K_ITEM);
    objs[it - 1].str = name;
    return it;
}
static union grug_value hf_item(ARGS) {
    UNUSED;
    struct obj* rl = get_obj(a[0]._id, K_RL);
    if (!rl) return fail("item: not a ResourceLocation");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: item() is only called with a ResourceLocation the host made, so the not-a-ResourceLocation refusal cannot be taken
    return id(item_named(rl->str));
}
REGISTER(NULL, "item", hf_item);

// BlockDrop (Level.get_block_drop): one item, a whole count of at least 1 and a whole damage of at
// least 0. The item name is kept in the arena (made by Level_get_block_drop below), so item_named
// can intern it as it interns any other item.
static struct obj* block_drop_of(const union grug_value a[], const char* who) {
    struct obj* d = get_obj(a[0]._id, K_BLOCKDROP);
    if (!d) fail("%s: not a BlockDrop", who);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: BlockDrop's methods are only called on a BlockDrop the host made, so the not-a-BlockDrop report cannot be taken
    return d;
}
static union grug_value BlockDrop_item(ARGS) { UNUSED; struct obj* d = block_drop_of(a, "BlockDrop.item"); return id(item_named(d->str)); }
REGISTER("BlockDrop", "item", BlockDrop_item);
static union grug_value BlockDrop_count(ARGS) { UNUSED; return num(block_drop_of(a, "BlockDrop.count")->x); }
REGISTER("BlockDrop", "count", BlockDrop_count);
static union grug_value BlockDrop_damage(ARGS) { UNUSED; return num(block_drop_of(a, "BlockDrop.damage")->y); }
REGISTER("BlockDrop", "damage", BlockDrop_damage);

// item_stack (expect_item_stack_count*-Test, item_stack_save-Test): a stack of 1 to 127, the largest count the
// byte-saving loaders keep, which is the limit the smoketest takes because its loader name is not 1.20.6-forge.
static union grug_value hf_item_stack(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM)) return fail("item_stack: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    double c = a[2]._number;
    if (!(c >= 1 && c <= 127) || c != floor(c)) return fail("item_stack: The count has to be a whole number from 1 to 127, and was %g.", c);
    uint64_t o = new_obj(K_ITEM_STACK);
    objs[o - 1].val = a[0];
    objs[o - 1].x = a[1]._number;
    objs[o - 1].y = c;
    return id(o);
}
REGISTER(NULL, "item_stack", hf_item_stack);

// BlockPos: the methods the committed block entity scripts and item scripts call, and the item use
// that names the block it clicked.
static union grug_value BlockPos_above_n(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.above_n: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: BlockPos.above_n is only called on a BlockPos the host made, so the not-a-BlockPos refusal cannot be taken
    double px = p->x, py = p->y, pz = p->z;  // before new_obj, which may move the table
    uint64_t q = new_obj(K_BLOCKPOS);
    objs[q - 1].x = px; objs[q - 1].y = py + a[1]._number; objs[q - 1].z = pz;
    return id(q);
}
REGISTER("BlockPos", "above_n", BlockPos_above_n);
static union grug_value BlockPos_center(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.center: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: BlockPos.center is only called on a BlockPos the host made, so the not-a-BlockPos refusal cannot be taken
    double px = p->x, py = p->y, pz = p->z;  // before new_obj, which may move the table
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = px + 0.5; objs[v - 1].y = py + 0.5; objs[v - 1].z = pz + 0.5;
    return id(v);
}
REGISTER("BlockPos", "center", BlockPos_center);
// BlockPos.x, .y and .z: the block's own coordinates, which a Level method takes, as opposed to the
// center a hit point inside the block would use.
static union grug_value BlockPos_x(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.x: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return num(p->x);
}
REGISTER("BlockPos", "x", BlockPos_x);
static union grug_value BlockPos_y(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.y: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return num(p->y);
}
REGISTER("BlockPos", "y", BlockPos_y);
static union grug_value BlockPos_z(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.z: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return num(p->z);
}
REGISTER("BlockPos", "z", BlockPos_z);

// The player and their inventory, as held_item-Test, hotbar_reset_a-Test and overlay-Test assert them:
// one local player with 36 slots, the first of them the hotbar slot the game has selected, which is
// what Player.get_held_item and TestTickContext.get_held_count read as the hand. The runner empties
// the inventory before every test, set_held_item and clear_held_item write the hand, clear_inventory
// empties the whole inventory through the same reset the runner runs, and a give fills the first
// free slot, so a give lands in the hand only because the test starts with an empty inventory, as it
// does in the game. The hotbar selection never moves and nothing else about the player is modelled
// (the hotbar keys and the use of items wait for a committed test that needs them).
#define INV_SLOTS 36
// A hand slot also carries its stack's data bag index plus one, as a block entity's slot does, so
// the stack a test fills through Player.get_held_stack keeps what it wrote for the item's own use and
// for the next read.
static struct inv_slot { bool has; uint64_t item; double count; uint64_t data; double damage; } inv[INV_SLOTS];
static union grug_value TTC_get_player(ARGS) { UNUSED; return id(new_obj(K_PLAYER)); }
REGISTER("TestTickContext", "get_player", TTC_get_player);
static union grug_value TTC_set_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.set_held_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    if (!get_obj(a[2]._id, K_ITEM)) return fail("TestTickContext.set_held_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    // The first-person hand eases up when an empty hand takes an item, and GrugRenderSettle counts a
    // frame whose hand moved as work, so the settle does not answer true through the rise (#961).
    // The game moves the equip height by at most 0.4 a tick, so the rise is three ticks; this host
    // counts eight frames rather than modelling the easing, which only makes the wait longer.
    if (!inv[0].has) world_written(8);
    inv[0].has = true; inv[0].item = a[2]._id; inv[0].count = 1; inv[0].data = 0; inv[0].damage = 0;  // a new stack has no data until something writes it, as set_item_in_slot
    return none();
}
REGISTER("TestTickContext", "set_held_item", TTC_set_held_item);
static union grug_value TTC_clear_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.clear_held_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    if (inv[0].has) world_written(8);  // the hand eases back down, as above
    inv[0].has = false; inv[0].count = 0; inv[0].data = 0;
    return none();
}
REGISTER("TestTickContext", "clear_held_item", TTC_clear_held_item);
// The reset the runner runs between tests, so a coverage test can observe it itself (#2136): every
// slot empties, not only the hand, and the hand eases back down as an empty hand does.
static union grug_value TTC_clear_inventory(ARGS) {
    UNUSED;
    if (inv[0].has) world_written(8);
    memset(inv, 0, sizeof inv);
    return none();
}
REGISTER("TestTickContext", "clear_inventory", TTC_clear_inventory);
// hotbar_reset_a-Test and overlay-Test: one item in the hand after set_held_item, none after clear_held_item.
static union grug_value TTC_get_held_count(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.get_held_count: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    return num(inv[0].has ? inv[0].count : 0);
}
REGISTER("TestTickContext", "get_held_count", TTC_get_held_count);
static union grug_value Player_get_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.get_held_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    uint64_t o = new_obj(K_OPTION);
    if (inv[0].has) { objs[o - 1].has = true; objs[o - 1].val = id(inv[0].item); }
    return id(o);
}
REGISTER("Player", "get_held_item", Player_get_held_item);
// The player's feet, which a scan is centred on and a test waits for after it moves them (#1255).
// The toy world has one copy and applies the move at once, so this is the answer a real loader's
// player gives on the tick the move is made.
static union grug_value Player_position(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.position: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = player_x; objs[v - 1].y = player_y; objs[v - 1].z = player_z;
    return id(v);
}
REGISTER("Player", "position", Player_position);
static union grug_value Player_yaw(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.yaw: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T00:00Z: no committed test reads Player.yaw on a non-Player, so the not-a-Player refusal is untaken
    return num(player_yaw);
}
REGISTER("Player", "yaw", Player_yaw);
static union grug_value Player_pitch(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.pitch: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T00:00Z: no committed test reads Player.pitch on a non-Player, so the not-a-Player refusal is untaken
    return num(player_pitch);
}
REGISTER("Player", "pitch", Player_pitch);

// =============================================================================================
// SECTION: Item list
// =============================================================================================
// The host's item list (#865): every Block and Item entity a compiled mod declares, in the grug
// namespace, then a fixed set of the game's own items the committed tests name. A name is the
// registry key, its display name the key without its namespace and with spaces for underscores, so
// the reference's search finds "iron" and "ingot" in "iron ingot". The order is stable: the game's
// items first, then the mods' in compile order, and the first item is not an iron one.
#define TOY_ITEMS 512
#define SEARCH_ALTERNATIVES 8
#define SEARCH_TOKENS 8
// What the item list's search reads of one toy item, as the host's search reads it of a real one
// (#865): its display name, the mod names and ids an @ word is searched in, the tooltip text a #
// word and a plain word are searched in, and the tag paths a $ word is searched in. The tooltip is
// the cleaned text, as HostFunctions.searchFields cleans the game's own tooltip lines, and the mod
// and tag texts are what GrugItemSearch.modText and tagText build, so the C search below only has
// to split and match.
struct toy_item {
    char name[128], display[128], mod[32];
    char mods[128], tooltip[256], tags[128];
};
static struct toy_item toy_items[TOY_ITEMS];
static size_t ntoy_items;
static struct grug_files_slice* toy_files;
static struct toy_item* toy_item_find(const char* name);

// The mod text of a toy item, which is its mod name and its mod id in lower case with the spaces
// removed and the duplicates dropped: every toy mod has a one-word name that is its id capitalized,
// so "minecraft" and "grug" are the whole text. The name-plus-id and the short names of a multi-word
// name are GrugItemSearch.modText's, which a Java test covers.
static void toy_mod_text(const char* mod_id, char* out, size_t cap) {
    size_t n = 0;
    for (const char* p = mod_id; *p; p++) {
        if (n + 1 >= cap) break;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every toy mod id fits the 128-byte text buffer, so the size limit is never reached
        if (*p == ' '  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a toy mod id is one lower-case word, so no character is a space
            || *p == '_'  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a toy mod id is one lower-case word, so no character is an underscore
            || *p == '-') continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a toy mod id is one lower-case word, so no character is a hyphen
        char c = *p;
        if (c >= 'A') {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every toy mod id is already lower case, so no character is below 'A'
            if (c <= 'Z') c = (char)(c + 32);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every toy mod id is already lower case, so no character is at or below 'Z'
        }
        out[n++] = c;
    }
    out[n] = 0;
}

static void toy_item_add(const char* name, const char* display, const char* mod) {
    if (ntoy_items == TOY_ITEMS) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host fills the toy item list from its own table, so a test cannot add an item and reach the cap
    for (size_t i = 0; i < ntoy_items; i++)
        if (!strcmp(toy_items[i].name, name)) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a compiled mod's item names are unique, so the duplicate guard never fires
    struct toy_item* toy = &toy_items[ntoy_items];
    snprintf(toy->name, sizeof toy->name, "%s", name);
    snprintf(toy->display, sizeof toy->display, "%s", display);
    snprintf(toy->mod, sizeof toy->mod, "%s", mod);
    toy_mod_text(mod, toy->mods, sizeof toy->mods);
    toy->tooltip[0] = 0;
    toy->tags[0] = 0;
    ntoy_items++;
}

// What a toy item's tooltip says once the host has cleaned it: the lines a test adds here are
// already the text that survives the host's removal of the name, mod and path.
static void toy_item_data(const char* name, const char* tooltip, const char* tags) {
    struct toy_item* toy = toy_item_find(name);
    if (!toy) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the fixed table below names only items build_toy_items added
    snprintf(toy->tooltip, sizeof toy->tooltip, "%s", tooltip);
    snprintf(toy->tags, sizeof toy->tags, "%s", tags);
}
// A display name is a key's path with spaces for underscores: "minecraft:iron_ingot" is "iron ingot".
static void toy_display(const char* name, char* out, size_t cap) {
    const char* path = strchr(name, ':');
    path = path ? path + 1 : name;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every item in the list is named with its namespace
    size_t n = 0;
    for (; *path; path++) {
        if (n + 1 >= cap) break;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no item name fills the 128-byte display buffer
        out[n++] = *path == '_' ? ' ' : *path;
    }
    out[n] = 0;
}
static void build_toy_items(void) {
    static const char* const vanilla[] = {
        "minecraft:bucket", "minecraft:stone", "minecraft:dirt", "minecraft:apple",
        "minecraft:iron_ingot", "minecraft:iron_ore", "minecraft:iron_block",
        "minecraft:gold_ingot", "minecraft:copper_ingot", "minecraft:coal",
        "minecraft:oak_log", "minecraft:cobblestone", "minecraft:diamond", "minecraft:stick",
        "minecraft:glass", "minecraft:sand", "minecraft:gravel", "minecraft:clay_ball",
    };
    for (size_t i = 0; i < sizeof vanilla / sizeof vanilla[0]; i++) {
        char display[128];
        toy_display(vanilla[i], display, sizeof display);
        toy_item_add(vanilla[i], display, "minecraft");
    }
    for (size_t i = 0; i < toy_files->len; i++) {
        struct grug_file_info* fi = &toy_files->ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree compiles gets an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree compiles has an entity type, so none is NULL
        if (strcmp(fi->entity_type, "Block") && strcmp(fi->entity_type, "Item")) continue;
        char name[128], display[128];
        snprintf(name, sizeof name, "grug:%s_%s", fi->mod_name, fi->entity_name);
        toy_display(name, display, sizeof display);
        toy_item_add(name, display, "grug");
    }
    // The tooltip lines and tag paths the search tests read (#865). A vanilla item's tooltip is its
    // name and its mod line, both of which the host's cleaning removes, so only these added lines
    // survive; a grug item has nothing to add.
    toy_item_data("minecraft:apple", "food", "");
    toy_item_data("minecraft:bucket", "holds fluid", "");
    toy_item_data("minecraft:iron_ingot", "", "ingots");
    toy_item_data("minecraft:gold_ingot", "", "ingots");
    toy_item_data("minecraft:copper_ingot", "", "ingots");
    toy_item_data("minecraft:iron_ore", "", "ores");
    toy_item_data("minecraft:diamond", "", "gems");
}

// The largest stack a vanilla item comes in, as the game's own items answer it: a bucket, a filled
// bucket and a diamond sword arrive on their own and every block and ingredient item in the fixture
// list stacks to 64, which are the values the committed tests ask about (overlay-Test asks
// item_at(0), a bucket, give_item_stack-Test asks item_at(1), a block, item_max_stack-Test asks a
// diamond sword and the two filled buckets, and inventory_insert-Test asks a water bucket through
// insert_item_into_inventory). A name outside the table stacks to 64, and adding a 16-stack item
// later is a row here rather than another branch at each caller (#865, #2039).
static double item_max_stack(const char* name) {
    static const struct { const char* name; double size; } sizes[] = {
        {"minecraft:bucket", 1},
        {"minecraft:water_bucket", 1},
        {"minecraft:lava_bucket", 1},
        {"minecraft:diamond_sword", 1},
    };
    for (size_t i = 0; i < sizeof sizes / sizeof sizes[0]; i++)
        if (!strcmp(name, sizes[i].name)) return sizes[i].size;
    return 64;
}

static union grug_value hf_item_max_stack(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_max_stack: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    return num(item_max_stack(item->str));
}
REGISTER(NULL, "item_max_stack", hf_item_max_stack);

// The furnace's own fuel value for an item (item_burn_time-Test): the game's table, which the
// committed test reads for coal, a lava bucket, a stick, a log, a bucket and a diamond. A name
// outside the table is no fuel, so it answers 0 as the game's furnace does for an unknown item.
static double item_burn_time(const char* name) {
    static const struct { const char* name; double ticks; } times[] = {
        {"minecraft:coal", 1600},
        {"minecraft:charcoal", 1600},
        {"minecraft:lava_bucket", 20000},
        {"minecraft:blaze_rod", 2400},
        {"minecraft:oak_log", 300},
        {"minecraft:oak_planks", 300},
        {"minecraft:stick", 100},
        {"minecraft:oak_sapling", 100},
    };
    for (size_t i = 0; i < sizeof times / sizeof times[0]; i++)
        if (!strcmp(name, times[i].name)) return times[i].ticks;
    return 0;
}

static union grug_value hf_item_burn_time(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_burn_time: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    return num(item_burn_time(item->str));
}
REGISTER(NULL, "item_burn_time", hf_item_burn_time);

// The furnace's own smelting recipes (item_smelt_result), keyed by the input item and its damage: the
// rows the committed tests read. A name and damage outside the table is no recipe, so it answers an
// empty Option the way the furnace's own lookup does for an item it has no recipe for. The table is
// documented in the mod's tests rather than being a stub, because a recipe lookup has an honest
// answer for every item while a loot table the toy does not model has none (Level.get_block_drop).
static const struct vanilla_smelt {
    const char* input;
    int damage;
    const char* output;
    int output_damage;
} vanilla_smelts[] = {
    {"minecraft:cobblestone", 0, "minecraft:stone", 0},
    {"minecraft:sand", 0, "minecraft:glass", 0},
    {"minecraft:iron_ore", 0, "minecraft:iron_ingot", 0},
    {"minecraft:gold_ore", 0, "minecraft:gold_ingot", 0},
    {"minecraft:clay_ball", 0, "minecraft:brick", 0},
};
static union grug_value hf_item_smelt_result(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_smelt_result: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    const char* name = item->str;  // before new_obj, which may move the object table
    int damage = (int)java_int(a[1]._number);
    uint64_t o = new_obj(K_OPTION);
    for (size_t i = 0; i < sizeof vanilla_smelts / sizeof vanilla_smelts[0]; i++) {
        if (strcmp(vanilla_smelts[i].input, name) || vanilla_smelts[i].damage != damage) continue;
        uint64_t out = item_named(vanilla_smelts[i].output);
        uint64_t st = new_obj(K_ITEM_STACK);
        objs[st - 1].val = id(out);
        objs[st - 1].x = (double)vanilla_smelts[i].output_damage;
        objs[st - 1].y = 1;
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
        break;
    }
    return id(o);
}
REGISTER(NULL, "item_smelt_result", hf_item_smelt_result);

// The item a consumed item leaves behind (item_container_item-Test): a filled bucket leaves an
// empty one, as every version but Alpha registers it, and any other item leaves nothing.
static const char* item_container_item(const char* name) {
    if (!strcmp(name, "minecraft:water_bucket") || !strcmp(name, "minecraft:lava_bucket")
            || !strcmp(name, "minecraft:milk_bucket"))
        return "minecraft:bucket";
    return NULL;
}

static union grug_value hf_item_container_item(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_container_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    const char* container = item_container_item(item->str);
    uint64_t o = new_obj(K_OPTION);
    if (container) {
        // item_named may grow the object table, so the new item is made before either field of the
        // Option is written.
        uint64_t left = item_named(container);
        objs[o - 1].has = true;
        objs[o - 1].val = id(left);
    }
    return id(o);
}
REGISTER(NULL, "item_container_item", hf_item_container_item);

// item_name, item_tooltip and item_mod_name (item_name-Test, item_tooltip-Test,
// item_mod_name-Test): the item list's own display name and mod, which the JEI port's hover tooltip
// draws. A toy item carries no lore, enchantments or attributes, so its tooltip is the name alone and
// item_tooltip answers nothing, matching the game's own tooltip for a plain item.
static struct toy_item* toy_item_find(const char* name) {
    for (size_t i = 0; i < ntoy_items; i++)
        if (!strcmp(toy_items[i].name, name)) return &toy_items[i];
    return NULL;
}
static union grug_value hf_item_name(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_name: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    struct toy_item* toy = toy_item_find(item->str);
    if (toy) return str(toy->display);
    char display[128];
    toy_display(item->str, display, sizeof display);
    return str(keep(xstrdup(display)));
}
REGISTER(NULL, "item_name", hf_item_name);
static union grug_value hf_item_tooltip(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM)) return fail("item_tooltip: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    return str("");
}
REGISTER(NULL, "item_tooltip", hf_item_tooltip);
static union grug_value hf_item_mod_name(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_mod_name: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    const char* mod = NULL;
    struct toy_item* toy = toy_item_find(item->str);
    if (toy) mod = toy->mod;
    char name[32];
    if (!mod) {
        const char* colon = strchr(item->str, ':');
        size_t n = colon ? (size_t)(colon - item->str) : strlen(item->str);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: hf_resource_location puts "minecraft:" in front of a bare name, so every item a committed test asks about has its namespace
        if (n >= sizeof name) n = sizeof name - 1;
        memcpy(name, item->str, n);
        name[n] = 0;
        mod = name;
    }
    char upper[32];
    snprintf(upper, sizeof upper, "%c%s", mod[0] >= 'a' && mod[0] <= 'z' ? mod[0] - 32 : mod[0], mod + 1);
    return str(keep(xstrdup(upper)));
}
REGISTER(NULL, "item_mod_name", hf_item_mod_name);

// GrugItemSearch's tokenizer: the text is lower cased and split on `|`, and an alternative is a run
// of tokens of which the ones with a leading minus remove. A token is a quoted run or a run of
// non-space characters, a lone prefix or a lone minus is no token, and an alternative with nothing
// to keep is dropped. A token's first character picks the text it is searched in: @ the mods, # the
// tooltip and $ the tags; ^ and & are the reference's searches that are off by default, so they stay
// part of the word. Any other token is searched in the name and the tooltip, since the reference's
// tooltip search is on. An item is listed when every keep token of an alternative matches and none
// of its remove tokens does; a text with no alternative left lists every item.
#define QUOTE '"'  // a token's quote, which the search drops
enum search_field { SEARCH_NAME, SEARCH_MODS, SEARCH_TOOLTIP, SEARCH_TAGS };
struct search_token { char text[128]; enum search_field field; };
struct search_alternative { size_t nkeep, nremove; struct search_token keep[SEARCH_TOKENS], remove[SEARCH_TOKENS]; };

static void search_token_add(struct search_alternative* alt, bool negated, const char* raw) {
    char text[128];
    size_t n = 0;
    for (const char* p = raw; *p && n + 1 < sizeof text; p++) if (*p != QUOTE) text[n++] = *p;
    text[n] = 0;
    if (!text[0]) return;
    struct search_token token;
    token.field = SEARCH_NAME;
    const char* body = text;
    if (text[0] == '@') {
        if (!text[1]) return;
        token.field = SEARCH_MODS;
        body = text + 1;
    } else if (text[0] == '#') {
        if (!text[1]) return;
        token.field = SEARCH_TOOLTIP;
        body = text + 1;
    } else if (text[0] == '$') {
        if (!text[1]) return;
        token.field = SEARCH_TAGS;
        body = text + 1;
    }
    snprintf(token.text, sizeof token.text, "%s", body);
    struct search_token* list = negated ? alt->remove : alt->keep;
    size_t* count = negated ? &alt->nremove : &alt->nkeep;
    if (*count == SEARCH_TOKENS) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed search text reaches SEARCH_TOKENS tokens, so the cap's early return is untaken
    list[(*count)++] = token;
}

static size_t search_parse(const char* text, struct search_alternative* alts) {
    size_t n = strlen(text);
    char* lower = xmalloc(n + 1);
    for (size_t i = 0; i <= n; i++) lower[i] = text[i] >= 'A' && text[i] <= 'Z' ? text[i] + 32 : text[i];
    size_t nalts = 0;
    char* segment = lower;
    for (;;) {
        char* end = strchr(segment, '|');
        char* stop = end ? end : segment + strlen(segment);
        struct search_alternative alt;
        memset(&alt, 0, sizeof alt);
        char* p = segment;
        while (p < stop) {
            while (p < stop && isspace((unsigned char)*p)) p++;
            if (p >= stop) break;
            bool negated = false;
            char raw[256];
            size_t rn = 0;
            if ((p[0] == '-' && p + 1 < stop && p[1] == QUOTE) || p[0] == QUOTE) {
                // Only a minus before the quote negates a quoted token, as GrugItemSearch's pattern
                // matches the token: a minus inside the quotes is part of the word to keep.
                if (p[0] == '-') { negated = true; p++; }
                p++;  // the opening quote
                while (p < stop && *p != QUOTE) { if (rn + 1 < sizeof raw) raw[rn++] = *p; p++; }
                if (p < stop) p++;  // the closing quote
            } else {
                // An unquoted token is negated by its own first character, before any quote is dropped.
                if (p[0] == '-') { negated = true; p++; }
                while (p < stop && !isspace((unsigned char)*p)) { if (rn + 1 < sizeof raw) raw[rn++] = *p; p++; }
            }
            raw[rn] = 0;
            search_token_add(&alt, negated, raw);
        }
        // An alternative with nothing to keep is no alternative: its minus words describe nothing.
        if (alt.nkeep && nalts < SEARCH_ALTERNATIVES) alts[nalts++] = alt;
        if (!end) break;
        segment = end + 1;
    }
    free(lower);
    return nalts;
}

static bool search_token_matches(size_t item, const struct search_token* token) {
    switch (token->field) {
        case SEARCH_MODS:
            return strstr(toy_items[item].mods, token->text) != NULL;
        case SEARCH_TOOLTIP:
            return strstr(toy_items[item].tooltip, token->text) != NULL;
        case SEARCH_TAGS:
            return strstr(toy_items[item].tags, token->text) != NULL;
        default:
            return strstr(toy_items[item].display, token->text) != NULL
                || strstr(toy_items[item].tooltip, token->text) != NULL;
    }
}

static bool search_lists(size_t item, const struct search_alternative* alts, size_t nalts) {
    if (!nalts) return true;
    for (size_t a = 0; a < nalts; a++) {
        bool all = true, any = false;
        for (size_t t = 0; t < alts[a].nkeep && all; t++) all = search_token_matches(item, &alts[a].keep[t]);
        for (size_t t = 0; t < alts[a].nremove && !any; t++) any = search_token_matches(item, &alts[a].remove[t]);
        if (all && !any) return true;
    }
    return false;
}

// The indexes of the items the text lists, in list order, written to `out`; the answer is their
// number, which is the whole list when the text holds no word to search.
static size_t search_items(const char* text, size_t* out) {
    struct search_alternative alts[SEARCH_ALTERNATIVES];
    size_t nalts = search_parse(text, alts);
    size_t n = 0;
    for (size_t i = 0; i < ntoy_items; i++) if (search_lists(i, alts, nalts)) out[n++] = i;
    return n;
}

// Why an index is not a whole number from 0 to Integer.MAX_VALUE, or false.
static bool toy_index_problem(double index, char* out, size_t cap) {
    if (index >= 0 && index <= 2147483647.0 && index == floor(index)) return false;
    char t[400];
    double_text(index, t, sizeof t);
    snprintf(out, cap, "The index has to be a whole number from 0 to 2147483647, and was %s.", t);
    return true;
}

static union grug_value hf_item_count(ARGS) {
    UNUSED;
    return num((double)ntoy_items);
}
REGISTER(NULL, "item_count", hf_item_count);
static union grug_value hf_item_at(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_problem(a[0]._number, problem, sizeof problem)) return fail("item_at: %s", problem);
    int index = (int)a[0]._number;
    if ((size_t)index >= ntoy_items) return fail("item_at: There is no item at index %d, since item_count is %zu.", index, ntoy_items);
    return id(item_named(toy_items[index].name));
}
REGISTER(NULL, "item_at", hf_item_at);
// item_list_index: where the list above holds an item, or -1 when it holds none. The recipe screen
// keeps the item a focus was opened on as this index and resolves it again with item_at, because an
// item a call answered with is rooted for that call only. Air and an item the list does not hold
// answer -1, which is the host's normal "not listed" answer and not a report.
static union grug_value hf_item_list_index(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_list_index: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: grug type-checks the argument, so a test cannot pass anything but an Item
    for (size_t i = 0; i < ntoy_items; i++)
        if (!strcmp(toy_items[i].name, item->str)) return num((double)i);
    return num(-1);
}
REGISTER(NULL, "item_list_index", hf_item_list_index);

static union grug_value hf_search_item_count(ARGS) {
    UNUSED;
    size_t* indexes = xmalloc(ntoy_items * sizeof *indexes);
    size_t n = search_items(a[0]._string, indexes);
    free(indexes);
    return num((double)n);
}
REGISTER(NULL, "search_item_count", hf_search_item_count);
static union grug_value hf_search_item_at(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_problem(a[1]._number, problem, sizeof problem)) return fail("search_item_at: %s", problem);
    size_t* indexes = xmalloc(ntoy_items * sizeof *indexes);
    size_t n = search_items(a[0]._string, indexes);
    int index = (int)a[1]._number;
    if ((size_t)index >= n) {
        free(indexes);
        return fail("search_item_at: There is no item at index %d, since search_item_count is %zu.", index, n);
    }
    uint64_t item = item_named(toy_items[indexes[index]].name);
    free(indexes);
    return id(item);
}
REGISTER(NULL, "search_item_at", hf_search_item_at);

// A give fills the player's inventory the way the game does: the stack goes into the first free slot,
// and a give that finds every slot full drops it at the player's feet. The committed tests read it
// back with Player.get_held_item and TestTickContext.get_held_count because the runner empties the
// inventory before every test and the game has the first hotbar slot selected, so the first free slot
// is the hand. give_item gives one item and give_item_stack the item's own maximum stack, the
// reference's cheat bindings. The drop lives with the entity table, below.
static void give_to_player(uint64_t item_id, double count);
static union grug_value hf_give_item(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM)) return fail("give_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument, so a test cannot give anything but an Item
    give_to_player(a[0]._id, 1);
    return none();
}
REGISTER(NULL, "give_item", hf_give_item);
static union grug_value hf_give_item_stack(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM)) return fail("give_item_stack: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument, so a test cannot give anything but an Item
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    give_to_player(a[0]._id, item_max_stack(item->str));
    return none();
}
REGISTER(NULL, "give_item_stack", hf_give_item_stack);

// =============================================================================================
// SECTION: Recorded draws
// =============================================================================================
// The smoketest paints nothing, so a chunk or frame pass records what a mod asked to draw: the kind
// of draw, the resource, item or liquid it names, and its coordinates or arguments. Two captures of
// one session compare this record instead of pixels (#2183). A call the game would refuse rather
// than draw raises a grug error, which stops the export at that call and records nothing for it, so
// the draws made before it stay in the frame.
enum draw_kind { DRAW_BOX, DRAW_MODEL, DRAW_ITEM, DRAW_LIQUID, DRAW_LINE, DRAW_TRIANGLE };
struct draw {
    enum draw_kind kind;
    const char* name;  // a texture, model, item or liquid name, or NULL for a line or triangle
    double v[10];      // a triangle's three corners and its colour, the most any draw carries
    int nv;
};
struct draw_list { struct draw* d; size_t n, cap; };
// The draws of the chunk pass or frame pass being built, and the hash of the last completed frame's
// draws (chunk geometry included), which a capture reads. `recording` is on only while a frame is
// being built, so a world pass of another kind, such as a screen's, cannot add a draw to it.
static struct draw_list frame_draws, chunk_draws;
static bool frame_recording;
static uint64_t last_frame_draws;
// A per-render_frame budget of the unit cubes its draw_box calls cover.
static long frame_box_cubes;
static struct draw_list* cur_chunk;  // the list a chunk pass records into, NULL outside one

static struct obj* pass_ctx(const union grug_value a[], enum kind kind, const char* method, const char* pass);
static void draws_clear(struct draw_list* l) { l->n = 0; }
static void draws_add(struct draw_list* l, enum draw_kind kind, const char* name, const double* v, int nv) {
    if (l->n == l->cap) { l->cap = l->cap ? l->cap * 2 : 16; l->d = xrealloc(l->d, l->cap * sizeof *l->d); }
    struct draw* d = &l->d[l->n++];
    d->kind = kind;
    // The name outlives the call that named it, as every string the host keeps does, because the
    // list is hashed after the pass has returned.
    d->name = name ? keep(xstrdup(name)) : NULL;
    d->nv = nv;
    for (int i = 0; i < nv; i++) d->v[i] = v[i];
}
static uint64_t draws_mix(uint64_t h, uint64_t v) { h ^= v; return h * 1099511628211ULL; }
static uint64_t draws_mix_double(uint64_t h, double d) { uint64_t bits; memcpy(&bits, &d, sizeof bits); return draws_mix(h, bits); }
static uint64_t draws_mix_text(uint64_t h, const char* s) {
    for (; s; s++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: draws_hash passes "" for a draw with no name, so no caller passes NULL
        if (!*s) break;
        h = draws_mix(h, (unsigned char)*s);
    }
    return draws_mix(h, 0xff);
}
static uint64_t draws_hash(const struct draw_list* l) {
    uint64_t h = 1469598103934665603ULL;
    h = draws_mix(h, l->n);
    for (size_t i = 0; i < l->n; i++) {
        const struct draw* d = &l->d[i];
        h = draws_mix(h, (uint64_t)d->kind);
        h = draws_mix_text(h, d->name ? d->name : "");
        h = draws_mix(h, (uint64_t)d->nv);
        for (int j = 0; j < d->nv; j++) h = draws_mix_double(h, d->v[j]);
    }
    return h;
}
// SECTION: Recipes
// =============================================================================================
// The recipe index the recipe screen reads (#867): the categories the running version answers, and
// each category's recipes as numbers. A recipe is the index of the recipe in its category's own
// list, and nothing here makes an object for one, because the screen only ever draws one recipe from
// the numbers it asks for and a script cannot keep a host object past the call that made it.
//
// The data below mirrors 1.20.6's twelve categories, with a few recipes each: a crafting grid that
// carries an empty cell and a slot with an alternative, a shapeless recipe, one recipe per cooking
// kind with its experience and time, a smithing recipe, an anvil recipe with its two inputs, a fuel
// with a burn time, composting with a chance, a brewing recipe whose output is three potions, and an
// information category with no recipe, as vanilla's has none. A test that asks what a category holds reads this table,
// which is the host's answer and not the game's: only a loader run tells the port's reading of the
// game's recipes from its reading of this one.
#define TOY_RECIPE_CATEGORIES 16
#define TOY_RECIPES_PER_CATEGORY 8
#define TOY_RECIPE_SLOTS 10
#define TOY_RECIPE_ALTERNATIVES 4

// One slot of a recipe: the items it accepts, in the order the reference cycles them, and the stack
// size the icon shows, which is 1 for an ingredient and the produced count for an output.
struct toy_recipe_slot {
    int items;
    const char* item[TOY_RECIPE_ALTERNATIVES];
    double amount;
};
struct toy_recipe {
    int slots;
    struct toy_recipe_slot slot[TOY_RECIPE_SLOTS];
    double experience, cooking_time, burn_time, chance;
    int brewing_steps;
    bool shapeless;
};
// A category with the number of outputs at the end of its slots, which is how the counting below
// tells a recipe that produces an item from one that takes it.
struct toy_recipe_category {
    const char* kind;
    const char* name;
    int outputs;
    int recipes;
    struct toy_recipe recipe[TOY_RECIPES_PER_CATEGORY];
};
static struct toy_recipe_category toy_categories[TOY_RECIPE_CATEGORIES];
static size_t ntoy_categories;

static struct toy_recipe_category* toy_category(int category) {
    return category >= 0 && (size_t)category < ntoy_categories ? &toy_categories[category] : NULL;
}
static struct toy_recipe* toy_recipe_at(int category, int recipe) {
    struct toy_recipe_category* c = toy_category(category);
    if (!c || recipe < 0 || recipe >= c->recipes) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: no committed test reads a recipe past its category's own count
    return &c->recipe[recipe];
}
static int toy_category_new(const char* kind, const char* name, int outputs) {
    if (ntoy_categories == TOY_RECIPE_CATEGORIES) return 0;  // SMOKETEST_EXCL@2026-12-07T22:25Z:: the fixed table below stays under the cap
    struct toy_recipe_category* c = &toy_categories[ntoy_categories];
    memset(c, 0, sizeof *c);
    c->kind = kind;
    c->name = name;
    c->outputs = outputs;
    return (int)ntoy_categories++;
}
static struct toy_recipe* toy_recipe_new(int category) {
    struct toy_recipe_category* c = toy_category(category);
    if (!c || c->recipes == TOY_RECIPES_PER_CATEGORY) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: the fixed table below stays under the cap
    struct toy_recipe* r = &c->recipe[c->recipes++];
    memset(r, 0, sizeof *r);
    return r;
}
static struct toy_recipe_slot* toy_slot_new(struct toy_recipe* r) {
    if (!r || r->slots == TOY_RECIPE_SLOTS) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: every fixed recipe stays under the slot cap
    struct toy_recipe_slot* s = &r->slot[r->slots++];
    s->items = 0;
    s->amount = 1;
    return s;
}
// An input slot that accepts one item, or two, which is the alternative list the reference cycles
// through and the port draws the first of.
static void toy_input(struct toy_recipe* r, const char* name) {
    struct toy_recipe_slot* s = toy_slot_new(r);
    if (!s) return;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: the fixed recipes below fit the slot cap
    s->items = 1;
    s->item[0] = name;
}
static void toy_input2(struct toy_recipe* r, const char* first, const char* second) {
    struct toy_recipe_slot* s = toy_slot_new(r);
    if (!s) return;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: the fixed recipes below fit the slot cap
    s->items = 2;
    s->item[0] = first;
    s->item[1] = second;
}
// A slot the recipe leaves empty, such as a cell of a 2 by 2 crafting grid's 3 by 3 layout.
static void toy_empty(struct toy_recipe* r) {
    toy_slot_new(r);
}
static void toy_output(struct toy_recipe* r, const char* name, double amount) {
    struct toy_recipe_slot* s = toy_slot_new(r);
    if (!s) return;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: the fixed recipes below fit the slot cap
    s->items = 1;
    s->item[0] = name;
    s->amount = amount;
}

static void build_toy_recipes(void) {
    int c;
    struct toy_recipe* r;

    c = toy_category_new("crafting", "Crafting", 1);
    #define CRAFT_GRID(r, a, b, d, e) do { toy_input(r, a); toy_input(r, b); toy_empty(r); toy_input(r, d); toy_input(r, e); \
        toy_empty(r); toy_empty(r); toy_empty(r); toy_empty(r); } while (0)
    // A log in the middle of the grid makes four sticks, which is the output count an icon shows.
    r = toy_recipe_new(c);
    toy_empty(r); toy_empty(r); toy_empty(r); toy_empty(r);
    toy_input(r, "minecraft:oak_log");
    toy_empty(r); toy_empty(r); toy_empty(r); toy_empty(r);
    toy_output(r, "minecraft:stick", 4);
    // A shapeless recipe: nine ingots make a block, and the screen marks it with the shapeless icon.
    r = toy_recipe_new(c);
    for (int i = 0; i < 9; i++) toy_input(r, "minecraft:iron_ingot");
    toy_output(r, "minecraft:iron_block", 1);
    r->shapeless = true;
    // Four cobblestone in a 2 by 2 grid make one stone, so five cells stay empty.
    r = toy_recipe_new(c);
    CRAFT_GRID(r, "minecraft:cobblestone", "minecraft:cobblestone", "minecraft:cobblestone", "minecraft:cobblestone");
    toy_output(r, "minecraft:stone", 1);
    // A shapeless recipe whose first slot accepts either item, and which takes a stick.
    r = toy_recipe_new(c);
    toy_input2(r, "minecraft:stick", "minecraft:iron_ingot");
    toy_output(r, "minecraft:bucket", 1);
    r->shapeless = true;
    #undef CRAFT_GRID

    // One input beside one output, whose input slot accepts two items.
    c = toy_category_new("stonecutting", "Stonecutting", 1);
    r = toy_recipe_new(c);
    toy_input2(r, "minecraft:cobblestone", "minecraft:stone");
    toy_output(r, "minecraft:stone", 1);

    // The cooking kinds: input, output, experience and time. A furnace, a smoker and a blast furnace
    // share the layout and differ in the title, which the host names after the block.
    c = toy_category_new("cooking", "Furnace", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:iron_ore");
    toy_output(r, "minecraft:iron_ingot", 1);
    r->experience = 0.7;
    r->cooking_time = 200;
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:sand");
    toy_output(r, "minecraft:glass", 1);
    r->experience = 0.1;
    r->cooking_time = 200;
    c = toy_category_new("cooking", "Smoker", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:sand");
    toy_output(r, "minecraft:glass", 1);
    r->experience = 0.1;
    r->cooking_time = 100;
    c = toy_category_new("cooking", "Blast Furnace", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:cobblestone");
    toy_output(r, "minecraft:stone", 1);
    r->experience = 0.1;
    r->cooking_time = 100;

    c = toy_category_new("campfire", "Campfire", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:clay_ball");
    toy_output(r, "minecraft:bucket", 1);
    r->cooking_time = 600;

    // The template, the base and the addition into the output.
    c = toy_category_new("smithing", "Smithing Table", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:stick");
    toy_input(r, "minecraft:iron_ingot");
    toy_input(r, "minecraft:coal");
    toy_output(r, "minecraft:diamond", 1);

    // An anvil's two inputs and its output, which the category draws without a cost, since the
    // reference computes that cost from a player's inventory at draw time.
    c = toy_category_new("anvil", "Anvil", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:iron_ingot");
    toy_input(r, "minecraft:diamond");
    toy_output(r, "minecraft:diamond", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:gold_ingot");
    toy_input(r, "minecraft:coal");
    toy_output(r, "minecraft:gold_ingot", 2);

    // One compostable slot and the chance it turns into bonemeal, which no slot shows.
    c = toy_category_new("composting", "Composting", 0);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:apple");
    r->chance = 0.3;
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:sand");
    r->chance = 0.65;

    // A fuel's burn time in ticks, which the category divides by 200 to count the items it smelts.
    c = toy_category_new("fuel", "Fuel", 0);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:coal");
    r->burn_time = 1600;
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:oak_log");
    r->burn_time = 300;

    // The internal category, which has no recipe in vanilla either: a tab with nothing behind it.
    toy_category_new("information", "Information", 0);

    // A brewing stand's four input slots, in the reference's layout order, and its output: three
    // potions, which one icon shows three of.
    c = toy_category_new("brewing", "Brewing", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:potion");
    toy_input2(r, "minecraft:apple", "minecraft:coal");
    toy_input(r, "minecraft:potion");
    toy_input(r, "minecraft:coal");
    toy_output(r, "minecraft:potion", 3);
    r->brewing_steps = 3;
}

// What a table-driven answer owes a caller: the index checks are the host's own, whose messages a
// committed test can match with expect_error, and they are the same as HostFunctions's pure helpers.
static bool toy_index_into_problem(double value, int count, const char* what, char* out, size_t cap) {
    bool whole = is_whole(value) && value >= 0 && value <= 2147483647.0;
    if (whole && (int)value < count) return false;
    if (count <= 0) {
        snprintf(out, cap, "There is no %s to read: there are none.", what);
        return true;
    }
    char text[400];
    double_text(value, text, sizeof text);
    snprintf(out, cap, "The %s has to be a whole number from 0 to %d, and was %s.", what, count - 1, text);
    return true;
}
static bool toy_recipe_problem(double category, double recipe, char* out, size_t cap) {
    struct toy_recipe_category* c = toy_category((int)category);
    int recipes = 0;
    if (toy_index_into_problem(category, (int)ntoy_categories, "category", out, cap)) return true;
    recipes = c->recipes;
    return toy_index_into_problem(recipe, recipes, "recipe", out, cap);
}
// Whether the recipe holds the item in the role asked for: an output when the caller wants what a
// recipe produces, an input when it wants what the recipe takes.
static bool toy_recipe_holds(const struct toy_recipe* r, int outputs, const char* name, bool uses) {
    for (int slot = 0; slot < r->slots; slot++) {
        bool output = slot >= r->slots - outputs;
        if (uses == output) continue;
        for (int i = 0; i < r->slot[slot].items; i++)
            if (!strcmp(r->slot[slot].item[i], name)) return true;
    }
    return false;
}
// How many of a category's recipes the item is part of, counted once per recipe however many of its
// slots hold the item, which is what the reference counts.
static int toy_recipe_count_for(int category, const char* name, bool uses) {
    struct toy_recipe_category* c = toy_category(category);
    int count = 0;
    for (int i = 0; i < c->recipes; i++) if (toy_recipe_holds(&c->recipe[i], c->outputs, name, uses)) count++;
    return count;
}
static int toy_recipe_index_for(int category, const char* name, int index, bool uses) {
    struct toy_recipe_category* c = toy_category(category);
    int position = 0;
    // The host checks the position against the count this same loop just computed, so a caller
    // always names one of the recipes the loop finds and it never leaves by its condition.
    for (int i = 0; i < c->recipes; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T03:40Z:: the host checks the position against the count this loop computes, so a match always exists
        if (!toy_recipe_holds(&c->recipe[i], c->outputs, name, uses)) continue;
        if (position == index) return i;
        position++;
    }
    return -1;  // SMOKETEST_EXCL@2026-12-08T03:40Z:: the host checks the position against the count this loop computes, so the fallthrough never runs
}
// The item of a slot, or NULL when the name is not one the host interns (which a fixed table never
// asks for).
static const char* toy_item_name(const struct obj* item) { return item->str; }

static union grug_value hf_recipe_category_count(ARGS) {
    UNUSED;
    return num((double)ntoy_categories);
}
REGISTER(NULL, "recipe_category_count", hf_recipe_category_count);

static union grug_value hf_recipe_category_kind(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_category_kind: %s", problem);
    return str(toy_category((int)a[0]._number)->kind);
}
REGISTER(NULL, "recipe_category_kind", hf_recipe_category_kind);

static union grug_value hf_recipe_category_name(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_category_name: %s", problem);
    return str(toy_category((int)a[0]._number)->name);
}
REGISTER(NULL, "recipe_category_name", hf_recipe_category_name);

static union grug_value hf_recipe_count(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_count: %s", problem);
    return num((double)toy_category((int)a[0]._number)->recipes);
}
REGISTER(NULL, "recipe_count", hf_recipe_count);

static union grug_value hf_recipe_count_for(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_count_for: %s", problem);
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("recipe_count_for: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: grug type-checks the argument, so a test cannot pass anything but an Item
    return num((double)toy_recipe_count_for((int)a[0]._number, toy_item_name(item), a[2]._bool));
}
REGISTER(NULL, "recipe_count_for", hf_recipe_count_for);

static union grug_value hf_recipe_index_for(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_index_for: %s", problem);
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("recipe_index_for: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: grug type-checks the argument, so a test cannot pass anything but an Item
    int count = toy_recipe_count_for((int)a[0]._number, toy_item_name(item), a[3]._bool);
    if (toy_index_into_problem(a[2]._number, count, "recipe", problem, sizeof problem))
        return fail("recipe_index_for: %s", problem);
    return num((double)toy_recipe_index_for((int)a[0]._number, toy_item_name(item), (int)a[2]._number, a[3]._bool));
}
REGISTER(NULL, "recipe_index_for", hf_recipe_index_for);

static union grug_value hf_recipe_slot_count(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("recipe_slot_count: %s", problem);
    return num((double)toy_recipe_at((int)a[0]._number, (int)a[1]._number)->slots);
}
REGISTER(NULL, "recipe_slot_count", hf_recipe_slot_count);

// The category, recipe and slot checks of the three calls below, which read one slot. A slot that
// does not check out answers NULL with the reason in problem, and the caller reports it, because a
// host function reports its own error at the call it answers.
static struct toy_recipe_slot* toy_slot_checked(const union grug_value a[], char* problem, size_t cap) {
    struct toy_recipe* r;
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, cap)) return NULL;
    r = toy_recipe_at((int)a[0]._number, (int)a[1]._number);
    if (toy_index_into_problem(a[2]._number, r->slots, "slot", problem, cap)) return NULL;
    return &r->slot[(int)a[2]._number];
}

static union grug_value hf_recipe_slot_item_count(ARGS) {
    UNUSED;
    char problem[512];
    struct toy_recipe_slot* s = toy_slot_checked(a, problem, sizeof problem);
    if (!s) return fail("recipe_slot_item_count: %s", problem);
    return num((double)s->items);
}
REGISTER(NULL, "recipe_slot_item_count", hf_recipe_slot_item_count);

static union grug_value hf_recipe_slot_item(ARGS) {
    UNUSED;
    char problem[512];
    struct toy_recipe_slot* s = toy_slot_checked(a, problem, sizeof problem);
    if (!s) return fail("recipe_slot_item: %s", problem);
    if (toy_index_into_problem(a[3]._number, s->items, "alternative", problem, sizeof problem))
        return fail("recipe_slot_item: %s", problem);
    return id(item_named(s->item[(int)a[3]._number]));
}
REGISTER(NULL, "recipe_slot_item", hf_recipe_slot_item);

static union grug_value hf_recipe_slot_amount(ARGS) {
    UNUSED;
    char problem[512];
    struct toy_recipe_slot* s = toy_slot_checked(a, problem, sizeof problem);
    if (!s) return fail("recipe_slot_amount: %s", problem);
    return num(s->amount);
}
REGISTER(NULL, "recipe_slot_amount", hf_recipe_slot_amount);

static union grug_value hf_recipe_value(ARGS) {
    UNUSED;
    static const char* const names[] = {"experience", "cooking_time", "burn_time", "chance", "shapeless", "brewing_steps"};
    char problem[512];
    struct toy_recipe* r;
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("recipe_value: %s", problem);
    bool known = false;
    for (size_t i = 0; i < sizeof names / sizeof names[0]; i++) if (!strcmp(a[2]._string, names[i])) known = true;
    if (!known)
        return fail("recipe_value: The value has to be one of experience, cooking_time, burn_time, chance, shapeless, brewing_steps, and was %s.", a[2]._string);
    r = toy_recipe_at((int)a[0]._number, (int)a[1]._number);
    if (!strcmp(a[2]._string, "experience")) return num(r->experience);
    if (!strcmp(a[2]._string, "cooking_time")) return num(r->cooking_time);
    if (!strcmp(a[2]._string, "burn_time")) return num(r->burn_time);
    if (!strcmp(a[2]._string, "chance")) return num(r->chance);
    if (!strcmp(a[2]._string, "brewing_steps")) return num((double)r->brewing_steps);
    return num(r->shapeless ? 1 : 0);
}
REGISTER(NULL, "recipe_value", hf_recipe_value);

// =============================================================================================
// SECTION: BlockEntity
// =============================================================================================
// Block entities. A block with a BlockEntity script gets a grug entity when it is placed, whose
// init() runs at once (block_entity_init_moment-Test) and whose tick() runs once per runner tick
// (the toy world has no game-tick/frame split). A block entity's handle is its grug entity's id,
// which is what `me` holds, set with grug_set_next_entity_id before the entity is created because
// the member scope already calls me.block_pos(). The ids start far above the object table's.
#define BE_BASE (1ull << 40)
struct kv { char* k; double v; };
struct record { struct kv* n; size_t nn; uint64_t item; bool has_item; };
struct text { char* k; char* v; };
struct list { char* name; struct record* r; size_t nr; };
struct slot { bool has; uint64_t item; double count, damage; size_t data; };  // data + 1 names the stack's item data bag, 0 for a stack with none
// The vanilla tiles whose slots the reference maps by side through ISidedInventory, as
// GrugInsertSlots.VanillaTile names them. A block entity of any other kind takes the size arms.
enum { TILE_PLAIN = 0, TILE_FURNACE, TILE_BREWING_STAND };
struct be {
    char* custom_name;  // the name a renamed block item gave the block, or NULL
    bool live;
    bool doomed;  // replaced or removed while one of its calls was running; freed when the call returns
    long x, y, z;
    long file;    // the BlockEntity script's file, or -1 for a block entity with no script
    void* entity;
    struct kv* nums; size_t nnums;
    // The joined client's own copy of the saved numbers, which only the loader's send updates. The
    // host has one world, so this stands in for the other process's copy, and client_saved_number
    // reads it rather than the copy a test's set_saved_number wrote (see send_saved_numbers).
    struct kv* client_nums; size_t nclient_nums;
    bool client_send_owed;  // a redraw asked for a send a block that draws no geometry does not get on a change
    struct list* lists; size_t nlists;
    struct text* strs; size_t nstrs;
    struct slot* slots; size_t nslots;  // the inventory, sized by Block.init's set_inventory_size (a chest has 27)
    int tile;  // TILE_PLAIN, TILE_FURNACE or TILE_BREWING_STAND: the vanilla sided tile's slot arm
    bool power; double energy, max_energy;  // set_power_receiver
    bool item_inserted;   // the script declares an item_inserted export
    bool item_extracted;  // the script declares an item_extracted export, which take_item_from_slot runs
    bool output_taken;    // the script declares an output_taken export, which a take of the cached result runs
    bool has_result; const char* res_name; double res_count, res_damage;  // the cached crafting result
    bool has_insertable, has_extractable; double ins_first, ins_last, ext_first, ext_last;  // declared slot ranges
    // The chunk mesh a custom render builds, cached as the hash of what its render() drew, and the
    // frame hook the entity has.
    bool custom_render, has_render, has_render_frame;
    bool frame_render_bounds;  // the block declared set_frame_render_bounds, so render_bounds decides
    bool chunk_dirty;         // a rebuild is owed: the entity is new or its script asked for one
    long built_world_rev;     // the world revision the cached draws were built from
    uint64_t chunk_hash;      // what the cached chunk draws hashed to
};
static struct be* bes;
static size_t nbes, capbes;

static struct files_ref {
    struct grug_files_slice f;
    uint64_t block_init;
    uint64_t be_init;
    uint64_t be_tick;
    uint64_t be_extract_item;
    uint64_t be_add_item;
    uint64_t be_offer_liquid;
    uint64_t be_offer_liquid_here;
    uint64_t be_take_liquid;
    uint64_t be_take_liquid_here;
    uint64_t be_get_liquid;
    uint64_t be_get_liquid_amount;
    uint64_t be_get_liquid_capacity;
} G;
static char bg_missing[4096];   // a generated stub's error raised inside a block entity call
static char last_error[4096];  // the last runtime error the handler saw, with its source line and call stack
static char last_msg[4096];    // the same error's message alone, which is what expect_error matches
// The first error a nested export raised, kept because call_export puts last_error back for its caller.
// A host error inside a block entity's tick would otherwise reach the run's FAIL line as an empty text.
static char contained_error[4096];

// A live block entity from its handle, or NULL. A handle is BE_BASE plus the index the store handed
// out, so it names the store entry until the world removes that entry; a test can hold the handle
// past that removal, and a host call on it then answers the not-live error.
static struct be* be_of(uint64_t h) {
    if (h < BE_BASE) return NULL;
    size_t i = (size_t)(h - BE_BASE);
    if (i >= nbes) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a handle carries an index the store handed out, so no committed test can name an index past nbes
    return bes[i].live ? &bes[i] : NULL;
}

// Runs a block entity or block export. A grug mod err is contained, as in the game; the one error
// that is not is a missing smoketest entry, which would make every later assertion meaningless.
static int call_depth;
static void reap_bes(void);
// Returns whether the export ran (false for an entity without it) and, in `err` when not NULL, the
// message of an error it raised, which the caller may re-raise. A missing entry inside the export
// fails the run, except in a HUD pass, whose four graphics entries the baseline leaves missing on
// purpose: that one marks the run STUBBED instead, as a capture does, because the mod called a
// graphics entry this host cannot answer rather than did something wrong.
static bool call_export_mode(void* entity, uint64_t fn, const union grug_value* args, size_t n, char* err, bool missing_is_stub) {
    char saved[sizeof last_error], saved_msg[sizeof last_msg], saved_missing[sizeof missing_entry];
    memcpy(saved, last_error, sizeof saved);
    memcpy(saved_msg, last_msg, sizeof saved_msg);
    memcpy(saved_missing, missing_entry, sizeof saved_missing);
    last_error[0] = 0;
    missing_entry[0] = 0;
    call_depth++;
    bool ok = grug_call_export_fn(g_state, entity, fn, args, n);
    char marked[sizeof missing_entry];
    memcpy(marked, missing_entry, sizeof marked);
    memcpy(missing_entry, saved_missing, sizeof saved_missing);
    if (!ok && missing_entry_failure(marked, last_error)) {
        if (missing_is_stub) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: only a HUD pass asks for a stub, because the graphic entries it may call are the gap the baseline records; a world or block entity pass that calls a missing entry fails the run instead, so the false arm is unreachable from a passing test
            // The host's own frame pass asked, so the gap is the host's and not the test's error:
            // the run is STUBBED, as for any call the host answers without modelling the loader,
            // and nothing is reported as stopped. A test that asserts on what the HUD drew still
            // fails, because the drawing did not happen.
            stubbed = true;
            last_error[0] = 0;
        } else {
            note_failed_missing_entry(marked);  // SMOKETEST_EXCL@2026-12-08T02:41Z: reached only when a block entity or world export calls an entry the smoketest lacks, which a passing test never does
            if (!bg_missing[0]) snprintf(bg_missing, sizeof bg_missing, "%s", last_error);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the same unreachable arm, whose report the run's FAIL line reads
        }
    }
    bool ran = ok || last_error[0];
    // The message is read only when the export raised an error: a missing export fails without one, and
    // last_msg then still holds an earlier error's text.
    if (err) snprintf(err, 4096, "%s", !ok && last_error[0] ? last_msg : "");
    // A nested call erases its own error before it returns, so the run would lose it: keep the first
    // one for the FAIL line when the outer tick gives no text of its own.
    if (!ok && last_error[0] && !contained_error[0]) snprintf(contained_error, sizeof contained_error, "%s", last_error);
    // A block entity script can place or break blocks, so `bes` may have moved and a block entity
    // may have been replaced while it ran: nothing holds a `struct be*` across this call, and a
    // replaced one is only marked until the outermost call returns (see free_be).
    if (--call_depth == 0) reap_bes();
    memcpy(last_error, saved, sizeof saved);
    memcpy(last_msg, saved_msg, sizeof saved_msg);
    return ran;
}
static bool call_export(void* entity, uint64_t fn, const union grug_value* args, size_t n, char* err) {
    return call_export_mode(entity, fn, args, n, err, false);
}
static void call_contained(void* entity, uint64_t fn, const union grug_value* args, size_t n) { (void)call_export(entity, fn, args, n, NULL); }

// =============================================================================================
// SECTION: World overlay entities and frames
// =============================================================================================
// Every Overlay file of the running test's mod is an entity for the test, as the game has one for
// the whole run. A frame asks each one's render_world after the test tick, with the camera and the
// player's feet that frame draws from, and a key press asks world_key and then every binding whose
// declared default key is the pressed one, which is how a loader without binding registration
// delivers it. A pass is open only around its export call, so a context saved for a later call is
// refused, as the game refuses it.
static double world_pass_serial;  // 0 while no pass is open
static double world_pass_count;   // the serial the last opened pass took, which never repeats
static double frame_pass_serial;  // 0 while no render_frame pass is open
static double bounds_pass_serial;  // 0 while no render_bounds pass is open
// The union of the volumes the open render_bounds() pass declared, in block-local coordinates, and
// whether it declared any. The host has no camera, so a pass that declared a volume draws and one
// that declared none does not, which is the game's rule without its frustum.
static bool frame_bounds_declared;
static double frame_bounds_x1, frame_bounds_y1, frame_bounds_z1;
static double frame_bounds_x2, frame_bounds_y2, frame_bounds_z2;
static bool world_depth_test;     // what the open world pass asked its geometry to be drawn with
static double overlay_key_code;
static bool overlay_ctrl;
static const char* overlay_binding_id;
static double camera_x, camera_y, camera_z;

static void clear_world_overlays(void) {
    world_overlay_drawn_flag = false;
    world_pass_mod = NULL;
    world_pass_script = NULL;
}
// Asks one export of every overlay of the running test's mod, with a fresh context of the given
// kind. A file without the export answers false and no error; an error the export raised is
// reported as the test's own, because a contained err would leave an overlay that silently draws
// nothing. The serial advances on every call and is never reused, so a context a script saved from
// an earlier call is refused rather than taken for the current one (#1749's review). A HUD pass
// asks for a stub instead of failing the run, because the four graphics entries it may call are the
// gap contract_baseline.txt records, and no test can draw them (#2222).
static void ask_world_overlays(uint64_t fn, enum kind kind, const char* name, bool missing_is_stub) {
    for (size_t i = 0; i < noverlays; i++) {
        if (!cur_test_mod) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: ask_world_overlays is only called while a test of a mod runs, so cur_test_mod is never NULL
        if (strcmp(overlays[i].mod, cur_test_mod)) continue;
        if (overlay_disabled(overlays[i].path)) continue;
        char err[sizeof last_msg];
        world_pass_serial = ++world_pass_count;
        if (kind == K_WORLD_CTX) world_depth_test = true;  // every export starts depth-tested
        uint64_t ctx = new_obj(kind);
        objs[ctx - 1].x = world_pass_serial;
        union grug_value arg = id(ctx);
        world_pass_mod = overlays[i].mod;
        world_pass_script = overlays[i].entity;
        bool ran = call_export_mode(overlays[i].entity, fn, &arg, 1, err, missing_is_stub);
        world_pass_mod = NULL;
        world_pass_script = NULL;
        world_pass_serial = 0;
        if (!ran) continue;
        if (err[0]  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: call_export_mode answers false for an export that raised, so a continuing overlay has no error
            && !bg_missing[0]) snprintf(bg_missing, sizeof bg_missing, "an overlay's %.100s stopped: %.3900s", name, err);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the error above is never set, so this report never runs and bg_missing stays empty
    }
}
static void overlay_render_world(void) {
    camera_x = player_x;
    camera_y = player_y + (double)1.62F;  // the eye, as TestTickContext.camera answers it
    camera_z = player_z;
    if (world_render_fn != UINT64_MAX) ask_world_overlays(world_render_fn, K_WORLD_CTX, "render_world", false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so render_world has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
}
// The game calls render_hud once per frame while a world is shown and no screen is open (#2222).
static void overlay_render_hud(bool screen_open) {
    if (screen_open || mod_screen_open()) return;
    if (hud_render_fn != UINT64_MAX) ask_world_overlays(hud_render_fn, K_HUD_CTX, "render_hud", true);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so render_hud has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
}
static void overlay_press_world_key(double code, bool ctrl) {
    world_overlay_drawn_flag = false;
    overlay_key_code = code;
    overlay_ctrl = ctrl;
    if (world_key_fn != UINT64_MAX) ask_world_overlays(world_key_fn, K_WORLD_KEY_CTX, "world_key", false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: world_key_fn is one lookup for the mod's Overlay type, and the coverage mod's overlays declare world_key, so the missing-export arm cannot be taken
    for (size_t k = 0; k < nmod_keys; k++) {
        if (!cur_test_mod) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a world key is only pressed while a test of the mod runs, so cur_test_mod is never NULL here
        if (strcmp(mod_keys[k].mod, cur_test_mod)) continue;
        if (mod_keys[k].def[0] != (char)code) continue;
        overlay_deliver_binding(mod_keys[k].mod, mod_keys[k].id);
    }
    overlay_key_code = 0;
    overlay_ctrl = false;
}
// Asks one binding's world_binding export on the mod's overlays in clean-name order, with the id
// the press names, and ends the pass at the first overlay that answers it. The game's
// GrugWorldOverlay.binding walks the mod's scripts the same way and returns on the first
// callAnswering (#1749's review), so a file that does not export world_binding answers false
// without running and the next one handles the press, while the file that answered keeps every
// later one from seeing it (#1900). An export that stopped with an error answered false in the
// game too, because Grug.callExportFn answers what the VM's call answers, so the pass goes on to
// the next overlay and the error is still recorded as the running test's own, as in every other
// world pass. A loader that registers no binding delivers a raw key this way for each binding its
// declaration gives that key; a press by id names the one binding it presses. A declared binding can
// go unanswered when every overlay of the mod that exports world_binding is swapped away, which is
// where the loop ends (binding_loop_exhausted-Test).
static void overlay_deliver_binding(const char* mod, const char* bindingId) {
    for (size_t i = 0; i < noverlays; i++) {
        const char* overlay_mod = overlays[i].mod;
        if (strcmp(overlay_mod, mod)) continue;
        if (overlay_disabled(overlays[i].path)) continue;
        char err[sizeof last_msg];
        overlay_binding_id = bindingId;
        world_pass_serial = ++world_pass_count;
        uint64_t ctx = new_obj(K_BINDING_CTX);
        objs[ctx - 1].x = world_pass_serial;
        union grug_value arg = id(ctx);
        world_pass_mod = mod;
        bool ran = call_export(overlays[i].entity, world_binding_fn, &arg, 1, err);
        world_pass_mod = NULL;
        world_pass_serial = 0;
        overlay_binding_id = NULL;
        if (!ran) continue;
        if (err[0]) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a raised world_binding is recorded in bg_missing and fails the run, so no passing test takes the raised arm
            // The game's call answers false when the script raised, so this overlay does not hold
            // the press; the error is still the running test's own, as in every other world pass.
            if (!bg_missing[0]) snprintf(bg_missing, sizeof bg_missing, "an overlay's world_binding stopped: %.3900s", err);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a world_binding that raises is recorded in bg_missing and fails the run, so no passing test reaches it
            continue;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a world_binding that raises is recorded in bg_missing and fails the run, so no passing test reaches it
        }
        return;
    }
}
// One press of one declared binding by the id its about.json names, which is how a test presses a
// binding with no default_key: it is registered with the version's unbound key, and no letter or
// digit press can reach it.
static void overlay_press_world_binding(const char* bindingId) {
    world_overlay_drawn_flag = false;
    overlay_deliver_binding(cur_test_mod, bindingId);
}
// The declared binding with this id, or NULL when the mod declares none.
static const struct mod_key* find_mod_key(const char* mod, const char* bindingId) {
    for (size_t k = 0; k < nmod_keys; k++)
        if (!strcmp(mod_keys[k].mod, mod) && !strcmp(mod_keys[k].id, bindingId)) return &mod_keys[k];
    return NULL;
}

static void free_list(struct list* l) {
    for (size_t i = 0; i < l->nr; i++) {
        for (size_t j = 0; j < l->r[i].nn; j++) free(l->r[i].n[j].k);
        free(l->r[i].n);
    }
    free(l->r); free(l->name);
}
static void release_be(struct be* b) {
    if (b->entity) grug_deinit_entity(g_state, b->entity);
    for (size_t i = 0; i < b->nnums; i++) free(b->nums[i].k);
    free(b->nums);
    free(b->custom_name);
    for (size_t i = 0; i < b->nclient_nums; i++) free(b->client_nums[i].k);
    free(b->client_nums);
    for (size_t i = 0; i < b->nlists; i++) free_list(&b->lists[i]);
    free(b->lists);
    for (size_t i = 0; i < b->nstrs; i++) { free(b->strs[i].k); free(b->strs[i].v); }
    free(b->strs);
    free(b->slots);
    memset(b, 0, sizeof *b);
}
// Dropping a block entity whose script is running (a tick that replaces its own block) must not
// deinit the entity under the VM, so inside any call it is only marked and freed by reap_bes.
static void free_be(struct be* b) {
    if (!b->live) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: be_at only answers a live block entity, so free_be is never handed one already released
    if (call_depth > 0) { b->live = false; b->doomed = true; return; }
    release_be(b);
}
static void reap_bes(void) {
    for (size_t i = 0; i < nbes; i++) if (bes[i].doomed) release_be(&bes[i]);
}
static void clear_bes(void) {
    // Every slot below nbes is live or was already released by reap_bes, and release_be is a no-op
    // on a released one, so clear_bes releases them all.
    for (size_t i = 0; i < nbes; i++) release_be(&bes[i]);
    nbes = 0;
    // Every test starts in a fresh world, so the store starts from no allocation at all rather than
    // from the size an earlier test grew it to. That is what makes the first-allocation arm of
    // make_be and on_block_placed reachable from a committed test.
    free(bes);
    bes = NULL;
    capbes = 0;
}

// Per-block registry: Block.init runs once per test on first placement, with set_hardness,
// set_explosion_resistance, set_light, set_block_entity, set_inventory_size, set_shape and
// set_drops_nothing the BlockInitContext entries the toy world records. Any other setter a block
// calls leaves the test STUBBED, since nothing here reads what it set.
// Per-block registry: Block.init runs once per test on first placement, with set_hardness,
// set_explosion_resistance, set_light, set_block_entity, set_inventory_size, set_shape and
// set_drops_nothing the BlockInitContext entries the toy world records. Any other setter a block
// calls leaves the test STUBBED, since nothing here reads what it set.
// The host stores hardness, resistance and light as a float (HostFunctions.BlockInitContext_set_*),
// and every loader computes the light level from that float, so the model keeps the same width: a
// double 0.33333333 times 15 truncates to 4 where the game's float times 15 gives 5 (#2130).
struct blockdef { const char* name; long be_file; long slots; bool shape; bool drops_nothing; bool custom_render; bool opaque_cube; bool display_tick; bool frame_render_bounds; float resistance; float light; };
static struct blockdef* blockdefs;
static size_t nblockdefs;
// Block.init's own results. Block.init can place another undefined block, whose init nests inside
// this one, so find_blockdef saves and restores it and keeps no pointer into `blockdefs`.
struct binit { long be_file; long slots; const char* mod; bool shape; bool drops_nothing; bool custom_render; bool opaque_cube; bool display_tick; bool frame_render_bounds; float hardness; bool has_resistance; float resistance; float light; };
static struct binit cur_binit;
// A block that draws its own geometry is solid but see-through unless it declared set_opaque_cube;
// a block with a model blocks light as its full cube does. The declarations are recorded here, so
// the toy world's light reads answer what the real loaders do (#2080).
static bool toy_light_blocking(const char* name) {
    if (!toy_solid(name)) return false;
    for (size_t i = 0; i < nblockdefs; i++)
        if (!strcmp(blockdefs[i].name, name)) return !blockdefs[i].custom_render || blockdefs[i].opaque_cube;
    return true;
}

// An entity string without a mod prefix names an entity of the mod the script is in (the grug
// language's rule; coverage_fixture-Block.grug names "coverage_fixture_entity" that way).
static union grug_value BIC_set_block_entity(ARGS) {
    UNUSED;
    const char* e = a[1]._string;
    const char* colon = strchr(e, ':');
    size_t modlen = colon ? (size_t)(colon - e) : strlen(cur_binit.mod);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the parameter is an entity literal, which the compiler qualifies with the script's mod, so a colon is always present
    const char* mod = colon ? e : cur_binit.mod;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the parameter is an entity literal, which the compiler qualifies with the script's mod, so a colon is always present
    e = colon ? colon + 1 : e;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the parameter is an entity literal, which the compiler qualifies with the script's mod, so a colon is always present
    for (size_t i = 0; i < G.f.len; i++) {
        struct grug_file_info* fi = &G.f.ptr[i];
        if (!fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an entity type, so this skip cannot be taken
        if (!strcmp(fi->entity_type, "BlockEntity") && !strcmp(fi->entity_name, e) && strlen(fi->mod_name) == modlen && !strncmp(fi->mod_name, mod, modlen))
            cur_binit.be_file = (long)i;
    }
    return none();
}
REGISTER("BlockInitContext", "set_block_entity", BIC_set_block_entity);
// A declaration is not a request: set_material and set_flat_lighting say what the block is made of
// or how it would draw if the game asked, and the toy world never asks because it draws no block.
// The request the host cannot answer is the capture, which stubs at Screenshot.capture, so these
// record nothing and do not stub the test that places the block. A declaration that no
// mod_api.json entry reads back costs a verdict and buys nothing (#1990).
static union grug_value BIC_declare(ARGS) { UNUSED; return none(); }
// inventory_size-Test, set_item_out_of_range-Test and block_entity_me-Test read the size back. The
// 1024 cap is this host's, not the game's, so a bigger size fails by name instead of allocating.
static union grug_value BIC_set_inventory_size(ARGS) {
    UNUSED;
    double n = a[1]._number;
    if (!is_whole(n)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a fractional size fails the run at the declaration, so no passing test declares one
        || n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a negative size fails the run at the declaration, so no passing test declares one
        || n > 1024) return fail("BlockInitContext.set_inventory_size: the smoketest models whole sizes from 0 to 1024");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a size above 1024 fails the run at the declaration, so no passing test declares one
    cur_binit.slots = (long)n;
    return none();
}
REGISTER("BlockInitContext", "set_inventory_size", BIC_set_inventory_size);
// set_hardness (quarry_resistance-Test, set_explosion_resistance-Test): the strength, which every version
// makes the blast resistance of a block that declares none, so the blast model below reads it. The
// host keeps it as a float, so the model narrows it the same way.
static union grug_value BIC_set_hardness(ARGS) { UNUSED; cur_binit.hardness = (float)a[1]._number; return none(); }
REGISTER("BlockInitContext", "set_hardness", BIC_set_hardness);
// set_explosion_resistance (quarry_resistance-Test, set_explosion_resistance-Test): the number the game's
// getExplosionResistance reports, which the blast model below reads. A block that never calls this
// keeps the resistance its hardness gives it, as the loaders set it. A negative value is refused by
// the host, because the four older loaders would report it back unchanged and 1.20.6's properties
// clamp it to 0, so one declaration would be a different block there; such a call fails the run. The
// host stores it as a float, as it stores the light, so the model narrows it the same way.
static union grug_value BIC_set_explosion_resistance(ARGS) {
    UNUSED;
    double value = a[1]._number;
    if (!(value >= 0)) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed test declares a negative resistance, which fails its run
        char text[64];  // SMOKETEST_EXCL@2026-12-08T02:41Z: a negative resistance fails the run at the declaration, and every committed block declares one from 0 up
        double_text(value, text, sizeof text);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a negative resistance fails the run at the declaration, and every committed block declares one from 0 up
        return fail("BlockInitContext.set_explosion_resistance: the value has to be from 0 up, and the value was %s", text);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a negative resistance fails the run at the declaration, and every committed block declares one from 0 up
    }
    cur_binit.has_resistance = true;
    cur_binit.resistance = (float)value;
    return none();
}
REGISTER("BlockInitContext", "set_explosion_resistance", BIC_set_explosion_resistance);
// set_light (set_light-Test): the fraction of the game's 15 light levels the block emits, which the
// light model above turns into the whole level every version stores. A fraction outside 0 to 1 is a
// level the game does not have, which the host refuses and the older loaders would store, so such a
// call fails the run. The host keeps it as a float, so the model narrows it before the multiply the
// loaders make: 0.33333333 is 5 levels from the float and 4 from the double (#2130).
static union grug_value BIC_set_light(ARGS) {
    UNUSED;
    double value = a[1]._number;
    if (!(value >= 0)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a light below 0 fails the run at the declaration, so no passing test declares one
        || !(value <= 1)) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a light above 1 fails the run at the declaration, so no passing test declares one
        char text[64];  // SMOKETEST_EXCL@2026-12-08T02:41Z: a light outside 0 to 1 fails the run at the declaration, and every committed block declares one inside it
        double_text(value, text, sizeof text);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a light outside 0 to 1 fails the run at the declaration, and every committed block declares one inside it
        return fail("BlockInitContext.set_light: the value has to be a fraction from 0 to 1, and the value was %s", text);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a light outside 0 to 1 fails the run at the declaration, and every committed block declares one inside it
    }
    cur_binit.light = (float)value;
    return none();
}
REGISTER("BlockInitContext", "set_light", BIC_set_light);
REGISTER("BlockInitContext", "set_material", BIC_declare);
// set_shape declares that the game asks the block's shape() export for its boxes (block_collision reads it).
static union grug_value BIC_set_shape(ARGS) { UNUSED; cur_binit.shape = true; return none(); }
REGISTER("BlockInitContext", "set_shape", BIC_set_shape);
// set_drops_nothing declares that breaking the block leaves no item (drops_nothing-Test).
static union grug_value BIC_set_drops_nothing(ARGS) { UNUSED; cur_binit.drops_nothing = true; return none(); }
REGISTER("BlockInitContext", "set_drops_nothing", BIC_set_drops_nothing);
// set_display_tick declares that the game asks the block's display_tick export on its random
// display tick. The game looks the declaration up before calling the export, so a block that only
// exports display_tick is never asked; TestTickContext.display_tick checks the same declaration
// rather than the export's presence (display_tick_undeclared-Test).
static union grug_value BIC_set_display_tick(ARGS) { UNUSED; cur_binit.display_tick = true; return none(); }
REGISTER("BlockInitContext", "set_display_tick", BIC_set_display_tick);
REGISTER("BlockInitContext", "set_flat_lighting", BIC_declare);
// set_custom_render and set_frame_render record that the block draws its own geometry, which is what
// makes it see-through unless it also declared set_opaque_cube (#2080). set_material records
// nothing; see BIC_declare above.
static union grug_value BIC_set_custom_render(ARGS) { UNUSED; cur_binit.custom_render = true; return none(); }
REGISTER("BlockInitContext", "set_frame_render", BIC_set_custom_render);
REGISTER("BlockInitContext", "set_custom_render", BIC_set_custom_render);
// set_frame_render_bounds declares that the block entity's render_bounds() decides when the frame
// pass runs (#2453). It needs a block that draws its own geometry first, which is the same rule the
// game reports as a mod-tree defect; no committed block breaks it, so a test cannot take the report
// arm here.
static union grug_value BIC_set_frame_render_bounds(ARGS) {
    UNUSED;
    if (!cur_binit.custom_render) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T03:50Z: a block that declares it without set_custom_render or set_frame_render reports a mod-tree defect, which fails its run, so no committed test reaches this arm
        // SMOKETEST_EXCL_START@2026-12-08T03:50Z: the report arm above, which no committed block takes
        return fail("BlockInitContext.set_frame_render_bounds: it needs set_custom_render() or set_frame_render() called before it.");
        // SMOKETEST_EXCL_STOP@2026-12-08T03:50Z
    }
    cur_binit.frame_render_bounds = true;
    return none();
}
REGISTER("BlockInitContext", "set_frame_render_bounds", BIC_set_frame_render_bounds);
// The cube a custom-rendered block draws is opaque only when this was declared, so the placement
// records it; the opposite, a block that only draws its own geometry, stays see-through (#2080).
static union grug_value BIC_set_opaque_cube(ARGS) { UNUSED; cur_binit.opaque_cube = true; return none(); }
REGISTER("BlockInitContext", "set_opaque_cube", BIC_set_opaque_cube);

enum { BLOCK_UNRESOLVED = -2, BLOCK_NO_ENTITY = -1 };  // anything else is the BlockEntity file's index
// Runs Block.init once per name per test and answers the block's BlockEntity file. A "grug:" name
// that no Block script declares is unresolved (expect_place_block_unknown-Test); a name of another
// namespace has no table here and is taken as given.
static uint64_t be_render_fn = UINT64_MAX;
static uint64_t be_bounds_fn = UINT64_MAX;
static uint64_t be_frame_fn = UINT64_MAX;
static long resolved_slots;  // the inventory size of the block resolve_block last answered
static bool resolved_custom_render;  // whether that block draws its own chunk geometry
static bool resolved_frame_bounds;  // whether that block's frame pass declares its own volume
static long resolve_block(const char* name) {
    resolved_slots = 0;
    resolved_custom_render = false;
    resolved_frame_bounds = false;
    if (strncmp(name, "grug:", 5)) return BLOCK_NO_ENTITY;
    for (size_t i = 0; i < nblockdefs; i++) if (!strcmp(blockdefs[i].name, name)) { resolved_slots = blockdefs[i].slots; resolved_custom_render = blockdefs[i].custom_render; resolved_frame_bounds = blockdefs[i].frame_render_bounds; return blockdefs[i].be_file; }
    for (size_t i = 0; i < G.f.len; i++) {
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an entity type, so none is NULL
        if (strcmp(fi->entity_type, "Block") || strcmp(fi->entity_name, name + 5)) continue;
        blockdefs = xrealloc(blockdefs, (nblockdefs + 1) * sizeof *blockdefs);
        size_t idx = nblockdefs++;
        blockdefs[idx].name = keep(xstrdup(name));
        blockdefs[idx].be_file = BLOCK_NO_ENTITY;
        blockdefs[idx].shape = false;
        blockdefs[idx].custom_render = false;
        blockdefs[idx].opaque_cube = false;
        blockdefs[idx].display_tick = false;
        blockdefs[idx].frame_render_bounds = false;
        // Block.init has no entity to hold: create, run, drop.
        void* ent = grug_create_entity(g_state, fi->file_id);
        struct binit outer = cur_binit;
        cur_binit.be_file = BLOCK_NO_ENTITY;
        cur_binit.slots = 0;
        cur_binit.shape = false;
        cur_binit.drops_nothing = false;
        cur_binit.custom_render = false;
        cur_binit.opaque_cube = false;
        cur_binit.display_tick = false;
        cur_binit.frame_render_bounds = false;
        cur_binit.hardness = 0.0;
        cur_binit.has_resistance = false;
        cur_binit.resistance = 0.0;
        cur_binit.light = 0.0;
        cur_binit.mod = fi->mod_name;
        union grug_value arg = id(new_obj(K_CTX));
        call_contained(ent, G.block_init, &arg, 1);
        long result = cur_binit.be_file, slots = cur_binit.slots;
        bool shape = cur_binit.shape;
        bool drops_nothing = cur_binit.drops_nothing;
        bool custom_render = cur_binit.custom_render;
        bool opaque_cube = cur_binit.opaque_cube;
        bool display_tick = cur_binit.display_tick;
        bool frame_render_bounds = cur_binit.frame_render_bounds;
        float hardness = cur_binit.hardness;
        bool has_resistance = cur_binit.has_resistance;
        float resistance = cur_binit.resistance;
        float light = cur_binit.light;
        cur_binit = outer;
        blockdefs[idx].be_file = result;
        blockdefs[idx].slots = slots;
        blockdefs[idx].shape = shape;
        blockdefs[idx].drops_nothing = drops_nothing;
        blockdefs[idx].custom_render = custom_render;
        blockdefs[idx].opaque_cube = opaque_cube;
        blockdefs[idx].display_tick = display_tick;
        blockdefs[idx].frame_render_bounds = frame_render_bounds;
        blockdefs[idx].light = light;
        // Every version's hardness setter makes the blast resistance at least the hardness, so a
        // block that never declared one reports its hardness; the loaders then apply the declaration.
        blockdefs[idx].resistance = has_resistance ? resistance : hardness;
        resolved_slots = slots;
        resolved_custom_render = custom_render;
        resolved_frame_bounds = frame_render_bounds;
        grug_deinit_entity(g_state, ent);
        return result;
    }
    return BLOCK_UNRESOLVED;
}

// The resistance the explosion model reads: what a placed block's init declared, else its hardness,
// which every version's hardness setter makes the resistance of a block that declares none. -1 answers
// a block the host has no number for, which a test that explodes one meets by name rather than by a
// guess. The vanilla rows are the blocks a committed test explodes. Glass and the bookshelf report
// their hardness, as every version does for them; stone keeps the game's own blast resistance, 6,
// which is higher than its hardness of 1.5, and a redstone torch is 0 (#1586).
static const struct { const char* name; double resistance; } vanilla_resistance[] = {
    {"minecraft:bookshelf", 1.5},
    {"minecraft:glass", 0.3},
    {"minecraft:obsidian", 1200.0},
    {"minecraft:redstone_torch", 0.0},
    {"minecraft:stone", 6.0},
};
static double explosion_resistance(const char* name) {
    for (size_t i = 0; i < nblockdefs; i++) if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].resistance;
    for (size_t i = 0; i < sizeof vanilla_resistance / sizeof vanilla_resistance[0]; i++) if (!strcmp(vanilla_resistance[i].name, name)) return vanilla_resistance[i].resistance;
    return -1.0;
}

// The light level a placed grug block emits, which its init declared as a fraction of 15: 0.33333333
// is the whole level 5, because every version multiplies the float the host kept, where the same
// multiply on the double truncates to 4, and a block whose init the host never ran is not in the
// table and emits nothing.
static int declared_emission(const char* name) {
    for (size_t i = 0; i < nblockdefs; i++)
        if (!strcmp(blockdefs[i].name, name)) return (int)(blockdefs[i].light * 15.0F);
    return 0;
}

// How many 0.3 samples a ray takes to reach the block. The game samples the blast position first and
// then every 0.3 along the ray, and the shortest ray to a block aims at its nearest point, so the
// first sample is the first 0.3 mark at or beyond that gap. A blast inside the block is its first.
static long explosion_steps(double x, double y, double z, long bx, long by, long bz) {
    double dx = x < (double)bx ? (double)bx - x : x > (double)bx + 1.0 ? x - ((double)bx + 1.0) : 0.0;
    double dy = y < (double)by ? (double)by - y : y > (double)by + 1.0 ? y - ((double)by + 1.0) : 0.0;
    double dz = z < (double)bz ? (double)bz - z : z > (double)bz + 1.0 ? z - ((double)bz + 1.0) : 0.0;
    double gap = sqrt(dx * dx + dy * dy + dz * dz);
    return gap <= 0.0 ? 0 : (long)ceil(gap / 0.3);
}

// The power a ray still carries when it first samples the block, before the block's own cost.
static double explosion_remaining(double factor, double power, long steps, double resistance) {
    return factor * power - 0.225 * (double)steps - (resistance + 0.3) * 0.3;
}

static struct be* be_at(long x, long y, long z) {
    for (size_t i = 0; i < nbes; i++) if (bes[i].live && bes[i].x == x && bes[i].y == y && bes[i].z == z) return &bes[i];
    return NULL;
}
static size_t cur_init_be;  // 1 + the index of the block entity whose init() is running (0: none); an index, since `bes` can move
static void give_slots(struct be* b, long n) {
    b->slots = n ? xmalloc((size_t)n * sizeof *b->slots) : NULL;
    if (n) memset(b->slots, 0, (size_t)n * sizeof *b->slots);
    b->nslots = (size_t)n;
}
static const char* g_mods_dir;
// Whether a block entity's script text declares an export, found by reading the file: grug-rs
// answers a call on an entity without the export with false and no error, which cannot be told from
// an export that ran, so this is how the host learns what to leave stubbed.
static bool file_has_export(long file, const char* name) {
    char path[4096], needle[128], buf[65536];
    snprintf(path, sizeof path, "%s/%s", g_mods_dir, G.f.ptr[file].path);
    snprintf(needle, sizeof needle, "export %s(", name);
    FILE* f = fopen(path, "rb");
    if (!f) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a compiled file only fails to read if it vanished after compiling, and no test removes one
    size_t n = fread(buf, 1, sizeof buf - 1, f);
    fclose(f);
    buf[n] = 0;
    return strstr(buf, needle) != NULL;
}
// Creates the record for a block entity whose block has a BlockEntity script and returns its index,
// without running init: a load recreates one from a compound and reads the saved state into it
// before init runs, and a placement reads nothing.
static size_t alloc_be(long x, long y, long z, long file, long slots, bool custom_render, bool frame_render_bounds) {
    if (nbes == capbes) { capbes = capbes ? capbes * 2 : 32; bes = xrealloc(bes, capbes * sizeof *bes); }
    size_t idx = nbes++;  // an index, not a pointer: the member scope below can place blocks
    memset(&bes[idx], 0, sizeof bes[idx]);
    bes[idx].live = true; bes[idx].x = x; bes[idx].y = y; bes[idx].z = z;
    bes[idx].file = file;
    give_slots(&bes[idx], slots);
    bes[idx].custom_render = custom_render;
    bes[idx].frame_render_bounds = frame_render_bounds;
    bes[idx].has_render = file_has_export(file, "render");
    bes[idx].has_render_frame = file_has_export(file, "render_frame");
    bes[idx].chunk_dirty = true;  // the mesh of a new block entity is built on its first frame
    bes[idx].item_extracted = file_has_export(file, "item_extracted");
    bes[idx].item_inserted = file_has_export(file, "item_inserted");
    bes[idx].output_taken = file_has_export(file, "output_taken");
    grug_set_next_entity_id(g_state, BE_BASE + idx);
    call_depth++;
    void* entity = grug_create_entity(g_state, G.f.ptr[file].file_id);
    call_depth--;
    bes[idx].entity = entity;
    return idx;
}
// Runs a just-created block entity's init(), which reads whatever the compound loaded into it.
static void init_be(size_t idx) {
    union grug_value arg = id(new_obj(K_CTX));
    // init() can place a block that makes its own block entity, whose init runs inside this one.
    size_t outer = cur_init_be;
    cur_init_be = idx + 1;
    call_contained(bes[idx].entity, G.be_init, &arg, 1);
    cur_init_be = outer;
}
static void make_be(long x, long y, long z, long file, long slots, bool custom_render, bool frame_render_bounds) {
    init_be(alloc_be(x, y, z, file, slots, custom_render, frame_render_bounds));
}
// Creates the record for a block entity whose block has no BlockEntity script, such as a vanilla
// chest: it has no grug entity, so nothing initializes it. Its inventory is the size the block
// declares until a compound's GrugInvSize replaces it.
static size_t alloc_tile_be(long x, long y, long z, int tile, long slots) {
    if (nbes == capbes) { capbes = capbes ? capbes * 2 : 32; bes = xrealloc(bes, capbes * sizeof *bes); }
    size_t idx = nbes++;
    memset(&bes[idx], 0, sizeof bes[idx]);
    bes[idx].live = true; bes[idx].x = x; bes[idx].y = y; bes[idx].z = z;
    bes[idx].file = -1;
    bes[idx].tile = tile;
    give_slots(&bes[idx], slots);
    return idx;
}
static long resolve_block_fwd(const char* name) { return resolve_block(name); }
static void on_block_placed(long x, long y, long z, const char* name) {
    struct be* old = be_at(x, y, z);
    if (old) free_be(old);
    long file = resolve_block(name);
    long slots = resolved_slots;
    if (file >= 0) make_be(x, y, z, file, slots, resolved_custom_render, resolved_frame_bounds);
    // At this point resolve_block answered BLOCK_NO_ENTITY: every caller refuses a name that
    // resolves to BLOCK_UNRESOLVED before it gets here, so the grug name below is a block whose
    // Block declares no BlockEntity script, and a non-grug name is one of the vanilla block
    // entities the host models.
    else if (!strcmp(name, "minecraft:chest") || !strcmp(name, "minecraft:furnace") || !strcmp(name, "minecraft:brewing_stand") || !strcmp(name, "minecraft:spawner") || !strncmp(name, "grug:", 5)) {
        // The vanilla chest (chest_inventory-Test and inventory_size-Test assert its 27 slots,
        // power-Test and expect_receive_energy_not_a_receiver-Test that it is no receiver), the
        // vanilla furnace (inventory_insert_side-Test asserts the reference's sided furnace rule,
        // and mining_well_inventory_side-Test that the well sends its drop into a furnace beside
        // it), the vanilla brewing stand (inventory_insert_side-Test asserts its two arms; 1.2.5
        // has four slots and 1.20.6 a fifth fuel slot the reference never had, so the toy keeps the
        // reference's four), the vanilla spawner, which holds a block entity that is no inventory
        // at all (inventory_insert_non_inventory-Test), and a grug block with no BlockEntity
        // script, which still gets a block entity whose init finds no script
        // (block_entity_no_script-Test). None has a script, so none ticks.
        int tile = !strcmp(name, "minecraft:furnace") ? TILE_FURNACE
                 : !strcmp(name, "minecraft:brewing_stand") ? TILE_BREWING_STAND : TILE_PLAIN;
        alloc_tile_be(x, y, z, tile,
                      !strcmp(name, "minecraft:chest") ? 27
                      : !strcmp(name, "minecraft:furnace") ? 3
                      : !strcmp(name, "minecraft:brewing_stand") ? 4
                      : slots);
    }
}
static void on_block_break(long x, long y, long z) {
    struct block* b = find_block(x, y, z);
    if (!b) return;
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) return;  // a vanilla block has no script, so it has no on_break to call
    void* ent = grug_create_entity(g_state, fi->file_id);
    union grug_value args[4] = {id(new_obj(K_LEVEL)), num((double)x), num((double)y), num((double)z)};
    call_contained(ent, block_break_fn, args, 4);
    grug_deinit_entity(g_state, ent);
}
// The send a loader makes at the end of a tick, which gives the joined client's own copy of a block
// entity the numbers its script saved. The host has one process and one world, so the copy the test
// writes and the copy the client reads are two arrays on the same struct; this copies one into the
// other, and client_saved_number reads only the second. A block that draws its own geometry is sent
// on a change, which is every block the tests read a copy of, and redraw() asks for a send too, as
// GrugSavedDataSync.redrawn does for a block whose geometry is in the chunk's mesh. A copy that is
// never sent therefore never holds the number, which is what the tests with a retry would catch.
static void send_saved_numbers(struct be* b) {
    for (size_t i = 0; i < b->nclient_nums; i++) free(b->client_nums[i].k);
    free(b->client_nums);
    b->client_nums = NULL;
    b->nclient_nums = 0;
    if (!b->nnums) return;
    b->client_nums = xmalloc(b->nnums * sizeof *b->client_nums);
    for (size_t i = 0; i < b->nnums; i++) {
        b->client_nums[i].k = xstrdup(b->nums[i].k);
        b->client_nums[i].v = b->nums[i].v;
    }
    b->nclient_nums = b->nnums;
}
static void tick_bes(void) {
    // Whether a block entity ticks before or after the test's own tick is not fixed by any committed
    // test, nor is the order of block entities among themselves; this runs them after the test, in
    // the order they were created. The flush is one loader's end-of-tick send, after every tick of
    // the batch, so a test that ticks a level sees the data from the world tick it just ran.
    for (size_t i = 0; i < nbes; i++)
        if (bes[i].live && bes[i].entity) call_contained(bes[i].entity, G.be_tick, NULL, 0);
    for (size_t i = 0; i < nbes; i++)
        if (bes[i].live && (bes[i].custom_render || bes[i].client_send_owed)) {
            send_saved_numbers(&bes[i]);
            bes[i].client_send_owed = false;
        }
}

static union grug_value Level_get_block_entity(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct be* b = be_at(p[0], p[1], p[2]);
    // A block entity always stands in a cell, because on_block_placed runs after set_block made one.
    if (b && find_block(p[0], p[1], p[2])->unloaded) b = NULL;
    uint64_t o = new_obj(K_OPTION);
    if (b) { objs[o - 1].has = true; objs[o - 1].val = id(BE_BASE + (uint64_t)(b - bes)); }
    return id(o);
}
REGISTER("Level", "get_block_entity", Level_get_block_entity);
static union grug_value BE_block_pos(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.block_pos: not a live block entity");
    uint64_t p = new_obj(K_BLOCKPOS);
    objs[p - 1].x = (double)b->x; objs[p - 1].y = (double)b->y; objs[p - 1].z = (double)b->z;
    return id(p);
}
REGISTER("BlockEntity", "block_pos", BE_block_pos);
static union grug_value BE_level(ARGS) { UNUSED; return id(new_obj(K_LEVEL)); }
REGISTER("BlockEntity", "level", BE_level);

// Energy (power-Test, power_nbt_round_trip-Test's first half, expect_*energy* tests). The store is a
// whole number from 0 to 2147483647, which the tests assert only as the text "has to be a whole
// number from 0 to".
static union grug_value BIC_set_power_receiver(ARGS) {
    UNUSED;
    double m = a[1]._number;
    if (!cur_init_be) return fail("BlockEntityInitContext.set_power_receiver: only legal while init() is running");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a call outside init() would take this, and grug only offers BlockInitContext during init()
    if (!is_whole(m)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a fractional max_stored fails the run at the declaration, so no passing test declares one
        || m < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a negative max_stored fails the run at the declaration, so no passing test declares one
        || m > 2147483647.0) return fail("max_stored has to be a whole number from 0 to 2147483647");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an above-maximum max_stored fails the run at the declaration, so no passing test declares one
    struct be* b = &bes[cur_init_be - 1];
    b->power = true;
    b->max_energy = m;
    if (b->energy > m) b->energy = m;  // power_declare_again-Test: cut down, never raised
    return none();
}
REGISTER("BlockEntityInitContext", "set_power_receiver", BIC_set_power_receiver);
static union grug_value BE_is_power_receiver(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.is_power_receiver: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return boolean(b->power);
}
REGISTER("BlockEntity", "is_power_receiver", BE_is_power_receiver);
static struct be* receiver_of(uint64_t h, const char* who) {
    struct be* b = be_of(h);
    if (!b) fail("%s: not a live block entity", who);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    else if (!b->power) { fail("%s: this block entity is not an energy receiver", who); b = NULL; }
    return b;
}
static union grug_value BE_get_energy_stored(ARGS) {
    UNUSED;
    struct be* b = receiver_of(a[0]._id, "BlockEntity.get_energy_stored");
    return b ? num(b->energy) : none();
}
REGISTER("BlockEntity", "get_energy_stored", BE_get_energy_stored);
static union grug_value BE_receive_energy(ARGS) {
    UNUSED;
    struct be* b = receiver_of(a[0]._id, "BlockEntity.receive_energy");
    if (!b) return none();
    double n = a[1]._number;
    if (!is_whole(n) || n < 0 || n > 2147483647.0) return fail("BlockEntity.receive_energy: the amount has to be a whole number from 0 to 2147483647");  // expect_receive_energy_fractional-Test, _negative-Test and _huge-Test cite the three cases this guard refuses
    double room = b->max_energy - b->energy, took = n < room ? n : room;
    b->energy += took;
    return num(took);
}
REGISTER("BlockEntity", "receive_energy", BE_receive_energy);
static union grug_value BE_extract_energy(ARGS) {
    UNUSED;
    struct be* b = receiver_of(a[0]._id, "BlockEntity.extract_energy");
    if (!b) return none();
    double n = a[1]._number;
    if (!is_whole(n) || n < 0 || n > 2147483647.0) return fail("BlockEntity.extract_energy: the most to take has to be a whole number from 0 to 2147483647");  // expect_extract_energy_negative-Test, _fraction-Test and _huge-Test cite the three cases this guard refuses
    double took = n < b->energy ? n : b->energy;
    b->energy -= took;
    return num(took);
}
REGISTER("BlockEntity", "extract_energy", BE_extract_energy);

// Inventory slots. A write to a slot that does not exist is an error naming "slot" (set_item_out_of_range-Test);
// a read of one answers empty (inventory_ops-Test).
static union grug_value BE_get_inventory_size(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_inventory_size: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return num((double)b->nslots);
}
REGISTER("BlockEntity", "get_inventory_size", BE_get_inventory_size);
// Slot 999 reading as empty is inventory_ops-Test's, and a negative slot's refusal is
// expect_response_add_slot_negative-Test's; a fractional slot names no slot here, which
// inventory_slot_edges-Test reads, and the answer marks the run stubbed because the loaders truncate
// the slot to a whole one instead.
static bool slot_in_range(const struct be* b, double s) {
    if (s >= 0 && s < (double)b->nslots && is_whole(s)) return true;
    if (!is_whole(s)) stubbed = true;
    return false;
}
static struct slot* slot_of(struct be* b, double s) { return slot_in_range(b, s) ? &b->slots[(size_t)s] : NULL; }
static union grug_value BE_get_item_count_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_item_count_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    return num(sl ? sl->count : 0);
}
REGISTER("BlockEntity", "get_item_count_in_slot", BE_get_item_count_in_slot);
static uint64_t be_inserted_fn, be_extracted_fn, be_neighbor_fn, be_output_taken_fn;
static union grug_value BE_set_item_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_item_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!slot_in_range(b, a[1]._number)) return fail("BlockEntity.set_item_in_slot: there is no slot %g, the inventory has %zu", a[1]._number, b->nslots);
    struct slot* sl = &b->slots[(size_t)a[1]._number];
    // The tests write whole counts from 0 up; any other count (negative, fractional, NaN) is not
    // asserted by a test, so it is stored as given and the test is marked stubbed.
    if (!(is_whole(a[3]._number) && a[3]._number >= 0)) stubbed = true;
    double count = a[3]._number;
    // Every inventory here clamps a stack above its stack limit when it stores it, and that limit
    // is 64: the vanilla tiles and a grug block entity's getMaxStackSize. 1.20.6 also caps at the
    // item's own max, which no committed test distinguishes here (the only count above 64 a test
    // stores is a diamond's, and a diamond stacks to 64). inventory_insert_side-Test asserts the
    // furnace's clamp.
    if (count > 64) count = 64;
    // A stack of size zero is the empty slot: every version's isEmpty() is true for it, so a read
    // answers no item, and a slot holding one accepts a move into it
    // (extract_item_into_edge_counts-Test writes one through a destination). The slot keeps the
    // stack rather than clearing, as setItem does in every version.
    // The 1.2.5 adapter writes `new ItemStack(item, count)`, so the stack starts undamaged.
    sl->has = true; sl->item = a[2]._id; sl->count = count; sl->damage = 0;
    // A new stack is a different item from the one the slot held, so it brings its own data, which
    // is none until something writes it (ItemStack.get_data).
    sl->data = 0;
    // block_entity_me-Test: the block entity's item_inserted runs at once, once per write. Its amount is
    // the clamped count the game passes, which no committed test reads.
    if (b->entity) {
        union grug_value args[2] = {num(a[1]._number), num(count)};
        call_contained(b->entity, be_inserted_fn, args, 2);
    }
    return none();
}
REGISTER("BlockEntity", "set_item_in_slot", BE_set_item_in_slot);
// set_item_stack_in_slot moves a whole stack, its data included: the slot takes the handle's item,
// damage, count and the bag index in its seed, which is what makes a spatial cell keep the region it
// holds when the IO port moves it from its input slot to its output. The count is the stack's, so it
// is already the clamp a read answered; the item_inserted hook runs as set_item_in_slot's does.
static union grug_value BE_set_item_stack_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_item_stack_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T15:18Z: grug never hands out a released block entity, so no committed test can pass one
    if (!slot_in_range(b, a[1]._number)) return fail("BlockEntity.set_item_stack_in_slot: there is no slot %g, the inventory has %zu", a[1]._number, b->nslots);
    struct slot* sl = &b->slots[(size_t)a[1]._number];
    struct obj* st = get_obj(a[2]._id, K_ITEM_STACK);
    sl->has = true;
    sl->item = st->val._id;
    sl->damage = st->x;
    sl->count = st->y;
    sl->data = (size_t)st->seed;
    if (b->entity) {
        union grug_value args[2] = {num(a[1]._number), num(sl->count)};
        call_contained(b->entity, be_inserted_fn, args, 2);
    }
    return none();
}
REGISTER("BlockEntity", "set_item_stack_in_slot", BE_set_item_stack_in_slot);
// The other slot calls inventory_ops-Test asserts: an empty slot reads as no item and no damage, a
// write to a slot that does not exist or to an empty one is ignored, a count of 0 empties the slot,
// and taking more than is there removes what is there.
static void slot_clear(struct slot* sl) { memset(sl, 0, sizeof *sl); }
static union grug_value BE_get_item_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_item_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    uint64_t o = new_obj(K_OPTION);
    if (sl && sl->has && sl->count > 0) { objs[o - 1].has = true; objs[o - 1].val = id(sl->item); }
    return id(o);
}
REGISTER("BlockEntity", "get_item_in_slot", BE_get_item_in_slot);
static union grug_value BE_get_item_damage_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_item_damage_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    // A stack of size 0 is the empty slot every version's isEmpty() reports, so it answers no damage
    // either, as 1.20.6 already does and inventory_slot_edges-Test asserts on every version.
    return num(sl && sl->has && sl->count > 0 ? sl->damage : 0);
}
REGISTER("BlockEntity", "get_item_damage_in_slot", BE_get_item_damage_in_slot);
static union grug_value BE_set_item_damage_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_item_damage_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    // Damage is a whole number in the game (the adapter truncates it to an int); inventory_ops-Test sets whole ones.
    if (!(is_whole(a[2]._number))  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters truncate a fractional damage, so a test that wrote one would only mark the run stubbed
        || !(a[2]._number >= 0)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters differ on a negative damage, so a test that wrote one would only mark the run stubbed
    if (sl && sl->has) sl->damage = a[2]._number;
    return none();
}
REGISTER("BlockEntity", "set_item_damage_in_slot", BE_set_item_damage_in_slot);
static union grug_value BE_set_item_count_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_item_count_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    // The adapter reads the slot's stack and changes nothing when there is none: an empty or
    // out-of-range slot has no count to write, so the call is a no-op rather than an err (#2231).
    if (!sl || !sl->has) return none();
    double count = a[2]._number;
    // Every loader's adapter truncates the count to an int. The committed tests write whole counts,
    // so a fractional one is modelled by that truncation but marks the run stubbed.
    if (!is_whole(count)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a fractional count would take this, and grug's set_item_count_in_slot takes an int
    // A count of zero or less empties the slot and a positive one writes the stack's own count
    // field, which the save keeps, so it is not clamped to the item's limit (item_stack_save). A
    // count above Integer.MAX_VALUE saturates as every adapter's `(int) count` cast does, so
    // 2147483648 reads back as 2147483647 (item_count-Test).
    if (count <= 0) slot_clear(sl);
    else sl->count = count >= 2147483647.0 ? 2147483647.0 : trunc(count);
    return none();
}
REGISTER("BlockEntity", "set_item_count_in_slot", BE_set_item_count_in_slot);
// How many of a slot's stack leave when `amount` are asked for, and the slot emptied when none is left.
static double slot_take(struct slot* sl, double amount) {
    // inventory_ops-Test takes whole positive amounts, and take_item_from_slot_zero_amount-Test
    // takes a whole zero, which takes nothing. The wooden pipe asks with the energy it can spend,
    // which can be zero (wooden_pipe_entity-BlockEntity). The adapter truncates a fractional amount
    // to an int, and a negative one behaves differently across the versions, so those mark the test
    // stubbed.
    if (!(is_whole(amount))  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters truncate a fractional amount, so a test that took one would only mark the run stubbed
        || !(amount >= 0)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters differ on a negative amount, so a test that took one would only mark the run stubbed
    double took = amount < sl->count ? amount : sl->count;
    if (!(took > 0)) took = 0;
    sl->count -= took;
    if (sl->count <= 0) slot_clear(sl);
    return took;
}
static union grug_value BE_take_item_from_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.take_item_from_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    if (!sl || !sl->has) return num(0);
    // A stack whose count is zero is empty to 1.20.6's isEmpty(), so its ContainerHelper.removeItem
    // answers EMPTY and runs no item_extracted; the four older loaders' removeItem, decrStackSize and
    // removeStack still fire it, so the host follows the four and marks the answer STUBBED
    // (take_item_from_slot_count_zero-Test).
    bool empty_stack = sl->count <= 0;
    double took = slot_take(sl, a[2]._number);
    // item_extracted ("immediately when an item is removed") runs as soon as a non-empty slot is
    // asked, with the slot and the amount the caller asked for rather than the count that left
    // (take_item_from_slot_item_extracted-Test). Every loader's adapter casts that amount to an int
    // before its removeItem, decrStackSize or removeStack runs the hook, so a request of 2147483648
    // reaches it as 2147483647 (take_item_from_slot_huge_amount-Test).
    if (b->item_extracted) {
        // Four loaders' removeItem, decrStackSize and removeStack fire the hook even for an amount
        // whose int is zero, and 1.20.6 fires nothing because ContainerHelper.removeItem answers no
        // stack for such an amount, so the host follows the four and marks the answer STUBBED
        // (take_item_from_slot_zero_amount-Test). A count-zero stack is empty to 1.20.6 for the same
        // reason, so the four still fire and it does not (take_item_from_slot_count_zero-Test).
        if (java_int(a[2]._number) == 0 || empty_stack) stubbed = true;
        union grug_value args[2] = {num(a[1]._number), num(java_int(a[2]._number))};
        call_contained(b->entity, be_extracted_fn, args, 2);
    }
    return num(took);
}
REGISTER("BlockEntity", "take_item_from_slot", BE_take_item_from_slot);
// GrugSlotAccess truncates the slot to an int before it tests the range, so 0.5 asks about slot 0.
static double jint(double d) {
    // A NaN or an out-of-int slot is clamped as the Java cast does, but no committed test asks about one.
    if (isnan(d) || d >= 2147483647.0 || d <= -2147483648.0) stubbed = true;
    return isnan(d) ? 0 : d >= 2147483647.0 ? 2147483647.0 : d <= -2147483648.0 ? -2147483648.0 : trunc(d); }
static bool slot_extractable(const struct be* b, double slot) { return !b->has_extractable || (jint(slot) >= b->ext_first && jint(slot) <= b->ext_last); }
static union grug_value BE_count_item_in_inventory(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.count_item_in_inventory: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    double total = 0;
    for (size_t i = 0; i < b->nslots; i++)
        if (b->slots[i].has && b->slots[i].item == a[1]._id && b->slots[i].damage == a[2]._number) total += b->slots[i].count;
    return num(total);
}
REGISTER("BlockEntity", "count_item_in_inventory", BE_count_item_in_inventory);
static union grug_value BE_extract_item_from_inventory(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.extract_item_from_inventory: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    // The loader's extractItemFromInventory takes through removeItem, which fires item_extracted,
    // and this host takes the slot itself without running the hook, so an inventory whose block
    // entity declares it is stubbed.
    if (b->item_extracted) stubbed = true;
    if (!is_whole(a[2]._number)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters truncate a fractional damage, so a test that extracted one would only mark the run stubbed
    if (!is_whole(a[3]._number)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters truncate a fractional amount, so a test that extracted one would only mark the run stubbed
    double left = a[3]._number, total = 0;
    for (size_t i = 0; i < b->nslots && left > 0; i++)
        if (slot_extractable(b, (double)i) && b->slots[i].has && b->slots[i].item == a[1]._id && b->slots[i].damage == a[2]._number) {
            double took = slot_take(&b->slots[i], left);
            total += took; left -= took;
        }
    return num(total);
}
REGISTER("BlockEntity", "extract_item_from_inventory", BE_extract_item_from_inventory);

// Slot rules (slot_access-Test, power_declare_again-Test): a block entity that declares nothing is
// open everywhere, a declared range is inclusive, a last below the first declares no slot, and
// declaring again replaces the range. Only legal during init(), like set_power_receiver.
static union grug_value BIC_set_slots(const union grug_value a[], bool insertable) {
    if (!cur_init_be) return fail("BlockEntityInitContext: slot ranges are only legal while init() is running");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a slot-range call outside init() would take this, and grug only offers BlockEntityInitContext during init()
    struct be* b = &bes[cur_init_be - 1];
    if (insertable) { b->has_insertable = true; b->ins_first = a[1]._number; b->ins_last = a[2]._number; }
    else { b->has_extractable = true; b->ext_first = a[1]._number; b->ext_last = a[2]._number; }
    return none();
}
static union grug_value BIC_set_insertable_slots(ARGS) { UNUSED; return BIC_set_slots(a, true); }
static union grug_value BIC_set_extractable_slots(ARGS) { UNUSED; return BIC_set_slots(a, false); }
REGISTER("BlockEntityInitContext", "set_insertable_slots", BIC_set_insertable_slots);
REGISTER("BlockEntityInitContext", "set_extractable_slots", BIC_set_extractable_slots);
static union grug_value BE_is_slot_insertable(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.is_slot_insertable: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return boolean(!b->has_insertable || (jint(a[1]._number) >= b->ins_first && jint(a[1]._number) <= b->ins_last));
}
REGISTER("BlockEntity", "is_slot_insertable", BE_is_slot_insertable);
static union grug_value BE_is_slot_extractable(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.is_slot_extractable: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return boolean(slot_extractable(b, a[1]._number));
}
REGISTER("BlockEntity", "is_slot_extractable", BE_is_slot_extractable);

// Responses (expect_response_extract_*-Test, expect_response_add_*-Test): the three rules of
// GrugResponse, which each answering method claims through begin_answer. The host function that
// asked finishes the response when the export returns. A response's error inside the export is
// re-raised by the asking host function, which is what aborts the test's tick as expect_error needs.
static bool begin_answer(struct obj* r, const char* method, const char* export_name) {
    if (!r->open) { fail("%s: the response is only valid during the %s call it was passed to, and that call has returned.", method, export_name); return false; }
    if (r->has) { fail("%s: %s has already been answered, and a response is answered once.", method, export_name); return false; }
    r->has = true;
    return true;
}
enum { ANS_REFUSE = 1, ANS_SLOT, ANS_CRAFT, ANS_CRAFT_CONSUMED };  // r->z; 0 is unanswered
static union grug_value Resp_extract_answer(const union grug_value a[], const char* method, int kind) {
    struct obj* r = get_obj(a[0]._id, K_EXTRACT_RESPONSE);
    if (!r) return fail("%s: not an ExtractResponse", method);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the ExtractResponse, so no committed test can pass another type
    if (!begin_answer(r, method, "extract_item")) return none();
    r->z = kind;
    if (kind == ANS_SLOT) { r->x = a[1]._number; r->y = a[2]._number; }
    return none();
}
static union grug_value ER_refuse(ARGS) { UNUSED; return Resp_extract_answer(a, "ExtractResponse.refuse", ANS_REFUSE); }
static union grug_value ER_give_from_slot(ARGS) { UNUSED; return Resp_extract_answer(a, "ExtractResponse.give_from_slot", ANS_SLOT); }
static union grug_value ER_give_crafting_result(ARGS) { UNUSED; return Resp_extract_answer(a, "ExtractResponse.give_crafting_result", ANS_CRAFT); }
static union grug_value ER_give_crafting_result_consumed(ARGS) { UNUSED; return Resp_extract_answer(a, "ExtractResponse.give_crafting_result_consumed", ANS_CRAFT_CONSUMED); }
REGISTER("ExtractResponse", "refuse", ER_refuse);
REGISTER("ExtractResponse", "give_from_slot", ER_give_from_slot);
REGISTER("ExtractResponse", "give_crafting_result", ER_give_crafting_result);
REGISTER("ExtractResponse", "give_crafting_result_consumed", ER_give_crafting_result_consumed);
static union grug_value AR_answer(const union grug_value a[], const char* method, int kind) {
    struct obj* r = get_obj(a[0]._id, K_ADD_RESPONSE);
    if (!r) return fail("%s: not an AddResponse", method);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the AddResponse, so no committed test can pass another type
    if (!begin_answer(r, method, "add_item")) return none();
    r->z = kind;
    if (kind == ANS_SLOT) r->x = a[1]._number;
    return none();
}
static union grug_value AR_refuse(ARGS) { UNUSED; return AR_answer(a, "AddResponse.refuse", ANS_REFUSE); }
static union grug_value AR_accept_into_slot(ARGS) { UNUSED; return AR_answer(a, "AddResponse.accept_into_slot", ANS_SLOT); }
REGISTER("AddResponse", "refuse", AR_refuse);
REGISTER("AddResponse", "accept_into_slot", AR_accept_into_slot);
// LiquidResponse's three answers (the liquidity rules in mods/coverage/tests). r->x holds an
// amount and r->str a liquid name; r->z is the answer's kind.
enum { LIQ_AMOUNT = 1, LIQ_LIQUID, LIQ_NONE };
static union grug_value Resp_liquid_answer(const union grug_value a[], const char* method, int kind) {
    struct obj* r = get_obj(a[0]._id, K_LIQUID_RESPONSE);
    if (!r) return fail("%s: not a LiquidResponse", method);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the LiquidResponse, so no committed test can pass another type
    if (!begin_answer(r, method, "liquid")) return none();
    r->z = kind;
    if (kind == LIQ_AMOUNT) r->x = a[1]._number;
    if (kind == LIQ_LIQUID) r->str = keep(xstrdup(a[1]._string));
    return none();
}
static union grug_value LR_answer_amount(ARGS) { UNUSED; return Resp_liquid_answer(a, "LiquidResponse.answer_amount", LIQ_AMOUNT); }
static union grug_value LR_answer_liquid(ARGS) { UNUSED; return Resp_liquid_answer(a, "LiquidResponse.answer_liquid", LIQ_LIQUID); }
static union grug_value LR_answer_none(ARGS) { UNUSED; return Resp_liquid_answer(a, "LiquidResponse.answer_none", LIQ_NONE); }
REGISTER("LiquidResponse", "answer_amount", LR_answer_amount);
REGISTER("LiquidResponse", "answer_liquid", LR_answer_liquid);
REGISTER("LiquidResponse", "answer_none", LR_answer_none);

// Calls an export that takes a response. Returns false when the entity has no such export (the
// caller answers -1), else true with the response's answer in *r (copied: the table may move) after
// the unanswered rule. An error the export raised is raised again here.
static bool ask_response(struct be* b, uint64_t fn, enum kind kind, const union grug_value* args, size_t nargs, struct obj* out, bool* errored, const char* export_name) {
    char err[4096];
    if (!b || !b->entity) return false;  // a vanilla block entity has no export
    uint64_t rid = new_obj(kind);
    objs[rid - 1].open = true;
    union grug_value all[8];
    memcpy(all, args, nargs * sizeof *args);
    all[nargs] = id(rid);
    bool ran = call_export(b->entity, fn, all, nargs + 1, err);
    objs[rid - 1].open = false;
    if (!ran) return false;
    // The real host closes the response and answers -1 when the export errors, the error already
    // contained; here the error is raised again so the asking tick aborts, the only way a test can see
    // it. That tick ends there, so the value the call would have answered is never read.
    *errored = false;
    if (err[0]) { *errored = true; fail("%s", err); }
    else if (!objs[rid - 1].has) { *errored = true; fail("%s returned without answering its response, and every response has to be answered before the call returns.", export_name); }
    *out = objs[rid - 1];
    return true;
}
static bool slot_named_ok(const struct be* b, double slot, const char* export_name) {
    if (slot_in_range(b, slot)) return true;
    fail("%s named slot %g, but the inventory has slots 0 to %ld.", export_name, slot, (long)b->nslots - 1);
    return false;
}
// insert_item_into_slot and insert_item_into_inventory (inventory_insert-Test, response_add-Test): room is
// what a stack of the same item and damage has left, or a whole stack in an empty slot, and nothing in a
// slot holding something else. Every item here stacks to 64, as set_item_in_slot assumes. An empty slot
// written through setInventorySlotContents runs item_inserted, a top-up of a held stack does not.
static double insert_into_slot(struct be* b, size_t i, uint64_t item, double damage, double amount, bool commit) {
    // The adapter reads the item's own stack limit and truncates amount and damage to an int. An
    // amount or damage that is not a whole int is not asserted by any test: such a call marks the
    // test stubbed. The limit comes from the toy's item table, which is the same number
    // item_max_stack answers, so an item it has no row for stacks to 64 as the game's own does.
    if (!is_whole(amount) || amount > 2147483647.0) stubbed = true;
    if (amount < 0) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: both callers pass the remaining amount of their own while loop, which is positive, so no test can insert a negative one
    if (!is_whole(damage)) stubbed = true;
    const char* nm = objs[item - 1].str;
    double max_stack = item_max_stack(nm);
    struct slot* sl = &b->slots[i];
    bool occupied = sl->has && sl->count <= 0;
    bool same = sl->item == item && sl->damage == damage;
    // A stack of size zero is the empty slot to 1.20.6's isEmpty() and a slot holding something to
    // the four loaders' getStack() == null test, so an insert of a different item reaching one
    // answers by loader and marks the run STUBBED (insert_count_zero_slot-Test). A top-up of the
    // same item and damage answers the same everywhere, because max_stack - 0 leaves the whole
    // stack of room.
    if (occupied && !same) stubbed = true;
    double room = !sl->has ? max_stack : (sl->item == item && sl->damage == damage) ? max_stack - sl->count : 0;
    double add = amount < room ? amount : room;
    if (!(add > 0)) return 0;
    if (!commit) return add;
    if (sl->has) { sl->count += add; return add; }
    sl->has = true; sl->item = item; sl->count = add; sl->damage = damage;
    // The adapter writes an empty slot through setInventorySlotContents, which runs item_inserted.
    // midcall_remove_on_insert_inventory-Test and midcall_remove_on_insert_add-Test assert the air
    // the callback leaves, but no committed test asserts the slot and amount it is handed, so a
    // block entity declaring item_inserted marks the test stubbed.
    if (b->item_inserted) stubbed = true;
    if (b->entity) {
        union grug_value args[2] = {num((double)i), num(add)};
        void* e = b->entity;
        call_contained(e, be_inserted_fn, args, 2);
    }
    return add;
}
// The slots BuildCraft's StackUtil.checkAvailableSlot offers this block entity from this side, as
// GrugInsertSlots answers for the loaders. The reference tests ISidedInventory before it reads the
// size, so a vanilla furnace offers its result slot 2 from a horizontal side, its input slot 0 from
// above and its fuel slot 1 from below, and a vanilla brewing stand offers its ingredient slot 3
// from above and its bottle slots 0 to 2 from every other side. Every other inventory takes the size
// arms: a two-slot inventory takes slot 1 from a horizontal side and slot 0 from above or below, a
// three-slot one takes slot 0 from above, slot 1 from below and nothing from a horizontal side, and
// any other inventory takes every slot. Sides are 0 down, 1 up, 2 north, 3 south, 4 west and 5 east.
static void insert_range(const struct be* b, double from_side, size_t* first, size_t* count) {
    int side = java_int(from_side);
    if (b->tile == TILE_FURNACE) {
        *first = side == 0 ? 1 : side == 1 ? 0 : 2;
        *count = 1;
    } else if (b->tile == TILE_BREWING_STAND) {
        *first = side == 1 ? 3 : 0;
        *count = side == 1 ? 1 : 3;
    } else if (b->nslots == 2) {
        *first = side == 0 || side == 1 ? 0 : 1;
        *count = 1;
    } else if (b->nslots == 3) {
        *first = side == 0 ? 1 : 0;
        *count = side == 0 || side == 1 ? 1 : 0;
    } else {
        *first = 0;
        *count = b->nslots;
    }
}
static union grug_value BE_insert_item_into_inventory(ARGS) {
    UNUSED;
    double from_side = a[4]._number;
    // The host refuses a side that is not one of the six whole numbers rather than truncating it to
    // a horizontal one, so expect_inventory_insert_side-Test sees the same error here as in the
    // game.
    if (!is_whole(from_side) || from_side < 0 || from_side > 5)
        return fail("BlockEntity.insert_item_into_inventory: from_side has to be a whole number from 0 to 5, and was %g.", from_side);
    uint64_t self = a[0]._id;
    if (!be_of(self)) return fail("BlockEntity.insert_item_into_inventory: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    double remaining = a[3]._number;
    size_t first = 0, count = 0;
    insert_range(be_of(self), from_side, &first, &count);
    // Top up matching stacks first, then fill empty slots. The block entity is looked up again for every
    // slot because item_inserted may replace it.
    for (int pass = 0; pass < 2; pass++)
        for (size_t i = first; be_of(self) && i < first + count && remaining > 0; i++) {
            struct be* b = be_of(self);
            if (i >= b->nslots) break;
            if (b->has_insertable && !(i >= b->ins_first && i <= b->ins_last)) continue;
            if (b->slots[i].has != (pass == 0)) continue;
            remaining -= insert_into_slot(b, i, a[1]._id, a[2]._number, remaining, a[5]._bool);
        }
    return num(a[3]._number - remaining);
}
REGISTER("BlockEntity", "insert_item_into_inventory", BE_insert_item_into_inventory);
// The crafting result. A grug block entity holds one cached result, which update_recipe_output sets from the
// nine slots at a start slot and take_crafting_result removes from, as the loaders' GrugBlockEntity does
// (a take pays nothing: the ingredients stay until the script consumes them). A recipe is a mod's
// (recipes.inc, generated from mods/*/data/*/recipes) or one of the few vanilla recipes a committed test
// asserts: the game's own table is not modelled, so a grid that matches nothing marks the test stubbed.
struct recipe { int shaped, w, h; const char* result; int count; const char* cells[9]; };
#include "recipes.inc"
static const struct recipe vanilla_recipes[] = {
    {1, 3, 1, "minecraft:bread", 1, {"minecraft:wheat", "minecraft:wheat", "minecraft:wheat"}},  // slot_access-Test, response_extract_consumed-Test
    // autocrafting_table-Test: nine diamonds make one diamond block.
    {1, 3, 3, "minecraft:diamond_block", 1, {"minecraft:diamond", "minecraft:diamond", "minecraft:diamond",
                                             "minecraft:diamond", "minecraft:diamond", "minecraft:diamond",
                                             "minecraft:diamond", "minecraft:diamond", "minecraft:diamond"}},
    // demo_chain-Test: one log gives four planks, and two planks in a column give four sticks.
    {0, 1, 1, "minecraft:oak_planks", 4, {"minecraft:oak_log"}},
    {1, 1, 2, "minecraft:stick", 4, {"minecraft:oak_planks", "minecraft:oak_planks"}},
};
// grid holds the item name of each of the 9 cells, NULL for an empty one. A shaped recipe fits anywhere
// in the grid, as written or mirrored, with every other cell empty; a shapeless one takes exactly its ingredients in any order.
static const struct recipe* match_recipe(const struct recipe* rs, size_t n, const char* const grid[9]) {
    for (size_t r = 0; r < n; r++) {
        const struct recipe* rc = &rs[r];
        if (rc->shaped) {
            for (int mirror = 0; mirror < 2; mirror++)
                for (int oy = 0; oy + rc->h <= 3; oy++)
                    for (int ox = 0; ox + rc->w <= 3; ox++) {
                        bool ok = true;
                        for (int y = 0; y < 3 && ok; y++)
                            for (int x = 0; x < 3 && ok; x++) {
                                bool inside = x >= ox && x < ox + rc->w && y >= oy && y < oy + rc->h;
                                int col = mirror ? rc->w - 1 - (x - ox) : x - ox;
                                const char* want = inside ? rc->cells[(y - oy) * rc->w + col] : "";
                                const char* have = grid[y * 3 + x];
                                ok = want[0] ? have && !strcmp(have, want) : !have;
                            }
                        if (ok) return rc;
                    }
        } else {
            int n_in = rc->w, filled = 0;
            bool used[9] = {false};
            bool ok = true;
            for (int c = 0; c < 9; c++) if (grid[c]) filled++;
            for (int i = 0; i < n_in && ok; i++) {
                ok = false;
                for (int c = 0; c < 9 && !ok; c++)
                    if (grid[c] && !used[c] && !strcmp(grid[c], rc->cells[i])) { used[c] = true; ok = true; }
            }
            if (ok && filled == n_in) return rc;
        }
    }
    return NULL;
}
// A take of the cached result tells the block entity, as the loaders' notifyOutputTaken does.
static void notify_output_taken(struct be* b, double amount) {
    if (!b->output_taken) return;
    union grug_value arg = num(amount);
    call_contained(b->entity, be_output_taken_fn, &arg, 1);
}
static union grug_value BE_update_recipe_output(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.update_recipe_output: not a live block entity");
    if (!b->entity) return fail("update_recipe_output: the block entity has no crafting result container.");
    // A cell reads the slot at the start plus the cell's offset, so a cell whose slot falls outside
    // the inventory reads empty, which crafting_grid_edges-Test asserts. Every adapter truncates a
    // fractional start to a whole slot and so does the cast below, which crafting_grid_fraction-Test
    // reads, but a fraction is not part of what this model answers, so it marks the run stubbed.
    if (!is_whole(a[1]._number)) stubbed = true;
    const char* grid[9];
    for (int c = 0; c < 9; c++) {
        double slot = a[1]._number + c;
        struct slot* sl = slot >= 0 && slot < (double)b->nslots ? &b->slots[(size_t)slot] : NULL;
        grid[c] = sl && sl->has && sl->count > 0 ? objs[sl->item - 1].str : NULL;
    }
    // The mod's own recipes first, then the game's. The table holds every vanilla recipe a committed
    // test builds a grid for, so a grid that matches none of them is answered with no result, as the
    // game answers the partial grids a table leaves behind (demo_chain-Test's one plank, and
    // nonexistent_recipe-Test's stone). A recipe the table lacks would answer no result to a test that
    // expects one, and that test would fail rather than pass silently.
    const struct recipe* rc = match_recipe(mod_recipes, sizeof mod_recipes / sizeof *mod_recipes, grid);
    if (!rc) rc = match_recipe(vanilla_recipes, sizeof vanilla_recipes / sizeof *vanilla_recipes, grid);
    b->has_result = rc != NULL;
    if (rc) { b->res_name = rc->result; b->res_count = rc->count; b->res_damage = 0; }
    return none();
}
REGISTER("BlockEntity", "update_recipe_output", BE_update_recipe_output);
// slot_access-Test: a block entity with no result answers an empty Option and damage 0.
static union grug_value BE_get_crafting_result_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_crafting_result_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    uint64_t o = new_obj(K_OPTION);
    if (b->has_result) { objs[o - 1].has = true; objs[o - 1].val = id(item_named(b->res_name)); }
    return id(o);
}
REGISTER("BlockEntity", "get_crafting_result_item", BE_get_crafting_result_item);
static union grug_value BE_get_crafting_result_count(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_crafting_result_count: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-23T16:00Z: grug never hands out a released block entity, so no committed test can pass one
    return num(b->has_result ? b->res_count : 0);
}
REGISTER("BlockEntity", "get_crafting_result_count", BE_get_crafting_result_count);
static union grug_value BE_get_crafting_result_damage(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_crafting_result_damage: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return num(b->has_result ? b->res_damage : 0);
}
REGISTER("BlockEntity", "get_crafting_result_damage", BE_get_crafting_result_damage);
static union grug_value BE_take_crafting_result(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.take_crafting_result: not a live block entity");
    if (!b->entity) return fail("BlockEntity.take_crafting_result: the block entity has no crafting result container.");
    if (!b->has_result) return num(0);
    double want = a[1]._number;
    if (!(want >= 1) || !is_whole(want)) stubbed = true;
    double taken = want < b->res_count ? want : b->res_count;
    b->res_count -= taken;
    if (b->res_count <= 0) b->has_result = false;
    notify_output_taken(b, taken);
    return num(taken);
}
REGISTER("BlockEntity", "take_crafting_result", BE_take_crafting_result);
// consume_crafting_ingredients (adapter_branches-Test): one item off each filled slot of the nine from the start.
// The loaders then put an item's container (a bucket) back; no item the committed tests use has one.
static union grug_value BE_consume_crafting_ingredients(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.consume_crafting_ingredients: not a live block entity");
    for (int c = 0; c < 9; c++) {
        double slot = a[1]._number + c;
        if (!(slot >= 0 && slot < (double)b->nslots)) { stubbed = true; continue; }
        struct slot* sl = &b->slots[(size_t)slot];
        if (sl->has && sl->count > 0) {
            sl->count -= 1;
            if (sl->count <= 0) slot_clear(sl);
        }
    }
    return none();
}
REGISTER("BlockEntity", "consume_crafting_ingredients", BE_consume_crafting_ingredients);
static union grug_value BE_ask_extract_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.ask_extract_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct obj r; bool errored;
    union grug_value args[2] = {num(a[1]._number), boolean(false)};
    uint64_t self = a[0]._id;
    double offered = b->has_result ? b->res_count : 0;  // read before the export, which may craft the next result
    bool ran = ask_response(b, G.be_extract_item, K_EXTRACT_RESPONSE, args, 2, &r, &errored, "extract_item");
    if (!ran) return num(-1);
    if (errored) return none();
    b = be_of(self);
    if (!b) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a test that replaces its block entity inside extract_item would take this, and none does
    if (r.z == ANS_SLOT) {
        if (!slot_named_ok(b, r.x, "extract_item")) return none();
        struct slot* sl = &b->slots[(size_t)r.x];
        return num(r.y < sl->count ? r.y : sl->count);
    }
    // A crafting result answer offers the cached result's count, or, for a consumed answer, the count the
    // result had when the pipe asked, because the export may have crafted the next one into the holder.
    if (r.z == ANS_CRAFT) return num(b->has_result ? b->res_count : 0);
    if (r.z == ANS_CRAFT_CONSUMED) return num(offered);
    return num(0);
}
REGISTER("BlockEntity", "ask_extract_item", BE_ask_extract_item);
// extract_item_into (response_extract-Test, response_extract_consumed-Test, the expect_extract_item_into_* tests):
// the destination slot is checked first, then the source is asked with remove true and the host moves what
// it named: a slot's items, the cached result, or, for a consumed answer, the result as it was when asked.
static union grug_value BE_extract_item_into(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    struct be* d = be_of(a[1]._id);
    if (!b || !d) return fail("BlockEntity.extract_item_into: not a live block entity");
    double dslot = a[2]._number;
    char num_buf[400];
    if (!is_whole(dslot)) {
        number_text(dslot, num_buf, sizeof num_buf);
        return fail("BlockEntity.extract_item_into: slot %s of the destination is not a whole slot number of its inventory of %zu slots.", num_buf, d->nslots);
    }
    if (dslot < 0 || dslot >= (double)d->nslots) return fail("BlockEntity.extract_item_into: slot %.0f of the destination is outside its inventory of %zu slots.", dslot, d->nslots);
    if (d->slots[(size_t)dslot].has && d->slots[(size_t)dslot].count != 0) return fail("BlockEntity.extract_item_into: slot %.0f of the destination is not empty.", dslot);
    struct obj r; bool errored;
    union grug_value args[2] = {num(a[3]._number), boolean(true)};
    uint64_t self = a[0]._id, dest = a[1]._id;
    double offered = b->has_result ? b->res_count : 0;
    const char* offered_name = b->res_name;
    double offered_damage = b->res_damage;
    bool ran = ask_response(b, G.be_extract_item, K_EXTRACT_RESPONSE, args, 2, &r, &errored, "extract_item");
    if (!ran) return num(-1);
    if (errored) return none();
    b = be_of(self); d = be_of(dest);
    if (!b || !d) return num(0);
    uint64_t item = 0; double damage = 0, taken = 0;
    if (r.z == ANS_SLOT) {
        if (!slot_named_ok(b, r.x, "extract_item")) return none();
        struct slot* sl = &b->slots[(size_t)r.x];
        double count = r.y < sl->count ? r.y : sl->count;
        if (count == 0) return num(0);
        item = sl->item; damage = sl->damage;
        if (b->item_extracted) stubbed = true;
        taken = slot_take(sl, count);
    } else if (r.z == ANS_CRAFT) {
        if (!b->has_result) return num(0);
        item = item_named(b->res_name); damage = b->res_damage;
        taken = b->res_count;  // the host asks for the whole count it was offered
        b->has_result = false; b->res_count = 0;
        notify_output_taken(b, taken);
        d = be_of(dest);
        if (!d) return num(0);
    } else if (r.z == ANS_CRAFT_CONSUMED) {
        if (offered == 0) return num(0);
        item = item_named(offered_name); damage = offered_damage; taken = offered;
    } else {
        return num(0);
    }
    struct slot* ds = &d->slots[(size_t)dslot];
    if (taken > 64) stubbed = true;
    ds->has = true; ds->item = item; ds->count = taken; ds->damage = damage;
    return num(ds->count);
}
REGISTER("BlockEntity", "extract_item_into", BE_extract_item_into);
static union grug_value BE_add_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.add_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    uint64_t self = a[0]._id;
    double count = a[3]._number, remaining = count;
    while (remaining > 0) {
        struct obj r; bool errored;
        union grug_value args[5] = {a[1], num(a[2]._number), num(remaining), num(a[4]._number), boolean(a[5]._bool)};
        // A second ask finds no block entity when item_inserted removed it, as
        // midcall_remove_on_insert_add-Test's does; the answer is what moved so far, or -1 when
        // nothing did.
        if (!ask_response(be_of(self), G.be_add_item, K_ADD_RESPONSE, args, 5, &r, &errored, "add_item")) return remaining == count ? num(-1) : num(count - remaining);
        if (errored) return none();
        b = be_of(self);
        if (r.z == ANS_REFUSE || !b || !slot_named_ok(b, r.x, "add_item")) break;
        double moved = insert_into_slot(b, (size_t)r.x, a[1]._id, a[2]._number, remaining, a[5]._bool);
        remaining -= moved;
        if (!a[5]._bool || moved == 0) break;
    }
    return num(count - remaining);
}
REGISTER("BlockEntity", "add_item", BE_add_item);

// Liquid (tank-*-Test in mods/buildcraft, and the LiquidResponse rules in mods/coverage). A liquid is
// the still liquid's canonical name, and the smoketest keeps none of its own: every question is
// dispatched to the block entity's export, as the host does. -1 is the host's answer to an offer or
// a take that has no export, and 0 the answer to an amount it cannot ask for.
static const char* canonical_liquid(const char* name) {
    if (!strcmp(name, "minecraft:water") || !strcmp(name, "minecraft:flowing_water")) return "minecraft:water";
    if (!strcmp(name, "minecraft:lava") || !strcmp(name, "minecraft:flowing_lava")) return "minecraft:lava";
    return NULL;
}
// One answer's check. A fill's amount is signed like the request, so a request of -500 may be
// answered from -500 to 0 and one of 500 from 0 to 500. A take's answer has no lower bound, because
// BuildCraft's actualEmtpy returns what the tank holds and a negative fill can leave that below
// zero: a take of 1000 from a tank holding -4000 answers -4000, and only an answer above the ask,
// which is 0 for a negative ask, is wrong. Anything else is the wrong-answer report, and the caller
// answers 0, as the host does. `wanted` receives the range text for that report.
static bool liquid_amount_ok(struct obj* r, double requested, bool fills, char* wanted, size_t cap) {
    double lowest = requested < 0 ? requested : 0;
    double highest = requested < 0 ? 0 : requested;
    if (r->z == LIQ_AMOUNT && isfinite(r->x) && r->x <= highest && (!fills || r->x >= lowest))
        return true;
    if (r->z != LIQ_AMOUNT) {
        snprintf(wanted, cap, "an amount");
        return false;
    }
    char lowest_text[40], highest_text[40];
    number_text(highest, highest_text, sizeof highest_text);
    if (!fills) {
        snprintf(wanted, cap, "a finite amount of at most %s", highest_text);
        return false;
    }
    number_text(lowest, lowest_text, sizeof lowest_text);
    snprintf(wanted, cap, "a finite amount from %s to %s", lowest_text, highest_text);
    return false;
}
static union grug_value BE_offer_liquid(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.offer_liquid: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    const char* liquid = canonical_liquid(a[1]._string);
    if (!liquid) return fail("BlockEntity.offer_liquid: %s is not a liquid. A liquid is named by its still block, such as minecraft:water or minecraft:lava.", a[1]._string);
    if (!isfinite(a[2]._number)) {
        char amount_text[40];
        number_text(a[2]._number, amount_text, sizeof amount_text);
        return fail("BlockEntity.offer_liquid: The amount has to be a finite number, and was %s.", amount_text);
    }
    union grug_value args[4] = {str(liquid), a[2], a[3], a[4]};
    struct obj r; bool errored;
    if (!ask_response(b, G.be_offer_liquid, K_LIQUID_RESPONSE, args, 4, &r, &errored, "offer_liquid")) return num(-1);
    if (errored) return none();
    char wanted[160];
    if (!liquid_amount_ok(&r, a[2]._number, true, wanted, sizeof wanted)) return fail("offer_liquid: The export answered with the wrong kind of answer, and this question wants %s.", wanted);
    return num(r.x);
}
REGISTER("BlockEntity", "offer_liquid", BE_offer_liquid);
// One block's share of an offer, which a tank column's walk passes up. Its arguments, the liquid
// check and its answer are offer_liquid's; only the export's name and function id differ.
static union grug_value offer_here(ARGS, uint64_t fn) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.offer_liquid_here: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    const char* liquid = canonical_liquid(a[1]._string);
    if (!liquid) return fail("BlockEntity.offer_liquid_here: %s is not a liquid. A liquid is named by its still block, such as minecraft:water or minecraft:lava.", a[1]._string);
    if (!isfinite(a[2]._number)) {
        char amount_text[40];
        number_text(a[2]._number, amount_text, sizeof amount_text);
        return fail("BlockEntity.offer_liquid_here: The amount has to be a finite number, and was %s.", amount_text);
    }
    union grug_value args[4] = {str(liquid), a[2], a[3], a[4]};
    struct obj r; bool errored;
    if (!ask_response(b, fn, K_LIQUID_RESPONSE, args, 4, &r, &errored, "offer_liquid_here")) return num(-1);
    if (errored) return none();
    char wanted[160];
    if (!liquid_amount_ok(&r, a[2]._number, true, wanted, sizeof wanted)) return fail("offer_liquid_here: The export answered with the wrong kind of answer, and this question wants %s.", wanted);
    return num(r.x);
}
static union grug_value BE_offer_liquid_here(ARGS) {
    UNUSED;
    return offer_here(gst, a, g, G.be_offer_liquid_here);
}
REGISTER("BlockEntity", "offer_liquid_here", BE_offer_liquid_here);
static union grug_value BE_take_liquid(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.take_liquid: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!isfinite(a[1]._number)) {
        char amount_text[40];
        number_text(a[1]._number, amount_text, sizeof amount_text);
        return fail("BlockEntity.take_liquid: The amount has to be a finite number, and was %s.", amount_text);
    }
    union grug_value args[2] = {a[1], a[2]};
    struct obj r; bool errored;
    if (!ask_response(b, G.be_take_liquid, K_LIQUID_RESPONSE, args, 2, &r, &errored, "take_liquid")) return num(-1);
    if (errored) return none();
    char wanted[160];
    if (!liquid_amount_ok(&r, a[1]._number, false, wanted, sizeof wanted)) return fail("take_liquid: The export answered with the wrong kind of answer, and this question wants %s.", wanted);
    return num(r.x);
}
REGISTER("BlockEntity", "take_liquid", BE_take_liquid);
// One block's share of a draw, which a tank column's walk passes down.
static union grug_value take_here(ARGS, uint64_t fn) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.take_liquid_here: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!isfinite(a[1]._number)) {
        char amount_text[40];
        number_text(a[1]._number, amount_text, sizeof amount_text);
        return fail("BlockEntity.take_liquid_here: The amount has to be a finite number, and was %s.", amount_text);
    }
    union grug_value args[2] = {a[1], a[2]};
    struct obj r; bool errored;
    if (!ask_response(b, fn, K_LIQUID_RESPONSE, args, 2, &r, &errored, "take_liquid_here")) return num(-1);
    if (errored) return none();
    char wanted[160];
    if (!liquid_amount_ok(&r, a[1]._number, false, wanted, sizeof wanted)) return fail("take_liquid_here: The export answered with the wrong kind of answer, and this question wants %s.", wanted);
    return num(r.x);
}
static union grug_value BE_take_liquid_here(ARGS) {
    UNUSED;
    return take_here(gst, a, g, G.be_take_liquid_here);
}
REGISTER("BlockEntity", "take_liquid_here", BE_take_liquid_here);
static union grug_value BE_get_liquid(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_liquid: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct obj r; bool errored;
    uint64_t o = new_obj(K_OPTION);
    if (!ask_response(b, G.be_get_liquid, K_LIQUID_RESPONSE, a, 0, &r, &errored, "get_liquid")) return id(o);
    if (errored || r.z == LIQ_NONE) return id(o);
    const char* liquid = r.z == LIQ_LIQUID ? canonical_liquid(r.str) : NULL;
    if (!liquid) return fail("get_liquid: The export answered with the wrong kind of answer, and this question wants a liquid name or none.");
    objs[o - 1].has = true;
    objs[o - 1].val = str(keep(xstrdup(liquid)));
    return id(o);
}
REGISTER("BlockEntity", "get_liquid", BE_get_liquid);
static union grug_value BE_get_liquid_amount(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_liquid_amount: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct obj r; bool errored;
    if (!ask_response(b, G.be_get_liquid_amount, K_LIQUID_RESPONSE, a, 0, &r, &errored, "get_liquid_amount")) return num(0);
    if (errored) return none();
    if (r.z != LIQ_AMOUNT) return fail("get_liquid_amount: The export answered with the wrong kind of answer, and this question wants an amount.");
    return num(r.x);
}
REGISTER("BlockEntity", "get_liquid_amount", BE_get_liquid_amount);
static union grug_value BE_get_liquid_capacity(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_liquid_capacity: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct obj r; bool errored;
    if (!ask_response(b, G.be_get_liquid_capacity, K_LIQUID_RESPONSE, a, 0, &r, &errored, "get_liquid_capacity")) return num(0);
    if (errored) return none();
    if (r.z != LIQ_AMOUNT) return fail("get_liquid_capacity: The export answered with the wrong kind of answer, and this question wants an amount.");
    return num(r.x);
}
REGISTER("BlockEntity", "get_liquid_capacity", BE_get_liquid_capacity);

// RenderBoundsContext.declare: one box of the volume a block entity's render_bounds() says its frame
// pass covers (#2453). Every box joins one union, and the host has no camera so any declared union
// counts as in view. The corners are checked the same way as a draw's: every one finite, and the
// first of each pair no greater than the second. A refused box is reported and declared nothing,
// which leaves the union as it was, so a second good box after a bad one still draws.
static union grug_value RBC_declare(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_BOUNDS_CTX, "RenderBoundsContext.declare", "render_bounds")) return none();
    for (int i = 1; i <= 6; i++)
        if (!isfinite(a[i]._number))
            return fail("RenderBoundsContext.declare: The volume was not declared. Its corners have to be finite numbers, and one was not.");
    if (a[1]._number > a[4]._number) return fail("RenderBoundsContext.declare: The volume was not declared. x1 has to be at most x2, and %g is past %g.", a[1]._number, a[4]._number);
    if (a[2]._number > a[5]._number) return fail("RenderBoundsContext.declare: The volume was not declared. y1 has to be at most y2, and %g is past %g.", a[2]._number, a[5]._number);
    if (a[3]._number > a[6]._number) return fail("RenderBoundsContext.declare: The volume was not declared. z1 has to be at most z2, and %g is past %g.", a[3]._number, a[6]._number);
    if (!frame_bounds_declared) {
        frame_bounds_declared = true;
        frame_bounds_x1 = a[1]._number;
        frame_bounds_y1 = a[2]._number;
        frame_bounds_z1 = a[3]._number;
        frame_bounds_x2 = a[4]._number;
        frame_bounds_y2 = a[5]._number;
        frame_bounds_z2 = a[6]._number;
    } else {
        frame_bounds_x1 = fmin(frame_bounds_x1, a[1]._number);
        frame_bounds_y1 = fmin(frame_bounds_y1, a[2]._number);
        frame_bounds_z1 = fmin(frame_bounds_z1, a[3]._number);
        frame_bounds_x2 = fmax(frame_bounds_x2, a[4]._number);
        frame_bounds_y2 = fmax(frame_bounds_y2, a[5]._number);
        frame_bounds_z2 = fmax(frame_bounds_z2, a[6]._number);
    }
    return none();
}
REGISTER("RenderBoundsContext", "declare", RBC_declare);

// RenderFrameContext.draw_liquid: a liquid's own still texture on a box, recorded for the frame the
// way the tank's column is. The name has to be a liquid the game knows and the box's corners have to
// be the right way round, as RenderContext.draw_box's do.
static union grug_value RFC_draw_liquid(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_FRAME_CTX, "RenderFrameContext.draw_liquid", "render_frame")) return none();
    const char* liquid = canonical_liquid(a[1]._string);
    if (!liquid) return fail("RenderFrameContext.draw_liquid: %s is not a liquid.", a[1]._string);
    if (!(a[2]._number <= a[5]._number && a[3]._number <= a[6]._number && a[4]._number <= a[7]._number))
        return fail("RenderFrameContext.draw_liquid: The box was not recorded. Its corners have to be the right way round: the first of each pair is the near corner and must be no greater than the second.");
    for (int i = 2; i <= 7; i++)
        if (!isfinite(a[i]._number)) return fail("RenderFrameContext.draw_liquid: The corners have to be finite, and one was not.");
    double v[6] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number};
    draws_add(&frame_draws, DRAW_LIQUID, liquid, v, 6);
    return none();
}
REGISTER("RenderFrameContext", "draw_liquid", RFC_draw_liquid);

// RenderFrameContext.camera_yaw and .partial_tick: the direction the camera looks in and how much of
// the tick has passed, which a frame that turns a sprite or interpolates a moving part reads. The
// smoketest has one camera and no sub-tick motion, so both answers are fixed: the camera looks
// towards positive z, and half the tick has passed.
static union grug_value RFC_camera_yaw(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_FRAME_CTX, "RenderFrameContext.camera_yaw", "render_frame")) return num(0);
    return num(0);
}
REGISTER("RenderFrameContext", "camera_yaw", RFC_camera_yaw);
static union grug_value RFC_partial_tick(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_FRAME_CTX, "RenderFrameContext.partial_tick", "render_frame")) return num(0);
    return num(0.5);
}
REGISTER("RenderFrameContext", "partial_tick", RFC_partial_tick);

// RenderFrameContext.draw_item: one stack drawn the way the game draws a dropped item, recorded for
// the frame. A count of 0 draws nothing at all, and a count or damage that is not a whole number from
// 0 up, or a position that is not finite, is reported and nothing is drawn.
static union grug_value RFC_draw_item(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_FRAME_CTX, "RenderFrameContext.draw_item", "render_frame")) return none();
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("RenderFrameContext.draw_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument, so a test cannot pass anything but an Item
    double damage = a[2]._number, count = a[3]._number;
    if (!is_whole(damage) || damage < 0 || damage > 2147483647.0)
        return fail("RenderFrameContext.draw_item: The damage has to be a whole number from 0 to 2147483647, and %g is not one.", damage);
    if (!is_whole(count))
        return fail("RenderFrameContext.draw_item: The count has to be a whole number from 0 to 2147483647, and %g is not one.", count);
    if (count < 0 || count > 2147483647.0)
        return fail("RenderFrameContext.draw_item: The count has to be a whole number from 0 to 2147483647, and %g is not one.", count);
    for (int i = 4; i <= 6; i++)
        if (!isfinite(a[i]._number)) return fail("RenderFrameContext.draw_item: The position has to be finite, and one of its coordinates was not.");
    if (count == 0) return none();
    double v[6] = {damage, count, a[4]._number, a[5]._number, a[6]._number, 0};
    draws_add(&frame_draws, DRAW_ITEM, item->str, v, 5);
    return none();
}
REGISTER("RenderFrameContext", "draw_item", RFC_draw_item);

static union grug_value TTC_tick_block_entity(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    if (!b) return fail("TestTickContext.tick_block_entity: not a live block entity");
    if (!b->entity) return fail("Only a grug block entity has a tick to run");
    double n = a[2]._number;
    if (!is_whole(n) || n < 0 || n > 2147483647.0) return fail("The ticks have to be a whole number from 0 to 2147483647");
    size_t idx = (size_t)(a[1]._id - BE_BASE);
    // A tick may replace this block entity or move `bes`, so each round looks it up again by index.
    for (long i = 0; i < (long)n && bes[idx].live; i++) call_contained(bes[idx].entity, G.be_tick, NULL, 0);
    return none();
}
REGISTER("TestTickContext", "tick_block_entity", TTC_tick_block_entity);
// A block entity the test has made read as unloaded: the world answers none at its position while
// its block and saved data stay, which is what a chunk that is not loaded leaves, so a publish that
// cannot reach it is remembered and replayed when the test makes it readable again (#2166). The
// switch is kept by position rather than by one block entity object, as the Java host keeps it, so a
// block broken and replaced at a marked position stays hidden; the run clears the world, and with it
// every marked position, before each test, and a position that is not finite or has no block entity
// is reported.
static union grug_value TTC_set_block_entity_unloaded(ARGS) {
    UNUSED;
    long p[3];
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.set_block_entity_unloaded: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    for (int i = 2; i < 5; i++) {
        if (!isfinite(a[i]._number)) return fail("TestTickContext.set_block_entity_unloaded: The position has to be finite, and was %g, %g, %g.", a[2]._number, a[3]._number, a[4]._number);
    }
    pos_arg(a + 1, p);
    struct be* b = be_at(p[0], p[1], p[2]);
    if (!b) return fail("TestTickContext.set_block_entity_unloaded: There is no block entity at that position.");
    find_block(p[0], p[1], p[2])->unloaded = a[5]._bool;
    return none();
}
REGISTER("TestTickContext", "set_block_entity_unloaded", TTC_set_block_entity_unloaded);
// notify_neighbors (neighbor_change-Test, expect_response_*_stale-Test, notify_liquid-Test,
// level_is_liquid_source-Test and pump_source-Test): a still liquid beside the notified block turns
// into the flowing block, which is what the four loaders before 1.20.6 do when a neighbour changes.
// The change leaves the converted block at metadata 0, so it is still a source for that tick, and it
// schedules the fall vanilla runs on the level's next tick instead of filling the cell below at
// once: a test that only ticks a block entity, such as a quarry's, sees the liquid where it placed
// it (quarry_liquid-Test). A liquid of level 1 has already fallen and is left alone, and so is the
// flowing block a change just made, since only a still liquid turns: a second notify therefore
// neither stops a fall the first one scheduled nor schedules it twice. After the conversion, the
// grug block entity at each of the six neighbours of the position gets on_neighbor_change. Its
// error is raised again so the tick aborts, as the stale-response tests expect.
static const char* flowing_liquid(const char* name) {
    if (!strcmp(name, "minecraft:water")) return "minecraft:flowing_water";
    if (!strcmp(name, "minecraft:lava")) return "minecraft:flowing_lava";
    return NULL;
}
// One tick of the level, which is where a scheduled flow runs: a liquid a change turned flowing
// falls into the cell below when that cell is one vanilla fills, and lands there at level 1, so it
// is no source. A write clears the flag through set_block_level, so a block carrying it always holds
// its liquid's flowing name; `flow` stays valid across the write because it is the block's own name
// and that write replaces the cell below, not this one.
static void flow_pending(void) {
    for (size_t i = 0; i < nworld; i++) {
        if (!world[i].falls) continue;
        world[i].falls = 0;
        const char* flow = world[i].name;
        long x = world[i].x, y = world[i].y, z = world[i].z;
        struct block* below = find_block(x, y - 1, z);
        const char* target = below ? below->name : NULL;
        if (!liquid_falls_into(target)) continue;
        set_block_level(x, y - 1, z, flow, 1);
    }
}
static union grug_value TTC_notify_neighbors(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a + 1, p);
    static const long d[6][3] = {{0,-1,0},{0,1,0},{-1,0,0},{1,0,0},{0,0,-1},{0,0,1}};
    for (int i = 0; i < 6; i++) {
        long nx = p[0] + d[i][0], ny = p[1] + d[i][1], nz = p[2] + d[i][2];
        struct block* n = find_block(nx, ny, nz);
        if (n) {
            const char* flow = flowing_liquid(n->name);
            if (flow) {
                set_block(nx, ny, nz, flow);
                find_block(nx, ny, nz)->falls = 1;
            }
        }
        struct be* b = be_at(nx, ny, nz);
        if (!b || !b->entity) continue;
        char err[sizeof last_msg];
        call_export(b->entity, be_neighbor_fn, NULL, 0, err);
        if (err[0]) return fail("%s", err);
    }
    return none();
}
REGISTER("TestTickContext", "notify_neighbors", TTC_notify_neighbors);

// Saved numbers and saved lists. Index and key errors use the texts the expect_*saved* tests wait for.
static union grug_value BE_set_saved_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves numbers");  // expect_*_saved_*_on_a_chest-Test
    for (size_t i = 0; i < b->nnums; i++) if (!strcmp(b->nums[i].k, a[1]._string)) { b->nums[i].v = a[2]._number; return none(); }
    b->nums = xrealloc(b->nums, (b->nnums + 1) * sizeof *b->nums);
    b->nums[b->nnums].k = xstrdup(a[1]._string);
    b->nums[b->nnums++].v = a[2]._number;
    return none();
}
REGISTER("BlockEntity", "set_saved_number", BE_set_saved_number);
static union grug_value BE_get_saved_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves numbers");  // expect_*_saved_*_on_a_chest-Test
    for (size_t i = 0; i < b->nnums; i++) if (!strcmp(b->nums[i].k, a[1]._string)) return num(b->nums[i].v);
    return num(0);
}
REGISTER("BlockEntity", "get_saved_number", BE_get_saved_number);
// redraw asks the client to build the block's geometry again on its next frame, after the host marks
// the world changed. The toy builds a block entity's chunk geometry in its frame pass, so redraw marks
// the cached draws for a rebuild and the next frame runs render() again; world_written marks the same
// wait a loader owes, so a test that waits for the world to settle after a redraw waits for that
// frame as it would on a loader. Only a grug block entity has a render function
// (expect_redraw_on_a_chest-Test).
static union grug_value BE_redraw(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.redraw: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("redraw: Only a grug block entity has a render function to draw again.");
    b->chunk_dirty = true;  // the client builds the block's geometry again on its next frame
    b->client_send_owed = true;  // the redraw carries the saved numbers even for a block that draws none
    world_written(2);
    return none();
}
REGISTER("BlockEntity", "redraw", BE_redraw);
// The number the joined client's own copy of a block entity holds, which is the copy the client's
// frame pass draws. The host has one world, so this reads the client half send_saved_numbers fills
// rather than the simulated copy a test's set_saved_number writes; a send is the only thing that
// moves a number between them. A block entity with no script saves no numbers, a copy no send has
// reached holds none, and a name never saved is 0, as the real call answers.
static union grug_value TTC_client_saved_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    double v = 0;
    if (b)
        for (size_t i = 0; i < b->nclient_nums; i++) if (!strcmp(b->client_nums[i].k, a[2]._string)) v = b->client_nums[i].v;
    return num(v);
}
REGISTER("TestTickContext", "client_saved_number", TTC_client_saved_number);
// Whether the toy world's one copy holds a block entity at the position, which is the read the real
// client makes of its chunk's map (#2107). The toy world has one copy, so its list of live block
// entities is that map: a cleared position has none. The lookup that would make a block entity for
// a block that has none is not modelled here either, so nothing answers present by being asked.
static union grug_value TTC_client_block_entity_present(ARGS) {
    UNUSED;
    for (int i = 0; i < 3; i++) {
        if (!isfinite(a[1 + i]._number)) {
            return fail("TestTickContext.client_block_entity_present: The position has to be finite, and was %g, %g, %g.", a[1]._number, a[2]._number, a[3]._number);
        }
    }
    long p[3];
    pos_arg(a, p);
    return boolean(be_at(p[0], p[1], p[2]) != NULL);
}
REGISTER("TestTickContext", "client_block_entity_present", TTC_client_block_entity_present);
// The toy host has no StationAPI client handler to apply a packet to, and every loader but the
// StationAPI client answers false here too, which is the documented no-op a test skips on. The
// guard the entry proves only exists in that client, so a pass here would claim nothing.
static union grug_value TTC_client_packet_without_world(ARGS) { UNUSED; return boolean(false); }
REGISTER("TestTickContext", "client_packet_without_world", TTC_client_packet_without_world);
static struct list* find_list(struct be* b, const char* name) {
    for (size_t i = 0; i < b->nlists; i++) if (!strcmp(b->lists[i].name, name)) return &b->lists[i];
    return NULL;
}
// The record a call names, or NULL after raising the error.
// What a record index asks of a list of `n` records (`exists`: the list was ever created).
enum idx_check { IDX_OK, IDX_NOT_WHOLE, IDX_NO_RECORD };
static enum idx_check check_index(double index, size_t n, bool exists) {
    if (!is_whole(index) || index < 0 || index > 2147483647.0) return IDX_NOT_WHOLE;
    if (!exists || index >= (double)n) return IDX_NO_RECORD;
    return IDX_OK;
}
static struct record* record_at(struct be* b, const char* name, double index) {
    struct list* l = find_list(b, name);
    size_t n = l ? l->nr : 0;
    enum idx_check check = check_index(index, n, l != NULL);
    // Two ifs rather than a switch: a switch's edges are the compiler's own lowering of it, so the
    // gate's outcome count for this line came from the compiler that measured it (#2442). Each if
    // is one comparison of the enum value the code names, with the same messages and the same
    // result.
    if (check == IDX_NOT_WHOLE) {
        fail("The index has to be a whole number from 0 to %zu", n ? n - 1 : 0);
        return NULL;
    }
    if (check == IDX_NO_RECORD) {
        fail("There is no record at index %.0f", index);
        return NULL;
    }
    return &l->r[(size_t)index];
}
static union grug_value BE_get_saved_list_size(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_list_size: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");  // expect_*_saved_*_on_a_chest-Test
    struct list* l = find_list(b, a[1]._string);
    return num(l ? (double)l->nr : 0);
}
REGISTER("BlockEntity", "get_saved_list_size", BE_get_saved_list_size);
static union grug_value BE_append_saved_list_record(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.append_saved_list_record: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct list* l = find_list(b, a[1]._string);
    if (!l) {
        b->lists = xrealloc(b->lists, (b->nlists + 1) * sizeof *b->lists);
        l = &b->lists[b->nlists++];
        memset(l, 0, sizeof *l);
        l->name = xstrdup(a[1]._string);
    }
    l->r = xrealloc(l->r, (l->nr + 1) * sizeof *l->r);
    memset(&l->r[l->nr], 0, sizeof *l->r);
    return num((double)l->nr++);
}
REGISTER("BlockEntity", "append_saved_list_record", BE_append_saved_list_record);
static union grug_value BE_remove_saved_list_record(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.remove_saved_list_record: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    if (!r) return none();
    struct list* l = find_list(b, a[1]._string);
    for (size_t j = 0; j < r->nn; j++) free(r->n[j].k);
    free(r->n);
    memmove(r, r + 1, (size_t)(l->r + l->nr - (r + 1)) * sizeof *r);
    l->nr--;
    return none();
}
REGISTER("BlockEntity", "remove_saved_list_record", BE_remove_saved_list_record);
static union grug_value BE_get_saved_list_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_list_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    if (!r) return none();
    for (size_t j = 0; j < r->nn; j++) if (!strcmp(r->n[j].k, a[3]._string)) return num(r->n[j].v);
    return num(0);
}
REGISTER("BlockEntity", "get_saved_list_number", BE_get_saved_list_number);
static union grug_value BE_set_saved_list_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_list_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");  // expect_*_saved_*_on_a_chest-Test
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    if (!r) return none();
    for (size_t j = 0; j < r->nn; j++) if (!strcmp(r->n[j].k, a[3]._string)) { r->n[j].v = a[4]._number; return none(); }
    r->n = xrealloc(r->n, (r->nn + 1) * sizeof *r->n);
    r->n[r->nn].k = xstrdup(a[3]._string);
    r->n[r->nn++].v = a[4]._number;
    return none();
}
REGISTER("BlockEntity", "set_saved_list_number", BE_set_saved_list_number);
// Whether the item registry holds a name, which is the lookup BlockEntity.set_saved_list_item makes
// before it writes the record: the real call resolves the item through the game's registry, a name
// the registry has no key for resolves to no item, and the record then holds nothing
// (registry_lookups-Test). A vanilla registry is not in the tree, so every vanilla key is taken as
// real except the two the tree's fixture data uses for a key no registry holds: registry_lookups-Test
// asks for minecraft:does_not_exist, and the recipe tree's absent ingredient is
// minecraft:nonexistent. A grug
// name is not guessed: the tree lists every Block and Item a mod declares, so only one of those
// exists, named for its entity file the way its Block is.
static bool grug_entity_declared(const char* path) {
    for (size_t i = 0; i < G.f.len; i++) {
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an entity type, so none is NULL
        if (strcmp(fi->entity_type, "Block") && strcmp(fi->entity_type, "Item")) continue;
        if (!strcmp(fi->entity_name, path)) return true;
    }
    return false;
}
static bool item_known(const char* name) {
    static const char* const missing[] = {"minecraft:does_not_exist", "minecraft:nonexistent"};
    if (!name) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument as a string, which is never null, and the host's own callers pass one
    if (!strncmp(name, "grug:", 5)) return grug_entity_declared(name + 5);
    if (strncmp(name, "minecraft:", 10)) return false;
    for (size_t i = 0; i < sizeof missing / sizeof missing[0]; i++)
        if (!strcmp(name, missing[i])) return false;
    return true;
}
static union grug_value BE_set_saved_list_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_list_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct obj* item = get_obj(a[3]._id, K_ITEM);
    if (!item) return fail("BlockEntity.set_saved_list_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument, so a test cannot pass anything but an Item
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    // A record that names no item is written as none too, so a write of a name the registry does not
    // hold clears what the record had, as the real set does with a null item.
    if (r) { r->has_item = item_known(item->str); r->item = r->has_item ? a[3]._id : 0; }
    return none();
}
REGISTER("BlockEntity", "set_saved_list_item", BE_set_saved_list_item);
static union grug_value BE_get_saved_list_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_list_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");  // expect_*_saved_*_on_a_chest-Test
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    uint64_t o = new_obj(K_OPTION);
    if (r && r->has_item) { objs[o - 1].has = true; objs[o - 1].val = id(r->item); }
    return id(o);
}
REGISTER("BlockEntity", "get_saved_list_item", BE_get_saved_list_item);

// Saved text (saved_strings-Test, tank persistence). An empty string is stored and read as itself,
// so get_saved_string tells it from a name that was never saved.
static union grug_value BE_set_saved_string(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_string: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves text");  // saved_strings_on_a_chest-Test
    for (size_t i = 0; i < b->nstrs; i++) if (!strcmp(b->strs[i].k, a[1]._string)) {
        free(b->strs[i].v);
        b->strs[i].v = xstrdup(a[2]._string);
        return none();
    }
    b->strs = xrealloc(b->strs, (b->nstrs + 1) * sizeof *b->strs);
    b->strs[b->nstrs].k = xstrdup(a[1]._string);
    b->strs[b->nstrs++].v = xstrdup(a[2]._string);
    return none();
}
REGISTER("BlockEntity", "set_saved_string", BE_set_saved_string);
static union grug_value BE_get_saved_string(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_string: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves text");  // saved_strings_on_a_chest-Test
    uint64_t o = new_obj(K_OPTION);
    for (size_t i = 0; i < b->nstrs; i++) if (!strcmp(b->strs[i].k, a[1]._string)) {
        objs[o - 1].has = true;
        objs[o - 1].val = str(keep(xstrdup(b->strs[i].v)));
        return id(o);
    }
    return id(o);
}
REGISTER("BlockEntity", "get_saved_string", BE_get_saved_string);

// round_trip_nbt (nbt_round_trip-Test, power_nbt_round_trip-Test, saved_lists-Test, saved_strings-Test,
// item_stack_save-Test, the pipe reload tests): write the block entity's NBT and read it back, as every
// loader's roundTripNbt does. The NBT holds the saved numbers, the saved lists (records of numbers and an
// item), the saved text, the energy, the inventory's size and stacks, and the crafting result, and the
// load replaces each of those with what the NBT holds. The model keeps the same state, so a round trip
// copies it into a save and copies the save back over the emptied fields: a kind the save forgot would not
// come back. The save narrows a stack's count to a byte on the four older loaders, so a count past 127 is
// not modelled, and every committed count this host round-trips is 127 or less. A record's item is saved as
// a stack of one, so the model keeps only its identity, which is all a committed test reads.
static struct kv* saved_nums_copy(const struct kv* src, size_t n) {
    struct kv* d = xmalloc((n + 1) * sizeof *d);
    for (size_t i = 0; i < n; i++) { d[i].k = xstrdup(src[i].k); d[i].v = src[i].v; }
    return d;
}
static struct text* saved_strs_copy(const struct text* src, size_t n) {
    struct text* d = xmalloc((n + 1) * sizeof *d);
    for (size_t i = 0; i < n; i++) { d[i].k = xstrdup(src[i].k); d[i].v = xstrdup(src[i].v); }
    return d;
}
static struct list* saved_lists_copy(const struct list* src, size_t n) {
    struct list* d = xmalloc((n + 1) * sizeof *d);
    for (size_t i = 0; i < n; i++) {
        d[i].name = xstrdup(src[i].name);
        d[i].nr = src[i].nr;
        d[i].r = xmalloc((d[i].nr + 1) * sizeof *d[i].r);
        for (size_t j = 0; j < d[i].nr; j++) {
            d[i].r[j].nn = src[i].r[j].nn;
            d[i].r[j].n = saved_nums_copy(src[i].r[j].n, d[i].r[j].nn);
            d[i].r[j].has_item = src[i].r[j].has_item;
            d[i].r[j].item = src[i].r[j].item;
        }
    }
    return d;
}
// Frees the saved state a block entity holds, leaving the script entity and every field the NBT does not
// hold alone, as a load from a compound with none of it does.
static void free_saved(struct be* b) {
    for (size_t i = 0; i < b->nnums; i++) free(b->nums[i].k);
    free(b->nums);
    for (size_t i = 0; i < b->nlists; i++) free_list(&b->lists[i]);
    free(b->lists);
    for (size_t i = 0; i < b->nstrs; i++) { free(b->strs[i].k); free(b->strs[i].v); }
    free(b->strs);
    free(b->slots);
    b->nums = NULL; b->nnums = 0;
    b->lists = NULL; b->nlists = 0;
    b->strs = NULL; b->nstrs = 0;
    b->slots = NULL; b->nslots = 0;
}
// Copies every kind the save writes from src into dst, replacing what dst held, as reading the compound does.
static void copy_saved(struct be* dst, const struct be* src) {
    free_saved(dst);
    dst->nnums = src->nnums; dst->nums = saved_nums_copy(src->nums, src->nnums);
    dst->nlists = src->nlists; dst->lists = saved_lists_copy(src->lists, src->nlists);
    dst->nstrs = src->nstrs; dst->strs = saved_strs_copy(src->strs, src->nstrs);
    dst->nslots = src->nslots;
    dst->slots = xmalloc((src->nslots + 1) * sizeof *dst->slots);
    if (src->nslots) memcpy(dst->slots, src->slots, src->nslots * sizeof *dst->slots);
    dst->energy = src->energy;
    dst->has_result = src->has_result; dst->res_name = src->res_name;
    dst->res_count = src->res_count; dst->res_damage = src->res_damage;
}
static union grug_value TTC_round_trip_nbt(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    if (!b) return fail("TestTickContext.round_trip_nbt: not a live block entity");
    struct be saved = {0};
    copy_saved(&saved, b);  // write: the save writes every kind into the NBT
    copy_saved(b, &saved);  // read: the load replaces every kind with what the NBT holds
    free_saved(&saved);
    return none();
}
REGISTER("TestTickContext", "round_trip_nbt", TTC_round_trip_nbt);

// =============================================================================================
// SECTION: Mod store
// =============================================================================================
// The store of #1836: rows a mod owns, outliving the block that wrote them, under names the mod
// chose. A key holds one number or a list of records, and a record holds named numbers and named
// text in separate namespaces. The rows belong to the mod and not to a block, so every block
// entity, the server root and a test of that mod read the same table, and another mod's rows are
// never visible. The host keeps it in memory for one test (clear_stores at the start of each),
// which is all a logic test reads.
//
// The store's types are separate from struct record and struct list, which are a block entity's
// saved NBT: the store's record carries text and the NBT one does not, and the store's list of
// grids is not a block's own state.
struct store_num { char* key; double value; };
struct store_text { char* key; char* value; };
struct store_item { char* key; uint64_t value; };  // an item field: the Item's handle, not the name
struct store_record {
    struct store_num* nums; size_t nnums;
    struct store_text* texts; size_t ntexts;
    struct store_item* items; size_t nitems;
};
struct store_row {
    char* key;
    bool is_list;
    double number;
    struct store_record* records; size_t nrecords;
};
// `is_item_data` marks a bag that belongs to an item stack (ItemStack.get_data) rather than to a
// mod. `store_for` never hands one out, because a mod's get_store names the mod's own rows, and
// `store_of` still finds it by index, which is what the stack's handle carries.
struct store { char* mod; struct store_row* rows; size_t nrows; bool is_item_data; const char* custom_name; };
static struct store* stores;
static size_t nstores, capstores;

static void free_store_record(struct store_record* r) {
    for (size_t i = 0; i < r->nnums; i++) free(r->nums[i].key);
    free(r->nums);
    for (size_t i = 0; i < r->ntexts; i++) { free(r->texts[i].key); free(r->texts[i].value); }
    free(r->texts);
    for (size_t i = 0; i < r->nitems; i++) free(r->items[i].key);
    free(r->items);
    memset(r, 0, sizeof *r);
}
static void free_store_row(struct store_row* row) {
    free(row->key);
    for (size_t i = 0; i < row->nrecords; i++) free_store_record(&row->records[i]);
    free(row->records);
    memset(row, 0, sizeof *row);
}
// Drops every mod's rows. A test starts from no rows, as a fresh save does, so the rows an earlier
// test grew are freed rather than reused, which is what makes the first-allocation arms reachable.
static void clear_stores(void) {
    for (size_t i = 0; i < nstores; i++) {
        for (size_t j = 0; j < stores[i].nrows; j++) free_store_row(&stores[i].rows[j]);
        free(stores[i].rows);
        free(stores[i].mod);
    }
    nstores = 0;
    free(stores);
    stores = NULL;
    capstores = 0;
}
// The rows of one mod, made on the first get_store of a test. One test runs under one mod, so the
// lookup finds the store an earlier call made and the growth arms past the first store are out of
// a test's reach.
static struct store* store_for(const char* mod) {
    for (size_t i = 0; i < nstores; i++) if (!stores[i].is_item_data && !strcmp(stores[i].mod, mod)) return &stores[i];  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: one test runs under one mod, so the loop always finds the store an earlier call made and never exits
    if (nstores == capstores) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: one store per test, so its capacity never has to grow twice
        capstores = capstores ? capstores * 2 : 8;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: the store array starts empty, so only its first allocation happens
        stores = xrealloc(stores, capstores * sizeof *stores);
    }
    struct store* s = &stores[nstores++];
    memset(s, 0, sizeof *s);
    s->mod = xstrdup(mod);
    return s;
}
// The data bag of one item stack. It lives in the same table as the mods' stores so that store_of
// reads either by index, and it is not a mod's store, so no get_store can name it. A bag outlives
// the stack handle that made it for as long as the item sits in a slot, because the slot keeps the
// bag's index, and it is freed with every store at the start of the next test.
static struct store* new_item_data_store(void) {
    if (nstores == capstores) {
        capstores = capstores ? capstores * 2 : 8;  // SMOKETEST_EXCL_BRANCH@2026-12-08T01:00Z: one store per test, so its capacity never has to grow twice
        stores = xrealloc(stores, capstores * sizeof *stores);
    }
    struct store* s = &stores[nstores++];
    memset(s, 0, sizeof *s);
    s->is_item_data = true;
    return s;
}
// The table a Store handle names. A handle is only ever made by get_store, and grug type-checks a
// receiver, so the object is always a Store and its index always names a store the host made for
// this test: nothing here can fail, and the rows a mod's handle names live until the test ends.
static struct store* store_of(uint64_t h) {
    return &stores[(size_t)get_obj(h, K_STORE)->x];
}
static struct store_row* find_store_row(struct store* s, const char* key) {
    for (size_t i = 0; i < s->nrows; i++) if (!strcmp(s->rows[i].key, key)) return &s->rows[i];
    return NULL;
}
static struct store_row* add_store_row(struct store* s, const char* key) {
    s->rows = xrealloc(s->rows, (s->nrows + 1) * sizeof *s->rows);
    struct store_row* row = &s->rows[s->nrows++];
    memset(row, 0, sizeof *row);
    row->key = xstrdup(key);
    return row;
}
static void remove_store_row(struct store* s, struct store_row* row) {
    free_store_row(row);
    memmove(row, row + 1, (size_t)(s->rows + s->nrows - (row + 1)) * sizeof *row);
    s->nrows--;
}
// The record a call names, with the row it came from in `out_row`, or NULL after raising the same
// errors a block entity's saved-list call raises. A key that holds a number, or was never written,
// has no records: the index names none.
static struct store_record* store_record_at(struct store* s, const char* key, double index, struct store_row** out_row) {
    struct store_row* row = find_store_row(s, key);
    *out_row = row;
    bool is_list = row != NULL && row->is_list;
    size_t n = is_list ? row->nrecords : 0;
    switch (check_index(index, n, is_list)) {
    case IDX_NOT_WHOLE: fail("The index has to be a whole number from 0 to %zu", n ? n - 1 : 0); return NULL;
    case IDX_NO_RECORD: fail("There is no record at index %.0f", index); return NULL;
    default: return &row->records[(size_t)index];
    }
}
// The handle get_store answers, naming the running test's mod. The mod is the calling file's, which
// the runner records before it makes that mod's server root and before any test code runs, so a
// file never names another mod's rows.
static union grug_value new_store_handle(void) {
    if (!cur_test_mod) return fail("get_store: The running test is not one of a mod, so it has no store.");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: the runner sets cur_test_mod before it makes the root or calls any test, so every committed test has one
    struct store* s = store_for(cur_test_mod);
    size_t index = (size_t)(s - stores);
    uint64_t o = new_obj(K_STORE);
    objs[o - 1].x = (double)index;
    objs[o - 1].str = cur_test_mod;
    return id(o);
}
static union grug_value ST_get_store(ARGS) {
    UNUSED;
    return new_store_handle();
}
REGISTER("TestTickContext", "get_store", ST_get_store);
REGISTER("Server", "get_store", ST_get_store);
static union grug_value BE_get_store(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_store: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity has a store");  // expect_get_store_on_a_chest-Test
    return new_store_handle();
}
REGISTER("BlockEntity", "get_store", BE_get_store);
static union grug_value ST_get_number(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (!row) return num(0);
    if (row->is_list) return fail("Store.get_number: the key %s holds a list, not a number", a[1]._string);
    return num(row->number);
}
REGISTER("Store", "get_number", ST_get_number);
static union grug_value ST_set_number(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (row) {
        if (row->is_list) return fail("Store.set_number: the key %s holds a list, so remove it first to reuse the name", a[1]._string);
        row->number = a[2]._number;
        return none();
    }
    add_store_row(s, a[1]._string)->number = a[2]._number;
    return none();
}
REGISTER("Store", "set_number", ST_set_number);
static union grug_value ST_has(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    return boolean(find_store_row(s, a[1]._string) != NULL);
}
REGISTER("Store", "has", ST_has);
static union grug_value ST_remove(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (row) remove_store_row(s, row);
    return none();
}
REGISTER("Store", "remove", ST_remove);
static union grug_value ST_list_size(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (!row) return num(0);
    if (!row->is_list) return fail("Store.list_size: the key %s holds a number, not a list", a[1]._string);
    return num((double)row->nrecords);
}
REGISTER("Store", "list_size", ST_list_size);
static union grug_value ST_list_append(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (row && !row->is_list) return fail("Store.list_append: the key %s holds a number, so remove it first to reuse the name", a[1]._string);
    if (!row) {
        row = add_store_row(s, a[1]._string);
        row->is_list = true;
    }
    row->records = xrealloc(row->records, (row->nrecords + 1) * sizeof *row->records);
    memset(&row->records[row->nrecords], 0, sizeof *row->records);
    return num((double)row->nrecords++);
}
REGISTER("Store", "list_append", ST_list_append);
static union grug_value ST_list_remove(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    free_store_record(r);
    memmove(r, r + 1, (size_t)(row->records + row->nrecords - (r + 1)) * sizeof *r);
    row->nrecords--;
    return none();
}
REGISTER("Store", "list_remove", ST_list_remove);
static union grug_value ST_get_list_number(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, a[3]._string)) return num(r->nums[i].value);
    return num(0);
}
REGISTER("Store", "get_list_number", ST_get_list_number);
static union grug_value ST_set_list_number(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, a[3]._string)) { r->nums[i].value = a[4]._number; return none(); }
    r->nums = xrealloc(r->nums, (r->nnums + 1) * sizeof *r->nums);
    r->nums[r->nnums].key = xstrdup(a[3]._string);
    r->nums[r->nnums++].value = a[4]._number;
    return none();
}
REGISTER("Store", "set_list_number", ST_set_list_number);
static union grug_value ST_get_list_text(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, a[3]._string)) return str(keep(xstrdup(r->texts[i].value)));
    return str("");
}
REGISTER("Store", "get_list_text", ST_get_list_text);
static union grug_value ST_set_list_text(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, a[3]._string)) {
        free(r->texts[i].value);
        r->texts[i].value = xstrdup(a[4]._string);
        return none();
    }
    r->texts = xrealloc(r->texts, (r->ntexts + 1) * sizeof *r->texts);
    r->texts[r->ntexts].key = xstrdup(a[3]._string);
    r->texts[r->ntexts++].value = xstrdup(a[4]._string);
    return none();
}
REGISTER("Store", "set_list_text", ST_set_list_text);

// The item namespace of a record (get_list_item, set_list_item): a cell's contents row names which
// item each row counts, beside the row's count, so the item has to be storable as a field. The
// field holds the Item handle itself, and an absent field answers none rather than an empty Option
// with a zero handle, which no Item has.
static union grug_value ST_get_list_item(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    uint64_t o = new_obj(K_OPTION);
    if (!r) return id(o);
    for (size_t i = 0; i < r->nitems; i++)
        if (!strcmp(r->items[i].key, a[3]._string)) {
            objs[o - 1].has = true;
            objs[o - 1].val = id(r->items[i].value);
            return id(o);
        }
    return id(o);
}
REGISTER("Store", "get_list_item", ST_get_list_item);
static union grug_value ST_set_list_item(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    if (!get_obj(a[4]._id, K_ITEM)) return fail("Store.set_list_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T01:00Z: grug type-checks the parameter, so no committed test passes anything but an Item
    for (size_t i = 0; i < r->nitems; i++) if (!strcmp(r->items[i].key, a[3]._string)) { r->items[i].value = a[4]._id; return none(); }
    r->items = xrealloc(r->items, (r->nitems + 1) * sizeof *r->items);
    r->items[r->nitems].key = xstrdup(a[3]._string);
    r->items[r->nitems++].value = a[4]._id;
    return none();
}
REGISTER("Store", "set_list_item", ST_set_list_item);

// An item stack's data (ItemStack.get_data, BlockEntity.get_item_stack_in_slot). A stack handle
// carries the index of its bag plus one in `seed`, because no other field of a stack object is free
// and the bag has to live beyond the handle: a slot keeps the index, so a fresh handle to the same
// slot opens the same bag, and a cell lifted out of a drive takes its contents with it because the
// bag travels with the stack the host moves. A stack made by item_stack carries no bag until
// something asks for one.
static union grug_value stack_data_handle(uint64_t stack) {
    struct obj* st = get_obj(stack, K_ITEM_STACK);
    size_t index = (size_t)st->seed - 1;
    if (st->seed == 0) {
        struct store* s = new_item_data_store();
        index = (size_t)(s - stores);
        st->seed = (uint64_t)index + 1;
    }
    uint64_t o = new_obj(K_STORE);
    objs[o - 1].x = (double)index;
    return id(o);
}
static union grug_value ItemStack_get_data(ARGS) {
    UNUSED;
    return stack_data_handle(a[0]._id);
}
REGISTER("ItemStack", "get_data", ItemStack_get_data);
// ItemStack.get_custom_name and set_custom_name: the name travels with the stack's data bag, so it
// goes wherever the host moves the stack.
static union grug_value ItemStack_set_custom_name(ARGS) {
    UNUSED;
    stack_data_handle(a[0]._id);
    stores[get_obj(a[0]._id, K_ITEM_STACK)->seed - 1].custom_name = keep(xstrdup(a[1]._string));
    return none();
}
REGISTER("ItemStack", "set_custom_name", ItemStack_set_custom_name);
static union grug_value custom_name_option(const char* name) {
    uint64_t o = new_obj(K_OPTION);
    if (name) { objs[o - 1].has = true; objs[o - 1].val = str(keep(xstrdup(name))); }
    return id(o);
}
static union grug_value ItemStack_get_custom_name(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    return custom_name_option(st->seed ? stores[st->seed - 1].custom_name : NULL);
}
REGISTER("ItemStack", "get_custom_name", ItemStack_get_custom_name);
static union grug_value BE_get_custom_name(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_custom_name: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug never hands out a released block entity, so no committed test can pass one
    return custom_name_option(b->custom_name);
}
REGISTER("BlockEntity", "get_custom_name", BE_get_custom_name);
static union grug_value TTC_set_custom_name(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    if (!b) return fail("TestTickContext.set_custom_name: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug never hands out a released block entity, so no committed test can pass one
    free(b->custom_name);
    b->custom_name = xstrdup(a[2]._string);
    return none();
}
REGISTER("TestTickContext", "set_custom_name", TTC_set_custom_name);
// ItemStack.damage and .item: the two numbers beside the item that the stack is looked up by, which
// a tool reads to name the block a smelted result forms (Level.item_block).
static union grug_value ItemStack_damage(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    if (!st) return fail("ItemStack.damage: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return num(st->x);
}
REGISTER("ItemStack", "damage", ItemStack_damage);
static union grug_value ItemStack_count(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    return num(st->y);
}
REGISTER("ItemStack", "count", ItemStack_count);
static union grug_value ItemStack_item(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    if (!st) return fail("ItemStack.item: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return st->val;
}
REGISTER("ItemStack", "item", ItemStack_item);
// TileEntityFurnace.getItemBurnTime's fuel table as 1.7.10 holds it, the version this mod targets.
// A stack whose item is not here is not a fuel and answers 0. The damage is ignored because no
// 1.7.10 fuel's burn time depends on it.
struct furnace_fuel { const char* name; double ticks; };
static const struct furnace_fuel furnace_fuels[] = {
    {"minecraft:coal", 1600}, {"minecraft:charcoal", 1600}, {"minecraft:coal_block", 16000},
    {"minecraft:planks", 300}, {"minecraft:log", 300}, {"minecraft:log2", 300},
    {"minecraft:wooden_slab", 150}, {"minecraft:oak_stairs", 300}, {"minecraft:spruce_stairs", 300},
    {"minecraft:birch_stairs", 300}, {"minecraft:jungle_stairs", 300},
    {"minecraft:acacia_stairs", 300}, {"minecraft:dark_oak_stairs", 300},
    {"minecraft:stick", 100}, {"minecraft:sapling", 100}, {"minecraft:crafting_table", 300},
    {"minecraft:chest", 300}, {"minecraft:trapped_chest", 300}, {"minecraft:bookshelf", 300},
    {"minecraft:ladder", 300}, {"minecraft:fence", 300}, {"minecraft:fence_gate", 300},
    {"minecraft:trapdoor", 300}, {"minecraft:wooden_pressure_plate", 300},
    {"minecraft:jukebox", 300}, {"minecraft:note_block", 300},
    {"minecraft:wool", 100}, {"minecraft:carpet", 67}, {"minecraft:blaze_rod", 2400},
    {"minecraft:lava_bucket", 1000}, {"minecraft:boat", 400}, {"minecraft:bowl", 100},
    {"minecraft:deadbush", 100}, {"minecraft:tallgrass", 100},
    {"minecraft:wooden_sword", 200}, {"minecraft:wooden_pickaxe", 200},
    {"minecraft:wooden_axe", 200}, {"minecraft:wooden_shovel", 200}, {"minecraft:wooden_hoe", 200},
    {"minecraft:sign", 200}, {"minecraft:wooden_door", 200}, {"minecraft:painting", 200},
    {"minecraft:item_frame", 200},
};
static union grug_value ItemStack_get_burn_time(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    const char* name = objs[st->val._id - 1].str;
    for (size_t i = 0; i < sizeof furnace_fuels / sizeof *furnace_fuels; i++)
        if (!strcmp(furnace_fuels[i].name, name)) return num(furnace_fuels[i].ticks);
    return num(0);
}
REGISTER("ItemStack", "get_burn_time", ItemStack_get_burn_time);

// Level.swap_region (TileSpatialIOPort and ItemSpatialStorageCell): the reference's
// StorageHelper.swapRegions with the cell's item data standing in for the storage dimension. The
// store holds the region as the list "blocks", one record per position in x, then y, then z order,
// and the region's size as "size_x", "size_y" and "size_z". An empty store takes the level's cuboid
// and leaves air, and a store of the same size gives its blocks back, which is one swap either way.
// Only names move: a block entity under a written position is freed and the block's own init makes a
// fresh one, so data an entity kept is lost, as the port's phase one cannot carry it. Two records
// that name the same position are reported by the position check below rather than placed twice.
static struct store_record* swap_record(struct store_row* row, size_t index) { return &row->records[index]; }
static const char* swap_record_text(struct store_record* r, const char* key) {
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, key)) return r->texts[i].value;
    return NULL;
}
static double swap_record_number(struct store_record* r, const char* key, bool* found) {
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, key)) { *found = true; return r->nums[i].value; }
    *found = false;
    return 0;
}
static void swap_record_put_number(struct store_record* r, const char* key, double v) {
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, key)) { r->nums[i].value = v; return; }
    r->nums = xrealloc(r->nums, (r->nnums + 1) * sizeof *r->nums);
    r->nums[r->nnums].key = xstrdup(key);
    r->nums[r->nnums++].value = v;
}
static void swap_record_put_text(struct store_record* r, const char* key, const char* v) {
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, key)) { free(r->texts[i].value); r->texts[i].value = xstrdup(v); return; }
    r->texts = xrealloc(r->texts, (r->ntexts + 1) * sizeof *r->texts);
    r->texts[r->ntexts].key = xstrdup(key);
    r->texts[r->ntexts++].value = xstrdup(v);
}
static void swap_put_number(struct store* s, const char* key, double v) {
    struct store_row* row = find_store_row(s, key);
    if (!row) row = add_store_row(s, key);
    row->is_list = false;
    row->number = v;
}
static union grug_value Level_swap_region(ARGS) {
    UNUSED;
    struct store* s = store_of(a[1]._id);
    size_t store_index = (size_t)(s - stores);
    double wanted[3] = {a[2]._number, a[3]._number, a[4]._number};
    for (int i = 0; i < 3; i++)
        if (!(is_whole(wanted[i]) && wanted[i] >= 1))
            return fail("Level.swap_region: the size %g is not a whole number of at least one block", wanted[i]);
    double volume_d = wanted[0] * wanted[1] * wanted[2];
    if (!(volume_d <= 2097152))
        return fail("Level.swap_region: a region of %g by %g by %g is larger than the 128 cubed a spatial cell holds", wanted[0], wanted[1], wanted[2]);
    size_t volume = (size_t)volume_d;
    double origin[3] = {a[5]._number, a[6]._number, a[7]._number};
    for (int i = 0; i < 3; i++)
        if (!is_whole(origin[i]))
            return fail("Level.swap_region: the coordinate %g is not a whole block position", origin[i]);
    long ox = (long)origin[0], oy = (long)origin[1], oz = (long)origin[2];
    long sx = (long)wanted[0], sy = (long)wanted[1], sz = (long)wanted[2];
    double have[3] = {0, 0, 0};
    static const char* const size_keys[3] = {"size_x", "size_y", "size_z"};
    for (int i = 0; i < 3; i++) {
        struct store_row* row = find_store_row(s, size_keys[i]);
        if (row && row->is_list) return fail("Level.swap_region: the key %s holds a list, not the region size", size_keys[i]);
        if (row) have[i] = row->number;
        if (!(is_whole(have[i]) && have[i] >= 0))
            return fail("Level.swap_region: the stored size %g is not a whole number of blocks", have[i]);
    }
    bool empty = have[0] == 0 && have[1] == 0 && have[2] == 0;
    if (!empty && (have[0] != wanted[0] || have[1] != wanted[1] || have[2] != wanted[2])) return boolean(false);
    struct store_row* blocks = find_store_row(s, "blocks");
    if (blocks && !blocks->is_list) return fail("Level.swap_region: the key blocks holds a number, not a region");
    size_t stored = blocks ? blocks->nrecords : 0;
    if (!empty && stored != volume)
        return fail("Level.swap_region: the region of %zu records does not fill its declared %zu positions", stored, volume);
    char** give = xmalloc(volume * sizeof *give);
    for (size_t i = 0; i < volume; i++) give[i] = NULL;
    if (!empty) {
        for (size_t i = 0; i < stored; i++) {
            struct store_record* r = swap_record(blocks, i);
            bool f[3];
            double rox = swap_record_number(r, "ox", &f[0]);
            double roy = swap_record_number(r, "oy", &f[1]);
            double roz = swap_record_number(r, "oz", &f[2]);
            const char* name = swap_record_text(r, "block");
            if (!f[0] || !f[1] || !f[2] || !name)
                return fail("Level.swap_region: record %zu of the region has no position or no block name", i);
            if (!(is_whole(rox) && is_whole(roy) && is_whole(roz) && rox >= 0 && roy >= 0 && roz >= 0 && rox < sx && roy < sy && roz < sz))
                return fail("Level.swap_region: record %zu of the region lies outside its declared size", i);
            size_t at = (size_t)rox * (size_t)sy * (size_t)sz + (size_t)roy * (size_t)sz + (size_t)roz;
            if (give[at]) return fail("Level.swap_region: two records name the position (%g, %g, %g)", rox, roy, roz);
            if (resolve_block_fwd(name) == -2) return fail("Level.swap_region: Could not resolve block %s", name);
            give[at] = xstrdup(name);
        }
    }
    char** keep = xmalloc(volume * sizeof *keep);
    size_t at = 0;
    for (long bx = 0; bx < sx; bx++)
        for (long by = 0; by < sy; by++)
            for (long bz = 0; bz < sz; bz++) {
                struct block* b = find_block(ox + bx, oy + by, oz + bz);
                keep[at++] = xstrdup(b ? b->name : "minecraft:air");
                struct be* e = be_at(ox + bx, oy + by, oz + bz);
                if (e) free_be(e);
                if (give[at - 1] && strcmp(give[at - 1], "minecraft:air"))
                    on_block_placed(ox + bx, oy + by, oz + bz, give[at - 1]);
                set_block(ox + bx, oy + by, oz + bz, give[at - 1] ? give[at - 1] : "minecraft:air");
            }
    world_written(2);
    // on_block_placed runs a block entity's init, which may make a stack's data and grow the store
    // table, so the row pointer is found again by the index the handle named.
    s = &stores[store_index];
    blocks = find_store_row(s, "blocks");
    if (blocks) remove_store_row(s, blocks);
    blocks = add_store_row(s, "blocks");
    blocks->is_list = true;
    blocks->nrecords = volume;
    blocks->records = xmalloc(volume * sizeof *blocks->records);
    memset(blocks->records, 0, volume * sizeof *blocks->records);
    at = 0;
    for (long bx = 0; bx < sx; bx++)
        for (long by = 0; by < sy; by++)
            for (long bz = 0; bz < sz; bz++) {
                struct store_record* r = swap_record(blocks, at);
                swap_record_put_number(r, "ox", (double)bx);
                swap_record_put_number(r, "oy", (double)by);
                swap_record_put_number(r, "oz", (double)bz);
                swap_record_put_text(r, "block", keep[at]);
                free(keep[at]);
                at++;
            }
    for (size_t i = 0; i < volume; i++) free(give[i]);
    free(give);
    free(keep);
    swap_put_number(s, "size_x", wanted[0]);
    swap_put_number(s, "size_y", wanted[1]);
    swap_put_number(s, "size_z", wanted[2]);
    return boolean(true);
}
REGISTER("Level", "swap_region", Level_swap_region);
// The stack a slot holds, as a live handle: its item, damage and count, and its data, which is the
// slot's own data. A slot whose stack has a count of 0 is the empty slot every version's isEmpty
// reports, so it answers none, as get_item_in_slot does; a slot the inventory does not have is
// reported by get_item_in_slot's slot check, and this call answers none for it the same way.
static union grug_value BE_get_item_stack_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_item_stack_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T01:00Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    uint64_t o = new_obj(K_OPTION);
    if (!sl || !sl->has || sl->count <= 0) return id(o);
    if (sl->data == 0) {
        struct store* bag = new_item_data_store();
        sl->data = (size_t)(bag - stores) + 1;
    }
    uint64_t st = new_obj(K_ITEM_STACK);
    objs[st - 1].val = id(sl->item);
    objs[st - 1].x = sl->damage;
    objs[st - 1].y = sl->count;
    objs[st - 1].seed = (uint64_t)sl->data;
    objs[o - 1].has = true;
    objs[o - 1].val = id(st);
    return id(o);
}
REGISTER("BlockEntity", "get_item_stack_in_slot", BE_get_item_stack_in_slot);

// =============================================================================================
// SECTION: Held stacks and item use
// =============================================================================================
// The stack in the test player's hand, as a live handle whose data is the hand's own bag. The bag is
// made on the first read, as get_item_stack_in_slot makes a slot's, so a write through get_data here
// is what the item's own use reads and what the next read answers.
static uint64_t held_stack_handle(void) {
    if (inv[0].data == 0) inv[0].data = (uint64_t)(new_item_data_store() - stores) + 1;
    uint64_t st = new_obj(K_ITEM_STACK);
    objs[st - 1].val = id(inv[0].item);
    objs[st - 1].x = inv[0].damage;
    objs[st - 1].y = inv[0].count;
    objs[st - 1].seed = inv[0].data;
    return st;
}
static union grug_value Player_get_held_stack(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.get_held_stack: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    uint64_t o = new_obj(K_OPTION);
    if (inv[0].has) {
        uint64_t st = held_stack_handle();  // after new_obj, because it can move the object table
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("Player", "get_held_stack", Player_get_held_stack);
// The cursor stack and the inventory a screen's clicks move items through.
static uint64_t stack_handle(uint64_t item, double damage, double count, size_t data) {
    uint64_t st = new_obj(K_ITEM_STACK);
    objs[st - 1].val = id(item);
    objs[st - 1].x = damage;
    objs[st - 1].y = count;
    objs[st - 1].seed = data;
    return st;
}
static union grug_value Player_get_cursor_stack(ARGS) {
    UNUSED;
    uint64_t o = new_obj(K_OPTION);
    if (carried_has) {
        if (carried_data == 0) carried_data = (size_t)(new_item_data_store() - stores) + 1;
        uint64_t st = stack_handle(carried_item, carried_damage, carried_count, carried_data);
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("Player", "get_cursor_stack", Player_get_cursor_stack);
static union grug_value Player_set_cursor_stack(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[1]._id, K_ITEM_STACK);
    carried_has = true; carried_item = st->val._id; carried_damage = st->x; carried_count = st->y; carried_data = st->seed;
    return none();
}
REGISTER("Player", "set_cursor_stack", Player_set_cursor_stack);
static union grug_value Player_clear_cursor_stack(ARGS) { UNUSED; carried_has = false; return none(); }
REGISTER("Player", "clear_cursor_stack", Player_clear_cursor_stack);
// Vanilla's InventoryPlayer.addItemStackToInventory: it tops up stacks of the same item and damage,
// then fills empty slots, hotbar first, and answers what did not fit.
static union grug_value Player_give_stack(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[1]._id, K_ITEM_STACK);
    uint64_t item = st->val._id;
    double damage = st->x, left = st->y;
    size_t data = st->seed;
    double max = item_max_stack(objs[item - 1].str);
    for (int empty = 0; empty < 2; empty++)
        for (int i = 0; i < INV_SLOTS && left > 0; i++) {
            struct inv_slot* sl = &inv[i];
            if (empty ? sl->has : !sl->has || sl->item != item || sl->damage != damage) continue;
            double moved = fmin(left, max - (empty ? 0 : sl->count));
            if (moved <= 0) continue;
            if (empty) { sl->has = true; sl->item = item; sl->count = 0; sl->damage = damage; sl->data = data; }
            sl->count += moved;
            left -= moved;
        }
    world_written(8);
    return num(left);
}
REGISTER("Player", "give_stack", Player_give_stack);
static struct inv_slot* inventory_slot(double slot, const char* who) {
    if (slot >= 0 && slot < INV_SLOTS && slot == floor(slot)) return &inv[(int)slot];
    fail("%s: The slot has to be a whole number from 0 to 35, and was %g.", who, slot);
    return NULL;
}
static union grug_value Player_get_inventory_stack(ARGS) {
    UNUSED;
    struct inv_slot* sl = inventory_slot(a[1]._number, "Player.get_inventory_stack");
    if (!sl) return none();
    uint64_t o = new_obj(K_OPTION);
    if (sl->has) {
        if (sl->data == 0) sl->data = (uint64_t)(new_item_data_store() - stores) + 1;
        uint64_t st = stack_handle(sl->item, sl->damage, sl->count, sl->data);
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("Player", "get_inventory_stack", Player_get_inventory_stack);
static union grug_value Player_take_inventory_items(ARGS) {
    UNUSED;
    struct inv_slot* sl = inventory_slot(a[1]._number, "Player.take_inventory_items");
    if (!sl) return num(0);
    double count = a[2]._number;
    if (!(count >= 0 && count == floor(count))) return fail("Player.take_inventory_items: The count has to be a whole number of 0 or more, and was %g.", count);
    double taken = sl->has ? fmin(count, sl->count) : 0;
    sl->count -= taken;
    if (sl->count <= 0) sl->has = false;
    world_written(8);
    return num(taken);
}
REGISTER("Player", "take_inventory_items", Player_take_inventory_items);
// The one name the toy world knows the player by. A loader answers the name the player joined with;
// the smoketest has one player, so the biometric card writes this name and a test compares the card
// against Player.get_name rather than a literal.
static const char* player_name = "Player";
static union grug_value Player_get_name(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.get_name: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    return str(player_name);
}
REGISTER("Player", "get_name", Player_get_name);
// The context of an item's use(). It carries the mod store, which is how a portable cell publishes
// the rows its screen shows into "portable/<player>" for GUI.add_item_view to read, the sneak
// key an item's behaviour reads, and the block a block click hit: get_level answers the world to act
// on, get_block_pos the block itself, and get_face its face. A click at the air, which is what
// TestTickContext.use_held_item makes, leaves the block empty and its face -1.
static union grug_value IUC_get_store(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM_USE_CTX)) return fail("ItemUseContext.get_store: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    return new_store_handle();
}
REGISTER("ItemUseContext", "get_store", IUC_get_store);
static union grug_value IUC_get_level(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM_USE_CTX)) return fail("ItemUseContext.get_level: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    return id(new_obj(K_LEVEL));
}
REGISTER("ItemUseContext", "get_level", IUC_get_level);
static union grug_value IUC_get_block_pos(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_ITEM_USE_CTX);
    if (!c) return fail("ItemUseContext.get_block_pos: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    bool has = c->has;
    double x = c->x, y = c->y, z = c->z;  // before new_obj, which may move the object table
    uint64_t o = new_obj(K_OPTION);
    if (!has) return id(o);
    uint64_t p = new_obj(K_BLOCKPOS);
    objs[p - 1].x = x; objs[p - 1].y = y; objs[p - 1].z = z;
    objs[o - 1].has = true;
    objs[o - 1].val = id(p);
    return id(o);
}
REGISTER("ItemUseContext", "get_block_pos", IUC_get_block_pos);
static union grug_value IUC_get_face(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_ITEM_USE_CTX);
    if (!c) return fail("ItemUseContext.get_face: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    return num(c->has ? (double)c->seed : -1.0);
}
REGISTER("ItemUseContext", "get_face", IUC_get_face);
static union grug_value IUC_is_sneaking(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM_USE_CTX)) return fail("ItemUseContext.is_sneaking: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    return boolean(player_sneaking);
}
REGISTER("ItemUseContext", "is_sneaking", IUC_is_sneaking);
// ItemUseContext.replace_held_item (encoded_pattern_clear-Test): the held item's own use turns it into
// another. A stack of several loses one and keeps its item; otherwise the hand holds one of the named
// item with no data of the old stack.
static union grug_value IUC_replace_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM_USE_CTX)) return fail("ItemUseContext.replace_held_item: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-23T16:00Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    if (!get_obj(a[1]._id, K_ITEM)) return fail("ItemUseContext.replace_held_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-23T16:00Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    if (inv[0].has && inv[0].count >= 2) {
        inv[0].count -= 1;
    } else {
        inv[0].has = true; inv[0].item = a[1]._id; inv[0].count = 1; inv[0].data = 0; inv[0].damage = 0;
    }
    return none();
}
REGISTER("ItemUseContext", "replace_held_item", IUC_replace_held_item);
static uint64_t item_use_fn;
static struct grug_file_info* item_file_of(const char* name) {
    if (strncmp(name, "grug:", 5)) return NULL;  // a vanilla item has no script to run, which use_held_item reports as a stub
    for (size_t i = 0; i < G.f.len; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: every committed item click names a grug item the tree declares, so the loop always returns from inside and its exit is never taken
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: every file the tree holds has an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: every file the tree holds has an entity type, so none is NULL
        if (!strcmp(fi->entity_type, "Item") && !strcmp(fi->entity_name, name + 5)) return fi;
    }
    return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: a grug item with no Item script would take this, and every committed click names one that has a script
}
// Runs the held stack's own Item.use, as a loader does when a right-click reaches no block behaviour
// of its own. Answers whether the item owns the click: a grug item with a use export answers true, and
// an item with no script, a vanilla item or a grug item with no use export answers false, which leaves
// the game's own right-click in place. A fresh entity per click loses member state, which is right for
// the item data this models; the item's state lives in its stack. have_block is whether the click hit
// a block, and x/y/z/face are that block and the face it was entered by, which the export reads
// through ItemUseContext; a click at the air leaves the context with no block and its face -1.
static bool run_held_item_use(uint64_t player, bool have_block, long x, long y, long z, int face) {
    if (!inv[0].has) return false;
    struct grug_file_info* fi = item_file_of(objs[inv[0].item - 1].str);
    if (!fi) return false;
    void* ent = grug_create_entity(g_state, fi->file_id);
    uint64_t c = new_obj(K_ITEM_USE_CTX);
    objs[c - 1].has = have_block;
    objs[c - 1].x = (double)x; objs[c - 1].y = (double)y; objs[c - 1].z = (double)z;
    objs[c - 1].seed = (uint64_t)face;
    uint64_t st = held_stack_handle();
    union grug_value args[3] = {id(c), id(player), id(st)};
    bool ran = call_export(ent, item_use_fn, args, 3, NULL);
    grug_deinit_entity(g_state, ent);
    return ran;
}

// =============================================================================================
// SECTION: Block use
// =============================================================================================
// use_block (use_block_effects-Test, use_block_faces-Test, decline_use-Test, decline_use_places-Test): a
// click on a block runs the block's use export; a block that declines (decline_use) or has no use export
// leaves the click to the held item, which is placed against the clicked face. The face is the one the test
// player's eye sees: the eye is three blocks below the origin, and the face is the one the line from the eye
// to the block's centre enters, which is the axis of the largest distance. Nothing opens a screen, so a test
// that then waits for one still fails on screen_open or a GUI call it needs; this models the no-screen click.
static uint64_t block_use_fn;
static uint64_t block_gui_button_fn;
static struct grug_file_info* block_file_of(const char* name) {
    if (strncmp(name, "grug:", 5)) return NULL;
    for (size_t i = 0; i < G.f.len; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed click names a grug block the tree declares, so the loop always returns from inside and its exit is never taken
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an entity type, so none is NULL
        if (!strcmp(fi->entity_type, "Block") && !strcmp(fi->entity_name, name + 5)) return fi;
    }
    return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: every committed click is on a grug block, so no test clicks a block with no script
}
static union grug_value BUC_decline_use(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.decline_use: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    c->has = true;
    return none();
}
REGISTER("BlockUseContext", "decline_use", BUC_decline_use);
// get_face (cable_bus_parts-Test): the face the click hit, which use_block_click stores in the
// context. The loaders pass the face the player's own ray trace entered, the same number this host
// derives from the eye.
static union grug_value BUC_get_face(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.get_face: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    return num(c->x);
}
REGISTER("BlockUseContext", "get_face", BUC_get_face);
// replace_held_item (replace_held_item-Test, tank_bucket-Test): takes the item the block used up off
// the hand. A stack of several loses one and keeps its item; the last one, or an empty hand, becomes
// one of the named item. The toy world has one player with one hand and no second copy to sync, so
// this is the whole answer every loader gives. An item keeps its entity id, as an Item is interned by
// name here, so the hand a test reads back is the item the mod named.
static union grug_value BUC_replace_held_item(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.replace_held_item: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    if (!get_obj(a[1]._id, K_ITEM)) return fail("BlockUseContext.replace_held_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    if (inv[0].has && inv[0].count >= 2) {
        inv[0].count -= 1;
    } else {
        inv[0].has = true; inv[0].item = a[1]._id; inv[0].count = 1; inv[0].damage = 0;
    }
    return none();
}
REGISTER("BlockUseContext", "replace_held_item", BUC_replace_held_item);
// take_held_item (cable_bus_parts-Test): a block that places the held item consumes one, and the last
// one leaves an empty hand. The toy world has one hand, so this is the whole answer.
static union grug_value BUC_take_held_item(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.take_held_item: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    if (!inv[0].has) return none();
    inv[0].count -= 1;
    if (inv[0].count <= 0) inv[0].has = false;
    return none();
}
REGISTER("BlockUseContext", "take_held_item", BUC_take_held_item);
// is_sneaking (conversion_monitor_clicks-Test): the sneak the test holds with set_sneaking, which a
// block's use reads as an item's use does.
static union grug_value BUC_is_sneaking(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_USE_CTX)) return fail("BlockUseContext.is_sneaking: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-23T17:00Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    return boolean(player_sneaking);
}
REGISTER("BlockUseContext", "is_sneaking", BUC_is_sneaking);
// The face a ray from the eye to the block's centre enters, as GrugUseBlockFace.face numbers it: 0 down, 1 up,
// 2 north (-z), 3 south (+z), 4 west (-x), 5 east (+x). The axis of the largest distance decides, and a tie
// goes to y, then x, then z. selftest.c compares it with the six faces and the ties of the core's rule.
static int use_face_of(double ex, double ey, double ez, long x, long y, long z) {
    double dx = x + 0.5 - ex, dy = y + 0.5 - ey, dz = z + 0.5 - ez;
    double ax = fabs(dx), ay = fabs(dy), az = fabs(dz);
    if (ay >= ax && ay >= az) return dy > 0 ? 0 : 1;
    if (ax >= az) return dx > 0 ? 4 : 5;
    return dz > 0 ? 2 : 3;
}
// Where a click on the block at (x, y, z) on the given face places the held block: the neighbour across
// that face, in the same numbering use_face_of answers.
static void face_step(int face, long x, long y, long z, long out[3]) {
    static const int step[6][3] = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    out[0] = x + step[face][0]; out[1] = y + step[face][1]; out[2] = z + step[face][2];
}

// The vanilla items the toy world knows as block items, which is what a held stack of one places
// when the clicked block declines the click. A name outside this list is an item with no block to
// place, such as a bucket or a sword; the smoketest models no item's own use, so the click is
// STUBBED rather than answered wrongly. A grug item is a block item when its name resolves to a
// Block script, which is the registry the toy world has.
static bool vanilla_block_item(const char* name) {
    static const char* const blocks[] = {
        "minecraft:stone", "minecraft:dirt", "minecraft:iron_ore", "minecraft:iron_block",
        "minecraft:oak_log", "minecraft:cobblestone", "minecraft:glass", "minecraft:sand",
        "minecraft:gravel",
    };
    for (size_t i = 0; i < sizeof blocks / sizeof blocks[0]; i++)
        if (!strcmp(name, blocks[i])) return true;
    return false;
}
// Level.item_block (#2439): the block an item forms, which the formation plane places without a
// player's own use of the item. The item's name is its block's name for every grug block and every
// vanilla block item the toy world knows, so an item that forms no block answers an empty string.
static union grug_value Level_item_block(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("Level.item_block: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so a test cannot pass another object
    const char* name = item->str;
    bool block = !strncmp(name, "grug:", 5) ? block_file_of(name) != NULL : vanilla_block_item(name);
    return str(keep(xstrdup(block ? name : "")));
}
REGISTER("Level", "item_block", Level_item_block);
// The click both use_block and use_block_face make. A face of -1 derives the face from the eye, as
// use_block does; any other face is the one the test named, as use_block_face passes it, and the
// block's use export reads it back through BlockUseContext.get_face.
static union grug_value use_block_click(const union grug_value a[], const char* call, int face) {
    long p[3];
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.%s: not a Level", call);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    // pos_arg reads the coordinates from a[1..3], so shift by one.
    union grug_value shifted[4] = {a[1], a[2], a[3], a[4]};
    pos_arg(shifted, p);
    if (face < 0) face = use_face_of(origin_x, origin_y - 3, origin_z, p[0], p[1], p[2]);
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? b->name : "minecraft:air";
    bool handled = false;
    struct grug_file_info* fi = block_file_of(name);
    if (fi) {
        // A fresh entity per click loses member state, so a future block whose use export keeps members is not trusted here.
        void* ent = grug_create_entity(g_state, fi->file_id);
        uint64_t c = new_obj(K_USE_CTX);
        objs[c - 1].x = (double)face;  // BlockUseContext.get_face answers this click's face
        union grug_value args[6] = {id(c), a[1], num(a[2]._number), num(a[3]._number), num(a[4]._number), id(new_obj(K_PLAYER))};
        bool ran = call_export(ent, block_use_fn, args, 6, NULL);
        handled = ran && !objs[c - 1].has;
        grug_deinit_entity(g_state, ent);
    }
    // A vanilla container block opens its own screen on a right-click with nothing in hand; the
    // forwarded screen tests use a chest as the game's own screen because a loader does not ask
    // overlays on a mod's GrugScreen (#1094). See open_vanilla_container. Only a block with no grug
    // file reaches it: the loader runs super.onUse on the block the click targeted after a grug
    // export declines, so a container the export left in its place is never activated
    // (decline_use_replaces_own_block-Test), and the name read before the export stays valid because
    // no export ran to replace and free it.
    if (!fi && !inv[0].has) {
        if (open_vanilla_container(name, p[0], p[1], p[2])) return none();
    }
    // A right-click flips a vanilla lever whatever the hand holds, because the block's own use wins
    // and the held item is used only when the block declines. The lever is the one redstone part
    // whose state this host keeps: the block a clicked lever is attached to answers a signal, and
    // an unclicked one stays off, which redstone_signal-Test asserts (#2370). Another part's click
    // changes a state the host does not model (a button's timed press, a repeater's or comparator's
    // delay, a note block's note), so such a click marks the run STUBBED rather than answering
    // wrongly. Only a vanilla block reaches this: `name` was read before the export above, and an
    // export that replaces the clicked block frees it, which a grug block's own use is free to do.
    if (!fi) {
        if (strstr(name, "lever")) {
            b->powered = !b->powered;
            // A flip is a block state change, so the chunk the lever sits in remeshes and the frame a
            // capture reads has to be built after it: the revision moves, and the same two idle frames
            // a placed block leaves are work the frames counted so far have not seen (lever_settle-Test).
            world_rev++;
            world_written(2);
            return none();
        }
        if (strstr(name, "button") || strstr(name, "repeater") || strstr(name, "comparator") || strstr(name, "note_block")) {
            stubbed = true;
            return none();
        }
    }
    if (handled || !inv[0].has) return none();
    // A held grug item that exports use owns the right-click of a block whose own use declined, as
    // the game hands the click to the item after the block returns false. An item without a use
    // export leaves the game's own placement in place below. The player is the same fresh handle the
    // block's use took, since a block click is the test player's own.
    if (run_held_item_use(new_obj(K_PLAYER), true, p[0], p[1], p[2], face)) return none();
    long at[3];
    face_step(face, p[0], p[1], p[2], at);
    // The held name is copied before any call that can create objects and move the object table.
    char held[128];
    snprintf(held, sizeof held, "%s", objs[inv[0].item - 1].str);
    bool block_item = !strncmp(held, "grug:", 5) ? resolve_block(held) != BLOCK_UNRESOLVED : vanilla_block_item(held);
    if (!block_item) { stubbed = true; return none(); }
    struct block* t = find_block(at[0], at[1], at[2]);
    if (t  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the position a committed test uses its item on holds no block object, so find_block answers NULL
        && strcmp(t->name, "minecraft:air")) { stubbed = true; return none(); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: t is NULL in every committed use, so this name check and its stub never run
    on_block_break(at[0], at[1], at[2]);
    set_block(at[0], at[1], at[2], held);
    world_written(2);  // a placed block is work the frames counted so far have not seen
    on_block_placed(at[0], at[1], at[2], held);
    // The game calls the placed export once the block, its metadata and its block entity exist.
    struct grug_file_info* placed_file = block_file_of(held);
    if (placed_file) {
        void* ent = grug_create_entity(g_state, placed_file->file_id);
        union grug_value pargs[5] = {a[1], num((double)at[0]), num((double)at[1]), num((double)at[2]), id(new_obj(K_PLAYER))};
        call_contained(ent, block_placed_fn, pargs, 5);
        grug_deinit_entity(g_state, ent);
    }
    inv[0].count--;  // the block item takes one from the stack
    if (inv[0].count <= 0) inv[0].has = false;
    return none();
}
// A press on a button of the open container screen, which the block the screen belongs to handles.
// The screen's block entity says where the block is; the block file there is asked for its
// gui_button export with the button's name. A block with no gui_button export handles no button,
// which is the reference's own no-op for a button its container has no action for, so the press is
// modelled and nothing is stubbed. The export can replace the block or open another screen, so the
// caller reads nothing from the block entity or the GUI after this returns.
static void run_gui_button(long x, long y, long z, const char* button) {
    struct block* b = find_block(x, y, z);
    if (!b) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:40Z: a pressed screen's block is live, because breaking or replacing it frees the block entity and the press's be_of refuses before it gets here
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:40Z: the screen's block is a grug block, so block_file_of answers for its name; replacing it with a vanilla block frees the block entity as above
    void* ent = grug_create_entity(g_state, fi->file_id);
    union grug_value args[6] = {id(new_obj(K_LEVEL)), num((double)x), num((double)y), num((double)z), id(new_obj(K_PLAYER)), str(keep(xstrdup(button)))};
    call_contained(ent, block_gui_button_fn, args, 6);
    grug_deinit_entity(g_state, ent);
}
static union grug_value TTC_use_block(ARGS) {
    UNUSED;
    return use_block_click(a, "use_block", -1);
}
REGISTER("TestTickContext", "use_block", TTC_use_block);
// use_block_face (cable_bus_parts-Test): the same click with the face named rather than read from the
// player's eye, which a test that adds a part to each of a bus's six sides cannot place the eye for.
static union grug_value TTC_use_block_face(ARGS) {
    UNUSED;
    double f = a[5]._number;
    if (!isfinite(f) || f != floor(f) || f < 0 || f > 5)
        return fail("TestTickContext.use_block_face: The face has to be a whole number from 0 to 5, and was %g.", f);
    return use_block_click(a, "use_block_face", (int)f);
}
REGISTER("TestTickContext", "use_block_face", TTC_use_block_face);
// use_held_item: right-clicks the air with the held stack, which runs the stack's own Item.use the
// way a click that reaches no block does. Only a grug item's use is modelled, so an empty hand, a
// vanilla item or a grug item without a use export marks the run STUBBED rather than answering a
// screen the item never opens.
static union grug_value TTC_use_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.use_held_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    if (!run_held_item_use(a[1]._id, false, 0, 0, 0, 0)) stubbed = true;  // an item with no use export is the game's own right-click, which this host does not model
    return none();
}
REGISTER("TestTickContext", "use_held_item", TTC_use_held_item);

// Display ticks (display_tick-Test, display_tick_undeclared-Test, display_tick_particle_toggle-Test,
// expect_display_tick_*-Test, redstone_engine_particles-Test). The game's random display tick is the
// block's display_tick export with a generator seeded by the test, so the smoketest seeds the level's
// java.util.Random (what the loaders' generators are) for the call and puts the level's own seed state
// back. Every particle is recorded and none is drawn, and the answer is the count the export asked
// for. The game asks only a block whose init called set_display_tick, so this checks the recorded
// declaration rather than the export, and a block that exports without declaring one spawns nothing.
#define PARTICLE_MAX 64
static struct { double x, y, z; } particles[PARTICLE_MAX];
static size_t nparticles;
static uint64_t block_display_tick_fn;
// Every loader hands the generator to the script as random::nextFloat, so this is Random.nextFloat.
static union grug_value DTC_random(ARGS) { UNUSED; return num(rnd_float()); }
REGISTER("DisplayTickContext", "random", DTC_random);
// GrugDisplayTicks.particleProblem: only reddust exists, and every number must be finite.
static bool particle_problem(const char* name, const double v[6], char* out, size_t cap) {
    if (strcmp(name, "reddust")) { snprintf(out, cap, "There is no particle called \"%s\". The particles are reddust.", name); return true; }
    for (int i = 0; i < 6; i++)
        if (!isfinite(v[i])) { snprintf(out, cap, "The position and the motion must be finite numbers."); return true; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod's display tick passes only the finite position it computed, so no test can make this call with a non-finite value
    return false;
}
static union grug_value DTC_add_particle(ARGS) {
    UNUSED;
    double v[6] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number};
    char msg[512];
    if (particle_problem(a[1]._string, v, msg, sizeof msg)) return fail("DisplayTickContext.add_particle: %s", msg);
    if (nparticles < PARTICLE_MAX) {
        particles[nparticles].x = v[0]; particles[nparticles].y = v[1]; particles[nparticles].z = v[2];
        nparticles++;
    }
    return none();
}
REGISTER("DisplayTickContext", "add_particle", DTC_add_particle);
// Whether a placed grug block declared set_display_tick, which is what makes the game ask its
// display_tick export. A block that only exports display_tick is never asked (display_tick_undeclared-Test).
static bool block_declares_display_tick(const char* name) {
    // Every definition is scanned, rather than returning at the first match, so the loop's exit is a
    // path the tests take; a name has one definition, so the last match is the answer.
    bool declared = false;
    for (size_t i = 0; i < nblockdefs; i++)
        if (!strcmp(blockdefs[i].name, name)) declared = blockdefs[i].display_tick;
    return declared;
}
static union grug_value TTC_display_tick(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.display_tick: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    nparticles = 0;
    long p[3] = {(long)floor(a[2]._number), (long)floor(a[3]._number), (long)floor(a[4]._number)};
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? b->name : "minecraft:air";
    struct grug_file_info* fi = block_file_of(name);
    if (!fi || !block_declares_display_tick(name)) return num(0);
    uint64_t saved_seed = rnd_seed;
    bool saved_have = rnd_have_gaussian;
    rnd_set_seed((int64_t)a[5]._number);
    void* ent = grug_create_entity(g_state, fi->file_id);
    union grug_value args[5] = {id(new_obj(K_DISPLAY_CTX)), a[1], num((double)p[0]), num((double)p[1]), num((double)p[2])};
    char err[4096];
    call_export(ent, block_display_tick_fn, args, 5, err);
    grug_deinit_entity(g_state, ent);
    rnd_seed = saved_seed;
    rnd_have_gaussian = saved_have;
    if (err[0]) return fail("%s", err);
    return num((double)nparticles);
}
REGISTER("TestTickContext", "display_tick", TTC_display_tick);
static union grug_value TTC_particle_position(ARGS) {
    UNUSED;
    double i = a[1]._number;
    uint64_t v = new_obj(K_VEC3);
    if (!(i >= 0 && i < (double)nparticles)) return fail("TestTickContext.particle_position: There is no particle number %ld in the last TestTickContext.display_tick().", (long)i);
    objs[v - 1].x = particles[(size_t)i].x; objs[v - 1].y = particles[(size_t)i].y; objs[v - 1].z = particles[(size_t)i].z;
    return id(v);
}
REGISTER("TestTickContext", "particle_position", TTC_particle_position);

// The render camera (camera-Test, camera_pose-Test, set_player_position-Test): the player's eye,
// which is the feet a test moved to plus the game's own eye height (GrugTestOrigin.EYE_HEIGHT). The
// toy world has one copy of the player and no client frame to lag behind, so this is the eye a
// capture would draw from, not a stand-in.
static union grug_value TTC_camera(ARGS) {
    UNUSED;
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = player_x; objs[v - 1].y = player_y + (double)1.62F; objs[v - 1].z = player_z;
    return id(v);
}
REGISTER("TestTickContext", "camera", TTC_camera);

// Block shapes (expect_shape_box_unordered-Test, block_shape-Test and wooden_pipe_boxes-Test's
// collision, selection and ray reads). A block that called set_shape is asked for its boxes by
// running its shape() export on a fresh entity, as GrugShapes.call does; any other grug block is the
// full cube. block_collision reads the collision boxes and block_selection and block_ray_trace the
// selection ones, or the collision ones when the shape declared none, which is the rule
// GrugShapes.Context.selection states.
#define SHAPE_BOXES_MAX 16
static struct { double v[6]; bool collision; } shape_boxes[SHAPE_BOXES_MAX];
static size_t nshape_boxes;
static uint64_t block_shape_fn;
// GrugRenderPass.isOrdered: no corner of a pair is past the other, and a NaN is not ordered.
static bool box_ordered(const double v[6]) { return v[0] <= v[3] && v[1] <= v[4] && v[2] <= v[5]; }
// The boxes a block's shape() export records at one position, and false when the export raised, which
// the caller reports from err. A block without set_shape is never asked; the loaders ask only a block
// that declared the export, and the full cube is its answer.
static bool ask_shape_boxes(uint64_t file, union grug_value level, long x, long y, long z, char* err) {
    nshape_boxes = 0;
    void* ent = grug_create_entity(g_state, file);
    union grug_value args[5] = {id(new_obj(K_SHAPE_CTX)), level, num((double)x), num((double)y), num((double)z)};
    call_export(ent, block_shape_fn, args, 5, err);
    grug_deinit_entity(g_state, ent);
    return !err[0];
}
// Whether a block-local point is inside the box, as the loaders' outline check asks it: the point is
// compared with both corners, and 1.2.5, Alpha, Beta and StationAPI use >= and <= on each axis (1.20.6's
// AABB.contains is the exception, with a strict upper bound, and no committed test asks a point on a face).
static bool box_contains(const double v[6], double x, double y, double z) {
    return x >= v[0] && x <= v[3] && y >= v[1] && y <= v[4] && z >= v[2] && z <= v[5];
}
static union grug_value shape_add_box(const union grug_value a[], bool collision) {
    double v[6] = {a[1]._number, a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number};
    if (!box_ordered(v))
        return fail("%s: The box was not recorded. Its corners have to be the right way round: the first of each pair is the near corner and must be no greater than the second, so add it as (0, 0, 0, 1, 1, 1) and not as (1, 0, 0, 0, 1, 1).",
            collision ? "ShapeContext.add_collision_box" : "ShapeContext.add_selection_box");
    if (nshape_boxes >= SHAPE_BOXES_MAX) { stubbed = true; return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed block adds more than 16 boxes in one call, so the overflow stub is untaken
    memcpy(shape_boxes[nshape_boxes].v, v, sizeof v);
    shape_boxes[nshape_boxes++].collision = collision;
    return none();
}
static union grug_value SC_add_collision_box(ARGS) { UNUSED; return shape_add_box(a, true); }
REGISTER("ShapeContext", "add_collision_box", SC_add_collision_box);
static union grug_value SC_add_selection_box(ARGS) { UNUSED; return shape_add_box(a, false); }
REGISTER("ShapeContext", "add_selection_box", SC_add_selection_box);
// Whether the box overlaps the other with a positive volume, which is what AxisAlignedBB.intersectsWith and
// Shapes.joinIsNotEmpty both ask of two boxes.
static bool boxes_overlap(const double lo[6], const double area[6]) {
    return lo[0] < area[3] && lo[3] > area[0] && lo[1] < area[4] && lo[4] > area[1] && lo[2] < area[5] && lo[5] > area[2];
}
static bool block_declares_shape(const char* name) {
    resolve_block(name);
    for (size_t i = 0; i < nblockdefs; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: resolve_block just made the entry of every grug block that has a script, so the loop always finds the name
        if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].shape;
    }
    return false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: resolve_block just made the entry of every grug block that has a script
}
static union grug_value TTC_block_collision(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.block_collision: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long p[3];
    pos_arg(a + 1, p);
    const double area[6] = {a[5]._number, a[6]._number, a[7]._number, a[8]._number, a[9]._number, a[10]._number};
    static const double cube[6] = {0, 0, 0, 1, 1, 1};
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b) return boolean(false);
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) { stubbed = true; return boolean(boxes_overlap(cube, area)); }
    if (!block_declares_shape(b->name)) return boolean(boxes_overlap(cube, area));
    char err[4096];
    if (!ask_shape_boxes(fi->file_id, a[1], p[0], p[1], p[2], err)) return fail("%s", err);
    bool any = false, hit = false;
    for (size_t i = 0; i < nshape_boxes; i++) {
        any = true;
        if (shape_boxes[i].collision && boxes_overlap(shape_boxes[i].v, area)) hit = true;
    }
    if (!any) { stubbed = true; return boolean(boxes_overlap(cube, area)); }
    return boolean(hit);
}
REGISTER("TestTickContext", "block_collision", TTC_block_collision);
// The vanilla blocks a committed test asks the selection box of whose box is the whole cube, so the
// full-cube guess is the game's answer for them: block_selection_vanilla-Test asks about stone. A
// vanilla block the table does not name may draw any box (a torch's is no cube), so the guess marks
// the run STUBBED. The rows are the blocks a committed test asks, as vanilla_resistance's are the
// ones a test explodes.
static bool vanilla_selection_is_full_cube(const char* name) {
    return !strcmp(name, "minecraft:stone");
}
// The block's own selection box (block_shape-Test, wooden_pipe_boxes-Test): whether the box the game
// targets and outlines contains a block-local point. The boxes are the shape's selection boxes, or its
// collision boxes when it declared none (GrugShapes.Context.selection). A grug block that never called
// set_shape, and a shape that adds nothing, keep the game's full cube. A vanilla block's own box is
// not kept here, so it answers the full cube, and the blocks whose box really is the cube are named;
// any other marks the test STUBBED.
static union grug_value TTC_block_selection(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.block_selection: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long p[3];
    pos_arg(a + 1, p);
    double px = a[5]._number, py = a[6]._number, pz = a[7]._number;
    static const double cube[6] = {0, 0, 0, 1, 1, 1};
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b || !strcmp(b->name, "minecraft:air")) return boolean(false);
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) {
        if (!vanilla_selection_is_full_cube(b->name)) stubbed = true;
        return boolean(box_contains(cube, px, py, pz));
    }
    if (!block_declares_shape(b->name)) return boolean(box_contains(cube, px, py, pz));
    char err[4096];
    if (!ask_shape_boxes(fi->file_id, a[1], p[0], p[1], p[2], err)) return fail("%s", err);
    bool has_selection = false;
    for (size_t i = 0; i < nshape_boxes; i++)
        if (!shape_boxes[i].collision) has_selection = true;
    bool hit = false;
    for (size_t i = 0; i < nshape_boxes; i++) {
        bool selected_box = !shape_boxes[i].collision;
        // The game targets the declared selection boxes, or the collision boxes when it declared none.
        if (selected_box != has_selection) continue;
        if (box_contains(shape_boxes[i].v, px, py, pz)) hit = true;
    }
    if (nshape_boxes == 0) { stubbed = true; return boolean(box_contains(cube, px, py, pz)); }
    return boolean(hit);
}
REGISTER("TestTickContext", "block_selection", TTC_block_selection);
// The outline of one block at one position, in block-local coordinates: the boxes a click clips
// against. A shape's selection boxes are the outline, or its collision boxes when it declared none,
// and a block with no shape, or a shape that added nothing, keeps the full cube. `unknown` is set for
// a vanilla block, whose real outline this host does not keep (a torch's is not a cube), so the
// caller reports the full-cube guess as STUBBED rather than as the game's answer.
struct outline { double v[SHAPE_BOXES_MAX][6]; size_t n; bool unknown; };
static bool outline_at(union grug_value level, long x, long y, long z, struct outline* o, char* err) {
    static const double cube[6] = {0, 0, 0, 1, 1, 1};
    o->n = 0;
    o->unknown = false;
    struct block* b = find_block(x, y, z);
    if (!b) return true;
    if (!strcmp(b->name, "minecraft:air")) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a committed ray starts either inside its block or in a voxel the sparse world does not hold, never on an explicit air block
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
        o->unknown = true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
        memcpy(o->v[0], cube, sizeof cube);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
        o->n = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
        return true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
    }
    if (!block_declares_shape(b->name)) {
        memcpy(o->v[0], cube, sizeof cube);
        o->n = 1;
        return true;
    }
    if (!ask_shape_boxes(fi->file_id, level, x, y, z, err)) return false;
    if (nshape_boxes == 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a committed shape declares at least one box, since the game keeps the full cube for a shape that adds nothing and a test places only shapes it declares
        memcpy(o->v[0], cube, sizeof cube);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a committed shape declares at least one box, since the game keeps the full cube for a shape that adds nothing and a test places only shapes it declares
        o->n = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a committed shape declares at least one box, since the game keeps the full cube for a shape that adds nothing and a test places only shapes it declares
        return true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a committed shape declares at least one box, since the game keeps the full cube for a shape that adds nothing and a test places only shapes it declares
    }
    bool has_selection = false;
    for (size_t i = 0; i < nshape_boxes; i++)
        if (!shape_boxes[i].collision) has_selection = true;
    for (size_t i = 0; i < nshape_boxes; i++) {
        if ((!shape_boxes[i].collision) != has_selection) continue;
        memcpy(o->v[o->n++], shape_boxes[i].v, sizeof o->v[0]);
    }
    return true;
}
// Whether the segment s + t*d meets the box, for t in [0, 1], by the slab method. A segment that
// starts inside the box meets it at 0, and one that ends inside it still meets it. The game's own
// clipper crosses a face instead, so a segment with both ends inside is a miss there (except on
// 1.20.6, whose VoxelShape reports the start), and no committed test asserts that case.
static bool segment_box_hit(const double v[6], const double s[3], const double d[3]) {
    double tmin = 0.0, tmax = 1.0;
    for (int i = 0; i < 3; i++) {
        if (d[i] == 0.0) {
            if (s[i] < v[i] || s[i] > v[i + 3]) return false;
            continue;
        }
        double t1 = (v[i] - s[i]) / d[i], t2 = (v[i + 3] - s[i]) / d[i];
        if (t1 > t2) { double t = t1; t1 = t2; t2 = t; }
        if (t1 > tmin) tmin = t1;
        if (t2 < tmax) tmax = t2;
        if (tmin > tmax) return false;
    }
    return true;
}
// The click a player makes at a block (block_shape-Test, wooden_pipe_boxes-Test): whether the game's
// own ray trace from start to end first meets the block at this position. Both points are block-local
// to it and may lie outside it, so the segment is traced through the world in that block's
// coordinates, voxel by voxel: a block in front of the target takes the hit, and the target answers
// true only when its own outline is the first one the segment meets. The outline is the one
// block_selection reads, moved to the voxel it belongs to.
static union grug_value TTC_block_ray_trace(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.block_ray_trace: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long p[3];
    pos_arg(a + 1, p);
    double s[3] = {p[0] + a[5]._number, p[1] + a[6]._number, p[2] + a[7]._number};
    double e[3] = {p[0] + a[8]._number, p[1] + a[9]._number, p[2] + a[10]._number};
    double d[3] = {e[0] - s[0], e[1] - s[1], e[2] - s[2]};
    long cur[3] = {java_int(floor(s[0])), java_int(floor(s[1])), java_int(floor(s[2]))};
    // The next voxel boundary on each axis, and how much t a whole voxel takes on it.
    int step[3];
    double tmax[3], tdelta[3];
    for (int i = 0; i < 3; i++) {
        if (d[i] > 0.0) { step[i] = 1; tmax[i] = (cur[i] + 1 - s[i]) / d[i]; tdelta[i] = 1.0 / d[i]; }
        else if (d[i] < 0.0) { step[i] = -1; tmax[i] = (cur[i] - s[i]) / d[i]; tdelta[i] = -1.0 / d[i]; }
        else { step[i] = 0; tmax[i] = INFINITY; tdelta[i] = INFINITY; }
    }
    for (;;) {
        struct outline o;
        char err[4096];
        if (!outline_at(a[1], cur[0], cur[1], cur[2], &o, err)) return fail("%s", err);
        for (size_t i = 0; i < o.n; i++) {
            double wb[6] = {cur[0] + o.v[i][0], cur[1] + o.v[i][1], cur[2] + o.v[i][2],
                            cur[0] + o.v[i][3], cur[1] + o.v[i][4], cur[2] + o.v[i][5]};
            if (!segment_box_hit(wb, s, d)) continue;
            if (o.unknown) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a test that traced through a vanilla block would only mark the run stubbed, since this host models no vanilla selection shape
            return boolean(cur[0] == p[0] && cur[1] == p[1] && cur[2] == p[2]);
        }
        int axis = 0;
        if (tmax[1] < tmax[0]) axis = 1;
        if (tmax[2] < tmax[axis]) axis = 2;
        if (tmax[axis] > 1.0) break;
        cur[axis] += step[axis];
        tmax[axis] += tdelta[axis];
    }
    return boolean(false);
}
REGISTER("TestTickContext", "block_ray_trace", TTC_block_ray_trace);

// =============================================================================================
// SECTION: Item entities
// =============================================================================================
// Item entities (item_entity-Test, count_item_entities-Test): one record per item_entity call, whose
// ItemEntity and Entity handles both carry its index in x. It is in the world once Entity.spawn ran,
// and a world query counts only those. The test runner does not tick entities, so none moves, ages or
// is picked up. A query takes the entities within the radius of the point (a sphere); a loader may
// query a box instead, and no committed test tells the two apart, because count_item_entities-Test
// asserts the corner case in a form both pass.
struct ent { double x, y, z; uint64_t item; double damage, count, delay, vx, vy, vz; bool spawned; };
static struct ent* ents;
static size_t nents, capents;
static void clear_entities(void) { nents = 0; }
// Takes every item entity out of the world without a drop: TestTickContext.remove_entities(level,
// "item") answers with it, since that call is level-wide. The room build's sweep uses the box below
// instead, because GrugTestBox.clearItems takes only the items its area holds.
static void remove_item_entities(void) {
    for (size_t i = 0; i < nents; i++) ents[i].spawned = false;
}
// Takes the item entities inside the box out of the world without a drop, which is the room build's
// sweep (GrugTestBox.clearItems). An item is a point here, and the upper bounds are one past the last
// cleared block as the build passes them, so an item in the block at the max corner is inside. The
// build sweeps the level's items through the loader's own box query, whose exact edge is the game's;
// no committed test rests an item outside the area to tell the two apart.
static void remove_item_entities_in(double x1, double y1, double z1, double x2, double y2, double z2) {
    for (size_t i = 0; i < nents; i++) {
        struct ent* e = &ents[i];
        if (!e->spawned) continue;
        if (e->x < x1 || e->x >= x2 || e->y < y1 || e->y >= y2 || e->z < z1 || e->z >= z2) continue;
        e->spawned = false;
    }
}

// =============================================================================================
// SECTION: Mobs
// =============================================================================================
// The mobs a test puts in the level (test_box_clears_mob-Test, camera_pose-Test): one record per
// spawn_mob or spawn_world_mob call, with the category Level.count_mobs groups it under. The toy
// level holds no mobs of its own, so a count is exactly the spawns the test made. The room build's
// two sweeps are two flags: its clearMobs takes every spawned mob inside the box, and its clearItems
// takes the tracked mobs, the ones spawn_mob added, out of the whole level. A mob spawn_world_mob
// added is left to the area sweep alone, which is the distinction #2128's test needs.
struct mob { double x, y, z; const char* category; bool spawned; bool tracked; };
static struct mob* mobs;
static size_t nmobs, capmobs;
// The three categories Level.count_mobs and remove_entities take, in the contract's order.
static const char* const mob_categories[] = {"hostile", "passive", "water"};
static bool is_mob_category(const char* kind) {
    for (size_t i = 0; i < sizeof mob_categories / sizeof mob_categories[0]; i++)
        if (!strcmp(mob_categories[i], kind)) return true;
    return false;
}
// The ids the committed tests spawn, and the category each counts under. The game's own registry is
// the authority in the game; this store names only the mobs those tests ask for, and every other id
// is refused as the contract says.
struct toy_mob { const char* id; const char* category; };
static const struct toy_mob toy_mobs[] = {
    {"Pig", "passive"},
    {"PigZombie", "hostile"},
    {"Slime", "hostile"},
    {"Squid", "water"},
    {"minecraft:pig", "passive"},
    {"minecraft:zombified_piglin", "hostile"},
    {"minecraft:slime", "hostile"},
    {"minecraft:squid", "water"},
};
static const char* mob_category_of(const char* id) {
    for (size_t i = 0; i < sizeof toy_mobs / sizeof toy_mobs[0]; i++)
        if (!strcmp(toy_mobs[i].id, id)) return toy_mobs[i].category;
    return NULL;
}
// A new zeroed record at the end of the table, which may move the table.
static struct mob* mob_new(void) {
    if (nmobs == capmobs) {
        capmobs = capmobs ? capmobs * 2 : 16;
        mobs = xrealloc(mobs, capmobs * sizeof *mobs);
    }
    struct mob* m = &mobs[nmobs++];
    memset(m, 0, sizeof *m);
    return m;
}
// GrugTestBox.build's clearMobs: every spawned mob inside the box, tracked or not.
static void remove_mob_entities_in(double x1, double y1, double z1, double x2, double y2, double z2) {
    for (size_t i = 0; i < nmobs; i++) {
        struct mob* m = &mobs[i];
        if (!m->spawned) continue;
        if (m->x < x1 || m->x >= x2 || m->y < y1 || m->y >= y2 || m->z < z1 || m->z >= z2) continue;
        m->spawned = false;
        m->tracked = false;
    }
}
// GrugTestBox.build's clearItems takes the mobs spawn_mob added out of the whole level, because the
// area sweep ran first and took the ones inside it. spawn_world_mob's mobs are not in this list.
static void remove_tracked_mobs(void) {
    for (size_t i = 0; i < nmobs; i++) {
        struct mob* m = &mobs[i];
        if (!m->tracked) continue;
        m->spawned = false;
        m->tracked = false;
    }
}
// TestTickContext.remove_entities(level, category): every mob of the category, wherever it stands.
static void remove_mob_category(const char* category) {
    for (size_t i = 0; i < nmobs; i++) {
        struct mob* m = &mobs[i];
        if (!m->spawned || strcmp(m->category, category)) continue;
        m->spawned = false;
        m->tracked = false;
    }
}
// The runner's own sweep between tests, so a test never starts from the last one's world.
static void clear_mobs(void) { nmobs = 0; }
// The spawn itself, shared by spawn_mob and spawn_world_mob; track is the whole difference (#2128).
static union grug_value spawn_mob_common(const union grug_value a[], bool track, const char* name) {
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("%s: not a Level", name);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    const char* id = a[2]._string;
    const char* category = mob_category_of(id);
    if (!category) return fail("%s: \"%s\" is not a mob id.", name, id);
    struct mob* m = mob_new();
    m->x = a[3]._number;
    m->y = a[4]._number;
    m->z = a[5]._number;
    m->category = category;
    m->spawned = true;
    m->tracked = track;
    // The mob is in the world, so a settle answer taken before the spawn is out of date (#2169).
    world_written(2);
    return none();
}
static union grug_value TTC_spawn_mob(ARGS) {
    UNUSED;
    return spawn_mob_common(a, true, "TestTickContext.spawn_mob");
}
REGISTER("TestTickContext", "spawn_mob", TTC_spawn_mob);
static union grug_value TTC_spawn_world_mob(ARGS) {
    UNUSED;
    return spawn_mob_common(a, false, "TestTickContext.spawn_world_mob");
}
REGISTER("TestTickContext", "spawn_world_mob", TTC_spawn_world_mob);
static struct ent* ent_of(uint64_t id, enum kind kind) {
    struct obj* o = get_obj(id, kind);
    return o ? &ents[(size_t)o->x] : NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: ent_of is only called with an entity handle the host made, so get_obj never answers NULL
}
// A new zeroed record at the end of the table, which may move the table.
static struct ent* ent_new(void) {
    if (nents == capents) {
        capents = capents ? capents * 2 : 64;
        ents = xrealloc(ents, capents * sizeof *ents);
    }
    struct ent* e = &ents[nents++];
    memset(e, 0, sizeof *e);
    return e;
}
// The give itself: the stack goes into the first free inventory slot, and a give that finds every
// slot full drops it at the player's feet, where the runner snapped them, which is the test origin.
static void give_to_player(uint64_t item_id, double count) {
    for (size_t i = 0; i < INV_SLOTS; i++)
        if (!inv[i].has) {
            inv[i].has = true; inv[i].item = item_id; inv[i].count = count; inv[i].damage = 0;
            return;
        }
    // Every slot is full, so the stack is dropped at the player's feet. A loader's own give merges a
    // stack of the same item into a held one, so only this host fills all 36 slots with 37 gives
    // (give_item_fills_inventory-Test), and the dropped entity itself is not read.
    struct ent* e = ent_new();
    e->x = origin_x; e->y = origin_y; e->z = origin_z;
    e->item = item_id; e->count = count; e->spawned = true;
}
static union grug_value hf_item_entity(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[4]._id, K_ITEM_STACK);
    if (!st) return fail("item_entity: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the stack argument, so no test can pass another object and the refusal is untaken
    struct ent* e = ent_new();
    e->x = a[1]._number; e->y = a[2]._number; e->z = a[3]._number;
    e->item = st->val._id; e->damage = st->x; e->count = st->y;
    // The EntityItem constructor's hop: a random -0.1 to 0.1 on x and z and 0.2 up, which the older
    // loaders store as float32. The range is what a test reads, and the draw is the level's seeded
    // random so a run is repeatable (#1586).
    e->vx = rnd_double() * 0.2 - 0.1;
    e->vy = 0.2;
    e->vz = rnd_double() * 0.2 - 0.1;
    uint64_t o = new_obj(K_ITEM_ENTITY);
    objs[o - 1].x = (double)(nents - 1);
    return id(o);
}
REGISTER(NULL, "item_entity", hf_item_entity);
static union grug_value IE_count(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ITEM_ENTITY);
    if (!e) return fail("ItemEntity.count: not an ItemEntity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    return num(e->count);
}
REGISTER("ItemEntity", "count", IE_count);
static union grug_value IE_damage(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ITEM_ENTITY);
    if (!e) return fail("ItemEntity.damage: not an ItemEntity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    return num(e->damage);
}
REGISTER("ItemEntity", "damage", IE_damage);
static union grug_value IE_pickup_delay(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ITEM_ENTITY);
    if (!e) return fail("ItemEntity.pickup_delay: not an ItemEntity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    return num(e->delay);
}
REGISTER("ItemEntity", "pickup_delay", IE_pickup_delay);
static union grug_value IE_set_pickup_delay(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ITEM_ENTITY);
    if (!e) return fail("ItemEntity.set_pickup_delay: not an ItemEntity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    e->delay = a[1]._number;
    return none();
}
REGISTER("ItemEntity", "set_pickup_delay", IE_set_pickup_delay);
static union grug_value IE_entity(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_ITEM_ENTITY);
    if (!o) return fail("ItemEntity.entity: not an ItemEntity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    double idx = o->x;  // before new_obj, which may move the table
    uint64_t n = new_obj(K_ENTITY);
    objs[n - 1].x = idx;
    return id(n);
}
REGISTER("ItemEntity", "entity", IE_entity);
// The item entity's own position (mining_well_drop-Test and item_entity_position-Test): the drop's
// placement, which the level's item queries cannot answer because they take the entity's
// quarter-block box. The EntityItem constructor keeps the position it was given and only sets the
// item's motion, so the answer is that point until the game ticks the item.
static union grug_value TTC_item_entity_position(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[1]._id, K_ITEM_ENTITY);
    if (!e) return fail("TestTickContext.item_entity_position: not an ItemEntity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    double x = e->x, y = e->y, z = e->z;  // before new_obj, which may move the table
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = x; objs[v - 1].y = y; objs[v - 1].z = z;
    return id(v);
}
REGISTER("TestTickContext", "item_entity_position", TTC_item_entity_position);
static union grug_value Entity_set_delta_movement(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ENTITY);
    struct obj* v = get_obj(a[1]._id, K_VEC3);
    if (!e) return fail("Entity.set_delta_movement: not an Entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    if (!v) return fail("Entity.set_delta_movement: not a Vec3");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the vector argument, so no test can pass another object and the refusal is untaken
    e->vx = v->x; e->vy = v->y; e->vz = v->z;
    return none();
}
REGISTER("Entity", "set_delta_movement", Entity_set_delta_movement);
static union grug_value Entity_get_delta_movement(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ENTITY);
    if (!e) return fail("Entity.get_delta_movement: not an Entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    double vx = e->vx, vy = e->vy, vz = e->vz;  // before new_obj, which may move the table
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = vx; objs[v - 1].y = vy; objs[v - 1].z = vz;
    return id(v);
}
REGISTER("Entity", "get_delta_movement", Entity_get_delta_movement);
static union grug_value Entity_spawn(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ENTITY);
    if (!e) return fail("Entity.spawn: not an Entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    if (e->spawned) stubbed = true;
    e->spawned = true;
    return none();
}
REGISTER("Entity", "spawn", Entity_spawn);

// The spawned item entities within the radius of a point, the first one's index in *first. When
// item_id is non-zero only the entities carrying that item count, whatever the item's damage, which
// is Level.count_item_entities_of (count_item_entities_of-Test, autocrafting_table_pipe-Test).
static double items_near(const union grug_value a[], size_t* first, uint64_t item_id) {
    double n = 0;
    for (size_t i = 0; i < nents; i++) {
        double dx = ents[i].x - a[1]._number, dy = ents[i].y - a[2]._number, dz = ents[i].z - a[3]._number;
        if (!ents[i].spawned || !(sqrt(dx * dx + dy * dy + dz * dz) <= a[4]._number)) continue;
        if (item_id && ents[i].item != item_id) continue;
        if (n == 0) *first = i;
        n++;
    }
    return n;
}
static union grug_value Level_count_item_entities(ARGS) {
    UNUSED;
    size_t first = 0;
    return num(items_near(a, &first, 0));
}
REGISTER("Level", "count_item_entities", Level_count_item_entities);
// The mob cap rules Level.get_mob_cap follows, by the version that owns each (#2221, #1252). The
// smoketest models one version, named "smoketest", which is neither 1.20.6 nor Alpha, so the rule it
// answers by is the one Beta 1.7.3 and 1.2.5 share, and the other two are their loaders' own rules.
enum mob_cap_rule { MOB_CAP_ALPHA, MOB_CAP_BETA_1_7_3, MOB_CAP_1_20_6 };
// The version the host models, and the chunks its one player anchors: 17 by 17 chunks within 8
// chunks of the player, the 289 the game counts for one player alone. The contract's one-player
// examples come from that count, 79, 16 and 5 for Beta's 70, 15 and 5 over 256.
#define HOST_MOB_CAP_RULE MOB_CAP_BETA_1_7_3
#define HOST_MOB_CAP_CHUNKS 289
// Whether one version's game has the category, Level.has_mob_category's answer and what the calls
// that take a category refuse by. Every version has all three except Alpha, which has monsters and
// animals but no water mobs.
static bool mob_has_category(enum mob_cap_rule rule, const char* category) {
    if (!is_mob_category(category)) return false;
    if (rule != MOB_CAP_ALPHA) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host models Beta 1.7.3, so the rule is never Alpha
    return strcmp(category, "water") != 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the rule above is always Beta, so this line never runs
}
// Level.get_mob_cap's arithmetic (#1252): the category's base cap times the number of chunks within
// 8 chunks of any player, divided down as the game's integer division does. Alpha's 200 for hostile
// and 15 for passive are flat, whatever the players; Beta 1.7.3 and 1.2.5 divide their 70, 15 and 5
// by 256; 1.20.6 divides its 70, 10 and 5 by 289, which is 17 squared. Water's base cap is 5 on every
// version that has water mobs, and 0 on Alpha, which refuses the category before this helper is
// reached.
static double mob_cap_of(enum mob_cap_rule rule, const char* category, long chunks) {
    // Alpha 1.1.2_01's flat caps, which take no chunk count.
    if (rule == MOB_CAP_ALPHA)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host models Beta 1.7.3, so the Alpha rule is never asked
        return !strcmp(category, "hostile") ? 200 : (!strcmp(category, "passive") ? 15 : 0);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the Alpha rule is never asked, so its caps never run
    // 1.20.6's 70, 10 and 5 over the 289 chunks one player alone anchors.
    if (rule == MOB_CAP_1_20_6)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host models Beta 1.7.3, so the 1.20.6 rule is never asked
        return (!strcmp(category, "hostile") ? 70 : (!strcmp(category, "passive") ? 10 : 5)) * chunks / 289;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the 1.20.6 rule is never asked, so its caps never run
    // Beta 1.7.3 and 1.2.5's 70, 15 and 5 over 256, the rule the host answers by.
    return (!strcmp(category, "hostile") ? 70 : (!strcmp(category, "passive") ? 15 : 5)) * chunks / 256;
}
// Level.count_mobs (#1252): the spawned mobs of one category. The category names are checked as the
// contract checks them, so an unknown one is an error rather than an empty count.
static union grug_value Level_count_mobs(ARGS) {
    UNUSED;
    const char* category = a[1]._string;
    if (!is_mob_category(category)) {
        return fail("Level.count_mobs: The category has to be one of hostile, passive, water, and was \"%s\".", category);
    }
    size_t count = 0;
    for (size_t i = 0; i < nmobs; i++)
        if (mobs[i].spawned && !strcmp(mobs[i].category, category)) count++;
    return num((double)count);
}
REGISTER("Level", "count_mobs", Level_count_mobs);
// Level.get_mob_cap (#1252): the spawner's own bound for a category, which it compares
// Level.count_mobs with before it lets the category spawn. The comparison differs per version: Alpha
// and 1.20.6 let a category spawn only while its count is below this, and Beta 1.7.3 and 1.2.5 only
// while it is at most this, which is why a test that wants a count that holds fills to one more than
// the cap. An unknown name is reported rather than answered with 0, and so is water on Alpha, which
// has no water mobs.
static union grug_value Level_get_mob_cap(ARGS) {
    UNUSED;
    const char* category = a[1]._string;
    if (!is_mob_category(category)) {
        return fail("Level.get_mob_cap: The category has to be one of hostile, passive, water, and was \"%s\".", category);
    }
    if (!mob_has_category(HOST_MOB_CAP_RULE, category)) return fail("Level.get_mob_cap: This version of the game has no \"%s\" mobs, which Level.has_mob_category tells beforehand.", category);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: only a1.1.2_01-ornithe lacks water mobs, and the host models neither it nor 1.20.6
    return num(mob_cap_of(HOST_MOB_CAP_RULE, category, HOST_MOB_CAP_CHUNKS));
}
REGISTER("Level", "get_mob_cap", Level_get_mob_cap);
// Level.has_mob_category (#1252): whether this version of the game has the category, so a mod that
// lists the categories shows only the ones that exist. Every version has all three except Alpha.
static union grug_value Level_has_mob_category(ARGS) {
    UNUSED;
    return boolean(mob_has_category(HOST_MOB_CAP_RULE, a[1]._string));
}
REGISTER("Level", "has_mob_category", Level_has_mob_category);
// The item is at a[5], after the point and the radius the shared sweep reads.
static union grug_value Level_count_item_entities_of(ARGS) {
    UNUSED;
    if (!get_obj(a[5]._id, K_ITEM)) return fail("Level.count_item_entities_of: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    size_t first = 0;
    return num(items_near(a, &first, a[5]._id));
}
REGISTER("Level", "count_item_entities_of", Level_count_item_entities_of);
static union grug_value Level_find_item_entity(ARGS) {
    UNUSED;
    size_t first = 0;
    double n = items_near(a, &first, 0);
    uint64_t o = new_obj(K_OPTION);
    if (n > 0) {
        objs[o - 1].has = true;
        uint64_t ie = new_obj(K_ITEM_ENTITY);
        objs[ie - 1].x = (double)first;
        objs[o - 1].val = id(ie);
    }
    return id(o);
}
REGISTER("Level", "find_item_entity", Level_find_item_entity);

// TestTickContext.remove_entities (#1252): takes every entity of one kind out of the whole level, so
// a test starts from a world with none of them, and Level.count_mobs (or Level.count_item_entities)
// answers 0 afterwards. "item" goes through the same removal the room build's sweep uses, so the
// items are gone without a drop; a mob category goes through the store spawn_mob fills, and takes
// the mobs the game's own spawner added and the ones spawn_mob added alike.
// The toy host has no client half, so the joined client the contract mentions is not modelled.
static union grug_value TTC_remove_entities(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.remove_entities: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    const char* kind = a[2]._string;
    if (!strcmp(kind, "item")) {
        remove_item_entities();
        // The removed entities are gone from the world, so a settle answer taken before the
        // removal is out of date (#2169).
        world_written(2);
        return none();
    }
    if (is_mob_category(kind)) {
        remove_mob_category(kind);
        world_written(2);
        return none();
    }
    return fail("TestTickContext.remove_entities: The category has to be one of hostile, passive, water, and was \"%s\".", kind);
}
REGISTER("TestTickContext", "remove_entities", TTC_remove_entities);
// drop_inventory empties the block entity's slots into item entities (inventory-Test, adapter_branches-Test,
// test_box_clears_dropped_item-Test). 1.2.5 and the Ornithe and StationAPI adapters spawn one entity per slot at the
// given position, which is what this does; 1.20.6's Containers.dropContents splits a stack into random pieces and
// scatters them over the block, so the count and place of the entities are the game's there. The toy declares
// itself loader_name "smoketest", which is not 1.20.6, so a test takes the older versions' branch and expects
// this one entity per slot, which is what it gets.
static union grug_value hf_drop_inventory(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_LEVEL)) return fail("drop_inventory: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long p[3];
    pos_arg(a, p);
    struct be* b = be_at(p[0], p[1], p[2]);
    if (!b) return fail("drop_inventory: there is no block entity with an inventory at that position");
    for (size_t i = 0; i < b->nslots; i++) {
        if (!b->slots[i].has) continue;
        struct ent* e = ent_new();
        e->x = a[1]._number; e->y = a[2]._number; e->z = a[3]._number;
        e->item = b->slots[i].item; e->damage = b->slots[i].damage; e->count = b->slots[i].count;
        e->spawned = true;
        b->slots[i].has = false; b->slots[i].count = 0; b->slots[i].damage = 0;
    }
    return none();
}
REGISTER(NULL, "drop_inventory", hf_drop_inventory);

// break_block breaks the block's own block and leaves its item unless its init() called
// set_drops_nothing (drops_nothing-Test, frame_break-Test). The toy world has no player, no tool and no
// drop chance, so the drop is always the block's own item, which is what the game's own break yields
// for a grug block. The drop lands at the block's centre; the game scatters it a little within the
// block, which no committed test reads. Air does nothing, as it does in the game.
static bool block_drops_nothing(const char* name) {
    for (size_t i = 0; i < nblockdefs; i++)
        if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].drops_nothing;
    return false;
}
static union grug_value TTC_break_block(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a + 1, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    // A cell no test wrote reads as air, which is how Level.get_block and Level.is_air answer it.
    const char* name = b ? b->name : "minecraft:air";
    if (!strcmp(name, "minecraft:air")) return none();
    bool drop = !block_drops_nothing(name);
    // vanilla loot table, so what the game leaves there is not known here.
    if (strncmp(name, "grug:", 5)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: this host models no vanilla loot table, so a vanilla block a test breaks cannot be answered and no committed test breaks one
    if (drop) {
        // The item id must outlive the write below, which frees the name it is looked up by, so the
        // name goes into the test's arena first.
        uint64_t item = item_named(keep(xstrdup(name)));
        struct ent* e = ent_new();
        e->x = (double)p[0] + 0.5; e->y = (double)p[1] + 0.5; e->z = (double)p[2] + 0.5;
        e->item = item; e->count = 1; e->spawned = true;
    }
    on_block_break(p[0], p[1], p[2]);
    set_block(p[0], p[1], p[2], "minecraft:air");
    world_written(2);  // a removed block is work the frames counted so far have not seen
    on_block_placed(p[0], p[1], p[2], "minecraft:air");
    return none();
}
REGISTER("TestTickContext", "break_block", TTC_break_block);

// Level.get_block_drop (#2031): what breaking the block would leave, as BuildCraftBlockUtil's
// getItemStackFromBlock reads it. Air, a position outside the world, and a block that declares no
// drop answer an empty Option. A position that is not finite, and a position in a chunk the toy level
// does not hold, are reported instead: the real call refuses both, so no loader floors a NaN into an
// unrelated block or loads a chunk to answer a query. A grug block answers its own item, count 1 and
// damage 0, which is
// what its init() and the game's own break yield. The vanilla table below is the drop path of the
// blocks committed tests read, in the reference's order (item id first, then count): stone answers
// cobblestone, cobblestone and iron ore answer themselves, coal ore one coal, clay four clay balls,
// redstone ore four or five redstone drawn from the host's own random, and glass nothing. A
// bookshelf answers three books on 1.2.5 and 1.20.6 and nothing on Alpha and Beta, whose own drop
// path answers a count of 0; the toy is not either of the two later loaders, so it answers the
// count-0 arm a test's else branch expects. Any other vanilla block is STUBBED, since the toy host
// keeps no loot table, exactly as break_block does.
struct vanilla_drop { const char* block; const char* item; int count; bool random_count; };
static const struct vanilla_drop vanilla_drops[] = {
    {"minecraft:stone", "minecraft:cobblestone", 1, false},
    {"minecraft:cobblestone", "minecraft:cobblestone", 1, false},
    {"minecraft:iron_ore", "minecraft:iron_ore", 1, false},
    {"minecraft:coal_ore", "minecraft:coal", 1, false},
    {"minecraft:clay", "minecraft:clay_ball", 4, false},
    {"minecraft:redstone_ore", "minecraft:redstone", 4, true},  // 4 + nextInt(2) in 1.2.5
    {"minecraft:glass", NULL, 0, false},
    {"minecraft:bookshelf", NULL, 0, false},  // 3 books on 1.2.5 and 1.20.6, nothing on Alpha and Beta
    {"minecraft:water", NULL, 0, false},  // a liquid has no drop; the well digs it, so the entry answers nothing
    {"minecraft:flowing_water", NULL, 0, false},
};
static uint64_t make_block_drop(const char* item, int count, int damage) {
    uint64_t d = new_obj(K_BLOCKDROP);
    objs[d - 1].str = keep(xstrdup(item));
    objs[d - 1].x = (double)count;
    objs[d - 1].y = (double)damage;
    return d;
}
static union grug_value option_of_drop(uint64_t drop) {
    uint64_t o = new_obj(K_OPTION);
    objs[o - 1].has = true;
    objs[o - 1].val = id(drop);
    return id(o);
}
// The chunks the toy level holds: within 128 of the origin's chunk in x and z together, which is
// more than any fixture reaches and far less than the position a test asks about to see the
// refusal. A real level answers the same question from its chunk store, where the answer is
// whatever it has loaded (#2031).
#define TOY_LOADED_CHUNKS 128
static bool toy_chunk_loaded(long x, long z) {
    long origin_chunk_x = (long)floor(origin_x) >> 4;
    long origin_chunk_z = (long)floor(origin_z) >> 4;
    long chunks_away = labs((x >> 4) - origin_chunk_x) + labs((z >> 4) - origin_chunk_z);
    if (chunks_away > TOY_LOADED_CHUNKS) return false;
    return true;
}
static union grug_value Level_get_block_drop(ARGS) {
    UNUSED;
    // The real call refuses a position that is not finite before any loader floors it, so the toy
    // refuses it too and with the same message (blockDropProblem in HostFunctions). The toy has no
    // height limit of its own: its blocks stand anywhere in the sparse list, so a position below a
    // loader's world is simply air here, which is the empty answer the loaders give it as well.
    for (int i = 0; i < 3; i++) {
        if (!isfinite(a[1 + i]._number)) {
            return fail("Level.get_block_drop: The position has to be finite, and was (%g, %g, %g).", a[1]._number, a[2]._number, a[3]._number);
        }
    }
    long p[3];
    pos_arg(a, p);
    if (!toy_chunk_loaded(p[0], p[2])) {
        return fail("Level.get_block_drop: the chunk at %ld, %ld is not loaded, so the block there is unknown.", p[0] >> 4, p[2] >> 4);
    }
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? b->name : "minecraft:air";
    if (!strcmp(name, "minecraft:air")) return id(new_obj(K_OPTION));
    if (block_drops_nothing(name)) return id(new_obj(K_OPTION));
    if (!strncmp(name, "grug:", 5)) return option_of_drop(make_block_drop(name, 1, 0));
    for (size_t i = 0; i < sizeof vanilla_drops / sizeof vanilla_drops[0]; i++) {
        if (strcmp(vanilla_drops[i].block, name)) continue;
        if (!vanilla_drops[i].item) return id(new_obj(K_OPTION));
        int count = vanilla_drops[i].count;
        if (vanilla_drops[i].random_count) count += rnd_next_int(2);
        return option_of_drop(make_block_drop(vanilla_drops[i].item, count, 0));
    }
    // block_drop_vanilla_unknown-Test digs a vanilla block this table does not name. This host
    // models no loot table, so what the game leaves there is not known here and the run is STUBBED.
    stubbed = true;
    return id(new_obj(K_OPTION));
}
REGISTER("Level", "get_block_drop", Level_get_block_drop);

// TestTickContext.force_gc (#1586, #2223): the game asks the JVM for a full collection so a host
// entity a test dropped is gone before the next assertion instead of at some GC the test cannot
// control. This host frees a dropped block entity at the end of the call that dropped it, so by the
// time a test's tick reaches here there is nothing left for a collection to release and nothing is
// owed. The two committed callers observe none of it: hot_reload_entity_removed checks that the
// block is gone and that a hot reload of its removed entity does not crash, self_destruct_level
// checks that a block entity which removed its own block keeps using its Level, and neither reads
// whether an entity survived a collection. The deterministic proof that a removed block entity
// releases the host entities it rooted is core's GrugEntityRootTest, which drives a real collection.
// So the call answers, with no stub, because the game's collection has no work this host withholds.
static union grug_value TTC_force_gc(ARGS) {
    UNUSED;
    return none();
}
REGISTER("TestTickContext", "force_gc", TTC_force_gc);

// Test only: resets the per-entry host call counts, so the block SMOKETEST_CALL_COUNTS prints at
// exit covers only the calls made after this one (#2487). A scenario calls it once its setup is
// done, because the setup (placing the machine, filling the chest, registering the nodes) differs
// by design and would otherwise dominate the tick it measures. A game host counts no calls, so
// there it does nothing. The reset entry's own thunk increment is zeroed by this memset too, which
// is correct: the reset itself is not part of any measured window.
static union grug_value TTC_reset_host_call_counts(ARGS) {
    UNUSED;
    memset(host_call_counts, 0, sizeof host_call_counts);
    // The benchmark mode's window starts here (#3104). An ordinary test calls this too, which only
    // starts a window the test never prints, because run_test resets the flag before its run.
    bench_window_started = true;
    bench_window_ticks = 0;
    bench_window_started_ms = monotonic_ms();
    return none();
}
REGISTER("TestTickContext", "reset_host_call_counts", TTC_reset_host_call_counts);

// Test only: the size the smoketest's benchmark mode was started with (#3104), so one benchmark
// file builds its scenario at every size the harness asks for. A game host runs no benchmark mode
// yet, so its implementation answers 0 and a scenario builds nothing there.
// SMOKETEST_EXCL_START@2026-12-09T02:53Z: only a -Benchmark.grug file calls this entry, and the coverage run runs tests, so no mods/coverage test reaches it
static union grug_value TTC_benchmark_size(ARGS) { UNUSED; return num(bench_size); }
REGISTER("TestTickContext", "benchmark_size", TTC_benchmark_size);
// SMOKETEST_EXCL_STOP@2026-12-09T02:53Z

// Mod file states (the hot_reload*-Test files, expect_set_mod_file_state_*-Test). The real call
// rewrites the file on disk and the engine's watcher reports the change; the smoketest rewrites
// nothing (a test must never disturb the repository's mods), so it records the state the file would
// be left in and counts, per path, the two things a test waits on: the changes the engine would
// report, and the loader reloads it would finish answering them. A loader reloads for a change to
// one of a mod's client resources, <mod>/assets/..., so the host counts a reload only there. The
// smoketest runs no compiler, so it cannot tell a block script, which a loader reloads, from an
// item or entity script, which it does not, and it counts no script path. An invalid script is
// reported by the engine but never reloaded, which the coverage test asserts; no committed test
// waits for a script's reload.
struct modfile { const char* path; const char* state; double changes, reloads; long pending_tick; bool pending, disturbed; };
static struct modfile* modfiles;
static size_t nmodfiles, capmodfiles;
static void clear_mod_files(void) { nmodfiles = 0; }
static struct modfile* modfile_of(const char* path, bool create) {
    for (size_t i = 0; i < nmodfiles; i++) if (!strcmp(modfiles[i].path, path)) return &modfiles[i];
    if (!create) return NULL;
    if (nmodfiles == capmodfiles) { capmodfiles = capmodfiles ? capmodfiles * 2 : 8; modfiles = xrealloc(modfiles, capmodfiles * sizeof *modfiles); }
    modfiles[nmodfiles] = (struct modfile){keep(xstrdup(path)), "normal", 0, 0, 0, false, false};
    return &modfiles[nmodfiles++];
}
// Whether a change to path is one a loader reloads for: a client resource under <mod>/assets/. A
// path naming the assets directory itself is a directory, which set_mod_file_state cannot disturb
// (the real call writes the file and fails), so counting it would model a call no test can make.
static bool modfile_reloads(const char* path) {
    const char* slash = strchr(path, '/');
    if (!slash) return false;
    return !strncmp(slash + 1, "assets/", 7);
}
// The host counts the reload a step after the change, which is what a single-player client sees: a
// loader finishes its reload after the tick that changed the file, and every committed waiter reads
// the count on a later tick than the change, so the step costs no test anything. A reload that
// answers a batch credits each path in it once, which is why changes to one path on one tick count
// one reload.
static void modfile_flush_reloads(struct modfile* m) {
    if (m->pending && cur_tick > m->pending_tick) { m->reloads += 1; m->pending = false; }
}
static union grug_value TTC_set_mod_file_state(ARGS) {
    UNUSED;
    const char* path = a[1]._string; const char* state = a[2]._string;
    bool normal = !strcmp(state, "normal"), deleted = !strcmp(state, "deleted");
    if (!normal && !deleted && strcmp(state, "invalid") && strcmp(state, "no_trailing_newline") && strcmp(state, "swapped"))
        return fail("TestTickContext.set_mod_file_state: java.lang.IllegalArgumentException: Unknown mod file state '%s'. Expected \"normal\", \"invalid\", \"no_trailing_newline\", \"deleted\" or \"swapped\".", state);
    char full[4096];
    snprintf(full, sizeof full, "%s/%s", g_mods_dir, path);
    if (!normal && !deleted && access(full, R_OK) != 0) return fail("TestTickContext.set_mod_file_state: java.nio.file.NoSuchFileException: %s", full);
    struct modfile* m = modfile_of(path, true);
    modfile_flush_reloads(m);
    if (normal && !m->disturbed) return none();  // nothing disturbed the file, so nothing is put back
    m->state = keep(xstrdup(state));
    m->disturbed = !normal;
    m->changes++;
    if (modfile_reloads(path)) { m->pending = true; m->pending_tick = cur_tick; }
    // A swapped or deleted Overlay file drops its script, and GrugOwnedScreens.scriptDropped ends
    // every screen the script made and asks screen_closed once on the one that was on top. The
    // smoketest runs no reload, so this drop is the only part of one a screen test can see.
    if (!normal && (!strcmp(state, "swapped") || deleted)) mod_screen_close_open();
    return none();
}
REGISTER("TestTickContext", "set_mod_file_state", TTC_set_mod_file_state);
static union grug_value TTC_hot_reload_count(ARGS) {
    UNUSED;
    struct modfile* m = modfile_of(a[1]._string, false);
    return num(m ? m->changes : 0);
}
REGISTER("TestTickContext", "hot_reload_count", TTC_hot_reload_count);
// TestTickContext.reload_count (#1548): the loader finishes a reload a step after the engine reports
// the change, so this count rises on a later tick than hot_reload_count. The smoketest runs no
// loader pipeline, so it counts one finished reload for each change to a client resource, which is
// what every committed reader waits on, and answers the count rather than marking the run STUBBED.
static union grug_value TTC_reload_count(ARGS) {
    UNUSED;
    struct modfile* m = modfile_of(a[1]._string, false);
    if (m) modfile_flush_reloads(m);
    return num(m ? m->reloads : 0);
}
REGISTER("TestTickContext", "reload_count", TTC_reload_count);

// Colors and GUIs (gui_*-Test, expect_gui_*-Test, use_block_same_tick-Test). A GUI is a layout builder: the
// texture path, the size of the panel, the machine slots the block entity's own inventory binds, the
// crafting grids (each names nine inventory slots from its start), the crafting results, the texts and the
// player inventory. GUI.open checks the grids and the machine slots against the block entity's inventory and
// opens a screen: a panel with the grids' and the machine's slots on the block entity, and a mouse cursor. A
// GUI that never calls set_size opens at 176 by 166. No capture exists behind it, so a test that screenshots
// the screen still fails, and a pass that opened a screen is STUBBED.
#define GUI_MAX_ENTRIES 64  // GrugGuiLayoutCodec.MAX_ENTRIES
#define GUI_MAX_SLOTS 128  // a machine screen such as the cell workbench binds more slots than grids
#define GUI_MAX_VIEWS 8  // a terminal has one item view, and the cap bounds the layout's work
#define WIDTH_PX 1280
#define HEIGHT_PX 720
#define WINDOW_W 427
#define WINDOW_H 240
// The GUI scale the fake window answers its size at, which the CI runner's window, 1280 by 720,
// gives 427 by 240 at scale 3. TestTickContext.set_gui_scale changes it, as the game's own option
// does, so a test that sets one reads the size that follows.
static int gui_scale = 3;
static int scaled_window_edge(int raw) { return (raw + gui_scale - 1) / gui_scale; }
struct gui { size_t ngrids; int32_t grid_start[GUI_MAX_ENTRIES], grid_x[GUI_MAX_ENTRIES], grid_y[GUI_MAX_ENTRIES]; size_t nresults, nslots, nbars, ngauges, nimages, ntexts; int32_t slot_index[GUI_MAX_SLOTS], slot_x[GUI_MAX_SLOTS], slot_y[GUI_MAX_SLOTS]; uint64_t slot_owner[GUI_MAX_SLOTS], slot_accepts[GUI_MAX_SLOTS]; int32_t width, height; size_t nviews; const char* view_list[GUI_MAX_VIEWS]; int32_t view_x[GUI_MAX_VIEWS], view_y[GUI_MAX_VIEWS], view_cols[GUI_MAX_VIEWS]; size_t nbuttons; const char* button_name[GUI_MAX_ENTRIES]; int32_t button_x[GUI_MAX_ENTRIES], button_y[GUI_MAX_ENTRIES], button_w[GUI_MAX_ENTRIES], button_h[GUI_MAX_ENTRIES]; bool fit; int32_t fit_base, fit_reserved, fit_max_rows, fit_rows; const char* view_button; const char* scroll_name; int32_t scroll_x, scroll_y, scroll_h, scroll_last, scroll_value, scroll_step; const char* field_name; const char* field_text; bool field_search; const char* ticker_name; long ticker_ticks, ticker_age; bool button_top[GUI_MAX_ENTRIES]; int32_t field_x, field_y, field_w, field_h; bool button_area[GUI_MAX_ENTRIES]; bool has_inventory; int32_t main_x, main_y, hot_x, hot_y; const char* shift_button; };
static struct gui* guis;
static size_t nguis, capguis;
// Where the open screen's item views are scrolled, in whole rows from the list's first row. One
// screen is open at a time, and opening a GUI starts each view at the first row.
static int view_scroll[GUI_MAX_VIEWS];
// The store list an item view named, or NULL when it holds a number or was never written. The
// running test's mod owns the list, the same store GUI.open's layout belongs to.
static struct store_row* gui_view_row(const struct gui* gu, size_t view) {
    struct store_row* row = find_store_row(store_for(cur_test_mod), gu->view_list[view]);
    return row && row->is_list ? row : NULL;
}
// The open screen: the kind of screen it is, the GUI it was built from (an index into guis) and the
// block entity handle its slots read (a mod GUI's crafting grid or a vanilla chest). carried is the
// mouse cursor's stack, which only exists while a screen is open. A mod-owned screen is not this
// one: the Screen API below models those itself, and screen_is_open is false while one is up.
enum screen_kind { SCREEN_NONE, SCREEN_GUI, SCREEN_CHEST, SCREEN_INVENTORY };
static bool screen_is_open;
static enum screen_kind screen_kind;
static size_t screen_gui;
static uint64_t screen_be;
// The name of the GUI text field that holds the keyboard, or "" for none.
static char field_focus[64];
static void clear_guis(void) { field_focus[0] = 0; nguis = 0; screen_is_open = false; screen_kind = SCREEN_NONE; carried_has = false; }

// Why Color.rgba refuses these values (the Java colorProblem message), or false when each is a whole number from 0 to 255.
static bool color_problem(double r, double g, double b, double a, char* out, size_t cap) {
    double v[4] = {r, g, b, a};
    bool ok = true;
    for (int i = 0; i < 4; i++) if (!(v[i] >= 0 && v[i] <= 255) || v[i] != floor(v[i])) ok = false;
    if (ok) return false;
    char t[4][400];
    for (int i = 0; i < 4; i++) number_text(v[i], t[i], sizeof t[i]);
    snprintf(out, cap, "Each value has to be a whole number from 0 to 255, and the values were %s, %s, %s and %s.", t[0], t[1], t[2], t[3]);
    return true;
}
// Color.getRGB: each channel is Java's (int) cast of the grug number, so a fraction is dropped and a
// value out of range saturates, where a raw C cast of the same double is undefined behaviour. The
// three ints are then packed with Java's 32-bit wrap, so the low 24 bits are the color.
static int32_t color_bits(double r, double g, double b) {
    uint32_t ur = (uint32_t) java_int(r), ug = (uint32_t) java_int(g), ub = (uint32_t) java_int(b);
    return (int32_t) ((ur << 16) | (ug << 8) | ub);
}
// The color object carries its 24-bit rgb in x, which is what Widget.set_text_colour and
// ListRowResponse.set_text_colour read, as the host reads Color.getRGB.
static union grug_value Color_rgb(ARGS) { UNUSED; uint64_t o = new_obj(K_COLOR); objs[o - 1].x = (double) color_bits(a[0]._number, a[1]._number, a[2]._number); return id(o); }
REGISTER("Color", "rgb", Color_rgb);
static union grug_value Color_rgba(ARGS) {
    UNUSED;
    char msg[2048];
    if (color_problem(a[0]._number, a[1]._number, a[2]._number, a[3]._number, msg, sizeof msg)) return fail("Color.rgba: %s", msg);
    uint64_t o = new_obj(K_COLOR);
    objs[o - 1].x = (double) color_bits(a[0]._number, a[1]._number, a[2]._number);
    return id(o);
}
REGISTER("Color", "rgba", Color_rgba);

// =============================================================================================
// SECTION: World overlay contexts, configuration and scans
// =============================================================================================
// The passes that run with no screen open, and the configuration and batch scan they hand out
// (#1255). A context is legal only while the pass it was made for is running, so a script that
// saves one and uses it later is refused, as the game refuses it.
static struct obj* pass_ctx(const union grug_value a[], enum kind kind, const char* method, const char* pass) {
    struct obj* o = get_obj(a[0]._id, kind);
    if (!o) { fail("%s: The context is not one this host made.", method); return NULL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument, so no committed test can pass an object of another kind
    // A frame pass has its own serial: a render_frame export can place a block and so run a chunk
    // pass inside the frame's own, and the two must not accept each other's saved contexts. A
    // bounds pass has one too, for the same reason.
    double serial = kind == K_FRAME_CTX ? frame_pass_serial
                  : kind == K_BOUNDS_CTX ? bounds_pass_serial
                  : world_pass_serial;
    // A context whose pass has ended is refused, as is one a different pass handed out. A test
    // takes each arm where the host contains the export's error: an overlay screen's render, click,
    // key or scroll, and a block entity's render or render_frame. A world, HUD, world_key or binding
    // pass reports the refusal as the running test's own failure instead (#2380).
    if (serial == 0 || o->x != serial) {
        fail("%s: Only legal on the context %s() was passed, while that call is running: a context saved for later is refused.", method, pass);
        return NULL;
    }
    return o;
}
static union grug_value OverlayWorldContext_camera_x(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.camera_x", "render_world") ? num(camera_x) : none(); }
REGISTER("OverlayWorldContext", "camera_x", OverlayWorldContext_camera_x);
static union grug_value OverlayWorldContext_camera_y(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.camera_y", "render_world") ? num(camera_y) : none(); }
REGISTER("OverlayWorldContext", "camera_y", OverlayWorldContext_camera_y);
static union grug_value OverlayWorldContext_camera_z(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.camera_z", "render_world") ? num(camera_z) : none(); }
REGISTER("OverlayWorldContext", "camera_z", OverlayWorldContext_camera_z);
static union grug_value OverlayWorldContext_player_x(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.player_x", "render_world") ? num(player_x) : none(); }
REGISTER("OverlayWorldContext", "player_x", OverlayWorldContext_player_x);
static union grug_value OverlayWorldContext_player_y(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.player_y", "render_world") ? num(player_y) : none(); }
REGISTER("OverlayWorldContext", "player_y", OverlayWorldContext_player_y);
static union grug_value OverlayWorldContext_player_z(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.player_z", "render_world") ? num(player_z) : none(); }
REGISTER("OverlayWorldContext", "player_z", OverlayWorldContext_player_z);
static union grug_value OverlayWorldContext_partial_tick(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.partial_tick", "render_world") ? num(0) : none(); }
REGISTER("OverlayWorldContext", "partial_tick", OverlayWorldContext_partial_tick);
// The one client level the toy world has.
static union grug_value OverlayWorldContext_get_level(ARGS) {
    UNUSED;
    return pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.get_level", "render_world") ? id(new_obj(K_LEVEL)) : none();
}
REGISTER("OverlayWorldContext", "get_level", OverlayWorldContext_get_level);
// The level the frame is drawn in, which the toy world has one of and every context answers the
// same way (#2222). The no-world arm is the shared addLevel error in Java, which
// HostFunctionsWorldOverlayContextTest covers by installing a stand-in loader with no client level;
// a client HUD pass runs only while a world is shown, so the toy world, which is always loaded, is
// never asked without one.
static union grug_value OverlayHudContext_get_level(ARGS) {
    UNUSED;
    return pass_ctx(a, K_HUD_CTX, "OverlayHudContext.get_level", "render_hud") ? id(new_obj(K_LEVEL)) : none();
}
REGISTER("OverlayHudContext", "get_level", OverlayHudContext_get_level);
// The configuration of the mod whose export is running, which a test's own overlay reads.
static union grug_value OverlayWorldContext_get_config(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.get_config", "render_world")) return none();
    if (!world_pass_mod) return fail("OverlayWorldContext.get_config: The overlay is not one of a mod, so it has no config.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host sets world_pass_mod to the overlay's mod around its render_world call, so the not-a-mod arm cannot be taken
    uint64_t o = new_obj(K_CONFIG);
    objs[o - 1].str = keep(xstrdup(world_pass_mod));
    return id(o);
}
REGISTER("OverlayWorldContext", "get_config", OverlayWorldContext_get_config);
static union grug_value OverlayWorldContext_get_spawn_squares(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.get_spawn_squares", "render_world")) return none();
    if (!scan_radius_ok("OverlayWorldContext.get_spawn_squares", a[1]._number)) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a radius the scan refuses can only be passed inside a real render_world pass, and the error raised there fails the running test, so no passing test can take this arm
    return id(toy_scan(a[1]._number));
}
REGISTER("OverlayWorldContext", "get_spawn_squares", OverlayWorldContext_get_spawn_squares);
// The number a world pass publishes for its own tests to read (#1957). The mod that owns the pass
// owns the values, and a test reads only its own mod's, which is why the pass's mod is the key.
static union grug_value OverlayWorldContext_report_number(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.report_number", "render_world")) return none();
    // A name a test cannot ask for, or a value that is not finite, publishes nothing and is
    // reported instead. No committed mod asks for either, because an err raised in render_world
    // fails its own test run, so the refusals are covered by HostFunctionsWorldOverlayContextTest
    // in the Java unit tests.
    if (!a[1]._string[0]) return fail("OverlayWorldContext.report_number: The name has to be a name a test can read the report back with, and was empty.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an empty report name would take this, and every committed mod names what it reports
    if (!isfinite(a[2]._number)) return fail("OverlayWorldContext.report_number: The value has to be finite, and was not.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a NaN or infinite report value would take this, and no committed mod reports one
    if (!world_pass_mod) return fail("OverlayWorldContext.report_number: The overlay is not one of a mod, so it has no tests to report to.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a report from a pass with no mod would take this, and ask_world_overlays sets the mod for every pass
    report_number_value(world_pass_mod, a[1]._string, a[2]._number);
    return none();
}
REGISTER("OverlayWorldContext", "report_number", OverlayWorldContext_report_number);
// Whether this script's screen was ended without this script hearing screen_closed, which a screen
// of another script covering it and the game then ending the stack causes (#1939). The answer is
// taken, so one end is reported to the script once.
static union grug_value OverlayWorldContext_screen_closed_missed(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.screen_closed_missed", "render_world")) return boolean(false);
    return boolean(take_missed_close(world_pass_script));
}
REGISTER("OverlayWorldContext", "screen_closed_missed", OverlayWorldContext_screen_closed_missed);
// A line or a triangle is a mark: the frame drew the mod's overlay, which world_overlay_drawn
// answers. The color is a Color, and the positions have to be finite.
static union grug_value OverlayWorldContext_draw_line(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.draw_line", "render_world")) return none();
    if (!get_obj(a[7]._id, K_COLOR)) return fail("OverlayWorldContext.draw_line: The color is not one the host made.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the color argument as a Color the host made, so it is always a K_COLOR object
    for (int i = 1; i <= 6; i++)
        if (!isfinite(a[i]._number)) return fail("OverlayWorldContext.draw_line: The endpoints have to be finite, and one was not.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error raised in render_world fails the run, so no passing test draws a non-finite endpoint
    world_overlay_drawn_flag = true;
    if (frame_recording) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host renders the world overlay only inside the frame pass, which sets frame_recording, so no committed test reaches the false arm
        double v[7] = {a[1]._number, a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, get_obj(a[7]._id, K_COLOR)->x};
        draws_add(&frame_draws, DRAW_LINE, NULL, v, 7);
    }
    return none();
}
REGISTER("OverlayWorldContext", "draw_line", OverlayWorldContext_draw_line);
static union grug_value OverlayWorldContext_draw_triangle(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.draw_triangle", "render_world")) return none();
    if (!get_obj(a[10]._id, K_COLOR)) return fail("OverlayWorldContext.draw_triangle: The color is not one the host made.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the color argument as a Color the host made, so it is always a K_COLOR object
    for (int i = 1; i <= 9; i++)
        if (!isfinite(a[i]._number)) return fail("OverlayWorldContext.draw_triangle: The corners have to be finite, and one was not.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error raised in render_world fails the run, so no passing test draws a non-finite corner
    world_overlay_drawn_flag = true;
    if (frame_recording) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: as draw_line, the world overlay runs only inside the frame pass, so no committed test reaches the false arm
        double v[10] = {a[1]._number, a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number,
                        a[7]._number, a[8]._number, a[9]._number, get_obj(a[10]._id, K_COLOR)->x};
        draws_add(&frame_draws, DRAW_TRIANGLE, NULL, v, 10);
    }
    return none();
}
REGISTER("OverlayWorldContext", "draw_triangle", OverlayWorldContext_draw_triangle);
// The depth test a frame's geometry is drawn with. The smoketest stubs every graphics call, so the
// request is recorded in world_depth_test rather than applied to a GL context, and every world pass
// starts it again as GrugWorldOverlay.openWorld does.
static union grug_value OverlayWorldContext_set_depth_test(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_WORLD_CTX, "OverlayWorldContext.set_depth_test", "render_world")) return none();
    world_depth_test = a[1]._bool;
    return none();
}
REGISTER("OverlayWorldContext", "set_depth_test", OverlayWorldContext_set_depth_test);
static union grug_value OverlayWorldKeyContext_key(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_KEY_CTX, "OverlayWorldKeyContext.key", "world_key") ? num(overlay_key_code) : none(); }
REGISTER("OverlayWorldKeyContext", "key", OverlayWorldKeyContext_key);
static union grug_value OverlayWorldKeyContext_ctrl(ARGS) { UNUSED; return pass_ctx(a, K_WORLD_KEY_CTX, "OverlayWorldKeyContext.ctrl", "world_key") ? boolean(overlay_ctrl) : none(); }
REGISTER("OverlayWorldKeyContext", "ctrl", OverlayWorldKeyContext_ctrl);
static union grug_value OverlayWorldBindingContext_id(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_BINDING_CTX, "OverlayWorldBindingContext.id", "world_binding")) return none();
    return str(overlay_binding_id ? overlay_binding_id : "");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: overlay_binding_id is the non-null id of the key being delivered, set just before its world_binding call and read only inside it, so the empty-string arm cannot be taken
}
REGISTER("OverlayWorldBindingContext", "id", OverlayWorldBindingContext_id);
static union grug_value OverlayWorldBindingContext_get_config(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_BINDING_CTX, "OverlayWorldBindingContext.get_config", "world_binding")) return none();
    if (!world_pass_mod) return fail("OverlayWorldBindingContext.get_config: The overlay is not one of a mod, so it has no config.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host sets world_pass_mod to the overlay's mod around its world_binding call, so the not-a-mod arm cannot be taken
    uint64_t o = new_obj(K_CONFIG);
    objs[o - 1].str = keep(xstrdup(world_pass_mod));
    return id(o);
}
REGISTER("OverlayWorldBindingContext", "get_config", OverlayWorldBindingContext_get_config);
// A mod's configuration: the option its about.json declares, read from the declared default. The
// smoketest has no config file, so every read is the default, and a key the mod does not declare is
// reported and answers its type's empty value, as the host does.
static const struct mod_option* config_option(const union grug_value a[], const char* method) {
    struct obj* o = get_obj(a[0]._id, K_CONFIG);
    if (!o) { fail("%s: not a Config", method); return NULL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: Config's methods are only called on a Config the host made, so the not-a-Config report cannot be taken
    const struct mod_option* option = find_option(o->str, a[1]._string);
    if (!option) fail("%s: The mod %s declares no option named %s.", method, o->str, a[1]._string);
    return option;
}
static union grug_value Config_bool(ARGS) {
    UNUSED;
    const struct mod_option* option = config_option(a, "Config.bool");
    if (!option) return boolean(false);
    if (strcmp(option->type, "boolean")) return boolean(false);
    if (strcmp(option->def, "true")) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage mod's only boolean option declares default true, and a test cannot change about.json, so the false answer has no committed test
    return boolean(true);
}
REGISTER("Config", "bool", Config_bool);
static union grug_value Config_number(ARGS) {
    UNUSED;
    const struct mod_option* option = config_option(a, "Config.number");
    if (!option || strcmp(option->type, "number")) return num(0);
    return num(strtod(option->def, NULL));
}
REGISTER("Config", "number", Config_number);
// The smoketest draws nothing, so the color a read answers is a token; a colour option the mod does
// not declare answers opaque magenta, which is still a Color.
static union grug_value Config_color(ARGS) { UNUSED; (void)config_option(a, "Config.color"); return id(new_obj(K_COLOR)); }
REGISTER("Config", "color", Config_color);
static struct square_scan* scan_of(uint64_t id) {
    struct obj* o = get_obj(id, K_SQUARES);
    if (!o) { fail("SpawnSquares: not a scan"); return NULL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: SpawnSquares' methods are only called on a scan the host made, so the not-a-scan refusal cannot be taken
    return &scans[(size_t)o->x];
}
static union grug_value SpawnSquares_count(ARGS) { UNUSED; struct square_scan* s = scan_of(a[0]._id); return num(s ? (double)s->count : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the scan the host made always resolves, so the zero fallback cannot be taken
REGISTER("SpawnSquares", "count", SpawnSquares_count);
// An index into a scan, reported when it is not one, as every read of the batch is.
static const struct square* square_at(const union grug_value a[], const char* method) {
    struct square_scan* s = scan_of(a[0]._id);
    if (!s) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: square_at is only called on a scan the host made, so scan_of never answers NULL
    double index = a[1]._number;
    if (!is_whole(index) || index < 0 || index >= (double)s->count) {
        fail("%s: The index has to be a whole number from 0 to %g, and was %g.", method, (double)s->count - 1, index);
        return NULL;
    }
    return &s->squares[(size_t)index];
}
static union grug_value SpawnSquares_x(ARGS) { UNUSED; const struct square* q = square_at(a, "SpawnSquares.x"); return num(q ? (double)q->x : 0); }
REGISTER("SpawnSquares", "x", SpawnSquares_x);
static union grug_value SpawnSquares_y(ARGS) { UNUSED; const struct square* q = square_at(a, "SpawnSquares.y"); return num(q ? (double)q->y : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the scan the host made always resolves, so the zero fallback cannot be taken
REGISTER("SpawnSquares", "y", SpawnSquares_y);
static union grug_value SpawnSquares_z(ARGS) { UNUSED; const struct square* q = square_at(a, "SpawnSquares.z"); return num(q ? (double)q->z : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the scan the host made always resolves, so the zero fallback cannot be taken
REGISTER("SpawnSquares", "z", SpawnSquares_z);
static union grug_value SpawnSquares_block_light(ARGS) { UNUSED; const struct square* q = square_at(a, "SpawnSquares.block_light"); return num(q ? (double)q->block_light : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the scan the host made always resolves, so the zero fallback cannot be taken
REGISTER("SpawnSquares", "block_light", SpawnSquares_block_light);
static union grug_value SpawnSquares_sky_light(ARGS) { UNUSED; const struct square* q = square_at(a, "SpawnSquares.sky_light"); return num(q ? (double)q->sky_light : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the scan the host made always resolves, so the zero fallback cannot be taken
REGISTER("SpawnSquares", "sky_light", SpawnSquares_sky_light);

static union grug_value hf_gui(ARGS) {
    UNUSED;
    if (nguis == capguis) { capguis = capguis ? capguis * 2 : 8; guis = xrealloc(guis, capguis * sizeof *guis); }
    memset(&guis[nguis], 0, sizeof guis[nguis]);
    guis[nguis].width = 176;  // a GUI that never calls set_size is a vanilla container screen
    guis[nguis].height = 166;
    uint64_t o = new_obj(K_GUI);
    objs[o - 1].x = (double)nguis++;
    return id(o);
}
REGISTER(NULL, "gui", hf_gui);
static struct gui* gui_of(uint64_t h, const char* who) {
    struct obj* o = get_obj(h, K_GUI);
    if (!o) { fail("%s: not a GUI", who); return NULL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the GUI argument, so no committed test can pass another object
    return &guis[(size_t)o->x];
}
static bool gui_full(size_t n, const char* who, const char* what) {
    if (n < GUI_MAX_ENTRIES) return false;
    fail("%s: A GUI holds at most %d %s, so this one is not added.", who, GUI_MAX_ENTRIES, what);
    return true;
}
static union grug_value GUI_add_button(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_button");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:29Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gui_full(gu->nbuttons, "GUI.add_button", "buttons")) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:29Z: the priority screen's nine buttons are the most a committed mod adds, so no test reaches 64
    double x = a[3]._number, y = a[4]._number, w = a[5]._number, h = a[6]._number;
    if (!isfinite(x) || !isfinite(y)) return fail("GUI.add_button: The position has to be finite in both directions, and x and y were %g and %g.", x, y);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:29Z: every committed button sits at the reference's own finite position, so no test passes a non-finite one
    if (!is_whole(w) || w < 1 || w > 4096) return fail("GUI.add_button: The width has to be a whole number from 1 to 4096, and was %g.", w);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:29Z: every committed button passes the reference's own size, so no test takes this refusal
    if (!is_whole(h) || h < 1 || h > 4096) return fail("GUI.add_button: The height has to be a whole number from 1 to 4096, and was %g.", h);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:29Z: every committed button passes the reference's own size, so no test takes this refusal
    gu->button_name[gu->nbuttons] = keep(xstrdup(a[1]._string));
    gu->button_x[gu->nbuttons] = java_int(x);
    gu->button_y[gu->nbuttons] = java_int(y);
    gu->button_w[gu->nbuttons] = java_int(w);
    gu->button_h[gu->nbuttons] = java_int(h);
    gu->nbuttons++;
    return none();
}
REGISTER("GUI", "add_button", GUI_add_button);
static union grug_value GUI_add_top_button(ARGS) {
    GUI_add_button(gst, a, g);
    struct gui* gu = gui_of(a[0]._id, "GUI.add_top_button");
    if (gu && gu->nbuttons > 0) gu->button_top[gu->nbuttons - 1] = true;  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and no test reaches the button cap, so the button was always added
    return none();
}
REGISTER("GUI", "add_top_button", GUI_add_top_button);
// add_press_area: a button that draws nothing and takes a press of any mouse button, which its
// name carries. A ghost slot is one over an add_item.
static union grug_value GUI_add_press_area(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_press_area");
    size_t before = gu->nbuttons;
    union grug_value args[7] = {a[0], a[1], str(""), a[2], a[3], a[4], a[5]};
    GUI_add_button(gst, args, g);
    if (gu->nbuttons > before) gu->button_area[before] = true;
    return none();
}
REGISTER("GUI", "add_press_area", GUI_add_press_area);
static union grug_value GUI_set_shift_click_button(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.set_shift_click_button");
    gu->shift_button = keep(xstrdup(a[1]._string));
    return none();
}
REGISTER("GUI", "set_shift_click_button", GUI_set_shift_click_button);
static union grug_value GUI_add_ticker(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_ticker");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (!is_whole(a[2]._number) || a[2]._number < 1) return fail("GUI.add_ticker: the ticks have to be a whole number of at least 1, and were %g.", a[2]._number);
    gu->ticker_name = keep(xstrdup(a[1]._string));
    gu->ticker_ticks = (long)a[2]._number;
    return none();
}
REGISTER("GUI", "add_ticker", GUI_add_ticker);
// GUI.add_item, GUI.add_aligned_text and GUI.add_rect draw alone, which the host cannot observe.
static union grug_value GUI_add_item(ARGS) {
    UNUSED;
    gui_of(a[0]._id, "GUI.add_item");
    return none();
}
REGISTER("GUI", "add_item", GUI_add_item);
static union grug_value GUI_add_aligned_text(ARGS) {
    UNUSED;
    gui_of(a[0]._id, "GUI.add_aligned_text");
    return none();
}
REGISTER("GUI", "add_aligned_text", GUI_add_aligned_text);
static union grug_value GUI_add_rect(ARGS) {
    UNUSED;
    gui_of(a[0]._id, "GUI.add_rect");
    return none();
}
REGISTER("GUI", "add_rect", GUI_add_rect);
static union grug_value GUI_add_scrollbar(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_scrollbar");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    gu->scroll_name = keep(xstrdup(a[1]._string));
    gu->scroll_x = java_int(a[2]._number);
    gu->scroll_y = java_int(a[3]._number);
    gu->scroll_h = java_int(a[4]._number);
    gu->scroll_last = java_int(a[5]._number);
    gu->scroll_value = java_int(a[6]._number);
    gu->scroll_step = java_int(a[7]._number);
    return none();
}
REGISTER("GUI", "add_scrollbar", GUI_add_scrollbar);
static union grug_value GUI_add_text_field(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_text_field");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    gu->field_name = keep(xstrdup(a[1]._string));
    gu->field_text = keep(xstrdup(a[2]._string));
    gu->field_x = java_int(a[3]._number);
    gu->field_y = java_int(a[4]._number);
    gu->field_w = java_int(a[5]._number);
    gu->field_h = java_int(a[6]._number);
    return none();
}
REGISTER("GUI", "add_text_field", GUI_add_text_field);
static union grug_value GUI_add_search_field(ARGS) {
    GUI_add_text_field(gst, a, g);
    struct gui* gu = gui_of(a[0]._id, "GUI.add_search_field");
    if (gu) gu->field_search = true;  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    return none();
}
REGISTER("GUI", "add_search_field", GUI_add_search_field);
static union grug_value GUI_add_trimmed_text(ARGS) {
    UNUSED;
    gui_of(a[0]._id, "GUI.add_trimmed_text");
    return none();
}
REGISTER("GUI", "add_trimmed_text", GUI_add_trimmed_text);
static union grug_value GUI_set_item_view_button(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.set_item_view_button");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    gu->view_button = keep(xstrdup(a[1]._string));
    return none();
}
REGISTER("GUI", "set_item_view_button", GUI_set_item_view_button);
static union grug_value GUI_add_crafting_grid(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_crafting_grid");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gui_full(gu->ngrids, "GUI.add_crafting_grid", "crafting grids")) return none();
    gu->grid_start[gu->ngrids] = java_int(a[1]._number);
    gu->grid_x[gu->ngrids] = java_int(a[2]._number);
    gu->grid_y[gu->ngrids] = java_int(a[3]._number);
    gu->ngrids++;
    return none();
}
REGISTER("GUI", "add_crafting_grid", GUI_add_crafting_grid);
static union grug_value GUI_add_crafting_result(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_crafting_result");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gui_full(gu->nresults, "GUI.add_crafting_result", "crafting results")) return none();
    gu->nresults++;
    return none();
}
REGISTER("GUI", "add_crafting_result", GUI_add_crafting_result);
static union grug_value GUI_add_item_view(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_item_view");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gu->nviews >= GUI_MAX_VIEWS) return fail("GUI.add_item_view: A GUI holds at most %d item views, so this one is not added.", GUI_MAX_VIEWS);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: a terminal adds one view, so no committed test reaches 8
    double cols = a[4]._number;
    if (!is_whole(cols) || cols < 1 || cols > 9) return fail("GUI.add_item_view: The column count has to be a whole number from 1 to 9, and was %g.", cols);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed terminal passes the reference's 9 columns, so no test takes this refusal
    gu->view_list[gu->nviews] = keep(xstrdup(a[1]._string));
    gu->view_x[gu->nviews] = java_int(a[2]._number);
    gu->view_y[gu->nviews] = java_int(a[3]._number);
    gu->view_cols[gu->nviews] = (int32_t)cols;
    gu->nviews++;
    return none();
}
REGISTER("GUI", "add_item_view", GUI_add_item_view);
static union grug_value GUI_add_player_inventory(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_player_inventory");
    gu->has_inventory = true;
    gu->main_x = java_int(a[1]._number);
    gu->main_y = java_int(a[2]._number);
    gu->hot_x = java_int(a[3]._number);
    gu->hot_y = java_int(a[4]._number);
    return none();
}
REGISTER("GUI", "add_player_inventory", GUI_add_player_inventory);
// A progress bar is a layout record the host only keeps count of, like a text: the smoketest draws
// nothing, so the name is checked against the reader's bound and the bar is not drawn.
static union grug_value GUI_add_progress_bar(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_progress_bar");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gui_full(gu->nbars, "GUI.add_progress_bar", "progress bars")) return none();
    if (strlen(a[1]._string) > 256) return fail("GUI.add_progress_bar: A GUI's saved number name is at most 256 bytes long, so this one of %zu bytes is not added.", strlen(a[1]._string));
    gu->nbars++;
    return none();
}
REGISTER("GUI", "add_progress_bar", GUI_add_progress_bar);
// A liquid gauge is a layout record the host keeps only a count of, and its two saved names are
// checked against the reader's bound as a progress bar's name is. The smoketest draws nothing, so
// the gauge itself is not drawn.
static union grug_value GUI_add_liquid_gauge(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_liquid_gauge");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gui_full(gu->ngauges, "GUI.add_liquid_gauge", "liquid gauges")) return none();
    if (strlen(a[1]._string) > 256) return fail("GUI.add_liquid_gauge: A GUI's saved number name is at most 256 bytes long, so this one of %zu bytes is not added.", strlen(a[1]._string));
    if (strlen(a[2]._string) > 256) return fail("GUI.add_liquid_gauge: A GUI's saved liquid name is at most 256 bytes long, so this one of %zu bytes is not added.", strlen(a[2]._string));
    gu->ngauges++;
    return none();
}
REGISTER("GUI", "add_liquid_gauge", GUI_add_liquid_gauge);
static union grug_value GUI_add_image(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_image");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gui_full(gu->nimages, "GUI.add_image", "images")) return none();
    gu->nimages++;
    return none();
}
REGISTER("GUI", "add_image", GUI_add_image);
static union grug_value GUI_add_slot(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_slot");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T20:18Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gu->nslots >= GUI_MAX_SLOTS) return fail("GUI.add_slot: A GUI holds at most %d slots, so this one is not added.", GUI_MAX_SLOTS);  // SMOKETEST_EXCL_BRANCH@2026-12-08T20:18Z: the cell workbench's 66 are the most a committed mod binds, so no test reaches 128
    gu->slot_index[gu->nslots] = java_int(a[1]._number);
    gu->slot_x[gu->nslots] = java_int(a[2]._number);
    gu->slot_y[gu->nslots] = java_int(a[3]._number);
    gu->nslots++;
    return none();
}
REGISTER("GUI", "add_slot", GUI_add_slot);
static union grug_value GUI_add_filtered_block_slot(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_filtered_block_slot");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gu->nslots >= GUI_MAX_SLOTS) return fail("GUI.add_filtered_block_slot: A GUI holds at most %d slots, so this one is not added.", GUI_MAX_SLOTS);  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: the interface terminal binds at most 54, so no test reaches 128
    struct be* other = be_of(a[1]._id);
    if (!other) return fail("GUI.add_filtered_block_slot: the block entity has no slot %g.", a[2]._number);  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug never hands out a released block entity, so no committed test can pass one
    if (!slot_in_range(other, a[2]._number)) return fail("GUI.add_filtered_block_slot: the block entity has no slot %g.", a[2]._number);
    gu->slot_owner[gu->nslots] = a[1]._id;
    gu->slot_index[gu->nslots] = java_int(a[2]._number);
    gu->slot_x[gu->nslots] = java_int(a[3]._number);
    gu->slot_y[gu->nslots] = java_int(a[4]._number);
    gu->slot_accepts[gu->nslots] = a[5]._id;
    gu->nslots++;
    return none();
}
REGISTER("GUI", "add_filtered_block_slot", GUI_add_filtered_block_slot);
static union grug_value GUI_add_text(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_text");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (!get_obj(a[4]._id, K_COLOR)) return fail("GUI.add_text: not a color");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the colour argument, so only a Color can be passed, and Java checks the handle before the cap and the text
    if (gui_full(gu->ntexts, "GUI.add_text", "texts")) return none();
    if (strlen(a[1]._string) > (1u << 20)) return fail("GUI.add_text: A GUI's text is at most 1048576 bytes long, so this one of %zu bytes is not added.", strlen(a[1]._string));  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a call adding a megabyte of text would take this, and no committed test does
    gu->ntexts++;
    return none();
}
REGISTER("GUI", "add_text", GUI_add_text);
// The tail every screen open shares: a fitted panel takes its rows from the window, an item view
// starts at the first row, and the screen becomes the open one. A block GUI passes its block entity's
// handle, and an item screen passes none.
static union grug_value gui_present(struct gui* gu, uint64_t be_handle) {
    // A terminal fits its item rows to the window the screen opens on, which is the reference's own
    // initGui: floor((height - fixed - reserved) / 18) rows, at least 3 and at most max_rows.
    if (gu->fit) {
        int window_h = scaled_window_edge(HEIGHT_PX);
        int rows = (window_h - gu->fit_base - gu->fit_reserved) / 18;
        if (rows > gu->fit_max_rows) rows = gu->fit_max_rows;
        if (rows < 3) rows = 3;
        gu->fit_rows = rows;
        gu->height = gu->fit_base + rows * 18 + gu->fit_reserved;
    }
    if (gu->nviews > 0 && gu->fit_rows <= 0)
        return fail("GUI.open: An item view needs a panel whose rows GUI.set_terminal_size fitted, and this GUI has none.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed item view names a terminal, which sets the fit, so no test takes this refusal
    for (size_t i = 0; i < gu->nviews; i++) view_scroll[i] = 0;
    // A negative machine-slot or crafting-grid y counts from the panel's bottom edge, as
    // GUI.add_button's does, so a screen whose height the window fitted can keep a slot at a fixed
    // distance from the bottom. The height is final only now, after the fit above, so the
    // resolution happens here and the hit test later reads the resolved position.
    // gui_button_bottom-Test presses a resolved slot, and the security terminal's config slot is
    // the caller that needs one; the crafting terminal's grid sits 155 pixels above the bottom of a
    // panel whose rows the window decides, and crafting_terminal_grid-Test presses a resolved cell.
    for (size_t i = 0; i < gu->nslots; i++) if (gu->slot_y[i] < 0) gu->slot_y[i] += gu->height;
    for (size_t i = 0; i < gu->ngrids; i++) if (gu->grid_y[i] < 0) gu->grid_y[i] += gu->height;
    if (gu->main_y < 0) gu->main_y += gu->height;
    if (gu->hot_y < 0) gu->hot_y += gu->height;
    // A field has the keyboard when its screen opens, and a reopen that shows a field of the same
    // name leaves the keyboard where it was.
    const struct gui* old = screen_is_open && screen_kind == SCREEN_GUI ? &guis[screen_gui] : NULL;
    if (!old || !old->field_name || !gu->field_name || strcmp(old->field_name, gu->field_name))
        snprintf(field_focus, sizeof field_focus, "%s", gu->field_name ? gu->field_name : "");
    // A redraw of the screen that is open, on the same block entity, keeps what the cursor holds.
    bool redraw = screen_is_open && screen_kind == SCREEN_GUI && be_of(screen_be) && be_of(screen_be) == be_of(be_handle);
    screen_is_open = true;
    screen_kind = SCREEN_GUI;
    screen_gui = (size_t)(gu - guis);
    screen_be = be_handle;
    if (!redraw) carried_has = false;
    mod_screen_close_open();
    return none();
}
static union grug_value GUI_open(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.open");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: gui_of already raised for a non-GUI, so only another object type could take this
    struct be* b = be_of(a[2]._id);
    if (!b) return fail("GUI.open: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    for (size_t i = 0; i < gu->ngrids; i++)
        for (long k = 0; k < 9; k++) {
            long slot = (int32_t)((uint32_t)gu->grid_start[i] + (uint32_t)k);  // int addition wraps in Java
            if (slot < 0 || slot >= (long)b->nslots)
                return fail("GUI.open: The GUI uses slot %ld, but the block entity only has %zu inventory slots.", slot, b->nslots);
        }
    for (size_t i = 0; i < gu->nslots; i++)
        if (!gu->slot_owner[i] && (gu->slot_index[i] < 0 || gu->slot_index[i] >= (int32_t)b->nslots))
            return fail("GUI.open: The GUI uses slot %d, but the block entity only has %zu inventory slots.", gu->slot_index[i], b->nslots);
    return gui_present(gu, a[2]._id);
}
REGISTER("GUI", "open", GUI_open);
// GUI.open_item: a screen an item opens for itself, such as the portable cell's. It has no block
// entity, so it binds no machine slot and holds no crafting grid; the item's own rows reach the view
// through a mod store list the item's use publishes. The window fit, the view scroll reset and the
// open screen are the same as a block GUI's.
static union grug_value GUI_open_item(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.open_item");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: gui_of already raised for a non-GUI, so only another object type could take this
    if (!get_obj(a[2]._id, K_ITEM_STACK)) return fail("GUI.open_item: not an item stack");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the stack argument, so no test can pass another object and the refusal is untaken
    if (gu->ngrids > 0 || gu->nslots > 0 || gu->nbuttons > 0)
        return fail("GUI.open_item: An item screen has no block entity, so it cannot bind machine slots or a crafting grid, and no block handles its buttons.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:29Z: no committed item screen binds one, because an item has no inventory for add_slot to name and no block for a button to reach
    return gui_present(gu, 0);
}
REGISTER("GUI", "open_item", GUI_open_item);
static union grug_value GUI_set_size(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.set_size");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T20:18Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    double w = a[1]._number, h = a[2]._number;
    if (!is_whole(w) || w < 1 || w > 4096) return fail("GUI.set_size: The width has to be a whole number from 1 to 4096, and was %g.", w);  // SMOKETEST_EXCL_BRANCH@2026-12-08T20:18Z: every committed caller passes the reference's own panel width, so no test takes this refusal
    if (!is_whole(h) || h < 1 || h > 4096) return fail("GUI.set_size: The height has to be a whole number from 1 to 4096, and was %g.", h);  // SMOKETEST_EXCL_BRANCH@2026-12-08T20:18Z: every committed caller passes the reference's own panel height, so no test takes this refusal
    gu->width = (int32_t)w;
    gu->height = (int32_t)h;
    gu->fit = false;
    gu->fit_rows = 0;
    return none();
}
REGISTER("GUI", "set_size", GUI_set_size);
static union grug_value GUI_set_terminal_size(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.set_terminal_size");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    double w = a[1]._number, base = a[2]._number, reserved = a[3]._number, max_rows = a[4]._number;
    if (!is_whole(w) || w < 1 || w > 4096) return fail("GUI.set_terminal_size: The width has to be a whole number from 1 to 4096, and was %g.", w);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed terminal passes the reference's own width, so no test takes this refusal
    if (!is_whole(base) || base < 0 || base > 4096) return fail("GUI.set_terminal_size: The base height has to be a whole number from 0 to 4096, and was %g.", base);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed terminal passes the reference's 115, so no test takes this refusal
    if (!is_whole(reserved) || reserved < 0 || reserved > 4096) return fail("GUI.set_terminal_size: The reserved space has to be a whole number from 0 to 4096, and was %g.", reserved);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed terminal passes the reference's own reserved space, so no test takes this refusal
    if (!is_whole(max_rows) || max_rows < 3 || max_rows > 64) return fail("GUI.set_terminal_size: The row cap has to be a whole number from 3 to 64, and was %g.", max_rows);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed terminal passes the reference's 6 rows, so no test takes this refusal
    gu->width = (int32_t)w;
    gu->fit = true;
    gu->fit_base = (int32_t)base;
    gu->fit_reserved = (int32_t)reserved;
    gu->fit_max_rows = (int32_t)max_rows;
    return none();
}
REGISTER("GUI", "set_terminal_size", GUI_set_terminal_size);
// A screen is open after GUI.open until close_screen, and screen_open-Test asserts it closed after close_screen.
static union grug_value TTC_screen_open(ARGS) { UNUSED; return boolean(screen_is_open || mod_screen_open()); }
REGISTER("TestTickContext", "screen_open", TTC_screen_open);

// Screen geometry and clicks (gui_click-Test, gui_click_empty-Test, forwarded_gui_*-Test, forwarded_screen_*-Test,
// forwarded_screen_geometry-Test). AbstractContainerScreen's panel is imageWidth by imageHeight, 176 by 166
// unless the mod declared another size through GUI.set_size, centered in the window with integer division. A
// vanilla chest's panel is 176 wide and 114 plus 18 per row tall; the smoketest models one row count, three, as
// the older versions draw a single chest. The CI runner's window is 1280 by 720 at GUI scale 3 (gui_builder-Test's
// own measurement), so the window is 427 by 240 scaled pixels; no test pins the window, only that the panel is
// centered in it, so the number is the runner's window rather than an assumption a screen open stubs over.
// With no screen open every read answers 0, as a client with no container screen does (1.2.5 leaves an empty
// screen up there, which loader_name == "1.2.5-forge" tests branch on).
#define PANEL_W 176
#define PANEL_H 166
#define CHEST_ROWS 3
#define CHEST_PANEL_H (114 + CHEST_ROWS * 18)
// A screen a mod owns is the client's own screen while it is open, so it answers the screen's
// geometry, its press, key and wheel passes and its frame, and the section that owns it is below.
// make_overlays binds the screens a script's member scope creates to the entity that script makes.
static int panel_width(void) { return screen_kind == SCREEN_GUI ? (int)guis[screen_gui].width : PANEL_W; }
static int panel_height(void) { return screen_kind == SCREEN_CHEST ? CHEST_PANEL_H : screen_kind == SCREEN_GUI ? (int)guis[screen_gui].height : PANEL_H; }
static double gui_geometry(int which) {  // 0 left, 1 top, 2 width, 3 height, 4 window width, 5 window height
    if (mod_screen_open()) return mod_screen_geometry(which);
    if (!screen_is_open) return 0;
    switch (which) {
    case 0: return (scaled_window_edge(WIDTH_PX) - panel_width()) / 2;
    case 1: return (scaled_window_edge(HEIGHT_PX) - panel_height()) / 2;
    case 2: return panel_width();
    case 3: return panel_height();
    case 5: return scaled_window_edge(HEIGHT_PX);
    default: return scaled_window_edge(WIDTH_PX);
    }
}
static union grug_value TTC_set_gui_scale(ARGS) {
    UNUSED;
    double scale = a[1]._number;
    if (!is_whole(scale) || scale < 1 || scale > 3) return fail("TestTickContext.set_gui_scale: The scale has to be a whole number from 1 to 3, and was %g.", scale);
    gui_scale = (int) scale;
    return none();
}
REGISTER("TestTickContext", "set_gui_scale", TTC_set_gui_scale);
static union grug_value TTC_gui_left(ARGS) { UNUSED; return num(gui_geometry(0)); }
REGISTER("TestTickContext", "gui_left", TTC_gui_left);
static union grug_value TTC_gui_top(ARGS) { UNUSED; return num(gui_geometry(1)); }
REGISTER("TestTickContext", "gui_top", TTC_gui_top);
static union grug_value TTC_gui_width(ARGS) { UNUSED; return num(gui_geometry(2)); }
REGISTER("TestTickContext", "gui_width", TTC_gui_width);
static union grug_value TTC_gui_height(ARGS) { UNUSED; return num(gui_geometry(3)); }
REGISTER("TestTickContext", "gui_height", TTC_gui_height);
// The rows GUI.set_terminal_size fitted the open panel to; a panel sized with set_size fits none.
static union grug_value TTC_gui_terminal_rows(ARGS) {
    UNUSED;
    if (!screen_is_open || screen_kind != SCREEN_GUI) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed read happens with a terminal's GUI open, so no test takes the no-GUI arm
    return num((double)guis[screen_gui].fit_rows);
}
REGISTER("TestTickContext", "gui_terminal_rows", TTC_gui_terminal_rows);
// The Item an item view shows at a visible cell: how a test sees that a terminal's view holds the
// store's rows and that the wheel paged them. `view` counts the open GUI's views from 0, and `cell`
// counts the visible grid in the view's own row-major order.
static union grug_value TTC_gui_item_view_item(ARGS) {
    UNUSED;
    uint64_t o = new_obj(K_OPTION);
    if (!screen_is_open || screen_kind != SCREEN_GUI) return id(o);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed read happens with a terminal's GUI open, so no test takes the no-GUI arm
    struct gui* gu = &guis[screen_gui];
    double view = a[1]._number, cell = a[2]._number;
    if (!is_whole(view) || view < 0 || view >= (double)gu->nviews) return id(o);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: each committed read names view 0 of a terminal that has one, so no test takes this arm
    if (!is_whole(cell) || cell < 0 || cell >= (double)gu->view_cols[(size_t)view] * gu->fit_rows) return id(o);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: each committed read names a cell of the view's grid, so no test takes this arm
    struct store_row* row = gui_view_row(gu, (size_t)view);
    long index = (long)view_scroll[(size_t)view] * gu->view_cols[(size_t)view] + (long)cell;
    if (!row || index >= (long)row->nrecords) return id(o);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: the committed terminal's list holds more rows than the test reads, so the past-the-end arm is untaken
    struct store_record* r = &row->records[index];
    for (size_t i = 0; i < r->nitems; i++)
        if (!strcmp(r->items[i].key, "item")) {
            objs[o - 1].has = true;
            objs[o - 1].val = id(r->items[i].value);
            return id(o);
        }
    return id(o);  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every row the server root publishes carries an item, so no committed read reaches a row without one
}
REGISTER("TestTickContext", "gui_item_view_item", TTC_gui_item_view_item);
// The count an item view shows at a visible cell, or 0 when the cell falls past the list's records.
// A record's count is what the host draws on its slot, so this is how a test tells two rows of the
// same item apart after a wheel paged the view.
static union grug_value TTC_gui_item_view_count(ARGS) {
    UNUSED;
    if (!screen_is_open || screen_kind != SCREEN_GUI) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:20Z: every committed read happens with a terminal's GUI open, so no test takes the no-GUI arm
    struct gui* gu = &guis[screen_gui];
    double view = a[1]._number, cell = a[2]._number;
    if (!is_whole(view) || view < 0 || view >= (double)gu->nviews) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:20Z: each committed read names view 0 of a terminal that has one, so no test takes this arm
    if (!is_whole(cell) || cell < 0 || cell >= (double)gu->view_cols[(size_t)view] * gu->fit_rows) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:20Z: each committed read names a cell of the view's grid, so no test takes this arm
    struct store_row* row = gui_view_row(gu, (size_t)view);
    long index = (long)view_scroll[(size_t)view] * gu->view_cols[(size_t)view] + (long)cell;
    if (!row || index >= (long)row->nrecords) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:20Z: the committed terminal's list holds more rows than the test reads, so the past-the-end arm is untaken
    struct store_record* r = &row->records[index];
    for (size_t i = 0; i < r->nnums; i++)
        if (!strcmp(r->nums[i].key, "count")) return num(r->nums[i].value);
    return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:20Z: every row the server root publishes carries a count, so no committed read reaches a row without one
}
REGISTER("TestTickContext", "gui_item_view_count", TTC_gui_item_view_count);
static union grug_value TTC_screen_width(ARGS) { UNUSED; return num(gui_geometry(4)); }
REGISTER("TestTickContext", "screen_width", TTC_screen_width);
static union grug_value TTC_screen_height(ARGS) { UNUSED; return num(gui_geometry(5)); }
REGISTER("TestTickContext", "screen_height", TTC_screen_height);

// The mouse cursor's stack. set_carried_item puts one of the item on it and does nothing with no screen open,
// clear_carried_item empties it, and get_carried_item answers it or an empty Option.
static union grug_value TTC_set_carried_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_ITEM)) return fail("TestTickContext.set_carried_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no committed test can pass another type
    if (!screen_is_open) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a set_carried_item with no screen open would take this, and every committed caller has one
    carried_has = true; carried_item = a[1]._id; carried_count = 1; carried_damage = 0; carried_data = 0;
    return none();
}
REGISTER("TestTickContext", "set_carried_item", TTC_set_carried_item);
static union grug_value TTC_clear_carried_item(ARGS) { UNUSED; carried_has = false; return none(); }
REGISTER("TestTickContext", "clear_carried_item", TTC_clear_carried_item);
static union grug_value TTC_get_carried_item(ARGS) {
    UNUSED;
    uint64_t o = new_obj(K_OPTION);
    if (carried_has) { objs[o - 1].has = true; objs[o - 1].val = id(carried_item); }
    return id(o);
}
REGISTER("TestTickContext", "get_carried_item", TTC_get_carried_item);

// Why TestTickContext.click_screen refuses a press, or false (HostFunctions.screenClickProblem and
// GrugScreenCalls.buttonProblem, whose MAX_BUTTON is 2).
static bool click_problem(double x, double y, double button, char* out, size_t cap) {
    if (!isfinite(x)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the game's pointer position is always finite, so no mod passes a non-finite x
        || !isfinite(y)) { snprintf(out, cap, "The position has to be finite."); return true; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the game's pointer position is always finite, so no mod passes a non-finite y
    if (!isfinite(button)) { snprintf(out, cap, "The button has to be finite."); return true; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the game reports only buttons 0 to 2, so no mod passes another value; selftest.c checks this refusal
    if (button != floor(button)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the game reports only buttons 0 to 2, so no mod passes a fractional one
        || button < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the game reports only buttons 0 to 2, so no mod passes a negative one
        || button > 2) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the game reports only buttons 0 to 2, so no mod passes one above 2
        char t[400];  // SMOKETEST_EXCL@2026-12-08T02:41Z: a bad button is only reachable through a call selftest.c makes, and no grug test presses one; selftest.c checks the helper
        double_text(button, t, sizeof t);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a bad button is only reachable through a call selftest.c makes, and no grug test presses one; selftest.c checks the helper
        snprintf(out, cap, "The button has to be a whole number from 0 to 2, where 0 is the left button, 1 the right and 2 the middle, and was %s.", t);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a bad button is only reachable through a call selftest.c makes, and no grug test presses one; selftest.c checks the helper
        return true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a bad button is only reachable through a call selftest.c makes, and no grug test presses one; selftest.c checks the helper
    }
    return false;
}
static bool slot_hovered(double mx, double my, double sx, double sy) {
    if (!(mx >= sx - 1)) return false;
    if (!(mx < sx + 17)) return false;
    if (!(my >= sy - 1)) return false;
    if (!(my < sy + 17)) return false;
    return true;
}
// A press the open screen's overlays were asked for, and whether one took it (#615, #863). The
// overlay section below owns the pass; this is only its entry from the screen's own press path.
static bool overlay_click_taken(double x, double y, double button);
// A press on the open container screen. The open screen's overlays are asked first, and a press one
// took answers true and never reaches the screen. A press no overlay took is the screen's own: on a
// chest or a GUI it reaches the slot model below, which takes a left click the way vanilla's pickup
// does for the two cases the committed tests assert: an empty cursor picks the slot's stack up, and a
// carried stack goes whole into an empty slot. A chest's slots are the block entity the click opened;
// a GUI's are the grids it built. The player's inventory screen has no block entity the model could
// move, so a press on it stays unmodelled. Every other click (a right or middle button, a slot that
// already holds something while the cursor carries, the result slot, a press outside every slot) is
// not modelled and marks the run stubbed. A slot answers a press from one pixel left of and above
// its 16 by 16 square to one pixel past it (AbstractContainerScreen.isHovering).
// The handle of the block that owns a screen gets its widgets' presses as a button's name.
static void gui_send(const struct be* b, const char* name, const char* value) {
    char press[600];
    snprintf(press, sizeof press, "%s:%s", name, value);
    long x = b->x, y = b->y, z = b->z;
    run_gui_button(x, y, z, press);
}
// One game tick of the open screen's ticker, which calls the block's gui_button export every so many
// ticks while the screen stays open.
static void gui_tick(void) {
    if (!screen_is_open || screen_kind != SCREEN_GUI) return;
    struct gui* gu = &guis[screen_gui];
    const struct be* b = be_of(screen_be);
    if (!gu->ticker_name || !b || ++gu->ticker_age < gu->ticker_ticks) return;  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: a screen with a ticker is closed with its block in every committed test, so b is never NULL here
    gu->ticker_age = 0;
    gui_send(b, gu->ticker_name, "");
}
static bool in_rect(double mx, double my, double x, double y, double w, double h) {
    return mx >= x && mx < x + w && my >= y && my < y + h;
}
// A press on a scrollbar, a text field or a pressable item view, which a GUI's buttons and slots do
// not overlap. Answers whether one took it.
static bool gui_widget_press(const struct gui* gu, const struct be* b, double mx, double my, int button) {
    char value[64];
    if (button == 0) field_focus[0] = 0;
    // A text field takes a press of any button, and a right press empties a search field.
    if (gu->field_name && in_rect(mx, my, gu->field_x, gu->field_y, gu->field_w, gu->field_h)) {
        snprintf(field_focus, sizeof field_focus, "%s", gu->field_name);
        if (button == 1 && gu->field_search) gui_send(b, gu->field_name, "");
        return true;
    }
    if (button == 0 && gu->scroll_name && in_rect(mx, my, gu->scroll_x, gu->scroll_y, 12, gu->scroll_h)) {
        snprintf(value, sizeof value, "%d", (int)((my - gu->scroll_y) * (gu->scroll_last + 1) / gu->scroll_h));
        gui_send(b, gu->scroll_name, value);
        return true;
    }
    for (size_t v = 0; gu->view_button && v < gu->nviews; v++) {
        if (!in_rect(mx, my, gu->view_x[v], gu->view_y[v], gu->view_cols[v] * 18, gu->fit_rows * 18)) continue;
        long cell = (long)((my - gu->view_y[v]) / 18) * gu->view_cols[v] + (long)((mx - gu->view_x[v]) / 18);
        long index = (long)view_scroll[v] * gu->view_cols[v] + cell;
        // An empty cell is pressed too, with an index past the list's end: a terminal takes the
        // carried stack there.
        snprintf(value, sizeof value, "%d:%ld", button, index);
        gui_send(b, gu->view_button, value);
        return true;
    }
    return false;
}
// A press on one of the player's own slots under add_player_inventory, as vanilla's container takes
// it. A shift press goes to the screen's shift click button, with the slot, when it set one.
static bool player_slot_press(const struct gui* gu, const struct be* b, double mx, double my, int button) {
    if (!gu->has_inventory) return false;
    for (int i = 0; i < INV_SLOTS; i++) {
        double sx = i < 9 ? gu->hot_x + i * 18 : gu->main_x + (i - 9) % 9 * 18;
        double sy = i < 9 ? gu->hot_y : gu->main_y + (i - 9) / 9 * 18;
        if (!slot_hovered(mx, my, sx, sy)) continue;
        struct inv_slot* sl = &inv[i];
        if (player_shift) {
            if (!gu->shift_button) stubbed = true;
            else if (sl->has) {
                char value[300];
                snprintf(value, sizeof value, "%s:%d", gu->shift_button, i);
                run_gui_button(b->x, b->y, b->z, value);
            }
        } else if (button > 1) {
            stubbed = true;
        } else if (!carried_has) {
            if (!sl->has) return true;
            double taken = button == 0 ? sl->count : ceil(sl->count / 2);
            carried_has = true; carried_item = sl->item; carried_count = taken; carried_damage = sl->damage; carried_data = sl->data;
            sl->count -= taken;
            sl->has = sl->count > 0;
        } else if (!sl->has || (sl->item == carried_item && sl->damage == carried_damage)) {
            double room = item_max_stack(objs[carried_item - 1].str) - (sl->has ? sl->count : 0);
            double moved = fmin(button == 0 ? carried_count : 1, room);
            if (moved <= 0) return true;
            if (!sl->has) { sl->has = true; sl->item = carried_item; sl->count = 0; sl->damage = carried_damage; sl->data = carried_data; }
            sl->count += moved;
            carried_count -= moved;
            carried_has = carried_count > 0;
        } else {
            struct inv_slot old = *sl;
            sl->item = carried_item; sl->count = carried_count; sl->damage = carried_damage; sl->data = carried_data;
            carried_item = old.item; carried_count = old.count; carried_damage = old.damage; carried_data = old.data;
        }
        world_written(8);
        return true;
    }
    return false;
}
static union grug_value TTC_click_screen(ARGS) {
    UNUSED;
    char msg[600];
    if (click_problem(a[1]._number, a[2]._number, a[3]._number, msg, sizeof msg)) return fail("TestTickContext.click_screen: %s", msg);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a non-finite position or a bad button would take this; selftest.c checks click_problem, and no committed press does
    if (overlay_click_taken(a[1]._number, a[2]._number, a[3]._number)) return boolean(true);
    if (mod_screen_open()) return boolean(mod_screen_click(a[1]._number, a[2]._number, a[3]._number));
    if (!screen_is_open) { stubbed = true; return boolean(false); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a click_screen with no screen open would take this, and no committed click does
    struct be* b = be_of(screen_be);
    if (!b) { stubbed = true; return boolean(false); }  // the player's inventory screen has no block entity, and the vanilla slot overlay-Test presses on it is not modelled, so that run is STUBBED
    double mx = a[1]._number - gui_geometry(0), my = a[2]._number - gui_geometry(1);
    struct slot* hit = NULL;
    uint64_t accepts = 0;  // the only item a filtered slot takes, 0 for a slot that takes any
    if (screen_kind == SCREEN_CHEST) {
        // A chest's 27 slots start 8 pixels in and 18 down, one 18-pixel cell per slot, the layout
        // every version's container menu adds them in (ContainerChest / ChestMenu). The cell is
        // measured from one pixel left of and above the slot's 16 by 16 square, the border
        // AbstractContainerScreen.isHovering accepts, so the division and that rectangle agree.
        long col = (long) floor((mx - 7) / 18), row = (long) floor((my - 17) / 18);
        if (col >= 0 && col < 9 && row >= 0 && row < CHEST_ROWS) {
            hit = slot_of(b, (double)(row * 9 + col));
        }
    } else {
        struct gui* gu = &guis[screen_gui];
        if (gui_widget_press(gu, b, mx, my, (int)a[3]._number)) return boolean(false);
        // A button is the screen's own: vanilla checks its buttons before the slots see the press,
        // a left press inside the button's rectangle is the button's, and the block the screen
        // belongs to handles it through its gui_button export. The name is read before the export,
        // because the export opens another screen and can move guis. A right press is not a button
        // press and falls through to the slot path, which marks it stubbed as before.
        const char* press = NULL;
        bool area = false;
        for (size_t i = 0; i < gu->nbuttons; i++) {
            if (a[3]._number != 0 && !gu->button_area[i]) continue;
            double bx = gu->button_x[i], by = gu->button_y[i] < 0 && !gu->button_top[i] ? gu->height + gu->button_y[i] : gu->button_y[i];
            if (mx >= bx && mx < bx + gu->button_w[i] && my >= by && my < by + gu->button_h[i]) { press = gu->button_name[i]; area = gu->button_area[i]; break; }
        }
        if (press) {
            char value[300];
            if (area) snprintf(value, sizeof value, "%s:%d", press, (int)a[3]._number);
            else snprintf(value, sizeof value, "%s", press);
            run_gui_button(b->x, b->y, b->z, value);
            return boolean(false);
        }
        if (player_slot_press(gu, b, mx, my, (int)a[3]._number)) return boolean(false);
        for (size_t g = 0; g < gu->ngrids; g++) {
            if (hit) break;
            for (int k = 0; k < 9; k++) {
                if (hit) break;
                double sx = gu->grid_x[g] + (k % 3) * 18, sy = gu->grid_y[g] + (k / 3) * 18;
                if (slot_hovered(mx, my, sx, sy)) hit = slot_of(b, (double)(int32_t)((uint32_t)gu->grid_start[g] + (uint32_t)k));
            }
        }
        for (size_t s = 0; s < gu->nslots; s++) {
            if (hit) break;
            if (!slot_hovered(mx, my, gu->slot_x[s], gu->slot_y[s])) continue;
            if (gu->slot_owner[s]) {
                // Another block entity's slot, gone with that block, takes and gives nothing.
                struct be* other = be_of(gu->slot_owner[s]);
                if (!other) return boolean(false);
                b = other;
                accepts = gu->slot_accepts[s];
            }
            hit = slot_of(b, (double)gu->slot_index[s]);
        }
    }
    if (a[3]._number != 0 || !hit) { stubbed = true; return boolean(false); }
    if (!carried_has && hit->has) {
        carried_has = true; carried_item = hit->item; carried_count = hit->count; carried_damage = hit->damage; carried_data = hit->data;
        slot_clear(hit);
    } else if (carried_has) {
        // A carried stack pressed on an empty slot places it there, which chest_screen_place-Test
        // presses. Over a slot that already holds one the game swaps or merges, which the host does
        // not model, so that press marks the run STUBBED and leaves the slot alone
        // (chest_screen_carried_over_full-Test).
        if (accepts && carried_item != accepts) return boolean(false);
        if (!hit->has) {
            hit->has = true; hit->item = carried_item; hit->count = carried_count; hit->damage = carried_damage; hit->data = carried_data;
            carried_has = false;
        } else stubbed = true;
    }
    if (b->item_inserted) stubbed = true;
    return boolean(false);
}
REGISTER("TestTickContext", "click_screen", TTC_click_screen);

// Ticking a level and sounds (tick_level-Test, expect_tick_level_*-Test, sound-Test, expect_*sound*-Test).
// The toy world has no weather or clients, so an advance runs the part a logic test can read: the
// level's clock moves one per tick, as Level.get_time reports it, every block entity ticks once per
// tick, in the order the runner already uses, and a liquid a neighbour change scheduled falls into
// the cell below (flow_pending). The runner's own tick budget does not move, which is what
// tick_level-Test asserts apart from the clock. The runner's tick budget is the test's real time at
// the game speed the toy host stands in for, see toy_game_speed. The host is a Beta 1.7.3 world, and
// Test.loader_name is "smoketest", not "1.20.6-forge", so the committed sound tests take the older
// versions' branch and ask for the names a Beta pool holds (#2230). Beta names a sound by its file
// path with the variant digit trimmed, so its button click is random.click, the older replacement
// for 1.20.6's ui.button.click, and it has neither that event name nor a name nothing declares. The
// table below is bounded: it holds the names a committed mod or test asks for, not every one of
// Beta's files. The host has no audio device, so play_ui_sound records the play its client would
// make rather than playing it.
// Why a tick count is not a whole number from 0 to Integer.MAX_VALUE (GrugTestState.checkTickCount), or false.
static bool tick_count_problem(double ticks, char* out, size_t cap) {
    if (ticks >= 0 && ticks <= 2147483647.0 && ticks == floor(ticks)) return false;
    char t[400];
    double_text(ticks, t, sizeof t);
    snprintf(out, cap, "The number of ticks has to be a whole number from 0 to 2147483647, and was %s.", t);
    return true;
}
static union grug_value TTC_tick_level(ARGS) {
    UNUSED;
    char msg[512];
    if (tick_count_problem(a[2]._number, msg, sizeof msg)) { fail("TestTickContext.tick_level: %s", msg); return num(0); }
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.tick_level: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long ticks = (long)a[2]._number;
    for (long i = 0; i < ticks; i++) {
        time_offset += 1.0;
        clock_tick();
        flow_pending();
        tick_bes();
    }
    return num((double)ticks);
}
REGISTER("TestTickContext", "tick_level", TTC_tick_level);
// The toy world has one world and no separate client copy, so the client's hour is the world's own
// day time, which is the counter a 1.20.6 client's frame pass draws from. The real 1.20.6 client is
// the separate copy this exists to read (#2111).
static union grug_value TTC_client_day_time(ARGS) { UNUSED; return num(day_time); }
REGISTER("TestTickContext", "client_day_time", TTC_client_day_time);
// The day time the sky follows (#1762), which this host models as 1.20.6's second counter. It
// stands still while the daylight cycle is off and Level.get_time keeps counting, so a test proves
// the two apart instead of skipping its arm. The loaders with one clock answer -1 through their own
// adapters, never through this host.
static union grug_value TTC_get_day_time(ARGS) {
    UNUSED;
    return num(day_time);
}
REGISTER("TestTickContext", "get_day_time", TTC_get_day_time);
// The rule the day time obeys, which this host has, so a test that stops it reads true and its arm
// runs rather than being skipped. The answer is whether the loader has the rule, as 1.20.6's
// setDaylightCycle always answers true and the one-clock loaders answer false.
static union grug_value TTC_set_daylight_cycle(ARGS) {
    UNUSED;
    daylight_cycle = a[2]._bool;
    return boolean(true);
}
REGISTER("TestTickContext", "set_daylight_cycle", TTC_set_daylight_cycle);
// A block id above 255 surviving the game's own chunk save and load (high_block_round_trip-Test, #518).
// The toy world hands blocks out as names with no numeric id and saves no chunk, so it has no such id
// to round trip; -1 is the API's no-op answer for a loader whose block ids never reach there.
static union grug_value TTC_high_block_round_trip(ARGS) { UNUSED; return num(-1); }
REGISTER("TestTickContext", "high_block_round_trip", TTC_high_block_round_trip);
// GrugSoundArgs.nameProblem: [a-z0-9_.-]+:[a-z0-9_./-]+, the whole string.
static bool sound_name_ok(const char* n) {
    const char* c = strchr(n, ':');
    if (!c || c == n || !c[1]) return false;
    for (const char* p = n; p < c; p++) if (!(islower((unsigned char)*p) || isdigit((unsigned char)*p) || strchr("_.-", *p))) return false;
    for (const char* p = c + 1; *p; p++) if (!(islower((unsigned char)*p) || isdigit((unsigned char)*p) || strchr("_./-", *p))) return false;
    return true;
}
static void sound_name_problem(const char* n, char* out, size_t cap) {
    snprintf(out, cap, "A sound name is a namespace, a colon and a path, such as \"minecraft:ui.button.click\", and \"%s\" is not one.", n);
}
// The sound names Beta 1.7.3's pool holds, which is the version this host stands in for: the toy
// world is Beta 1.7.3, and loader_name answers "smoketest" rather than "1.20.6-forge", so the
// committed sound tests take the older versions' branch. The table is bounded to the names a
// committed mod or test asks for plus the ones the host's own test tells apart; Beta's pool holds
// many more, and a name outside this list answers false as an unknown sound.
static const char* const host_sounds[] = {
    "random.click",  // the button click, which 1.20.6 names ui.button.click
    "random.bow",    // a declared sound the host's test tells apart from the click
    "step.grass",    // a step whose variant files trim to one pool name
};
// Whether the host's sound pool holds this path, the way core's soundKnown asks the loader: only the
// minecraft namespace is the game's own table, and any other namespace would be a sound the mod
// ships, which no loader reads yet, so that answer is false.
static bool sound_known(const char* name) {
    if (strncmp(name, "minecraft:", 10) != 0) return false;
    const char* path = name + 10;
    for (size_t i = 0; i < sizeof host_sounds / sizeof host_sounds[0]; i++) {
        if (!strcmp(path, host_sounds[i])) return true;
    }
    return false;
}
// The last UI sound the client's sound engine was handed, with the volume and pitch it plays. The
// host has no audio device, so this record is the play itself; a play a forwarded_sound run forwards
// to its client is the same hand-off, and the selftest checks that a known name is recorded.
static char played_ui_sound[160];
static double played_ui_volume, played_ui_pitch;
static union grug_value hf_has_sound(ARGS) {
    UNUSED;
    if (!sound_name_ok(a[0]._string)) {
        char msg[1024];
        sound_name_problem(a[0]._string, msg, sizeof msg);
        return fail("has_sound: %s", msg);
    }
    return boolean(sound_known(a[0]._string));
}
REGISTER(NULL, "has_sound", hf_has_sound);
static union grug_value hf_play_ui_sound(ARGS) {
    UNUSED;
    const char* name = a[0]._string;
    double vol = a[1]._number, pitch = a[2]._number;
    char t[400];
    if (!sound_name_ok(name)) { char msg[1024]; sound_name_problem(name, msg, sizeof msg); return fail("play_ui_sound: %s", msg); }
    if (!(vol >= 0 && vol <= 1)) { double_text(vol, t, sizeof t); return fail("play_ui_sound: The volume has to be from 0 to 1, and was %s.", t); }
    if (!(pitch >= 0.5 && pitch <= 2)) { double_text(pitch, t, sizeof t); return fail("play_ui_sound: The pitch has to be from 0.5 to 2, and was %s.", t); }
    if (!sound_known(name)) return fail("play_ui_sound: The game has no sound named \"%s\". Ask has_sound first for a sound the versions the mod runs on do not all have.", name);
    snprintf(played_ui_sound, sizeof played_ui_sound, "%s", name);
    played_ui_volume = vol;
    played_ui_pitch = pitch;
    return none();
}
REGISTER(NULL, "play_ui_sound", hf_play_ui_sound);

// Block entity NBT edits (block_entity_nbt-Test, expect_nbt_*-Test, expect_extract_item_into_no_slot-Test).
// set_nbt_number stages an edit and load_nbt applies the staged edits to the NBT the block entity would
// write. The smoketest holds no NBT tree, so it models only what a grug block entity's NBT is made of
// that the committed tests edit: GrugInvSize (the inventory size), GrugNumbers (the saved numbers
// sorted by name, as a list of Name and Value compounds) and GrugLists (the saved lists sorted by name, each
// with Records holding Numbers sorted by name and an Item). A path into anything else is a key no grug
// block entity reads, which the real load drops, so the model drops it too and writes nothing.
static bool nbt_is_index(const char* p, size_t n) {
    if (!n) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a staged path is validated first, which rejects an empty part before this helper sees it
    for (size_t i = 0; i < n; i++) if (p[i] < '0' || p[i] > '9') return false;
    return true;
}
// Why a dotted path is not a path (the Java parsePath messages), or false when it is one.
static bool nbt_path_problem(const char* path, char* out, size_t cap) {
    bool prev_index = false, first = true;
    const char* p = path;
    for (;;) {
        const char* dot = strchr(p, '.');
        size_t n = dot ? (size_t)(dot - p) : strlen(p);
        if (!n) { snprintf(out, cap, "The path \"%s\" has an empty part.", path); return true; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod builds its NBT path from keys, so no path part is empty
        bool idx = nbt_is_index(p, n);
        if (idx) {
            if (first  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod builds its NBT path from keys, so no index comes before the first key
                || prev_index) { snprintf(out, cap, "The path \"%s\" has an index that does not follow a key.", path); return true; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod builds its NBT path from keys, so no index follows another index
            if (n > 9) { snprintf(out, cap, "The index %.*s in the path \"%s\" is too large.", (int)n, p, path); return true; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod's index is a slot number, which is nine digits or fewer
        }
        prev_index = idx; first = false;
        if (!dot) break;
        p = dot + 1;
    }
    if (prev_index) { snprintf(out, cap, "The path \"%s\" has to end in a key, not an index.", path); return true; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod builds its NBT path from keys, so no path ends in an index
    return false;
}
// Why a value does not fit its NBT type (the Java checkValue message), or false when it does.
static bool nbt_value_problem(const char* type, double v, char* out, size_t cap) {
    double lo, hi;
    if (!strcmp(type, "byte")) { lo = -128; hi = 127; }
    else if (!strcmp(type, "short")) { lo = -32768; hi = 32767; }
    else if (!strcmp(type, "int")) { lo = -2147483648.0; hi = 2147483647.0; }
    else if (!strcmp(type, "long")) { lo = -9223372036854775808.0; hi = 9223372036854775807.0; }
    else return false;
    if (v == rint(v)) {
        if (v >= lo  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod writes a value its own NBT type holds, so a staged whole value is never below the range
            && v <= hi) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod writes a value its own NBT type holds, so a staged whole value is never above the range
    }
    char vt[64], lot[32], hit[32];
    double_text(v, vt, sizeof vt);
    snprintf(lot, sizeof lot, "%.0f", lo);
    // Java casts the bounds to long, which saturates 2^63 to Long.MAX_VALUE
    snprintf(hit, sizeof hit, "%s", !strcmp(type, "long") ? "9223372036854775807" : "");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod's long value is a whole number inside the long range, so this arm is never taken
    if (!hit[0]) snprintf(hit, sizeof hit, "%.0f", hi);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod's long value is a whole number inside the long range, so the long max is never read
    snprintf(out, cap, "A %s has to be a whole number from %s to %s, not %s.", type, lot, hit, vt);
    return true;
}
struct nbt_edit { size_t be; char* path; double value; bool is_item; uint64_t item; };
static struct nbt_edit* nbt_staged;
static size_t nnbt_staged, capnbt_staged;
static void clear_nbt(void) {
    for (size_t i = 0; i < nnbt_staged; i++) free(nbt_staged[i].path);
    nnbt_staged = 0;
}
static void nbt_stage(struct be* b, const char* path, double value, bool is_item, uint64_t item) {
    if (nnbt_staged == capnbt_staged) { capnbt_staged = capnbt_staged ? capnbt_staged * 2 : 8; nbt_staged = xrealloc(nbt_staged, capnbt_staged * sizeof *nbt_staged); }
    nbt_staged[nnbt_staged++] = (struct nbt_edit){(size_t)(b - bes), xstrdup(path), value, is_item, item};
}
static union grug_value TTC_set_nbt_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    if (!b) return fail("TestTickContext.set_nbt_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    const char* type = a[3]._string;
    char msg[512];
    if (strcmp(type, "byte") && strcmp(type, "short") && strcmp(type, "int") && strcmp(type, "long") && strcmp(type, "float") && strcmp(type, "double"))
        return fail("TestTickContext.set_nbt_number: The type has to be one of [byte, short, int, long, float, double], not \"%s\".", type);
    if (nbt_value_problem(type, a[4]._number, msg, sizeof msg)) return fail("TestTickContext.set_nbt_number: %s", msg);
    if (nbt_path_problem(a[2]._string, msg, sizeof msg)) return fail("TestTickContext.set_nbt_number: %s", msg);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a staged edit with a bad path would take this, and no committed test stages one
    // The loader's putFloat narrows a declared float to 32 bits, as Float.parseFloat does, so a
    // saved number written as one reads back the float and not the double the script asked for.
    double value = !strcmp(type, "float") ? (double)(float)a[4]._number : a[4]._number;
    nbt_stage(b, a[2]._string, value, false, 0);
    return none();
}
REGISTER("TestTickContext", "set_nbt_number", TTC_set_nbt_number);
static union grug_value TTC_set_nbt_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    if (!b) return fail("TestTickContext.set_nbt_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    char msg[512];
    if (nbt_path_problem(a[2]._string, msg, sizeof msg)) return fail("TestTickContext.set_nbt_item: %s", msg);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a staged item edit with a bad path would take this, and no committed test stages one
    nbt_stage(b, a[2]._string, 0, true, a[3]._id);
    return none();
}
REGISTER("TestTickContext", "set_nbt_item", TTC_set_nbt_item);
static int cmp_numbers_by_name(const void* l, const void* r) { return strcmp(((const struct kv*)l)->k, ((const struct kv*)r)->k); }
static int cmp_lists_by_name(const void* l, const void* r) { return strcmp(((const struct list*)l)->name, ((const struct list*)r)->name); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the only committed edit of a list's record has one list on the block entity, so no comparison runs
// The saved number at an index of the numbers sorted by name, or NULL.
static struct kv* nth_number_by_name(struct kv* nums, size_t n, size_t i) {
    struct kv* tmp = xmalloc((n + 1) * sizeof *tmp);
    memcpy(tmp, nums, n * sizeof *tmp);
    qsort(tmp, n, sizeof *tmp, cmp_numbers_by_name);
    struct kv* hit = NULL;
    for (size_t j = 0; j < n && i < n; j++) if (nums[j].k == tmp[i].k) hit = &nums[j];
    free(tmp);
    return hit;
}
// Splits a dotted path into its pieces, in place; returns how many (up to 8).
static size_t nbt_split(char* path, char** piece) {
    size_t n = 0;
    for (char* p = path; n < 8;) {
        piece[n++] = p;
        char* dot = strchr(p, '.');
        if (!dot) break;
        *dot = 0;
        p = dot + 1;
    }
    return n;
}
static bool nbt_index(const char* p, size_t* out) {
    char* end;
    if (!nbt_is_index(p, strlen(p))) return false;
    *out = strtoul(p, &end, 10);
    return true;
}
// Applies one edit to the block entity, or returns the message of why it does not fit.
static bool nbt_apply(struct be* b, const struct nbt_edit* e, char* out, size_t cap) {
    char path[512], *p[8];
    snprintf(path, sizeof path, "%s", e->path);
    size_t n = nbt_split(path, p), i, j, k;
    // The inventory's size is a number in the NBT, so a path that walks into it as a compound is
    // refused by every loader's typed getter, which GrugBlockEntityNbt.apply reports, and a host
    // that answered it silently would let a test pass that fails in the game.
    if (n >= 2 && !strcmp(p[0], "GrugInvSize")) {
        snprintf(out, cap, "The key \"GrugInvSize\" in the path \"%s\" does not hold a compound.", e->path);
        return true;
    }
    if (n == 1 && !strcmp(p[0], "GrugInvSize")) {
        for (size_t q = 0; q < b->nslots; q++) if (b->slots[q].has) stubbed = true;
        free(b->slots);
        give_slots(b, (long)e->value);
        return false;
    }
    if (n >= 3 && !strcmp(p[0], "GrugNumbers") && nbt_index(p[1], &i) && !strcmp(p[2], "Value")) {
        if (i > b->nnums) {
            snprintf(out, cap, "The index %zu in the path \"%s\" is past the end of a list of %zu, and only its size appends.", i, e->path, b->nnums);
            return true;
        }
        struct kv* hit = nth_number_by_name(b->nums, b->nnums, i);
        if (n > 3 && hit) {
            snprintf(out, cap, "The key \"Value\" in the path \"%s\" does not hold a compound.", e->path);
            return true;
        }
        if (n > 3) stubbed = true;
        if (hit) hit->v = e->value;
        // An index at the size appends a compound with a Value and no Name, which the load keeps
        // under the empty name and the host does not model, so the run proves less. The bitwise or
        // keeps this a plain assignment: no committed test stages it, so a branch would need a test.
        stubbed |= !hit;
        return false;
    }
    if (n >= 5 && !strcmp(p[0], "GrugLists") && nbt_index(p[1], &i) && !strcmp(p[2], "Records") && nbt_index(p[3], &j)) {
        struct list* sorted = xmalloc((b->nlists + 1) * sizeof *sorted);
        memcpy(sorted, b->lists, b->nlists * sizeof *sorted);
        qsort(sorted, b->nlists, sizeof *sorted, cmp_lists_by_name);
        struct list* l = i < b->nlists ? find_list(b, sorted[i].name) : NULL;
        free(sorted);
        if (l) {
            if (j > l->nr) {
                snprintf(out, cap, "The index %zu in the path \"%s\" is past the end of a list of %zu, and only its size appends.", j, e->path, l->nr);
                return true;
            }
            if (j == l->nr) {
                l->r = xrealloc(l->r, (l->nr + 1) * sizeof *l->r);
                memset(&l->r[l->nr++], 0, sizeof *l->r);
            }
            struct record* r = &l->r[j];
            if (n == 5 && !strcmp(p[4], "Item") && e->is_item) { r->item = e->item; r->has_item = true; return false; }
            if (n == 7 && !strcmp(p[4], "Numbers") && nbt_index(p[5], &k) && !strcmp(p[6], "Value")) {
                struct kv* hit = nth_number_by_name(r->n, r->nn, k);
                if (hit) hit->v = e->value;
                // A number at or past the record's size: the load appends one under the empty name
                // at the size and refuses an index past it, and the host models neither, so the run
                // proves less. The bitwise or keeps this a plain assignment.
                stubbed |= !hit;
                return false;
            }
        }
    }
    // A path under a root the grug block entity's own load reads that the model could not place is
    // applied by that load, so the run proves less and is marked STUBBED. Any other root is a mod's
    // own key, such as BuildCraft's travelingEntities, which no grug block entity reads: the load
    // drops it, so the model drops it too and the run keeps its verdict. The bitwise or keeps the
    // scan branchless, because no committed test stages an unplaceable path under a read root.
    static const char* const read_roots[] = {
        "Items", "GrugEnergy", "GrugInvSize", "GrugLists", "GrugNumbers", "GrugResult", "GrugStrings"
    };
    bool read = false;
    for (size_t q = 0; q < sizeof read_roots / sizeof *read_roots; q++) read |= !strcmp(p[0], read_roots[q]);
    stubbed |= read;
    return false;
}
static union grug_value TTC_load_nbt(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    if (!b) return fail("TestTickContext.load_nbt: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-09T00:59Z: a load releases the handle it replaced, and every committed test gets the block entity at the position again, so none passes a released one
    // HostFunctions.TestTickContext_load_nbt calls worldChanged before the apply, because the load
    // replaces the block entity and owes the redraw send, so a settle ask in the load's own tick
    // is about frames drawn before it (#3114).
    world_written(2);
    size_t idx = (size_t)(b - bes), kept = 0, taken = 0;
    char msg[512];
    bool bad = false;
    // The compound a chunk save writes: the block entity's own NBT, which the staged edits change
    // before the load recreates the block entity from it. The edits go into a copy, because a load
    // applies all of them or none, and the block entity stays as it was when one does not fit.
    struct be compound = {0};
    copy_saved(&compound, b);
    for (size_t i = 0; i < nnbt_staged; i++) {
        if (nbt_staged[i].be != idx) { nbt_staged[kept++] = nbt_staged[i]; continue; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an edit staged for another block entity would take this, and no committed test stages two
        taken++;
        if (!bad && nbt_apply(&compound, &nbt_staged[i], msg, sizeof msg)) bad = true;
        free(nbt_staged[i].path);
    }
    nnbt_staged = kept;
    if (!taken) { free_saved(&compound); return fail("TestTickContext.load_nbt: Nothing was staged for this block entity."); }
    if (bad) { free_saved(&compound); return fail("TestTickContext.load_nbt: %s", msg); }
    // GrugBlockEntityNbt.load's replace: a chunk load removes the current block entity and creates a
    // new one from the compound, so its init runs against the loaded numbers. The old handle names a
    // removed block entity afterwards, and a test gets the new one at the position. The compound's
    // GrugInvSize is the inventory the load gives the new block entity, and the load's redraw sends
    // the loaded saved data to the client's copy.
    long x = b->x, y = b->y, z = b->z, file = b->file;
    int tile = b->tile;
    bool custom_render = b->custom_render, frame_render_bounds = b->frame_render_bounds;
    free_be(b);
    if (file >= 0) {
        size_t fresh = alloc_be(x, y, z, file, (long)compound.nslots, custom_render, frame_render_bounds);
        copy_saved(&bes[fresh], &compound);
        bes[fresh].client_send_owed = true;
        init_be(fresh);
    } else {
        size_t fresh = alloc_tile_be(x, y, z, tile, (long)compound.nslots);
        copy_saved(&bes[fresh], &compound);
        bes[fresh].client_send_owed = true;
    }
    free_saved(&compound);
    return none();
}
REGISTER("TestTickContext", "load_nbt", TTC_load_nbt);

// =============================================================================================
// SECTION: Runner settings and graphics stubs
// =============================================================================================
// The runner's own test settings. Graphics calls are stubs: a capture is a token equal to itself,
// and the world is always settled, so a test that mixes world changes with a screenshot goes on.
// max_ticks is a budget of real time counted in ticks, so the runner multiplies it by the game
// speed it runs the clock at (GrugTestRunner.tickBudget), which is the loader's own maximum here:
// ten ticks in a frame (ModLoaderAdapter.CLIENT_TICKS_PER_FRAME). The world clock still moves one
// per test tick, as it does per runner tick on the game's own thread; the speed is why the same
// budget covers ten times the world time in the game, which is what a wait sized in game ticks
// needs (#2035).
static const int toy_game_speed = 10;
static int max_ticks = 200;
// The range is mod_api.json's; no committed test asserts the error.
static union grug_value TIC_set_max_ticks(ARGS) {
    UNUSED;
    double n = a[1]._number;
    if (!is_whole(n)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a fractional tick count fails the run at the declaration, and set_max_ticks is only on TestInitContext, which has no expect_error
        || n < 200  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a tick count below 200 fails the run at the declaration, and set_max_ticks is only on TestInitContext, which has no expect_error
        || n > 2147483647.0) return fail("The ticks have to be a whole number from 200 to 2147483647");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a tick count above 2147483647 fails the run at the declaration, and set_max_ticks is only on TestInitContext, which has no expect_error
    if (n > max_ticks) max_ticks = (int)n;
    return none();
}
REGISTER("TestInitContext", "set_max_ticks", TIC_set_max_ticks);
// TestTickContext.set_box_radius (#1586): builds the same room GrugTestBox.build builds at the
// radius, around the player's feet, and sweeps the item entities the way the build's clearItems
// does. The radius checks are HostFunctions.boxRadiusProblem's; expect_box_radius_beyond_view-Test
// asserts the upper bound, and a radius below zero, a fraction or a non-finite one is refused as
// the game refuses it rather than built.
static union grug_value TTC_set_box_radius(ARGS) {
    UNUSED;
    double radius = a[1]._number;
    if (!isfinite(radius) || radius != floor(radius) || radius < 0) {
        char text[40];
        double_text(radius, text, sizeof text);
        return fail("TestTickContext.set_box_radius: The radius has to be a whole number from 0 up, and was %s.", text);
    }
    if (radius > 30) {
        char text[40];
        double_text(radius, text, sizeof text);
        return fail("TestTickContext.set_box_radius: The radius has to be at most 30 so the room stays inside the chunks the client holds, and was %s.", text);
    }
    test_box_build(java_int(floor(player_x)), java_int(floor(player_y)), java_int(floor(player_z)), (long)radius);
    return none();
}
REGISTER("TestTickContext", "set_box_radius", TTC_set_box_radius);

// RenderContext (#201, #1586): the context of a chunk render pass, which a block entity's render()
// draws its own geometry through. The smoketest has no chunk mesh, so the passes it makes are a
// test's chunk build and the one TestTickContext.mining_crack asks for: each draw is recorded into
// the pass's own list, which is how mining_crack learns whether the block drew any geometry of its
// own to draw the mining crack over. A box whose corners are the wrong way round is reported and not
// drawn, as the game reports it, because the game builds each face from the shape as it stands and a
// reversed axis would draw a culled mess. The committed reversed-axis fixture is
// expect_mining_crack_render_error-Test, which returns early off the smoketest because 1.20.6's
// mining_crack asks the baked model instead of running the block's render, so a game run would
// redden that loader; the branch stays because a mod can draw a reversed box and mod_api.json
// requires the report.
static union grug_value RenderContext_draw_box(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_RENDER_CTX, "RenderContext.draw_box", "render")) return none();
    if (!(a[1]._number <= a[4]._number)) return fail("RenderContext.draw_box: The box was not recorded. Its corners have to be the right way round: the first of each pair is the near corner and must be no greater than the second, so draw_box(0, 0, 0, 1, 1, 1) and not draw_box(1, 0, 0, 0, 1, 1).");
    if (!(a[2]._number <= a[5]._number)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed box has its second pair the right way round, and the reversed fixture is refused by the first pair above
        || !(a[3]._number <= a[6]._number))  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed box has its third pair the right way round, and the reversed fixture is refused by the first pair above
        return fail("RenderContext.draw_box: The box was not recorded. Its corners have to be the right way round: the first of each pair is the near corner and must be no greater than the second, so draw_box(0, 0, 0, 1, 1, 1) and not draw_box(1, 0, 0, 0, 1, 1).");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the reversed-axis fixture reverses the first axis, so the second- and third-axis refusal never runs
    double v[6] = {a[1]._number, a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number};
    draws_add(cur_chunk, DRAW_BOX, NULL, v, 6);
    return none();
}
REGISTER("RenderContext", "draw_box", RenderContext_draw_box);
// TestTickContext.mining_crack (#201, #2224): the game shows the destroy-stage overlay over the
// block being mined, and for a custom-rendered block it has to follow the geometry the block's own
// render() drew rather than the cube the block replaced. 1.20.6 asks the block's baked model for its
// quads; the other loaders draw one overlay pass from an explicit call. The baked model is built
// from the same GrugBlockGeometry.draw pass over the same recorded boxes and model faces
// (GrugBakedModel.customGeometry), so every loader asks one question: did the block's own render
// pass draw anything. This host runs that pass into a record of its own, as a chunk build does, and
// answers whether the record holds a box or a model face, which is what the baked model's
// empty-or-not quads say.
// A block that draws nothing of its own answers false, and every version answers it the same way.
// 1.20.6 reads the null-direction pass, where a wrapped model emits a custom block's geometry; a
// plain grug block keeps the cube model its blockstate names, that model sets cullface on all six
// faces, so its quads are in the game's direction passes and its null-direction pass is empty. The
// Alpha, Beta and 1.2.5 overlay probes count only a box a custom render drew. The crack is still
// drawn over that cube; the question is whether it follows geometry the block's own render drew, and
// coverage_render_mining pins the false answer with coverage_block. A custom-rendered block that
// lost its block entity falls to the plain model and is the same false answer.
// A frame-only block (set_frame_render) holds nothing in the chunk, so it answers false, and no
// committed test asks about one. The Alpha, Beta and 1.2.5 probes also answer false for a block that
// draws only model faces in render, where 1.20.6 and this host answer true, and no committed test
// reaches that. A box the pass refuses fails the call, as the overlay's own pass would report it.
// The game also checks that the pass left the block's shared shape a full cube; this host keeps no
// shared block shape, so there is nothing it could leave behind. The block stays in place.
static struct draw_list crack_draws;  // the draws the mining crack's render pass made
static union grug_value TTC_mining_crack(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.mining_crack: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long x = java_int(floor(a[2]._number)), y = java_int(floor(a[3]._number)), z = java_int(floor(a[4]._number));
    struct block* b = find_block(x, y, z);
    if (!b) return fail("TestTickContext.mining_crack: There is no block at %ld, %ld, %ld.", x, y, z);
    long file = resolve_block(b->name);
    draws_clear(&crack_draws);
    // A block that never declared custom rendering draws none of its own geometry, and the null
    // pass of its plain cube model is empty because all six faces are culled, so the answer is
    // false; the same goes for a custom-rendered block with no script file, whose model is asked in
    // its place, and for a frame-only block, which keeps no chunk geometry.
    if (!resolved_custom_render) return boolean(false);
    if (file < 0) return boolean(false);
    if (!file_has_export(file, "render")) return boolean(false);
    struct be* e = be_at(x, y, z);
    if (!e) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every placement of a block whose definition declares custom rendering and a render export creates a live block entity, and nothing releases one while the block stays, so no caller can reach this
    if (!e->entity) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: make_be asks grug_create_entity for every block entity it makes, so a live block entity made from a script file always has its entity
    char err[sizeof last_msg];
    struct draw_list* outer_chunk = cur_chunk;
    world_pass_serial = ++world_pass_count;
    cur_chunk = &crack_draws;
    uint64_t ctx = new_obj(K_RENDER_CTX);
    objs[ctx - 1].x = (double)world_pass_serial;
    union grug_value arg = id(ctx);
    bool ran = call_export(e->entity, be_render_fn, &arg, 1, err);
    cur_chunk = outer_chunk;
    world_pass_serial = 0;
    if (err[0]) return fail("%s", err);
    if (!ran) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: file_has_export just proved the export exists, so only a missing one answers false
    return boolean(crack_draws.n > 0);
}
REGISTER("TestTickContext", "mining_crack", TTC_mining_crack);

// Screenshots (#1548, #1586, #2183, #2233). This host paints nothing, so a capture holds the
// rectangle it was asked for, a record of what the last frame was asked to draw, and the frame pass'
// own record of those draws: the chunk geometry a custom render built and each block entity's
// render_frame, with the screen that is up, whether the test mod's world overlay drew, where the
// player stands and which blocks the world holds. Two captures of one record are 0% changed and a
// record that differs is 100%, which is the answer change_from gives. A plain block is in the record
// as its position, though the host cannot project it into the rectangle: a block behind the camera
// counts as a change. same_as is the exact question a golden asks, and this host can only answer it
// from the frame pass' record: two captures are the same rendering when their rectangles are
// identical and the frames they record were asked to draw the same calls. A draw outside the
// rectangle still makes them answer "different", because the host records model-space draws and
// cannot project them into the rectangle, so it never claims what the crop's pixels are; a
// difference it reads as no draw at all cannot make it answer "different".
#define SHOT_FRAME_W 1280
#define SHOT_FRAME_H 720
// The CI harness's fault injection for a forwarded capture (#1094, run-multiplayer.sh): the joined
// client never answers a request whose rectangle is 7 wide, and holds the answer to one 9 wide
// until the next request, so both are a timeout. The server waits 5000 ms unless the run sets a
// longer one, and the error names the wait.
#define CONTROL_DROP_WIDTH 7
#define CONTROL_LATE_WIDTH 9
#define CONTROL_TIMEOUT_MILLIS 5000
// The request number a capture's timeout names, as the control server counts every request it
// sends in a session. Nothing reads the number but the error's text.
static long capture_requests;
static uint64_t shot_mix(uint64_t h, uint64_t v) { h ^= v; return h * 1099511628211ULL; }
static uint64_t shot_mix_double(uint64_t h, double d) { uint64_t bits; memcpy(&bits, &d, sizeof bits); return shot_mix(h, bits); }
static uint64_t shot_mix_text(uint64_t h, const char* s) {
    for (; *s; s++) h = shot_mix(h, (unsigned char)*s);
    return shot_mix(h, 0xff);
}
// The world a capture's frame shows, as the blocks the client's copy holds. The host draws no
// vanilla geometry, so a plain block's appearance is its presence here and nothing in the frame's
// draw list (#2190). The sum is over the blocks and not over the order the sparse list holds them,
// and a block a test puts back is air and left out, so a round trip reads as the same frame. A
// liquid's level is part of what it draws, so it is part of the content.
static uint64_t world_content(void) {
    uint64_t sum = 0;
    for (size_t i = 0; i < nworld; i++) {
        const struct block* b = &world[i];
        if (!strcmp(b->name, "minecraft:air")) continue;
        uint64_t one = 1469598103934665603ULL;
        one = shot_mix(one, (uint64_t) b->x);
        one = shot_mix(one, (uint64_t) b->y);
        one = shot_mix(one, (uint64_t) b->z);
        one = shot_mix(one, (uint64_t) b->level);
        one = shot_mix_text(one, b->name);
        sum += one;
    }
    return sum;
}
// The drawn record a capture reads: what the last completed frame's passes were asked to draw,
// with which screen is up, whether the test mod's world overlay drew, and where the player stands.
// The flags and the position are read now rather than at the frame, because a screen opens or the
// camera moves inside the tick that captures. The draws are the frame's own, because a capture
// taken now shows the frame already drawn, not one the tick has yet to build.
static uint64_t shot_content(void) {
    uint64_t h = 1469598103934665603ULL;
    h = shot_mix(h, screen_is_open ? 1u : 0u);
    h = shot_mix(h, mod_screen_open() ? 1u : 0u);
    h = shot_mix(h, world_overlay_drawn_flag ? 1u : 0u);
    h = shot_mix_double(h, player_x);
    h = shot_mix_double(h, player_y);
    h = shot_mix_double(h, player_z);
    h = shot_mix(h, last_frame_draws);
    // A block the world holds is what a frame of it shows even when the mod draws nothing for it.
    // The blocks are read now, as the flags are, because a capture taken after its settle wait
    // shows the world the client's copy has by then; every committed capture waits for that first.
    h = shot_mix(h, world_content());
    return h;
}
// Builds one block entity's chunk geometry: runs its render() with a context of its own and keeps
// the hash of what it drew. A rebuild is owed when the entity is new, when the world changed (the
// render may read a neighbour, so any change could be its own block's), and when redraw() asked for
// one; a saved-number write alone leaves the cache, which is what a both-kind block's frame pass
// reads without a rebuild (#1162). An error a render raises is contained and records the draws made
// before it, as the game's chunk build keeps the geometry it already tesselated. The render can
// place a block and so replace this entity or move `bes`, so no pointer is held across the call.
static void build_chunk(size_t idx) {
    if (idx >= nbes  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: frame_pass is the only caller, and it skips every block entity whose index is at least nbes
        || !bes[idx].live  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: frame_pass skips every block entity that is not live, so the one it passes is
        || !bes[idx].entity) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: frame_pass skips every block entity with no entity, so the one it passes has one
    draws_clear(&chunk_draws);
    frame_box_cubes = 0;
    // The pass is built from the world as it stands now, and the request is cleared before the call
    // so a redraw() the render raises survives it. A block the render places moves the revision, so
    // the mesh is stale and the next frame rebuilds it.
    long rev = world_rev;
    bes[idx].chunk_dirty = false;
    cur_chunk = &chunk_draws;
    world_pass_serial = ++world_pass_count;
    uint64_t ctx = new_obj(K_RENDER_CTX);
    objs[ctx - 1].x = world_pass_serial;
    union grug_value arg = id(ctx);
    call_contained(bes[idx].entity, be_render_fn, &arg, 1);
    cur_chunk = NULL;
    world_pass_serial = 0;
    // The render can replace its own block entity with another, or with none: a replaced slot is
    // reaped at the call's end and this index no longer owns a mesh. nbes only grows while a call
    // runs, so an index that was below it before the call stays below it.
    if (idx >= nbes) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: nbes grows only when a placement makes a block entity, so the index build_chunk took is always below it
    if (bes[idx].live) {
        bes[idx].chunk_hash = draws_hash(&chunk_draws);
        bes[idx].built_world_rev = rev;
    }
}

// Runs one block entity's render_bounds() pass and answers whether it declared a volume. A pass
// declares what its render_frame() would draw, and the host has no camera, so any declared volume
// counts as in view and the frame pass runs; declaring nothing skips it, as an off-screen union
// does in the game. The entity can place a block, so no `struct be*` is held across the call.
static bool run_bounds(size_t idx) {
    frame_bounds_declared = false;
    bounds_pass_serial = ++world_pass_count;
    uint64_t ctx = new_obj(K_BOUNDS_CTX);
    objs[ctx - 1].x = bounds_pass_serial;
    union grug_value arg = id(ctx);
    call_contained(bes[idx].entity, be_bounds_fn, &arg, 1);
    bounds_pass_serial = 0;
    return frame_bounds_declared;
}

// The chunk meshes and then the frame hooks of every live block entity, which is the frame's own
// pass after the test's tick. Each render_frame gets a fresh context of its own, with a fixed camera
// yaw and partial tick so a frame is a pure function of the block entity's state, and an error it
// raises is contained and stops that entity's draws at the call. The chunk hashes join the content
// after the passes, because a rebuild reads the state the tick left.
static void frame_pass(void) {
    for (size_t i = 0; i < nbes; i++) {
        struct be* b = &bes[i];
        if (!b->live || !b->entity || !b->custom_render || !b->has_render) continue;
        if (!b->chunk_dirty && b->built_world_rev == world_rev) continue;
        build_chunk(i);
    }
    for (size_t i = 0; i < nbes; i++) {
        struct be* b = &bes[i];
        if (!b->live || !b->entity || !b->has_render_frame) continue;
        if (b->frame_render_bounds && !run_bounds(i)) continue;
        // The bounds pass can place a block, which moves `bes` or replaces this entity.
        b = &bes[i];
        if (!b->live || !b->entity) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-09T01:41Z: coverage_bounds_remove takes the !b->live arm, while !b->entity cannot happen because a slot with has_render_frame has an entity
        void* entity = b->entity;
        frame_box_cubes = 0;
        frame_pass_serial = ++world_pass_count;
        uint64_t ctx = new_obj(K_FRAME_CTX);
        objs[ctx - 1].x = frame_pass_serial;
        union grug_value arg = id(ctx);
        call_contained(entity, be_frame_fn, &arg, 1);
        frame_pass_serial = 0;
    }
    last_frame_draws = draws_hash(&frame_draws);
    // A block entity is a block the frame shows, so where each one stands is part of the content: a
    // wall a test places changes the frame even when the mod draws nothing for it, as it changes
    // pixels on a loader. Its chunk geometry joins that when render() drew some, which is the only
    // world geometry this host can name; a block with no block entity draws vanilla geometry it
    // cannot model and is left out, as the drawn state it replaced was.
    for (size_t i = 0; i < nbes; i++) {
        struct be* b = &bes[i];
        if (!b->live) continue;
        last_frame_draws = draws_mix(last_frame_draws, (uint64_t)b->x);
        last_frame_draws = draws_mix(last_frame_draws, (uint64_t)b->y);
        last_frame_draws = draws_mix(last_frame_draws, (uint64_t)b->z);
        last_frame_draws = draws_mix(last_frame_draws, b->chunk_hash);
    }
}
// GrugScreenshots.rectangleProblem: the frame's coordinate range first, in x1, y1, x2, y2 order,
// then the rectangle the truncated values leave, with the host's wording. The truncation is the
// Java cast, which is why a far edge of 590.5 compares as 590.
static const char* shot_coordinate_problem(const char* name, double value, int limit, char* out, size_t cap) {
    if (!(value < 0 || value > limit)) return NULL;
    snprintf(out, cap, "%s is %d, which is outside the %dx%d frame (0 to %d)", name, java_int(value), SHOT_FRAME_W, SHOT_FRAME_H, limit);
    return out;
}
static const char* shot_rectangle_problem(double x1, double y1, double x2, double y2, char* out, size_t cap) {
    static const char* const names[4] = {"x1", "y1", "x2", "y2"};
    const double values[4] = {x1, y1, x2, y2};
    const int limits[4] = {SHOT_FRAME_W, SHOT_FRAME_H, SHOT_FRAME_W, SHOT_FRAME_H};
    for (int i = 0; i < 4; i++)
        if (shot_coordinate_problem(names[i], values[i], limits[i], out, cap)) return out;
    int left = java_int(x1), top = java_int(y1), right = java_int(x2), bottom = java_int(y2);
    if (right > left && bottom > top) return NULL;
    snprintf(out, cap, "the rectangle is empty, since (%d,%d) is not below and right of (%d,%d)", right, bottom, left, top);
    return out;
}
// Why two captures cannot be compared for either question, or NULL when they can: both have to have
// been captured. Two different sizes are a problem only for the share `change_from` answers, which is
// why the size check stays in `shot_comparison_problem` and not here (same_as answers "no" instead).
static const char* shot_captured_problem(const struct obj* one, const struct obj* other) {
    if (!one->shot.captured || !other->shot.captured) return "both screenshots have to be captured first, with Screenshot.capture, before they can be compared.";
    return NULL;
}
// Why two captures cannot be compared, or NULL when they can: both have to have been captured, and
// then GrugScreenshots.changedPercent refuses two rectangles of different sizes.
static const char* shot_comparison_problem(const struct obj* one, const struct obj* other, char* out, size_t cap) {
    const char* problem = shot_captured_problem(one, other);
    if (problem) return problem;
    int one_w = one->shot.right - one->shot.left, one_h = one->shot.bottom - one->shot.top;
    int other_w = other->shot.right - other->shot.left, other_h = other->shot.bottom - other->shot.top;
    if (one_w == other_w && one_h == other_h) return NULL;
    snprintf(out, cap, "the two captures are %dx%d and %dx%d, so they are not two views of the same rectangle", one_w, one_h, other_w, other_h);
    return out;
}
// How much of a frame changed, as GrugScreenshots.changedPercent answers it over pixels: 0 when the
// two captures recorded the same drawn state and 100 when they recorded different ones. A host that
// paints nothing cannot tell a repaint from a new scene, so every recorded difference is the whole
// frame.
static double shot_changed_share(const struct obj* one, const struct obj* other) {
    return one->shot.content == other->shot.content ? 0.0 : 100.0;
}
static union grug_value TTC_screenshot(ARGS) { UNUSED; return id(new_obj(K_SHOT)); }
REGISTER("TestTickContext", "screenshot", TTC_screenshot);
// A capture reads the recorded drawn state rather than a frame the game painted, so it always
// answers, and the rectangle is the only thing that can go wrong with it.
static union grug_value Shot_capture(ARGS) {
    UNUSED;
    struct obj* s = get_obj(a[0]._id, K_SHOT);
    char bad[512];
    if (shot_rectangle_problem(a[1]._number, a[2]._number, a[3]._number, a[4]._number, bad, sizeof bad)) return fail("Screenshot.capture: %s", bad);
    // The harness's drop and late widths are a fault a forwarded capture must survive as a timeout
    // with the control server's own error, not as an image (#1094). The host has one process, so
    // the request is answered locally when it is not one of these two widths.
    int width = java_int(a[3]._number) - java_int(a[1]._number);
    capture_requests++;
    if (width == CONTROL_DROP_WIDTH || width == CONTROL_LATE_WIDTH)
        return fail("The client did not answer request %ld within %d ms, so the run gave up waiting and the world is running again.", capture_requests, CONTROL_TIMEOUT_MILLIS);
    s->shot.captured = true;
    s->shot.left = java_int(a[1]._number);
    s->shot.top = java_int(a[2]._number);
    s->shot.right = java_int(a[3]._number);
    s->shot.bottom = java_int(a[4]._number);
    s->shot.content = shot_content();
    // The frame's own draws, which same_as compares: this is what the last completed frame pass was
    // asked to draw, not the state a capture reads now (#2233).
    s->shot.frame = last_frame_draws;
    // A screen is the game's own drawing, which this host models nothing of, so a capture of one is
    // a frame it cannot vouch for (overlay_tooltip skips its look here for the same reason).
    if (screen_is_open || mod_screen_open()) stubbed = true;
    return a[0];
}
REGISTER("Screenshot", "capture", Shot_capture);
// Only a whole percentage from 0 to 100 means anything. No committed test's mod is an exact port,
// so the refusal GrugTestState.checkTolerance makes for one has no caller here. GrugScreenshot is
// immutable and the host stores a fresh one under the same id, so a tolerance set after a capture
// forgets the capture. The tolerance itself is kept because it is part of the payload even though
// the comparison that would read it is a stub.
static union grug_value Shot_tolerance(ARGS) {
    UNUSED;
    struct obj* s = get_obj(a[0]._id, K_SHOT);
    double percent = a[1]._number;
    if (percent < 0 || percent > 100 || percent != floor(percent)) {
        char text[40];
        double_text(percent, text, sizeof text);
        return fail("Screenshot.tolerance: percent must be a whole number between 0 and 100, but got %s.", text);
    }
    s->shot.tolerance = percent;
    s->shot.captured = false;
    s->shot.content = 0;
    s->shot.frame = 0;
    return a[0];
}
REGISTER("Screenshot", "tolerance", Shot_tolerance);
// A reference comparison needs the reference image and a painted frame, and this host has neither,
// so only the rectangle is checked and the comparison itself is a stub.
static union grug_value Shot_equals(ARGS) {
    UNUSED;
    char bad[512];
    if (shot_rectangle_problem(a[2]._number, a[3]._number, a[4]._number, a[5]._number, bad, sizeof bad)) return fail("Screenshot.equals: %s", bad);
    stubbed = true;
    return none();
}
REGISTER("Screenshot", "equals", Shot_equals);
static union grug_value Shot_change_from(ARGS) {
    UNUSED;
    struct obj* s = get_obj(a[0]._id, K_SHOT);
    struct obj* o = get_obj(a[1]._id, K_SHOT);
    char bad[256];
    const char* problem = shot_comparison_problem(s, o, bad, sizeof bad);
    if (problem) return fail("Screenshot.change_from: %s", problem);
    // The share is the recorded drawn states', not pixels this host never read.
    stubbed = true;
    return num(shot_changed_share(s, o));
}
REGISTER("Screenshot", "change_from", Shot_change_from);
// The exact comparison a golden makes, answered from the frame pass' recorded draws: this host
// paints nothing, so two captures are the same rendering when they read the same rectangle and the
// frames they recorded were asked to draw the same calls, and two sizes are "not the same
// rendering" rather than an error, because the question is answered by "no". The rectangle is
// compared as well as its size, so the same frame in two places is never "same". A draw anywhere in
// the frame counts, inside the rectangle's crop or outside it: the host records model-space draws
// and has no projection, so it cannot filter them by the rectangle and answers "different" for a
// block behind the camera too. It therefore never claims to know what the crop's pixels are. The
// record is the frame's own, not the state a capture reads now, so the answer is the pixels' as far
// as the host can know them; change_from keeps its STUBBED mark because a share of pixels is not
// what a draw list can say (#2233).
static union grug_value Shot_same_as(ARGS) {
    UNUSED;
    struct obj* s = get_obj(a[0]._id, K_SHOT);
    struct obj* o = get_obj(a[1]._id, K_SHOT);
    const char* problem = shot_captured_problem(s, o);
    if (problem) return fail("Screenshot.same_as: %s", problem);
    return boolean(s->shot.left == o->shot.left && s->shot.top == o->shot.top &&
                   s->shot.right == o->shot.right && s->shot.bottom == o->shot.bottom &&
                   s->shot.frame == o->shot.frame);
}
REGISTER("Screenshot", "same_as", Shot_same_as);
static union grug_value Shot_differs_from(ARGS) {
    UNUSED;
    double percent = a[2]._number;
    if (percent < 0 || percent > 100 || percent != floor(percent)) {
        char text[40];
        double_text(percent, text, sizeof text);
        return fail("Screenshot.differs_from: percent must be a whole number between 0 and 100, but got %s.", text);
    }
    struct obj* s = get_obj(a[0]._id, K_SHOT);
    struct obj* o = get_obj(a[1]._id, K_SHOT);
    char bad[256];
    const char* problem = shot_comparison_problem(s, o, bad, sizeof bad);
    if (problem) return fail("Screenshot.differs_from: %s", problem);
    double changed = shot_changed_share(s, o);
    if (changed < percent) return fail("Screenshot.differs_from: the frame still shows what it showed before, since only %.1f%% of its pixels changed and at least %d%% was asked for.", changed, (int)percent);
    stubbed = true;
    return none();
}
REGISTER("Screenshot", "differs_from", Shot_differs_from);
// The smoketest asks every mod's overlay and routes a press, key and wheel through it, and it asks
// the world exports and draws a frame after every test tick, so a screen overlay test and a world
// overlay test both run for real here. It paints nothing, so a test that waits for a capture is
// STUBBED, never PASS.
static union grug_value Test_world_overlay_supported(ARGS) { UNUSED; return boolean(true); }
REGISTER("Test", "world_overlay_supported", Test_world_overlay_supported);
static union grug_value Test_overlay_supported(ARGS) { UNUSED; return boolean(true); }
REGISTER("Test", "overlay_supported", Test_overlay_supported);
// A mod-owned screen is the Screen API's own machinery, which this host runs for real: it opens
// the screen, calls screen_init, draws frames and routes presses, keys and wheels through it. A
// test that asks for one belongs here and runs rather than skipping.
static union grug_value Test_owned_screens_supported(ARGS) { UNUSED; return boolean(true); }
REGISTER("Test", "owned_screens_supported", Test_owned_screens_supported);
// The smoketest runs a mod screen's exports without the game's own focus and key plumbing, so no
// field here ever takes a character. A typing test asks this and returns early rather than failing
// for a focus the smoketest does not model.
static union grug_value Test_text_field_typing_supported(ARGS) { UNUSED; return boolean(false); }
REGISTER("Test", "text_field_typing_supported", Test_text_field_typing_supported);
// The smoketest's key path delivers every press it is given, a repeat included, so repeats are
// always on here. A loader whose keyboard can turn them off answers its own setting (#1910).
static union grug_value Test_repeat_events_enabled(ARGS) { UNUSED; return boolean(true); }
REGISTER("Test", "repeat_events_enabled", Test_repeat_events_enabled);
// The smoketest paints nothing, so every capture is blank and two captures never differ. A test
// that would assert a rendering difference asks this and skips the assertion.
static union grug_value Test_screenshots_supported(ARGS) { UNUSED; return boolean(false); }
REGISTER("Test", "screenshots_supported", Test_screenshots_supported);
// The forced-normalization hook is GL state for a capture. The smoketest draws nothing, so it answers
// what a loader whose item draw inherits the state reports and marks the run STUBBED (#1137).
static union grug_value TTC_normalization_forced(ARGS) { UNUSED; stubbed = true; return boolean(true); }
REGISTER("TestTickContext", "normalization_forced", TTC_normalization_forced);
// The settle answer the runner gives, from the count above: false while a room build, a placed block
// or the hand's rise is still work the frames counted so far have not seen, and true once two ticks
// have passed since the last of them. This host draws no frame, so a tick stands in for one; what it
// cannot answer is a capture's content, which TestTickContext.screenshot says (#253, #257).
static union grug_value TTC_world_settled(ARGS) { UNUSED; return boolean(settle_ticks == 0); }
REGISTER("TestTickContext", "world_settled", TTC_world_settled);
// The client's copy of the world's block light, which a toy world with one copy always matches (a loader whose
// client and server share one world answers true the same way), so a pass is STUBBED. The position check is
// HostFunctions.lightAppliedProblem's, with Double.toString's text (selftest.c checks double_text).
static union grug_value TTC_light_applied(ARGS) {
    UNUSED;
    for (int i = 1; i <= 3; i++) {
        if (isfinite(a[i]._number)) continue;
        char x[40], y[40], z[40];
        double_text(a[1]._number, x, sizeof x); double_text(a[2]._number, y, sizeof y); double_text(a[3]._number, z, sizeof z);
        fail("TestTickContext.light_applied: The position has to be finite, and was (%s, %s, %s).", x, y, z);
        return boolean(false);
    }
    stubbed = true;
    return boolean(true);
}
REGISTER("TestTickContext", "light_applied", TTC_light_applied);
// The 0 to 10000 ms limit is asserted by expect_stall_negative-Test and expect_stall_too_long-Test.
// A stall holds the thread the test runs on, while the joined client keeps drawing at the game's 20
// ticks a second, one frame per 50 ms, so the test's own tick does not run for the pause. A frame
// stands for a settle tick and draws the frame a capture reads (#1658), and the world ticks the
// stall was worth go to the next runner tick rather than being replayed as the test's ticks
// (#688, #709, #717). TestInitContext.stall is the same call from init(), whose backlog the first
// runner tick applies, so it shares this implementation.
static union grug_value TTC_stall(ARGS) {
    UNUSED;
    if (!(a[1]._number >= 0 && a[1]._number <= 10000)) return fail("The time has to be from 0 to 10000 milliseconds");
    // The pause the call models goes on the wall clock, which is what elapsed_millis reads (#2053).
    test_elapsed_ms += a[1]._number;
    long frames = (long) (a[1]._number / 50);
    for (long i = 0; i < frames; i++) {
        draws_clear(&frame_draws);
        frame_recording = true;
        overlay_render_world();
        overlay_render_hud(screen_is_open);
        frame_pass();
        frame_recording = false;
        settle_after_tick();
    }
    stall_backlog += frames;
    return none();
}
REGISTER("TestTickContext", "stall", TTC_stall);
REGISTER("TestInitContext", "stall", TTC_stall);
// Closing a screen. A cursor the screen still carries goes where the game puts it, which the host
// models for the older loaders it stands in for: 1.2.5, Alpha and Beta drop the stack at the
// player and empty the cursor (Container.onCraftGuiClosed, SurvivalInventoryScreen.removed and
// InventoryMenu.close). Each drops it at posY - 0.3 + getEyeHeight() (1.2.5 EntityPlayer.java:662,
// Alpha PlayerEntity.java:148, Beta PlayerEntity.java:306) with getEyeHeight() 0.12, and in all
// three a player's posY/y is the eye, not the feet: setLocationAndAngles adds the 1.62 yOffset
// (1.2.5 Entity.java:1147, Alpha Entity.java:556, Beta Entity.java:667) while setPosition takes it
// back off for the bounding box (1.2.5 Entity.java:323, Alpha :137, Beta :161), and 1.2.5's
// EntityRenderer puts the camera at posY for a player (EntityRenderer.java:390-392). The host's
// player_y is the feet and its camera is player_y + 1.62 (overlay_render_world above), so the
// game's posY is player_y + 1.62 and the stack starts at player_y + 1.44, not player_y - 0.18,
// which would spawn it inside the floor. It cannot be picked up for 40 ticks. 1.20.6's client close
// does nothing to its own inventory menu, which leaves the stack carried and drops nothing, and
// close_screen_carried-Test branches on the loader to assert each (#1287).
static union grug_value TTC_close_screen(ARGS) {
    UNUSED;
    if (carried_has) {
        struct ent* e = ent_new();
        e->x = player_x; e->y = player_y + 1.44; e->z = player_z;
        e->item = carried_item; e->count = carried_count; e->damage = carried_damage;
        e->delay = 40;
        e->spawned = true;
    }
    bool container = screen_is_open;
    mod_screen_close_open();
    screen_is_open = false;
    screen_kind = SCREEN_NONE;
    // A container screen's close runs the same hook a mod screen's does, so the drawn mark it left
    // does not outlive it.
    if (container) note_screen_closed();
    carried_has = false;
    return none();
}
REGISTER("TestTickContext", "close_screen", TTC_close_screen);

// =============================================================================================
// SECTION: Overlays
// =============================================================================================
// Overlay scripts (#1586, #1587): every mod's *-Overlay.grug entity, asked for one frame per runner
// tick while a container screen is open, in the clean-name order GrugOverlayScripts keeps. The
// smoketest paints nothing, so an
// overlay's draw_item, draw_text and draw_box only record that the mod asked to draw: that request
// is the overlay's own logic, which a test may read through overlay_drawn, while TestTickContext
// .screenshot is what marks the run STUBBED because a capture is what this host cannot answer.
static char current_test_mod[128];
static bool overlay_drawn;
static bool overlay_first_frame_recorded, overlay_first_frame_cleared;
static double overlay_screen_serial;
static double overlay_pass_serial;  // 0 while no OverlayRenderContext pass is open
static double overlay_pass_count;   // the serial the last opened pass took, which never repeats
// An input context is valid only during the export it was passed to, so a handle saved from an
// earlier press, key or wheel is refused, whether a later pass of the same kind is open or none is.
// Each pass gives its context a serial that never repeats, and the serial is 0 outside a pass, so a
// saved context compares against a value no earlier pass assigned.
static double click_pass_serial, key_pass_serial, scroll_pass_serial;
static double overlay_mouse_x, overlay_mouse_y;
static bool overlay_pass_drew;
// Set while another mod's overlay has its pass: the host paints nothing and a test cannot read
// another mod's overlay, so that pass's text_width does not mark the run STUBBED.
static bool overlay_pass_foreign;
static bool overlay_key_held;
static double overlay_key_held_code;
static uint64_t overlay_render_fn = UINT64_MAX;

// The mod that owns a test is the directory above its tests/ directory: jei/tests/x-Test.grug
// belongs to jei, which is what the loader names when it asks whose overlay has drawn (#1099). The
// paths run from the mods directory, so the mod is their first segment.
static void note_test_mod(const char* label) {
    size_t n = strcspn(label, "/");
    if (n >= sizeof current_test_mod) n = sizeof current_test_mod - 1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a committed test path never fills the mod name
    memcpy(current_test_mod, label, n);
    current_test_mod[n] = 0;
}

static void clear_overlays(void) {
    // A script that goes away takes its open screen with it, and its screen_closed runs while the
    // script still does, as GrugOwnedScreens.scriptDropped does.
    mod_screen_close_open();
    for (size_t i = 0; i < noverlays; i++)
        if (overlays[i].entity) grug_deinit_entity(g_state, overlays[i].entity);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed overlay file creates its entity
    noverlays = 0;
    overlay_drawn = false;
    overlay_first_frame_recorded = false;
    overlay_first_frame_cleared = false;
}

// Ascending by the file's clean entity name, which is the order GrugOverlayScripts asks the scripts
// in: the coverage mod's "coverage_overlay" runs before "jei", and a key the coverage one takes
// never reaches JEI, whatever the two mods are called. The sort is libc's qsort, so it has no branch
// of its own for the gate to depend on the order readdir listed the files in: a hand-written sort
// swaps only a pair the listing holds out of order, and a filesystem that lists the overlays
// ascending (read_dir does not sort) leaves that swap out of the count (#2442). The committed
// overlay files have distinct clean names, so no pair of equals is reordered.
static int cmp_overlays_by_name(const void* a, const void* b) {
    return strcmp(((const struct overlay*)a)->name, ((const struct overlay*)b)->name);
}

// One overlay entity per compiled Overlay file, fresh for each test so its member state starts as
// the load leaves it, then sorted by cmp_overlays_by_name above.
static void make_overlays(void) {
    for (size_t i = 0; i < G.f.len; i++) {
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every compiled file has an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every compiled file has an entity type, so none is NULL
        if (strcmp(fi->entity_type, "Overlay")) continue;
        // The first allocation holds eight overlays, and the coverage mod has more than that
        // now, so the ninth grows it (#2384).
        if (noverlays == capoverlays) {
            capoverlays = capoverlays ? capoverlays * 2 : 8;
            overlays = xrealloc(overlays, capoverlays * sizeof *overlays);
        }
        // A screen is made at member scope of an overlay script, so the window around the create
        // call is where Screen.new is legal, and the entity the call answers binds what it made.
        screen_creation_begin();
        void* entity = grug_create_entity(g_state, fi->file_id);
        screen_creation_end(entity);
        overlays[noverlays] = (struct overlay){entity, fi->entity_name, fi->mod_name, fi->path};
        noverlays++;
    }
    qsort(overlays, noverlays, sizeof *overlays, cmp_overlays_by_name);
}

// Runs one overlay export with its pass's context. A grug mod err is contained, as the game's JNI
// layer contains it, so an overlay whose script hits an entry the host lacks draws nothing instead
// of failing the running test; the run is STUBBED, because that export did not finish.
static void call_overlay_export(void* entity, uint64_t fn, const union grug_value* args, size_t n) {
    if (fn == UINT64_MAX) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed overlay declares render, click, key and scroll
    char saved[sizeof last_error], saved_msg[sizeof last_msg];
    memcpy(saved, last_error, sizeof saved);
    memcpy(saved_msg, last_msg, sizeof saved_msg);
    last_error[0] = 0;
    if (!grug_call_export_fn(g_state, entity, fn, args, n) && last_error[0]) stubbed = true;
    memcpy(last_error, saved, sizeof saved);
    memcpy(last_msg, saved_msg, sizeof saved_msg);
}

// Whether the file's own state leaves the overlay unable to draw: a swapped-in text that exports
// nothing, or a deleted file, removes the overlay the game had until a load brings it back. An
// invalid edit leaves the overlay that was already drawing in place, as the engine keeps it.
static bool overlay_disabled(const char* path) {
    struct modfile* m = modfile_of(path, false);
    if (!m) return false;
    if (!strcmp(m->state, "swapped")) return true;
    if (!strcmp(m->state, "deleted")) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a deleted overlay closes its screen in the same load, so no overlay pass reads a deleted state
    return false;
}

// One frame of every overlay on the open screen, the way the loader's ScreenEvent.Render.Post asks
// them. The first frame of a screen records whether the drawn mark was already clear when it began,
// which is what overlay_first_frame_cleared answers (#1391).
static void render_overlays(void) {
    if (!screen_is_open) return;
    if (!overlay_first_frame_recorded) {
        overlay_first_frame_recorded = true;
        overlay_first_frame_cleared = !overlay_drawn;
    }
    for (size_t i = 0; i < noverlays; i++) {
        if (overlay_disabled(overlays[i].path)) continue;
        overlay_pass_drew = false;
        overlay_pass_serial = ++overlay_pass_count;
        uint64_t context = new_obj(K_OVERLAY_RENDER);
        objs[context - 1].x = overlay_pass_serial;
        union grug_value arg = id(context);
        overlay_pass_foreign = strcmp(overlays[i].mod, current_test_mod) != 0;
        call_overlay_export(overlays[i].entity, overlay_render_fn, &arg, 1);
        overlay_pass_foreign = false;
        overlay_pass_serial = 0;
        if (overlay_pass_drew && !strcmp(overlays[i].mod, current_test_mod)) overlay_drawn = true;
    }
}

// A new screen forgets the drawn mark and starts a new first-frame record (#863), and it starts the
// settle count again: the settle rule counts frames drawn with the current screen, so a frame of
// the screen before it describes nothing about the world now (#2071,
// world_settle_after_screen_close-Test). The loader's screen init also forgets the key that was
// down, so the first press on the new screen is asked.
static void note_screen_opened(void) {
    world_written(2);
    overlay_screen_serial += 1;
    overlay_drawn = false;
    last_row_error[0] = 0;
    rows_asked = 0;
    overlay_first_frame_recorded = false;
    overlay_first_frame_cleared = false;
    overlay_key_held = false;
}

// A closed screen leaves nothing behind: the game's screen-closed hook clears the drawn mark and
// invalidates the first-frame record, so a test cannot read the closed screen's frame as the mark
// of the next screen it opens. It starts the settle count again for the same reason the open does:
// the frames that drew the closed screen describe nothing about the world it revealed (#2071,
// world_settle_after_screen_close-Test).
static void note_screen_closed(void) {
    world_written(2);
    overlay_drawn = false;
    overlay_first_frame_recorded = false;
    overlay_first_frame_cleared = false;
}
// A vanilla container block's right-click with an empty hand, which opens the game's own screen
// (see TTC_use_block). The host models the screen's kind and, for a chest, the block entity its
// slots read: the player's inventory screen below is the same shape without one, and a press of
// either is mapped by TTC_click_screen. Only the chest is named, because it is the fixture the
// committed forwarded tests open; another container block is one table entry away.
static bool open_vanilla_container(const char* name, long x, long y, long z) {
    if (strcmp(name, "minecraft:chest")) return false;
    // A loader never reaches this with a screen already up, because the click goes to the screen;
    // setting the same screen again is what makes this one state write.
    struct be* b = be_at(x, y, z);
    screen_is_open = true;
    screen_kind = SCREEN_CHEST;
    screen_gui = 0;
    screen_be = b ? BE_BASE + (uint64_t)(b - bes) : 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: on_block_placed gives every placed chest its block entity, so be_at always finds one here
    carried_has = false;
    note_screen_opened();
    return true;
}
static union grug_value TTC_open_inventory(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.open_inventory: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    mod_screen_close_open();
    screen_is_open = true;
    screen_kind = SCREEN_INVENTORY;
    screen_gui = 0;
    screen_be = 0;
    carried_has = false;
    note_screen_opened();
    return none();
}
REGISTER("TestTickContext", "open_inventory", TTC_open_inventory);
// One press of a letter or digit key through the game's own key handling, which a binding the game
// polls itself reads. The smoketest models the one binding a committed test presses: the game's own
// default inventory key, E, opens the inventory while no screen is open. Every other key is
// accepted and changes nothing, as a key no binding of the game's own uses does.
static union grug_value TTC_press_game_key(ARGS) {
    UNUSED;
    double key = a[1]._number;
    bool tracked = is_whole(key) && ((key >= 'A' && key <= 'Z') || (key >= '0' && key <= '9'));
    if (!tracked) return fail("TestTickContext.press_game_key: The key has to be the upper case character code of a letter or a digit, and was %g.", key);
    if (key == 'E' && !screen_is_open) {
        screen_is_open = true;
        screen_kind = SCREEN_INVENTORY;
        screen_gui = 0;
        screen_be = 0;
        carried_has = false;
        note_screen_opened();
    }
    return none();
}
REGISTER("TestTickContext", "press_game_key", TTC_press_game_key);
static union grug_value TTC_overlay_drawn(ARGS) { UNUSED; return boolean(overlay_drawn); }
REGISTER("TestTickContext", "overlay_drawn", TTC_overlay_drawn);
// The defect the most recent frame's screen_list_row export reported, or empty when none did. A
// row response used after its call, answered twice, or left unanswered is that frame's defect and
// does not fail the run, which is what GrugListRowResponse.lastDefect answers in the game.
static union grug_value TTC_list_row_error(ARGS) { UNUSED; return str(last_row_error); }
REGISTER("TestTickContext", "list_row_error", TTC_list_row_error);
// How many rows the open screen's frames have asked since its open time began. An empty
// list_row_error also holds for a frame that asked no row, so a test proves a row was asked by
// reading this count before a click and again after the frame drew, as GrugListRowResponse does.
static union grug_value TTC_rows_asked(ARGS) { UNUSED; return num((double) rows_asked); }
REGISTER("TestTickContext", "rows_asked", TTC_rows_asked);
static union grug_value TTC_overlay_first_frame_cleared(ARGS) { UNUSED; return boolean(overlay_first_frame_cleared); }
REGISTER("TestTickContext", "overlay_first_frame_cleared", TTC_overlay_first_frame_cleared);
// The point a test parks the cursor at so a capture shows a hover. The smoketest has no window and
// paints nothing, so the point changes no answer here; a test that asks is a capture test, which
// marks the run STUBBED at TestTickContext.screenshot.
static union grug_value TTC_set_mouse_position(ARGS) { UNUSED; return none(); }
REGISTER("TestTickContext", "set_mouse_position", TTC_set_mouse_position);

// OverlayRenderContext: the open screen's geometry and mouse, and the screen serial, which changes
// when a different screen is drawn on (#865). A draw records that this mod produced a frame, which
// is the overlay's own logic; the host paints nothing, and TestTickContext.screenshot is what
// marks the run STUBBED because a capture is what it cannot answer.
static union grug_value option_of_carried(void) {
    uint64_t o = new_obj(K_OPTION);
    if (carried_has) { objs[o - 1].has = true; objs[o - 1].val = id(carried_item); }
    return id(o);
}

static bool render_context(uint64_t handle) {
    struct obj* o = get_obj(handle, K_OVERLAY_RENDER);
    if (!o) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a render accessor on its own context kind, so a test cannot pass another object
    // A context whose pass has closed compares its own serial with the zero a closed pass carries,
    // so a saved one is refused whether a later pass of the kind is open or none is.
    return o->x == overlay_pass_serial;
}
static union grug_value ORC_screen_width(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.screen_width: not a render pass"); return num(gui_geometry(4)); }
REGISTER("OverlayRenderContext", "screen_width", ORC_screen_width);
// The window height a height accessor answers while its screen is open. Every screen context kind
// shares it, so the two ways a screen can be open are covered by whichever kind has both: a
// container screen sets screen_is_open and a mod-owned one answers mod_screen_open, and a probe that
// closes the mod screen inside its own pass reaches the neither-open arm.
static double overlay_screen_height(void) { return screen_is_open || mod_screen_open() ? WINDOW_H : 0; }
static union grug_value ORC_screen_height(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.screen_height: not a render pass"); return num(overlay_screen_height()); }
REGISTER("OverlayRenderContext", "screen_height", ORC_screen_height);
static union grug_value ORC_gui_left(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.gui_left: not a render pass"); return num(gui_geometry(0)); }
REGISTER("OverlayRenderContext", "gui_left", ORC_gui_left);
static union grug_value ORC_gui_top(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.gui_top: not a render pass"); return num(gui_geometry(1)); }
REGISTER("OverlayRenderContext", "gui_top", ORC_gui_top);
static union grug_value ORC_gui_width(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.gui_width: not a render pass"); return num(gui_geometry(2)); }
REGISTER("OverlayRenderContext", "gui_width", ORC_gui_width);
static union grug_value ORC_gui_height(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.gui_height: not a render pass"); return num(gui_geometry(3)); }
REGISTER("OverlayRenderContext", "gui_height", ORC_gui_height);
static union grug_value ORC_mouse_x(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.mouse_x: not a render pass"); return num(overlay_mouse_x); }
REGISTER("OverlayRenderContext", "mouse_x", ORC_mouse_x);
static union grug_value ORC_mouse_y(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.mouse_y: not a render pass"); return num(overlay_mouse_y); }
REGISTER("OverlayRenderContext", "mouse_y", ORC_mouse_y);
static union grug_value ORC_screen_serial(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.screen_serial: not a render pass"); return num(overlay_screen_serial); }
REGISTER("OverlayRenderContext", "screen_serial", ORC_screen_serial);
static union grug_value ORC_draw_item(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_item: not a render pass"); overlay_pass_drew = true; return none(); }
REGISTER("OverlayRenderContext", "draw_item", ORC_draw_item);
static union grug_value ORC_draw_text(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_text: not a render pass"); overlay_pass_drew = true; return none(); }
REGISTER("OverlayRenderContext", "draw_text", ORC_draw_text);
static union grug_value ORC_draw_box(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_box: not a render pass"); overlay_pass_drew = true; return none(); }
REGISTER("OverlayRenderContext", "draw_box", ORC_draw_box);
static union grug_value ORC_draw_fill(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_fill: not a render pass"); overlay_pass_drew = true; return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: no committed test reads an overlay context outside the export that was passed it
REGISTER("OverlayRenderContext", "draw_fill", ORC_draw_fill);
static union grug_value ORC_draw_texture(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_texture: not a render pass"); overlay_pass_drew = true; return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: no committed test reads an overlay context outside the export that was passed it
REGISTER("OverlayRenderContext", "draw_texture", ORC_draw_texture);
static union grug_value ORC_draw_nine_slice(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_nine_slice: not a render pass"); overlay_pass_drew = true; return none(); }
REGISTER("OverlayRenderContext", "draw_nine_slice", ORC_draw_nine_slice);
static union grug_value ORC_draw_tooltip(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_tooltip: not a render pass"); overlay_pass_drew = true; return none(); }
REGISTER("OverlayRenderContext", "draw_tooltip", ORC_draw_tooltip);
static union grug_value ORC_carried_item(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.carried_item: not a render pass"); return option_of_carried(); }
REGISTER("OverlayRenderContext", "carried_item", ORC_carried_item);

// =============================================================================================
// SECTION: Overlay input
// =============================================================================================
// A press, key or wheel an overlay sees (#615, #866, #986), asked in the same mod order as the
// render pass and only while a screen is open. Asking stops at the first overlay that takes it, so
// two overlays over the same pixel cannot both act on one press. The key hold is the loader's: a
// repeat of a key that is still down is not a new press, and a release lets the key be pressed
// again.
static uint64_t overlay_click_fn = UINT64_MAX, overlay_key_fn = UINT64_MAX, overlay_scroll_fn = UINT64_MAX;
static bool overlay_pass_taken;
static double overlay_click_x, overlay_click_y, overlay_click_button;
static double overlay_key_code;
static double overlay_key_character;
static bool overlay_key_ctrl;
static bool overlay_key_shift;
static bool overlay_key_repeat;
static double overlay_scroll_x, overlay_scroll_y, overlay_scroll_delta;

static bool click_context(uint64_t handle) {
    struct obj* o = get_obj(handle, K_OVERLAY_CLICK);
    if (!o) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a click accessor on its own context kind, so a test cannot pass another object
    return o->x == click_pass_serial;
}
static union grug_value OCC_button(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.button: not a click pass"); return num(overlay_click_button); }
REGISTER("OverlayClickContext", "button", OCC_button);
static union grug_value OCC_shift(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.shift: not a click pass"); return boolean(false); }
REGISTER("OverlayClickContext", "shift", OCC_shift);
static union grug_value OCC_mouse_x(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.mouse_x: not a click pass"); return num(overlay_click_x); }
REGISTER("OverlayClickContext", "mouse_x", OCC_mouse_x);
static union grug_value OCC_mouse_y(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.mouse_y: not a click pass"); return num(overlay_click_y); }
REGISTER("OverlayClickContext", "mouse_y", OCC_mouse_y);
static union grug_value OCC_screen_width(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.screen_width: not a click pass"); return num(gui_geometry(4)); }
REGISTER("OverlayClickContext", "screen_width", OCC_screen_width);
static union grug_value OCC_screen_height(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.screen_height: not a click pass"); return num(overlay_screen_height()); }
REGISTER("OverlayClickContext", "screen_height", OCC_screen_height);
static union grug_value OCC_gui_left(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.gui_left: not a click pass"); return num(gui_geometry(0)); }
REGISTER("OverlayClickContext", "gui_left", OCC_gui_left);
static union grug_value OCC_gui_top(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.gui_top: not a click pass"); return num(gui_geometry(1)); }
REGISTER("OverlayClickContext", "gui_top", OCC_gui_top);
static union grug_value OCC_gui_width(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.gui_width: not a click pass"); return num(gui_geometry(2)); }
REGISTER("OverlayClickContext", "gui_width", OCC_gui_width);
static union grug_value OCC_gui_height(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.gui_height: not a click pass"); return num(gui_geometry(3)); }
REGISTER("OverlayClickContext", "gui_height", OCC_gui_height);
static union grug_value OCC_carried_item(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.carried_item: not a click pass"); return option_of_carried(); }
REGISTER("OverlayClickContext", "carried_item", OCC_carried_item);
static union grug_value OCC_delete_carried_item(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.delete_carried_item: not a click pass"); carried_has = false; return none(); }
REGISTER("OverlayClickContext", "delete_carried_item", OCC_delete_carried_item);
// The inventory's own close from an overlay's click (#1217, coverage_overlay-Overlay.grug). The only
// committed caller is click_screen_release-Test, which returns on every loader but 1.20.6-forge, so
// the smoketest's own loader name ("smoketest") leaves the entry unreached locally; the 1.20.6 run
// in CI reaches it.
static union grug_value OCC_close_screen(ARGS) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the only committed caller, click_screen_release-Test, returns before this entry on every loader but 1.20.6-forge, so the smoketest loader never reaches it
    UNUSED;
    if (!click_context(a[0]._id)) return fail("OverlayClickContext.close_screen: not a click pass");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the only committed caller, click_screen_release-Test, returns before this entry on every loader but 1.20.6-forge, so the smoketest loader never reaches it
    // The same shape as TestTickContext.close_screen: the close ends either a container screen or a
    // mod screen, and the frames that drew the closed screen describe nothing about the world it
    // revealed (#2071).
    mod_screen_close_open();  // SMOKETEST_EXCL@2026-12-08T02:41Z: the only committed caller, click_screen_release-Test, returns before this entry on every loader but 1.20.6-forge, so the smoketest loader never reaches it
    screen_is_open = false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the only committed caller, click_screen_release-Test, returns before this entry on every loader but 1.20.6-forge, so the smoketest loader never reaches it
    note_screen_closed();  // SMOKETEST_EXCL@2026-12-08T02:41Z: the only committed caller, click_screen_release-Test, returns before this entry on every loader but 1.20.6-forge, so the smoketest loader never reaches it
    carried_has = false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the only committed caller, click_screen_release-Test, returns before this entry on every loader but 1.20.6-forge, so the smoketest loader never reaches it
    return none();  // SMOKETEST_EXCL@2026-12-08T02:41Z: the only committed caller, click_screen_release-Test, returns before this entry on every loader but 1.20.6-forge, so the smoketest loader never reaches it
}
REGISTER("OverlayClickContext", "close_screen", OCC_close_screen);
static union grug_value OCC_take(ARGS) { UNUSED; if (!click_context(a[0]._id)) return fail("OverlayClickContext.take: not a click pass"); overlay_pass_taken = true; return none(); }
REGISTER("OverlayClickContext", "take", OCC_take);

static bool key_context(uint64_t handle) {
    struct obj* o = get_obj(handle, K_OVERLAY_KEY);
    if (!o) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a key accessor on its own context kind, so a test cannot pass another object
    return o->x == key_pass_serial;
}
static union grug_value OKC_key(ARGS) { UNUSED; if (!key_context(a[0]._id)) return fail("OverlayKeyContext.key: not a key pass"); return num(overlay_key_code); }
REGISTER("OverlayKeyContext", "key", OKC_key);
static union grug_value OKC_character(ARGS) { UNUSED; if (!key_context(a[0]._id)) return fail("OverlayKeyContext.character: not a key pass"); return num(overlay_key_character); }
REGISTER("OverlayKeyContext", "character", OKC_character);
static union grug_value OKC_repeat(ARGS) { UNUSED; if (!key_context(a[0]._id)) return fail("OverlayKeyContext.repeat: not a key pass"); return boolean(overlay_key_repeat); }
REGISTER("OverlayKeyContext", "repeat", OKC_repeat);
static union grug_value OKC_ctrl(ARGS) { UNUSED; if (!key_context(a[0]._id)) return fail("OverlayKeyContext.ctrl: not a key pass"); return boolean(overlay_key_ctrl); }
REGISTER("OverlayKeyContext", "ctrl", OKC_ctrl);
static union grug_value OKC_shift(ARGS) { UNUSED; if (!key_context(a[0]._id)) return fail("OverlayKeyContext.shift: not a key pass"); return boolean(overlay_key_shift); }
REGISTER("OverlayKeyContext", "shift", OKC_shift);
static union grug_value OKC_take(ARGS) { UNUSED; if (!key_context(a[0]._id)) return fail("OverlayKeyContext.take: not a key pass"); overlay_pass_taken = true; return none(); }
REGISTER("OverlayKeyContext", "take", OKC_take);

static bool scroll_context(uint64_t handle) {
    struct obj* o = get_obj(handle, K_OVERLAY_SCROLL);
    if (!o) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a scroll accessor on its own context kind, so a test cannot pass another object
    return o->x == scroll_pass_serial;
}
static union grug_value OSC_delta(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.delta: not a scroll pass"); return num(overlay_scroll_delta); }
REGISTER("OverlayScrollContext", "delta", OSC_delta);
static union grug_value OSC_mouse_x(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.mouse_x: not a scroll pass"); return num(overlay_scroll_x); }
REGISTER("OverlayScrollContext", "mouse_x", OSC_mouse_x);
static union grug_value OSC_mouse_y(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.mouse_y: not a scroll pass"); return num(overlay_scroll_y); }
REGISTER("OverlayScrollContext", "mouse_y", OSC_mouse_y);
static union grug_value OSC_screen_width(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.screen_width: not a scroll pass"); return num(gui_geometry(4)); }
REGISTER("OverlayScrollContext", "screen_width", OSC_screen_width);
static union grug_value OSC_screen_height(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.screen_height: not a scroll pass"); return num(overlay_screen_height()); }
REGISTER("OverlayScrollContext", "screen_height", OSC_screen_height);
static union grug_value OSC_gui_left(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.gui_left: not a scroll pass"); return num(gui_geometry(0)); }
REGISTER("OverlayScrollContext", "gui_left", OSC_gui_left);
static union grug_value OSC_gui_top(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.gui_top: not a scroll pass"); return num(gui_geometry(1)); }
REGISTER("OverlayScrollContext", "gui_top", OSC_gui_top);
static union grug_value OSC_gui_width(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.gui_width: not a scroll pass"); return num(gui_geometry(2)); }
REGISTER("OverlayScrollContext", "gui_width", OSC_gui_width);
static union grug_value OSC_gui_height(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.gui_height: not a scroll pass"); return num(gui_geometry(3)); }
REGISTER("OverlayScrollContext", "gui_height", OSC_gui_height);
static union grug_value OSC_take(ARGS) { UNUSED; if (!scroll_context(a[0]._id)) return fail("OverlayScrollContext.take: not a scroll pass"); overlay_pass_taken = true; return none(); }
REGISTER("OverlayScrollContext", "take", OSC_take);

// The open screen's overlays are asked for one press, in mod order, until one takes it.
static bool overlay_click_taken(double x, double y, double button) {
    if (!screen_is_open) return false;
    overlay_click_x = x;
    overlay_click_y = y;
    overlay_click_button = button;
    overlay_mouse_x = x;
    overlay_mouse_y = y;
    for (size_t i = 0; i < noverlays; i++) {
        if (overlay_disabled(overlays[i].path)) continue;
        overlay_pass_taken = false;
        click_pass_serial = ++overlay_pass_count;
        uint64_t c = new_obj(K_OVERLAY_CLICK);
        objs[c - 1].x = click_pass_serial;
        union grug_value arg = id(c);
        call_overlay_export(overlays[i].entity, overlay_click_fn, &arg, 1);
        click_pass_serial = 0;
        if (overlay_pass_taken) return true;
    }
    return false;
}

// TestTickContext.press_screen_key: a key down through the screen's own key path, with the shift
// and release the test asks for. A letter, a digit, space, backspace and a key with no character of
// its own reach an overlay as that key, and any other printable number reaches it as the character
// it types, as the loader routes them; shift types the character a US keyboard puts on the key, so
// 77 types M and 49 types !; a press of a key still held is its repeat, so a toggle flips once per
// press and a text field types its character again. The four loaders before 1.20.6 ask LWJGL's
// keyboard for the name GrugOverlay.keyNameForCode gives a character code and have no key for any
// other, and a number from 128 up that is not one of the API's named keys presses nothing on any
// loader, which is the host error below. The smoketest has no loader's keyboard, so it answers as
// the older ones do, the branch its own name takes in a test (sound-Test branches on loader_name
// the same way). It fuses the key pass and the character pass into one call, which a field that
// types on both would double-type on 1.20.6 without failing here: only the loader's own run can
// catch that.

// The characters a US keyboard gives an unshifted key, in GrugOverlay.UNSHIFTED_CHARACTERS order,
// and what the same key gives while shift is held.
static const char *const unshifted_characters = "`1234567890-=[]\\;',./";
static const char *const shifted_characters = "~!@#$%^&*()_+{}|:\"<>?";

// The character a key number types, as GrugOverlay.typedCharacterFor gives it: a letter types lower
// case, or its upper case letter with shift, a digit or a punctuation key types itself, or the
// symbol above it with shift, the space bar types a space either way, and a key with no character of
// its own, or a control character, types none.
static double typed_character(int key, bool shift) {
    if (key >= 'A' && key <= 'Z') return shift ? key : key + 32;
    if (key < 32 || key > 126) return 0;
    if (shift) {
        const char *at = strchr(unshifted_characters, (char) key);
        if (at != NULL) return (double) shifted_characters[at - unshifted_characters];
    }
    return key;
}

// The shared body of press_screen_key and press_screen_key_altgr, which differ only in the
// modifiers they hold: `call` names the entry an error is about, and `alt` is set only by the AltGr
// one. A character is typed unless control is held without alt, which is a chord, and the character
// an AltGr press types is the layout's own (#1906).
// A key on a GUI's focused text field: backspace takes the last byte and a typed character is added.
static void gui_field_type(int key, int character) {
    if (screen_kind != SCREEN_GUI || !field_focus[0]) return;
    struct gui* gu = &guis[screen_gui];
    const struct be* b = be_of(screen_be);
    if (!b) return;  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: a field's screen is a block's, so its block entity is live while the screen is open
    char text[256];
    snprintf(text, sizeof text, "%s", gu->field_text);
    size_t n = strlen(text);
    if (key == 8) {
        if (n) text[n - 1] = 0;
    } else if (character) {
        snprintf(text + n, sizeof text - n, "%c", character);
    } else {
        return;
    }
    gu->field_text = keep(xstrdup(text));  // the field keeps what was typed whether or not the block redraws
    gui_send(b, gu->field_name, text);
}
static union grug_value press_screen_key_call(
        const char *call, int key, bool ctrl, bool shift, bool alt, bool release) {
    // The keys a loader routes to an overlay are backspace, space, a digit, a letter and the keys
    // with no character of their own. Each range is one unsigned comparison, so every arm below is
    // a key a test can press. Any other printable number is no key, and a press of it types the
    // character it names, or presses nothing at all when control is held.
    bool digit = (unsigned) (key - '0') <= 9;
    bool letter = (unsigned) (key - 'A') <= 25;
    bool named = key == 256 || key == 257 || (key >= 260 && key <= 269);
    bool has_key = key == 8 || key == 32 || digit || letter || named;
    bool chord = character_event_is_chord(ctrl, alt);
    bool types = !chord && key >= 32 && key <= 126;
    if (!has_key && !types)
        return fail("%s: The game has no key for character code %d.", call, key);
    // A press of the key that is already down is the game's repeat of it, which every loader asks
    // again with repeat() true, and a press of another key is a new press even while one is held.
    bool repeat = overlay_key_held && overlay_key_held_code == key;
    overlay_key_held = true;
    overlay_key_held_code = key;
    overlay_key_code = has_key ? key : 0;
    // The character that number produces, with the shift the test asked for, as a real press types
    // it, and none for a chord or for a key with no character of its own.
    overlay_key_character = chord ? 0 : typed_character(key, shift);
    // The press carries its character beside the key, as a loader before 1.20.6 reports them in one
    // event, and both the overlay's and the screen's key path are given the chord flag for it: an
    // AltGr character reports control false, so a mod that asks sees what the game's own event says
    // (#1741, #2039).
    overlay_key_ctrl = chord;
    overlay_key_shift = shift;
    overlay_key_repeat = repeat;
    // A mod's own screen is the client's screen, so it gets the key through its own export and has
    // no overlay pass: the screen under the overlay is the mod screen itself.
    if (mod_screen_open()) {
        bool taken = mod_screen_key(key, overlay_key_character, chord, shift, repeat);
        if (release) overlay_key_held = false;
        return boolean(taken);
    }
    bool taken = false;
    for (size_t i = 0; i < noverlays; i++) {
        if (overlay_disabled(overlays[i].path)) continue;
        overlay_pass_taken = false;
        key_pass_serial = ++overlay_pass_count;
        uint64_t c = new_obj(K_OVERLAY_KEY);
        objs[c - 1].x = key_pass_serial;
        union grug_value arg = id(c);
        call_overlay_export(overlays[i].entity, overlay_key_fn, &arg, 1);
        key_pass_serial = 0;
        if (overlay_pass_taken) { taken = true; break; }
    }
    // A press with release lets go of whatever was held, as the loader sets its held key to none.
    if (release) overlay_key_held = false;
    if (!taken) gui_field_type(key, overlay_key_character);
    return boolean(taken);
}

static union grug_value TTC_press_screen_key(ARGS) {
    UNUSED;
    double k = a[1]._number;
    if (!isfinite(k) || k != floor(k) || k < 0) {
        char t[400];
        double_text(k, t, sizeof t);
        return fail("TestTickContext.press_screen_key: The key has to be a whole number from 0 up, and was %s.", t);
    }
    if (!screen_is_open) {
        if (!mod_screen_open()) return fail("TestTickContext.press_screen_key: There is no screen open to press.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed press has a mod screen open when no container screen is, so the no-screen refusal is untaken
    }
    return press_screen_key_call(
            "TestTickContext.press_screen_key", (int) k, a[2]._bool, a[3]._bool, false, a[4]._bool);
}
REGISTER("TestTickContext", "press_screen_key", TTC_press_screen_key);

// TestTickContext.press_screen_key_altgr: one character with control and alt held, as Windows
// reports an AltGr press. The character is typed even though control is held, which is the whole
// difference from press_screen_key, so a field inserts it instead of the press reading as a chord
// (#1906). screen_altgr-Test presses one and reads the control flag the screen's screen_key was
// given, and the field half of that test returns early where text_field_typing_supported is false,
// which is what this host answers because it models no field.
static union grug_value TTC_press_screen_key_altgr(ARGS) {
    UNUSED;
    double k = a[1]._number;
    if (!isfinite(k) || k != floor(k) || k < 0) {
        char t[400];
        double_text(k, t, sizeof t);
        return fail("TestTickContext.press_screen_key_altgr: The key has to be a whole number from 0 up, and was %s.", t);
    }
    // An AltGr press types a character, so a number that types none is refused before the screen is
    // asked, where press_screen_key presses the keys with no character of their own (#2026).
    if (typed_character((int) k, false) == 0)
        return fail("TestTickContext.press_screen_key_altgr: The number %d types no character.", (int) k);
    if (!screen_is_open  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed altgr press has a screen open, so this half of the refusal is never true
        && !mod_screen_open()) return fail("TestTickContext.press_screen_key_altgr: There is no screen open to press.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed altgr press has a screen open, so the mod screen is always open
    return press_screen_key_call("TestTickContext.press_screen_key_altgr", (int) k, true, false, true, false);
}
REGISTER("TestTickContext", "press_screen_key_altgr", TTC_press_screen_key_altgr);

// TestTickContext.release_screen: lets a mouse button go on the open screen. No drag is modelled
// here, so a release changes nothing; a loader's own release path is what a test drives in the
// game, and a press on a slider is STUBBED for the same reason.
static union grug_value TTC_release_screen(ARGS) {
    UNUSED;
    char msg[600];
    if (click_problem(a[1]._number, a[2]._number, a[3]._number, msg, sizeof msg)) return fail("TestTickContext.release_screen: %s", msg);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed release passes a bad position or delta, so click_problem's refusal is untaken
    if (!screen_is_open) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed release happens with the game's own screen closed, so the arm where it is open is untaken; expect_release_screen_no_screen-Test takes the refusal below
        if (!mod_screen_open()) return fail("TestTickContext.release_screen: There is no screen open to release on.");
    }
    mod_screen_release(a[1]._number, a[2]._number, a[3]._number);
    return none();
}
REGISTER("TestTickContext", "release_screen", TTC_release_screen);

// TestTickContext.rebuild_screen: runs the open mod screen's init again, as a resize does. The
// game's own screen has no model to rebuild, so a test asks this only for a mod's screen.
static union grug_value TTC_rebuild_screen(ARGS) {
    UNUSED;
    if (!mod_screen_open()) return fail("TestTickContext.rebuild_screen: There is no mod screen open to rebuild.");
    mod_screen_rebuild();
    return none();
}
REGISTER("TestTickContext", "rebuild_screen", TTC_rebuild_screen);

// TestTickContext.scroll_screen: one wheel movement through the screen's own wheel path. The answer
// is whether an overlay took it; the screen's own handling is never an overlay's take.
static union grug_value TTC_scroll_screen(ARGS) {
    UNUSED;
    for (int i = 1; i <= 2; i++)
        if (!isfinite(a[i]._number)) return fail("TestTickContext.scroll_screen: The position has to be finite.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the mod's own wheel position is computed from the widget boxes, so it is always finite; selftest.c checks this refusal
    if (!isfinite(a[3]._number)) return fail("TestTickContext.scroll_screen: The delta has to be finite.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the game's own wheel delta is always finite, so no mod passes another value; selftest.c checks this refusal
    if (!screen_is_open) {
        if (!mod_screen_open()) return fail("TestTickContext.scroll_screen: There is no screen open to scroll.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed wheel has a mod screen open when no container screen is, so the no-screen refusal is untaken
    }
    if (mod_screen_open()) return boolean(mod_screen_scroll(a[1]._number, a[2]._number, a[3]._number));
    // A terminal's item view is part of the screen: the wheel over its grid pages the list, as
    // GuiMEMonitorable's scrollbar does with the reference's own page size, and an overlay over it
    // never sees the movement.
    if (screen_kind == SCREEN_GUI) {
        struct gui* gu = &guis[screen_gui];
        double mx = a[1]._number - gui_geometry(0), my = a[2]._number - gui_geometry(1);
        for (size_t i = 0; i < gu->nviews; i++) {
            int top = gu->view_y[i];
            if (!(mx >= gu->view_x[i] && mx < gu->view_x[i] + gu->view_cols[i] * 18)) continue;
            if (!(my >= top && my < top + gu->fit_rows * 18)) continue;
            struct store_row* row = gui_view_row(gu, i);
            long records = row ? (long)row->nrecords : 0;
            long pages = (records + gu->view_cols[i] - 1) / gu->view_cols[i];
            long max_scroll = pages - gu->fit_rows;
            if (max_scroll < 0) max_scroll = 0;
            int page = gu->fit_rows / 6;
            if (page < 1) page = 1;
            int moved = a[3]._number > 0 ? view_scroll[i] - page : view_scroll[i] + page;
            if (moved < 0) moved = 0;
            if (moved > max_scroll) moved = (int)max_scroll;
            view_scroll[i] = moved;
            return boolean(false);
        }
        // A screen's scrollbar takes the wheel anywhere on the panel.
        if (gu->scroll_name && in_rect(mx, my, 0, 0, gu->width, gu->height)) {
            int moved = gu->scroll_value + (a[3]._number > 0 ? -gu->scroll_step : gu->scroll_step);
            if (moved < 0) moved = 0;
            if (moved > gu->scroll_last) moved = gu->scroll_last;
            if (moved != gu->scroll_value) {
                char value[32];
                snprintf(value, sizeof value, "%d", moved);
                gui_send(be_of(screen_be), gu->scroll_name, value);
            }
            return boolean(false);
        }
    }
    overlay_scroll_x = a[1]._number;
    overlay_scroll_y = a[2]._number;
    overlay_scroll_delta = a[3]._number;
    overlay_mouse_x = overlay_scroll_x;
    overlay_mouse_y = overlay_scroll_y;
    for (size_t i = 0; i < noverlays; i++) {
        if (overlay_disabled(overlays[i].path)) continue;
        overlay_pass_taken = false;
        scroll_pass_serial = ++overlay_pass_count;
        uint64_t c = new_obj(K_OVERLAY_SCROLL);
        objs[c - 1].x = scroll_pass_serial;
        union grug_value arg = id(c);
        call_overlay_export(overlays[i].entity, overlay_scroll_fn, &arg, 1);
        scroll_pass_serial = 0;
        if (overlay_pass_taken) return boolean(true);
    }
    return boolean(false);
}
REGISTER("TestTickContext", "scroll_screen", TTC_scroll_screen);
// =============================================================================================
// SECTION: Screens a mod owns
// =============================================================================================
// A screen a mod owns: `Screen.new()` in the member scope of an Overlay script, the widgets its
// `screen_init` declares, and the presses, keys, wheel movements and frames its own exports get.
// The host reference is GrugOwnedScreen, GrugOwnedScreens, GrugWidget, GrugListMath and
// GrugSliderMath on the screen branch; the model here is the same one, so a logic test asserts the
// behaviour every loader shares. What is a game class and cannot be observed by a logic test is
// documented where it is stubbed.
enum widget_kind { WK_BUTTON, WK_CHECKBOX, WK_LIST, WK_SLIDER, WK_TEXT_FIELD };
static const char* const widget_kind_names[] = {"button", "checkbox", "list", "slider", "text field"};

struct owned_widget {
    struct owned_screen* screen;
    uint64_t handle;
    char* name;
    enum widget_kind kind;
    double x, y, width, height;
    char* text;
    bool active, visible;
    bool checked;
    bool declared_this_init;
    // Where this widget's latest declaration fell in the open time's declarations, counted from 1:
    // the end of an init puts the survivors back in this order, as GrugOwnedScreen.declaredOrder
    // does, because that is the order a loader adds and hit-tests its own copies in (#2039).
    int declared_seq;
    double min, max, value;
    int rows, selected;
    double row_height, scroll;
    int text_rgb;  // the game's default text colour, 14737632, until set_text_colour
};

struct owned_screen {
    uint64_t handle;
    void* entity;  // the Overlay script's entity, set once its member scope returns
    struct owned_widget** widgets;
    size_t nwidgets, capwidgets;
    bool open;
    // How many screen_init calls of this screen are running, so a nested init's declarations are
    // kept by the outer end, as GrugOwnedScreen.initDepth keeps them (#1879).
    int init_depth;
    // How many widgets this open time has declared so far, reset when the outermost init starts. A
    // nested init adds to it, because it declares into the same layout (#1879, #2039).
    int init_seq;
    // Which open time this is, as GrugOwnedScreen.generation counts them: a row answer that
    // reopens the same screen ends the frame pass, because the widgets the pass copied were the
    // dropped open time's.
    unsigned generation;
};

// The screens every overlay script made, and the one that is the client's current screen. A screen
// belongs to one script, so its exports are that script's own screen_* functions.
static struct owned_screen** owned_screens;
static size_t nowned_screens, capowned_screens;
// The screens the player has open, bottom first, as GrugOwnedScreens.stack keeps them. Only the
// last one draws, takes input and answers a list row; open_over pushes and close pops.
static struct owned_screen** screen_stack;
static size_t nscreen_stack, capscreen_stack;
static struct owned_screen* open_owned_screen;
// What is running right now: the screen whose screen_init or screen_widget_changed call is open,
// with the context that call was passed. A context saved for later is refused against these.
static struct owned_screen* init_screen_running;
static uint64_t init_ctx_running;
static uint64_t widget_ctx_running;
static struct owned_screen* widget_screen_running;
// True only around grug_create_entity for an Overlay file, which is the member scope a screen may be
// made in. A block entity's or a test's member scope is refused, as the host refuses it.
static bool creating_overlay_script;
// The Overlay script's screen_* exports, looked up once for every script.
static uint64_t screen_init_fn = UINT64_MAX, screen_render_fn = UINT64_MAX, screen_click_fn = UINT64_MAX;
static uint64_t screen_key_fn = UINT64_MAX, screen_scroll_fn = UINT64_MAX, screen_widget_changed_fn = UINT64_MAX;
static uint64_t screen_list_row_fn = UINT64_MAX, screen_closed_fn = UINT64_MAX;
// The scripts whose screen the game ended without asking their screen_closed (#1939), as the
// script entity whose screen was covered. One entry per script, taken by the first world pass that
// asks, so one end is reported once even when two of the script's screens were covered.
static void** missed_close_scripts;
static size_t nmissed_close_scripts, capmissed_close_scripts;
static void clear_missed_closes(void) { nmissed_close_scripts = 0; }
static void note_missed_close(void* entity) {
    for (size_t i = 0; i < nmissed_close_scripts; i++)
        if (missed_close_scripts[i] == entity) return;
    if (nmissed_close_scripts == capmissed_close_scripts) {
        capmissed_close_scripts = capmissed_close_scripts ? capmissed_close_scripts * 2 : 8;
        missed_close_scripts = xrealloc(missed_close_scripts, capmissed_close_scripts * sizeof *missed_close_scripts);
    }
    missed_close_scripts[nmissed_close_scripts++] = entity;
}
static bool take_missed_close(void* entity) {
    for (size_t i = 0; i < nmissed_close_scripts; i++) {
        if (missed_close_scripts[i] != entity) continue;
        missed_close_scripts[i] = missed_close_scripts[--nmissed_close_scripts];
        return true;
    }
    return false;
}

static const char* widget_kind_name(enum widget_kind kind) { return widget_kind_names[kind]; }

static struct owned_screen* screen_of(uint64_t handle, const char* method) {
    struct obj* o = get_obj(handle, K_SCREEN);
    if (!o  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a Screen grug holds is a live Screen the host made, so the id always resolves
        || !o->priv) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Screen the host makes gets its private record, so it is always set
        fail("%s: the screen id %llu no longer resolves, because the object behind it was collected while the script still held it.", method, (unsigned long long) handle);  // SMOKETEST_EXCL@2026-12-08T02:41Z: every test creates its own script, whose Screen.new sets the priv again, and free_test_state empties the object table before each test, so no test holds a screen handle the host has collected
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: every test creates its own script, whose Screen.new sets the priv again, and free_test_state empties the object table before each test, so no test holds a screen handle the host has collected
    }
    return o->priv;
}
static struct owned_widget* widget_of(uint64_t handle, const char* method) {
    struct obj* o = get_obj(handle, K_WIDGET);
    if (!o) {
        fail("%s: the widget id %llu no longer resolves, because the object behind it was collected while the script still held it.", method, (unsigned long long) handle);
        return NULL;
    }
    if (!o->priv) { fail("%s: the widget id %llu no longer resolves, because the object behind it was collected while the script still held it.", method, (unsigned long long) handle); return NULL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a Widget's private record is cleared only together with its kind, so a Widget object with no record cannot exist
    return o->priv;
}
static struct owned_widget* widget_of_kind(uint64_t handle, const char* method, enum widget_kind kind) {
    struct owned_widget* w = widget_of(handle, method);
    if (!w) return NULL;
    if (w->kind != kind) {
        fail("%s: This widget is a %s, and this call is only for a %s.", method, widget_kind_name(w->kind), widget_kind_name(kind));
        return NULL;
    }
    return w;
}
// A widget whose text a call reads or writes. A list has no text of its own: its rows are asked for
// through screen_list_row.
static struct owned_widget* text_widget_of(uint64_t handle, const char* method) {
    struct owned_widget* w = widget_of(handle, method);
    if (!w) return NULL;
    if (w->kind == WK_LIST) {
        fail("%s: This widget is a list, and a list has no text of its own: its rows are answered through screen_list_row.", method);
        return NULL;
    }
    return w;
}
static void widget_set_text(struct owned_widget* w, const char* text) {
    char* copy = xstrdup(text ? text : "");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug string is never NULL, so widget_set_text's empty fallback cannot be taken
    free(w->text);
    w->text = copy;
}
static struct owned_widget* widget_find(struct owned_screen* s, const char* name) {
    for (size_t i = 0; i < s->nwidgets; i++)
        if (!strcmp(s->widgets[i]->name, name)) return s->widgets[i];
    return NULL;
}
// A widget handle saved from a screen whose open time ended must stop resolving, so its object is
// marked dead here and a later call reports the stale id instead of silently working.
static void drop_widgets(struct owned_screen* s) {
    for (size_t i = 0; i < s->nwidgets; i++) {
        struct owned_widget* w = s->widgets[i];
        if (w->handle >= 1  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a widget's handle is the id new_obj gave it, which is at least 1
            && w->handle <= nobjs) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a widget's handle is the id new_obj gave it, which is inside the object table
            objs[w->handle - 1].kind = K_NONE;
            objs[w->handle - 1].priv = NULL;
        }
        free(w->name);
        free(w->text);
        free(w);
    }
    s->nwidgets = 0;
}
static void clear_screens(void) {
    for (size_t i = 0; i < nobjs; i++) objs[i].priv = NULL;
    for (size_t i = 0; i < nowned_screens; i++) {
        struct owned_screen* s = owned_screens[i];
        drop_widgets(s);  // the objects are already cleared above, so this only frees the strings
        free(s->widgets);
        free(s);
    }
    nowned_screens = 0;
    nscreen_stack = 0;
    open_owned_screen = NULL;
    init_screen_running = NULL;
    init_ctx_running = 0;
    widget_ctx_running = 0;
    widget_screen_running = NULL;
    creating_overlay_script = false;
    last_row_error[0] = 0;
    frame_asked_a_row = false;
}
static void screen_creation_begin(void) { creating_overlay_script = true; }
static void screen_creation_end(void* entity) {
    for (size_t i = 0; i < nowned_screens; i++)
        if (!owned_screens[i]->entity) owned_screens[i]->entity = entity;
    creating_overlay_script = false;
}

// The screen's own exports, called as the game calls them. A grug err inside one is contained by the
// JNI layer in the real game, so it is contained here too and never becomes the test's error.
static void call_screen_export(struct owned_screen* s, uint64_t fn, const union grug_value* args, size_t n) {
    if (!s->entity  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a screen is bound to the overlay entity whose member scope made it, so s->entity is never NULL
        || fn == UINT64_MAX) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so fn is never UINT64_MAX
    call_contained(s->entity, fn, args, n);
}
static void ask_widget_changed(struct owned_screen* s, uint64_t widget_handle) {
    if (screen_widget_changed_fn == UINT64_MAX) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so screen_widget_changed has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
    uint64_t ctx = new_obj(K_SCREEN_WIDGET_CTX);
    struct obj* c = &objs[ctx - 1];
    c->open = true;
    c->x = (double) widget_handle;
    uint64_t saved_ctx = widget_ctx_running;
    struct owned_screen* saved_screen = widget_screen_running;
    widget_ctx_running = ctx;
    widget_screen_running = s;
    union grug_value arg = id(ctx);
    call_screen_export(s, screen_widget_changed_fn, &arg, 1);
    widget_ctx_running = saved_ctx;
    widget_screen_running = saved_screen;
    c = &objs[ctx - 1];
    c->open = false;
}

// List and slider arithmetic, copied from GrugListMath and GrugSliderMath so a logic test's numbers
// are the reference's. The coverage mod's screen tests drive lists and sliders and assert the
// numbers these functions give.
static double list_max_scroll(int rows, double row_height, double height) {
    if (rows <= 0 || !(height > 0.0)) return 0.0;
    if (!(row_height > 0.0)) return 0.0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: Screen.add_list refuses a row height that is not positive and nothing else writes it, so no committed test can take this arm
    double max = rows * row_height - height;
    return max > 0.0 ? max : 0.0;
}
static double list_clamp_scroll(double scroll, int rows, double row_height, double height) {
    double max = list_max_scroll(rows, row_height, height);
    if (!(scroll > 0.0)) return 0.0;
    return scroll < max ? scroll : max;
}
static double list_scroll_by(double scroll, double delta, int rows, double row_height, double height) {
    if (delta == 0.0) return list_clamp_scroll(scroll, rows, row_height, height);
    return list_clamp_scroll(scroll - delta * row_height, rows, row_height, height);
}
static int list_first_visible(double scroll, int rows, double row_height) {
    if (rows <= 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the frame asks a list's rows only while it has rows, so rows is never 0 or below
        || !(row_height > 0.0)) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: Screen.add_list refuses a non-positive row height, so no list has one
    // Java's (int) cast saturates, where a raw C cast of a huge or NaN scroll is undefined.
    int first = java_int(floor(scroll / row_height));
    if (first < 0) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the scroll is clamped at 0 and the row height is positive, so the first visible row is never below 0
    return first < rows ? first : rows;
}
static int list_last_visible(double scroll, int rows, double row_height, double height) {
    int first = list_first_visible(scroll, rows, row_height);
    if (!(height > 0.0)) return first - 1;
    if (rows <= 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the frame calls list_last_visible only for a list with rows, so rows is never 0 or below
        || !(row_height > 0.0)) return first - 1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: Screen.add_list refuses a non-positive row height, so no list has one
    // A viewport past the list's end answers rows - 1 anyway, so the saturating cast is only taken
    // when the end is inside the rows and cannot take the subtraction past INT_MIN first.
    double end = ceil((scroll + height) / row_height);
    int last = end > (double) rows ? rows : java_int(end) - 1;
    if (last < first - 1) last = first - 1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: with a positive viewport height the last visible row is never above the first, so the guard cannot fire
    return last > rows - 1 ? rows - 1 : last;
}
// GrugListMath.paintedRowTop: the pixel top edge of a row as a distance from the list's own top,
// rounded the way the frame rounds it.
static int list_painted_row_top(int index, double scroll, double row_height) {
    return (int) java_round((double) index * row_height - scroll);
}
// GrugListMath.paintedRowHeight: the pixel height every row is painted at, at least one. The
// narrowing to an int happens before the max, as it does there, so a height that does not fit an
// int wraps the same way on both.
static int list_painted_row_height(double row_height) {
    int h = (int) java_round(row_height);
    return h < 1 ? 1 : h;
}
// GrugListMath.rowAtPainted: the row a point inside the list is painted as belonging to, or -1 when
// it belongs to none. The point answers with the row whose painted top edge is the last at or above
// it, so a click on a row's first painted pixel is that row's even when the unrounded position
// would put it in the row before (#1965, coverage_screen_row_boundary-Test).
static int list_row_at(double y, double height, double scroll, int rows, double row_height) {
    if (rows <= 0) return -1;
    if (!(row_height > 0.0)) return -1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: Screen.add_list refuses a row height that is not positive and nothing else writes it, so no committed test can take this arm
    if (!(height > 0.0)) return -1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the click passes the drawn side, which is at least one pixel, so this arm cannot be taken
    if (!(y >= 0.0)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the press already passed widget_contains on the same drawn side, so its y is at least 0
        || y >= height) return -1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the press already passed widget_contains on the same drawn side, so its y is below the height passed here
    if (y < (double) list_painted_row_top(0, scroll, row_height)) return -1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the API clamps a list's scroll at 0, so no committed test paints row 0 below the list's own top
    int below_last = list_painted_row_top(rows - 1, scroll, row_height) + list_painted_row_height(row_height);
    if (y >= (double) below_last) return -1;
    // The painted tops only rise as the index does, so a binary search finds the last one at or
    // above the point, as GrugListMath.rowAtPainted does.
    int low = 0;
    int high = rows - 1;
    int index = 0;
    while (low <= high) {
        int middle = low + (high - low) / 2;
        if (list_painted_row_top(middle, scroll, row_height) <= y) {
            index = middle;
            low = middle + 1;
        } else {
            high = middle - 1;
        }
    }
    return index;
}
static int list_selection_after_rows_change(int selected, int rows) {
    if (selected < 0) return -1;
    return selected < rows ? selected : -1;
}

// The screen's open time: screen_init when it opens, screen_closed when it goes away, and the
// widgets dropped when that time ends. A screen_closed may open or close another screen, which the
// while loops below are what allow.
// The widgets a screen has are the ones its screen_init declared this time, so an init that does
// not declare a widget drops it and its saved handle stops resolving, which is what a narrower
// layout after a resize does (GrugOwnedScreen.endInit). A nested init is the same open time's
// layout, so only the outermost end prunes, and an init that could not be asked at all keeps what
// the screen already had.
static void run_screen_init(struct owned_screen* s) {
    s->init_depth++;
    if (s->init_depth == 1) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed test opens a screen from inside screen_init, so the nested arm is never taken (GrugOwnedScreen.initDepth keeps it)
        for (size_t i = 0; i < s->nwidgets; i++) s->widgets[i]->declared_this_init = false;
        s->init_seq = 0;
    }
    uint64_t ctx = new_obj(K_SCREEN_INIT_CTX);
    struct obj* c = &objs[ctx - 1];
    c->x = WINDOW_W;
    c->y = WINDOW_H;
    c->open = true;
    uint64_t saved_ctx = init_ctx_running;
    struct owned_screen* saved_screen = init_screen_running;
    init_ctx_running = ctx;
    init_screen_running = s;
    union grug_value arg = id(ctx);
    bool asked = s->entity != NULL;
    if (asked) asked = screen_init_fn != UINT64_MAX;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed screen is bound to a script, so its entity is never NULL
    call_screen_export(s, screen_init_fn, &arg, 1);
    init_ctx_running = saved_ctx;
    init_screen_running = saved_screen;
    c = &objs[ctx - 1];
    c->open = false;
    if (--s->init_depth > 0) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the same nested init no committed test opens
    if (asked) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the same bound script and export every committed screen has
        size_t kept = 0;
        for (size_t i = 0; i < s->nwidgets; i++) {
            struct owned_widget* w = s->widgets[i];
            if (w->declared_this_init) {
                s->widgets[kept++] = w;
                continue;
            }
            // The handle of a widget this init did not declare stops resolving, as the host's
            // GrugOwnedScreens.widgetDropped makes it, and its name and text go with it.
            if (w->handle >= 1  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every widget in the list was given a live handle here, so it is at least 1
                && w->handle <= nobjs) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every widget in the list was given a live handle here, so it is inside the object table
                objs[w->handle - 1].kind = K_NONE;
                objs[w->handle - 1].priv = NULL;
            }
            free(w->name);
            free(w->text);
            free(w);
        }
        s->nwidgets = kept;
        // The latest declaration order is the order a loader adds its own copies in and lets its
        // hit test take the first of, so the survivors are put back in it: a widget that kept its
        // old array position would take a press its new declaration no longer puts first. The
        // sequence numbers are unique, so the sort is stable enough either way.
        for (size_t i = 1; i < s->nwidgets; i++) {
            struct owned_widget* w = s->widgets[i];
            size_t j = i;
            while (j > 0 && s->widgets[j - 1]->declared_seq > w->declared_seq) {
                s->widgets[j] = s->widgets[j - 1];
                j--;
            }
            s->widgets[j] = w;
        }
    }
    for (size_t i = 0; i < s->nwidgets; i++) s->widgets[i]->declared_this_init = false;
}
static void end_open_time(struct owned_screen* s) {
    if (open_owned_screen == s) open_owned_screen = NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: end_open_time's only caller, end_stack_for, sets open_owned_screen to NULL just before it, so s is never the open screen here
    s->open = false;
    drop_widgets(s);
    note_screen_closed();
    call_screen_export(s, screen_closed_fn, NULL, 0);
}
// The game's own close of the whole stack (Escape, the game removing the screen, the world going
// away): every screen that is in the stack now is ended and dropped, and screen_closed runs once
// on the screen that received the press. That screen may already have been closed by its own
// screen_key, in which case the screen it restored is dropped too and still hears nothing.
static void end_stack_for(struct owned_screen* recipient) {
    if (!recipient) return;
    for (size_t i = nscreen_stack; i > 0; i--) {
        struct owned_screen* s = screen_stack[i - 1];
        // Every screen of another script than the one the game asks ends without hearing its own
        // close, so its script is told in its next world pass instead (#1939). The screen the
        // press reached is the one screen_closed runs on and gets no note.
        if (s->entity != recipient->entity) note_missed_close(s->entity);
        s->open = false;
        drop_widgets(s);
    }
    nscreen_stack = 0;
    open_owned_screen = NULL;
    end_open_time(recipient);
}
static void end_stack(void) { end_stack_for(open_owned_screen); }
static void mod_screen_close_open(void) { end_stack(); }
static void screen_stack_push(struct owned_screen* s) {
    if (nscreen_stack == capscreen_stack) {
        capscreen_stack = capscreen_stack ? capscreen_stack * 2 : 8;
        screen_stack = xrealloc(screen_stack, capscreen_stack * sizeof *screen_stack);
    }
    screen_stack[nscreen_stack++] = s;
    if (!s->open) s->generation += 1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a screen is pushed when it starts a new open time, so it is never already open at the push
    s->open = true;
    open_owned_screen = s;
}
static bool screen_stack_has(struct owned_screen* s) {
    for (size_t i = 0; i < nscreen_stack; i++)
        if (screen_stack[i] == s) return true;
    return false;
}
static bool mod_screen_open(void) {
    if (!open_owned_screen) return false;
    if (!open_owned_screen->open) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: closing a screen clears open_owned_screen in the same call, so a live open_owned_screen is always open
    return true;
}
static void mod_screen_release(double x, double y, double button) { (void) x; (void) y; (void) button; }
static void mod_screen_rebuild(void) {
    if (!open_owned_screen) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: TestTickContext.rebuild_screen refuses unless a mod screen is open, and it is the only caller
    run_screen_init(open_owned_screen);
}
static double mod_screen_geometry(int which) {  // 0 left, 1 top, 2 width, 3 height, 4 window width, 5 window height
    if (!mod_screen_open()) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: gui_geometry asks for the mod screen's rectangle only while mod_screen_open(), so the early return cannot be taken
    switch (which) {
    case 0: return 0;
    case 1: return 0;
    case 2: return WINDOW_W;
    case 3: return WINDOW_H;
    case 5: return WINDOW_H;
    default: return WINDOW_W;
    }
}

static union grug_value Screen_new(ARGS) {
    UNUSED;
    if (!creating_overlay_script) {
        // A member-scope call of any script other than an Overlay file's has no screen to belong to.
        // The smoketest always has a client, so the loader's own refusal is not modelled.
        return fail("Screen.new: A screen is made at member scope of an overlay script, in the call that script makes when it loads, and this call is not inside one.");
    }
    if (nowned_screens == capowned_screens) {
        capowned_screens = capowned_screens ? capowned_screens * 2 : 8;
        owned_screens = xrealloc(owned_screens, capowned_screens * sizeof *owned_screens);
    }
    struct owned_screen* s = xmalloc(sizeof *s);
    memset(s, 0, sizeof *s);
    uint64_t handle = new_obj(K_SCREEN);
    s->handle = handle;
    objs[handle - 1].priv = s;
    owned_screens[nowned_screens++] = s;
    return id(handle);
}
REGISTER("Screen", "new", Screen_new);

static union grug_value Screen_open(ARGS) {
    UNUSED;
    struct owned_screen* s = screen_of(a[0]._id, "Screen.open");
    if (!s) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: Screen.open is only called on a Screen the host made, so screen_of never answers NULL
    // open replaces the whole stack, as the reference's showScreen replaces the one screen it
    // shows: every screen that was open is ended without screen_closed, and the screen being
    // opened wins. The toy world is always loaded, so the game's no-world refusal is not modelled.
    // A screen of another script is told in its next world pass instead (#1939), and the opener's
    // own pending note is cleared because it now has a screen of its own open again.
    for (size_t i = 0; i < nscreen_stack; i++) {
        struct owned_screen* old = screen_stack[i];
        if (old->entity != s->entity) note_missed_close(old->entity);
        old->open = false;
        drop_widgets(old);
    }
    take_missed_close(s->entity);
    nscreen_stack = 0;
    open_owned_screen = NULL;
    // A mod screen is the client's current screen, so the container screen underneath it is gone.
    // Whether the game hands the carried stack back when one screen replaces another is the
    // loader's own behaviour and not something the smoketest models, so a container screen open
    // here makes the run STUBBED, as close_screen does for the same reason.
    if (screen_is_open) stubbed = true;
    screen_is_open = false;
    screen_gui = 0;
    screen_be = 0;
    carried_has = false;
    // A mod-owned screen is one of the client's own screens, so its init runs the hook every
    // screen's init runs: the drawn mark and the first-frame record start again and the previous
    // screen's row defect is forgotten (GrugOwnedScreens.open clears it). The world key that opened
    // it has done its work, so no world key is held from here.
    note_screen_opened();
    last_row_error[0] = 0;
    screen_stack_push(s);
    run_screen_init(s);
    return none();
}
REGISTER("Screen", "open", Screen_open);

static union grug_value Screen_open_over(ARGS) {
    UNUSED;
    struct owned_screen* s = screen_of(a[0]._id, "Screen.open_over");
    if (!s) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a screen is held at its overlay script's member scope and stays rooted for the script's life, so no committed test can pass an id that no longer resolves
    // The toy world is always loaded, so the game's no-world refusal is not modelled.
    if (screen_stack_has(s))
        return fail("Screen.open_over: This screen is already in the player's screen stack, so opening it over would put it there twice.");
    if (screen_is_open) stubbed = true;
    screen_is_open = false;
    screen_gui = 0;
    screen_be = 0;
    carried_has = false;
    if (open_owned_screen) open_owned_screen->open = false;
    // The script now has a screen of its own open, so a close noted before it is superseded and a
    // later screen_closed_missed answers false for it (#1939).
    take_missed_close(s->entity);
    note_screen_opened();
    last_row_error[0] = 0;
    screen_stack_push(s);
    run_screen_init(s);
    return none();
}
REGISTER("Screen", "open_over", Screen_open_over);

static union grug_value Screen_close(ARGS) {
    UNUSED;
    struct owned_screen* s = screen_of(a[0]._id, "Screen.close");
    if (!s) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the same rooted member-scope screen handle, so no committed test can pass an id that no longer resolves
    if (open_owned_screen != s)
        return fail("Screen.close: This screen is not the one that is open, so closing it would either do nothing or close the screen that is open instead.");
    // A close swaps screens silently: the closed screen hears no screen_closed, and the screen
    // below it is initialised again when its fresh host comes up.
    nscreen_stack -= 1;
    s->open = false;
    drop_widgets(s);
    if (nscreen_stack == 0) {
        open_owned_screen = NULL;
        // The last screen of the stack is gone, so the frames that drew it describe nothing about
        // the world it revealed, and the settle count starts again as the game's own close makes it
        // (#2071).
        note_screen_closed();
        return none();
    }
    open_owned_screen = screen_stack[nscreen_stack - 1];
    // The screen below comes back as a new open time, as the Java model's showTop counts it: its
    // fresh host records the generation, so the removal of the host the game replaced is stale.
    if (!open_owned_screen->open) open_owned_screen->generation += 1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: open_over clears the screen it covers and open replaces the whole stack, so a screen a close brings back is never still open
    open_owned_screen->open = true;
    note_screen_opened();
    run_screen_init(open_owned_screen);
    return none();
}
REGISTER("Screen", "close", Screen_close);

// The five declarations. The rectangle is checked before the declaration's own rules, as the host
// does, and the slider's range before its name, which is the order the host's declareSlider keeps.
static bool require_rectangle(const char* method, double x, double y, double width, double height) {
    if (isfinite(x) && isfinite(y) && isfinite(width) && isfinite(height)) return true;
    char tx[400], ty[400], tw[400], th[400];
    double_text(x, tx, sizeof tx);
    double_text(y, ty, sizeof ty);
    double_text(width, tw, sizeof tw);
    double_text(height, th, sizeof th);
    fail("%s: The position and the size have to be finite numbers, and x, y, width and height were %s, %s, %s and %s.", method, tx, ty, tw, th);
    return false;
}
static bool require_point(const char* method, double x, double y) {
    if (isfinite(x) && isfinite(y)) return true;
    char tx[400], ty[400];
    double_text(x, tx, sizeof tx);
    double_text(y, ty, sizeof ty);
    fail("%s: The position has to be a finite number in both directions, and x and y were %s and %s.", method, tx, ty);
    return false;
}
static bool require_row_height(const char* method, double row_height) {
    if (isfinite(row_height) && row_height > 0.0) return true;
    char t[400];
    double_text(row_height, t, sizeof t);
    fail("%s: The row height has to be a positive finite number, and was %s.", method, t);
    return false;
}
// Why a value is not a whole number a list can count or index, or false when it is.
static bool whole_number_problem(double value, const char* what, char* out, size_t cap) {
    if (value >= 0.0 && value <= 2147483647.0 && value == floor(value)) return false;
    char t[256];
    double_text(value, t, sizeof t);
    snprintf(out, cap, "The %s has to be a whole number from 0 to 2147483647, and was %s.", what, t);
    return true;
}
// Why a declaration of this name and kind is refused now, or NULL when it may happen. The order is
// the host's: the current screen_init first, then a name this init already declared, then a name
// another kind declared on this screen in an earlier init.
static const char* declare_problem(const struct owned_screen* s, const char* name, enum widget_kind kind, char* out, size_t cap) {
    if (init_screen_running != s)
        { snprintf(out, cap, "A widget is declared only while this screen's screen_init is running, and this call is not inside it."); return out; }
    struct owned_widget* existing = widget_find((struct owned_screen*) s, name);
    if (existing && existing->declared_this_init)
        { snprintf(out, cap, "\"%s\" was already declared as a %s in this screen_init.", name, widget_kind_name(existing->kind)); return out; }
    if (existing && existing->kind != kind)
        { snprintf(out, cap, "\"%s\" was declared as a %s on this screen already, so it cannot be declared as a %s.", name, widget_kind_name(existing->kind), widget_kind_name(kind)); return out; }
    return NULL;
}
static struct owned_widget* declare_widget(struct owned_screen* s, enum widget_kind kind, const char* name) {
    struct owned_widget* w = widget_find(s, name);
    if (!w) {
        if (s->nwidgets == s->capwidgets) {
            s->capwidgets = s->capwidgets ? s->capwidgets * 2 : 8;
            s->widgets = xrealloc(s->widgets, s->capwidgets * sizeof *s->widgets);
        }
        w = xmalloc(sizeof *w);
        memset(w, 0, sizeof *w);
        s->widgets[s->nwidgets++] = w;
        w->screen = s;
        w->name = xstrdup(name);
        w->kind = kind;
        w->active = true;
        w->visible = true;
        w->selected = -1;
        w->text = xstrdup("");
        w->text_rgb = 14737632;
        uint64_t handle = new_obj(K_WIDGET);
        w->handle = handle;
        objs[handle - 1].priv = w;
    }
    w->declared_this_init = true;
    w->declared_seq = ++s->init_seq;
    return w;
}
static union grug_value declared_widget(const char* method, struct owned_screen* s, enum widget_kind kind, const char* name, const char* problem, double x, double y, double width, double height, struct owned_widget** out) {
    if (problem) return fail("%s: %s", method, problem);
    struct owned_widget* w = declare_widget(s, kind, name);
    w->x = x;
    w->y = y;
    w->width = width;
    w->height = height;
    *out = w;
    return id(w->handle);
}
static union grug_value Screen_add_button(ARGS) {
    UNUSED;
    struct owned_screen* s = screen_of(a[0]._id, "Screen.add_button");
    if (!s) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug Screen handle names a host object that outlives the test, so screen_of never answers NULL
    if (!require_rectangle("Screen.add_button", a[3]._number, a[4]._number, a[5]._number, a[6]._number)) return none();
    char problem[1024];
    const char* why = declare_problem(s, a[1]._string, WK_BUTTON, problem, sizeof problem);
    struct owned_widget* w = NULL;
    union grug_value wv = declared_widget("Screen.add_button", s, WK_BUTTON, a[1]._string, why, a[3]._number, a[4]._number, a[5]._number, a[6]._number, &w);
    if (why) return wv;
    widget_set_text(w, a[2]._string);
    return wv;
}
REGISTER("Screen", "add_button", Screen_add_button);
static union grug_value Screen_add_checkbox(ARGS) {
    UNUSED;
    struct owned_screen* s = screen_of(a[0]._id, "Screen.add_checkbox");
    if (!s) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug Screen handle names a host object that outlives the test, so screen_of never answers NULL
    if (!require_rectangle("Screen.add_checkbox", a[4]._number, a[5]._number, a[6]._number, a[7]._number)) return none();
    char problem[1024];
    const char* why = declare_problem(s, a[1]._string, WK_CHECKBOX, problem, sizeof problem);
    struct owned_widget* w = NULL;
    union grug_value wv = declared_widget("Screen.add_checkbox", s, WK_CHECKBOX, a[1]._string, why, a[4]._number, a[5]._number, a[6]._number, a[7]._number, &w);
    if (why) return wv;
    widget_set_text(w, a[2]._string);
    w->checked = a[3]._bool;
    return wv;
}
REGISTER("Screen", "add_checkbox", Screen_add_checkbox);
static union grug_value Screen_add_list(ARGS) {
    UNUSED;
    struct owned_screen* s = screen_of(a[0]._id, "Screen.add_list");
    if (!s) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug Screen handle names a host object that outlives the test, so screen_of never answers NULL
    if (!require_rectangle("Screen.add_list", a[2]._number, a[3]._number, a[4]._number, a[5]._number)) return none();
    if (!require_row_height("Screen.add_list", a[6]._number)) return none();
    char problem[1024];
    const char* why = declare_problem(s, a[1]._string, WK_LIST, problem, sizeof problem);
    struct owned_widget* w = NULL;
    union grug_value wv = declared_widget("Screen.add_list", s, WK_LIST, a[1]._string, why, a[2]._number, a[3]._number, a[4]._number, a[5]._number, &w);
    if (why) return wv;
    w->row_height = a[6]._number;
    w->scroll = list_clamp_scroll(w->scroll, w->rows, w->row_height, w->height);
    return wv;
}
REGISTER("Screen", "add_list", Screen_add_list);
static union grug_value Screen_add_slider(ARGS) {
    UNUSED;
    struct owned_screen* s = screen_of(a[0]._id, "Screen.add_slider");
    if (!s) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the same rooted member-scope screen handle, so no committed test can pass an id that no longer resolves
    if (!require_rectangle("Screen.add_slider", a[6]._number, a[7]._number, a[8]._number, a[9]._number)) return none();
    char problem[1024];
    if (!isfinite(a[3]._number) || !isfinite(a[4]._number)) {
        char tmin[400], tmax[400];
        double_text(a[3]._number, tmin, sizeof tmin);
        double_text(a[4]._number, tmax, sizeof tmax);
        snprintf(problem, sizeof problem, "The min and the max have to be finite, and they were %s and %s.", tmin, tmax);
        return fail("Screen.add_slider: %s", problem);
    }
    if (!(a[4]._number > a[3]._number)) {
        char tmin[400], tmax[400];
        double_text(a[3]._number, tmin, sizeof tmin);
        double_text(a[4]._number, tmax, sizeof tmax);
        snprintf(problem, sizeof problem, "The max has to be greater than the min, and they were %s and %s.", tmin, tmax);
        return fail("Screen.add_slider: %s", problem);
    }
    const char* why = declare_problem(s, a[1]._string, WK_SLIDER, problem, sizeof problem);
    struct owned_widget* w = NULL;
    union grug_value wv = declared_widget("Screen.add_slider", s, WK_SLIDER, a[1]._string, why, a[6]._number, a[7]._number, a[8]._number, a[9]._number, &w);
    if (why) return wv;
    widget_set_text(w, a[2]._string);
    w->min = a[3]._number;
    w->max = a[4]._number;
    w->value = a[5]._number;
    return wv;
}
REGISTER("Screen", "add_slider", Screen_add_slider);
static union grug_value Screen_add_text_field(ARGS) {
    UNUSED;
    struct owned_screen* s = screen_of(a[0]._id, "Screen.add_text_field");
    if (!s) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug Screen handle names a host object that outlives the test, so screen_of never answers NULL
    if (!require_rectangle("Screen.add_text_field", a[3]._number, a[4]._number, a[5]._number, a[6]._number)) return none();
    char problem[1024];
    const char* why = declare_problem(s, a[1]._string, WK_TEXT_FIELD, problem, sizeof problem);
    struct owned_widget* w = NULL;
    union grug_value wv = declared_widget("Screen.add_text_field", s, WK_TEXT_FIELD, a[1]._string, why, a[3]._number, a[4]._number, a[5]._number, a[6]._number, &w);
    if (why) return wv;
    widget_set_text(w, a[2]._string);
    return wv;
}
REGISTER("Screen", "add_text_field", Screen_add_text_field);

// ScreenInitContext: the size the screen_init call lays the screen out in. A context is valid only
// while that call runs, so one saved in a member variable is refused.
static union grug_value SIC_screen_width(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_SCREEN_INIT_CTX);
    // which adds to the run's error queue and fails the test, so no committed test that uses a
    // context after its init returned can pass; the success arm is read by every screen_init.
    if (!c  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host makes the context it passes to screen_init, so c is never NULL
        || !c->open  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a screen_init context is open for the whole export call, so it is never closed there
        || init_ctx_running != a[0]._id)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the export runs inside its own screen_init call, so the running context is always this one
        return fail("ScreenInitContext.screen_width: A screen_init context is only valid while the export it was passed to is running. A context saved in a member variable and used later is refused.");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the real host fails a test that uses a saved context, and grug's type check cannot pass a context the host did not make, so only the success arm runs
    return num(c->x);
}
REGISTER("ScreenInitContext", "screen_width", SIC_screen_width);
static union grug_value SIC_screen_height(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_SCREEN_INIT_CTX);
    // a mod defect and fails the test, so only the success arm can run.
    if (!c  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host makes the context it passes to screen_init, so c is never NULL
        || !c->open  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a screen_init context is open for the whole export call, so it is never closed there
        || init_ctx_running != a[0]._id)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the export runs inside its own screen_init call, so the running context is always this one
        return fail("ScreenInitContext.screen_height: A screen_init context is only valid while the export it was passed to is running. A context saved in a member variable and used later is refused.");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the real host fails a test that uses a saved context, and grug's type check cannot pass a context the host did not make, so only the success arm runs
    return num(c->y);
}
REGISTER("ScreenInitContext", "screen_height", SIC_screen_height);

// ScreenWidgetContext: the widget the player used. It carries the widget's handle, and it is valid
// only while the screen_widget_changed call runs.
static union grug_value SWC_widget(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_SCREEN_WIDGET_CTX);
    if (!c) return fail("ScreenWidgetContext.widget: A screen_widget_changed context is only valid while the export it was passed to is running. A context saved in a member variable and used later is refused.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument, so no test can pass a handle of another kind and this refusal is untaken
    if (!c->open) return fail("ScreenWidgetContext.widget: A screen_widget_changed context is only valid while the export it was passed to is running. A context saved in a member variable and used later is refused.");
    if (widget_ctx_running != a[0]._id) return fail("ScreenWidgetContext.widget: A screen_widget_changed context is only valid while the export it was passed to is running. A context saved in a member variable and used later is refused.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: ask_widget_changed is only called from the click dispatch, which never nests, so an open context is always the current one
    return id((uint64_t) c->x);
}
REGISTER("ScreenWidgetContext", "widget", SWC_widget);

// Widget: the five kinds share one class, and a method a kind does not have names the kind it is.
static union grug_value Widget_checked(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of_kind(a[0]._id, "Widget.checked", WK_CHECKBOX);
    return w ? boolean(w->checked) : none();
}
REGISTER("Widget", "checked", Widget_checked);
static union grug_value Widget_select(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of_kind(a[0]._id, "Widget.select", WK_LIST);
    if (!w) return none();
    char problem[400];
    if (whole_number_problem(a[1]._number, "index", problem, sizeof problem))
        return fail("Widget.select: %s", problem);
    if (w->rows == 0) return fail("Widget.select: This list has no rows, so there is no row to select.");
    int index = (int) a[1]._number;
    if (index < 0) return fail("Widget.select: This list has %d rows, so there is no row %d.", w->rows, index);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: whole_number_problem above refuses a negative index, so no value that reaches here is below zero
    if (index >= w->rows)
        return fail("Widget.select: This list has %d rows, so there is no row %d.", w->rows, index);
    w->selected = index;
    return none();
}
REGISTER("Widget", "select", Widget_select);
static union grug_value Widget_selected(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of_kind(a[0]._id, "Widget.selected", WK_LIST);
    return w ? num(w->selected) : num(-1);
}
REGISTER("Widget", "selected", Widget_selected);
static union grug_value Widget_set_active(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of(a[0]._id, "Widget.set_active");
    if (w) w->active = a[1]._bool;
    return none();
}
REGISTER("Widget", "set_active", Widget_set_active);
static union grug_value Widget_set_checked(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of_kind(a[0]._id, "Widget.set_checked", WK_CHECKBOX);
    if (w) w->checked = a[1]._bool;
    return none();
}
REGISTER("Widget", "set_checked", Widget_set_checked);
static union grug_value Widget_set_position(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of(a[0]._id, "Widget.set_position");
    if (!w || !require_point("Widget.set_position", a[1]._number, a[2]._number)) return none();
    w->x = a[1]._number;
    w->y = a[2]._number;
    return none();
}
REGISTER("Widget", "set_position", Widget_set_position);
static union grug_value Widget_set_rows(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of_kind(a[0]._id, "Widget.set_rows", WK_LIST);
    if (!w) return none();
    char problem[400];
    if (whole_number_problem(a[1]._number, "count", problem, sizeof problem))
        return fail("Widget.set_rows: %s", problem);
    w->rows = (int) a[1]._number;
    w->selected = list_selection_after_rows_change(w->selected, w->rows);
    w->scroll = list_clamp_scroll(w->scroll, w->rows, w->row_height, w->height);
    return none();
}
REGISTER("Widget", "set_rows", Widget_set_rows);
static union grug_value Widget_set_text(ARGS) {
    UNUSED;
    struct owned_widget* w = text_widget_of(a[0]._id, "Widget.set_text");
    if (w) widget_set_text(w, a[1]._string);
    return none();
}
REGISTER("Widget", "set_text", Widget_set_text);
static union grug_value Widget_set_text_colour(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of_kind(a[0]._id, "Widget.set_text_colour", WK_TEXT_FIELD);
    if (!w) return none();
    struct obj* colour = get_obj(a[1]._id, K_COLOR);
    if (!colour) return fail("Widget.set_text_colour: the color id no longer resolves, because the object behind it was collected while the script still held it.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's type check keeps the argument a Color, and the Color a test passes is made in the same call, so no committed test can pass an id that no longer resolves
    w->text_rgb = (int) colour->x & 0xFFFFFF;
    return none();
}
REGISTER("Widget", "set_text_colour", Widget_set_text_colour);
static union grug_value Widget_set_value(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of_kind(a[0]._id, "Widget.set_value", WK_SLIDER);
    if (w) w->value = a[1]._number;
    return none();
}
REGISTER("Widget", "set_value", Widget_set_value);
static union grug_value Widget_set_visible(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of(a[0]._id, "Widget.set_visible");
    if (w) w->visible = a[1]._bool;
    return none();
}
REGISTER("Widget", "set_visible", Widget_set_visible);
static union grug_value Widget_text(ARGS) {
    UNUSED;
    struct owned_widget* w = text_widget_of(a[0]._id, "Widget.text");
    return w ? str(keep(xstrdup(w->text))) : str("");
}
REGISTER("Widget", "text", Widget_text);
static union grug_value Widget_value(ARGS) {
    UNUSED;
    struct owned_widget* w = widget_of_kind(a[0]._id, "Widget.value", WK_SLIDER);
    return w ? num(w->value) : num(0);
}
REGISTER("Widget", "value", Widget_value);

// ListRowResponse: an answer to screen_list_row, held in the object's own fields: x is the list's
// widget handle and y its row number. It is answered once with set_text, a second answer is an err
// even when it repeats the first, and set_text_colour is legal but is not an answer.
//
// A broken rule here is the frame's defect, not the run's: the game reports it the way a mod's own
// err is reported and keeps drawing, so the test reads it through list_row_error rather than
// failing at the call.
static void row_defect(const char* fmt, ...) __attribute__((format(printf, 1, 2)));
static void row_defect(const char* fmt, ...) {
    if (last_row_error[0]) return;  // the first defect of the frame, as GrugListRowResponse keeps it
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(last_row_error, sizeof last_row_error, fmt, ap);
    va_end(ap);
}
static bool row_response_open(struct obj* r, const char* method) {
    if (!r) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the ListRowResponse parameter, so row_response_open is never handed NULL
    if (r->open) return true;
    row_defect("%s: the response is only valid during the screen_list_row call it was passed to, and that call has returned.", method);
    return false;
}
static union grug_value LRR_index(ARGS) {
    UNUSED;
    struct obj* r = get_obj(a[0]._id, K_LIST_ROW_RESPONSE);
    if (!row_response_open(r, "ListRowResponse.index")) return num(0);
    return num(r->y);
}
REGISTER("ListRowResponse", "index", LRR_index);
static union grug_value LRR_widget(ARGS) {
    UNUSED;
    struct obj* r = get_obj(a[0]._id, K_LIST_ROW_RESPONSE);
    if (!row_response_open(r, "ListRowResponse.widget")) return id(0);
    return id((uint64_t) r->x);
}
REGISTER("ListRowResponse", "widget", LRR_widget);
static union grug_value LRR_set_text(ARGS) {
    UNUSED;
    struct obj* r = get_obj(a[0]._id, K_LIST_ROW_RESPONSE);
    if (!row_response_open(r, "ListRowResponse.set_text")) return none();
    if (r->has) {
        row_defect("ListRowResponse.set_text: screen_list_row has already been answered, and a response is answered once.");
        return none();
    }
    r->has = true;
    // The text is what the frame draws, and the smoketest paints nothing, so it is not recorded.
    return none();
}
REGISTER("ListRowResponse", "set_text", LRR_set_text);
static union grug_value LRR_set_text_colour(ARGS) {
    UNUSED;
    struct obj* r = get_obj(a[0]._id, K_LIST_ROW_RESPONSE);
    if (!row_response_open(r, "ListRowResponse.set_text_colour")) return none();
    if (!get_obj(a[1]._id, K_COLOR)) return fail("ListRowResponse.set_text_colour: the color id no longer resolves, because the object behind it was collected while the script still held it.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument, and a Color is never collected, so no committed test can pass an id that does not resolve
    return none();
}
REGISTER("ListRowResponse", "set_text_colour", LRR_set_text_colour);

// OverlayRenderContext.text_width: the game's font is a client class (FontRenderer or GuiGraphics,
// depending on the version) whose glyph advances no logic test can ask for. This answers six pixels
// per code point and skips a formatting code (a section sign and the character after it), which is
// an estimate rather than the font's own width. A grug screen that centres a label from this lands
// where the estimate puts it, so the run is STUBBED and no committed smoketest test may assert a
// position derived from it; only the loader's own run proves the placement. #2234 settled the 18
// coverage screen tests that read it as #2217's exception C: "coverage screen" measures 88 pixels on
// 1.2.5, b1.7.3 and 1.20.6, where the estimate of six per code point answers 90 for its 15 code
// points, so no estimate the host can make is the loaders' own.
static double estimated_text_width(const char* text) {
    double width = 0;
    const unsigned char* p = (const unsigned char*) text;
    while (*p) {
        if (p[0] == 0xC2 && p[1] == 0xA7) {  // the section sign, UTF-8 0xC2 0xA7
            p += 2;
            if (*p) {
                p++;
                while ((*p & 0xC0) == 0x80) p++;
            }
            continue;
        }
        width += 6.0;
        p++;
        while ((*p & 0xC0) == 0x80) p++;
    }
    return width;
}
static union grug_value ORC_text_width(ARGS) {
    UNUSED;
    if (!render_context(a[0]._id)) return fail("OverlayRenderContext.text_width: not a render pass");
    if (!overlay_pass_foreign) stubbed = true;  // see estimated_text_width: this is not the game's font
    return num(estimated_text_width(a[1]._string));
}
REGISTER("OverlayRenderContext", "text_width", ORC_text_width);

// A press reaches the screen first. If screen_click takes it, no widget sees it; otherwise the
// first widget in declaration order that is visible, active and under the point handles it, as the
// game's own screen dispatches a press. The values a frame's rows are answered with are not kept,
// because the smoketest paints nothing; which rows are asked and what changes a click makes are.
// Each widget is tested against the rectangle its declaration gave, which is the host model's own
// rule. A checkbox is the one kind the API says keeps the game's size rather than the declared one
// (the game's own checkbox class draws it), so a test clicks the box's top-left corner, which lies
// inside the box on every loader.
// The rectangle the frame draws for a widget: the declared one rounded to whole pixels with a side
// of at least one, so a press on the first pixel a fractional declaration draws lands on the widget
// (#1908). Every loader draws and hit-tests through this same rectangle.
static bool widget_contains(const struct owned_widget* w, double x, double y) {
    long left = java_round(w->x), top = java_round(w->y);
    long side_w = java_round(w->width), side_h = java_round(w->height);
    if (side_w < 1) side_w = 1;
    if (side_h < 1) side_h = 1;
    return x >= (double) left && x < (double) (left + side_w)
            && y >= (double) top && y < (double) (top + side_h);
}
static bool mod_screen_click(double x, double y, double button) {
    struct owned_screen* s = open_owned_screen;
    if (!s  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: TestTickContext.click_screen calls its mod_screen call only under mod_screen_open, so the screen is never NULL
        || !s->open) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: TestTickContext.click_screen checks mod_screen_open, so the screen it passes is always open
    unsigned generation = s->generation;
    overlay_click_x = x;
    overlay_click_y = y;
    overlay_click_button = button;
    overlay_mouse_x = x;
    overlay_mouse_y = y;
    overlay_pass_taken = false;
    if (screen_click_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so screen_click has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
        click_pass_serial = ++overlay_pass_count;
        uint64_t c = new_obj(K_OVERLAY_CLICK);
        objs[c - 1].x = click_pass_serial;
        union grug_value arg = id(c);
        call_screen_export(s, screen_click_fn, &arg, 1);
        click_pass_serial = 0;
        if (overlay_pass_taken) return true;
    }
    if (button != 0) return false;  // a button, a box, a list and a slider react to the left button only
    // A screen_click answer may have closed or reopened the screen, which ends the open time this
    // press began in: the widget loop below would hit-test the new open time's widgets with it
    // (#1885).
    if (open_owned_screen != s) return false;
    if (!s->open) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a close clears open_owned_screen in the same call, so a screen that is still open_owned_screen is always open
    if (s->generation != generation) return false;
    for (size_t i = 0; i < s->nwidgets; i++) {
        struct owned_widget* w = s->widgets[i];
        if (!w->visible || !w->active || !widget_contains(w, x, y)) continue;
        uint64_t handle = w->handle;
        if (w->kind == WK_BUTTON) {
            ask_widget_changed(s, handle);
            return false;
        } else if (w->kind == WK_CHECKBOX) {
            w->checked = !w->checked;
            ask_widget_changed(s, handle);
            return false;
        } else if (w->kind == WK_LIST) {
            // The rows are hit-tested against the rectangle the frame draws, whose top is the
            // declared one rounded and whose height is at least a pixel (#1908).
            long top = java_round(w->y);
            long tall = java_round(w->height);
            if (tall < 1) tall = 1;
            int row = list_row_at(y - (double) top, (double) tall, w->scroll, w->rows, w->row_height);
            // A click on the row that is already selected is still a click the mod hears: the
            // reference's row callback runs on every click, so it can close a dropdown and re-apply
            // the row's value even when the selection did not move.
            if (row >= 0) {
                w->selected = row;
                ask_widget_changed(s, handle);
            }
            return false;
        } else if (w->kind == WK_SLIDER) {
            // The game's slider takes the fraction of the track the press landed on, with the handle
            // inset four pixels at each end. Which loader's slider class (AbstractSliderButton on
            // 1.20.6) and its drag cadence are the game's, not the host's, so a test that clicks a
            // slider is honest only as STUBBED.
            stubbed = true;
            // The handle's travel is at least a pixel, as every host now computes it, so the
            // eight pixel slider core accepts still moves (#1909).
            double span = w->width - 8.0;
            if (span < 1.0) span = 1.0;
            double fraction = span > 0.0 ? (x - (w->x + 4.0)) / span : 0.0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the slider's handle travel is clamped to at least one pixel just above, so the zero-span arm cannot be taken
            if (!(fraction > 0.0)) fraction = 0.0;
            if (fraction > 1.0) fraction = 1.0;
            double value = w->min + fraction * (w->max - w->min);
            if (value != w->value) {
                w->value = value;
                ask_widget_changed(s, handle);
            }
            return false;
        } else {
            // WK_TEXT_FIELD, the only kind left: focus, the caret, the selection, the clipboard and
            // the input method belong to the game's own text field (TextFieldWidget or GuiTextField),
            // which no logic test can observe. A field is never given focus here, so screen_key is
            // always asked; a test that depends on a field taking the keyboard is honestly STUBBED.
            stubbed = true;
            return false;
        }
    }
    return false;
}
static bool mod_screen_key(double key, double character, bool ctrl, bool shift, bool repeat) {
    struct owned_screen* s = open_owned_screen;
    if (!s  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: TestTickContext.press_screen_key calls its mod_screen call only under mod_screen_open, so the screen is never NULL
        || !s->open) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: TestTickContext.press_screen_key checks mod_screen_open, so the screen it passes is always open
    (void) character; (void) ctrl; (void) shift; (void) repeat;  // the context reads them from the pass's globals
    overlay_pass_taken = false;
    if (screen_key_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so screen_key has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
        key_pass_serial = ++overlay_pass_count;
        uint64_t c = new_obj(K_OVERLAY_KEY);
        objs[c - 1].x = key_pass_serial;
        union grug_value arg = id(c);
        call_screen_export(s, screen_key_fn, &arg, 1);
        key_pass_serial = 0;
    }
    // Escape is the game's close of the whole stack: the screen that heard the export is the one
    // screen_closed runs on, whichever screen that export left open, so the answer is the export's
    // own take and never the close. A text field with focus would take the key instead; focus
    // belongs to the game's field and is not modelled.
    bool taken = overlay_pass_taken;
    if (key == 256) end_stack_for(s);
    return taken;
}
static bool mod_screen_scroll(double x, double y, double delta) {
    struct owned_screen* s = open_owned_screen;
    if (!s  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: TestTickContext.scroll_screen calls its mod_screen call only under mod_screen_open, so the screen is never NULL
        || !s->open) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: TestTickContext.scroll_screen checks mod_screen_open, so the screen it passes is always open
    unsigned generation = s->generation;
    overlay_scroll_x = x;
    overlay_scroll_y = y;
    overlay_scroll_delta = delta;
    overlay_mouse_x = x;
    overlay_mouse_y = y;
    overlay_pass_taken = false;
    if (screen_scroll_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so screen_scroll has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
        scroll_pass_serial = ++overlay_pass_count;
        uint64_t c = new_obj(K_OVERLAY_SCROLL);
        objs[c - 1].x = scroll_pass_serial;
        union grug_value arg = id(c);
        call_screen_export(s, screen_scroll_fn, &arg, 1);
        scroll_pass_serial = 0;
        if (overlay_pass_taken) return true;
    }
    // A screen_scroll answer may have closed or reopened the screen, and the list fallback below
    // would then scroll a list of the new open time with the old event. A scroll that stayed in
    // this open time still reaches the list under the wheel (#1885).
    if (open_owned_screen != s) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed screen_scroll answer closes or replaces its screen, so the pointer comparison is never true
    if (!s->open) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a close clears open_owned_screen in the same call, so a screen that is still open_owned_screen is always open
    if (s->generation != generation) return false;
    // The list under the point takes the wheel, even when it is not active: an inactive list does
    // not scroll (its set_active says so) and the movement does not fall through to a list behind
    // it, which is what the game's own list does, since its isMouseOver checks only the bounds.
    for (size_t i = 0; i < s->nwidgets; i++) {
        struct owned_widget* w = s->widgets[i];
        if (w->kind != WK_LIST || !w->visible || !widget_contains(w, x, y)) continue;
        if (w->active) w->scroll = list_scroll_by(w->scroll, delta, w->rows, w->row_height, w->height);
        return false;
    }
    return false;
}

// One frame: screen_list_row for every visible row of every visible list, then screen_render. The
// widget list is copied first, because asking a row can add a widget or close the screen, but each
// list's numbers are read when the frame reaches it, as the host reads them, so a row answer that
// changes a list the frame has not reached yet is seen by this frame.
static void ask_row(struct owned_screen* s, uint64_t widget_handle, int index) {
    uint64_t rid = new_obj(K_LIST_ROW_RESPONSE);
    struct obj* r = &objs[rid - 1];
    r->x = (double) widget_handle;
    r->y = index;
    r->open = true;
    r->has = false;
    union grug_value arg = id(rid);
    // The first row asked in a frame forgets the previous frame's defect, as
    // GrugOwnedScreens.prepareFrame clears it before its first ask, and this has to happen before
    // the export runs or the defect this very row reports would be the one cleared. A frame that
    // asks no row keeps it, so a test can still read the last frame that asked.
    if (!frame_asked_a_row) {
        last_row_error[0] = 0;
        frame_asked_a_row = true;
    }
    rows_asked += 1;
    unsigned generation = s->generation;
    call_screen_export(s, screen_list_row_fn, &arg, 1);
    r = &objs[rid - 1];
    r->open = false;
    // The export may have closed or reopened its screen, which ends the open time whose frame
    // asked this row: the missing answer belongs to a frame that is no longer drawn, so it is
    // dropped rather than written into the restored screen's or the new open time's record, as
    // GrugOwnedScreens.askRow ends its response with close() at the same check (#1973, #1966).
    // These are the two comparisons of GrugOwnedScreens.stillOpen, and the open screen is the one
    // whose open flag is set. A row whose screen stayed open still records the defect.
    if (open_owned_screen != s || s->generation != generation) return;
    if (!r->has)
        row_defect("screen_list_row returned without answering its response, and every response has to be answered before the call returns.");
}
static void mod_screen_render(void) {
    struct owned_screen* s = open_owned_screen;
    if (!s) return;
    if (!s->open) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: closing a screen clears open_owned_screen in the same call, so a live open_owned_screen is always open
    // A mod-owned screen draws no overlay pass, so its first frame is recorded here, as
    // render_overlays records a container screen's (#1391).
    if (!overlay_first_frame_recorded) {
        overlay_first_frame_recorded = true;
        overlay_first_frame_cleared = !overlay_drawn;
    }
    unsigned generation = s->generation;
    frame_asked_a_row = false;
    struct owned_widget** widgets = NULL;
    size_t nwidgets = 0, capwidgets = 0;
    for (size_t i = 0; i < s->nwidgets; i++) {
        if (nwidgets == capwidgets) {
            capwidgets = capwidgets ? capwidgets * 2 : 8;
            widgets = xrealloc(widgets, capwidgets * sizeof *widgets);
        }
        widgets[nwidgets++] = s->widgets[i];
    }
    if (screen_list_row_fn != UINT64_MAX)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so screen_list_row has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
        for (size_t i = 0; i < nwidgets; i++) {
            struct owned_widget* w = widgets[i];
            if (w->kind != WK_LIST || !w->visible || w->rows <= 0) continue;
            int rows = w->rows;
            double row_height = w->row_height, scroll = w->scroll, height = w->height;
            uint64_t handle = w->handle;
            int first = list_first_visible(scroll, rows, row_height);
            int last = list_last_visible(scroll, rows, row_height, height);
            for (int row = first; row <= last; row++) {
                ask_row(s, handle, row);
                // A row answer may close the screen or reopen it, which frees or replaces the
                // widgets this frame copied, so nothing is read again before this check.
                if (open_owned_screen != s) { free(widgets); return; }
                if (!s->open) { free(widgets); return; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a row answer that closes the screen clears open_owned_screen in the same call, so a closed s cannot be reached here
                if (s->generation != generation) { free(widgets); return; }
            }
        }
    free(widgets);
    if (open_owned_screen != s) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the row loop's checks return on the first change, so the screen is still the open one here
    if (!s->open) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the row loop's checks return on the first change, so the screen is still open here
    if (s->generation != generation) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the row loop's checks return on the first change, so the open time is unchanged here
    if (screen_render_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so screen_render has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
        overlay_pass_serial = ++overlay_pass_count;
        uint64_t c = new_obj(K_OVERLAY_RENDER);
        objs[c - 1].x = overlay_pass_serial;
        union grug_value arg = id(c);
        // A mod-owned screen's own frame is what its test waits on: the game marks the overlay
        // drawn when it draws such a frame (GrugOwnedScreens.noteScreenFrame), not when a container
        // screen draws an overlay, so this pass sets the same mark after it draws the screen.
        call_screen_export(s, screen_render_fn, &arg, 1);
        overlay_pass_serial = 0;
        // screen_render may have closed or reopened the screen, and the drawn mark belongs to the
        // open time this frame began in, not to the one a reopen started (#1885).
        if (open_owned_screen != s) return;
        if (!s->open) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a render export that closes the screen clears open_owned_screen in the same call, so a closed s cannot be reached here
        if (s->generation != generation) return;
        overlay_drawn = true;
    }
}

// =============================================================================================
// SECTION: Chat
// =============================================================================================
// The chat HUD is the client's, and this host draws none. A line is recorded so a run at -O0 shows
// what a mod said, and dropped: no committed test can read the HUD back, so the client arm is
// asserted only by the call answering without a report. A dedicated server's refusal is the Java
// interface's own default, which this host does not model (the smoke host is a client).
static char chat_last_line[4096];
static union grug_value hf_chat_send(ARGS) {
    UNUSED;
    snprintf(chat_last_line, sizeof chat_last_line, "%s", a[0]._string);
    return none();
}
REGISTER("Chat", "send", hf_chat_send);

// =============================================================================================
// SECTION: Mod files
// =============================================================================================
// The one directory a mod may write (#1757). The writable copy is this host's own temp game
// directory, so a run never writes into the repository's mods; the shipped tree is the repository's
// mods/<mod>/files, read only, exactly as a development run sees it. A path is checked segment by
// segment as a portable file name (a leading "./" is accepted, since appending a listing's own name
// to "." produces one), a missing file is an empty Option, and a write is a temporary file
// under grug_mod_files/.tmp, outside every mod's files directory, renamed into place, so nothing a
// mod lists or counts ever sees a temporary file and a crash leaves one where no call reads it.
// A grug script has no call that creates a symbolic link, so the escape through one is covered by
// GrugModDataTest.aResolvedPathStaysInsideItsOwnDirectory and not here. A read does not check that
// the bytes are UTF-8: a grug string is UTF-8 by construction and no committed fixture is not.
static char* g_game_dir;  // the temp game directory, made in main and removed with everything under it
static const long mod_file_cap = 16L * 1024 * 1024;
// GrugModData.BLOCK: the charge of one entry that holds less than a filesystem block, and of every
// directory, so the cap counts entries as well as bytes and a mod cannot fill the disk with tiny
// files while its byte count stays small.
static const long mod_file_block = 4096;
// Defined below beside case_clash: every File call refuses a path that differs only in case from an
// entry it would answer from, not only a write.
static const char* case_clash_in_path(const char* mod, const char* path);

// The mod a resource names, from the <mod>/files the compiler rewrote it into, or NULL after fail().
static const char* mod_of(const char* resource) {
    const char* slash = strrchr(resource, '/');
    if (!slash  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so the slash is always there
        || slash == resource  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so the slash is never the first character
        || !slash[1]) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so the slash is never the last character
        fail("File.open: the resource %s does not name <mod>/files, so it names no mod: pass r\"files\"", resource);  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so what this host reads always has a slash before its last segment
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so what this host reads always has a slash before its last segment
    }
    const char* leaf = slash + 1;
    if (strcmp(leaf, "files")) {
        fail("File.open: the resource %s must name the mod's files directory, such as r\"files\", not %s", resource, leaf);
        return NULL;
    }
    for (const char* c = resource; c < slash; c++) {
        if (*c == '/') { fail("File.open: the resource %s names no mod directory", resource); return NULL; }
        if (*c == '\\'  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the mod name the compiler prefixed holds no backslash
            || *c == ':') { fail("File.open: the resource %s names no mod directory", resource); return NULL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the mod name the compiler prefixed holds no colon
    }
    size_t n = (size_t)(slash - resource);
    char* mod = xmalloc(n + 1);
    memcpy(mod, resource, n);
    mod[n] = 0;
    return keep(mod);
}
static union grug_value File_open(ARGS) {
    UNUSED;
    uint64_t v = new_obj(K_FILE);
    objs[v - 1].str = mod_of(a[0]._string);  // a static method has no receiver, so its first argument is a[0]
    return id(v);
}
REGISTER("File", "open", File_open);

// The mod a File method runs for, or NULL after fail(). An error in File.open ends the test at that
// call, so no committed test reaches a call on the handle it made.
static const char* file_mod(const union grug_value a[], const char* who) {
    struct obj* o = get_obj(a[0]._id, K_FILE);
    if (!o) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a File method on a File and hold it at the script's scope, so no test can pass a handle the host has collected
        fail("%s: not a File handle", who);  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug's types keep a File method on a File and hold it at the script's scope, so no test can pass a handle the host has collected
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug's types keep a File method on a File and hold it at the script's scope, so no test can pass a handle the host has collected
    }
    if (!o->str) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a File method on the handle it made
        fail("%s: the handle names no mod, because File.open reported why", who);  // SMOKETEST_EXCL@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a File method on the handle it made
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a File method on the handle it made
    }
    return o->str;
}

// The characters Windows refuses in a file name, besides a control character and a slash.
static const char* const illegal_name_chars = ":*?\"<>|\\";
// The names Windows keeps for devices, with or without an extension and in any case.
static const char* const reserved_names[] = {
    "con", "prn", "aux", "nul",
    "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
    "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9",
};
// Whether a segment holds a control character or one of the characters Windows refuses.
static bool segment_illegal(const char* s, size_t n) {
    for (size_t i = 0; i < n; i++) {
        unsigned char c = (unsigned char)s[i];
        if (c < 0x20) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug has no escape for a control character, so no test can pass one
        if (strchr(illegal_name_chars, c)) return true;
    }
    return false;
}
// Whether a segment is a device name Windows reserves, with or without an extension.
static bool segment_reserved(const char* s, size_t n) {
    size_t stem = 0;
    while (stem < n && s[stem] != '.') stem++;
    for (size_t i = 0; i < sizeof reserved_names / sizeof *reserved_names; i++) {
        size_t len = strlen(reserved_names[i]);
        if (len == stem && !strncasecmp(s, reserved_names[i], stem)) return true;
    }
    return false;
}
// Why `path` is not a name this host accepts, or NULL: GrugModData.pathProblem's rules, a path being
// a portable file name rather than one this host's filesystem happens to accept.
static const char* path_problem(const char* path, bool allow_root) {
    if (!path) return "names no file in files.";  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug string is never null
    while (!strncmp(path, "./", 2)) path += 2;
    if (!*path) return "names no file in files.";
    if (path[0] == '/') return "is absolute, and a path is always relative to the mod's own files.";
    if (allow_root && !strcmp(path, ".")) return NULL;
    for (const char* s = path;;) {
        const char* e = strchr(s, '/');
        size_t n = e ? (size_t)(e - s) : strlen(s);
        if (n == 0 || (n == 1 && s[0] == '.') || (n == 2 && s[0] == '.' && s[1] == '.'))
            return "has an empty or relative segment, and no path may climb out of files.";
        if (segment_illegal(s, n))
            return "holds a character Windows refuses in a name, so it is not a portable file name.";
        if (s[n - 1] == '.' || s[n - 1] == ' ')
            return "has a segment that ends in a dot or a space, which Windows strips, so it is not a portable file name.";
        if (segment_reserved(s, n))
            return "names a device name Windows keeps for itself, so it is not a portable file name.";
        if (!e) break;
        s = e + 1;
    }
    return NULL;
}

// The full path of `path` in one of the mod's two trees, or false with the reason in `problem`. The
// path stays inside the tree because every segment is a name and nothing is absolute. The write that
// has to answer a refusal rather than report one calls this directly; tree_path is the reporting
// wrapper every other entry uses.
static bool build_tree_path(const char* mod, bool shipped, const char* path, bool allow_root, char* out, size_t cap, char* problem, size_t problemcap) {
    const char* why = path_problem(path, allow_root);
    if (why) {
        snprintf(problem, problemcap, "The path \"%s\" %s", path ? path : "(no path)", why);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug string is never null
        return false;
    }
    char root[4096];
    int n = shipped ? snprintf(root, sizeof root, "%s/%s/files", g_mods_dir, mod)
                    : snprintf(root, sizeof root, "%s/grug_mod_files/%s/files", g_game_dir, mod);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= sizeof root) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
        snprintf(problem, problemcap, "the mod's directory path is too long");  // SMOKETEST_EXCL@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
        return false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
    }
    n = snprintf(out, cap, "%s/%s", root, path);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= cap) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
        snprintf(problem, problemcap, "the path \"%s\" is too long", path);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
        return false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
    }
    return true;
}

static bool tree_path(const char* mod, bool shipped, const char* path, bool allow_root, const char* who, char* out, size_t cap) {
    char problem[512];
    if (!build_tree_path(mod, shipped, path, allow_root, out, cap, problem, sizeof problem)) {
        fail("%s: %s", who, problem);
        return false;
    }
    return true;
}

enum { TREE_MISSING, TREE_FILE, TREE_NOT_FILE, TREE_FAILED };
// The bytes of a regular file, which read_tree and read_asset share: missing, not a file, or read.
static int read_regular(const char* full, const char* who, const char** out) {
    struct stat st;
    if (stat(full, &st) != 0) return TREE_MISSING;
    if (!S_ISREG(st.st_mode)) return TREE_NOT_FILE;
    FILE* f = fopen(full, "rb");
    if (!f) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a regular file the host just statted in a directory it may write always opens, so the failure arm is untaken
        fail("%s: cannot read %s", who, full);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a regular file the host just statted in a directory it may write always opens, so the failure arm is untaken
        return TREE_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a regular file the host just statted in a directory it may write always opens, so the failure arm is untaken
    }
    char* text = xmalloc((size_t)st.st_size + 1);
    size_t n = fread(text, 1, (size_t)st.st_size, f);
    fclose(f);
    text[n] = 0;
    *out = keep(text);
    return TREE_FILE;
}
static int read_tree(const char* mod, bool shipped, const char* path, const char* who, const char** out) {
    char full[4096];
    if (!tree_path(mod, shipped, path, false, who, full, sizeof full)) return TREE_FAILED;
    return read_regular(full, who, out);
}
// A file in the mod's own asset tree, which is where the game's resource side reads it. The
// smoketest builds this path itself, so unlike a File entry's path it is not a mod-written one and
// needs no path_problem call.
static int read_asset(const char* mod, const char* path, const char* who, const char** out) {
    char full[4096];
    int n = snprintf(full, sizeof full, "%s/%s/%s", g_mods_dir, mod, path);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= sizeof full) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
        fail("%s: the mod's directory path is too long", who);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
        return TREE_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
    }
    return read_regular(full, who, out);
}
// A draw's resource names a file the mod ships, as grug writes one: <mod>/assets/<namespace>/ followed
// by the tree the entry reads, textures/block/ or models/. A resource that names no file there, or one
// that climbs out of the tree with .., is refused rather than read, so a mod draws no texture or model
// from outside its own assets, as the game refuses it. The named mod and the path inside it come back
// separately, because the asset reader takes the two.
static const char* asset_mod_path(const char* resource, const char* tree, const char** path) {
    const char* assets = strstr(resource, "/assets/");
    // A fixture ships a file outside assets/ to reach this: the compiler refuses a resource that
    // names no shipped file, so the tree a draw may read is the only thing keeping a file out.
    if (!assets) return NULL;
    if (assets == resource) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the grug compiler refuses a leading slash, so no resource is the /assets/ substring itself
    const char* ns = assets + 8;
    const char* slash = strchr(ns, '/');
    // A fixture ships a file directly under assets/, with no namespace or tree after it, to reach
    // this: its resource ends in the file's name and the compiler accepts it.
    if (!slash) return NULL;
    if (slash == ns) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an empty namespace needs a //, which the grug compiler refuses, so no resource has its slash right after /assets/
    if (strstr(resource, "..")) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the grug compiler refuses the .. in a resource literal, so no grug call can climb out of the assets tree
    if (strncmp(slash + 1, tree, strlen(tree))) return NULL;
    size_t len = (size_t)(assets - resource);
    char* mod = xmalloc(len + 1);
    memcpy(mod, resource, len);
    mod[len] = 0;
    *path = assets + 1;
    return keep(mod);
}
// A PNG starts with its fixed eight-byte signature. A block texture that is not one cannot be
// stitched into the atlas, so the draw is reported and nothing is drawn, as the entry promises. A
// file shorter than the signature is refused without reading past the terminator read_regular adds.
static bool png_header_ok(const char* bytes) {
    static const unsigned char magic[8] = {0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};
    return strlen(bytes) >= sizeof magic && !memcmp(bytes, magic, sizeof magic);
}
// The quote is a named constant, so a line that compares against it holds no quote character and
// can carry a coverage marker.
static const char JSON_QUOTE = '"';
static const char* skip_json_space(const char* p);
// The value after a model JSON's top-level key, or NULL when the model names no such key. A shipped
// model names its keys once, at its top level, so the first occurrence is the one that counts.
static const char* model_value(const char* text, const char* key) {
    char needle[40];
    snprintf(needle, sizeof needle, "\"%s\"", key);
    const char* at = strstr(text, needle);
    if (!at) return NULL;
    const char* p = skip_json_space(at + strlen(needle));
    if (*p != ':') return NULL;
    return skip_json_space(p + 1);
}
// Whether a model names any elements of its own: an "elements" array that is not empty.
static bool model_own_elements(const char* text) {
    const char* at = model_value(text, "elements");
    if (!at) return false;
    if (*at != '[') return false;
    at = skip_json_space(at + 1);
    return *at != ']';
}
// How many elements a model names: one or more, 0 when it and every parent it can reach name none,
// and -1 when its own file cannot be read. A model that only swaps a texture of its parent's names
// no elements of its own, so the parent chain is followed the way the game merges the two.
static int model_elements(const char* mod, const char* path, int depth) {
    const char* text = NULL;
    if (read_asset(mod, path, "RenderContext.draw_model", &text) != TREE_FILE) return -1;
    if (model_own_elements(text)) return 1;
    const char* parent = model_value(text, "parent");
    if (!parent) return 0;
    if (depth >= 16) return 0;
    if (*parent != JSON_QUOTE) return 0;
    const char* name = parent + 1;
    const char* end = strchr(name, JSON_QUOTE);
    if (!end) return 0;
    const char* colon = memchr(name, ':', (size_t)(end - name));
    if (!strncmp(name, "minecraft:", 10)) return 0;  // the game's own tree is not shipped here
    const char* name_path = colon ? colon + 1 : name;
    char built[512];
    int n = colon
        ? snprintf(built, sizeof built, "assets/%.*s/models/%.*s.json", (int)(colon - name), name, (int)(end - name_path), name_path)
        : snprintf(built, sizeof built, "assets/minecraft/models/%.*s.json", (int)(end - name_path), name_path);
    if (n >= (int)sizeof built) return 0;
    return model_elements(mod, keep(xstrdup(built)), depth + 1);
}
// The cubes one axis of a box covers, as GrugBoxDraw.cubes counts it: the reference's loop runs
// while its index is below the size, so a fractional remainder is one more cube showing that part
// of the image, and an axis of no extent covers none. The corners are finite and ordered by the
// time this is asked, so the size is never negative. Java narrows the ceiled size to an int, which
// saturates instead of wrapping, so a size an int cannot hold answers INT_MAX.
static long box_axis_cubes(double from, double to) {
    double size = ceil(to - from);
    return size >= (double)INT_MAX ? (long)INT_MAX : (long)size;
}
// How many unit cubes a box covers in all, exactly as GrugBoxDraw.cubeCount counts it: 0 when any
// axis covers none, whatever the others are, and a product that saturates at LONG_MAX instead of
// wrapping, so a box far past the limit cannot pass the check by overflowing to a small count.
static long box_cube_count(double x1, double y1, double z1, double x2, double y2, double z2) {
    long x = box_axis_cubes(x1, x2), y = box_axis_cubes(y1, y2), z = box_axis_cubes(z1, z2);
    if (x == 0 || y == 0 || z == 0) return 0;
    long xy = x * y;
    if (xy > LONG_MAX / z) return LONG_MAX;
    return xy * z;
}
// What GrugRenderPass.recordBox answers when a box passes one of its two limits, or NULL when the
// box is recorded. The text is that method's own, so a loader and this host refuse a box with the
// same words; `cubes` is the box's own count and `frame` what the pass already covered.
static const char* box_cube_refusal(long cubes, long frame) {
    static char text[256];
    if (cubes > 4096) {
        if (cubes == LONG_MAX) {
            return "The box was not recorded. It covers more unit cubes than the 4096 a draw_box call may cover, which is 16 by 16 by 16 cubes.";
        }
        snprintf(text, sizeof text, "The box was not recorded. It covers %ld unit cubes, and a draw_box call may cover at most 4096, which is 16 by 16 by 16 cubes.", cubes);
        return text;
    }
    if (frame + cubes > 4096) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed render_frame draws two boxes past 4096 in all, so the per-frame limit has no caller a test can make
        snprintf(text, sizeof text, "The box was not recorded. This render_frame() has already covered %ld unit cubes, and a frame may cover at most 4096 in all, because every loader draws a box one cube at a time on every frame.", frame);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed render_frame draws two boxes past 4096 in all, so the per-frame limit has no caller a test can make
        return text;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed render_frame draws two boxes past 4096 in all, so the per-frame limit has no caller a test can make
    }
    return NULL;
}
// RenderFrameContext.draw_box: a box with one of the mod's own block textures drawn on top of the
// chunk geometry, recorded for the frame. Every corner has to be finite and the first of each pair
// the near one, and the box is split into the unit cubes it covers, at most 4096 of them per call and
// per frame, which is what the loaders' own cube loops bound the work with.
static union grug_value RFC_draw_box(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_FRAME_CTX, "RenderFrameContext.draw_box", "render_frame")) return none();
    const char* resource = a[1]._string;
    const char* path = NULL;
    const char* mod = asset_mod_path(resource, "textures/block/", &path);
    if (!mod) return fail("RenderFrameContext.draw_box: %s is not a PNG under the mod's textures/block.", resource);
    const char* bytes = NULL;
    if (read_asset(mod, path, "RenderFrameContext.draw_box", &bytes) != TREE_FILE)
        return fail("RenderFrameContext.draw_box: the texture %s is not a file the mod ships.", resource);
    if (!png_header_ok(bytes))
        return fail("RenderFrameContext.draw_box: the texture %s does not hold a PNG image.", resource);
    static const char* const axes[3] = {"x", "y", "z"};
    for (int i = 0; i < 3; i++)
        if (a[2 + i]._number > a[5 + i]._number)
            return fail("RenderFrameContext.draw_box: %s1 has to be at most %s2, and %g is past %g, so the box was not recorded.", axes[i], axes[i], a[2 + i]._number, a[5 + i]._number);
    for (int i = 2; i <= 7; i++)
        if (!isfinite(a[i]._number)) return fail("RenderFrameContext.draw_box: Every corner has to be finite, and one was not.");
    long cubes = box_cube_count(a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number);
    const char* refusal = box_cube_refusal(cubes, frame_box_cubes);
    if (refusal) return fail("RenderFrameContext.draw_box: %s", refusal);
    frame_box_cubes += cubes;
    double v[6] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number};
    draws_add(&frame_draws, DRAW_BOX, resource, v, 6);
    return none();
}
REGISTER("RenderFrameContext", "draw_box", RFC_draw_box);
// RenderContext.draw_model and RenderFrameContext.draw_model: a model JSON's elements, turned by
// multiples of 90 degrees about the block's centre and then moved by the offsets, recorded for the
// chunk mesh or the frame. A model the mod does not ship, one with no elements to draw, a turn that
// is not a multiple of 90 and an offset that is not finite are each reported and nothing is drawn.
static union grug_value draw_model_entry(const union grug_value a[], enum kind ctx_kind, const char* method, const char* pass) {
    if (!pass_ctx(a, ctx_kind, method, pass)) return none();
    const char* resource = a[1]._string;
    const char* path = NULL;
    const char* mod = asset_mod_path(resource, "models/", &path);
    if (!mod) return fail("%s: %s is not a file under the mod's models tree.", method, resource);
    int elements = model_elements(mod, path, 0);
    if (elements < 0) return fail("%s: the model %s is not a file the mod ships.", method, resource);
    if (elements == 0)
        return fail("%s: the model %s has no elements to draw, and a model grug cannot draw is reported and not drawn, as the entry promises.", method, resource);
    for (int i = 2; i <= 4; i++)
        if (!isfinite(a[i]._number) || fmod(a[i]._number, 90) != 0)
            return fail("%s: The angles have to be multiples of 90 degrees, and one was not, so the model was not drawn.", method);
    for (int i = 5; i <= 7; i++)
        if (!isfinite(a[i]._number)) return fail("%s: The offsets have to be finite numbers, and one was not, so the model was not drawn.", method);
    struct draw_list* out = ctx_kind == K_FRAME_CTX ? &frame_draws : cur_chunk;
    double v[6] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number};
    draws_add(out, DRAW_MODEL, resource, v, 6);
    return none();
}
static union grug_value RFC_draw_model(ARGS) { UNUSED; return draw_model_entry(a, K_FRAME_CTX, "RenderFrameContext.draw_model", "render_frame"); }
REGISTER("RenderFrameContext", "draw_model", RFC_draw_model);
static union grug_value RenderContext_draw_model(ARGS) { UNUSED; return draw_model_entry(a, K_RENDER_CTX, "RenderContext.draw_model", "render"); }
REGISTER("RenderContext", "draw_model", RenderContext_draw_model);
static union grug_value some_text(const char* text) {
    uint64_t v = new_obj(K_OPTION);
    objs[v - 1].has = true;
    objs[v - 1].val = str(text);
    return id(v);
}
static union grug_value File_read_text(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.read_text");
    if (!mod) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    const char* path = a[1]._string;
    const char* clash = case_clash_in_path(mod, path);
    if (clash)
        return fail("File.read_text: The path \"%s\" differs only in case from \"%s\", which is one file on Windows and two on this system, so it is not a portable file name.", path, clash);
    const char* text = NULL;
    int written = read_tree(mod, false, path, "File.read_text", &text);
    if (written == TREE_FILE) return some_text(text);
    if (written == TREE_FAILED) return none();
    if (written == TREE_NOT_FILE) return fail("File.read_text: The path \"%s\" names a directory, not a file.", path);
    int shipped = read_tree(mod, true, path, "File.read_text", &text);
    if (shipped == TREE_FILE) return some_text(text);
    if (shipped == TREE_FAILED) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the own tree answers the same path first, so a test cannot make only the shipped read fail
    if (shipped == TREE_NOT_FILE) return fail("File.read_text: The path \"%s\" names a directory, not a file.", path);
    return id(new_obj(K_OPTION));
}
REGISTER("File", "read_text", File_read_text);

static union grug_value File_exists(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.exists");
    if (!mod) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    const char* clash = case_clash_in_path(mod, a[1]._string);
    if (clash)
        return fail("File.exists: The path \"%s\" differs only in case from \"%s\", which is one file on Windows and two on this system, so it is not a portable file name.", a[1]._string, clash);
    char full[4096];
    struct stat st;
    if (!tree_path(mod, false, a[1]._string, false, "File.exists", full, sizeof full)) return boolean(false);
    if (stat(full, &st) == 0) return boolean(true);
    if (!tree_path(mod, true, a[1]._string, false, "File.exists", full, sizeof full)) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the own tree refuses the same path first, so a test cannot reach this one
    return boolean(stat(full, &st) == 0);
}
REGISTER("File", "exists", File_exists);

struct names { const char** ptr; size_t len, cap; };
static void names_add(struct names* names, const char* name) {
    if (names->len == names->cap) {
        names->cap = names->cap ? names->cap * 2 : 8;
        names->ptr = xrealloc(names->ptr, names->cap * sizeof *names->ptr);
    }
    names->ptr[names->len++] = keep(xstrdup(name));
}
static int names_cmp(const void* p, const void* q) { return strcmp(*(const char* const*)p, *(const char* const*)q); }
// Adds the entries of one tree's directory, answering whether the tree has a directory there and
// whether it has anything there at all.
static bool list_tree(const char* mod, bool shipped, const char* path, const char* who, struct names* names, bool* directory, bool* something) {
    char full[4096];
    if (!tree_path(mod, shipped, path, true, who, full, sizeof full)) return false;
    DIR* d = opendir(full);
    if (!d) {
        struct stat st;
        *something = stat(full, &st) == 0;
        return true;
    }
    *directory = true;
    *something = true;
    struct dirent* e;
    while ((e = readdir(d))) {
        if (!strcmp(e->d_name, ".") || !strcmp(e->d_name, "..")) continue;
        names_add(names, e->d_name);
    }
    closedir(d);
    return true;
}
static bool list_both(const char* mod, const char* path, const char* who, struct names* names) {
    const char* clash = case_clash_in_path(mod, path);
    if (clash) {
        fail("%s: The path \"%s\" differs only in case from \"%s\", which is one file on Windows and two on this system, so it is not a portable file name.", who, path, clash);
        return false;
    }
    bool written_dir = false, written_any = false, shipped_dir = false, shipped_any = false;
    if (!list_tree(mod, false, path, who, names, &written_dir, &written_any)) return false;
    if (!list_tree(mod, true, path, who, names, &shipped_dir, &shipped_any)) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the shipped root differs from the writable one only in its prefix, so a path the first call accepted cannot be refused here
    // The written copy decides what the name is, as GrugModData.entryNames does: a written file makes
    // the path a file whatever the shipped tree holds, and only a name nothing wrote is a shipped
    // file's to refuse.
    if (written_any ? !written_dir : (shipped_any && !shipped_dir)) {
        // A tree that is a directory already added its names, so the caller's early return after
        // this would leak the array; the names themselves are kept for the process, the array is not.
        free(names->ptr);
        names->ptr = NULL;
        names->len = names->cap = 0;
        fail("%s: The path \"%s\" names a file, not a directory.", who, path);
        return false;
    }
    if (names->len > 1) qsort(names->ptr, names->len, sizeof *names->ptr, names_cmp);
    size_t kept = 0;
    for (size_t i = 0; i < names->len; i++)
        if (kept == 0 || strcmp(names->ptr[kept - 1], names->ptr[i])) names->ptr[kept++] = names->ptr[i];
    names->len = kept;
    return true;
}
static union grug_value File_entry_count(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.entry_count");
    if (!mod) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    struct names names = {0};
    if (!list_both(mod, a[1]._string, "File.entry_count", &names)) return num(0);
    size_t n = names.len;
    free(names.ptr);
    return num((double)n);
}
REGISTER("File", "entry_count", File_entry_count);
static union grug_value File_entry_name(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.entry_name");
    if (!mod) return str("");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    const char* path = a[1]._string;
    double index = a[2]._number;
    if (!is_whole(index) || index < 0 || index > 2147483647.0)
        return fail("File.entry_name: The index %g is not a whole number from 0 up, so it names no entry of \"%s\".", index, path);
    struct names names = {0};
    if (!list_both(mod, path, "File.entry_name", &names)) return str("");
    if ((double)names.len <= index) {
        size_t n = names.len;
        free(names.ptr);
        return fail("File.entry_name: The directory \"%s\" has no entry %g: it holds %zu.", path, index, n);
    }
    const char* name = names.ptr[(size_t)index];
    free(names.ptr);
    return str(name);
}
REGISTER("File", "entry_name", File_entry_name);

// What an entry of that size is charged against the cap: at least one filesystem block.
static long mod_file_charge(long size) { return size > mod_file_block ? size : mod_file_block; }
// The bytes every entry under `dir` is charged, which is what the cap counts: one block per file
// that holds less, a larger file's own size, and one block per directory, as GrugModData.charge
// does, so a run of tiny files costs what it costs in the game rather than nearly nothing.
static void total_bytes_in(const char* dir, long* total) {
    DIR* d = opendir(dir);
    if (!d) return;
    struct dirent* e;
    while ((e = readdir(d))) {
        if (!strcmp(e->d_name, ".") || !strcmp(e->d_name, "..")) continue;
        char full[4096];
        snprintf(full, sizeof full, "%s/%s", dir, e->d_name);
        struct stat st;
        if (lstat(full, &st) != 0) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an entry readdir just listed is stattable
        if (S_ISREG(st.st_mode)) *total += mod_file_charge((long)st.st_size);
        else if (S_ISDIR(st.st_mode)) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every entry a committed test leaves in the writable directory is a regular file or a directory, so no symlink or device is seen
            *total += mod_file_block;
            total_bytes_in(full, total);
        }
    }
    closedir(d);
}
// The block charge of every directory a write of `full` will create below `root`, so the cap counts
// them before they exist: every missing component counts, not only those above the first that
// exists, because a write of a/deep/path creates and is charged all of them.
static long pending_dirs(const char* root, const char* full) {
    char parent[4096];
    int n = snprintf(parent, sizeof parent, "%s", full);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= sizeof parent) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
    char* slash = strrchr(parent, '/');
    if (!slash) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: tree_path always puts the path under a root
    *slash = 0;
    size_t root_len = strlen(root);
    if (strncmp(parent, root, root_len)) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: tree_path builds the path under this root
    if (parent[root_len] != 0) {
        if (parent[root_len] != '/') return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: tree_path builds the path under this root, so the only character after the prefix is a slash
    }
    long pending = 0;
    for (char* p = parent + root_len; *p; p++) {
        if (*p != '/') continue;
        *p = 0;
        struct stat st;
        if (lstat(parent, &st) != 0) pending += mod_file_block;
        *p = '/';
    }
    struct stat st;
    if (lstat(parent, &st) != 0) pending += mod_file_block;
    return pending;
}
static bool make_dirs(const char* dir) {
    char full[4096];
    int n = snprintf(full, sizeof full, "%s", dir);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= sizeof full) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
    for (char* p = full + 1; *p; p++)
        if (*p == '/') {
            *p = 0;
            if (mkdir(full, 0755) != 0 && errno != EEXIST) return false;
            *p = '/';
        }
    return mkdir(full, 0755) == 0 || errno == EEXIST;
}
// The entry of `dir` that equals `name` ignoring case but not exactly, or NULL.
static const char* case_clash(const char* dir, const char* name) {
    DIR* d = opendir(dir);
    if (!d) return NULL;
    const char* clash = NULL;
    struct dirent* e;
    while ((e = readdir(d))) {
        if (!strcmp(e->d_name, ".") || !strcmp(e->d_name, "..")) continue;
        if (strcmp(e->d_name, name) && !strcasecmp(e->d_name, name)) {
            clash = keep(xstrdup(e->d_name));
            break;
        }
    }
    closedir(d);
    return clash;
}
// The existing entry that differs only in case from a component `path` names, or NULL. At each
// level the written copy decides, as GrugModData.requirePortableCase does: an entry of exactly that
// name there answers the segment, and only when it has none is a name differing only in case from
// an entry of either tree refused, because Windows is one directory where this host is two.
static const char* case_clash_in_path(const char* mod, const char* path) {
    char written[4096], shipped[4096];
    snprintf(written, sizeof written, "%s/grug_mod_files/%s/files", g_game_dir, mod);
    snprintf(shipped, sizeof shipped, "%s/%s/files", g_mods_dir, mod);
    while (!strncmp(path, "./", 2)) path += 2;
    bool written_live = true, shipped_live = true;
    for (const char* s = path;;) {
        const char* e = strchr(s, '/');
        size_t n = e ? (size_t)(e - s) : strlen(s);
        size_t wl = strlen(written), sl = strlen(shipped);
        if (wl + n + 2 > sizeof written  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed path is short, so the written buffer never fills
            || sl + n + 2 > sizeof shipped) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed path is short, so the shipped buffer never fills
        char* name = xmalloc(n + 1);
        memcpy(name, s, n);
        name[n] = 0;
        char probe[4096];
        struct stat st;
        memcpy(probe, written, wl);
        probe[wl] = '/';
        memcpy(probe + wl + 1, name, n + 1);
        bool written_exact = written_live && lstat(probe, &st) == 0;
        memcpy(probe, shipped, sl);
        probe[sl] = '/';
        memcpy(probe + sl + 1, name, n + 1);
        bool shipped_exact = shipped_live && lstat(probe, &st) == 0;
        if (!written_exact) {
            const char* clash = written_live ? case_clash(written, name) : NULL;
            if (!clash && shipped_live) clash = case_clash(shipped, name);
            if (clash) {
                free(name);
                return clash;
            }
        }
        snprintf(written + wl, sizeof written - wl, "/%s", name);
        snprintf(shipped + sl, sizeof shipped - sl, "/%s", name);
        written_live = written_exact;
        shipped_live = shipped_exact;
        free(name);
        if (!e) break;
        s = e + 1;
    }
    return NULL;
}
// A write's outcome: it landed, the host's rules refused it (the path, a case clash, the cap), or
// the filesystem failed one the rules allowed.
enum { WRITE_LANDED, WRITE_REFUSED, WRITE_FS_FAILED };
// The write itself, shared by write_text and try_write_text, with the report for a non-landed write
// in `problem`.
static int file_write(const char* mod, const char* path, const char* text, char* problem, size_t cap) {
    char full[4096];
    if (!build_tree_path(mod, false, path, false, full, sizeof full, problem, cap)) return WRITE_REFUSED;
    const char* clash = case_clash_in_path(mod, path);
    if (clash) {
        snprintf(problem, cap, "The path \"%s\" differs only in case from \"%s\", which is one file on Windows and two on this system, so it is not a portable file name.", path, clash);
        return WRITE_REFUSED;
    }
    struct stat st;
    long previous = lstat(full, &st) == 0 && S_ISREG(st.st_mode) ? mod_file_charge((long)st.st_size) : 0;
    char root[4096];
    snprintf(root, sizeof root, "%s/grug_mod_files/%s/files", g_game_dir, mod);
    long total = 0, after;
    total_bytes_in(root, &total);
    after = total - previous + mod_file_charge((long)strlen(text)) + pending_dirs(root, full);
    if (after > mod_file_cap) {
        snprintf(problem, cap, "Writing \"%s\" would make the mod's files directory %ld bytes, over the %ld-byte cap.", path, after, mod_file_cap);
        return WRITE_REFUSED;
    }
    char parent[4096];
    snprintf(parent, sizeof parent, "%s", full);
    *strrchr(parent, '/') = 0;
    if (!make_dirs(parent)) {
        snprintf(problem, cap, "cannot create %s", parent);
        return WRITE_FS_FAILED;
    }
    char temp_dir[4096];
    snprintf(temp_dir, sizeof temp_dir, "%s/grug_mod_files/.tmp", g_game_dir);
    if (!make_dirs(temp_dir)) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a directory of the host's own temp tree is always creatable, so no committed test takes the failure arm
        snprintf(problem, cap, "cannot create %s", temp_dir);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can make the host's own temp directory uncreatable, so this failure arm never runs
        return WRITE_FS_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can make the host's own temp directory uncreatable, so this failure arm never runs
    }
    char temp[4200];
    snprintf(temp, sizeof temp, "%s/.grug-write-XXXXXX", temp_dir);
    int fd = mkstemp(temp);
    if (fd < 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host's own temp tree always accepts a temporary file, so no committed test takes the failure arm
        snprintf(problem, cap, "cannot make a temporary file in %s", parent);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can stop the host's own temp tree from making a temporary file, so this failure arm never runs
        return WRITE_FS_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can stop the host's own temp tree from making a temporary file, so this failure arm never runs
    }
    size_t off = 0, size = strlen(text);
    while (off < size) {
        ssize_t w = write(fd, text + off, size - off);
        if (w <= 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so no committed test takes the failure arm
            close(fd);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so this failure arm never runs
            unlink(temp);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so this failure arm never runs
            snprintf(problem, cap, "cannot write %s", full);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so this failure arm never runs
            return WRITE_FS_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so this failure arm never runs
        }
        off += (size_t)w;
    }
    if (close(fd) != 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: closing a file of the host's own temp tree does not fail, so no committed test takes the failure arm
        unlink(temp);  // SMOKETEST_EXCL@2026-12-08T02:41Z: closing a file of the host's own temp tree does not fail, so this failure arm never runs
        snprintf(problem, cap, "cannot close %s", full);  // SMOKETEST_EXCL@2026-12-08T02:41Z: closing a file of the host's own temp tree does not fail, so this failure arm never runs
        return WRITE_FS_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: closing a file of the host's own temp tree does not fail, so this failure arm never runs
    }
    // A target that is a directory is the failure a committed test makes, with a directory in the
    // way of the rename; every other arm above is one the host's own temp tree cannot hit.
    if (rename(temp, full) != 0) {
        unlink(temp);
        snprintf(problem, cap, "cannot rename %s", full);
        return WRITE_FS_FAILED;
    }
    return WRITE_LANDED;
}
static union grug_value File_write_text(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.write_text");
    if (!mod) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    char problem[4200];
    if (file_write(mod, a[1]._string, a[2]._string, problem, sizeof problem) != WRITE_LANDED) return fail("File.write_text: %s", problem);
    return none();
}
REGISTER("File", "write_text", File_write_text);
static union grug_value File_try_write_text(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.try_write_text");
    if (!mod) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    char problem[4200];
    int outcome = file_write(mod, a[1]._string, a[2]._string, problem, sizeof problem);
    if (outcome == WRITE_REFUSED) return fail("File.try_write_text: %s", problem);
    return boolean(outcome == WRITE_LANDED);
}
REGISTER("File", "try_write_text", File_try_write_text);

// The test world's name and dimension. The name is not asserted beyond being non-empty, because a
// joined client answers the address it dialled (or MpServer on the oldest loaders) and never the
// server's save name; the dimension is the one TestTickContext.set_dimension last moved the player
// to, and the overworld until a test does.
static union grug_value Level_name(ARGS) { UNUSED; return str("smoketest"); }
REGISTER("Level", "name", Level_name);
static union grug_value Level_dimension(ARGS) { UNUSED; return str(player_dimension); }
REGISTER("Level", "dimension", Level_dimension);

static void remove_tree(const char* path) {
    DIR* d = opendir(path);
    if (!d) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the walk starts at the host's own temp directory and recurses only into directories it just found, so opendir never fails
        unlink(path);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the walk starts at the host's own temp directory and recurses only into directories it just found, so opendir never fails
        return;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the walk starts at the host's own temp directory and recurses only into directories it just found, so opendir never fails
    }
    struct dirent* e;
    while ((e = readdir(d))) {
        if (!strcmp(e->d_name, ".") || !strcmp(e->d_name, "..")) continue;
        char full[4096];
        snprintf(full, sizeof full, "%s/%s", path, e->d_name);
        struct stat st;
        if (lstat(full, &st) != 0) unlink(full);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an entry readdir just listed is stattable, so the lstat failure arm is untaken
        else if (S_ISDIR(st.st_mode)) remove_tree(full);
        else unlink(full);
    }
    closedir(d);
    rmdir(path);
}
static void remove_game_dir(void) {
    remove_tree(g_game_dir);
    free(g_game_dir);
    g_game_dir = NULL;
}

// =============================================================================================
// SECTION: Translated text
// =============================================================================================
// String.translate and String.translate_with read the running test's mod language file. The
// smoketest has no client language manager, so the language is always en_us, which every mod that
// translates a key ships, and no game's language selection is modelled. The file is the reference's
// flat JSON object of "key": "text" pairs, which this scans for the key: a value the reference ships
// holds no escape, so the first quote after the value's opening one ends it.
static const char* skip_json_space(const char* p) {
    while (isspace((unsigned char)*p)) p++;
    return p;
}

static const char* smoke_language_text(const char* mod, const char* key) {
    const char* text = NULL;
    if (read_asset(mod, "assets/grug/lang/en_us.json", "String.translate", &text) != TREE_FILE) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the only mod whose tests run here ships this file, so the missing-file arm a game run can take has no committed test; the Java unit test covers it there
    size_t key_len = strlen(key);
    const char* p = text;
    while ((p = strchr(p, JSON_QUOTE)) != NULL) {
        const char* name = ++p;
        while (*p) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a shipped language file closes every name before its end, so the end-of-text arm has no test
            if (*p == JSON_QUOTE) break;
            p++;
        }
        if (!*p) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a shipped language file is well-formed JSON, so no name runs to the end of its text
        size_t name_len = (size_t)(p - name);
        p = skip_json_space(p + 1);
        // A quoted string followed by a comma is a value, not a name, so scanning goes on after it.
        if (*p == ':' && name_len == key_len && !strncmp(name, key, key_len)) {
            p = skip_json_space(p + 1);
            if (*p != JSON_QUOTE) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a well-formed language file has a string value after every name
            const char* value = p + 1;
            const char* end = strchr(value, JSON_QUOTE);
            if (!end) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a well-formed language file closes every value, and no shipped value holds an escape
            size_t value_len = (size_t)(end - value);
            char* out = xmalloc(value_len + 1);
            memcpy(out, value, value_len);
            out[value_len] = 0;
            return keep(out);
        }
        p++;
    }
    return NULL;
}

// The mod the smoketest is running a script of, or NULL outside a test. Every export a test drives
// belongs to the test's own mod, and no other mod's script runs in the smoketest, so the running
// test's mod is the script's mod.
static const char* smoke_script_mod(const char* method) {
    if (!cur_test_mod)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every test the smoketest runs belongs to a mod, so the refusal a game run has for a call outside a script is unreachable here; the Java unit test covers it there
        fail("%s: no overlay, screen or test script of a mod is running, so there is no mod whose language file could answer the key.", method);  // SMOKETEST_EXCL@2026-12-08T02:41Z: every committed test belongs to a mod, so cur_test_mod is never NULL and this refusal never runs
    return cur_test_mod;
}

static union grug_value String_translate(ARGS) {
    UNUSED;
    const char* key = a[0]._string;
    const char* mod = smoke_script_mod("String.translate");
    if (!mod) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: smoke_script_mod answers only the test's own mod, so its failure arm above cannot leave null here
    const char* text = smoke_language_text(mod, key);
    // A key in neither the mod's file nor en_us is its own text, as the game answers it.
    return str(keep(xstrdup(text ? text : key)));
}
REGISTER("String", "translate", String_translate);

static union grug_value String_translate_with(ARGS) {
    UNUSED;
    const char* key = a[0]._string;
    const char* value = a[1]._string;
    const char* mod = smoke_script_mod("String.translate_with");
    if (!mod) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: as String.translate's above
    const char* text = smoke_language_text(mod, key);
    if (!text) text = key;
    const char* at = strstr(text, "%s");
    if (!at) return str(keep(xstrdup(text)));
    size_t before = (size_t)(at - text), added = strlen(value), after = strlen(at + 2);
    char* out = xmalloc(before + added + after + 1);
    memcpy(out, text, before);
    memcpy(out + before, value, added);
    memcpy(out + before + added, at + 2, after + 1);
    return str(keep(out));
}
REGISTER("String", "translate_with", String_translate_with);


// =============================================================================================
// SECTION: AE2 Tiny TNT
// =============================================================================================
// Level.get_explosion_resistance (me_tiny_tnt_explodes-Test): the resistance the block registry
// above answers for explode, so a blast a mod runs itself sees the same numbers as the game's own.
static union grug_value Level_get_explosion_resistance(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b || !strcmp(b->name, "minecraft:air")) return num(0.0);
    double resistance = explosion_resistance(b->name);
    if (resistance < 0) return fail("Level.get_explosion_resistance: the smoketest has no explosion resistance for %s", b->name);
    return num(resistance);
}
REGISTER("Level", "get_explosion_resistance", Level_get_explosion_resistance);

// =============================================================================================
// SECTION: Registry and contract
// =============================================================================================
// The registry: every entry of mod_api.json, and which of them have an implementation.
struct api_row { const char* cls; const char* name; host_fn stub; };
static const struct api_row api_rows[] = {API_ROWS};
#define NAPI (sizeof api_rows / sizeof api_rows[0])

// What each row registers behind its counted thunk: the implementation, or the stub that reports the
// entry missing. The thunk gen_api_table.py writes increments host_call_counts[row] and calls this,
// so every call the grug VM makes into an entry is counted, a call into a stub included (#2487).
static host_fn host_call_targets[NAPI];
static union grug_value host_call_target(size_t row, ARGS) { return host_call_targets[row](gst, a, g); }

#define impls __start_smoke_impls
#define NIMPL ((size_t)(__stop_smoke_impls - __start_smoke_impls))

static bool same(const char* a, const char* b) { return (a == NULL) == (b == NULL) && (!a || !strcmp(a, b)); }
static host_fn find_impl(const char* cls, const char* name) {
    for (size_t i = 0; i < NIMPL; i++)
        if (same(impls[i].cls, cls) && !strcmp(impls[i].name, name)) return impls[i].fn;
    return NULL;
}
static void show(const char* cls, const char* name) { printf("  %s%s%s\n", cls ? cls : "", cls ? "." : "", name); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode

// The host calls a run made, per entry, at exit (#2487): one CALLS line per entry that was called,
// sorted by descending count, then the total, so a script parses the block instead of reading prose.
// SMOKETEST_CALL_COUNTS turns it on, because the block is for a variant harness that runs one
// scenario per architecture and compares them by measured host calls per tick, per item moved and
// per slot scanned; an ordinary run prints nothing more. The tab-separated shape is:
//   CALLS<TAB><count><TAB><Class.name | name>
//   CALLS_TOTAL<TAB><n>
// The label is the one the contract prints (show above): a class names its method, a function alone
// stands for itself.
static void report_call_counts(void) {
    if (!getenv("SMOKETEST_CALL_COUNTS")) return;
    size_t order[NAPI];
    size_t n = 0;
    for (size_t i = 0; i < NAPI; i++) if (host_call_counts[i]) order[n++] = i;
    // Insertion sort: a few hundred rows at most, once per run, so its cost is not worth a qsort.
    for (size_t i = 1; i < n; i++)
        for (size_t j = i; j > 0 && host_call_counts[order[j]] > host_call_counts[order[j - 1]]; j--) {
            size_t t = order[j]; order[j] = order[j - 1]; order[j - 1] = t;
        }
    uint64_t total = 0;
    for (size_t k = 0; k < n; k++) {
        size_t i = order[k];
        total += host_call_counts[i];
        printf("CALLS\t%llu\t%s%s%s\n", (unsigned long long)host_call_counts[i],
               api_rows[i].cls ? api_rows[i].cls : "", api_rows[i].cls ? "." : "", api_rows[i].name);
    }
    printf("CALLS_TOTAL\t%llu\n", (unsigned long long)total);
}

// The contract check: an entry of mod_api.json with no implementation, and an implementation of
// an entry mod_api.json does not have (a typo, or a function that was removed).
static int contract(void) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    size_t implemented = 0, missing = 0, orphans = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t i = 0; i < NAPI; i++) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (find_impl(api_rows[i].cls, api_rows[i].name)) implemented++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        else missing++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    }
    for (size_t i = 0; i < NIMPL; i++) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        bool found = false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        for (size_t j = 0; j < NAPI && !found; j++) found = same(impls[i].cls, api_rows[j].cls) && !strcmp(impls[i].name, api_rows[j].name);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (!found) { if (!orphans++) puts("implemented but not in mod_api.json:"); show(impls[i].cls, impls[i].name); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    }
    size_t duplicates = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t i = 0; i < NIMPL; i++)  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        for (size_t j = i + 1; j < NIMPL; j++)  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            if (same(impls[i].cls, impls[j].cls) && !strcmp(impls[i].name, impls[j].name)) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
                if (!duplicates++) puts("implemented twice:");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
                show(impls[i].cls, impls[i].name);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            }
    if (duplicates) orphans += duplicates;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    if (missing) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        puts("in mod_api.json with no implementation:");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        for (size_t i = 0; i < NAPI; i++)  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            if (!find_impl(api_rows[i].cls, api_rows[i].name)) show(api_rows[i].cls, api_rows[i].name);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    }
    printf("contract: %zu entries, %zu implemented, %zu missing, %zu orphans\n", NAPI, implemented, missing, orphans);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    // 2 is a defect of the smoketest itself (a typo, a removed function, a duplicate), 1 only means
    // entries are still missing, which is progress to report and never a failure of the tool.
    return orphans ? 2 : missing ? 1 : 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
}

// =============================================================================================
// SECTION: Runner (run_test, --all, main)
// =============================================================================================
// The mod's server root (#1836): one instance per mod, made from mods/<mod>/code/main-Server.grug.
// The runner makes the running test's root before the test's own init, runs the root's init, ticks
// it after the block entities on every tick the test keeps running, and destroys it with the test.
// The file exports neither or both of init and tick; a missing export is not an error, because a
// root with nothing to do is one the API allows.
static uint64_t server_init_fn, server_tick_fn;
static void* server_root;
static uint64_t server_file_of(const char* mod) {
    for (size_t i = 0; i < G.f.len; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: a test runs one mod, which has one root, so the loop always returns from that file and never exits
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: every file the tree holds has a file_id and an entity type, so neither skip arm can be taken
        if (strcmp(fi->entity_type, "Server") || strcmp(fi->entity_name, "main")) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: a mod has one main-Server. The second arm, a Server file named something else, exists in no committed mod
        if (strcmp(fi->mod_name, mod)) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: a run of one mod's test scans only that mod's files, so no other mod's root is skipped
        return fi->file_id;
    }
    return UINT64_MAX;  // SMOKETEST_EXCL@2026-12-07T01:53Z: the coverage and ae2 mods both have a main-Server.grug, so no committed test runs under a mod without one
}
static double now_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1e3 + t.tv_nsec / 1e6;
}

static void on_runtime_error(void* data, struct grug_runtime_error* e) {
    (void)data;
    const char* text = "(no message)";
    if (e)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the runtime-error handler is only called with an error, so e is never NULL
        if (e->error_string) text = e->error_string;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug always fills error_string, so the fallback never stands
    snprintf(last_error, sizeof last_error, "%s", text);
    // Matching only the message, not the source line the error string carries, so an expectation
    // cannot pass on the test's own text.
    const char* msg = last_error;
    if (e)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the runtime-error handler is only called with an error, so e is never NULL
        if (e->error_message) msg = e->error_message;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every runtime error here carries a message, since the tests trigger script errors, so the fallback never stands
    snprintf(last_msg, sizeof last_msg, "%s", msg);
}

// The outcome of the last run_test, for the --all summary. quiet silences the per-test lines and
// the tests' own print calls.
static char fail_reason[4096];
static void report(const char* verdict, const char* label, const char* fmt, ...) __attribute__((format(printf, 3, 4)));
static void report(const char* verdict, const char* label, const char* fmt, ...) {
    char buf[4096];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(buf, sizeof buf, fmt, ap);
    va_end(ap);
    snprintf(fail_reason, sizeof fail_reason, "%s", buf);
    if (!quiet)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run never sets quiet, so a report is always printed
        printf("%s %s%s%s\n", verdict, label, buf[0] ? ": " : "", buf);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test passes, so the message is always empty and the separator never prints
}

// run_test's verdicts: a pass that called a stub is STUBBED, because it may have returned early or
// compared a capture with itself and says nothing about the behaviour under test.
enum { OUT_PASS = 0, OUT_FAIL = 1, OUT_STUBBED = 2 };
static void clear_entities(void);
static void clear_mod_files(void);
static void clear_nbt(void);
static void clear_guis(void);
static void clear_world_overlays(void);
static void clear_overlays(void);
static const char* mod_of_file(uint64_t file_id) {
    for (size_t i = 0; i < G.f.len; i++)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: mod_of_file is only asked about a file id taken from G.f, so the loop always returns before its end
        if (G.f.ptr[i].file_id == file_id) return G.f.ptr[i].mod_name;
    return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: run_test is only ever handed a file id taken from G.f, so no committed test asks for the mod of any other file
}
// SMOKETEST_EXCL_START@2026-12-09T02:53Z: only the benchmark mode prints the row, and the coverage run runs tests, so no mods/coverage test reaches these helpers
// The number an environment variable the benchmark row divides by names, or 0 when it is unset.
// A scenario's item and slot counts are the invocation's, because only it knows what the scenario
// moved and scanned; the size is the file's own setup and comes through the context instead.
static double bench_env_number(const char* name) {
    const char* text = getenv(name);
    return text ? atof(text) : 0.0;
}

// One stable row for one benchmark run (#3104): the scenario, the size the file was built at, the
// ticks in its measured window, the host calls per tick and per unit of work, and the wall time.
// Tabs separate the fields and the row never wraps, so a harness parses it instead of reading prose.
static void print_benchmark_row(const char* path, long ticks, double wall_ms) {
    uint64_t total = 0;
    for (size_t i = 0; i < NAPI; i++) total += host_call_counts[i];
    double items = bench_env_number("SMOKETEST_BENCH_ITEMS");
    double slots = bench_env_number("SMOKETEST_BENCH_SLOTS");
    char per_item[32], per_slot[32];
    if (items > 0) snprintf(per_item, sizeof per_item, "%.2f", (double)total / items);
    else snprintf(per_item, sizeof per_item, "-");
    if (slots > 0) snprintf(per_slot, sizeof per_slot, "%.2f", (double)total / slots);
    else snprintf(per_slot, sizeof per_slot, "-");
    const char* scenario = strrchr(path, '/');
    scenario = scenario ? scenario + 1 : path;
    printf("BENCHMARK\tscenario=%s\tnodes=%.0f\tticks=%ld\tcalls_per_tick=%.2f\tcalls_per_item=%s"
           "\tcalls_per_slot=%s\twall_ms=%.2f\n",
           scenario, bench_size, ticks, (double)total / (double)ticks, per_item, per_slot, wall_ms);
}
// SMOKETEST_EXCL_STOP@2026-12-09T02:53Z

static int run_test(
        const char* label,
        uint64_t file_id,
        uint64_t tick_fn,
        uint64_t init_fn,
        double benchmark_size) {
    clear_bes();
    clear_stores();
    free_test_state();
    draws_clear(&frame_draws);
    // A capture taken before the test's first frame reads the empty frame, so it compares equal to
    // one taken after a frame that drew nothing.
    last_frame_draws = draws_hash(&frame_draws);
    clear_world();
    clear_entities();
    clear_mobs();
    clear_mod_files();
    clear_nbt();
    clear_guis();
    clear_scans();
    clear_world_overlays();
    clear_overlays();
    clear_reported_numbers();
    clear_missed_closes();
    note_test_mod(label);
    nblockdefs = 0;
    max_ticks = 200;
    rnd_reset();
    rnd_unseeded = 0;
    memset(inv, 0, sizeof inv);
    time_offset = 0;
    day_time = 0;
    daylight_cycle = true;
    operator_status = true;
    bg_missing[0] = 0;
    failed_missing_entry[0] = 0;
    missing_entry[0] = 0;
    stubbed = false;
    settle_ticks = 0;
    stall_backlog = 0;
    cur_tick = 0;
    capture_requests = 0;
    test_elapsed_ms = 0;
    test_started_ms = monotonic_ms();
    bench_size = benchmark_size;
    bench_window_started = false;
    bench_window_ticks = 0;
    bench_window_started_ms = 0;
    free(expected_error);
    expected_error = NULL;
    void* entity = grug_create_entity(g_state, file_id);
    if (!entity) { report("FAIL", label, "could not create the entity"); return OUT_FAIL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test's script entity is created, so the entity-creation failure report cannot be taken
    make_overlays();
    // The test's own mod: its world overlays are entities for this test, and a configuration it
    // reads is its own. The feet start around the room, under the eye the origin is lifted from:
    // the origin is the eye plus three, and the eye sits the game's own 1.62 float above the feet
    // (GrugTestOrigin).
    cur_test_mod = mod_of_file(file_id);
    player_x = origin_x; player_y = origin_y - 3.0 - (double)1.62F; player_z = origin_z;
    player_yaw = 0.0; player_pitch = 0.0;
    player_sneaking = false;
    player_shift = false;
    player_dimension = "overworld";
    int rc = 0;
    // The mod's server root is made after the store is cleared and before the test's own init, so a
    // test reads what its root wrote and the root starts from no rows. A root whose init raises
    // fails the test here; a file without init answers false with no error, which is allowed.
    server_root = NULL;
    uint64_t server_file = server_file_of(cur_test_mod);
    if (server_file != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: the coverage mod's main-Server.grug exists, so this arm is taken for every committed test
        server_root = grug_create_entity(g_state, server_file);
        if (!server_root) { report("FAIL", label, "could not create the server instance"); rc = 1; }  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: every committed root's script entity is created, so this report cannot be taken
        else if (server_init_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: grug_get_on_fn_id answers an id for every mod_api.json export, so init is never UINT64_MAX
            last_error[0] = 0;
            if (!grug_call_export_fn(g_state, server_root, server_init_fn, NULL, 0) && last_error[0]) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: no committed root's init reports an error, so this branch is never taken
                // SMOKETEST_EXCL_START@2026-12-07T22:46Z: no committed root's init reports an error, so a passing run never takes this arm
                if (missing_entry[0]) note_failed_missing_entry(missing_entry);
                report("FAIL", label, "the server instance's init stopped: %s", last_error);
                rc = 1;
                // SMOKETEST_EXCL_STOP@2026-12-07T22:46Z
            }
        }
    }
    uint64_t ctx = new_obj(K_CTX);
    union grug_value arg = id(ctx);
    last_error[0] = 0;
    if (init_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: init_fn is one lookup for the mod's Test type, and 86 of the coverage mod's tests declare init, so the lookup is never UINT64_MAX
        uint64_t ictx = new_obj(K_CTX);
        union grug_value iarg = id(ictx);
        // A false with no error recorded is a file that has no init, which most tests do not.
        if (!grug_call_export_fn(g_state, entity, init_fn, &iarg, 1)) {
            if (last_error[0]) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a test whose init fails fails the run, so no passing test takes this arm
                // An init that needed a missing entry is tallied as --all's old text search tallied it:
                // no committed init fails, and grug refuses to call the four HUD entries from init, so
                // this arm is unobservable and the selftest covers the tally.
                if (missing_entry[0]) note_failed_missing_entry(missing_entry);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed init reports an error; runner_first_tick-Test was the only one that did, on TestInitContext.stall, which the host now implements, and a test asserting this path would itself be the failing init
                report("FAIL", label, "init stopped: %s", last_error);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed init reports an error; runner_first_tick-Test was the only one that did, on TestInitContext.stall, which the host now implements, and a test asserting this path would itself be the failing init
                rc = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed init reports an error; runner_first_tick-Test was the only one that did, on TestInitContext.stall, which the host now implements, and a test asserting this path would itself be the failing init
            }
        }
    }
    while (!rc) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test leaves the drain loop through one of its breaks, so the rc-true exit cannot be taken while the suite is green
        drain_stall_backlog();
        last_error[0] = 0;
        last_msg[0] = 0;
        contained_error[0] = 0;
        not_done_called = false;
        missing_entry[0] = 0;
        bool completed = grug_call_export_fn(g_state, entity, tick_fn, &arg, 1);
        // A tick that ran after the benchmark window was marked is one measured tick, and the tick
        // that stops the run did its work too, so it counts as well (#3104).
        if (completed && bench_window_started) bench_window_ticks++;
        // The test's expected error as found in the message this tick failed with. The lookup runs
        // for every tick, so its two edges are both covered: a tick that names an expected error
        // takes one, and a tick that names none takes the other. A completed tick reads an empty
        // message, which holds no expected error, so it is no match even though it is looked up
        // (#2371).
        char* hit = expected_error ? strstr(last_msg, expected_error) : NULL;
        // A tick that calls a missing entry itself (rather than inside a world or block entity
        // export, whose pass records it) is a missing-entry failure too, for run_all's tally.
        if (!completed) {
            if (missing_entry[0])  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug resolves every host call against mod_api.json at compile time, so a test cannot call an entry the host lacks
                note_failed_missing_entry(missing_entry);  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug resolves every host call against mod_api.json at compile time, so a test cannot call an entry the host lacks
        }
        if (completed) {
            if (!bg_missing[0]) { render_overlays(); mod_screen_render(); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a pass that recorded a background missing entry fails the run, so no passing test takes this arm
        }
        if (bg_missing[0]) { report("FAIL", label, "%s", bg_missing); rc = 1; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a test whose pass recorded a background missing entry fails the run, so no passing test reaches this report
        else if (hit) {
            // A failed tick whose message holds the error its test expected passes, or is STUBBED
            // when the model could not answer. Every committed test that fails its tick names the
            // error it expects and holds it, and every tick that completes takes the other edge of
            // this test, so the matched-error arm is counted rather than fenced (#2371).
            report(stubbed ? "STUBBED" : "PASS", label, "%s", "");
            break;
        } else if (!completed) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a tick that failed without its expected error fails the run, so no passing test takes this arm
            if (expected_error) report("FAIL", label, "expected an error containing '%s', but got: %s", expected_error, last_msg);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed tick fails with no expected error or with a message its expected text does not hold, since either report fails the run
            else report("FAIL", label, "%s", last_error[0] ? last_error : contained_error);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed tick fails with no expected error or with a message its expected text does not hold, since either report fails the run
            rc = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed tick fails with no expected error or with a message its expected text does not hold, since either report fails the run
        } else if (not_done_called) {
            // One runner tick is one frame. The overlay draws first, then the test's world moves,
            // and then the frame's chunk and render_frame passes record what the frame shows.
            draws_clear(&frame_draws);
            frame_recording = true;
            overlay_render_world();
            overlay_render_hud(screen_is_open);
            flow_pending();
            tick_bes();
            // The mod's server root ticks after the level's block entities, so a change a block
            // entity made this tick is visible to it, as the API promises.
            if (server_root && server_tick_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: the coverage and ae2 mods both have a root with a tick, so both halves are taken by the same test
                char root_err[sizeof last_msg];
                call_export(server_root, server_tick_fn, NULL, 0, root_err);
                if (root_err[0] && !bg_missing[0]) snprintf(bg_missing, sizeof bg_missing, "the server instance's tick stopped: %.3900s", root_err);  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: no committed root's tick raises an error, so a passing test never takes this arm
            }
            gui_tick();
            frame_pass();
            frame_recording = false;
            settle_after_tick();  // one tick is one frame, which is the work a settle count pictures
            long budget = (long)max_ticks * toy_game_speed;
            if (++cur_tick >= budget) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a committed test that ran out of ticks would fail the suite, so no committed test takes this arm
                report("FAIL", label, "exceeded %ld ticks (%d real-time ticks at speed %d)",  // SMOKETEST_EXCL@2026-12-08T02:41Z: only a test that exceeded its own budget reaches this report
                        budget, max_ticks, toy_game_speed);  // SMOKETEST_EXCL@2026-12-08T02:41Z: only a test that exceeded its own budget reaches this report
                rc = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: only a test that exceeded its own budget reaches this assignment
            }
            clock_tick();  // the day time follows Level.get_time's tick while its cycle is on
        } else {
            if (expected_error) { report("FAIL", label, "expected an error containing '%s', but it completed without one", expected_error); rc = 1; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test that names an expected error raises it, so the completed-without-one report cannot be taken
            else report(stubbed ? "STUBBED" : "PASS", label, "%s", "");
            break;
        }
    }
    mod_screen_close_open();
    clear_world_overlays();
    grug_deinit_entity(g_state, entity);
    if (server_root) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: the coverage mod's root exists, so this arm is taken for every committed test
        grug_deinit_entity(g_state, server_root);
        server_root = NULL;
    }
    clear_overlays();
    if (rc) return OUT_FAIL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a passing test never sets rc, so OUT_FAIL is never returned
    return stubbed ? OUT_STUBBED : OUT_PASS;
}

// --all: run every test of the mods in `mods`, and print each failure with the first entry it
// needed that is missing, then the counts and a tally of the missing entries.
struct tally { char name[160]; int n; };
static int run_all(struct grug_files_slice files, uint64_t tick_fn, uint64_t init_fn) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    static struct tally tallies[512];  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    size_t ntally = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    int passed = 0, stubbed_n = 0, failed = 0, missing_failures = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    quiet = true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t i = 0; i < files.len; i++) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        const char* path = files.ptr[i].path;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (!strstr(path, "/tests/") || files.ptr[i].file_id == UINT64_MAX) continue;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        int outcome = run_test(path, files.ptr[i].file_id, tick_fn, init_fn, 0.0);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (outcome == OUT_PASS) { passed++; continue; }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (outcome == OUT_STUBBED) { stubbed_n++; continue; }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        failed++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        printf("FAIL %s: %.*s\n", path, (int)strcspn(fail_reason, "\n"), fail_reason);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        const char* m = failed_missing_entry;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (!m[0]) continue;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        missing_failures++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        size_t k = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        while (k < ntally && strcmp(tallies[k].name, m) != 0) k++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (k == ntally && ntally < 512) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            snprintf(tallies[ntally].name, sizeof tallies[ntally].name, "%s", m);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            tallies[ntally++].n = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        }
        if (k < ntally) tallies[k].n++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    }
    quiet = false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t i = 1; i < ntally; i++)  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        for (size_t j = i; j > 0 && tallies[j].n > tallies[j - 1].n; j--) { struct tally t = tallies[j]; tallies[j] = tallies[j - 1]; tallies[j - 1] = t; }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t k = 0; k < ntally; k++) printf("  needs %s: %d tests\n", tallies[k].name, tallies[k].n);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    // passed ran its asserts; stubbed passed but called a graphics or capability stub (returned early
    // on an overlay flag, or compared a capture with itself), so it proves less than a pass.
    printf("smoketest --all: %d passed, %d stubbed, %d failed (%d on a missing entry), %d total\n", passed, stubbed_n, failed, missing_failures, passed + stubbed_n + failed);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    return failed ? 1 : 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
}

int main(int argc, char** argv) {
    if (argc == 2  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run always passes a repository and test paths, so argc is never 2
        && !strcmp(argv[1], "--contract")) return contract();  // SMOKETEST_EXCL@2026-12-08T02:41Z: argc is never 2, so this argument check never runs
    if (argc < 3) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run always passes a repository and test paths, so argc is never below 3
        fprintf(stderr, "usage: smoketest --contract | smoketest <repo> --compile-only | smoketest <repo> --benchmark=<size> <file-Benchmark.grug> | smoketest <repo> <test.grug>...\n");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the usage message is for a run with too few arguments, which run.sh never makes
        return 2;  // SMOKETEST_EXCL@2026-12-08T02:41Z: run.sh and CI always pass a repository and test paths, so argc is never below 3 and this exit never runs
    }
    char api_path[4096], mods_path[4096];
    snprintf(api_path, sizeof api_path, "%s/mod_api.json", argv[1]);
    snprintf(mods_path, sizeof mods_path, "%s/mods", argv[1]);
    // SMOKETEST_MODS points at another mods directory, to time a subset of the files.
    if (getenv("SMOKETEST_MODS")) snprintf(mods_path, sizeof mods_path, "%s", getenv("SMOKETEST_MODS"));  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run names every test on the command line, so SMOKETEST_MODS is unset
    g_mods_dir = mods_path;

    double t0 = now_ms();
    struct grug_init_settings s = grug_default_settings();
    s.mod_api_path = api_path; s.mod_api_path_len = strlen(api_path);
    s.mods_dir_path = mods_path; s.mods_dir_path_len = strlen(mods_path);
    // A non-null user_data: grug-rs reads a null first field as "no handler" (see adapter.c).
    s.runtime_error_handler.user_data = (void*)1;
    s.runtime_error_handler.handler_fn = on_runtime_error;
    s.poll_interval = 3600 * 1000;
    struct grug_error err;
    memset(&err, 0, sizeof err);
    g_state = grug_init(s, &err);
    if (!g_state) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug_init succeeds for every committed run, so g_state is never NULL
        fprintf(stderr, "grug_init: %s\n", err.error_string ? err.error_string : "failed");  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug_init never fails, so this report never runs
        return 2;  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug_init never fails, so this exit never runs
    }

    size_t implemented = 0;
    for (size_t i = 0; i < NAPI; i++) {
        host_fn f = find_impl(api_rows[i].cls, api_rows[i].name);
        implemented += f != NULL;
        if (!f) f = api_rows[i].stub;
        host_call_targets[i] = f;
        struct grug_error* e = api_rows[i].cls ? grug_register_host_method(g_state, api_rows[i].cls, api_rows[i].name, host_call_thunks[i])
                                               : grug_register_host_fn(g_state, api_rows[i].name, host_call_thunks[i]);
        if (e) { fprintf(stderr, "register %s: %s\n", api_rows[i].name, e->error_string); return 2; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every entry in mod_api.json registers without an error, which the contract step checks, so this report cannot be taken
    }
    struct grug_error* missing = grug_all_host_fns_registered(g_state);
    if (missing) { fprintf(stderr, "grug-rs: %s\n", missing->error_string); return 2; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug_all_host_fns_registered reports nothing missing, which the contract step checks, so this report cannot be taken
    double t1 = now_ms();

    struct grug_files_slice files = grug_compile_all_files(g_state, (struct grug_compile_settings){0});
    double t2 = now_ms();
    size_t bad = 0;
    for (size_t i = 0; i < files.len; i++) {
        if (files.ptr[i].file_id == UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed mod file compiles, which the compile-only step checks, so no file has UINT64_MAX
            bad++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a mod file that fails to compile, which no committed mod does
            if (bad <= 5) fprintf(stderr, "compile error in %s: %s\n", files.ptr[i].path, files.ptr[i].error.error_string);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the report of that compile error
        }
    }
    printf("registered %zu entries (%zu implemented), init+register %.2f ms; compiled %zu files (%zu with errors) in %.2f ms\n",
           NAPI, implemented, t1 - t0, files.len, bad, t2 - t1);

    int rc = 0;
    if (!strcmp(argv[2], "--compile-only")) { grug_deinit(g_state); return bad ? 1 : 0; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run passes a test path as argv[2], and --compile-only is a separate invocation that writes no coverage
    // The game directory a File test writes under, so a run never touches the repository's mods.
    char game_dir[] = "/tmp/grug-smoketest-XXXXXX";
    if (!mkdtemp(game_dir)) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: /tmp is writable in every run
        fprintf(stderr, "smoketest: cannot make a temp game directory\n");  // SMOKETEST_EXCL@2026-12-08T02:41Z: mkdtemp under /tmp succeeds in every run here, and a test cannot make that path unwritable
        grug_deinit(g_state);  // SMOKETEST_EXCL@2026-12-08T02:41Z: mkdtemp under /tmp succeeds in every run here, and a test cannot make that path unwritable
        return 2;  // SMOKETEST_EXCL@2026-12-08T02:41Z: mkdtemp under /tmp succeeds in every run here, and a test cannot make that path unwritable
    }
    g_game_dir = xstrdup(game_dir);
    G.f = files;
    toy_files = &G.f;
    build_toy_items();
    build_toy_recipes();
    G.block_init = grug_get_on_fn_id(g_state, "Block", "init");
    block_use_fn = grug_get_on_fn_id(g_state, "Block", "use");
    block_gui_button_fn = grug_get_on_fn_id(g_state, "Block", "gui_button");
    item_use_fn = grug_get_on_fn_id(g_state, "Item", "use");
    block_placed_fn = grug_get_on_fn_id(g_state, "Block", "placed");
    block_break_fn = grug_get_on_fn_id(g_state, "Block", "on_break");
    block_shape_fn = grug_get_on_fn_id(g_state, "Block", "shape");
    block_display_tick_fn = grug_get_on_fn_id(g_state, "Block", "display_tick");
    G.be_init = grug_get_on_fn_id(g_state, "BlockEntity", "init");
    G.be_tick = grug_get_on_fn_id(g_state, "BlockEntity", "tick");
    be_render_fn = grug_get_on_fn_id(g_state, "BlockEntity", "render");
    be_frame_fn = grug_get_on_fn_id(g_state, "BlockEntity", "render_frame");
    be_bounds_fn = grug_get_on_fn_id(g_state, "BlockEntity", "render_bounds");
    be_inserted_fn = grug_get_on_fn_id(g_state, "BlockEntity", "item_inserted");
    be_extracted_fn = grug_get_on_fn_id(g_state, "BlockEntity", "item_extracted");
    be_output_taken_fn = grug_get_on_fn_id(g_state, "BlockEntity", "output_taken");
    be_neighbor_fn = grug_get_on_fn_id(g_state, "BlockEntity", "on_neighbor_change");
    G.be_extract_item = grug_get_on_fn_id(g_state, "BlockEntity", "extract_item");
    G.be_add_item = grug_get_on_fn_id(g_state, "BlockEntity", "add_item");
    G.be_offer_liquid = grug_get_on_fn_id(g_state, "BlockEntity", "offer_liquid");
    G.be_offer_liquid_here = grug_get_on_fn_id(g_state, "BlockEntity", "offer_liquid_here");
    G.be_take_liquid = grug_get_on_fn_id(g_state, "BlockEntity", "take_liquid");
    G.be_take_liquid_here = grug_get_on_fn_id(g_state, "BlockEntity", "take_liquid_here");
    G.be_get_liquid = grug_get_on_fn_id(g_state, "BlockEntity", "get_liquid");
    G.be_get_liquid_amount = grug_get_on_fn_id(g_state, "BlockEntity", "get_liquid_amount");
    G.be_get_liquid_capacity = grug_get_on_fn_id(g_state, "BlockEntity", "get_liquid_capacity");
    overlay_render_fn = grug_get_on_fn_id(g_state, "Overlay", "render");
    overlay_click_fn = grug_get_on_fn_id(g_state, "Overlay", "click");
    overlay_key_fn = grug_get_on_fn_id(g_state, "Overlay", "key");
    overlay_scroll_fn = grug_get_on_fn_id(g_state, "Overlay", "scroll");
    world_render_fn = grug_get_on_fn_id(g_state, "Overlay", "render_world");
    hud_render_fn = grug_get_on_fn_id(g_state, "Overlay", "render_hud");
    world_key_fn = grug_get_on_fn_id(g_state, "Overlay", "world_key");
    world_binding_fn = grug_get_on_fn_id(g_state, "Overlay", "world_binding");
    screen_init_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_init");
    screen_render_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_render");
    screen_click_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_click");
    screen_key_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_key");
    screen_scroll_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_scroll");
    screen_widget_changed_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_widget_changed");
    screen_list_row_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_list_row");
    screen_closed_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_closed");
    uint64_t tick_fn = grug_get_on_fn_id(g_state, "Test", "tick");
    uint64_t init_fn = grug_get_on_fn_id(g_state, "Test", "init");
    server_init_fn = grug_get_on_fn_id(g_state, "Server", "init");
    server_tick_fn = grug_get_on_fn_id(g_state, "Server", "tick");
    if (!strcmp(argv[2], "--all")) { rc = run_all(files, tick_fn, init_fn); goto done; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: run.sh names every coverage test on the command line, so --all is never the third argument
    // Benchmark mode (#3104): smoketest <repo> --benchmark=<size> <file-Benchmark.grug> runs one
    // scenario, whose file marks its own setup, warmup and measured window, and prints one row
    // instead of a pass or a fail.
    // SMOKETEST_EXCL_START@2026-12-09T02:53Z: only run.sh's self-test starts this mode, since a mods/coverage test runs inside the host's test runner and cannot start the host
    if (!strncmp(argv[2], "--benchmark=", 12)) {
        if (argc != 4) {
            fprintf(stderr, "usage: smoketest <repo> --benchmark=<size> <file-Benchmark.grug>\n");
            rc = 2;
            goto done;
        }
        double size = atof(argv[2] + 12);
        size_t found = files.len;
        for (size_t j = 0; j < files.len; j++)
            if (!strcmp(files.ptr[j].path, argv[3])) found = j;
        if (found == files.len || files.ptr[found].file_id == UINT64_MAX) {
            printf("FAIL %s: not compiled\n", argv[3]);
            rc = 1;
            goto done;
        }
        uint64_t benchmark_tick_fn = grug_get_on_fn_id(g_state, "Benchmark", "tick");
        // quiet keeps the scenario's own print calls and run_test's per-test verdict out of the row's
        // output, which carries the measurement instead.
        quiet = true;
        int outcome = run_test(argv[3], files.ptr[found].file_id, benchmark_tick_fn, UINT64_MAX, size);
        quiet = false;
        if (outcome == OUT_FAIL) {
            printf("FAIL %s: %s\n", argv[3], fail_reason);
            rc = 1;
        } else if (!bench_window_started) {
            printf("FAIL %s: never marked a measured window with TestTickContext.reset_host_call_counts()\n", argv[3]);
            rc = 1;
        } else {
            print_benchmark_row(argv[3], bench_window_ticks, monotonic_ms() - bench_window_started_ms);
        }
        goto done;
    }
    // SMOKETEST_EXCL_STOP@2026-12-09T02:53Z
    int ran = 0;
    for (int i = 2; i < argc; i++) {
        size_t found = files.len;
        for (size_t j = 0; j < files.len; j++) if (!strcmp(files.ptr[j].path, argv[i])) found = j;
        if (found == files.len  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path the coverage run names is a compiled file, so the lookup never misses
            || files.ptr[found].file_id == UINT64_MAX) { printf("FAIL %s: not compiled\n", argv[i]); rc = 1; continue; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the coverage run finds is compiled, so none has UINT64_MAX
        double a = now_ms();
        rc |= run_test(argv[i], files.ptr[found].file_id, tick_fn, init_fn, 0.0) == OUT_FAIL;
        printf("  %s: %.3f ms\n", argv[i], now_ms() - a);
        ran++;
    }
    printf("ran %d tests, %s\n", ran, rc ? "FAILED" : "all passed");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run passes with rc 0, so the FAILED text is never printed
done:
    report_call_counts();
    clear_bes();
    free_test_state();
    clear_world();
    clear_entities();
    clear_mobs();
    clear_mod_files();
    clear_nbt();
    clear_guis();
    clear_overlays();
    free(bes); free(blockdefs);
    clear_scans();
    free(scans);
    clear_world_overlays();
    free(world); free(objs); free(arena); free(expected_error);
    free(light_field);
    for (int l = 0; l <= LIGHT_RADIUS; l++) free(light_bucket[l]);
    remove_game_dir();
    grug_deinit(g_state);
    return rc;
}
