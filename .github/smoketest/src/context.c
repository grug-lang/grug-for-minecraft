#include "host.h"

// =============================================================================================
// SECTION: Runner state
// =============================================================================================
// Test state, the part of the runner a test can reach.
long cur_tick;
// Wall-clock milliseconds since the running test started, as TestTickContext.elapsed_millis answers
// them. The real host reads the runner's clock; this host has no server thread that a stall blocks,
// so a stall adds the time it models to test_elapsed_ms instead, which keeps the wall clock moving
// where the real one would (#2053).
double test_elapsed_ms;
double test_started_ms;
// Benchmark mode (#3104): the size the harness passed, and the measured window a scenario marks
// with TestTickContext.reset_host_call_counts. The window counts every tick from the one that
// marks it to the tick that stops the run, so the tick that does the last measured work is in it.
double bench_size;
bool bench_window_started;
long bench_window_ticks;
double bench_window_started_ms;
double monotonic_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (double)ts.tv_sec * 1000.0 + (double)ts.tv_nsec / 1e6;
}
bool not_done_called;
char* expected_error;
bool quiet;
bool stubbed;  // the running test called a graphics or capability stub, so a pass proves less
// How many ticks (frames, in this host) have to pass before TestTickContext.world_settled answers
// true, standing in for GrugRenderSettle.settled's two idle frames after the last work. A room
// build, a block the test places and the hand's rise after the held item changes all leave work the
// frames counted so far have not seen, so the wait is false until they have been drawn (#253, #961,
// #1586). The largest pending count wins, so a burst of writes in one tick is one wait.
int settle_ticks;
void world_written(int ticks) { if (ticks > settle_ticks) settle_ticks = ticks; }
void settle_after_tick(void) { if (settle_ticks > 0) settle_ticks--; }

// The defect a broken screen_list_row response rule reported in the most recent frame, the first of
// the frame, or empty. The row export runs between two ticks with no call of the test around it, so
// its defect is bounded to the frame and reported to the test through
// TestTickContext.list_row_error, as GrugListRowResponse.lastDefect does in the game.
char last_row_error[4096];
bool frame_asked_a_row;
// How many rows the open screen's frames have asked since its open time began, which
// TestTickContext.rows_asked answers and note_screen_opened starts again at 0.
long rows_asked;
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
void clear_reported_numbers(void) {
    for (size_t i = 0; i < nreported_numbers; i++) {
        free(reported_numbers[i].mod);
        free(reported_numbers[i].name);
    }
    nreported_numbers = 0;
}
void report_number_value(const char* mod, const char* name, double value) {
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

// An implementation registers itself where it is defined, with REGISTER right after its function,
// into a linker section, so adding an entry touches no shared line (GNU ld's __start_/__stop_).
extern const struct impl __start_smoke_impls[], __stop_smoke_impls[];

// A generated stub records the entry it names here before it fails, and a pass reads that mark
// rather than searching the error text for its phrase (#2282). A script's own error can quote the
// phrase, as File.read_text("../does not implement") does, and such an error is the script's own.
char missing_entry[160];          // the entry the current export call's stub named
char failed_missing_entry[160];   // the first entry a stub named whose failure this test reports
// Records the entry a generated stub names, and answers its label for the message the stub raises.
const char* mark_missing_entry(const char* label) {
    snprintf(missing_entry, sizeof missing_entry, "%s", label);
    return label;
}
// Whether the failure a pass just saw is a generated stub's own (#2282). The mark decides and the
// recorded text is deliberately not consulted: a mod's path-validation error quotes the phrase
// without calling a stub, so it stays that mod's error.
bool missing_entry_failure(const char* marked_entry, const char* error_text) {
    (void)error_text;
    return marked_entry[0] != 0;
}
// Keeps the first entry whose stub failed the running test, which is what run_all tallies.
void note_failed_missing_entry(const char* label) { if (!failed_missing_entry[0]) snprintf(failed_missing_entry, sizeof failed_missing_entry, "%s", label); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: only a generated stub's own failure calls this, and that failure ends the run, so no passing test reaches it; selftest.c proves the first-wins rule

// The scan GrugSpawnSquares.scan makes: z, then y, then x from the lowest, around the feet block.
uint64_t toy_scan(double radius) {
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
const struct mod_option* find_option(const char* mod, const char* key) {
    for (size_t i = 0; i < nmod_options; i++)
        if (!strcmp(mod_options[i].mod, mod) && !strcmp(mod_options[i].key, key)) return &mod_options[i];
    return NULL;
}

// Java's (int) cast of a double: NaN is 0 and a value out of range saturates.
int32_t java_int(double d) {
    if (d != d) return 0;
    if (d >= 2147483647.0) return 2147483647;
    if (d <= -2147483648.0) return (int32_t)-2147483647 - 1;
    return (int32_t)d;
}
// Java's (long) cast of a double, for the feet a toy scan floors: a coordinate like 1e300 is out
// of range, where the cast would be undefined behaviour in C, and Java saturates it (#1749's
// review). 2^63 is the first double above Long.MAX_VALUE, so the comparison is against it.
int64_t java_long(double d) {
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
long java_round(double d) {
    if (d == 0.49999999999999994) return 0;
    return java_long(floor(d + 0.5));
}
// GrugOverlay.characterEventIsChord: whether a typed character is a control chord, which a text
// field leaves to the screen instead of inserting. On Windows an AltGr press reports control and
// alt together and its character belongs to the layout, so it is not a chord (#1741, #2039).
bool character_event_is_chord(bool ctrl, bool alt) { return ctrl && !alt; }
bool is_whole(double d) { return isfinite(d) && d == floor(d); }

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
const char* cur_test_mod;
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
bool scan_radius_ok(const char* who, double radius) {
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
// The toy host roots no host entities, so a test that compares two counts (#3269) is STUBBED.
static union grug_value Test_count_rooted_entities(ARGS) { UNUSED; stubbed = true; return num(0); }
REGISTER("TestTickContext", "count_rooted_entities", Test_count_rooted_entities);
// Whether this loader calls a block's placed export when a player places the block (#1558). The toy
// host places a block item through the client's own right click in TestTickContext.use_block, which
// runs the block's placed export once the block and its block entity are in the world, as the
// loader's onBlockPlacedBy does.
static union grug_value Test_placed_supported(ARGS) { UNUSED; return boolean(true); }
REGISTER("Test", "placed_supported", Test_placed_supported);
// The operator status of the player the test runs as (operator-Test): the owner of a singleplayer world is
// an operator until set_operator takes that away, and the status is put back to true when a test starts.
bool operator_status = true;
static union grug_value hf_is_operator(ARGS) { UNUSED; return boolean(operator_status); }
REGISTER(NULL, "is_operator", hf_is_operator);
static union grug_value hf_set_operator(ARGS) { UNUSED; operator_status = a[0]._bool; return none(); }
REGISTER(NULL, "set_operator", hf_set_operator);
