#include "host.h"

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
const int toy_game_speed = 10;
int max_ticks = 200;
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
// RenderContext.get_viewer (facade_hiding-Test): the one test player is who sees every chunk pass.
static bool viewer_asked;
// What a mesh that asked for its viewer was built from: the nine hotbar stacks and their data.
static uint64_t hotbar_hash(void) {
    uint64_t h = 1469598103934665603ULL;
    for (int i = 0; i < 9; i++) {
        if (!inv[i].has) { h = draws_mix(h, 0); continue; }
        h = draws_mix(h, inv[i].item);
        h = draws_mix(h, (uint64_t)inv[i].damage);
        h = draws_mix(h, (uint64_t)inv[i].count);
        if (!inv[i].data) continue;
        const struct store* s = &stores[inv[i].data - 1];
        for (size_t r = 0; r < s->nrows; r++) {
            for (const char* c = s->rows[r].key; *c; c++) h = draws_mix(h, (uint64_t)(unsigned char)*c);
            uint64_t bits;
            memcpy(&bits, &s->rows[r].number, sizeof bits);
            h = draws_mix(h, bits);
            h = draws_mix(h, s->rows[r].nrecords);
        }
    }
    return h;
}
static union grug_value RenderContext_get_viewer(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_RENDER_CTX, "RenderContext.get_viewer", "render")) return none();
    viewer_asked = true;
    uint64_t o = new_obj(K_OPTION);
    uint64_t player = new_obj(K_PLAYER);  // after the option, because it can move the object table
    objs[o - 1].has = true;
    objs[o - 1].val = id(player);
    return id(o);
}
REGISTER("RenderContext", "get_viewer", RenderContext_get_viewer);
static union grug_value RenderContext_draw_block_box(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_RENDER_CTX, "RenderContext.draw_block_box", "render")) return none();
    struct obj* block = get_obj(a[1]._id, K_ITEM);
    if (!block) return fail("RenderContext.draw_block_box: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the argument, so the refusal is untaken
    if (!item_block_form(block->str)) return fail("RenderContext.draw_block_box: %s has no block form.", block->str);
    if (!(a[3]._number <= a[6]._number && a[4]._number <= a[7]._number && a[5]._number <= a[8]._number))
        return fail("RenderContext.draw_block_box: The box was not recorded. Its corners have to be the right way round.");
    double v[6] = {a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number, a[8]._number};
    draws_add(cur_chunk, DRAW_BOX, block->str, v, 6);
    return none();
}
REGISTER("RenderContext", "draw_block_box", RenderContext_draw_block_box);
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
long capture_requests;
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
    if (screen_is_open) h = shot_mix(h, draws_hash(&overlay_draws));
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
    viewer_asked = false;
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
        bes[idx].viewer_asked = viewer_asked;
        if (viewer_asked) bes[idx].viewer_hotbar = hotbar_hash();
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
void frame_pass(void) {
    for (size_t i = 0; i < nbes; i++) {
        struct be* b = &bes[i];
        if (!b->live || !b->entity || !b->custom_render || !b->has_render) continue;
        if (!b->chunk_dirty && b->built_world_rev == world_rev
            && !(b->viewer_asked && b->viewer_hotbar != hotbar_hash())) continue;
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
    if (container && screen_item_data) run_item_gui_closed();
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
REGISTER("Player", "close_screen", TTC_close_screen);  // one player, so its close is the test's
