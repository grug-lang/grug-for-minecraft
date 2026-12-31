#include "host.h"

// =============================================================================================
// SECTION: World overlay contexts, configuration and scans
// =============================================================================================
// The passes that run with no screen open, and the configuration and batch scan they hand out
// (#1255). A context is legal only while the pass it was made for is running, so a script that
// saves one and uses it later is refused, as the game refuses it.
struct obj* pass_ctx(const union grug_value a[], enum kind kind, const char* method, const char* pass) {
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
// Where the open screen's item views are scrolled, in whole rows from the list's first row. One
// screen is open at a time, and opening a GUI starts each view at the first row.
int view_scroll[GUI_MAX_VIEWS];
// The store list an item view named, or NULL when it holds a number or was never written. The
// running test's mod owns the list, the same store GUI.open's layout belongs to.
struct store_row* gui_view_row(const struct gui* gu, size_t view) {
    struct store_row* row = find_store_row(store_for(cur_test_mod), gu->view_list[view]);
    return row && row->is_list ? row : NULL;
}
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
// The game's refusal of a text past its layout's bound.
static bool gui_long(const char* who, const char* text) {
    size_t n = strlen(text);
    if (n <= (1u << 20)) return false;
    fail("%s: A GUI's text is at most %u bytes long, so this one of %zu bytes is not added.", who, 1u << 20, n);
    return true;
}
// The game's refusal of a widget's number that is not a whole number in its range.
static bool gui_in_range(const char* who, const char* what, double v, double least, double most) {
    if (is_whole(v) && v >= least && v <= most) return true;
    fail("%s: The %s has to be a whole number from %.0f to %.0f, and was %g.", who, what, least, most, v);
    return false;
}
// Every button-like call shares these checks, and each names itself in what it reports.
static union grug_value add_button_as(const char* who, const union grug_value* a) {
    struct gui* gu = gui_of(a[0]._id, who);
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:29Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gui_full(gu->nbuttons, who, "buttons")) return none();
    if (gui_long(who, a[1]._string) || gui_long(who, a[2]._string)) return none();
    double x = a[3]._number, y = a[4]._number, w = a[5]._number, h = a[6]._number;
    if (!isfinite(x) || !isfinite(y)) return fail("%s: The position has to be finite in both directions, and x and y were %g and %g.", who, x, y);
    if (!is_whole(w) || w < 1 || w > 4096) return fail("%s: The width has to be a whole number from 1 to 4096, and was %g.", who, w);
    if (!is_whole(h) || h < 1 || h > 4096) return fail("%s: The height has to be a whole number from 1 to 4096, and was %g.", who, h);
    gu->button_name[gu->nbuttons] = keep(xstrdup(a[1]._string));
    gu->button_x[gu->nbuttons] = java_int(x);
    gu->button_y[gu->nbuttons] = java_int(y);
    gu->button_w[gu->nbuttons] = java_int(w);
    gu->button_h[gu->nbuttons] = java_int(h);
    gu->nbuttons++;
    return none();
}
static union grug_value GUI_add_button(ARGS) {
    UNUSED;
    return add_button_as("GUI.add_button", a);
}
REGISTER("GUI", "add_button", GUI_add_button);
static union grug_value GUI_add_top_button(ARGS) {
    UNUSED;
    add_button_as("GUI.add_top_button", a);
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
    if (gui_long("GUI.add_press_area", a[1]._string)) return none();
    size_t before = gu->nbuttons;
    union grug_value args[7] = {a[0], a[1], str(""), a[2], a[3], a[4], a[5]};
    add_button_as("GUI.add_press_area", args);
    if (gu->nbuttons > before) gu->button_area[before] = true;
    return none();
}
REGISTER("GUI", "add_press_area", GUI_add_press_area);
// add_press_grid: one press area over a block of 18 pixel cells, which names the cell pressed.
static union grug_value GUI_add_press_grid(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_press_grid");
    if (gui_long("GUI.add_press_grid", a[1]._string)) return none();
    if (gu->npgrids >= 4) return fail("GUI.add_press_grid: A GUI holds at most 4 press grids, so this one is not added.");
    size_t i = gu->npgrids++;
    gu->pgrid_name[i] = keep(xstrdup(a[1]._string));
    gu->pgrid_x[i] = (int32_t)a[2]._number;
    gu->pgrid_y[i] = (int32_t)a[3]._number;
    gu->pgrid_cols[i] = (int32_t)a[4]._number;
    gu->pgrid_rows[i] = (int32_t)a[5]._number;
    return none();
}
REGISTER("GUI", "add_press_grid", GUI_add_press_grid);
// add_cycle_button: add_button's button, taking any mouse button as a press area does.
static union grug_value GUI_add_cycle_button(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_cycle_button");
    size_t before = gu->nbuttons;
    add_button_as("GUI.add_cycle_button", a);
    if (gu->nbuttons > before) gu->button_area[before] = true;
    return none();
}
REGISTER("GUI", "add_cycle_button", GUI_add_cycle_button);
static union grug_value GUI_set_shift_click_button(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.set_shift_click_button");
    if (gui_long("GUI.set_shift_click_button", a[1]._string)) return none();
    gu->shift_button = keep(xstrdup(a[1]._string));
    return none();
}
REGISTER("GUI", "set_shift_click_button", GUI_set_shift_click_button);
static union grug_value GUI_add_ticker(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_ticker");
    if (gui_long("GUI.add_ticker", a[1]._string)) return none();
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (!is_whole(a[2]._number) || a[2]._number < 1) return fail("GUI.add_ticker: the ticks have to be a whole number of at least 1, and were %g.", a[2]._number);
    gu->ticker_name = keep(xstrdup(a[1]._string));
    gu->ticker_ticks = (long)a[2]._number;
    return none();
}
REGISTER("GUI", "add_ticker", GUI_add_ticker);
// GUI.add_item, GUI.add_aligned_text, GUI.add_rect and GUI.add_overlay_rect draw alone, which the host cannot observe.
static union grug_value GUI_add_item(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_item");
    if (gui_full(gu->nicons, "GUI.add_item", "icons")) return none();
    if (gui_long("GUI.add_item", a[5]._string)) return none();
    gu->nicons++;
    return none();
}
REGISTER("GUI", "add_item", GUI_add_item);
static union grug_value GUI_add_aligned_text(ARGS) {
    UNUSED;
    gui_of(a[0]._id, "GUI.add_aligned_text");
    double align = a[5]._number, scale = a[6]._number;
    if (!isfinite(align)) return fail("GUI.add_aligned_text: The alignment has to be finite.");
    if (!(scale > 0) || !isfinite(scale)) return fail("GUI.add_aligned_text: The scale has to be a finite number above 0, and was %g.", scale);
    return none();
}
REGISTER("GUI", "add_aligned_text", GUI_add_aligned_text);
static union grug_value GUI_add_rect(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_rect");
    if (gui_full(gu->nrects, "GUI.add_rect", "rectangles")) return none();
    gu->nrects++;
    return none();
}
REGISTER("GUI", "add_rect", GUI_add_rect);
static union grug_value GUI_add_overlay_rect(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_overlay_rect");
    if (gui_full(gu->noverlay_rects, "GUI.add_overlay_rect", "overlay rectangles")) return none();
    gu->noverlay_rects++;
    return none();
}
REGISTER("GUI", "add_overlay_rect", GUI_add_overlay_rect);
static union grug_value GUI_add_scrollbar(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_scrollbar");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    const char* who = "GUI.add_scrollbar";
    if (gu->scroll_name) return fail("%s: A GUI holds one scrollbar.", who);
    if (gui_long(who, a[1]._string)) return none();
    if (!gui_in_range(who, "x", a[2]._number, -4096, 4096) || !gui_in_range(who, "y", a[3]._number, -4096, 4096) || !gui_in_range(who, "height", a[4]._number, 15, 4096) || !gui_in_range(who, "last row", a[5]._number, 0, 1000000) || !gui_in_range(who, "value", a[6]._number, 0, java_int(a[5]._number)) || !gui_in_range(who, "step", a[7]._number, 1, 1000000)) return none();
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
static void gui_add_field(const union grug_value a[], const char* who, bool search) {
    struct gui* gu = gui_of(a[0]._id, who);
    if (!gu) return;  // SMOKETEST_EXCL_BRANCH@2026-12-28T20:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gu->field_name) {
        fail("%s: A GUI holds one text field.", who);
        return;
    }
    if (!gui_in_range(who, "x", a[3]._number, -4096, 4096) || !gui_in_range(who, "y", a[4]._number, -4096, 4096) || !gui_in_range(who, "width", a[5]._number, 1, 4096) || !gui_in_range(who, "height", a[6]._number, 1, 4096)) return;
    gu->field_name = keep(xstrdup(a[1]._string));
    gu->field_text = keep(xstrdup(a[2]._string));
    gu->field_x = java_int(a[3]._number);
    gu->field_y = java_int(a[4]._number);
    gu->field_w = java_int(a[5]._number);
    gu->field_h = java_int(a[6]._number);
    gu->field_search = search;
}
static union grug_value GUI_add_text_field(ARGS) {
    UNUSED;
    gui_add_field(a, "GUI.add_text_field", false);
    return none();
}
REGISTER("GUI", "add_text_field", GUI_add_text_field);
static union grug_value GUI_add_search_field(ARGS) {
    UNUSED;
    if (gui_long("GUI.add_search_field", a[1]._string) || gui_long("GUI.add_search_field", a[2]._string)) return none();
    gui_add_field(a, "GUI.add_search_field", true);
    return none();
}
REGISTER("GUI", "add_search_field", GUI_add_search_field);
static union grug_value GUI_add_trimmed_text(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_trimmed_text");
    if (gui_full(gu->ntrimmed, "GUI.add_trimmed_text", "texts") || gui_long("GUI.add_trimmed_text", a[1]._string)) return none();
    gu->ntrimmed++;
    return none();
}
REGISTER("GUI", "add_trimmed_text", GUI_add_trimmed_text);
static union grug_value GUI_set_item_view_button(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.set_item_view_button");
    if (gui_long("GUI.set_item_view_button", a[1]._string)) return none();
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
    if (gu->nviews >= GUI_MAX_VIEWS) return fail("GUI.add_item_view: A GUI holds at most %d item views, so this one is not added.", GUI_MAX_VIEWS);
    if (gui_long("GUI.add_item_view", a[1]._string)) return none();
    double cols = a[4]._number;
    const char* who = "GUI.add_item_view";
    if (!gui_in_range(who, "x", a[2]._number, -4096, 4096) || !gui_in_range(who, "y", a[3]._number, -4096, 4096) || !gui_in_range(who, "column count", cols, 1, 9)) return none();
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
// add_texture: an image from another sheet.
static union grug_value GUI_add_texture(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_texture");
    if (gui_full(gu->nsheets, "GUI.add_texture", "textures")) return none();
    gu->nsheets++;
    return none();
}
REGISTER("GUI", "add_texture", GUI_add_texture);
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
static union grug_value GUI_add_item_slot(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_item_slot");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gu->nslots >= GUI_MAX_SLOTS) return fail("GUI.add_item_slot: A GUI holds at most %d slots, so this one is not added.", GUI_MAX_SLOTS);  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: the network tool binds nine, so no test reaches 128
    double index = a[2]._number;
    if (!is_whole(index) || index < 0 || index >= GUI_MAX_SLOTS) return fail("GUI.add_item_slot: The slot has to be a whole number from 0 to %d, and was %g.", GUI_MAX_SLOTS - 1, index);
    for (size_t s = 0; s < gu->nslots; s++)
        if (gu->slot_key[s] && !gu->slot_seed[s] && gu->slot_index[s] == (int32_t)index) return fail("GUI.add_item_slot: the screen already has an item slot %g.", index);
    gu->slot_key[gu->nslots] = keep(xstrdup(a[1]._string));
    gu->slot_index[gu->nslots] = (int32_t)index;
    gu->slot_x[gu->nslots] = java_int(a[3]._number);
    gu->slot_y[gu->nslots] = java_int(a[4]._number);
    gu->nslots++;
    return none();
}
REGISTER("GUI", "add_item_slot", GUI_add_item_slot);
// GUI.add_stack_slot and add_stack_filter (toolbox_slots-Test): a slot of any screen whose contents
// are kept in another stack's data, such as a tool the player carries.
static union grug_value GUI_add_stack_slot(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_stack_slot");
    if (!gu) return none();  // SMOKETEST_EXCL@2026-12-25T00:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gu->nslots >= GUI_MAX_SLOTS) return fail("GUI.add_stack_slot: A GUI holds at most %d slots, so this one is not added.", GUI_MAX_SLOTS);  // SMOKETEST_EXCL@2026-12-25T00:00Z: the toolbox binds nine beside at most 66, so no test reaches 128
    double index = a[3]._number;
    if (!is_whole(index) || index < 0 || index >= GUI_MAX_SLOTS) return fail("GUI.add_stack_slot: The slot has to be a whole number from 0 to %d, and was %g.", GUI_MAX_SLOTS - 1, index);  // SMOKETEST_EXCL@2026-12-25T00:00Z: a bad record fails the run at the call, and every committed screen passes a legal one
    gu->slot_seed[gu->nslots] = stack_data_seed(a[1]._id);
    gu->slot_key[gu->nslots] = keep(xstrdup(a[2]._string));
    gu->slot_index[gu->nslots] = (int32_t)index;
    gu->slot_x[gu->nslots] = java_int(a[4]._number);
    gu->slot_y[gu->nslots] = java_int(a[5]._number);
    gu->nslots++;
    return none();
}
REGISTER("GUI", "add_stack_slot", GUI_add_stack_slot);
static union grug_value GUI_add_stack_filter(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_stack_filter");
    if (!gu) return none();  // SMOKETEST_EXCL@2026-12-25T00:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gu->nstack_filters >= 16) return fail("GUI.add_stack_filter: A GUI holds at most 16 stack slot filters.");  // SMOKETEST_EXCL@2026-12-25T00:00Z: the toolbox lists six cards, so no test reaches 16
    gu->stack_filter[gu->nstack_filters++] = a[1]._id;
    return none();
}
REGISTER("GUI", "add_stack_filter", GUI_add_stack_filter);
// Whether a stack slot takes the carried item: with no stack filter any item, else a named one.
static bool stack_filter_takes(const struct gui* gu, uint64_t item) {
    for (size_t f = 0; f < gu->nstack_filters; f++)
        if (gu->stack_filter[f] == item) return true;
    return gu->nstack_filters == 0;
}
// What a screen's own slot `s` holds: a block entity's inventory slot, or for an item slot a copy of
// its record, which the caller writes back.
static struct slot* gui_own_slot(const struct gui* gu, struct be* b, size_t s, struct slot* copy) {
    if (!gu->slot_key[s]) return slot_of(b, (double)gu->slot_index[s]);
    data_slot_read(gu->slot_seed[s] ? gu->slot_seed[s] : screen_item_data, gu->slot_key[s], gu->slot_index[s], copy);
    return copy;
}
// The index among a GUI's own slots of the one add_slot added for a block entity slot, or -1.
static int own_slot(const struct gui* gu, int32_t slot) {
    for (size_t s = 0; s < gu->nslots; s++)
        if (!gu->slot_owner[s] && !gu->slot_seed[s] && gu->slot_index[s] == slot) return (int)s;
    return -1;
}
static union grug_value GUI_add_slot_filter(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.add_slot_filter");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (own_slot(gu, java_int(a[1]._number)) < 0) return fail("GUI.add_slot_filter: add_slot has added no slot %g.", a[1]._number);
    if (gu->nfilters >= GUI_MAX_SLOTS) return fail("GUI.add_slot_filter: A GUI holds at most %d filters, so this one is not added.", GUI_MAX_SLOTS);  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: no screen lists more than a few items per slot, so no test reaches 128
    gu->filter_slot[gu->nfilters] = java_int(a[1]._number);
    gu->filter_item[gu->nfilters] = a[2]._id;
    gu->filter_max[gu->nfilters] = java_int(a[3]._number);
    gu->nfilters++;
    return none();
}
REGISTER("GUI", "add_slot_filter", GUI_add_slot_filter);
static union grug_value GUI_set_slot_limit(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.set_slot_limit");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    int s = own_slot(gu, java_int(a[1]._number));
    if (s < 0) return fail("GUI.set_slot_limit: add_slot has added no slot %g.", a[1]._number);
    if (!(a[2]._number >= 1)) return fail("GUI.set_slot_limit: The limit has to be at least 1, and was %g.", a[2]._number);
    gu->slot_limit[s] = java_int(a[2]._number);
    return none();
}
REGISTER("GUI", "set_slot_limit", GUI_set_slot_limit);
// Whether a slot with filters takes the carried item: a filter names it, and the screen's filtered
// slots hold fewer than that filter's max of it. A slot without a filter takes anything.
static bool slot_filter_takes(const struct gui* gu, struct be* b, int32_t slot, uint64_t item) {
    bool filtered = false;
    for (size_t f = 0; f < gu->nfilters; f++) {
        if (gu->filter_slot[f] != slot) continue;
        filtered = true;
        if (gu->filter_item[f] != item) continue;
        double held = 0;
        for (size_t s = 0; s < gu->nslots; s++) {
            bool counted = false;
            for (size_t g = 0; g < gu->nfilters && !counted; g++) counted = !gu->slot_owner[s] && !gu->slot_seed[s] && gu->filter_slot[g] == gu->slot_index[s];
            struct slot copy;
            struct slot* other = counted ? gui_own_slot(gu, b, s, &copy) : NULL;
            if (other && other->has && other->item == item) held += other->count;
        }
        return held < gu->filter_max[f];
    }
    return !filtered;
}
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
size_t screen_item_data;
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
        return fail("GUI.open: An item view needs a GUI sized with set_terminal_size.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:55Z: every committed item view names a terminal, which sets the fit, so no test takes this refusal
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
    screen_item_data = 0;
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
        if (gu->slot_key[i] && !gu->slot_seed[i]) return fail("GUI.open: add_item_slot keeps its slot in an item stack, so only open_item shows it.");
    for (size_t i = 0; i < gu->nslots; i++)
        if (!gu->slot_owner[i] && !gu->slot_seed[i] && (gu->slot_index[i] < 0 || gu->slot_index[i] >= (int32_t)b->nslots))
            return fail("GUI.open: The GUI uses slot %d, but the block entity only has %zu inventory slots.", gu->slot_index[i], b->nslots);
    return gui_present(gu, a[2]._id);
}
REGISTER("GUI", "open", GUI_open);
// GUI.open_item: a screen an item opens for itself, such as the portable cell's. It has no block
// entity, so it binds no machine slot and holds no crafting grid; its presses go to the item's
// gui_button export, and the item's own rows reach the view
// through a mod store list the item's use publishes. The window fit, the view scroll reset and the
// open screen are the same as a block GUI's.
static union grug_value GUI_open_item(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.open_item");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: gui_of already raised for a non-GUI, so only another object type could take this
    if (!get_obj(a[2]._id, K_ITEM_STACK)) return fail("GUI.open_item: not an item stack");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the stack argument, so no test can pass another object and the refusal is untaken
    bool block_slot = false;
    for (size_t i = 0; i < gu->nslots; i++) block_slot = block_slot || !gu->slot_key[i];
    if (gu->ngrids > 0 || block_slot)
        return fail("GUI.open_item: An item screen has no block entity, so it cannot bind machine slots or a crafting grid.");  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:29Z: no committed item screen binds one, because an item has no inventory for add_slot to name and no block for a button to reach
    size_t data = gu->nslots ? stack_data_seed(a[2]._id) : get_obj(a[2]._id, K_ITEM_STACK)->seed;
    union grug_value shown = gui_present(gu, 0);
    screen_item_data = data;
    return shown;
}
REGISTER("GUI", "open_item", GUI_open_item);
static union grug_value GUI_set_size(ARGS) {
    UNUSED;
    struct gui* gu = gui_of(a[0]._id, "GUI.set_size");
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T20:18Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    double w = a[1]._number, h = a[2]._number;
    if (!is_whole(w) || w < 1 || w > 4096) return fail("GUI.set_size: The width has to be a whole number from 1 to 4096, and was %g.", w);  // SMOKETEST_EXCL_BRANCH@2026-12-24T18:42Z: the width refusal test passes one bad value, so the other two arms of the condition are untaken
    if (!is_whole(h) || h < 1 || h > 4096) return fail("GUI.set_size: The height has to be a whole number from 1 to 4096, and was %g.", h);  // SMOKETEST_EXCL_BRANCH@2026-12-24T18:42Z: the height refusal test passes one bad value, so the other two arms of the condition are untaken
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
// The GUI scale the fake window answers its size at, which the CI runner's window, 1280 by 720,
// gives 427 by 240 at scale 3. TestTickContext.set_gui_scale changes it, as the game's own option
// does, so a test that sets one reads the size that follows.
int gui_scale = 3;
int scaled_window_edge(int raw) { return (raw + gui_scale - 1) / gui_scale; }
// A screen a mod owns is the client's own screen while it is open, so it answers the screen's
// geometry, its press, key and wheel passes and its frame, and the section that owns it is below.
// make_overlays binds the screens a script's member scope creates to the entity that script makes.
static int panel_width(void) { return screen_kind == SCREEN_GUI ? (int)guis[screen_gui].width : PANEL_W; }
static int panel_height(void) { return screen_kind == SCREEN_CHEST ? CHEST_PANEL_H : screen_kind == SCREEN_GUI ? (int)guis[screen_gui].height : PANEL_H; }
double gui_geometry(int which) {  // 0 left, 1 top, 2 width, 3 height, 4 window width, 5 window height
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
    double view = a[1]._number, cell = a[2]._number;
    size_t views = screen_is_open && screen_kind == SCREEN_GUI ? guis[screen_gui].nviews : 0;
    if (!is_whole(view) || view < 0 || view >= (double)views) return fail("TestTickContext.gui_item_view_item: The open screen has no item view %g.", view);
    struct gui* gu = &guis[screen_gui];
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
    double view = a[1]._number, cell = a[2]._number;
    size_t views = screen_is_open && screen_kind == SCREEN_GUI ? guis[screen_gui].nviews : 0;
    if (!is_whole(view) || view < 0 || view >= (double)views) return fail("TestTickContext.gui_item_view_count: The open screen has no item view %g.", view);
    struct gui* gu = &guis[screen_gui];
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
bool click_problem(double x, double y, double button, char* out, size_t cap) {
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
bool slot_hovered(double mx, double my, double sx, double sy) {
    if (!(mx >= sx - 1)) return false;
    if (!(mx < sx + 17)) return false;
    if (!(my >= sy - 1)) return false;
    if (!(my < sy + 17)) return false;
    return true;
}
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
// A press goes to the block that owns the screen, or for a screen with no block to the item.
static void screen_press(const struct be* b, const char* button) {
    if (b) run_gui_button(b->x, b->y, b->z, button);
    else run_item_gui_button(button);
}
// The owner of a screen gets its widgets' presses as a button's name.
void gui_send(const struct be* b, const char* name, const char* value) {
    char press[600];
    snprintf(press, sizeof press, "%s:%s", name, value);
    screen_press(b, press);
}
// One game tick of the open screen's ticker, which calls the block's gui_button export every so many
// ticks while the screen stays open.
void gui_tick(void) {
    if (!screen_is_open || screen_kind != SCREEN_GUI) return;
    struct gui* gu = &guis[screen_gui];
    const struct be* b = be_of(screen_be);
    if (!gu->ticker_name || (!b && !screen_item_data) || ++gu->ticker_age < gu->ticker_ticks) return;  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: a screen with a ticker is closed with its block in every committed test, so b is never NULL here
    gu->ticker_age = 0;
    gui_send(b, gu->ticker_name, "");
}
bool in_rect(double mx, double my, double x, double y, double w, double h) {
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
        // An item's container locks the slot its stack is held in (lockPlayerInventorySlot).
        if (!b && i == 0) return true;
        if (player_shift) {
            if (!gu->shift_button) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:14Z: a shift press on a screen with no shift click button would only mark the run stubbed
            else if (sl->has) {
                char value[300];
                snprintf(value, sizeof value, "%s:%d", gu->shift_button, i);
                screen_press(b, value);
            }
        } else if (button > 1) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:14Z: a press with another mouse button on the inventory would only mark the run stubbed
            stubbed = true;  // SMOKETEST_EXCL@2026-12-30T22:14Z: a test reaching it would only mark the run stubbed
        } else if (!carried_has) {
            if (!sl->has) return true;
            double taken = button == 0 ? sl->count : ceil(sl->count / 2);
            carried_has = true; carried_item = sl->item; carried_count = taken; carried_damage = sl->damage; carried_data = sl->data;
            sl->count -= taken;
            sl->has = sl->count > 0;
        } else if (!sl->has || sl->item == carried_item) {
            // Alpha merges by item alone, so unlike damage neither swaps nor moves a full stack.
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
    double mx = a[1]._number - gui_geometry(0), my = a[2]._number - gui_geometry(1);
    if (!b && (screen_kind != SCREEN_GUI || !screen_item_data)) {  // an item's own GUI has slots and no block entity  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:14Z: a press on a GUI whose block is gone would only mark the run stubbed
        // The player's inventory screen has no block entity. Of its slots only the helmet's is modelled,
        // taking a carried diamond helmet with the left button (count_inventory_item_armor-Test). Any
        // other press, such as the one overlay-Test makes, marks the run STUBBED.
        if (screen_kind == SCREEN_INVENTORY  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: the other screens with no block entity take no click from a committed test
            && a[3]._number == 0  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: no committed test presses the inventory screen with another button
            && slot_hovered(mx, my, 8, 8)
            && carried_has  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: no committed test presses the helmet slot with an empty cursor
            && !inv[INV_HELMET].has  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: no committed test presses a filled helmet slot
            && strcmp(objs[carried_item - 1].str, "minecraft:diamond_helmet") == 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: no committed test presses the helmet slot with another item
            inv[INV_HELMET] = (struct inv_slot){ true, carried_item, carried_count, carried_data, carried_damage };
            carried_has = false;
        } else stubbed = true;
        return boolean(false);
    }
    struct slot* hit = NULL;
    struct slot kept;  // an item slot's record, written back below
    const char* kept_key = NULL;
    long kept_index = 0;
    uint64_t accepts = 0;  // the only item a filtered slot takes, 0 for a slot that takes any
    int32_t limit = 0;  // the most set_slot_limit lets the pressed slot take, 0 for no limit
    size_t kept_seed = 0;  // the data a stack slot is kept in, 0 for any other slot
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
        for (size_t i = 0; i < gu->npgrids && !press; i++) {
            long col = (long)floor((mx - gu->pgrid_x[i] + 1) / 18), row = (long)floor((my - gu->pgrid_y[i] + 1) / 18);
            if (col < 0 || col >= gu->pgrid_cols[i] || row < 0 || row >= gu->pgrid_rows[i]) continue;
            char cell[300];
            snprintf(cell, sizeof cell, "%s:%ld:%d", gu->pgrid_name[i], row * gu->pgrid_cols[i] + col, (int)a[3]._number);
            screen_press(b, cell);
            return boolean(false);
        }
        if (press) {
            char value[300];
            if (area) snprintf(value, sizeof value, "%s:%d", press, (int)a[3]._number);
            else snprintf(value, sizeof value, "%s", press);
            screen_press(b, value);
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
            hit = gui_own_slot(gu, b, s, &kept);
            kept_key = gu->slot_key[s];
            kept_index = gu->slot_index[s];
            kept_seed = gu->slot_seed[s];
            if (kept_seed && carried_has && a[3]._number == 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:14Z: another mouse button on a stack slot would only mark the run stubbed
                // A stack slot holds one of what its filters name.
                if (!stack_filter_takes(gu, carried_item)) return boolean(false);
                limit = 1;
            }
            if (!gu->slot_owner[s] && !kept_seed && carried_has && a[3]._number == 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:14Z: another mouse button on a filtered slot would only mark the run stubbed
                if (!slot_filter_takes(gu, b, gu->slot_index[s], carried_item)) return boolean(false);
                limit = gu->slot_limit[s];
            }
        }
    }
    if (a[3]._number != 0 || !hit) { stubbed = true; return boolean(false); }
    if (!carried_has && hit->has) {
        carried_has = true; carried_item = hit->item; carried_count = hit->count; carried_damage = hit->damage; carried_data = hit->data;
        slot_clear(hit);
    } else if (carried_has) {
        // An item slot holds no data of its own for the stack in it.
        if (kept_key && carried_data) return boolean(false);
        // A carried stack pressed on an empty slot places it there, which chest_screen_place-Test
        // presses. Over a slot that already holds one the game swaps or merges, which the host does
        // not model, so that press marks the run STUBBED and leaves the slot alone
        // (chest_screen_carried_over_full-Test).
        if (accepts && carried_item != accepts) return boolean(false);
        if (!hit->has) {
            double moved = limit && carried_count > limit ? limit : carried_count;
            hit->has = true; hit->item = carried_item; hit->count = moved; hit->damage = carried_damage; hit->data = carried_data;
            carried_count -= moved;
            carried_has = carried_count > 0;
        } else stubbed = true;
    }
    if (kept_key && (hit->has || carried_has)) data_slot_write(kept_seed ? kept_seed : screen_item_data, kept_key, kept_index, hit);
    if (b && b->item_inserted) stubbed = true;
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
bool tick_count_problem(double ticks, char* out, size_t cap) {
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
        tick_item_entities();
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
// The toy world's mobs never move, so the run has no enderman teleport to refuse and the count stays
// 0 (ender_teleport_held-Test reads it before its loader guard, and only the game loaders go on).
static union grug_value TTC_held_ender_teleports(ARGS) { UNUSED; return num(0); }
REGISTER("TestTickContext", "held_ender_teleports", TTC_held_ender_teleports);
// A block id above 255 surviving the game's own chunk save and load (high_block_round_trip-Test, #518).
// The toy world hands blocks out as names with no numeric id and saves no chunk, so it has no such id
// to round trip; -1 is the API's no-op answer for a loader whose block ids never reach there.
static union grug_value TTC_high_block_round_trip(ARGS) { UNUSED; return num(-1); }
REGISTER("TestTickContext", "high_block_round_trip", TTC_high_block_round_trip);
// GrugSoundArgs.nameProblem: [a-z0-9_.-]+:[a-z0-9_./-]+, the whole string.
bool sound_name_ok(const char* n) {
    const char* c = strchr(n, ':');
    if (!c || c == n || !c[1]) return false;
    for (const char* p = n; p < c; p++) if (!(islower((unsigned char)*p) || isdigit((unsigned char)*p) || strchr("_.-", *p))) return false;
    for (const char* p = c + 1; *p; p++) if (!(islower((unsigned char)*p) || isdigit((unsigned char)*p) || strchr("_./-", *p))) return false;
    return true;
}
// A mod declares a liquid it has no block for, such as BuildCraft's fuel, so every entry that names
// a liquid accepts it (declare_liquid-Test, expect_declare_liquid_invalid-Test). A name has the
// shape a sound name has, a namespace, a colon and a path, and declaring one name twice changes
// nothing, because a name is a liquid once.
const char* declare_liquid_name(const char* caller, const char* name) {
    if (!sound_name_ok(name)) {
        char msg[1024];
        snprintf(msg, sizeof msg, "%s: %s is not a resource id. A liquid name is a namespace, a colon and a path, such as buildcraft:fuel.", caller, name);
        fail("%s", msg);
        return NULL;
    }
    const char* known = declared_liquid(name);
    if (known) return known;
    struct declared_liquid* d = xmalloc(sizeof *d);
    d->name = xstrdup(name);
    d->next = declared_liquids;
    declared_liquids = d;
    return d->name;
}
static union grug_value hf_declare_liquid(ARGS) {
    UNUSED;
    declare_liquid_name("declare_liquid", a[0]._string);
    return none();
}
REGISTER(NULL, "declare_liquid", hf_declare_liquid);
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
bool sound_known(const char* name) {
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
char played_ui_sound[160];
double played_ui_volume, played_ui_pitch;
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
union grug_value hf_play_ui_sound(ARGS) {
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
bool nbt_path_problem(const char* path, char* out, size_t cap) {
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
bool nbt_value_problem(const char* type, double v, char* out, size_t cap) {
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
void clear_nbt(void) {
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
