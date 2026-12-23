#include "host.h"

// =============================================================================================
// SECTION: Objects and string arena
// =============================================================================================
struct obj* objs;
size_t nobjs, capobjs;

static void die_oom(void) { fputs("smoketest: out of memory\n", stderr); abort(); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can force an allocation failure
void* xrealloc(void* p, size_t n) { void* q = realloc(p, n); if (!q) die_oom(); return q; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the failing arm needs an allocation failure, which no test can force
void* xmalloc(size_t n) { void* q = malloc(n); if (!q) die_oom(); return q; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the failing arm needs an allocation failure, which no test can force
char* xstrdup(const char* s) { char* q = strdup(s); if (!q) die_oom(); return q; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the failing arm needs an allocation failure, which no test can force

uint64_t new_obj(enum kind kind) {
    if (nobjs == capobjs) {
        capobjs = capobjs ? capobjs * 2 : 256;
        objs = xrealloc(objs, capobjs * sizeof *objs);
    }
    memset(&objs[nobjs], 0, sizeof objs[nobjs]);
    objs[nobjs].kind = kind;
    return nobjs++ + 1;
}
struct obj* get_obj(uint64_t id, enum kind kind) {
    if (id < 1  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host made every grug handle, so an index is never below 1
        || id > nobjs) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host made every grug handle, so an index is never above nobjs
    return objs[id - 1].kind == kind ? &objs[id - 1] : NULL;
}

union grug_value num(double d) { union grug_value v; v._number = d; return v; }
// grug-rs compares a bool by all eight bytes of the union, so the seven bytes around _bool have to
// be zero as well: a leftover byte makes a true answer compare unequal to true (#1586).
union grug_value boolean(bool b) { union grug_value v; memset(&v, 0, sizeof v); v._bool = b; return v; }
union grug_value str(const char* s) { union grug_value v; v._string = s; return v; }
union grug_value id(uint64_t i) { union grug_value v; v._id = i; return v; }
union grug_value none(void) { union grug_value v; memset(&v, 0, sizeof v); return v; }

void* g_state;

union grug_value fail(const char* fmt, ...) {
    char buf[512];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(buf, sizeof buf, fmt, ap);
    va_end(ap);
    grug_set_runtime_error(g_state, buf);
    return none();
}

// The three coordinates of a call, floored and narrowed exactly as the Java host narrows a block
// position: (int) Math.floor(x). java_int answers NaN as 0, saturates both infinities, and saturates
// every value past the int ends, so no finite or non-finite double reads a different block in the two
// hosts (#1849). C's floor leaves a non-finite value unchanged and java_int converts it, which is the
// JDK's own cast.
void pos_arg(const union grug_value a[], long out[3]) {
    for (int i = 0; i < 3; i++) out[i] = java_int(floor(a[1 + i]._number));
}

// Strings handed to grug must outlive the call; a test's strings are freed with its arena.
char** arena;
static size_t narena, caparena;
const char* keep(char* s) {
    if (narena == caparena) {
        caparena = caparena ? caparena * 2 : 64;
        arena = xrealloc(arena, caparena * sizeof *arena);
    }
    return arena[narena++] = s;
}
void free_test_state(void) {
    for (size_t i = 0; i < narena; i++) free(arena[i]);
    narena = 0;
    clear_screens();
    nobjs = 0;
}
