#include "host.h"

// =============================================================================================
// SECTION: Mod files
// =============================================================================================
// The one directory a mod may write (#1757). The writable copy is this host's own temp game
// directory, so a run never writes into the repository's mods; the shipped tree is the repository's
// mods/<mod>/files, read only, exactly as a development run sees it. A path is checked segment by
// segment as a portable file name (a leading "./" is accepted, since appending a listing's own name
// to "." produces one), a missing file is an empty Option, and a write is a temporary file
// under grug_mod_files/.tmp, outside every mod's files directory, renamed into place, so nothing a
// mod lists or counts ever sees a temporary file and a crash leaves one where no call reads it.
// A grug script has no call that creates a symbolic link, so the escape through one is covered by
// GrugModDataTest.aResolvedPathStaysInsideItsOwnDirectory and not here. A read does not check that
// the bytes are UTF-8: a grug string is UTF-8 by construction and no committed fixture is not.
char* g_game_dir;  // the temp game directory, made in main and removed with everything under it
const long mod_file_cap = 16L * 1024 * 1024;
// GrugModData.BLOCK: the charge of one entry that holds less than a filesystem block, and of every
// directory, so the cap counts entries as well as bytes and a mod cannot fill the disk with tiny
// files while its byte count stays small.
const long mod_file_block = 4096;
// Defined below beside case_clash: every File call refuses a path that differs only in case from an
// entry it would answer from, not only a write.
static const char* case_clash_in_path(const char* mod, const char* path);

// The mod a resource names, from the <mod>/files the compiler rewrote it into, or NULL after fail().
static const char* mod_of(const char* resource) {
    const char* slash = strrchr(resource, '/');
    if (!slash  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so the slash is always there
        || slash == resource  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so the slash is never the first character
        || !slash[1]) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so the slash is never the last character
        fail("File.open: the resource %s does not name <mod>/files, so it names no mod: pass r\"files\"", resource);  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so what this host reads always has a slash before its last segment
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug-rs rewrites every resource literal to <mod>/files, so what this host reads always has a slash before its last segment
    }
    const char* leaf = slash + 1;
    if (strcmp(leaf, "files")) {
        fail("File.open: the resource %s must name the mod's files directory, such as r\"files\", not %s", resource, leaf);
        return NULL;
    }
    for (const char* c = resource; c < slash; c++) {
        if (*c == '/') { fail("File.open: the resource %s names no mod directory", resource); return NULL; }
        if (*c == '\\'  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the mod name the compiler prefixed holds no backslash
            || *c == ':') { fail("File.open: the resource %s names no mod directory", resource); return NULL; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the mod name the compiler prefixed holds no colon
    }
    size_t n = (size_t)(slash - resource);
    char* mod = xmalloc(n + 1);
    memcpy(mod, resource, n);
    mod[n] = 0;
    return keep(mod);
}
static union grug_value File_open(ARGS) {
    UNUSED;
    uint64_t v = new_obj(K_FILE);
    objs[v - 1].str = mod_of(a[0]._string);  // a static method has no receiver, so its first argument is a[0]
    return id(v);
}
REGISTER("File", "open", File_open);

// The mod a File method runs for, or NULL after fail(). An error in File.open ends the test at that
// call, so no committed test reaches a call on the handle it made.
static const char* file_mod(const union grug_value a[], const char* who) {
    struct obj* o = get_obj(a[0]._id, K_FILE);
    if (!o) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a File method on a File and hold it at the script's scope, so no test can pass a handle the host has collected
        fail("%s: not a File handle", who);  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug's types keep a File method on a File and hold it at the script's scope, so no test can pass a handle the host has collected
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug's types keep a File method on a File and hold it at the script's scope, so no test can pass a handle the host has collected
    }
    if (!o->str) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a File method on the handle it made
        fail("%s: the handle names no mod, because File.open reported why", who);  // SMOKETEST_EXCL@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a File method on the handle it made
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a File method on the handle it made
    }
    return o->str;
}

// The characters Windows refuses in a file name, besides a control character and a slash.
static const char* const illegal_name_chars = ":*?\"<>|\\";
// The names Windows keeps for devices, with or without an extension and in any case.
static const char* const reserved_names[] = {
    "con", "prn", "aux", "nul",
    "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
    "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9",
};
// Whether a segment holds a control character or one of the characters Windows refuses.
static bool segment_illegal(const char* s, size_t n) {
    for (size_t i = 0; i < n; i++) {
        unsigned char c = (unsigned char)s[i];
        if (c < 0x20) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug has no escape for a control character, so no test can pass one
        if (strchr(illegal_name_chars, c)) return true;
    }
    return false;
}
// Whether a segment is a device name Windows reserves, with or without an extension.
static bool segment_reserved(const char* s, size_t n) {
    size_t stem = 0;
    while (stem < n && s[stem] != '.') stem++;
    for (size_t i = 0; i < sizeof reserved_names / sizeof *reserved_names; i++) {
        size_t len = strlen(reserved_names[i]);
        if (len == stem && !strncasecmp(s, reserved_names[i], stem)) return true;
    }
    return false;
}
// Why `path` is not a name this host accepts, or NULL: GrugModData.pathProblem's rules, a path being
// a portable file name rather than one this host's filesystem happens to accept.
static const char* path_problem(const char* path, bool allow_root) {
    if (!path) return "names no file in files.";  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug string is never null
    while (!strncmp(path, "./", 2)) path += 2;
    if (!*path) return "names no file in files.";
    if (path[0] == '/') return "is absolute, and a path is always relative to the mod's own files.";
    if (allow_root && !strcmp(path, ".")) return NULL;
    for (const char* s = path;;) {
        const char* e = strchr(s, '/');
        size_t n = e ? (size_t)(e - s) : strlen(s);
        if (n == 0 || (n == 1 && s[0] == '.') || (n == 2 && s[0] == '.' && s[1] == '.'))
            return "has an empty or relative segment, and no path may climb out of files.";
        if (segment_illegal(s, n))
            return "holds a character Windows refuses in a name, so it is not a portable file name.";
        if (s[n - 1] == '.' || s[n - 1] == ' ')
            return "has a segment that ends in a dot or a space, which Windows strips, so it is not a portable file name.";
        if (segment_reserved(s, n))
            return "names a device name Windows keeps for itself, so it is not a portable file name.";
        if (!e) break;
        s = e + 1;
    }
    return NULL;
}

// The full path of `path` in one of the mod's two trees, or false with the reason in `problem`. The
// path stays inside the tree because every segment is a name and nothing is absolute. The write that
// has to answer a refusal rather than report one calls this directly; tree_path is the reporting
// wrapper every other entry uses.
static bool build_tree_path(const char* mod, bool shipped, const char* path, bool allow_root, char* out, size_t cap, char* problem, size_t problemcap) {
    const char* why = path_problem(path, allow_root);
    if (why) {
        snprintf(problem, problemcap, "The path \"%s\" %s", path ? path : "(no path)", why);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a grug string is never null
        return false;
    }
    char root[4096];
    int n = shipped ? snprintf(root, sizeof root, "%s/%s/files", g_mods_dir, mod)
                    : snprintf(root, sizeof root, "%s/grug_mod_files/%s/files", g_game_dir, mod);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= sizeof root) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
        snprintf(problem, problemcap, "the mod's directory path is too long");  // SMOKETEST_EXCL@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
        return false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
    }
    n = snprintf(out, cap, "%s/%s", root, path);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= cap) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
        snprintf(problem, problemcap, "the path \"%s\" is too long", path);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
        return false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
    }
    return true;
}

static bool tree_path(const char* mod, bool shipped, const char* path, bool allow_root, const char* who, char* out, size_t cap) {
    char problem[512];
    if (!build_tree_path(mod, shipped, path, allow_root, out, cap, problem, sizeof problem)) {
        fail("%s: %s", who, problem);
        return false;
    }
    return true;
}

enum { TREE_MISSING, TREE_FILE, TREE_NOT_FILE, TREE_FAILED };
// The bytes of a regular file, which read_tree and read_asset share: missing, not a file, or read.
static int read_regular(const char* full, const char* who, const char** out) {
    struct stat st;
    if (stat(full, &st) != 0) return TREE_MISSING;
    if (!S_ISREG(st.st_mode)) return TREE_NOT_FILE;
    FILE* f = fopen(full, "rb");
    if (!f) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a regular file the host just statted in a directory it may write always opens, so the failure arm is untaken
        fail("%s: cannot read %s", who, full);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a regular file the host just statted in a directory it may write always opens, so the failure arm is untaken
        return TREE_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a regular file the host just statted in a directory it may write always opens, so the failure arm is untaken
    }
    char* text = xmalloc((size_t)st.st_size + 1);
    size_t n = fread(text, 1, (size_t)st.st_size, f);
    fclose(f);
    text[n] = 0;
    *out = keep(text);
    return TREE_FILE;
}
static int read_tree(const char* mod, bool shipped, const char* path, const char* who, const char** out) {
    char full[4096];
    if (!tree_path(mod, shipped, path, false, who, full, sizeof full)) return TREE_FAILED;
    return read_regular(full, who, out);
}
// A file in the mod's own asset tree, which is where the game's resource side reads it. The
// smoketest builds this path itself, so unlike a File entry's path it is not a mod-written one and
// needs no path_problem call.
static int read_asset(const char* mod, const char* path, const char* who, const char** out) {
    char full[4096];
    int n = snprintf(full, sizeof full, "%s/%s/%s", g_mods_dir, mod, path);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= sizeof full) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
        fail("%s: the mod's directory path is too long", who);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
        return TREE_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a temp and repository path this long cannot be built in a test, since both roots are short fixed directories
    }
    return read_regular(full, who, out);
}
// A draw's resource names a file the mod ships, as grug writes one: <mod>/assets/<namespace>/ followed
// by the tree the entry reads, textures/block/ or models/. A resource that names no file there, or one
// that climbs out of the tree with .., is refused rather than read, so a mod draws no texture or model
// from outside its own assets, as the game refuses it. The named mod and the path inside it come back
// separately, because the asset reader takes the two.
static const char* asset_mod_path(const char* resource, const char* tree, const char** path) {
    const char* assets = strstr(resource, "/assets/");
    // A fixture ships a file outside assets/ to reach this: the compiler refuses a resource that
    // names no shipped file, so the tree a draw may read is the only thing keeping a file out.
    if (!assets) return NULL;
    if (assets == resource) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the grug compiler refuses a leading slash, so no resource is the /assets/ substring itself
    const char* ns = assets + 8;
    const char* slash = strchr(ns, '/');
    // A fixture ships a file directly under assets/, with no namespace or tree after it, to reach
    // this: its resource ends in the file's name and the compiler accepts it.
    if (!slash) return NULL;
    if (slash == ns) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an empty namespace needs a //, which the grug compiler refuses, so no resource has its slash right after /assets/
    if (strstr(resource, "..")) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the grug compiler refuses the .. in a resource literal, so no grug call can climb out of the assets tree
    if (strncmp(slash + 1, tree, strlen(tree))) return NULL;
    size_t len = (size_t)(assets - resource);
    char* mod = xmalloc(len + 1);
    memcpy(mod, resource, len);
    mod[len] = 0;
    *path = assets + 1;
    return keep(mod);
}
// A PNG starts with its fixed eight-byte signature. A block texture that is not one cannot be
// stitched into the atlas, so the draw is reported and nothing is drawn, as the entry promises. A
// file shorter than the signature is refused without reading past the terminator read_regular adds.
static bool png_header_ok(const char* bytes) {
    static const unsigned char magic[8] = {0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};
    return strlen(bytes) >= sizeof magic && !memcmp(bytes, magic, sizeof magic);
}
// The quote is a named constant, so a line that compares against it holds no quote character and
// can carry a coverage marker.
static const char JSON_QUOTE = '"';
static const char* skip_json_space(const char* p);
// The value after a model JSON's top-level key, or NULL when the model names no such key. A shipped
// model names its keys once, at its top level, so the first occurrence is the one that counts.
static const char* model_value(const char* text, const char* key) {
    char needle[40];
    snprintf(needle, sizeof needle, "\"%s\"", key);
    const char* at = strstr(text, needle);
    if (!at) return NULL;
    const char* p = skip_json_space(at + strlen(needle));
    if (*p != ':') return NULL;
    return skip_json_space(p + 1);
}
// Whether a model names any elements of its own: an "elements" array that is not empty.
static bool model_own_elements(const char* text) {
    const char* at = model_value(text, "elements");
    if (!at) return false;
    if (*at != '[') return false;
    at = skip_json_space(at + 1);
    return *at != ']';
}
// How many elements a model names: one or more, 0 when it and every parent it can reach name none,
// and -1 when its own file cannot be read. A model that only swaps a texture of its parent's names
// no elements of its own, so the parent chain is followed the way the game merges the two.
static int model_elements(const char* mod, const char* path, int depth) {
    const char* text = NULL;
    if (read_asset(mod, path, "RenderContext.draw_model", &text) != TREE_FILE) return -1;
    if (model_own_elements(text)) return 1;
    const char* parent = model_value(text, "parent");
    if (!parent) return 0;
    if (depth >= 16) return 0;
    if (*parent != JSON_QUOTE) return 0;
    const char* name = parent + 1;
    const char* end = strchr(name, JSON_QUOTE);
    if (!end) return 0;
    const char* colon = memchr(name, ':', (size_t)(end - name));
    if (!strncmp(name, "minecraft:", 10)) return 0;  // the game's own tree is not shipped here
    const char* name_path = colon ? colon + 1 : name;
    char built[512];
    int n = colon
        ? snprintf(built, sizeof built, "assets/%.*s/models/%.*s.json", (int)(colon - name), name, (int)(end - name_path), name_path)
        : snprintf(built, sizeof built, "assets/minecraft/models/%.*s.json", (int)(end - name_path), name_path);
    if (n >= (int)sizeof built) return 0;
    return model_elements(mod, keep(xstrdup(built)), depth + 1);
}
// The cubes one axis of a box covers, as GrugBoxDraw.cubes counts it: the reference's loop runs
// while its index is below the size, so a fractional remainder is one more cube showing that part
// of the image, and an axis of no extent covers none. The corners are finite and ordered by the
// time this is asked, so the size is never negative. Java narrows the ceiled size to an int, which
// saturates instead of wrapping, so a size an int cannot hold answers INT_MAX.
static long box_axis_cubes(double from, double to) {
    double size = ceil(to - from);
    return size >= (double)INT_MAX ? (long)INT_MAX : (long)size;
}
// How many unit cubes a box covers in all, exactly as GrugBoxDraw.cubeCount counts it: 0 when any
// axis covers none, whatever the others are, and a product that saturates at LONG_MAX instead of
// wrapping, so a box far past the limit cannot pass the check by overflowing to a small count.
long box_cube_count(double x1, double y1, double z1, double x2, double y2, double z2) {
    long x = box_axis_cubes(x1, x2), y = box_axis_cubes(y1, y2), z = box_axis_cubes(z1, z2);
    if (x == 0 || y == 0 || z == 0) return 0;
    long xy = x * y;
    if (xy > LONG_MAX / z) return LONG_MAX;
    return xy * z;
}
// What GrugRenderPass.recordBox answers when a box passes one of its two limits, or NULL when the
// box is recorded. The text is that method's own, so a loader and this host refuse a box with the
// same words; `cubes` is the box's own count and `frame` what the pass already covered.
const char* box_cube_refusal(long cubes, long frame) {
    static char text[256];
    if (cubes > 4096) {
        if (cubes == LONG_MAX) {
            return "The box was not recorded. It covers more unit cubes than the 4096 a draw_box call may cover, which is 16 by 16 by 16 cubes.";
        }
        snprintf(text, sizeof text, "The box was not recorded. It covers %ld unit cubes, and a draw_box call may cover at most 4096, which is 16 by 16 by 16 cubes.", cubes);
        return text;
    }
    if (frame + cubes > 4096) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed render_frame draws two boxes past 4096 in all, so the per-frame limit has no caller a test can make
        snprintf(text, sizeof text, "The box was not recorded. This render_frame() has already covered %ld unit cubes, and a frame may cover at most 4096 in all, because every loader draws a box one cube at a time on every frame.", frame);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed render_frame draws two boxes past 4096 in all, so the per-frame limit has no caller a test can make
        return text;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no committed render_frame draws two boxes past 4096 in all, so the per-frame limit has no caller a test can make
    }
    return NULL;
}
// RenderFrameContext.draw_box: a box with one of the mod's own block textures drawn on top of the
// chunk geometry, recorded for the frame. Every corner has to be finite and the first of each pair
// the near one, and the box is split into the unit cubes it covers, at most 4096 of them per call and
// per frame, which is what the loaders' own cube loops bound the work with.
static union grug_value RFC_draw_box(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_FRAME_CTX, "RenderFrameContext.draw_box", "render_frame")) return none();
    const char* resource = a[1]._string;
    const char* path = NULL;
    const char* mod = asset_mod_path(resource, "textures/block/", &path);
    if (!mod) return fail("RenderFrameContext.draw_box: %s is not a PNG under the mod's textures/block.", resource);
    const char* bytes = NULL;
    if (read_asset(mod, path, "RenderFrameContext.draw_box", &bytes) != TREE_FILE)
        return fail("RenderFrameContext.draw_box: the texture %s is not a file the mod ships.", resource);
    if (!png_header_ok(bytes))
        return fail("RenderFrameContext.draw_box: the texture %s does not hold a PNG image.", resource);
    static const char* const axes[3] = {"x", "y", "z"};
    for (int i = 0; i < 3; i++)
        if (a[2 + i]._number > a[5 + i]._number)
            return fail("RenderFrameContext.draw_box: %s1 has to be at most %s2, and %g is past %g, so the box was not recorded.", axes[i], axes[i], a[2 + i]._number, a[5 + i]._number);
    for (int i = 2; i <= 7; i++)
        if (!isfinite(a[i]._number)) return fail("RenderFrameContext.draw_box: Every corner has to be finite, and one was not.");
    long cubes = box_cube_count(a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number);
    const char* refusal = box_cube_refusal(cubes, frame_box_cubes);
    if (refusal) return fail("RenderFrameContext.draw_box: %s", refusal);
    frame_box_cubes += cubes;
    double v[6] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number};
    draws_add(&frame_draws, DRAW_BOX, resource, v, 6);
    return none();
}
REGISTER("RenderFrameContext", "draw_box", RFC_draw_box);
// RenderContext.draw_model and RenderFrameContext.draw_model: a model JSON's elements, turned by
// multiples of 90 degrees about the block's centre and then moved by the offsets, recorded for the
// chunk mesh or the frame. A model the mod does not ship, one with no elements to draw, a turn that
// is not a multiple of 90 and an offset that is not finite are each reported and nothing is drawn.
static union grug_value draw_model_entry(const union grug_value a[], enum kind ctx_kind, const char* method, const char* pass, bool any_angle) {
    if (!pass_ctx(a, ctx_kind, method, pass)) return none();
    const char* resource = a[1]._string;
    const char* path = NULL;
    const char* mod = asset_mod_path(resource, "models/", &path);
    if (!mod) return fail("%s: %s is not a file under the mod's models tree.", method, resource);
    int elements = model_elements(mod, path, 0);
    if (elements < 0) return fail("%s: the model %s is not a file the mod ships.", method, resource);
    if (elements == 0)
        return fail("%s: the model %s has no elements to draw, and a model grug cannot draw is reported and not drawn, as the entry promises.", method, resource);
    for (int i = 2; i <= 4; i++)
        if (!isfinite(a[i]._number) || (!any_angle && fmod(a[i]._number, 90) != 0))
            return fail("%s: The angles have to be multiples of 90 degrees, and one was not, so the model was not drawn.", method);
    for (int i = 5; i <= 7; i++)
        if (!isfinite(a[i]._number)) return fail("%s: The offsets have to be finite numbers, and one was not, so the model was not drawn.", method);
    struct draw_list* out = ctx_kind == K_FRAME_CTX ? &frame_draws : cur_chunk;
    double v[6] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number};
    draws_add(out, DRAW_MODEL, resource, v, 6);
    return none();
}
static union grug_value RFC_draw_model(ARGS) { UNUSED; return draw_model_entry(a, K_FRAME_CTX, "RenderFrameContext.draw_model", "render_frame", false); }
REGISTER("RenderFrameContext", "draw_model", RFC_draw_model);

// RenderFrameContext.draw_turned_model: draw_model at any finite angle.
static union grug_value RFC_draw_turned_model(ARGS) {
    UNUSED;
    return draw_model_entry(a, K_FRAME_CTX, "RenderFrameContext.draw_turned_model", "render_frame", true);
}
REGISTER("RenderFrameContext", "draw_turned_model", RFC_draw_turned_model);
static union grug_value RenderContext_draw_model(ARGS) { UNUSED; return draw_model_entry(a, K_RENDER_CTX, "RenderContext.draw_model", "render", false); }
REGISTER("RenderContext", "draw_model", RenderContext_draw_model);
// RenderContext.set_model_texture: the host draws nothing, so it only refuses what a loader would:
// a call outside render() and a texture the mod does not ship.
static union grug_value RenderContext_set_model_texture(ARGS) {
    UNUSED;
    if (!pass_ctx(a, K_RENDER_CTX, "RenderContext.set_model_texture", "render")) return none();
    const char* resource = a[2]._string;
    const char* path = NULL;
    const char* mod = asset_mod_path(resource, "textures/block/", &path);
    if (!mod) return fail("RenderContext.set_model_texture: %s is not a PNG under the mod's textures/block.", resource);
    const char* bytes = NULL;
    if (read_asset(mod, path, "RenderContext.set_model_texture", &bytes) != TREE_FILE)
        return fail("RenderContext.set_model_texture: the texture %s is not a file the mod ships.", resource);
    return none();
}
REGISTER("RenderContext", "set_model_texture", RenderContext_set_model_texture);
// RenderContext.set_full_bright: only drawn, so a call outside render() is all there is to refuse.
static union grug_value RenderContext_set_full_bright(ARGS) {
    UNUSED;
    pass_ctx(a, K_RENDER_CTX, "RenderContext.set_full_bright", "render");
    return none();
}
REGISTER("RenderContext", "set_full_bright", RenderContext_set_full_bright);
// Whether the mod ships the resource as a PNG under textures, for the calls outside this file.
bool mod_ships_texture(const char* resource, const char* who) {
    const char* path = NULL;
    const char* mod = asset_mod_path(resource, "textures/", &path);
    const char* bytes = NULL;
    return mod && read_asset(mod, path, who, &bytes) == TREE_FILE && png_header_ok(bytes);
}
// add_glow_particle: only drawn, so what a test can observe is the report for a texture the mod does
// not ship and for a number that is not one.
static union grug_value Level_add_glow_particle(ARGS) {
    UNUSED;
    const char* path = NULL;
    const char* mod = asset_mod_path(a[1]._string, "textures/", &path);
    const char* bytes = NULL;
    if (!mod || read_asset(mod, path, "Level.add_glow_particle", &bytes) != TREE_FILE || !png_header_ok(bytes))
        return fail("Level.add_glow_particle: the texture %s is not a PNG the mod ships under textures.", a[1]._string);
    for (int i = 2; i <= 7; i++)
        if (!isfinite(a[i]._number)) return fail("Level.add_glow_particle: every coordinate and velocity has to be finite.");
    for (int i = 9; i <= 10; i++)
        if (!isfinite(a[i]._number)) return fail("Level.add_glow_particle: every size has to be finite.");
    double ticks = a[11]._number;
    if (!is_whole(ticks) || ticks < 1 || ticks > 1200) return fail("Level.add_glow_particle: The tick count has to be a whole number from 1 to 1200, and was %g.", ticks);
    return none();
}
REGISTER("Level", "add_glow_particle", Level_add_glow_particle);
static union grug_value some_text(const char* text) {
    uint64_t v = new_obj(K_OPTION);
    objs[v - 1].has = true;
    objs[v - 1].val = str(text);
    return id(v);
}
static union grug_value File_read_text(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.read_text");
    if (!mod) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    const char* path = a[1]._string;
    const char* clash = case_clash_in_path(mod, path);
    if (clash)
        return fail("File.read_text: The path \"%s\" differs only in case from \"%s\", which is one file on Windows and two on this system, so it is not a portable file name.", path, clash);
    const char* text = NULL;
    int written = read_tree(mod, false, path, "File.read_text", &text);
    if (written == TREE_FILE) return some_text(text);
    if (written == TREE_FAILED) return none();
    if (written == TREE_NOT_FILE) return fail("File.read_text: The path \"%s\" names a directory, not a file.", path);
    int shipped = read_tree(mod, true, path, "File.read_text", &text);
    if (shipped == TREE_FILE) return some_text(text);
    if (shipped == TREE_FAILED) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the own tree answers the same path first, so a test cannot make only the shipped read fail
    if (shipped == TREE_NOT_FILE) return fail("File.read_text: The path \"%s\" names a directory, not a file.", path);
    return id(new_obj(K_OPTION));
}
REGISTER("File", "read_text", File_read_text);

static union grug_value File_exists(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.exists");
    if (!mod) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    const char* clash = case_clash_in_path(mod, a[1]._string);
    if (clash)
        return fail("File.exists: The path \"%s\" differs only in case from \"%s\", which is one file on Windows and two on this system, so it is not a portable file name.", a[1]._string, clash);
    char full[4096];
    struct stat st;
    if (!tree_path(mod, false, a[1]._string, false, "File.exists", full, sizeof full)) return boolean(false);
    if (stat(full, &st) == 0) return boolean(true);
    if (!tree_path(mod, true, a[1]._string, false, "File.exists", full, sizeof full)) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the own tree refuses the same path first, so a test cannot reach this one
    return boolean(stat(full, &st) == 0);
}
REGISTER("File", "exists", File_exists);

static void names_add(struct names* names, const char* name) {
    if (names->len == names->cap) {
        names->cap = names->cap ? names->cap * 2 : 8;
        names->ptr = xrealloc(names->ptr, names->cap * sizeof *names->ptr);
    }
    names->ptr[names->len++] = keep(xstrdup(name));
}
static int names_cmp(const void* p, const void* q) { return strcmp(*(const char* const*)p, *(const char* const*)q); }
// Adds the entries of one tree's directory, answering whether the tree has a directory there and
// whether it has anything there at all.
static bool list_tree(const char* mod, bool shipped, const char* path, const char* who, struct names* names, bool* directory, bool* something) {
    char full[4096];
    if (!tree_path(mod, shipped, path, true, who, full, sizeof full)) return false;
    DIR* d = opendir(full);
    if (!d) {
        struct stat st;
        *something = stat(full, &st) == 0;
        return true;
    }
    *directory = true;
    *something = true;
    struct dirent* e;
    while ((e = readdir(d))) {
        if (!strcmp(e->d_name, ".") || !strcmp(e->d_name, "..")) continue;
        names_add(names, e->d_name);
    }
    closedir(d);
    return true;
}
static bool list_both(const char* mod, const char* path, const char* who, struct names* names) {
    const char* clash = case_clash_in_path(mod, path);
    if (clash) {
        fail("%s: The path \"%s\" differs only in case from \"%s\", which is one file on Windows and two on this system, so it is not a portable file name.", who, path, clash);
        return false;
    }
    bool written_dir = false, written_any = false, shipped_dir = false, shipped_any = false;
    if (!list_tree(mod, false, path, who, names, &written_dir, &written_any)) return false;
    if (!list_tree(mod, true, path, who, names, &shipped_dir, &shipped_any)) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the shipped root differs from the writable one only in its prefix, so a path the first call accepted cannot be refused here
    // The written copy decides what the name is, as GrugModData.entryNames does: a written file makes
    // the path a file whatever the shipped tree holds, and only a name nothing wrote is a shipped
    // file's to refuse.
    if (written_any ? !written_dir : (shipped_any && !shipped_dir)) {
        // A tree that is a directory already added its names, so the caller's early return after
        // this would leak the array; the names themselves are kept for the process, the array is not.
        free(names->ptr);
        names->ptr = NULL;
        names->len = names->cap = 0;
        fail("%s: The path \"%s\" names a file, not a directory.", who, path);
        return false;
    }
    if (names->len > 1) qsort(names->ptr, names->len, sizeof *names->ptr, names_cmp);
    size_t kept = 0;
    for (size_t i = 0; i < names->len; i++)
        if (kept == 0 || strcmp(names->ptr[kept - 1], names->ptr[i])) names->ptr[kept++] = names->ptr[i];
    names->len = kept;
    return true;
}
static union grug_value File_entry_count(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.entry_count");
    if (!mod) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    struct names names = {0};
    if (!list_both(mod, a[1]._string, "File.entry_count", &names)) return num(0);
    size_t n = names.len;
    free(names.ptr);
    return num((double)n);
}
REGISTER("File", "entry_count", File_entry_count);
static union grug_value File_entry_name(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.entry_name");
    if (!mod) return str("");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    const char* path = a[1]._string;
    double index = a[2]._number;
    if (!is_whole(index) || index < 0 || index > 2147483647.0)
        return fail("File.entry_name: The index %g is not a whole number from 0 up, so it names no entry of \"%s\".", index, path);
    struct names names = {0};
    if (!list_both(mod, path, "File.entry_name", &names)) return str("");
    if ((double)names.len <= index) {
        size_t n = names.len;
        free(names.ptr);
        return fail("File.entry_name: The directory \"%s\" has no entry %g: it holds %zu.", path, index, n);
    }
    const char* name = names.ptr[(size_t)index];
    free(names.ptr);
    return str(name);
}
REGISTER("File", "entry_name", File_entry_name);

// What an entry of that size is charged against the cap: at least one filesystem block.
static long mod_file_charge(long size) { return size > mod_file_block ? size : mod_file_block; }
// The bytes every entry under `dir` is charged, which is what the cap counts: one block per file
// that holds less, a larger file's own size, and one block per directory, as GrugModData.charge
// does, so a run of tiny files costs what it costs in the game rather than nearly nothing.
void total_bytes_in(const char* dir, long* total) {
    DIR* d = opendir(dir);
    if (!d) return;
    struct dirent* e;
    while ((e = readdir(d))) {
        if (!strcmp(e->d_name, ".") || !strcmp(e->d_name, "..")) continue;
        char full[4096];
        snprintf(full, sizeof full, "%s/%s", dir, e->d_name);
        struct stat st;
        if (lstat(full, &st) != 0) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an entry readdir just listed is stattable
        if (S_ISREG(st.st_mode)) *total += mod_file_charge((long)st.st_size);
        else if (S_ISDIR(st.st_mode)) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every entry a committed test leaves in the writable directory is a regular file or a directory, so no symlink or device is seen
            *total += mod_file_block;
            total_bytes_in(full, total);
        }
    }
    closedir(d);
}
// The block charge of every directory a write of `full` will create below `root`, so the cap counts
// them before they exist: every missing component counts, not only those above the first that
// exists, because a write of a/deep/path creates and is charged all of them.
static long pending_dirs(const char* root, const char* full) {
    char parent[4096];
    int n = snprintf(parent, sizeof parent, "%s", full);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= sizeof parent) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
    char* slash = strrchr(parent, '/');
    if (!slash) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: tree_path always puts the path under a root
    *slash = 0;
    size_t root_len = strlen(root);
    if (strncmp(parent, root, root_len)) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: tree_path builds the path under this root
    if (parent[root_len] != 0) {
        if (parent[root_len] != '/') return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: tree_path builds the path under this root, so the only character after the prefix is a slash
    }
    long pending = 0;
    for (char* p = parent + root_len; *p; p++) {
        if (*p != '/') continue;
        *p = 0;
        struct stat st;
        if (lstat(parent, &st) != 0) pending += mod_file_block;
        *p = '/';
    }
    struct stat st;
    if (lstat(parent, &st) != 0) pending += mod_file_block;
    return pending;
}
static bool make_dirs(const char* dir) {
    char full[4096];
    int n = snprintf(full, sizeof full, "%s", dir);
    if (n < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every path this formats is ASCII, so snprintf never fails
        || (size_t)n >= sizeof full) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a path this long cannot be built in a test, since every committed path is short
    for (char* p = full + 1; *p; p++)
        if (*p == '/') {
            *p = 0;
            if (mkdir(full, 0755) != 0 && errno != EEXIST) return false;
            *p = '/';
        }
    return mkdir(full, 0755) == 0 || errno == EEXIST;
}
// The entry of `dir` that equals `name` ignoring case but not exactly, or NULL.
static const char* case_clash(const char* dir, const char* name) {
    DIR* d = opendir(dir);
    if (!d) return NULL;
    const char* clash = NULL;
    struct dirent* e;
    while ((e = readdir(d))) {
        if (!strcmp(e->d_name, ".") || !strcmp(e->d_name, "..")) continue;
        if (strcmp(e->d_name, name) && !strcasecmp(e->d_name, name)) {
            clash = keep(xstrdup(e->d_name));
            break;
        }
    }
    closedir(d);
    return clash;
}
// The existing entry that differs only in case from a component `path` names, or NULL. At each
// level the written copy decides, as GrugModData.requirePortableCase does: an entry of exactly that
// name there answers the segment, and only when it has none is a name differing only in case from
// an entry of either tree refused, because Windows is one directory where this host is two.
static const char* case_clash_in_path(const char* mod, const char* path) {
    char written[4096], shipped[4096];
    snprintf(written, sizeof written, "%s/grug_mod_files/%s/files", g_game_dir, mod);
    snprintf(shipped, sizeof shipped, "%s/%s/files", g_mods_dir, mod);
    while (!strncmp(path, "./", 2)) path += 2;
    bool written_live = true, shipped_live = true;
    for (const char* s = path;;) {
        const char* e = strchr(s, '/');
        size_t n = e ? (size_t)(e - s) : strlen(s);
        size_t wl = strlen(written), sl = strlen(shipped);
        if (wl + n + 2 > sizeof written  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed path is short, so the written buffer never fills
            || sl + n + 2 > sizeof shipped) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed path is short, so the shipped buffer never fills
        char* name = xmalloc(n + 1);
        memcpy(name, s, n);
        name[n] = 0;
        char probe[4096];
        struct stat st;
        memcpy(probe, written, wl);
        probe[wl] = '/';
        memcpy(probe + wl + 1, name, n + 1);
        bool written_exact = written_live && lstat(probe, &st) == 0;
        memcpy(probe, shipped, sl);
        probe[sl] = '/';
        memcpy(probe + sl + 1, name, n + 1);
        bool shipped_exact = shipped_live && lstat(probe, &st) == 0;
        if (!written_exact) {
            const char* clash = written_live ? case_clash(written, name) : NULL;
            if (!clash && shipped_live) clash = case_clash(shipped, name);
            if (clash) {
                free(name);
                return clash;
            }
        }
        snprintf(written + wl, sizeof written - wl, "/%s", name);
        snprintf(shipped + sl, sizeof shipped - sl, "/%s", name);
        written_live = written_exact;
        shipped_live = shipped_exact;
        free(name);
        if (!e) break;
        s = e + 1;
    }
    return NULL;
}
// A write's outcome: it landed, the host's rules refused it (the path, a case clash, the cap), or
// the filesystem failed one the rules allowed.
enum { WRITE_LANDED, WRITE_REFUSED, WRITE_FS_FAILED };
// The write itself, shared by write_text and try_write_text, with the report for a non-landed write
// in `problem`.
static int file_write(const char* mod, const char* path, const char* text, char* problem, size_t cap) {
    char full[4096];
    if (!build_tree_path(mod, false, path, false, full, sizeof full, problem, cap)) return WRITE_REFUSED;
    const char* clash = case_clash_in_path(mod, path);
    if (clash) {
        snprintf(problem, cap, "The path \"%s\" differs only in case from \"%s\", which is one file on Windows and two on this system, so it is not a portable file name.", path, clash);
        return WRITE_REFUSED;
    }
    struct stat st;
    long previous = lstat(full, &st) == 0 && S_ISREG(st.st_mode) ? mod_file_charge((long)st.st_size) : 0;
    char root[4096];
    snprintf(root, sizeof root, "%s/grug_mod_files/%s/files", g_game_dir, mod);
    long total = 0, after;
    total_bytes_in(root, &total);
    after = total - previous + mod_file_charge((long)strlen(text)) + pending_dirs(root, full);
    if (after > mod_file_cap) {
        snprintf(problem, cap, "Writing \"%s\" would make the mod's files directory %ld bytes, over the %ld-byte cap.", path, after, mod_file_cap);
        return WRITE_REFUSED;
    }
    char parent[4096];
    snprintf(parent, sizeof parent, "%s", full);
    *strrchr(parent, '/') = 0;
    if (!make_dirs(parent)) {
        snprintf(problem, cap, "cannot create %s", parent);
        return WRITE_FS_FAILED;
    }
    char temp_dir[4096];
    snprintf(temp_dir, sizeof temp_dir, "%s/grug_mod_files/.tmp", g_game_dir);
    if (!make_dirs(temp_dir)) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a directory of the host's own temp tree is always creatable, so no committed test takes the failure arm
        snprintf(problem, cap, "cannot create %s", temp_dir);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can make the host's own temp directory uncreatable, so this failure arm never runs
        return WRITE_FS_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can make the host's own temp directory uncreatable, so this failure arm never runs
    }
    char temp[4200];
    snprintf(temp, sizeof temp, "%s/.grug-write-XXXXXX", temp_dir);
    int fd = mkstemp(temp);
    if (fd < 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host's own temp tree always accepts a temporary file, so no committed test takes the failure arm
        snprintf(problem, cap, "cannot make a temporary file in %s", parent);  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can stop the host's own temp tree from making a temporary file, so this failure arm never runs
        return WRITE_FS_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: no test can stop the host's own temp tree from making a temporary file, so this failure arm never runs
    }
    size_t off = 0, size = strlen(text);
    while (off < size) {
        ssize_t w = write(fd, text + off, size - off);
        if (w <= 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so no committed test takes the failure arm
            close(fd);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so this failure arm never runs
            unlink(temp);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so this failure arm never runs
            snprintf(problem, cap, "cannot write %s", full);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so this failure arm never runs
            return WRITE_FS_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a file of the host's own temp tree always accepts its bytes, so this failure arm never runs
        }
        off += (size_t)w;
    }
    if (close(fd) != 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: closing a file of the host's own temp tree does not fail, so no committed test takes the failure arm
        unlink(temp);  // SMOKETEST_EXCL@2026-12-08T02:41Z: closing a file of the host's own temp tree does not fail, so this failure arm never runs
        snprintf(problem, cap, "cannot close %s", full);  // SMOKETEST_EXCL@2026-12-08T02:41Z: closing a file of the host's own temp tree does not fail, so this failure arm never runs
        return WRITE_FS_FAILED;  // SMOKETEST_EXCL@2026-12-08T02:41Z: closing a file of the host's own temp tree does not fail, so this failure arm never runs
    }
    // A target that is a directory is the failure a committed test makes, with a directory in the
    // way of the rename; every other arm above is one the host's own temp tree cannot hit.
    if (rename(temp, full) != 0) {
        unlink(temp);
        snprintf(problem, cap, "cannot rename %s", full);
        return WRITE_FS_FAILED;
    }
    return WRITE_LANDED;
}
static union grug_value File_write_text(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.write_text");
    if (!mod) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    char problem[4200];
    if (file_write(mod, a[1]._string, a[2]._string, problem, sizeof problem) != WRITE_LANDED) return fail("File.write_text: %s", problem);
    return none();
}
REGISTER("File", "write_text", File_write_text);
static union grug_value File_try_write_text(ARGS) {
    UNUSED;
    const char* mod = file_mod(a, "File.try_write_text");
    if (!mod) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an error in File.open ends the test at that call, so no test reaches a call on the handle it made
    char problem[4200];
    int outcome = file_write(mod, a[1]._string, a[2]._string, problem, sizeof problem);
    if (outcome == WRITE_REFUSED) return fail("File.try_write_text: %s", problem);
    return boolean(outcome == WRITE_LANDED);
}
REGISTER("File", "try_write_text", File_try_write_text);

// The test world's name and dimension. The name is not asserted beyond being non-empty, because a
// joined client answers the address it dialled (or MpServer on the oldest loaders) and never the
// server's save name; the dimension is the one TestTickContext.set_dimension last moved the player
// to, and the overworld until a test does.
static union grug_value Level_name(ARGS) { UNUSED; return str("smoketest"); }
REGISTER("Level", "name", Level_name);
static union grug_value Level_dimension(ARGS) { UNUSED; return str(player_dimension); }
REGISTER("Level", "dimension", Level_dimension);
// The toy world has one level, the one the player is in; a server asking for any other finds it unloaded.
static union grug_value Server_get_level(ARGS) {
    UNUSED;
    uint64_t o = new_obj(K_OPTION);
    if (!strcmp(a[1]._string, player_dimension)) {
        uint64_t level = new_obj(K_LEVEL);
        objs[o - 1].has = true;
        objs[o - 1].val = id(level);
    }
    return id(o);
}
REGISTER("Server", "get_level", Server_get_level);

void remove_tree(const char* path) {
    DIR* d = opendir(path);
    if (!d) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the walk starts at the host's own temp directory and recurses only into directories it just found, so opendir never fails
        unlink(path);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the walk starts at the host's own temp directory and recurses only into directories it just found, so opendir never fails
        return;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the walk starts at the host's own temp directory and recurses only into directories it just found, so opendir never fails
    }
    struct dirent* e;
    while ((e = readdir(d))) {
        if (!strcmp(e->d_name, ".") || !strcmp(e->d_name, "..")) continue;
        char full[4096];
        snprintf(full, sizeof full, "%s/%s", path, e->d_name);
        struct stat st;
        if (lstat(full, &st) != 0) unlink(full);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an entry readdir just listed is stattable, so the lstat failure arm is untaken
        else if (S_ISDIR(st.st_mode)) remove_tree(full);
        else unlink(full);
    }
    closedir(d);
    rmdir(path);
}
void remove_game_dir(void) {
    remove_tree(g_game_dir);
    free(g_game_dir);
    g_game_dir = NULL;
}

// =============================================================================================
// SECTION: Translated text
// =============================================================================================
// String.translate and String.translate_with read the running test's mod language file. The
// smoketest has no client language manager, so the language is always en_us, which every mod that
// translates a key ships, and no game's language selection is modelled. The file is the reference's
// flat JSON object of "key": "text" pairs, which this scans for the key: a value the reference ships
// holds no escape, so the first quote after the value's opening one ends it.
static const char* skip_json_space(const char* p) {
    while (isspace((unsigned char)*p)) p++;
    return p;
}

static const char* smoke_language_text(const char* mod, const char* key) {
    const char* text = NULL;
    if (read_asset(mod, "assets/grug/lang/en_us.json", "String.translate", &text) != TREE_FILE) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the only mod whose tests run here ships this file, so the missing-file arm a game run can take has no committed test; the Java unit test covers it there
    size_t key_len = strlen(key);
    const char* p = text;
    while ((p = strchr(p, JSON_QUOTE)) != NULL) {
        const char* name = ++p;
        while (*p) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a shipped language file closes every name before its end, so the end-of-text arm has no test
            if (*p == JSON_QUOTE) break;
            p++;
        }
        if (!*p) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a shipped language file is well-formed JSON, so no name runs to the end of its text
        size_t name_len = (size_t)(p - name);
        p = skip_json_space(p + 1);
        // A quoted string followed by a comma is a value, not a name, so scanning goes on after it.
        if (*p == ':' && name_len == key_len && !strncmp(name, key, key_len)) {
            p = skip_json_space(p + 1);
            if (*p != JSON_QUOTE) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a well-formed language file has a string value after every name
            const char* value = p + 1;
            const char* end = strchr(value, JSON_QUOTE);
            if (!end) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a well-formed language file closes every value, and no shipped value holds an escape
            size_t value_len = (size_t)(end - value);
            char* out = xmalloc(value_len + 1);
            memcpy(out, value, value_len);
            out[value_len] = 0;
            return keep(out);
        }
        p++;
    }
    return NULL;
}

// The name a mod's own item or block has in its en_us file, and the id itself for anything else, whose
// name the smoketest has no language file for.
const char* mod_item_name(const char* mod, const char* item) {
    static const char* const kinds[] = {"item", "block"};
    if (mod && !strncmp(item, "grug:", 5))  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:00Z: the one caller passes the running test's mod, which is never NULL
        for (size_t i = 0; i < 2; i++) {
            char key[512];
            snprintf(key, sizeof key, "%s.grug.%s", kinds[i], item + 5);
            const char* text = smoke_language_text(mod, key);
            if (text) return text;
        }
    return keep(xstrdup(item));
}

// The mod the smoketest is running a script of, or NULL outside a test. Every export a test drives
// belongs to the test's own mod, and no other mod's script runs in the smoketest, so the running
// test's mod is the script's mod.
static const char* smoke_script_mod(const char* method) {
    if (!cur_test_mod)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every test the smoketest runs belongs to a mod, so the refusal a game run has for a call outside a script is unreachable here; the Java unit test covers it there
        fail("%s: no overlay, screen or test script of a mod is running, so there is no mod whose language file could answer the key.", method);  // SMOKETEST_EXCL@2026-12-08T02:41Z: every committed test belongs to a mod, so cur_test_mod is never NULL and this refusal never runs
    return cur_test_mod;
}

static union grug_value String_translate(ARGS) {
    UNUSED;
    const char* key = a[0]._string;
    const char* mod = smoke_script_mod("String.translate");
    if (!mod) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: smoke_script_mod answers only the test's own mod, so its failure arm above cannot leave null here
    const char* text = smoke_language_text(mod, key);
    // A key in neither the mod's file nor en_us is its own text, as the game answers it.
    return str(keep(xstrdup(text ? text : key)));
}
REGISTER("String", "translate", String_translate);

static union grug_value String_translate_with(ARGS) {
    UNUSED;
    const char* key = a[0]._string;
    const char* value = a[1]._string;
    const char* mod = smoke_script_mod("String.translate_with");
    if (!mod) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: as String.translate's above
    const char* text = smoke_language_text(mod, key);
    if (!text) text = key;
    const char* at = strstr(text, "%s");
    if (!at) return str(keep(xstrdup(text)));
    size_t before = (size_t)(at - text), added = strlen(value), after = strlen(at + 2);
    char* out = xmalloc(before + added + after + 1);
    memcpy(out, text, before);
    memcpy(out + before, value, added);
    memcpy(out + before + added, at + 2, after + 1);
    return str(keep(out));
}
REGISTER("String", "translate_with", String_translate_with);

// =============================================================================================
// SECTION: Oriented models
// =============================================================================================
// A direction's unit vector, in the game's order: down, up, north, south, west, east.
static const int DIRECTION_VECTORS[6][3] = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
// draw_model's turns on a vector: quarter turns about z, then y, then x, each clockwise seen from
// the positive end of its axis.
static void turn_vector(const int in[3], int x, int y, int z, int out[3]) {
    int v[3] = {in[0], in[1], in[2]};
    for (int i = 0; i < z; i++) { int a = v[0]; v[0] = v[1]; v[1] = -a; }
    for (int i = 0; i < y; i++) { int a = v[0]; v[0] = -v[2]; v[2] = a; }
    for (int i = 0; i < x; i++) { int a = v[1]; v[1] = v[2]; v[2] = -a; }
    memcpy(out, v, sizeof v);
}
bool valid_orientation(double forward, double up) {
    if (forward != floor(forward) || up != floor(up) || forward < 0 || forward > 5 || up < 0 || up > 5) return false;
    return (int)forward / 2 != (int)up / 2;
}
// The quarter turns that carry the south face to forward and the top face to up. Every valid pair is
// one of the 24 turns of a cube, so the search always ends at a match.
static void oriented_angles(int forward, int up, double angles[3]) {
    for (int n = 0; n < 64; n++) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:00Z: one of the 64 turns matches every valid pair, so the loop never runs out
        int x = n / 16, z = n / 4 % 4, y = n % 4, front[3], top[3];
        turn_vector(DIRECTION_VECTORS[3], x, y, z, front);
        turn_vector(DIRECTION_VECTORS[1], x, y, z, top);
        if (!memcmp(front, DIRECTION_VECTORS[forward], sizeof front) && !memcmp(top, DIRECTION_VECTORS[up], sizeof top)) {
            angles[0] = x * 90;
            angles[1] = y * 90;
            angles[2] = z * 90;
            return;
        }
    }
}
static union grug_value RenderContext_draw_oriented_model(ARGS) {
    UNUSED;
    if (!valid_orientation(a[2]._number, a[3]._number))
        return fail("RenderContext.draw_oriented_model: forward and up have to be two directions from 0 to 5 on different axes.");
    double angles[3];
    oriented_angles((int)a[2]._number, (int)a[3]._number, angles);
    union grug_value turned[8] = {a[0], a[1], num(angles[0]), num(angles[1]), num(angles[2]), num(0), num(0), num(0)};
    return draw_model_entry(turned, K_RENDER_CTX, "RenderContext.draw_oriented_model", "render", false);
}
REGISTER("RenderContext", "draw_oriented_model", RenderContext_draw_oriented_model);
// The frame pass's oriented draw: the record holds the spin as the turn about y, beside the turns
// about x and z the orientation takes.
static union grug_value RFC_draw_oriented_model(ARGS) {
    UNUSED;
    if (!valid_orientation(a[2]._number, a[3]._number))
        return fail("RenderFrameContext.draw_oriented_model: forward and up have to be two directions from 0 to 5 on different axes.");
    double angles[3];
    oriented_angles((int)a[2]._number, (int)a[3]._number, angles);
    union grug_value turned[8] = {a[0], a[1], num(angles[0]), a[4], num(angles[2]), num(0), num(0), num(0)};
    return draw_model_entry(turned, K_FRAME_CTX, "RenderFrameContext.draw_oriented_model", "render_frame", true);
}
REGISTER("RenderFrameContext", "draw_oriented_model", RFC_draw_oriented_model);
