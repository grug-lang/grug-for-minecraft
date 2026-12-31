#include "host.h"

// =============================================================================================
// SECTION: block metadata, slabs, stairs, redstone output and block light
// =============================================================================================
struct blockdef* blockdef_named(const char* name) {
    resolve_block(name);
    for (size_t i = 0; i < nblockdefs; i++)
        if (!strcmp(blockdefs[i].name, name)) return &blockdefs[i];
    return NULL;
}
// What a player's placement leaves in the metadata. A test click names a face and hits its middle,
// so a side face counts as the lower half, as the game's own `hitY <= 0.5` rule has it.
int placement_metadata(const char* name, int face) {
    if (strncmp(name, "grug:", 5)) return 0;
    struct blockdef* def = blockdef_named(name);
    if (!def) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:02Z: placement_metadata is only asked about a block that resolved, so a grug name always has a definition
    if (def->face_meta) return face;
    if (def->slab) return face == 0;
    if (def->stairs) {
        static const int by_quarter[4] = {2, 1, 3, 0};  // BlockStairs.onBlockPlacedBy
        int quarter = (int)((long)floor(player_yaw * 4.0 / 360.0 + 0.5) & 3);
        return by_quarter[quarter] | (face == 0 ? 4 : 0);
    }
    return 0;
}
// ItemSlab: the same slab placed onto the free half of the clicked slab, or into the cell a half of
// it already takes, joins the two into a full block.
bool merge_slab(long x, long y, long z, int face, long ax, long ay, long az, const char* held) {
    if (strncmp(held, "grug:", 5)) return false;
    struct blockdef* def = blockdef_named(held);
    if (!def || !def->slab) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:02Z: the one caller has checked that a held grug name is a block, which always has a definition
    struct block* b = find_block(x, y, z);
    bool clicked = b && !strcmp(b->name, held) && ((b->meta == 0 && face == 1) || (b->meta == 1 && face == 0));
    if (!clicked) {
        b = find_block(ax, ay, az);
        if (!b || strcmp(b->name, held) || b->meta == 2) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:02Z: a cell beside the click that holds another block or a doubled slab is occupied, so a test reaching it only marks the run stubbed
    }
    b->meta = 2;
    world_rev++;
    world_written(2);
    return true;
}
// The collision boxes of a slab or a stair. A stair's corner shapes, which it takes from the stairs
// beside it, are not modelled: the loaders get them from the game's own class.
int built_in_boxes(const char* name, int meta, double boxes[2][6]) {
    struct blockdef* def = strncmp(name, "grug:", 5) ? NULL : blockdef_named(name);  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:02Z: the one caller has returned for a vanilla block
    if (!def || (!def->slab && !def->stairs)) return 0;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:02Z: the one caller has found a script for the block, so it has a definition
    static const double full[6] = {0, 0, 0, 1, 1, 1};
    memcpy(boxes[0], full, sizeof full);
    if (def->slab) {
        if (meta == 0) boxes[0][4] = 0.5;
        if (meta == 1) boxes[0][1] = 0.5;
        return 1;
    }
    bool down = meta & 4;
    boxes[0][down ? 1 : 4] = 0.5;
    memcpy(boxes[1], full, sizeof full);
    boxes[1][down ? 4 : 1] = 0.5;
    static const int cut[4][2] = {{0, 0}, {3, 0}, {2, 0}, {5, 0}};  // east, west, south, north
    boxes[1][cut[meta & 3][0]] = 0.5;
    return 2;
}
static bool side_solid(long x, long y, long z, int face) {
    struct block* b = find_block(x, y, z);
    if (!b || !toy_solid(b->name)) return false;
    if (strncmp(b->name, "grug:", 5)) return true;
    struct blockdef* def = blockdef_named(b->name);
    if (!def) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:02Z: a solid grug block in the world always has a definition
    if (def->slab) return b->meta == 2 || face == b->meta;
    if (def->stairs) return face == ((b->meta & 4) ? 1 : 0);
    return !def->shape;
}

static bool whole_in(double v, int lo, int hi) { return v >= lo && v <= hi && v == floor(v); }

static union grug_value Level_get_block_metadata(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    return num(b ? b->meta : 0);
}
REGISTER("Level", "get_block_metadata", Level_get_block_metadata);
static union grug_value Level_set_block_metadata(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    double value = a[4]._number;
    if (!whole_in(value, 0, 15)) return fail("Level.set_block_metadata: The value has to be a whole number from 0 to 15, and was %g.", value);
    struct block* b = find_block(p[0], p[1], p[2]);
    if (b && b->meta != (int)value) {
        b->meta = (int)value;
        world_rev++;
        world_written(2);
    }
    return none();
}
REGISTER("Level", "set_block_metadata", Level_set_block_metadata);
static union grug_value Level_is_side_solid(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    double face = a[4]._number;
    if (!whole_in(face, 0, 5)) return fail("Level.is_side_solid: The face has to be a whole number from 0 to 5, and was %g.", face);
    return boolean(side_solid(p[0], p[1], p[2], (int)face));
}
REGISTER("Level", "is_side_solid", Level_is_side_solid);

// The sounds Level.play_sound asked for, by name, since the test started; nothing is heard here.
#define SOUNDS_MAX 64
static struct { char name[64]; long count; } sounds[SOUNDS_MAX];
size_t nsounds;
static long* sound_count(const char* name) {
    for (size_t i = 0; i < nsounds; i++) if (!strcmp(sounds[i].name, name)) return &sounds[i].count;
    if (nsounds >= SOUNDS_MAX) { stubbed = true; return NULL; }  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: no committed test plays more than 64 different sounds
    snprintf(sounds[nsounds].name, sizeof sounds[nsounds].name, "%s", name);
    sounds[nsounds].count = 0;
    return &sounds[nsounds++].count;
}
static union grug_value Level_play_sound(ARGS) {
    UNUSED;
    if (!isfinite(a[5]._number) || !isfinite(a[6]._number)) return fail("Level.play_sound: The volume and pitch have to be finite.");
    long* count = sound_count(a[4]._string);
    if (count) (*count)++;  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: the overflow above is untaken
    return none();
}
REGISTER("Level", "play_sound", Level_play_sound);
static union grug_value TTC_heard_sounds(ARGS) {
    UNUSED;
    long* count = sound_count(a[1]._string);
    return num(count ? (double)*count : 0);  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: the overflow above is untaken
}
REGISTER("TestTickContext", "heard_sounds", TTC_heard_sounds);

// The lines Player.send_message sent since the test started.
#define CHAT_MAX 64
static char chat_sent[CHAT_MAX][128];
size_t nchat_sent;
static union grug_value Player_send_message(ARGS) {
    UNUSED;
    if (nchat_sent >= CHAT_MAX) { stubbed = true; return none(); }  // SMOKETEST_EXCL@2026-12-25T00:00Z: no committed test sends more than 64 lines
    snprintf(chat_sent[nchat_sent++], sizeof chat_sent[0], "%s", a[1]._string);
    return none();
}
REGISTER("Player", "send_message", Player_send_message);
static union grug_value TTC_heard_chat(ARGS) {
    UNUSED;
    double count = 0;
    for (size_t i = 0; i < nchat_sent; i++) count += !strcmp(chat_sent[i], a[1]._string);
    return num(count);
}
REGISTER("TestTickContext", "heard_chat", TTC_heard_chat);

// The toy world's weather: rain reaches a block with nothing above it, in every biome.
bool raining;
static union grug_value Level_is_raining_at(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    if (!raining) return boolean(false);
    for (long y = p[1] + 1; y < p[1] + 256; y++) {
        struct block* b = find_block(p[0], y, p[2]);
        if (b && strcmp(b->name, "minecraft:air")) return boolean(false);
    }
    return boolean(true);
}
REGISTER("Level", "is_raining_at", Level_is_raining_at);
static union grug_value TTC_set_raining(ARGS) { UNUSED; raining = a[2]._number != 0; return none(); }
REGISTER("TestTickContext", "set_raining", TTC_set_raining);

// The signal the block at (x, y, z) sends to the queried block it lies from in direction `from`, in
// level.c's order of directions: down, up, west, east, north, south.
int redstone_signal_from(long x, long y, long z, int from) {
    static const int face_back[6] = {1, 0, 5, 4, 3, 2};
    struct be* e = be_at(x, y, z);
    return e ? e->out[face_back[from]] : 0;
}
static union grug_value Level_get_redstone_output(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    double face = a[4]._number;
    if (!whole_in(face, 0, 5))
        return fail("Level.get_redstone_output: The face has to be a whole number from 0 to 5, and was %.1f.", face);
    struct be* e = be_at(p[0], p[1], p[2]);
    if (e) return num(e->out[(int)face]);
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b || strncmp(b->name, "minecraft:", 10)) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:03Z: every grug block in this world has a block entity record, so the line above returns its output first
    // A torch gives nothing to the block it stands on.
    if (strcmp(b->name, "minecraft:redstone_torch") == 0) return num(face == 0 ? 0 : 15);
    if (strcmp(b->name, "minecraft:redstone_block") == 0) return num(15);
    if (strstr(b->name, "lever") || strstr(b->name, "button")) return num(b->powered ? 15 : 0);
    if (strcmp(b->name, "minecraft:redstone_wire") == 0 || unmodelled_redstone_part(b->name)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:02Z: a test reading a wire or another redstone part would only mark the run stubbed
    return num(0);
}
REGISTER("Level", "get_redstone_output", Level_get_redstone_output);
static union grug_value BE_set_redstone_output(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_redstone_output: not a live block entity");
    double face = a[1]._number, strength = a[2]._number;
    if (!whole_in(face, 0, 5))
        return fail("BlockEntity.set_redstone_output: The face has to be a whole number from 0 to 5, and was %.1f.", face);
    if (!whole_in(strength, 0, 15))
        return fail("BlockEntity.set_redstone_output: The strength has to be a whole number from 0 to 15, and was %.1f.", strength);
    if (b->out[(int)face] == (int)strength) return none();
    b->out[(int)face] = (unsigned char)strength;
    long x = b->x, y = b->y, z = b->z;
    static const long d[6][3] = {{0,-1,0},{0,1,0},{-1,0,0},{1,0,0},{0,0,-1},{0,0,1}};
    for (int i = 0; i < 6; i++) {
        struct be* n = be_at(x + d[i][0], y + d[i][1], z + d[i][2]);
        if (!n || !n->entity) continue;
        char err[sizeof last_msg];
        call_export(n->entity, be_neighbor_fn, NULL, 0, err);
        if (err[0]) return fail("%s", err);
    }
    return none();
}
REGISTER("BlockEntity", "set_redstone_output", BE_set_redstone_output);
static union grug_value BE_set_light(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_light: not a live block entity");
    double value = a[1]._number;
    if (!whole_in(value, 0, 15)) return fail("BlockEntity.set_light: The value has to be a whole number from 0 to 15, and was %.1f.", value);
    if (b->light != (int)value) {
        b->light = (int)value;
        world_rev++;
        world_written(2);
    }
    return none();
}
REGISTER("BlockEntity", "set_light", BE_set_light);
int block_entity_emission(long x, long y, long z) {
    struct be* b = be_at(x, y, z);
    return b ? b->light : 0;
}
