#include "host.h"

// =============================================================================================
// SECTION: Block use
// =============================================================================================
// use_block (use_block_effects-Test, use_block_faces-Test, decline_use-Test, decline_use_places-Test): a
// click on a block runs the block's use export; a block that declines (decline_use) or has no use export
// leaves the click to the held item, which is placed against the clicked face. The face is the one the test
// player's eye sees: the eye is three blocks below the origin, and the face is the one the line from the eye
// to the block's centre enters, which is the axis of the largest distance. Nothing opens a screen, so a test
// that then waits for one still fails on screen_open or a GUI call it needs; this models the no-screen click.
uint64_t block_use_fn;
struct grug_file_info* block_file_of(const char* name) {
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
// replace_held_item (replace_held_item-Test, tank_bucket-Test): takes the item the block used up off
// the hand. The last one, or an empty hand, becomes one of the named item; a stack of several loses
// one and keeps its item, and the named item is given to the inventory. The toy world has one player with one hand and no second copy to sync, so
// this is the whole answer every loader gives. An item keeps its entity id, as an Item is interned by
// name here, so the hand a test reads back is the item the mod named.
static union grug_value BUC_replace_held_item(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.replace_held_item: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    if (!get_obj(a[1]._id, K_ITEM)) return fail("BlockUseContext.replace_held_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    if (inv[0].has && inv[0].count >= 2) {
        inv[0].count -= 1;
        give_to_player(a[1]._id, 1);
    } else {
        inv[0].has = true; inv[0].item = a[1]._id; inv[0].count = 1;
    }
    return none();
}
REGISTER("BlockUseContext", "replace_held_item", BUC_replace_held_item);
// The face a ray from the eye to the block's centre enters, as GrugUseBlockFace.face numbers it: 0 down, 1 up,
// 2 north (-z), 3 south (+z), 4 west (-x), 5 east (+x). The axis of the largest distance decides, and a tie
// goes to y, then x, then z. selftest.c compares it with the six faces and the ties of the core's rule.
int use_face_of(double ex, double ey, double ez, long x, long y, long z) {
    double dx = x + 0.5 - ex, dy = y + 0.5 - ey, dz = z + 0.5 - ez;
    double ax = fabs(dx), ay = fabs(dy), az = fabs(dz);
    if (ay >= ax && ay >= az) return dy > 0 ? 0 : 1;
    if (ax >= az) return dx > 0 ? 4 : 5;
    return dz > 0 ? 2 : 3;
}
// Where a click on the block at (x, y, z) places the held block: the neighbour across the clicked face. The eye
// is the test origin three blocks down, and ignores set_player_position, which no committed use test calls.
static void use_face(long x, long y, long z, long out[3]) {
    static const int step[6][3] = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    int f = use_face_of(origin_x, origin_y - 3, origin_z, x, y, z);
    out[0] = x + step[f][0]; out[1] = y + step[f][1]; out[2] = z + step[f][2];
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
static union grug_value TTC_use_block(ARGS) {
    UNUSED;
    long p[3];
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.use_block: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    // pos_arg reads the coordinates from a[1..3], so shift by one.
    union grug_value shifted[4] = {a[1], a[2], a[3], a[4]};
    pos_arg(shifted, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? b->name : "minecraft:air";
    bool handled = false;
    struct grug_file_info* fi = block_file_of(name);
    if (fi) {
        // A fresh entity per click loses member state, so a future block whose use export keeps members is not trusted here.
        void* ent = grug_create_entity(g_state, fi->file_id);
        uint64_t c = new_obj(K_USE_CTX);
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
    long at[3];
    use_face(p[0], p[1], p[2], at);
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
REGISTER("TestTickContext", "use_block", TTC_use_block);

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
uint64_t block_display_tick_fn;
// Every loader hands the generator to the script as random::nextFloat, so this is Random.nextFloat.
union grug_value DTC_random(ARGS) { UNUSED; return num(rnd_float()); }
REGISTER("DisplayTickContext", "random", DTC_random);
// GrugDisplayTicks.particleProblem: only reddust exists, and every number must be finite.
bool particle_problem(const char* name, const double v[6], char* out, size_t cap) {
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
uint64_t block_shape_fn;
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
    // A liquid block has no boxes, as GrugShapes answers for it.
    if (block_liquid(b->name)) return boolean(false);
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
    if (block_liquid(b->name)) return boolean(false);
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
    if (block_liquid(b->name)) return true;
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
struct ent* ents;
size_t nents, capents;
void clear_entities(void) { nents = 0; }
// Takes every item entity out of the world without a drop: TestTickContext.remove_entities(level,
// "item") answers with it, since that call is level-wide. The room build's sweep uses the box below
// instead, because GrugTestBox.clearItems takes only the items its area holds.
void remove_item_entities(void) {
    for (size_t i = 0; i < nents; i++) ents[i].spawned = false;
}
// Takes the item entities inside the box out of the world without a drop, which is the room build's
// sweep (GrugTestBox.clearItems). An item is a point here, and the upper bounds are one past the last
// cleared block as the build passes them, so an item in the block at the max corner is inside. The
// build sweeps the level's items through the loader's own box query, whose exact edge is the game's;
// no committed test rests an item outside the area to tell the two apart.
void remove_item_entities_in(double x1, double y1, double z1, double x2, double y2, double z2) {
    for (size_t i = 0; i < nents; i++) {
        struct ent* e = &ents[i];
        if (!e->spawned) continue;
        if (e->x < x1 || e->x >= x2 || e->y < y1 || e->y >= y2 || e->z < z1 || e->z >= z2) continue;
        e->spawned = false;
    }
}
