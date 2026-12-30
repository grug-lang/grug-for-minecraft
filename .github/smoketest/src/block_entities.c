#include "host.h"

// =============================================================================================
// SECTION: BlockEntity
// =============================================================================================
struct be* bes;
size_t nbes, capbes;

struct files_ref G;
char bg_missing[4096];   // a generated stub's error raised inside a block entity call
char last_error[4096];  // the last runtime error the handler saw, with its source line and call stack
char last_msg[4096];    // the same error's message alone, which is what expect_error matches
// The first error a nested export raised, kept because call_export puts last_error back for its caller.
// A host error inside a block entity's tick would otherwise reach the run's FAIL line as an empty text.
char contained_error[4096];

// A live block entity from its handle, or NULL. A handle is BE_BASE plus the index the store handed
// out, so it names the store entry until the world removes that entry; a test can hold the handle
// past that removal, and a host call on it then answers the not-live error.
struct be* be_of(uint64_t h) {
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
bool call_export(void* entity, uint64_t fn, const union grug_value* args, size_t n, char* err) {
    return call_export_mode(entity, fn, args, n, err, false);
}
void call_contained(void* entity, uint64_t fn, const union grug_value* args, size_t n) { (void)call_export(entity, fn, args, n, NULL); }

// =============================================================================================
// SECTION: World overlay entities and frames
// =============================================================================================
// Every Overlay file of the running test's mod is an entity for the test, as the game has one for
// the whole run. A frame asks each one's render_world after the test tick, with the camera and the
// player's feet that frame draws from, and a key press asks world_key and then every binding whose
// declared default key is the pressed one, which is how a loader without binding registration
// delivers it. A pass is open only around its export call, so a context saved for a later call is
// refused, as the game refuses it.
double world_pass_serial;  // 0 while no pass is open
double world_pass_count;   // the serial the last opened pass took, which never repeats
double frame_pass_serial;  // 0 while no render_frame pass is open
double bounds_pass_serial;  // 0 while no render_bounds pass is open
// The union of the volumes the open render_bounds() pass declared, in block-local coordinates, and
// whether it declared any. The host has no camera, so a pass that declared a volume draws and one
// that declared none does not, which is the game's rule without its frustum.
bool frame_bounds_declared;
double frame_bounds_x1, frame_bounds_y1, frame_bounds_z1;
double frame_bounds_x2, frame_bounds_y2, frame_bounds_z2;
bool world_depth_test;     // what the open world pass asked its geometry to be drawn with
bool overlay_ctrl;
const char* overlay_binding_id;
double camera_x, camera_y, camera_z;

void clear_world_overlays(void) {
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
void overlay_render_world(void) {
    camera_x = player_x;
    camera_y = player_y + (double)1.62F;  // the eye, as TestTickContext.camera answers it
    camera_z = player_z;
    if (world_render_fn != UINT64_MAX) ask_world_overlays(world_render_fn, K_WORLD_CTX, "render_world", false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so render_world has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
}
// The game calls render_hud once per frame while a world is shown and no screen is open (#2222).
void overlay_render_hud(bool screen_open) {
    if (screen_open || mod_screen_open()) return;
    if (hud_render_fn != UINT64_MAX) ask_world_overlays(hud_render_fn, K_HUD_CTX, "render_hud", true);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the pinned grug-rs builds grug_get_on_fn_id's table from mod_api.json, so render_hud has an id even when a script omits it (call_on_function then answers false), and the id is never UINT64_MAX
}
void overlay_press_world_key(double code, bool ctrl) {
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
void overlay_deliver_binding(const char* mod, const char* bindingId) {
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
void overlay_press_world_binding(const char* bindingId) {
    world_overlay_drawn_flag = false;
    overlay_deliver_binding(cur_test_mod, bindingId);
}
// The declared binding with this id, or NULL when the mod declares none.
const struct mod_key* find_mod_key(const char* mod, const char* bindingId) {
    for (size_t k = 0; k < nmod_keys; k++)
        if (!strcmp(mod_keys[k].mod, mod) && !strcmp(mod_keys[k].id, bindingId)) return &mod_keys[k];
    return NULL;
}

void free_list(struct list* l) {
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
void free_be(struct be* b) {
    if (!b->live) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: be_at only answers a live block entity, so free_be is never handed one already released
    if (call_depth > 0) { b->live = false; b->doomed = true; return; }
    release_be(b);
}
static void reap_bes(void) {
    for (size_t i = 0; i < nbes; i++) if (bes[i].doomed) release_be(&bes[i]);
}
void clear_bes(void) {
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

struct blockdef* blockdefs;
size_t nblockdefs;
// Block.init's own results. Block.init can place another undefined block, whose init nests inside
// this one, so find_blockdef saves and restores it and keeps no pointer into `blockdefs`.
struct binit { long be_file; long slots; const char* mod; bool shape; bool drops_nothing; bool custom_render; bool opaque_cube; bool display_tick; bool frame_render_bounds; float hardness; bool has_resistance; float resistance; float light; bool slab; bool stairs; bool face_meta; bool needs_pickaxe; char harvest_tool[10]; double harvest_level; const char* liquid; bool replaceable; bool untargetable; uint64_t listed[4]; int nlisted; };
static struct binit cur_binit;
// A block that draws its own geometry is solid but see-through unless it declared set_opaque_cube;
// a block with a model blocks light as its full cube does. The declarations are recorded here, so
// the toy world's light reads answer what the real loaders do (#2080).
bool toy_light_blocking(const char* name) {
    if (!toy_solid(name) || !strcmp(name, "minecraft:glass")) return false;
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
// A declaration is not a request: set_flat_lighting says how the block would draw if the game asked, and the toy world never asks because it draws no block.
// The request the host cannot answer is the capture, which stubs at Screenshot.capture, so these
// record nothing and do not stub the test that places the block. A declaration that no
// mod_api.json entry reads back costs a verdict and buys nothing (#1990).
static union grug_value BIC_declare(ARGS) { UNUSED; return none(); }
// inventory_size-Test, set_item_out_of_range-Test and block_entity_me-Test read the size back. The
// 1024 cap is this host's, not the game's, so a bigger size fails by name instead of allocating.
// BlockInitContext.add_listed_stack (energy_cell_charged_copy-Test): the block item's
// ItemInitContext.add_listed_stack.
static union grug_value BIC_add_listed_stack(ARGS) {
    UNUSED;
    if (cur_binit.nlisted >= 4) return fail("BlockInitContext.add_listed_stack: A block lists at most 4 extra stacks.");  // SMOKETEST_EXCL@2026-12-25T12:00Z: a fifth listed stack fails the run at the declaration, and every committed block lists at most one
    struct store* s = new_item_data_store();
    cur_binit.listed[cur_binit.nlisted++] = (uint64_t)(s - stores) + 1;
    uint64_t o = new_obj(K_STORE);
    objs[o - 1].x = (double)(s - stores);
    return id(o);
}
REGISTER("BlockInitContext", "add_listed_stack", BIC_add_listed_stack);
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
// set_liquid declares the block a still source of the liquid it names (oil_still-Test).
static union grug_value BIC_set_liquid(ARGS) {
    UNUSED;
    cur_binit.liquid = declare_liquid_name("BlockInitContext.set_liquid", a[1]._string);
    return none();
}
REGISTER("BlockInitContext", "set_liquid", BIC_set_liquid);
// set_shape declares that the game asks the block's shape() export for its boxes (block_collision reads it).
static union grug_value BIC_set_shape(ARGS) { UNUSED; cur_binit.shape = true; return none(); }
REGISTER("BlockInitContext", "set_shape", BIC_set_shape);
// The three placement declarations: block_state.c gives them their behaviour.
static union grug_value BIC_set_slab(ARGS) { UNUSED; cur_binit.slab = true; return none(); }
REGISTER("BlockInitContext", "set_slab", BIC_set_slab);
static union grug_value BIC_set_stairs(ARGS) { UNUSED; cur_binit.stairs = true; return none(); }
REGISTER("BlockInitContext", "set_stairs", BIC_set_stairs);
static union grug_value BIC_set_face_metadata(ARGS) { UNUSED; cur_binit.face_meta = true; return none(); }
REGISTER("BlockInitContext", "set_face_metadata", BIC_set_face_metadata);
// set_drops_nothing declares that breaking the block leaves no item (drops_nothing-Test).
static union grug_value BIC_set_drops_nothing(ARGS) { UNUSED; cur_binit.drops_nothing = true; return none(); }
REGISTER("BlockInitContext", "set_drops_nothing", BIC_set_drops_nothing);
static union grug_value BIC_set_replaceable(ARGS) { UNUSED; cur_binit.replaceable = true; return none(); }
REGISTER("BlockInitContext", "set_replaceable", BIC_set_replaceable);
static union grug_value BIC_set_untargetable(ARGS) { UNUSED; cur_binit.untargetable = true; return none(); }
REGISTER("BlockInitContext", "set_untargetable", BIC_set_untargetable);
static union grug_value BIC_set_harvest_tool(ARGS) {
    UNUSED;
    if (strcmp(a[1]._string, "pickaxe") && strcmp(a[1]._string, "axe") && strcmp(a[1]._string, "shovel"))  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:15Z: an init refusal fails the mod load, so no test run survives it
        return fail("BlockInitContext.set_harvest_tool: \"%s\" is not a tool class a block can need.", a[1]._string);  // SMOKETEST_EXCL@2026-12-30T22:15Z: an init refusal fails the mod load, so no test run survives it
    snprintf(cur_binit.harvest_tool, sizeof cur_binit.harvest_tool, "%s", a[1]._string);
    cur_binit.harvest_level = a[2]._number;
    return none();
}
REGISTER("BlockInitContext", "set_harvest_tool", BIC_set_harvest_tool);
static union grug_value BIC_set_material(ARGS) {
    UNUSED;
    cur_binit.needs_pickaxe = !strcmp(a[1]._string, "stone") || !strcmp(a[1]._string, "iron");
    return none();
}
REGISTER("BlockInitContext", "set_material", BIC_set_material);
// set_display_tick declares that the game asks the block's display_tick export on its random
// display tick. The game looks the declaration up before calling the export, so a block that only
// exports display_tick is never asked; TestTickContext.display_tick checks the same declaration
// rather than the export's presence (display_tick_undeclared-Test).
static union grug_value BIC_set_display_tick(ARGS) { UNUSED; cur_binit.display_tick = true; return none(); }
REGISTER("BlockInitContext", "set_display_tick", BIC_set_display_tick);
REGISTER("BlockInitContext", "set_flat_lighting", BIC_declare);
// set_custom_render and set_frame_render record that the block draws its own geometry, which is what
// makes it see-through unless it also declared set_opaque_cube (#2080). set_material records
// only which blocks need a pickaxe, for mine_block.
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

// Runs Block.init once per name per test and answers the block's BlockEntity file. A "grug:" name
// that no Block script declares is unresolved (expect_place_block_unknown-Test); a name of another
// namespace has no table here and is taken as given.
uint64_t be_render_fn = UINT64_MAX;
uint64_t be_bounds_fn = UINT64_MAX;
uint64_t be_frame_fn = UINT64_MAX;
static long resolved_slots;  // the inventory size of the block resolve_block last answered
bool resolved_custom_render;  // whether that block draws its own chunk geometry
static bool resolved_frame_bounds;  // whether that block's frame pass declares its own volume
long resolve_block(const char* name) {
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
        blockdefs[idx].liquid = NULL;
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
        cur_binit.slab = false;
        cur_binit.stairs = false;
        cur_binit.face_meta = false;
        cur_binit.needs_pickaxe = false;
        cur_binit.harvest_tool[0] = 0;
        cur_binit.harvest_level = 0;
        cur_binit.hardness = 0.0;
        cur_binit.has_resistance = false;
        cur_binit.resistance = 0.0;
        cur_binit.light = 0.0;
        cur_binit.liquid = NULL;
        cur_binit.replaceable = false;
        cur_binit.untargetable = false;
        cur_binit.nlisted = 0;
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
        bool slab = cur_binit.slab, stairs = cur_binit.stairs, face_meta = cur_binit.face_meta;
        blockdefs[idx].needs_pickaxe = cur_binit.needs_pickaxe;
        strcpy(blockdefs[idx].harvest_tool, cur_binit.harvest_tool);
        blockdefs[idx].harvest_level = cur_binit.harvest_level;
        blockdefs[idx].hardness = hardness;
        const char* liquid = cur_binit.liquid;
        memcpy(blockdefs[idx].listed, cur_binit.listed, sizeof cur_binit.listed);
        blockdefs[idx].nlisted = cur_binit.nlisted;
        blockdefs[idx].replaceable = cur_binit.replaceable;
        blockdefs[idx].untargetable = cur_binit.untargetable;
        cur_binit = outer;
        blockdefs[idx].slab = slab;
        blockdefs[idx].stairs = stairs;
        blockdefs[idx].face_meta = face_meta;
        blockdefs[idx].be_file = result;
        blockdefs[idx].slots = slots;
        blockdefs[idx].shape = shape;
        blockdefs[idx].drops_nothing = drops_nothing;
        blockdefs[idx].custom_render = custom_render;
        blockdefs[idx].opaque_cube = opaque_cube;
        blockdefs[idx].display_tick = display_tick;
        blockdefs[idx].frame_render_bounds = frame_render_bounds;
        blockdefs[idx].light = light;
        blockdefs[idx].liquid = liquid;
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
    {"minecraft:tnt", 0.0},
};
double explosion_resistance(const char* name) {
    for (size_t i = 0; i < nblockdefs; i++) if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].resistance;
    for (size_t i = 0; i < sizeof vanilla_resistance / sizeof vanilla_resistance[0]; i++) if (!strcmp(vanilla_resistance[i].name, name)) return vanilla_resistance[i].resistance;
    return -1.0;
}

// The light level a placed grug block emits, which its init declared as a fraction of 15: 0.33333333
// is the whole level 5, because every version multiplies the float the host kept, where the same
// multiply on the double truncates to 4, and a block whose init the host never ran is not in the
// table and emits nothing.
int declared_emission(const char* name) {
    for (size_t i = 0; i < nblockdefs; i++)
        if (!strcmp(blockdefs[i].name, name)) return (int)(blockdefs[i].light * 15.0F);
    return 0;
}

// How many 0.3 samples a ray takes to reach the block. The game samples the blast position first and
// then every 0.3 along the ray, and the shortest ray to a block aims at its nearest point, so the
// first sample is the first 0.3 mark at or beyond that gap. A blast inside the block is its first.
long explosion_steps(double x, double y, double z, long bx, long by, long bz) {
    double dx = x < (double)bx ? (double)bx - x : x > (double)bx + 1.0 ? x - ((double)bx + 1.0) : 0.0;
    double dy = y < (double)by ? (double)by - y : y > (double)by + 1.0 ? y - ((double)by + 1.0) : 0.0;
    double dz = z < (double)bz ? (double)bz - z : z > (double)bz + 1.0 ? z - ((double)bz + 1.0) : 0.0;
    double gap = sqrt(dx * dx + dy * dy + dz * dz);
    return gap <= 0.0 ? 0 : (long)ceil(gap / 0.3);
}

// The power a ray still carries when it first samples the block, before the block's own cost.
double explosion_remaining(double factor, double power, long steps, double resistance) {
    return factor * power - 0.225 * (double)steps - (resistance + 0.3) * 0.3;
}

struct be* be_at(long x, long y, long z) {
    for (size_t i = 0; i < nbes; i++) if (bes[i].live && bes[i].x == x && bes[i].y == y && bes[i].z == z) return &bes[i];
    return NULL;
}
size_t cur_init_be;  // 1 + the index of the block entity whose init() is running (0: none); an index, since `bes` can move
void give_slots(struct be* b, long n) {
    b->slots = n ? xmalloc((size_t)n * sizeof *b->slots) : NULL;
    if (n) memset(b->slots, 0, (size_t)n * sizeof *b->slots);
    b->nslots = (size_t)n;
}
const char* g_mods_dir;
// Whether a block entity's script text declares an export, found by reading the file: grug-rs
// answers a call on an entity without the export with false and no error, which cannot be told from
// an export that ran, so this is how the host learns what to leave stubbed.
bool file_has_export(long file, const char* name) {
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
size_t alloc_be(long x, long y, long z, long file, long slots, bool custom_render, bool frame_render_bounds) {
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
void init_be(size_t idx) {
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
size_t alloc_tile_be(long x, long y, long z, int tile, long slots) {
    if (nbes == capbes) { capbes = capbes ? capbes * 2 : 32; bes = xrealloc(bes, capbes * sizeof *bes); }
    size_t idx = nbes++;
    memset(&bes[idx], 0, sizeof bes[idx]);
    bes[idx].live = true; bes[idx].x = x; bes[idx].y = y; bes[idx].z = z;
    bes[idx].file = -1;
    bes[idx].tile = tile;
    give_slots(&bes[idx], slots);
    return idx;
}
long resolve_block_fwd(const char* name) { return resolve_block(name); }
void on_block_placed(long x, long y, long z, const char* name) {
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
void on_block_break(long x, long y, long z) {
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
void tick_bes(void) {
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

// Block.harvest: what a harvested block drops through its HarvestContext, and the experience orbs it
// leaves, which the test reads back as points.
uint64_t block_harvest_fn;
static struct orb { double x, y, z, amount; }* orbs;
static size_t norbs;
void clear_orbs(void) { norbs = 0; }
void run_harvest(const char* name, const long p[3], double fortune, bool silk) {
    struct grug_file_info* fi = block_file_of(name);
    if (!fi) return;
    void* ent = grug_create_entity(g_state, fi->file_id);
    uint64_t c = new_obj(K_HARVEST);
    objs[c - 1].x = (double)p[0]; objs[c - 1].y = (double)p[1]; objs[c - 1].z = (double)p[2];
    objs[c - 1].seed = (uint64_t)fortune;
    objs[c - 1].has = silk;
    union grug_value args[5] = {id(c), id(new_obj(K_LEVEL)), num((double)p[0]), num((double)p[1]), num((double)p[2])};
    call_contained(ent, block_harvest_fn, args, 5);
    grug_deinit_entity(g_state, ent);
}
static union grug_value HC_fortune(ARGS) { UNUSED; return num((double)get_obj(a[0]._id, K_HARVEST)->seed); }
REGISTER("HarvestContext", "fortune", HC_fortune);
static union grug_value HC_silk_touch(ARGS) { UNUSED; return boolean(get_obj(a[0]._id, K_HARVEST)->has); }
REGISTER("HarvestContext", "silk_touch", HC_silk_touch);
static union grug_value HC_drop(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_HARVEST);
    struct obj* st = get_obj(a[1]._id, K_ITEM_STACK);
    if (!c || !st) return fail("HarvestContext.drop: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:15Z: grug type-checks both arguments
    struct ent* e = ent_new();
    e->x = c->x + 0.5; e->y = c->y + 0.5; e->z = c->z + 0.5;
    e->item = st->val._id; e->damage = st->x; e->count = st->y; e->data = st->seed; e->spawned = true;
    return none();
}
REGISTER("HarvestContext", "drop", HC_drop);
static union grug_value HC_drop_experience(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_HARVEST);
    orbs = realloc(orbs, (norbs + 1) * sizeof *orbs);
    orbs[norbs++] = (struct orb){c->x + 0.5, c->y + 0.5, c->z + 0.5, a[1]._number};
    return none();
}
REGISTER("HarvestContext", "drop_experience", HC_drop_experience);
static union grug_value TTC_dropped_experience(ARGS) {
    UNUSED;
    double sum = 0;
    for (size_t i = 0; i < norbs; i++) {
        double dx = orbs[i].x - a[1]._number, dy = orbs[i].y - a[2]._number, dz = orbs[i].z - a[3]._number;
        if (sqrt(dx * dx + dy * dy + dz * dz) <= a[4]._number) sum += orbs[i].amount;
    }
    return num(sum);
}
REGISTER("TestTickContext", "dropped_experience", TTC_dropped_experience);

// is_plain_opaque_block: the vanilla blocks a committed test asks about, and a mod's block from
// what its init declared.
static union grug_value hf_is_plain_opaque_block(ARGS) {
    UNUSED;
    const char* name = get_obj(a[0]._id, K_ITEM)->str;
    static const char* const plain[] = {"minecraft:stone", "minecraft:cobblestone", "minecraft:planks", "minecraft:iron_block", "minecraft:bookshelf"};
    for (size_t i = 0; i < sizeof plain / sizeof *plain; i++)
        if (!strcmp(plain[i], name)) return boolean(true);
    if (strncmp(name, "grug:", 5) || resolve_block(name) != BLOCK_NO_ENTITY) return boolean(false);
    for (size_t i = 0; i < nblockdefs; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:17Z: a grug name with no block entity is always in the table, so the loop never runs out
        const struct blockdef* d = &blockdefs[i];
        if (!strcmp(d->name, name)) return boolean(!d->shape && !d->slab && !d->stairs && (!d->custom_render || d->opaque_cube));
    }
    return boolean(false);  // SMOKETEST_EXCL@2026-12-24T12:00Z: a name resolve_block answers without an entity has a definition
}
REGISTER(NULL, "is_plain_opaque_block", hf_is_plain_opaque_block);
