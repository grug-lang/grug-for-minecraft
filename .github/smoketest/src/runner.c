#include "host.h"

#include "api_table.inc"

// Test only: resets the per-entry host call counts, so the block SMOKETEST_CALL_COUNTS prints at
// exit covers only the calls made after this one (#2487). A scenario calls it once its setup is
// done, because the setup (placing the machine, filling the chest, registering the nodes) differs
// by design and would otherwise dominate the tick it measures. A game host counts no calls, so
// there it does nothing. The reset entry's own thunk increment is zeroed by this memset too, which
// is correct: the reset itself is not part of any measured window.
static union grug_value TTC_reset_host_call_counts(ARGS) {
    UNUSED;
    memset(host_call_counts, 0, sizeof host_call_counts);
    // The benchmark mode's window starts here (#3104). An ordinary test calls this too, which only
    // starts a window the test never prints, because run_test resets the flag before its run.
    bench_window_started = true;
    bench_window_ticks = 0;
    bench_window_started_ms = monotonic_ms();
    return none();
}
REGISTER("TestTickContext", "reset_host_call_counts", TTC_reset_host_call_counts);

// =============================================================================================
// SECTION: Registry and contract
// =============================================================================================
// The registry: every entry of mod_api.json, and which of them have an implementation.
struct api_row { const char* cls; const char* name; host_fn stub; };
static const struct api_row api_rows[] = {API_ROWS};
#define NAPI (sizeof api_rows / sizeof api_rows[0])

// What each row registers behind its counted thunk: the implementation, or the stub that reports the
// entry missing. The thunk gen_api_table.py writes increments host_call_counts[row] and calls this,
// so every call the grug VM makes into an entry is counted, a call into a stub included (#2487).
static host_fn host_call_targets[NAPI];
static union grug_value host_call_target(size_t row, ARGS) { return host_call_targets[row](gst, a, g); }

#define impls __start_smoke_impls
#define NIMPL ((size_t)(__stop_smoke_impls - __start_smoke_impls))

static bool same(const char* a, const char* b) { return (a == NULL) == (b == NULL) && (!a || !strcmp(a, b)); }
static host_fn find_impl(const char* cls, const char* name) {
    for (size_t i = 0; i < NIMPL; i++)
        if (same(impls[i].cls, cls) && !strcmp(impls[i].name, name)) return impls[i].fn;
    return NULL;
}
static void show(const char* cls, const char* name) { printf("  %s%s%s\n", cls ? cls : "", cls ? "." : "", name); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode

// The host calls a run made, per entry, at exit (#2487): one CALLS line per entry that was called,
// sorted by descending count, then the total, so a script parses the block instead of reading prose.
// SMOKETEST_CALL_COUNTS turns it on, because the block is for a variant harness that runs one
// scenario per architecture and compares them by measured host calls per tick, per item moved and
// per slot scanned; an ordinary run prints nothing more. The tab-separated shape is:
//   CALLS<TAB><count><TAB><Class.name | name>
//   CALLS_TOTAL<TAB><n>
// The label is the one the contract prints (show above): a class names its method, a function alone
// stands for itself.
static void report_call_counts(void) {
    if (!getenv("SMOKETEST_CALL_COUNTS")) return;
    size_t order[NAPI];
    size_t n = 0;
    for (size_t i = 0; i < NAPI; i++) if (host_call_counts[i]) order[n++] = i;
    // Insertion sort: a few hundred rows at most, once per run, so its cost is not worth a qsort.
    for (size_t i = 1; i < n; i++)
        for (size_t j = i; j > 0 && host_call_counts[order[j]] > host_call_counts[order[j - 1]]; j--) {
            size_t t = order[j]; order[j] = order[j - 1]; order[j - 1] = t;
        }
    uint64_t total = 0;
    for (size_t k = 0; k < n; k++) {
        size_t i = order[k];
        total += host_call_counts[i];
        printf("CALLS\t%llu\t%s%s%s\n", (unsigned long long)host_call_counts[i],
               api_rows[i].cls ? api_rows[i].cls : "", api_rows[i].cls ? "." : "", api_rows[i].name);
    }
    printf("CALLS_TOTAL\t%llu\n", (unsigned long long)total);
}

// The contract check: an entry of mod_api.json with no implementation, and an implementation of
// an entry mod_api.json does not have (a typo, or a function that was removed).
static int contract(void) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    size_t implemented = 0, missing = 0, orphans = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t i = 0; i < NAPI; i++) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (find_impl(api_rows[i].cls, api_rows[i].name)) implemented++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        else missing++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    }
    for (size_t i = 0; i < NIMPL; i++) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        bool found = false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        for (size_t j = 0; j < NAPI && !found; j++) found = same(impls[i].cls, api_rows[j].cls) && !strcmp(impls[i].name, api_rows[j].name);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (!found) { if (!orphans++) puts("implemented but not in mod_api.json:"); show(impls[i].cls, impls[i].name); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    }
    size_t duplicates = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t i = 0; i < NIMPL; i++)  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        for (size_t j = i + 1; j < NIMPL; j++)  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            if (same(impls[i].cls, impls[j].cls) && !strcmp(impls[i].name, impls[j].name)) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
                if (!duplicates++) puts("implemented twice:");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
                show(impls[i].cls, impls[i].name);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            }
    if (duplicates) orphans += duplicates;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    if (missing) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        puts("in mod_api.json with no implementation:");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        for (size_t i = 0; i < NAPI; i++)  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            if (!find_impl(api_rows[i].cls, api_rows[i].name)) show(api_rows[i].cls, api_rows[i].name);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    }
    printf("contract: %zu entries, %zu implemented, %zu missing, %zu orphans\n", NAPI, implemented, missing, orphans);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    // 2 is a defect of the smoketest itself (a typo, a removed function, a duplicate), 1 only means
    // entries are still missing, which is progress to report and never a failure of the tool.
    return orphans ? 2 : missing ? 1 : 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --contract mode is entered from main's argv, which run.sh passes; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
}

// =============================================================================================
// SECTION: Runner (run_test, --all, main)
// =============================================================================================
// The mod's server root (#1836): one instance per mod, made from mods/<mod>/code/main-Server.grug.
// The runner makes the running test's root before the test's own init, runs the root's init, ticks
// it after the block entities on every tick the test keeps running, and destroys it with the test.
// The file exports neither or both of init and tick; a missing export is not an error, because a
// root with nothing to do is one the API allows.
static uint64_t server_init_fn, server_tick_fn, server_loot_fn, server_trades_fn, server_generate_fn;
static uint64_t server_crafted_fn, server_picked_up_fn, server_craft_result_fn;
static void* server_root;

// The loot entries and villager trades the server root adds (Server.chest_loot and
// Server.villager_trades), collected afresh each time a test asks.
struct offer { uint64_t item[2]; double count[2], damage[2], weight; };
static struct offer* offers;
static size_t noffers;
static struct offer stack_offer(uint64_t stack) {
    struct obj* st = get_obj(stack, K_ITEM_STACK);
    struct offer o = {{st->val._id, 0}, {st->y, 0}, {st->x, 0}, 0};
    return o;
}
static union grug_value TTC_generate_chunk(ARGS) {
    UNUSED;
    if (!server_root) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: the coverage mod ships a server file, so a root is always there
    union grug_value args[3] = {id(new_obj(K_LEVEL)), a[1], a[2]};
    call_contained(server_root, server_generate_fn, args, 3);
    return none();
}
REGISTER("TestTickContext", "generate_chunk", TTC_generate_chunk);
// The player takes a stack from a crafting result, or picks it up off the ground, which is what the
// root hears of as item_crafted and item_picked_up.
static union grug_value tell_root(const union grug_value a[], uint64_t fn) {
    if (!server_root) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: the coverage mod ships a server file, so a root is always there
    union grug_value args[2] = {a[1], a[2]};
    call_contained(server_root, fn, args, 2);
    return none();
}
static union grug_value TTC_craft_item(ARGS) { UNUSED; return tell_root(a, server_crafted_fn); }
REGISTER("TestTickContext", "craft_item", TTC_craft_item);
static union grug_value TTC_pick_up_item(ARGS) { UNUSED; return tell_root(a, server_picked_up_fn); }
REGISTER("TestTickContext", "pick_up_item", TTC_pick_up_item);
void root_craft_result(union grug_value ctx) {
    if (!server_root) return;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: the coverage mod ships a server file, so a root is always there
    char err[4096];
    call_export(server_root, server_craft_result_fn, &ctx, 1, err);
    if (err[0]) fail("%s", err);
}
static union grug_value CLC_add(ARGS) {
    UNUSED;
    offers = xrealloc(offers, (noffers + 1) * sizeof *offers);
    struct offer o = stack_offer(a[1]._id);
    o.count[0] = a[2]._number; o.count[1] = a[3]._number; o.weight = a[4]._number;
    offers[noffers++] = o;
    return none();
}
REGISTER("ChestLootContext", "add", CLC_add);
static union grug_value VTC_add_trade(ARGS) {
    UNUSED;
    offers = xrealloc(offers, (noffers + 1) * sizeof *offers);
    struct offer o = stack_offer(a[1]._id), sell = stack_offer(a[2]._id);
    o.item[1] = sell.item[0]; o.count[1] = sell.count[0]; o.damage[1] = sell.damage[0];
    offers[noffers++] = o;
    return none();
}
REGISTER("VillagerTradeContext", "add_trade", VTC_add_trade);
static union grug_value VTC_random_int(ARGS) { UNUSED; return num(floor(rnd_double() * a[1]._number)); }
REGISTER("VillagerTradeContext", "random_int", VTC_random_int);
static union grug_value VTC_random_float(ARGS) { UNUSED; return num(rnd_double()); }
REGISTER("VillagerTradeContext", "random_float", VTC_random_float);
static void ask_root(uint64_t fn, enum kind kind, union grug_value arg) {
    noffers = 0;
    if (!server_root) return;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: the coverage mod ships a server file, so a root is always there
    union grug_value args[2] = {id(new_obj(kind)), arg};
    call_contained(server_root, fn, args, 2);
}
static double loot_entry(const union grug_value a[], int field) {
    uint64_t item = get_obj(a[2]._id, K_ITEM) ? a[2]._id : 0;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: grug type-checks the Item argument
    const char* name = keep(xstrdup(objs[item - 1].str));
    ask_root(server_loot_fn, K_CHEST_LOOT, a[1]);
    for (size_t i = 0; i < noffers; i++)
        if (!strcmp(objs[offers[i].item[0] - 1].str, name)) return field == 2 ? offers[i].weight : offers[i].count[field];
    return 0;
}
static union grug_value TTC_chest_loot_min(ARGS) { UNUSED; return num(loot_entry(a, 0)); }
REGISTER("TestTickContext", "chest_loot_min", TTC_chest_loot_min);
static union grug_value TTC_chest_loot_max(ARGS) { UNUSED; return num(loot_entry(a, 1)); }
REGISTER("TestTickContext", "chest_loot_max", TTC_chest_loot_max);
static union grug_value TTC_chest_loot_weight(ARGS) { UNUSED; return num(loot_entry(a, 2)); }
REGISTER("TestTickContext", "chest_loot_weight", TTC_chest_loot_weight);
static union grug_value TTC_villager_trade_count(ARGS) {
    UNUSED;
    ask_root(server_trades_fn, K_VILLAGER_TRADES, a[1]);
    return num((double)noffers);
}
REGISTER("TestTickContext", "villager_trade_count", TTC_villager_trade_count);
static union grug_value trade_side(const union grug_value a[], int side) {
    ask_root(server_trades_fn, K_VILLAGER_TRADES, a[1]);
    size_t i = (size_t)a[2]._number;
    if (i >= noffers) return fail("TestTickContext: the mod offers no trade %g", a[2]._number);
    uint64_t st = new_obj(K_ITEM_STACK);
    objs[st - 1].val = id(offers[i].item[side]);
    objs[st - 1].x = offers[i].damage[side];
    objs[st - 1].y = offers[i].count[side];
    return id(st);
}
static union grug_value TTC_villager_trade_buy(ARGS) { UNUSED; return trade_side(a, 0); }
REGISTER("TestTickContext", "villager_trade_buy", TTC_villager_trade_buy);
static union grug_value TTC_villager_trade_sell(ARGS) { UNUSED; return trade_side(a, 1); }
REGISTER("TestTickContext", "villager_trade_sell", TTC_villager_trade_sell);

static uint64_t server_file_of(const char* mod) {
    for (size_t i = 0; i < G.f.len; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: a test runs one mod, which has one root, so the loop always returns from that file and never exits
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: every file the tree holds has a file_id and an entity type, so neither skip arm can be taken
        if (strcmp(fi->entity_type, "Server") || strcmp(fi->entity_name, "main")) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: a mod has one main-Server. The second arm, a Server file named something else, exists in no committed mod
        if (strcmp(fi->mod_name, mod)) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: a run of one mod's test scans only that mod's files, so no other mod's root is skipped
        return fi->file_id;
    }
    return UINT64_MAX;  // SMOKETEST_EXCL@2026-12-07T01:53Z: the coverage and ae2 mods both have a main-Server.grug, so no committed test runs under a mod without one
}
static double now_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1e3 + t.tv_nsec / 1e6;
}

static void on_runtime_error(void* data, struct grug_runtime_error* e) {
    (void)data;
    const char* text = "(no message)";
    if (e)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the runtime-error handler is only called with an error, so e is never NULL
        if (e->error_string) text = e->error_string;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug always fills error_string, so the fallback never stands
    snprintf(last_error, sizeof last_error, "%s", text);
    // Matching only the message, not the source line the error string carries, so an expectation
    // cannot pass on the test's own text.
    const char* msg = last_error;
    if (e)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the runtime-error handler is only called with an error, so e is never NULL
        if (e->error_message) msg = e->error_message;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every runtime error here carries a message, since the tests trigger script errors, so the fallback never stands
    snprintf(last_msg, sizeof last_msg, "%s", msg);
}

// The outcome of the last run_test, for the --all summary. quiet silences the per-test lines and
// the tests' own print calls.
static char fail_reason[4096];
static void report(const char* verdict, const char* label, const char* fmt, ...) __attribute__((format(printf, 3, 4)));
static void report(const char* verdict, const char* label, const char* fmt, ...) {
    char buf[4096];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(buf, sizeof buf, fmt, ap);
    va_end(ap);
    snprintf(fail_reason, sizeof fail_reason, "%s", buf);
    if (!quiet)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run never sets quiet, so a report is always printed
        printf("%s %s%s%s\n", verdict, label, buf[0] ? ": " : "", buf);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test passes, so the message is always empty and the separator never prints
}

// run_test's verdicts: a pass that called a stub is STUBBED, because it may have returned early or
// compared a capture with itself and says nothing about the behaviour under test.
enum { OUT_PASS = 0, OUT_FAIL = 1, OUT_STUBBED = 2 };
static const char* mod_of_file(uint64_t file_id) {
    for (size_t i = 0; i < G.f.len; i++)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: mod_of_file is only asked about a file id taken from G.f, so the loop always returns before its end
        if (G.f.ptr[i].file_id == file_id) return G.f.ptr[i].mod_name;
    return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: run_test is only ever handed a file id taken from G.f, so no committed test asks for the mod of any other file
}
// SMOKETEST_EXCL_START@2026-12-09T02:53Z: only the benchmark mode prints the row, and the coverage run runs tests, so no mods/coverage test reaches these helpers
// The number an environment variable the benchmark row divides by names, or 0 when it is unset.
// A scenario's item and slot counts are the invocation's, because only it knows what the scenario
// moved and scanned; the size is the file's own setup and comes through the context instead.
static double bench_env_number(const char* name) {
    const char* text = getenv(name);
    return text ? atof(text) : 0.0;
}

// One stable row for one benchmark run (#3104): the scenario, the size the file was built at, the
// ticks in its measured window, the host calls per tick and per unit of work, and the wall time.
// Tabs separate the fields and the row never wraps, so a harness parses it instead of reading prose.
static void print_benchmark_row(const char* path, long ticks, double wall_ms) {
    uint64_t total = 0;
    for (size_t i = 0; i < NAPI; i++) total += host_call_counts[i];
    double items = bench_env_number("SMOKETEST_BENCH_ITEMS");
    double slots = bench_env_number("SMOKETEST_BENCH_SLOTS");
    char per_item[32], per_slot[32];
    if (items > 0) snprintf(per_item, sizeof per_item, "%.2f", (double)total / items);
    else snprintf(per_item, sizeof per_item, "-");
    if (slots > 0) snprintf(per_slot, sizeof per_slot, "%.2f", (double)total / slots);
    else snprintf(per_slot, sizeof per_slot, "-");
    const char* scenario = strrchr(path, '/');
    scenario = scenario ? scenario + 1 : path;
    printf("BENCHMARK\tscenario=%s\tnodes=%.0f\tticks=%ld\tcalls_per_tick=%.2f\tcalls_per_item=%s"
           "\tcalls_per_slot=%s\twall_ms=%.2f\n",
           scenario, bench_size, ticks, (double)total / (double)ticks, per_item, per_slot, wall_ms);
}
// SMOKETEST_EXCL_STOP@2026-12-09T02:53Z

static int run_test(
        const char* label,
        uint64_t file_id,
        uint64_t tick_fn,
        uint64_t init_fn,
        double benchmark_size) {
    clear_bes();
    clear_stores();
    free_test_state();
    draws_clear(&frame_draws);
    // A capture taken before the test's first frame reads the empty frame, so it compares equal to
    // one taken after a frame that drew nothing.
    last_frame_draws = draws_hash(&frame_draws);
    clear_world();
    clear_entities();
    clear_primed();
    clear_mobs();
    clear_mod_files();
    clear_nbt();
    clear_guis();
    clear_scans();
    clear_world_overlays();
    clear_overlays();
    clear_reported_numbers();
    clear_missed_closes();
    note_test_mod(label);
    nblockdefs = 0;
    clear_item_defs();
    clear_orbs();
    max_ticks = 200;
    rnd_reset();
    rnd_unseeded = 0;
    memset(inv, 0, sizeof inv);
    time_offset = 0;
    day_time = 0;
    daylight_cycle = true;
    operator_status = true;
    bg_missing[0] = 0;
    failed_missing_entry[0] = 0;
    missing_entry[0] = 0;
    stubbed = false;
    settle_ticks = 0;
    stall_backlog = 0;
    cur_tick = 0;
    capture_requests = 0;
    test_elapsed_ms = 0;
    test_started_ms = monotonic_ms();
    bench_size = benchmark_size;
    bench_window_started = false;
    bench_window_ticks = 0;
    bench_window_started_ms = 0;
    free(expected_error);
    expected_error = NULL;
    void* entity = grug_create_entity(g_state, file_id);
    if (!entity) { report("FAIL", label, "could not create the entity"); return OUT_FAIL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test's script entity is created, so the entity-creation failure report cannot be taken
    make_overlays();
    // The test's own mod: its world overlays are entities for this test, and a configuration it
    // reads is its own. The feet start around the room, under the eye the origin is lifted from:
    // the origin is the eye plus three, and the eye sits the game's own 1.62 float above the feet
    // (GrugTestOrigin).
    cur_test_mod = mod_of_file(file_id);
    player_x = origin_x; player_y = origin_y - 3.0 - (double)1.62F; player_z = origin_z;
    player_yaw = 0.0; player_pitch = 0.0;
    player_sneaking = false;
    raining = false;
    nsounds = 0;
    nchat_sent = 0;
    player_shift = false;
    player_dimension = "overworld";
    int rc = 0;
    // The mod's server root is made after the store is cleared and before the test's own init, so a
    // test reads what its root wrote and the root starts from no rows. A root whose init raises
    // fails the test here; a file without init answers false with no error, which is allowed.
    server_root = NULL;
    achievements_reset();
    toy_recipes_reset();
    uint64_t server_file = server_file_of(cur_test_mod);
    if (server_file != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: the coverage mod's main-Server.grug exists, so this arm is taken for every committed test
        server_root = grug_create_entity(g_state, server_file);
        if (!server_root) { report("FAIL", label, "could not create the server instance"); rc = 1; }  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: every committed root's script entity is created, so this report cannot be taken
        else if (server_init_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: grug_get_on_fn_id answers an id for every mod_api.json export, so init is never UINT64_MAX
            last_error[0] = 0;
            if (!grug_call_export_fn(g_state, server_root, server_init_fn, NULL, 0) && last_error[0]) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: no committed root's init reports an error, so this branch is never taken
                // SMOKETEST_EXCL_START@2026-12-07T22:46Z: no committed root's init reports an error, so a passing run never takes this arm
                if (missing_entry[0]) note_failed_missing_entry(missing_entry);
                report("FAIL", label, "the server instance's init stopped: %s", last_error);
                rc = 1;
                // SMOKETEST_EXCL_STOP@2026-12-07T22:46Z
            }
        }
    }
    uint64_t ctx = new_obj(K_CTX);
    union grug_value arg = id(ctx);
    last_error[0] = 0;
    if (init_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: init_fn is one lookup for the mod's Test type, and 86 of the coverage mod's tests declare init, so the lookup is never UINT64_MAX
        uint64_t ictx = new_obj(K_CTX);
        union grug_value iarg = id(ictx);
        // A false with no error recorded is a file that has no init, which most tests do not.
        if (!grug_call_export_fn(g_state, entity, init_fn, &iarg, 1)) {
            if (last_error[0]) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a test whose init fails fails the run, so no passing test takes this arm
                // An init that needed a missing entry is tallied as --all's old text search tallied it:
                // no committed init fails, and grug refuses to call the four HUD entries from init, so
                // this arm is unobservable and the selftest covers the tally.
                if (missing_entry[0]) note_failed_missing_entry(missing_entry);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed init reports an error; runner_first_tick-Test was the only one that did, on TestInitContext.stall, which the host now implements, and a test asserting this path would itself be the failing init
                report("FAIL", label, "init stopped: %s", last_error);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed init reports an error; runner_first_tick-Test was the only one that did, on TestInitContext.stall, which the host now implements, and a test asserting this path would itself be the failing init
                rc = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed init reports an error; runner_first_tick-Test was the only one that did, on TestInitContext.stall, which the host now implements, and a test asserting this path would itself be the failing init
            }
        }
    }
    while (!rc) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test leaves the drain loop through one of its breaks, so the rc-true exit cannot be taken while the suite is green
        drain_stall_backlog();
        last_error[0] = 0;
        last_msg[0] = 0;
        contained_error[0] = 0;
        not_done_called = false;
        missing_entry[0] = 0;
        bool completed = grug_call_export_fn(g_state, entity, tick_fn, &arg, 1);
        // A tick that ran after the benchmark window was marked is one measured tick, and the tick
        // that stops the run did its work too, so it counts as well (#3104).
        if (completed && bench_window_started) bench_window_ticks++;
        // The test's expected error as found in the message this tick failed with. The lookup runs
        // for every tick, so its two edges are both covered: a tick that names an expected error
        // takes one, and a tick that names none takes the other. A completed tick reads an empty
        // message, which holds no expected error, so it is no match even though it is looked up
        // (#2371).
        char* hit = expected_error ? strstr(last_msg, expected_error) : NULL;
        // A tick that calls a missing entry itself (rather than inside a world or block entity
        // export, whose pass records it) is a missing-entry failure too, for run_all's tally.
        if (!completed) {
            if (missing_entry[0])  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug resolves every host call against mod_api.json at compile time, so a test cannot call an entry the host lacks
                note_failed_missing_entry(missing_entry);  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug resolves every host call against mod_api.json at compile time, so a test cannot call an entry the host lacks
        }
        if (completed) {
            if (!bg_missing[0]) { render_overlays(); mod_screen_render(); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a pass that recorded a background missing entry fails the run, so no passing test takes this arm
        }
        if (bg_missing[0]) { report("FAIL", label, "%s", bg_missing); rc = 1; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a test whose pass recorded a background missing entry fails the run, so no passing test reaches this report
        else if (hit) {
            // A failed tick whose message holds the error its test expected passes, or is STUBBED
            // when the model could not answer. Every committed test that fails its tick names the
            // error it expects and holds it, and every tick that completes takes the other edge of
            // this test, so the matched-error arm is counted rather than fenced (#2371).
            report(stubbed ? "STUBBED" : "PASS", label, "%s", "");
            break;
        } else if (!completed) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a tick that failed without its expected error fails the run, so no passing test takes this arm
            if (expected_error) report("FAIL", label, "expected an error containing '%s', but got: %s", expected_error, last_msg);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed tick fails with no expected error or with a message its expected text does not hold, since either report fails the run
            else report("FAIL", label, "%s", last_error[0] ? last_error : contained_error);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed tick fails with no expected error or with a message its expected text does not hold, since either report fails the run
            rc = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed tick fails with no expected error or with a message its expected text does not hold, since either report fails the run
        } else if (not_done_called) {
            // One runner tick is one frame. The overlay draws first, then the test's world moves,
            // and then the frame's chunk and render_frame passes record what the frame shows.
            draws_clear(&frame_draws);
            frame_recording = true;
            overlay_render_world();
            overlay_render_hud(screen_is_open);
            flow_pending();
            tick_bes();
            tick_item_entities();
            tick_primed();
            // The mod's server root ticks after the level's block entities, so a change a block
            // entity made this tick is visible to it, as the API promises.
            if (server_root && server_tick_fn != UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: the coverage and ae2 mods both have a root with a tick, so both halves are taken by the same test
                char root_err[sizeof last_msg];
                call_export(server_root, server_tick_fn, NULL, 0, root_err);
                if (root_err[0] && !bg_missing[0]) snprintf(bg_missing, sizeof bg_missing, "the server instance's tick stopped: %.3900s", root_err);  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: no committed root's tick raises an error, so a passing test never takes this arm
            }
            gui_tick();
            frame_pass();
            frame_recording = false;
            settle_after_tick();  // one tick is one frame, which is the work a settle count pictures
            long budget = (long)max_ticks * toy_game_speed;
            if (++cur_tick >= budget) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a committed test that ran out of ticks would fail the suite, so no committed test takes this arm
                report("FAIL", label, "exceeded %ld ticks (%d real-time ticks at speed %d)",  // SMOKETEST_EXCL@2026-12-08T02:41Z: only a test that exceeded its own budget reaches this report
                        budget, max_ticks, toy_game_speed);  // SMOKETEST_EXCL@2026-12-08T02:41Z: only a test that exceeded its own budget reaches this report
                rc = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: only a test that exceeded its own budget reaches this assignment
            }
            clock_tick();  // the day time follows Level.get_time's tick while its cycle is on
        } else {
            if (expected_error) { report("FAIL", label, "expected an error containing '%s', but it completed without one", expected_error); rc = 1; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed test that names an expected error raises it, so the completed-without-one report cannot be taken
            else report(stubbed ? "STUBBED" : "PASS", label, "%s", "");
            break;
        }
    }
    mod_screen_close_open();
    clear_world_overlays();
    grug_deinit_entity(g_state, entity);
    if (server_root) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T01:53Z: the coverage mod's root exists, so this arm is taken for every committed test
        grug_deinit_entity(g_state, server_root);
        server_root = NULL;
    }
    clear_overlays();
    if (rc) return OUT_FAIL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a passing test never sets rc, so OUT_FAIL is never returned
    return stubbed ? OUT_STUBBED : OUT_PASS;
}

// --all: run every test of the mods in `mods`, and print each failure with the first entry it
// needed that is missing, then the counts and a tally of the missing entries.
struct tally { char name[160]; int n; };
static int run_all(struct grug_files_slice files, uint64_t tick_fn, uint64_t init_fn) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    static struct tally tallies[512];  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    size_t ntally = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    int passed = 0, stubbed_n = 0, failed = 0, missing_failures = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    quiet = true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t i = 0; i < files.len; i++) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        const char* path = files.ptr[i].path;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (!strstr(path, "/tests/") || files.ptr[i].file_id == UINT64_MAX) continue;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        int outcome = run_test(path, files.ptr[i].file_id, tick_fn, init_fn, 0.0);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (outcome == OUT_PASS) { passed++; continue; }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (outcome == OUT_STUBBED) { stubbed_n++; continue; }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        failed++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        printf("FAIL %s: %.*s\n", path, (int)strcspn(fail_reason, "\n"), fail_reason);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        const char* m = failed_missing_entry;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (!m[0]) continue;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        missing_failures++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        size_t k = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        while (k < ntally && strcmp(tallies[k].name, m) != 0) k++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        if (k == ntally && ntally < 512) {  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            snprintf(tallies[ntally].name, sizeof tallies[ntally].name, "%s", m);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
            tallies[ntally++].n = 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        }
        if (k < ntally) tallies[k].n++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    }
    quiet = false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t i = 1; i < ntally; i++)  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
        for (size_t j = i; j > 0 && tallies[j].n > tallies[j - 1].n; j--) { struct tally t = tallies[j]; tallies[j] = tallies[j - 1]; tallies[j - 1] = t; }  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    for (size_t k = 0; k < ntally; k++) printf("  needs %s: %d tests\n", tallies[k].name, tallies[k].n);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    // passed ran its asserts; stubbed passed but called a graphics or capability stub (returned early
    // on an overlay flag, or compared a capture with itself), so it proves less than a pass.
    printf("smoketest --all: %d passed, %d stubbed, %d failed (%d on a missing entry), %d total\n", passed, stubbed_n, failed, missing_failures, passed + stubbed_n + failed);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
    return failed ? 1 : 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the --all mode is started by run.sh and CI directly; a mods/coverage test runs inside the host's test runner and cannot start it in that mode
}

int main(int argc, char** argv) {
    if (argc == 2  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run always passes a repository and test paths, so argc is never 2
        && !strcmp(argv[1], "--contract")) return contract();  // SMOKETEST_EXCL@2026-12-08T02:41Z: argc is never 2, so this argument check never runs
    if (argc < 3) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run always passes a repository and test paths, so argc is never below 3
        fprintf(stderr, "usage: smoketest --contract | smoketest <repo> --compile-only | smoketest <repo> --benchmark=<size> <file-Benchmark.grug> | smoketest <repo> <test.grug>...\n");  // SMOKETEST_EXCL@2026-12-08T02:41Z: the usage message is for a run with too few arguments, which run.sh never makes
        return 2;  // SMOKETEST_EXCL@2026-12-08T02:41Z: run.sh and CI always pass a repository and test paths, so argc is never below 3 and this exit never runs
    }
    char api_path[4096], mods_path[4096];
    snprintf(api_path, sizeof api_path, "%s/mod_api.json", argv[1]);
    snprintf(mods_path, sizeof mods_path, "%s/mods", argv[1]);
    // SMOKETEST_MODS points at another mods directory, to time a subset of the files.
    if (getenv("SMOKETEST_MODS")) snprintf(mods_path, sizeof mods_path, "%s", getenv("SMOKETEST_MODS"));  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run names every test on the command line, so SMOKETEST_MODS is unset
    g_mods_dir = mods_path;

    double t0 = now_ms();
    struct grug_init_settings s = grug_default_settings();
    s.mod_api_path = api_path; s.mod_api_path_len = strlen(api_path);
    s.mods_dir_path = mods_path; s.mods_dir_path_len = strlen(mods_path);
    // A non-null user_data: grug-rs reads a null first field as "no handler" (see adapter.c).
    s.runtime_error_handler.user_data = (void*)1;
    s.runtime_error_handler.handler_fn = on_runtime_error;
    s.poll_interval = 3600 * 1000;
    struct grug_error err;
    memset(&err, 0, sizeof err);
    g_state = grug_init(s, &err);
    if (!g_state) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug_init succeeds for every committed run, so g_state is never NULL
        fprintf(stderr, "grug_init: %s\n", err.error_string ? err.error_string : "failed");  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug_init never fails, so this report never runs
        return 2;  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug_init never fails, so this exit never runs
    }

    size_t implemented = 0;
    for (size_t i = 0; i < NAPI; i++) {
        host_fn f = find_impl(api_rows[i].cls, api_rows[i].name);
        implemented += f != NULL;
        if (!f) f = api_rows[i].stub;
        host_call_targets[i] = f;
        struct grug_error* e = api_rows[i].cls ? grug_register_host_method(g_state, api_rows[i].cls, api_rows[i].name, host_call_thunks[i])
                                               : grug_register_host_fn(g_state, api_rows[i].name, host_call_thunks[i]);
        if (e) { fprintf(stderr, "register %s: %s\n", api_rows[i].name, e->error_string); return 2; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every entry in mod_api.json registers without an error, which the contract step checks, so this report cannot be taken
    }
    struct grug_error* missing = grug_all_host_fns_registered(g_state);
    if (missing) { fprintf(stderr, "grug-rs: %s\n", missing->error_string); return 2; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug_all_host_fns_registered reports nothing missing, which the contract step checks, so this report cannot be taken
    double t1 = now_ms();

    struct grug_files_slice files = grug_compile_all_files(g_state, (struct grug_compile_settings){0});
    double t2 = now_ms();
    size_t bad = 0;
    for (size_t i = 0; i < files.len; i++) {
        if (files.ptr[i].file_id == UINT64_MAX) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed mod file compiles, which the compile-only step checks, so no file has UINT64_MAX
            bad++;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a mod file that fails to compile, which no committed mod does
            if (bad <= 5) fprintf(stderr, "compile error in %s: %s\n", files.ptr[i].path, files.ptr[i].error.error_string);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the report of that compile error
        }
    }
    printf("registered %zu entries (%zu implemented), init+register %.2f ms; compiled %zu files (%zu with errors) in %.2f ms\n",
           NAPI, implemented, t1 - t0, files.len, bad, t2 - t1);

    int rc = 0;
    if (!strcmp(argv[2], "--compile-only")) { grug_deinit(g_state); return bad ? 1 : 0; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run passes a test path as argv[2], and --compile-only is a separate invocation that writes no coverage
    // The game directory a File test writes under, so a run never touches the repository's mods.
    char game_dir[] = "/tmp/grug-smoketest-XXXXXX";
    if (!mkdtemp(game_dir)) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: /tmp is writable in every run
        fprintf(stderr, "smoketest: cannot make a temp game directory\n");  // SMOKETEST_EXCL@2026-12-08T02:41Z: mkdtemp under /tmp succeeds in every run here, and a test cannot make that path unwritable
        grug_deinit(g_state);  // SMOKETEST_EXCL@2026-12-08T02:41Z: mkdtemp under /tmp succeeds in every run here, and a test cannot make that path unwritable
        return 2;  // SMOKETEST_EXCL@2026-12-08T02:41Z: mkdtemp under /tmp succeeds in every run here, and a test cannot make that path unwritable
    }
    g_game_dir = xstrdup(game_dir);
    G.f = files;
    toy_files = &G.f;
    build_toy_items();
    build_toy_recipes();
    G.block_init = grug_get_on_fn_id(g_state, "Block", "init");
    block_use_fn = grug_get_on_fn_id(g_state, "Block", "use");
    block_break_speed_fn = grug_get_on_fn_id(g_state, "Block", "break_speed");
    block_gui_button_fn = grug_get_on_fn_id(g_state, "Block", "gui_button");
    item_use_fn = grug_get_on_fn_id(g_state, "Item", "use");
    item_gui_button_fn = grug_get_on_fn_id(g_state, "Item", "gui_button");
    item_gui_closed_fn = grug_get_on_fn_id(g_state, "Item", "gui_closed");
    item_entity_tick_fn = grug_get_on_fn_id(g_state, "Item", "entity_tick");
    block_primed_tick_fn = grug_get_on_fn_id(g_state, "Block", "primed_tick");
    block_primed_expired_fn = grug_get_on_fn_id(g_state, "Block", "primed_expired");
    item_entity_exploded_fn = grug_get_on_fn_id(g_state, "Item", "entity_exploded");
    block_placed_fn = grug_get_on_fn_id(g_state, "Block", "placed");
    block_can_place_fn = grug_get_on_fn_id(g_state, "Block", "can_place");
    block_break_fn = grug_get_on_fn_id(g_state, "Block", "on_break");
    block_harvest_fn = grug_get_on_fn_id(g_state, "Block", "harvest");
    block_exploded_fn = grug_get_on_fn_id(g_state, "Block", "exploded");
    block_projectile_hit_fn = grug_get_on_fn_id(g_state, "Block", "projectile_hit");
    block_dispensed_fn = grug_get_on_fn_id(g_state, "Block", "dispensed");
    item_hit_entity_fn = grug_get_on_fn_id(g_state, "Item", "hit_entity");
    item_init_fn = grug_get_on_fn_id(g_state, "Item", "init");
    item_icon_fn = grug_get_on_fn_id(g_state, "Item", "item_icon");
    item_tooltip_fn = grug_get_on_fn_id(g_state, "Item", "tooltip");
    block_shape_fn = grug_get_on_fn_id(g_state, "Block", "shape");
    block_display_tick_fn = grug_get_on_fn_id(g_state, "Block", "display_tick");
    G.be_init = grug_get_on_fn_id(g_state, "BlockEntity", "init");
    G.be_tick = grug_get_on_fn_id(g_state, "BlockEntity", "tick");
    be_render_fn = grug_get_on_fn_id(g_state, "BlockEntity", "render");
    be_frame_fn = grug_get_on_fn_id(g_state, "BlockEntity", "render_frame");
    be_bounds_fn = grug_get_on_fn_id(g_state, "BlockEntity", "render_bounds");
    be_inserted_fn = grug_get_on_fn_id(g_state, "BlockEntity", "item_inserted");
    be_extracted_fn = grug_get_on_fn_id(g_state, "BlockEntity", "item_extracted");
    be_output_taken_fn = grug_get_on_fn_id(g_state, "BlockEntity", "output_taken");
    be_neighbor_fn = grug_get_on_fn_id(g_state, "BlockEntity", "on_neighbor_change");
    G.be_extract_item = grug_get_on_fn_id(g_state, "BlockEntity", "extract_item");
    G.be_add_item = grug_get_on_fn_id(g_state, "BlockEntity", "add_item");
    G.be_offer_liquid = grug_get_on_fn_id(g_state, "BlockEntity", "offer_liquid");
    G.be_offer_liquid_here = grug_get_on_fn_id(g_state, "BlockEntity", "offer_liquid_here");
    G.be_take_liquid = grug_get_on_fn_id(g_state, "BlockEntity", "take_liquid");
    G.be_take_liquid_here = grug_get_on_fn_id(g_state, "BlockEntity", "take_liquid_here");
    G.be_get_liquid = grug_get_on_fn_id(g_state, "BlockEntity", "get_liquid");
    G.be_get_liquid_amount = grug_get_on_fn_id(g_state, "BlockEntity", "get_liquid_amount");
    G.be_get_liquid_capacity = grug_get_on_fn_id(g_state, "BlockEntity", "get_liquid_capacity");
    overlay_render_fn = grug_get_on_fn_id(g_state, "Overlay", "render");
    overlay_click_fn = grug_get_on_fn_id(g_state, "Overlay", "click");
    overlay_key_fn = grug_get_on_fn_id(g_state, "Overlay", "key");
    overlay_scroll_fn = grug_get_on_fn_id(g_state, "Overlay", "scroll");
    world_render_fn = grug_get_on_fn_id(g_state, "Overlay", "render_world");
    hud_render_fn = grug_get_on_fn_id(g_state, "Overlay", "render_hud");
    world_key_fn = grug_get_on_fn_id(g_state, "Overlay", "world_key");
    world_binding_fn = grug_get_on_fn_id(g_state, "Overlay", "world_binding");
    screen_init_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_init");
    screen_render_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_render");
    screen_click_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_click");
    screen_key_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_key");
    screen_scroll_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_scroll");
    screen_widget_changed_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_widget_changed");
    screen_list_row_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_list_row");
    screen_closed_fn = grug_get_on_fn_id(g_state, "Overlay", "screen_closed");
    uint64_t tick_fn = grug_get_on_fn_id(g_state, "Test", "tick");
    uint64_t init_fn = grug_get_on_fn_id(g_state, "Test", "init");
    server_init_fn = grug_get_on_fn_id(g_state, "Server", "init");
    server_loot_fn = grug_get_on_fn_id(g_state, "Server", "chest_loot");
    server_generate_fn = grug_get_on_fn_id(g_state, "Server", "generate_chunk");
    server_trades_fn = grug_get_on_fn_id(g_state, "Server", "villager_trades");
    server_tick_fn = grug_get_on_fn_id(g_state, "Server", "tick");
    server_crafted_fn = grug_get_on_fn_id(g_state, "Server", "item_crafted");
    server_picked_up_fn = grug_get_on_fn_id(g_state, "Server", "item_picked_up");
    server_craft_result_fn = grug_get_on_fn_id(g_state, "Server", "craft_result");
    if (!strcmp(argv[2], "--all")) { rc = run_all(files, tick_fn, init_fn); goto done; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: run.sh names every coverage test on the command line, so --all is never the third argument
    // Benchmark mode (#3104): smoketest <repo> --benchmark=<size> <file-Benchmark.grug> runs one
    // scenario, whose file marks its own setup, warmup and measured window, and prints one row
    // instead of a pass or a fail.
    // SMOKETEST_EXCL_START@2026-12-09T02:53Z: only run.sh's self-test starts this mode, since a mods/coverage test runs inside the host's test runner and cannot start the host
    if (!strncmp(argv[2], "--benchmark=", 12)) {
        if (argc != 4) {
            fprintf(stderr, "usage: smoketest <repo> --benchmark=<size> <file-Benchmark.grug>\n");
            rc = 2;
            goto done;
        }
        double size = atof(argv[2] + 12);
        size_t found = files.len;
        for (size_t j = 0; j < files.len; j++)
            if (!strcmp(files.ptr[j].path, argv[3])) found = j;
        if (found == files.len || files.ptr[found].file_id == UINT64_MAX) {
            printf("FAIL %s: not compiled\n", argv[3]);
            rc = 1;
            goto done;
        }
        uint64_t benchmark_tick_fn = grug_get_on_fn_id(g_state, "Benchmark", "tick");
        // quiet keeps the scenario's own print calls and run_test's per-test verdict out of the row's
        // output, which carries the measurement instead.
        quiet = true;
        int outcome = run_test(argv[3], files.ptr[found].file_id, benchmark_tick_fn, UINT64_MAX, size);
        quiet = false;
        if (outcome == OUT_FAIL) {
            printf("FAIL %s: %s\n", argv[3], fail_reason);
            rc = 1;
        } else if (!bench_window_started) {
            printf("FAIL %s: never marked a measured window with TestTickContext.reset_host_call_counts()\n", argv[3]);
            rc = 1;
        } else {
            print_benchmark_row(argv[3], bench_window_ticks, monotonic_ms() - bench_window_started_ms);
        }
        goto done;
    }
    // SMOKETEST_EXCL_STOP@2026-12-09T02:53Z
    int ran = 0;
    for (int i = 2; i < argc; i++) {
        size_t found = files.len;
        for (size_t j = 0; j < files.len; j++) if (!strcmp(files.ptr[j].path, argv[i])) found = j;
        if (found == files.len  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path the coverage run names is a compiled file, so the lookup never misses
            || files.ptr[found].file_id == UINT64_MAX) { printf("FAIL %s: not compiled\n", argv[i]); rc = 1; continue; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the coverage run finds is compiled, so none has UINT64_MAX
        double a = now_ms();
        rc |= run_test(argv[i], files.ptr[found].file_id, tick_fn, init_fn, 0.0) == OUT_FAIL;
        printf("  %s: %.3f ms\n", argv[i], now_ms() - a);
        ran++;
    }
    printf("ran %d tests, %s\n", ran, rc ? "FAILED" : "all passed");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run passes with rc 0, so the FAILED text is never printed
done:
    report_call_counts();
    clear_bes();
    free_test_state();
    clear_world();
    clear_entities();
    clear_primed();
    clear_mobs();
    clear_mod_files();
    clear_nbt();
    clear_guis();
    clear_overlays();
    free(bes); free(blockdefs);
    clear_scans();
    free(scans);
    clear_world_overlays();
    free(world); free(objs); free(arena); free(expected_error);
    free(light_field);
    for (int l = 0; l <= LIGHT_RADIUS; l++) free(light_bucket[l]);
    remove_game_dir();
    grug_deinit(g_state);
    return rc;
}
