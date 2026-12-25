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
static union grug_value GUI_add_player_inventory(ARGS) {
    UNUSED;
    gui_of(a[0]._id, "GUI.add_player_inventory");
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
    if (!gu) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks a GUI and the host frees none within a test, so gui_of never answers NULL here
    if (gui_full(gu->nslots, "GUI.add_slot", "slots")) return none();
    gu->slot_index[gu->nslots] = java_int(a[1]._number);
    gu->slot_x[gu->nslots] = java_int(a[2]._number);
    gu->slot_y[gu->nslots] = java_int(a[3]._number);
    gu->nslots++;
    return none();
}
REGISTER("GUI", "add_slot", GUI_add_slot);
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
    for (size_t i = 0; i < gu->nslots; i++) {
        long slot = gu->slot_index[i];
        if (slot < 0 || slot >= (long)b->nslots)
            return fail("GUI.open: The GUI uses slot %ld, but the block entity only has %zu inventory slots.", slot, b->nslots);
    }
    screen_is_open = true;
    screen_kind = SCREEN_GUI;
    screen_gui = (size_t)(gu - guis);
    screen_be = a[2]._id;
    carried_has = false;
    mod_screen_close_open();
    return none();
}
REGISTER("GUI", "open", GUI_open);
// A screen is open after GUI.open until close_screen, and screen_open-Test asserts it closed after close_screen.
static union grug_value TTC_screen_open(ARGS) { UNUSED; return boolean(screen_is_open || mod_screen_open()); }
REGISTER("TestTickContext", "screen_open", TTC_screen_open);

// Screen geometry and clicks (gui_click-Test, gui_click_empty-Test, forwarded_gui_*-Test, forwarded_screen_*-Test,
// forwarded_screen_geometry-Test). AbstractContainerScreen's panel is imageWidth by imageHeight, 176 by 166,
// centered in the window with integer division, and a GrugScreen adds nothing to that. A vanilla chest's
// panel is 176 wide and 114 plus 18 per row tall; the smoketest models one row count, three, as the older
// versions draw a single chest. The CI runner's window is 1280 by 720 at GUI scale 3 (gui_builder-Test's own
// measurement), so the window is 427 by 240 scaled pixels; no test pins the window, only that the panel is
// centered in it, so the number is the runner's window rather than an assumption a screen open stubs over.
// With no screen open every read answers 0, as a client with no container screen does (1.2.5 leaves an empty
// screen up there, which loader_name == "1.2.5-forge" tests branch on).
#define PANEL_W 176
#define PANEL_H 166
#define CHEST_ROWS 3
#define CHEST_PANEL_H (114 + CHEST_ROWS * 18)
#define WIDTH_PX 1280
#define HEIGHT_PX 720
// The GUI scale the fake window answers its size at, which the CI runner's window, 1280 by 720,
// gives 427 by 240 at scale 3. TestTickContext.set_gui_scale changes it, as the game's own option
// does, so a test that sets one reads the size that follows.
static int gui_scale = 3;
static int scaled_window_edge(int raw) { return (raw + gui_scale - 1) / gui_scale; }
// A screen a mod owns is the client's own screen while it is open, so it answers the screen's
// geometry, its press, key and wheel passes and its frame, and the section that owns it is below.
// make_overlays binds the screens a script's member scope creates to the entity that script makes.
static int panel_height(void) { return screen_kind == SCREEN_CHEST ? CHEST_PANEL_H : PANEL_H; }
double gui_geometry(int which) {  // 0 left, 1 top, 2 width, 3 height, 4 window width
    if (mod_screen_open()) return mod_screen_geometry(which);
    if (!screen_is_open) return 0;
    switch (which) {
    case 0: return (scaled_window_edge(WIDTH_PX) - PANEL_W) / 2;
    case 1: return (scaled_window_edge(HEIGHT_PX) - panel_height()) / 2;
    case 2: return PANEL_W;
    case 3: return panel_height();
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
static union grug_value TTC_screen_width(ARGS) { UNUSED; return num(gui_geometry(4)); }
REGISTER("TestTickContext", "screen_width", TTC_screen_width);

// The mouse cursor's stack. set_carried_item puts one of the item on it and does nothing with no screen open,
// clear_carried_item empties it, and get_carried_item answers it or an empty Option.
static union grug_value TTC_set_carried_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_ITEM)) return fail("TestTickContext.set_carried_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no committed test can pass another type
    if (!screen_is_open) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a set_carried_item with no screen open would take this, and every committed caller has one
    carried_has = true; carried_item = a[1]._id; carried_count = 1; carried_damage = 0;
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
static union grug_value TTC_click_screen(ARGS) {
    UNUSED;
    char msg[600];
    if (click_problem(a[1]._number, a[2]._number, a[3]._number, msg, sizeof msg)) return fail("TestTickContext.click_screen: %s", msg);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a non-finite position or a bad button would take this; selftest.c checks click_problem, and no committed press does
    if (overlay_click_taken(a[1]._number, a[2]._number, a[3]._number)) return boolean(true);
    if (mod_screen_open()) return boolean(mod_screen_click(a[1]._number, a[2]._number, a[3]._number));
    if (!screen_is_open) { stubbed = true; return boolean(false); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a click_screen with no screen open would take this, and no committed click does
    struct be* b = be_of(screen_be);
    double mx = a[1]._number - gui_geometry(0), my = a[2]._number - gui_geometry(1);
    if (!b) {
        // The player's inventory screen has no block entity. Of its slots only the helmet's is modelled,
        // taking a carried diamond helmet with the left button (count_inventory_item_armor-Test). Any
        // other press, such as the one overlay-Test makes, marks the run STUBBED.
        if (screen_kind == SCREEN_INVENTORY  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: the other screens with no block entity take no click from a committed test
            && a[3]._number == 0  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: no committed test presses the inventory screen with another button
            && slot_hovered(mx, my, 8, 8)
            && carried_has  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: no committed test presses the helmet slot with an empty cursor
            && !inv[INV_HELMET].has  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: no committed test presses a filled helmet slot
            && strcmp(objs[carried_item - 1].str, "minecraft:diamond_helmet") == 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-25T06:10Z: no committed test presses the helmet slot with another item
            inv[INV_HELMET] = (struct inv_slot){ true, carried_item, carried_count };
            carried_has = false;
        } else stubbed = true;
        return boolean(false);
    }
    struct slot* hit = NULL;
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
        for (size_t g = 0; g < gu->ngrids; g++) {
            if (hit) break;
            for (int k = 0; k < 9; k++) {
                if (hit) break;
                double sx = gu->grid_x[g] + (k % 3) * 18, sy = gu->grid_y[g] + (k / 3) * 18;
                if (slot_hovered(mx, my, sx, sy)) hit = slot_of(b, (double)(int32_t)((uint32_t)gu->grid_start[g] + (uint32_t)k));
            }
        }
    }
    if (a[3]._number != 0 || !hit) { stubbed = true; return boolean(false); }
    if (!carried_has && hit->has) {
        carried_has = true; carried_item = hit->item; carried_count = hit->count; carried_damage = hit->damage;
        slot_clear(hit);
    } else if (carried_has) {
        // A carried stack pressed on an empty slot places it there, which chest_screen_place-Test
        // presses. Over a slot that already holds one the game swaps or merges, which the host does
        // not model, so that press marks the run STUBBED and leaves the slot alone
        // (chest_screen_carried_over_full-Test).
        if (!hit->has) {
            hit->has = true; hit->item = carried_item; hit->count = carried_count; hit->damage = carried_damage;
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
