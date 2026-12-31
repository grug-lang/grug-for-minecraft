#include "host.h"

// =============================================================================================
// SECTION: Liquids
// =============================================================================================
struct declared_liquid* declared_liquids;
const char* declared_liquid(const char* name) {
    for (struct declared_liquid* d = declared_liquids; d; d = d->next) if (!strcmp(d->name, name)) return d->name;
    return NULL;
}
const char* canonical_liquid(const char* name) {
    if (!strcmp(name, "minecraft:water") || !strcmp(name, "minecraft:flowing_water")) return "minecraft:water";
    if (!strcmp(name, "minecraft:lava") || !strcmp(name, "minecraft:flowing_lava")) return "minecraft:lava";
    return declared_liquid(name);
}
// The liquid a block in the toy world is: a game liquid by its name, or a grug block that declared
// set_liquid.
const char* block_liquid(const char* name) {
    // A declared liquid's name is no block's: only the game's own liquids are blocks by their name.
    const char* liquid = canonical_liquid(name);
    if (liquid && (!strcmp(liquid, "minecraft:water") || !strcmp(liquid, "minecraft:lava"))) return liquid;
    for (size_t i = 0; i < nblockdefs; i++) if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].liquid ? canonical_liquid(blockdefs[i].liquid) : NULL;
    return NULL;
}
bool block_replaceable(const char* name) {
    for (size_t i = 0; i < nblockdefs; i++) if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].replaceable;
    return false;
}
bool block_untargetable(const char* name) {
    for (size_t i = 0; i < nblockdefs; i++) if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].untargetable;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:12Z: only a grug block with a script is asked, and every one has a block def
    return false;  // SMOKETEST_EXCL@2026-12-30T22:12Z: only a grug block with a script is asked, and every one has a block def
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
    if (!liquid) return fail("BlockEntity.offer_liquid: %s is not a liquid. Water and lava are liquids by their still block name, such as minecraft:water or minecraft:lava, and a mod's liquid only by the name it declares with declare_liquid.", a[1]._string);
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
    if (!liquid) return fail("BlockEntity.offer_liquid_here: %s is not a liquid. Water and lava are liquids by their still block name, such as minecraft:water or minecraft:lava, and a mod's liquid only by the name it declares with declare_liquid.", a[1]._string);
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

// RenderFrameContext.draw_flat_item: one stack's icon lying on a block face.
static union grug_value RFC_draw_flat_item(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_FRAME_CTX, "RenderFrameContext.draw_flat_item", "render_frame")) return none();
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("RenderFrameContext.draw_flat_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the argument, so a test cannot pass anything but an Item
    double damage = a[2]._number, face = a[3]._number;
    if (!is_whole(damage) || damage < 0 || damage > 2147483647.0)
        return fail("RenderFrameContext.draw_flat_item: The damage has to be a whole number from 0 to 2147483647, and %g is not one.", damage);
    if (!is_whole(face) || face < 0 || face > 5)
        return fail("RenderFrameContext.draw_flat_item: The face has to be a whole number from 0 to 5, and %g is not one.", face);
    for (int i = 4; i <= 6; i++)
        if (!isfinite(a[i]._number)) return fail("RenderFrameContext.draw_flat_item: The position and size have to be finite, and one was not.");
    if (!(a[6]._number > 0)) return fail("RenderFrameContext.draw_flat_item: The size has to be above 0, and %g is not.", a[6]._number);
    double v[6] = {damage, 1, a[4]._number, a[5]._number, face, a[6]._number};
    draws_add(&frame_draws, DRAW_ITEM, item->str, v, 6);
    return none();
}
REGISTER("RenderFrameContext", "draw_flat_item", RFC_draw_flat_item);

// RenderFrameContext.draw_text: one line flat on a block face, recorded for the frame.
static union grug_value RFC_draw_text(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_FRAME_CTX, "RenderFrameContext.draw_text", "render_frame")) return none();
    double face = a[2]._number;
    if (!is_whole(face) || face < 0 || face > 5)
        return fail("RenderFrameContext.draw_text: The face has to be a whole number from 0 to 5, and %g is not one.", face);
    for (int i = 3; i <= 5; i++)
        if (!isfinite(a[i]._number)) return fail("RenderFrameContext.draw_text: The position and height have to be finite, and one was not.");
    if (!(a[5]._number > 0)) return fail("RenderFrameContext.draw_text: The height has to be above 0, and %g is not.", a[5]._number);
    double v[4] = {face, a[3]._number, a[4]._number, a[5]._number};
    draws_add(&frame_draws, DRAW_TEXT, a[1]._string, v, 4);
    return none();
}
REGISTER("RenderFrameContext", "draw_text", RFC_draw_text);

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
const char* flowing_liquid(const char* name) {
    if (!strcmp(name, "minecraft:water")) return "minecraft:flowing_water";
    if (!strcmp(name, "minecraft:lava")) return "minecraft:flowing_lava";
    return NULL;
}
// One tick of the level, which is where a scheduled flow runs: a liquid a change turned flowing
// falls into the cell below when that cell is one vanilla fills, and lands there at level 1, so it
// is no source. A write clears the flag through set_block_level, so a block carrying it always holds
// its liquid's flowing name; `flow` stays valid across the write because it is the block's own name
// and that write replaces the cell below, not this one.
void flow_pending(void) {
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
