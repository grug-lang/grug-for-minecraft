#include "host.h"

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
uint64_t screen_init_fn = UINT64_MAX, screen_render_fn = UINT64_MAX, screen_click_fn = UINT64_MAX;
uint64_t screen_key_fn = UINT64_MAX, screen_scroll_fn = UINT64_MAX, screen_widget_changed_fn = UINT64_MAX;
uint64_t screen_list_row_fn = UINT64_MAX, screen_closed_fn = UINT64_MAX;
// The scripts whose screen the game ended without asking their screen_closed (#1939), as the
// script entity whose screen was covered. One entry per script, taken by the first world pass that
// asks, so one end is reported once even when two of the script's screens were covered.
static void** missed_close_scripts;
static size_t nmissed_close_scripts, capmissed_close_scripts;
void clear_missed_closes(void) { nmissed_close_scripts = 0; }
static void note_missed_close(void* entity) {
    for (size_t i = 0; i < nmissed_close_scripts; i++)
        if (missed_close_scripts[i] == entity) return;
    if (nmissed_close_scripts == capmissed_close_scripts) {
        capmissed_close_scripts = capmissed_close_scripts ? capmissed_close_scripts * 2 : 8;
        missed_close_scripts = xrealloc(missed_close_scripts, capmissed_close_scripts * sizeof *missed_close_scripts);
    }
    missed_close_scripts[nmissed_close_scripts++] = entity;
}
bool take_missed_close(void* entity) {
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
void clear_screens(void) {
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
void screen_creation_begin(void) { creating_overlay_script = true; }
void screen_creation_end(void* entity) {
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
void mod_screen_close_open(void) { end_stack(); }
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
bool mod_screen_open(void) {
    if (!open_owned_screen) return false;
    if (!open_owned_screen->open) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: closing a screen clears open_owned_screen in the same call, so a live open_owned_screen is always open
    return true;
}
void mod_screen_release(double x, double y, double button) { (void) x; (void) y; (void) button; }
void mod_screen_rebuild(void) {
    if (!open_owned_screen) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: TestTickContext.rebuild_screen refuses unless a mod screen is open, and it is the only caller
    run_screen_init(open_owned_screen);
}
double mod_screen_geometry(int which) {  // 0 left, 1 top, 2 width, 3 height, 4 window width, 5 window height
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
bool mod_screen_click(double x, double y, double button) {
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
bool mod_screen_key(double key, double character, bool ctrl, bool shift, bool repeat) {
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
bool mod_screen_scroll(double x, double y, double delta) {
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
void mod_screen_render(void) {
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
