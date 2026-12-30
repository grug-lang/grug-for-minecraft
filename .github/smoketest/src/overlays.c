#include "host.h"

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
bool overlay_drawn;
bool overlay_first_frame_recorded, overlay_first_frame_cleared;
static double overlay_screen_serial;
double overlay_pass_serial;  // 0 while no OverlayRenderContext pass is open
double overlay_pass_count;   // the serial the last opened pass took, which never repeats
// An input context is valid only during the export it was passed to, so a handle saved from an
// earlier press, key or wheel is refused, whether a later pass of the same kind is open or none is.
// Each pass gives its context a serial that never repeats, and the serial is 0 outside a pass, so a
// saved context compares against a value no earlier pass assigned.
double click_pass_serial, key_pass_serial, scroll_pass_serial;
double overlay_mouse_x, overlay_mouse_y;
static bool overlay_pass_drew;
// Set while another mod's overlay has its pass: the host paints nothing and a test cannot read
// another mod's overlay, so that pass's text_width does not mark the run STUBBED.
bool overlay_pass_foreign;
static bool overlay_key_held;
static double overlay_key_held_code;
uint64_t overlay_render_fn = UINT64_MAX;

// The mod that owns a test is the directory above its tests/ directory: jei/tests/x-Test.grug
// belongs to jei, which is what the loader names when it asks whose overlay has drawn (#1099). The
// paths run from the mods directory, so the mod is their first segment.
void note_test_mod(const char* label) {
    size_t n = strcspn(label, "/");
    if (n >= sizeof current_test_mod) n = sizeof current_test_mod - 1;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a committed test path never fills the mod name
    memcpy(current_test_mod, label, n);
    current_test_mod[n] = 0;
}

void clear_overlays(void) {
    // A script that goes away takes its open screen with it, and its screen_closed runs while the
    // script still does, as GrugOwnedScreens.scriptDropped does.
    mod_screen_close_open();
    pointer_parked = false;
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
void make_overlays(void) {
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
bool overlay_disabled(const char* path) {
    struct modfile* m = modfile_of(path, false);
    if (!m) return false;
    if (!strcmp(m->state, "swapped")) return true;
    if (!strcmp(m->state, "deleted")) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a deleted overlay closes its screen in the same load, so no overlay pass reads a deleted state
    return false;
}

struct draw_list overlay_draws;
bool pointer_parked;

// One frame of every overlay on the open screen, the way the loader's ScreenEvent.Render.Post asks
// them. The first frame of a screen records whether the drawn mark was already clear when it began,
// which is what overlay_first_frame_cleared answers (#1391).
void render_overlays(void) {
    if (!screen_is_open) return;
    if (!overlay_first_frame_recorded) {
        overlay_first_frame_recorded = true;
        overlay_first_frame_cleared = !overlay_drawn;
    }
    draws_clear(&overlay_draws);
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
void note_screen_opened(void) {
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
void note_screen_closed(void) {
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
bool open_vanilla_container(const char* name, long x, long y, long z) {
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
// The point a test parks the cursor at so a capture shows a hover, in window pixels, which an
// overlay's render pass reads back in scaled ones.
static union grug_value TTC_set_mouse_position(ARGS) {
    UNUSED;
    overlay_mouse_x = floor(a[1]._number / gui_scale);
    overlay_mouse_y = floor(a[2]._number / gui_scale);
    pointer_parked = true;
    return none();
}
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

bool render_context(uint64_t handle) {
    struct obj* o = get_obj(handle, K_OVERLAY_RENDER);
    if (!o) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a render accessor on its own context kind, so a test cannot pass another object
    // A context whose pass has closed compares its own serial with the zero a closed pass carries,
    // so a saved one is refused whether a later pass of the kind is open or none is.
    return o->x == overlay_pass_serial;
}
// An overlay's draws are part of what a capture of an open screen reads, so it changes when what
// the overlay draws does: a page turned or a highlight hidden.
static void overlay_record(enum draw_kind kind, const char* name, const double* v, int nv) {
    overlay_pass_drew = true;
    draws_add(&overlay_draws, kind, name, v, nv);
}
static double color_of(union grug_value c) { struct obj* o = get_obj(c._id, K_COLOR); return o ? o->x : 0; }  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:15Z: grug type-checks the argument, so the object is always there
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
static union grug_value ORC_draw_item(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_item: not a render pass"); struct obj* it = get_obj(a[1]._id, K_ITEM); double v[3] = {a[2]._number, a[3]._number, a[4]._number}; overlay_record(DRAW_ITEM, it ? it->str : NULL, v, 3); return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:15Z: grug type-checks the argument, so the object is always there
REGISTER("OverlayRenderContext", "draw_item", ORC_draw_item);
static union grug_value ORC_draw_text(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_text: not a render pass"); double v[3] = {a[2]._number, a[3]._number, color_of(a[4])}; overlay_record(DRAW_TEXT, a[1]._string, v, 3); return none(); }
REGISTER("OverlayRenderContext", "draw_text", ORC_draw_text);
static union grug_value ORC_draw_box(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_box: not a render pass"); double v[4] = {a[1]._number, a[2]._number, a[3]._number, a[4]._number}; overlay_record(DRAW_BOX, NULL, v, 4); return none(); }
REGISTER("OverlayRenderContext", "draw_box", ORC_draw_box);
static union grug_value ORC_draw_fill(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_fill: not a render pass"); double v[5] = {a[1]._number, a[2]._number, a[3]._number, a[4]._number, color_of(a[5])}; overlay_record(DRAW_BOX, NULL, v, 5); return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: no committed test reads an overlay context outside the export that was passed it
REGISTER("OverlayRenderContext", "draw_fill", ORC_draw_fill);
static union grug_value ORC_draw_texture(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_texture: not a render pass"); double v[4] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number}; overlay_record(DRAW_MODEL, a[1]._string, v, 4); return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: no committed test reads an overlay context outside the export that was passed it
REGISTER("OverlayRenderContext", "draw_texture", ORC_draw_texture);
static union grug_value ORC_draw_nine_slice(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_nine_slice: not a render pass"); double v[8] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number, a[8]._number, a[9]._number}; overlay_record(DRAW_MODEL, a[1]._string, v, 8); return none(); }
REGISTER("OverlayRenderContext", "draw_nine_slice", ORC_draw_nine_slice);
static union grug_value ORC_draw_tooltip(ARGS) { UNUSED; if (!render_context(a[0]._id)) return fail("OverlayRenderContext.draw_tooltip: not a render pass"); double v[2] = {a[2]._number, a[3]._number}; overlay_record(DRAW_TEXT, a[1]._string, v, 2); return none(); }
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
uint64_t overlay_click_fn = UINT64_MAX, overlay_key_fn = UINT64_MAX, overlay_scroll_fn = UINT64_MAX;
bool overlay_pass_taken;
double overlay_click_x, overlay_click_y, overlay_click_button;
double overlay_key_code;
static double overlay_key_character;
static bool overlay_key_ctrl;
static bool overlay_key_shift;
static bool overlay_key_repeat;
double overlay_scroll_x, overlay_scroll_y, overlay_scroll_delta;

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
bool overlay_click_taken(double x, double y, double button) {
    if (!screen_is_open) return false;
    overlay_click_x = x;
    overlay_click_y = y;
    overlay_click_button = button;
    // A click carries its own point. It stands in for the pointer only while no test has parked one.
    if (!pointer_parked) {
        overlay_mouse_x = x;
        overlay_mouse_y = y;
    }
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
    // A screen with no block is an item's, whose gui_button takes the text.
    if (!b && !screen_item_data) return;  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: a block's screen with a field has its block entity live while it is open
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
            // A turn past an end still says that end's row, as the loaders do.
            char value[32];
            snprintf(value, sizeof value, "%d", moved);
            gui_send(be_of(screen_be), gu->scroll_name, value);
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
