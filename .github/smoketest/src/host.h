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
// The host is split by topic into the .c files of this directory, which this header joins:
//   core.c             objects, the string arena and errors
//   world.c            the toy world, light and scans
//   context.c          runner state, TestTickContext and Test
//   level.c            Level, Vec3, BlockPos, Option and Math
//   strings.c          String, generic host functions and print
//   items.c            items, resource locations and the item list
//   recipes.c          recorded draws and recipes
//   block_entities.c   block entities, world overlay passes and the block registry
//   inventory.c        energy, slots, responses and crafting
//   liquids.c          liquids
//   saved_data.c       redraw, saved state and NBT
//   block_use.c        block use, display ticks, shapes and item entities
//   mobs.c             mobs
//   mod_store.c        the mod store
//   overlay_contexts.c world overlay contexts, configuration and scans
//   graphics.c         runner settings and graphics stubs
//   overlays.c         overlays and overlay input
//   screens.c          screens a mod owns and chat
//   mod_files.c        mod files and translated text
//   runner.c           registry, contract, run_test, --all and main
// Each new entry goes inside the file and section of its topic, so parallel changes stay local.
// A symbol that a second file needs loses its `static` and is declared here.
#ifndef SMOKETEST_HOST_H
#define SMOKETEST_HOST_H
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

// One row per option and per key binding a mod declares in its about.json, which the host owns: the
// smoketest has no config file, so a read answers the declared default.
#include "mod_config.inc"

struct be;
struct block;
struct blockdef;
struct declared_liquid;
struct draw_list;
struct ent;
struct files_ref;
struct gui;
struct impl;
struct inv_slot;
struct list;
struct modfile;
struct obj;
struct overlay;
struct recipe;
struct slot;
struct store;
struct store_row;
struct square_scan;
struct test_box;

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
    K_PRIMED,
    K_ENTITY,
    K_HARVEST,
    K_CHEST_LOOT,
    K_VILLAGER_TRADES,
    K_CRAFTING,
    K_RAY_HIT,
    K_USE_CTX,
    K_ITEM_USE_CTX,
    K_COLOR,
    K_GUI,
    K_DISPLAY_CTX,
    K_TOOLTIP_CTX,
    K_ICON_CTX,
    K_BREAK_SPEED_CTX,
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
    double hit[3];  // where a ray met its block, for RayHit.position
};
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
    int meta;  // Level.get_block_metadata, 0 for a block without a variant
};
// Block light as a real level holds it: the game spreads one level less per block through the six
// neighbours and a block that blocks light stops it. The scatter model this replaces (one level less
// per block of Manhattan distance, whatever lay between) let a torch shine through the stone roof a
// fixture lays over it, which no level does and which set_time-Test and overlay_crosses-Test both read
// (#1586). The field is rebuilt over the world's own blocks when a read first follows a write, so a
// scan of thousands of squares costs one walk of the world rather than one per square. A cell beyond
// the field is more than a light's radius from every block the world holds, so it is dark.
#define LIGHT_RADIUS 15
struct test_box {
    long px, py, pz, min_x, max_x, min_z, max_z;
    long torch_floor_y, torch_y, wall_bottom_y, ceiling_y;
};
// One square a scan kept: its position and the two lights a mod's rule reads.
struct square { long x, y, z; int block_light, sky_light; };
struct square_scan { struct square* squares; size_t count; };
// The one entity per overlay file, made by make_overlays below and asked by the world passes here.
struct overlay {
    void* entity;
    const char* name;  // the clean entity name GrugOverlayScripts keys the file by
    const char* mod;
    const char* path;
};
struct impl { const char* cls; const char* name; host_fn fn; };
#define SMOKE_CAT2(a, b) a##b
#define SMOKE_CAT(a, b) SMOKE_CAT2(a, b)
#define REGISTER(cls, name, fn) \
    static const struct impl SMOKE_CAT(smoke_impl_, __LINE__) __attribute__((used, section("smoke_impls"), aligned(8))) = {cls, name, fn}
#define ARGS void* gst, const union grug_value a[], const struct grug_type g[]
#define UNUSED (void)gst; (void)a; (void)g
// The player and their inventory, as held_item-Test, hotbar_reset_a-Test and overlay-Test assert them:
// one local player with 36 slots, the first of them the hotbar slot the game has selected, which is
// what Player.get_held_item and TestTickContext.get_held_count read as the hand. The runner empties
// the inventory before every test, set_held_item and clear_held_item write the hand, clear_inventory
// empties the whole inventory through the same reset the runner runs, and a give fills the first
// free slot, so a give lands in the hand only because the test starts with an empty inventory, as it
// does in the game. The hotbar selection never moves and nothing else about the player is modelled
// (the hotbar keys and the use of items wait for a committed test that needs them).
#define INV_SLOTS 36
#define INV_HELMET INV_SLOTS  // the worn helmet, after the slots a given or picked up item can go to
// A hand slot also carries its stack's data bag index plus one, as a block entity's slot does, so
// the stack a test fills through Player.get_held_stack keeps what it wrote for the item's own use and
// for the next read.
struct inv_slot { bool has; uint64_t item; double count; uint64_t data; double damage; };
// The smoketest paints nothing, so a chunk or frame pass records what a mod asked to draw: the kind
// of draw, the resource, item or liquid it names, and its coordinates or arguments. Two captures of
// one session compare this record instead of pixels (#2183). A call the game would refuse rather
// than draw raises a grug error, which stops the export at that call and records nothing for it, so
// the draws made before it stay in the frame.
enum draw_kind { DRAW_BOX, DRAW_MODEL, DRAW_ITEM, DRAW_LIQUID, DRAW_LINE, DRAW_TRIANGLE, DRAW_TEXT };
struct draw {
    enum draw_kind kind;
    const char* name;  // a texture, model, item or liquid name, or NULL for a line or triangle
    double v[10];      // a triangle's three corners and its colour, the most any draw carries
    int nv;
};
struct draw_list { struct draw* d; size_t n, cap; };
// The mod store's rows (mod_store.c), which an item view lists.
struct store_num { char* key; double value; };
struct store_text { char* key; char* value; };
struct store_item { char* key; uint64_t value; };  // an item field: the Item's handle, not the name
// A stack field of a record (Store.set_list_stack): its own copy of the stack and its data.
struct store_stack { char* key; uint64_t item; double damage, count; size_t data; };
struct store_record {
    struct store_stack* stacks; size_t nstacks;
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
struct store { char* mod; struct store_row* rows; size_t nrows; bool is_item_data; const char* custom_name; double fortune, silk_touch; };
// Block entities. A block with a BlockEntity script gets a grug entity when it is placed, whose
// init() runs at once (block_entity_init_moment-Test) and whose tick() runs once per runner tick
// (the toy world has no game-tick/frame split). A block entity's handle is its grug entity's id,
// which is what `me` holds, set with grug_set_next_entity_id before the entity is created because
// the member scope already calls me.block_pos(). The ids start far above the object table's.
#define BE_BASE (1ull << 40)
struct kv { char* k; double v; };
size_t copy_data(size_t seed);
// A saved record's numbers, its item, and the stack set_saved_list_stack keeps beside them.
struct record { struct kv* n; size_t nn; uint64_t item; bool has_item; uint64_t stack_item; double stack_count, stack_damage; size_t stack_data; bool has_stack; };
struct text { char* k; char* v; };
struct list { char* name; struct record* r; size_t nr; };
struct slot { bool has; uint64_t item; double count, damage; size_t data; };  // data + 1 names the stack's item data bag, 0 for a stack with none
// The vanilla tiles whose slots the reference maps by side through ISidedInventory, as
// GrugInsertSlots.VanillaTile names them. A block entity of any other kind takes the size arms.
enum { TILE_PLAIN = 0, TILE_FURNACE, TILE_BREWING_STAND };
struct be {
    char* custom_name;  // the name a renamed block item gave the block, or NULL
    unsigned char out[6];  // BlockEntity.set_redstone_output, by face
    int light;  // BlockEntity.set_light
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
    bool has_result; const char* res_name; double res_count, res_damage; size_t res_data;  // the cached crafting result
    bool has_insertable, has_extractable; double ins_first, ins_last, ext_first, ext_last;  // declared slot ranges
    // The chunk mesh a custom render builds, cached as the hash of what its render() drew, and the
    // frame hook the entity has.
    bool custom_render, has_render, has_render_frame;
    bool frame_render_bounds;  // the block declared set_frame_render_bounds, so render_bounds decides
    bool chunk_dirty;         // a rebuild is owed: the entity is new or its script asked for one
    bool viewer_asked;        // the cached draws asked RenderContext.get_viewer,
    uint64_t viewer_hotbar;   // and were built while the hotbar hashed to this
    long built_world_rev;     // the world revision the cached draws were built from
    uint64_t chunk_hash;      // what the cached chunk draws hashed to
};
struct files_ref {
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
};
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
struct blockdef { const char* name; long be_file; long slots; bool shape; bool drops_nothing; bool custom_render; bool opaque_cube; bool display_tick; bool frame_render_bounds; float resistance; float light; bool slab; bool stairs; bool face_meta; float hardness; uint64_t listed[4]; int nlisted; bool needs_pickaxe; char harvest_tool[10]; double harvest_level; const char* liquid; bool replaceable; bool untargetable; };
enum { BLOCK_UNRESOLVED = -2, BLOCK_NO_ENTITY = -1 };  // anything else is the BlockEntity file's index
// LiquidResponse's three answers (the liquidity rules in mods/coverage/tests). r->x holds an
// amount and r->str a liquid name; r->z is the answer's kind.
enum { LIQ_AMOUNT = 1, LIQ_LIQUID, LIQ_NONE };
// The crafting result. A grug block entity holds one cached result, which update_recipe_output sets from the
// nine slots at a start slot and take_crafting_result removes from, as the loaders' GrugBlockEntity does
// (a take pays nothing: the ingredients stay until the script consumes them). A recipe is a mod's
// (recipes.inc, generated from mods/*/data/*/recipes) or one of the few vanilla recipes a committed test
// asserts: the game's own table is not modelled, so a grid that matches nothing marks the test stubbed.
struct recipe { int shaped, w, h; const char* result; int count; const char* cells[9]; };
// Liquid (tank-*-Test in mods/buildcraft, and the LiquidResponse rules in mods/coverage). A liquid is
// the still liquid's canonical name, and the smoketest keeps none of its own: every question is
// dispatched to the block entity's export, as the host does. -1 is the host's answer to an offer or
// a take that has no export, and 0 the answer to an amount it cannot ask for.
// The liquids a mod declared with declare_liquid, beyond water and lava, which are liquids always.
// A mod's liquid is named only by its declaration, even when it also has a still block, and
// BuildCraft's fuel has no block at all. The list lasts as long as the process and not one test,
// because the declaration is the mod's and a later test must still see it, so the names are copied
// rather than kept in a test's arena.
struct declared_liquid { const char* name; struct declared_liquid* next; };
// The record a call names, or NULL after raising the error.
// What a record index asks of a list of `n` records (`exists`: the list was ever created).
enum idx_check { IDX_OK, IDX_NOT_WHOLE, IDX_NO_RECORD };
// Item entities (item_entity-Test, count_item_entities-Test): one record per item_entity call, whose
// ItemEntity and Entity handles both carry its index in x. It is in the world once Entity.spawn ran,
// and a world query counts only those. The test runner does not tick entities, so none moves, ages or
// is picked up. A query takes the entities within the radius of the point (a sphere); a loader may
// query a box instead, and no committed test tells the two apart, because count_item_entities-Test
// asserts the corner case in a form both pass.
// `data` is the stack's data bag index plus one, `own` the entity's own store's, both 0 until something
// asks, and `dead` marks an entity a mod discarded, whose handles may not be used again.
struct ent { double x, y, z; uint64_t item; double damage, count, delay, vx, vy, vz; bool spawned, dead; size_t data, own; };
// The mob cap rules Level.get_mob_cap follows, by the version that owns each (#2221, #1252). The
// smoketest models one version, named "smoketest", which is neither 1.20.6 nor Alpha, so the rule it
// answers by is the one Beta 1.7.3 and 1.2.5 share, and the other two are their loaders' own rules.
enum mob_cap_rule { MOB_CAP_ALPHA, MOB_CAP_BETA_1_7_3, MOB_CAP_1_20_6 };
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
struct gui { size_t nrects, ntrimmed, nicons, noverlay_rects, nsheets, ngrids; int32_t grid_start[GUI_MAX_ENTRIES], grid_x[GUI_MAX_ENTRIES], grid_y[GUI_MAX_ENTRIES]; size_t nresults, nslots, nbars, ngauges, nimages, ntexts; int32_t slot_index[GUI_MAX_SLOTS], slot_x[GUI_MAX_SLOTS], slot_y[GUI_MAX_SLOTS]; uint64_t slot_owner[GUI_MAX_SLOTS], slot_accepts[GUI_MAX_SLOTS]; int32_t width, height; size_t nviews; const char* view_list[GUI_MAX_VIEWS]; int32_t view_x[GUI_MAX_VIEWS], view_y[GUI_MAX_VIEWS], view_cols[GUI_MAX_VIEWS]; size_t nbuttons; const char* button_name[GUI_MAX_ENTRIES]; int32_t button_x[GUI_MAX_ENTRIES], button_y[GUI_MAX_ENTRIES], button_w[GUI_MAX_ENTRIES], button_h[GUI_MAX_ENTRIES]; bool fit; int32_t fit_base, fit_reserved, fit_max_rows, fit_rows; const char* view_button; const char* scroll_name; int32_t scroll_x, scroll_y, scroll_h, scroll_last, scroll_value, scroll_step; const char* field_name; const char* field_text; bool field_search; const char* ticker_name; long ticker_ticks, ticker_age; bool button_top[GUI_MAX_ENTRIES]; int32_t field_x, field_y, field_w, field_h; bool button_area[GUI_MAX_ENTRIES]; bool has_inventory; int32_t main_x, main_y, hot_x, hot_y; const char* shift_button; size_t npgrids; const char* pgrid_name[4]; int32_t pgrid_x[4], pgrid_y[4], pgrid_cols[4], pgrid_rows[4]; size_t nfilters; int32_t filter_slot[GUI_MAX_SLOTS], filter_max[GUI_MAX_SLOTS]; uint64_t filter_item[GUI_MAX_SLOTS]; int32_t slot_limit[GUI_MAX_SLOTS]; const char* slot_key[GUI_MAX_SLOTS]; size_t slot_seed[GUI_MAX_SLOTS]; size_t nstack_filters; uint64_t stack_filter[16]; };
// The window the fake client draws in.
#define WIDTH_PX 1280
#define HEIGHT_PX 720
#define WINDOW_W 427
#define WINDOW_H 240
// The open screen: the kind of screen it is, the GUI it was built from (an index into guis) and the
// block entity handle its slots read (a mod GUI's crafting grid or a vanilla chest). carried is the
// mouse cursor's stack, which only exists while a screen is open. A mod-owned screen is not this
// one: the Screen API below models those itself, and screen_is_open is false while one is up.
enum screen_kind { SCREEN_NONE, SCREEN_GUI, SCREEN_CHEST, SCREEN_INVENTORY };
#define WINDOW_W 427
#define WINDOW_H 240
struct names { const char** ptr; size_t len, cap; };

// core.c
extern struct obj* objs;
extern size_t nobjs;
void* xrealloc(void* p, size_t n);
void* xmalloc(size_t n);
char* xstrdup(const char* s);
uint64_t new_obj(enum kind kind);
struct obj* get_obj(uint64_t id, enum kind kind);
union grug_value num(double d);
union grug_value boolean(bool b);
union grug_value str(const char* s);
union grug_value id(uint64_t i);
union grug_value none(void);
extern void* g_state;
// A host function error: the script stops at the call, which is how the real game reports it.
union grug_value fail(const char* fmt, ...) __attribute__((format(printf, 1, 2)));
void pos_arg(const union grug_value a[], long out[3]);
extern char** arena;
const char* keep(char* s);
void free_test_state(void);

// world.c
extern struct block* world;
extern size_t nworld;
extern double origin_x;
extern double origin_y;
extern double origin_z;
extern long world_rev;
extern const long world_height;
struct block* find_block(long x, long y, long z);
void set_block_level(long x, long y, long z, const char* name, int level);
void set_block(long x, long y, long z, const char* name);
long column_height(long x, long z);
// block_state.c
struct blockdef* blockdef_named(const char* name);
int placement_metadata(const char* name, int face);
bool merge_slab(long x, long y, long z, int face, long ax, long ay, long az, const char* held);
int redstone_signal_from(long x, long y, long z, int from);
int block_entity_emission(long x, long y, long z);
int built_in_boxes(const char* name, int meta, double boxes[2][6]);
void clear_world(void);
bool toy_solid(const char* name);
bool liquid_is_source(const char* name, int level);
bool liquid_falls_into(const char* name);
extern signed char* light_field;
extern size_t* light_bucket[16];
int toy_block_light(long x, long y, long z);
int toy_sky_light(long x, long y, long z);
bool toy_spawn_space(long x, long y, long z);
void test_box_init(struct test_box* room, long px, long py, long pz, long radius);
const char* test_box_block_at(const struct test_box* room, long x, long y, long z);
bool test_box_is_whole(const struct test_box* room);
void test_box_build(long feet_x, long feet_y, long feet_z, long radius);
extern struct square_scan* scans;
extern size_t capscans;
extern size_t nscans;
void clear_scans(void);
extern double player_x;
extern double player_y;
extern double player_z;
extern const char* player_dimension;
extern uint64_t hud_render_fn;
extern uint64_t world_binding_fn;
extern uint64_t world_key_fn;
extern uint64_t world_render_fn;
extern bool world_overlay_drawn_flag;
extern const char* world_pass_mod;
extern void* world_pass_script;
extern struct overlay* overlays;
extern size_t capoverlays;
extern size_t noverlays;

// context.c
// Java's (int) cast of a double, defined with the other converts below.
int32_t java_int(double d);
// Records a test write as work a capture's frame has not seen yet; defined with the runner state,
// which is where the settle answer it moves lives.
void world_written(int ticks);
// Java's (long) cast of a double, defined with the other converts below.
int64_t java_long(double d);
extern long cur_tick;
extern double test_elapsed_ms;
extern double test_started_ms;
extern double bench_size;
extern bool bench_window_started;
extern long bench_window_ticks;
extern double bench_window_started_ms;
double monotonic_ms(void);
extern bool not_done_called;
extern char* expected_error;
extern bool quiet;
extern bool stubbed;
bool unmodelled_redstone_part(const char* name);
extern int settle_ticks;
void settle_after_tick(void);
extern char last_row_error[4096];
extern bool frame_asked_a_row;
extern long rows_asked;
void clear_reported_numbers(void);
void report_number_value(const char* mod, const char* name, double value);
extern const struct impl __start_smoke_impls[];
extern const struct impl __stop_smoke_impls[];
extern char missing_entry[160];
extern char failed_missing_entry[160];
const char* mark_missing_entry(const char* label);
bool missing_entry_failure(const char* marked_entry, const char* error_text);
void note_failed_missing_entry(const char* label);
uint64_t toy_scan(double radius);
const struct mod_option* find_option(const char* mod, const char* key);
long java_round(double d);
bool character_event_is_chord(bool ctrl, bool alt);
bool is_whole(double d);
extern const char* cur_test_mod;
bool scan_radius_ok(const char* who, double radius);
extern bool operator_status;

// level.c
extern uint64_t block_placed_fn;
extern uint64_t block_can_place_fn;
extern uint64_t block_break_fn;
union grug_value Level_has_neighbor_signal(ARGS);
extern uint64_t rnd_seed;
extern bool rnd_have_gaussian;
void rnd_set_seed(int64_t seed);
void rnd_reset(void);
int32_t rnd_next(int bits);
double rnd_double(void);
int32_t rnd_next_int(uint32_t bound);
double rnd_float(void);
double strict_log(double x);
double rnd_gaussian(void);
extern uint64_t rnd_unseeded;
extern double time_offset;
extern double day_time;
extern bool daylight_cycle;
void clock_tick(void);
extern long stall_backlog;
void drain_stall_backlog(void);

// strings.c
void double_text(double v, char* out, size_t cap);
void number_text(double v, char* out, size_t cap);
size_t cp_count(const char* t);
const char* cp_offset(const char* t, size_t n);
void java_text(double v, bool single, char* out, size_t cap);

// items.c
uint64_t item_named(const char* name);
const char* item_container_item(const char* name);
extern struct inv_slot inv[INV_SLOTS + 1];
extern struct grug_files_slice* toy_files;
void build_toy_items(void);
double item_max_stack(const char* name);
// What an item's init() declared, and the defaults of a plain item.
struct itemdef { const char* name; double max_stack, durability, level, speed, attack; char tool[10]; bool dispenser_use; const char* part_host; uint64_t listed[4]; int nlisted; };
struct itemdef item_def(const char* name);
void clear_item_defs(void);
// Wears the tool a slot holds, removing one of it when it breaks, and answers whether it did.
bool wear_slot(struct inv_slot* slot, double amount);
void run_harvest(const char* name, const long p[3], double fortune, bool silk);
void clear_orbs(void);
// mobs.c: the hit entity of a ray, or 0.
uint64_t ray_hit_mob(const double from[3], const double dir[3], double reach, double* distance);
uint64_t held_stack_handle(void);
struct grug_file_info* item_file_of(const char* name);
extern uint64_t item_hit_entity_fn, block_harvest_fn, item_init_fn;

// recipes.c
extern struct draw_list chunk_draws;
extern struct draw_list frame_draws;
extern bool frame_recording;
extern struct draw_list overlay_draws;
extern uint64_t last_frame_draws;
extern long frame_box_cubes;
extern struct draw_list* cur_chunk;
void draws_clear(struct draw_list* l);
void draws_add(struct draw_list* l, enum draw_kind kind, const char* name, const double* v, int nv);
uint64_t draws_mix(uint64_t h, uint64_t v);
uint64_t draws_hash(const struct draw_list* l);
void build_toy_recipes(void);
void toy_recipes_reset(void);

// block_entities.c
// The light and the spawn spaces of the toy world, which the scan and the light reads model
// (#1255). They are a model and not Minecraft's own light: a torch gives 14 and falls off one per
// block of distance, a placed grug block gives the whole level its init declared, a solid block
// anywhere above a space takes its sky light to 0, and a space a hostile mob may stand in is an air
// block with a solid block under it and air above it. That is enough to place one square a mod marks
// and one it does not, which is all a logic test reads.
int declared_emission(const char* name);
// Whether a block stops light, which is not the same as being solid: a block that draws its own
// geometry is solid to walk on, but it only blocks light when it declared set_opaque_cube (#2080).
bool toy_light_blocking(const char* name);
void overlay_render_world(void);
void overlay_press_world_key(double code, bool ctrl);
void overlay_press_world_binding(const char* bindingId);
void overlay_deliver_binding(const char* mod, const char* bindingId);
const struct mod_key* find_mod_key(const char* mod, const char* bindingId);
void on_block_placed(long x, long y, long z, const char* name);
void on_block_break(long x, long y, long z);
long resolve_block_fwd(const char* name);
// explode (explode-Test, quarry_resistance-Test, set_explosion_resistance-Test, expect_explode_*-Test):
// the argument checks are the host's, and the blast itself is the game's. Each of the game's boundary
// rays carries power * (0.7 + random * 0.6), loses 0.225 for every 0.3 it travels and
// (resistance + 0.3) * 0.3 in a block, so a block is broken when what is left at its first sample is
// above zero. The toy world has no chunks, so it takes the shortest ray to each block. A block even
// the strongest ray (1.3 * power) cannot break survives, one even the weakest (0.7 * power) breaks is
// destroyed, and one only the random draw decides marks the run STUBBED. The resistance and the
// distance to the first sample are answered below, beside the block registry they read.
double explosion_resistance(const char* name);
const char* explode_at(double bx, double by, double bz, double power);
long explosion_steps(double x, double y, double z, long bx, long by, long bz);
double explosion_remaining(double factor, double power, long steps, double resistance);
extern struct be* bes;
extern size_t nbes;
extern struct files_ref G;
extern char bg_missing[4096];
extern char last_error[4096];
extern char last_msg[4096];
extern char contained_error[4096];
struct be* be_of(uint64_t h);
bool call_export(void* entity, uint64_t fn, const union grug_value* args, size_t n, char* err);
void call_contained(void* entity, uint64_t fn, const union grug_value* args, size_t n);
extern double world_pass_serial;
extern double world_pass_count;
extern double frame_pass_serial;
extern double bounds_pass_serial;
extern bool frame_bounds_declared;
extern double frame_bounds_x1;
extern double frame_bounds_y1;
extern double frame_bounds_z1;
extern double frame_bounds_x2;
extern double frame_bounds_y2;
extern double frame_bounds_z2;
extern bool world_depth_test;
extern bool overlay_ctrl;
extern const char* overlay_binding_id;
extern double camera_x;
extern double camera_y;
extern double camera_z;
void overlay_render_hud(bool screen_open);
void free_list(struct list* l);
void free_be(struct be* b);
void clear_bes(void);
extern struct blockdef* blockdefs;
extern size_t nblockdefs;
extern uint64_t be_render_fn;
extern uint64_t be_bounds_fn;
extern uint64_t be_frame_fn;
extern bool resolved_custom_render;
long resolve_block(const char* name);
struct be* be_at(long x, long y, long z);
extern size_t cur_init_be;
void give_slots(struct be* b, long n);
extern const char* g_mods_dir;
bool file_has_export(long file, const char* name);
size_t alloc_be(long x, long y, long z, long file, long slots, bool custom_render, bool frame_render_bounds);
void init_be(size_t idx);
size_t alloc_tile_be(long x, long y, long z, int tile, long slots);
void tick_bes(void);
void clear_world_overlays(void);

// inventory.c
struct slot* slot_of(struct be* b, double s);
extern uint64_t be_extracted_fn;
extern uint64_t be_inserted_fn;
extern uint64_t be_neighbor_fn;
extern uint64_t be_output_taken_fn;
void slot_clear(struct slot* sl);
bool ask_response(struct be* b, uint64_t fn, enum kind kind, const union grug_value* args, size_t nargs, struct obj* out, bool* errored, const char* export_name);
extern const struct recipe vanilla_recipes[4];
const struct recipe* match_recipe(const struct recipe* rs, size_t n, const char* const grid[9]);

// liquids.c
const char* canonical_liquid(const char* name);
const char* block_liquid(const char* name);
extern bool raining;
extern uint64_t block_exploded_fn, block_projectile_hit_fn, block_dispensed_fn;
bool run_block_event(const char* name, uint64_t fn, const long p[3], int extra);
extern size_t nsounds;
extern size_t nchat_sent;
bool block_replaceable(const char* name);
bool block_untargetable(const char* name);
const char* declare_liquid_name(const char* caller, const char* name);
extern struct declared_liquid* declared_liquids;
const char* declared_liquid(const char* name);
const char* flowing_liquid(const char* name);
void flow_pending(void);

// saved_data.c
struct list* find_list(struct be* b, const char* name);
enum idx_check check_index(double index, size_t n, bool exists);
void free_saved(struct be* b);
void copy_saved(struct be* dst, const struct be* src);

// block_use.c
// Takes the item entities inside a box out of the world without a drop, the room build's sweep;
// defined with the entity store below.
void remove_item_entities_in(double x1, double y1, double z1, double x2, double y2, double z2);
struct grug_file_info* block_file_of(const char* name);
extern uint64_t block_use_fn;
int use_face_of(double ex, double ey, double ez, long x, long y, long z);
extern uint64_t block_display_tick_fn;
union grug_value DTC_random(ARGS);
bool particle_problem(const char* name, const double v[6], char* out, size_t cap);
extern uint64_t block_shape_fn;
extern struct ent* ents;
extern size_t capents;
extern size_t nents;
void remove_item_entities(void);
// The Item exports a dropped stack of a grug item runs: every game tick, and when an explosion
// reaches it.
extern uint64_t item_entity_tick_fn, item_entity_exploded_fn;
void tick_item_entities(void);
void explode_item_entities(double x, double y, double z, double power);
uint64_t item_entity_handle(size_t index);
// The data bag index plus one of a stack object, made on first use.
size_t stack_data_seed(uint64_t stack);
void achievements_reset(void);
void root_craft_result(union grug_value ctx);
void clear_entities(void);

// primed.c
extern uint64_t block_primed_tick_fn, block_primed_expired_fn;
void clear_primed(void);
void tick_primed(void);

// mobs.c
// Takes the mobs inside a box out of the world, the other half of the room build's sweep; defined
// with the mob store below.
void remove_mob_entities_in(double x1, double y1, double z1, double x2, double y2, double z2);
// Takes every mob spawn_mob added out of the world wherever it stands, the room build's item sweep;
// defined with the mob store below.
void remove_tracked_mobs(void);
bool toy_chunk_loaded(long x, long z);
// A give fills the player's inventory the way the game does: the stack goes into the first free slot,
// and a give that finds every slot full drops it at the player's feet. The committed tests read it
// back with Player.get_held_item and TestTickContext.get_held_count because the runner empties the
// inventory before every test and the game has the first hotbar slot selected, so the first free slot
// is the hand. give_item gives one item and give_item_stack the item's own maximum stack, the
// reference's cheat bindings. The drop lives with the entity table, below.
void give_to_player(uint64_t item_id, double count);
void clear_mobs(void);
struct ent* ent_new(void);
bool mob_has_category(enum mob_cap_rule rule, const char* category);
double mob_cap_of(enum mob_cap_rule rule, const char* category, long chunks);
struct modfile* modfile_of(const char* path, bool create);
extern struct gui* guis;
extern size_t capguis;
extern size_t nguis;
extern bool screen_is_open;
extern enum screen_kind screen_kind;
extern size_t screen_gui;
extern uint64_t screen_be;
extern bool carried_has;
extern uint64_t carried_item;
extern double carried_count;
extern double carried_damage;
bool color_problem(double r, double g, double b, double a, char* out, size_t cap);
void clear_mod_files(void);
void clear_guis(void);

// overlay_contexts.c
struct obj* pass_ctx(const union grug_value a[], enum kind kind, const char* method, const char* pass);
double gui_geometry(int which);
bool click_problem(double x, double y, double button, char* out, size_t cap);
bool slot_hovered(double mx, double my, double sx, double sy);
bool tick_count_problem(double ticks, char* out, size_t cap);
bool sound_name_ok(const char* n);
bool sound_known(const char* name);
extern char played_ui_sound[160];
extern double played_ui_pitch;
extern double played_ui_volume;
union grug_value hf_play_ui_sound(ARGS);
bool nbt_path_problem(const char* path, char* out, size_t cap);
bool nbt_value_problem(const char* type, double v, char* out, size_t cap);
void clear_nbt(void);

// graphics.c
extern const int toy_game_speed;
extern int max_ticks;
extern long capture_requests;
void frame_pass(void);

// overlays.c
void note_screen_closed(void);
void note_screen_opened(void);
bool open_vanilla_container(const char* name, long x, long y, long z);
bool overlay_disabled(const char* path);
void clear_overlays(void);
// A press the open screen's overlays were asked for, and whether one took it (#615, #863). The
// overlay section below owns the pass; this is only its entry from the screen's own press path.
bool overlay_click_taken(double x, double y, double button);
extern bool overlay_drawn;
extern bool overlay_first_frame_cleared;
extern bool overlay_first_frame_recorded;
extern double overlay_pass_serial;
extern double overlay_pass_count;
extern double click_pass_serial;
extern double key_pass_serial;
extern double scroll_pass_serial;
extern double overlay_mouse_x;
extern double overlay_mouse_y;
extern bool pointer_parked;  // set_mouse_position was called, so clicks leave the pointer alone
extern uint64_t overlay_render_fn;
void note_test_mod(const char* label);
void make_overlays(void);
void render_overlays(void);
bool render_context(uint64_t handle);
extern uint64_t overlay_click_fn;
extern uint64_t overlay_key_fn;
extern uint64_t overlay_scroll_fn;
extern bool overlay_pass_taken;
extern double overlay_click_button;
extern double overlay_click_x;
extern double overlay_click_y;
extern double overlay_key_code;
extern double overlay_scroll_delta;
extern double overlay_scroll_x;
extern double overlay_scroll_y;

// screens.c
// The screens and widgets of a test, which own strings and structs of their own; the section that
// implements them is below. free_test_state has to drop them before it empties the object table.
void clear_screens(void);
bool mod_screen_open(void);
double mod_screen_geometry(int which);
bool mod_screen_click(double x, double y, double button);
void mod_screen_release(double x, double y, double button);
void mod_screen_rebuild(void);
bool mod_screen_key(double key, double character, bool ctrl, bool shift, bool repeat);
bool mod_screen_scroll(double x, double y, double delta);
void mod_screen_render(void);
void mod_screen_close_open(void);
// Defined with the screen stack, which owns the scripts a covered screen belongs to.
bool take_missed_close(void* entity);
void clear_missed_closes(void);
void screen_creation_begin(void);
void screen_creation_end(void* entity);
extern uint64_t screen_click_fn;
extern uint64_t screen_init_fn;
extern uint64_t screen_render_fn;
extern uint64_t screen_key_fn;
extern uint64_t screen_scroll_fn;
extern uint64_t screen_widget_changed_fn;
extern uint64_t screen_closed_fn;
extern uint64_t screen_list_row_fn;

// mod_files.c
extern char* g_game_dir;
extern const long mod_file_cap;
extern const long mod_file_block;
long box_cube_count(double x1, double y1, double z1, double x2, double y2, double z2);
const char* box_cube_refusal(long cubes, long frame);
void total_bytes_in(const char* dir, long* total);
void remove_tree(const char* path);
void remove_game_dir(void);

// mod_store.c
extern struct store* stores;
struct store* new_item_data_store(void);
struct store* store_for(const char* mod);
struct store_row* find_store_row(struct store* s, const char* key);
void data_slot_read(size_t seed, const char* key, long index, struct slot* out);
void data_slot_write(size_t seed, const char* key, long index, const struct slot* in);
size_t stack_data_seed(uint64_t stack);
void clear_stores(void);
union grug_value new_store_handle(void);

// world.c
extern double player_yaw, player_pitch;
bool valid_orientation(double forward, double up);
extern bool player_sneaking;
extern bool player_shift;
extern size_t carried_data;

// block_use.c
extern uint64_t item_use_fn;
// item_data.c
extern uint64_t item_icon_fn, item_tooltip_fn, block_break_speed_fn;
// block_use.c
bool item_block_form(const char* name);
// mod_files.c
bool mod_ships_texture(const char* resource, const char* who);
const char* mod_item_name(const char* mod, const char* item);
extern uint64_t block_gui_button_fn;
extern uint64_t item_gui_button_fn;
extern uint64_t item_gui_closed_fn;
// The stack data bag of the item whose screen is open, or 0 when the open screen is a block's.
extern size_t screen_item_data;
void run_item_gui_button(const char* button);
void run_item_gui_closed(void);
void run_gui_button(long x, long y, long z, const char* button);

// mobs.c
extern char field_focus[64];

// inventory.c
bool slot_in_range(const struct be* b, double s);

// overlay_contexts.c
void gui_send(const struct be* b, const char* name, const char* value);
void gui_tick(void);
bool in_rect(double mx, double my, double x, double y, double w, double h);
extern int gui_scale;
int scaled_window_edge(int raw);
extern int view_scroll[GUI_MAX_VIEWS];
struct store_row* gui_view_row(const struct gui* gu, size_t view);

// overlays.c
extern bool overlay_pass_foreign;

#endif
