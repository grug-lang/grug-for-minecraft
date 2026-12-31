#include "host.h"

// =============================================================================================
// SECTION: Primed blocks
// =============================================================================================
// primed_block (tiny_tnt_blast-Test): a lit block that falls as primed TNT does. The host models the
// reference's motion of gravity 0.04, drag 0.98 and a bounce on the ground, against whole solid
// blocks. The game also gives a primed block a hop in a random horizontal direction, which the host
// leaves at zero, so no test can assert where one drifts.
struct primed { double x, y, z, vy, fuse; char* block; bool spawned, dead; };
static struct primed* primeds;
static size_t nprimed, capprimed;
uint64_t block_primed_tick_fn, block_primed_expired_fn;

void clear_primed(void) {
    for (size_t i = 0; i < nprimed; i++) free(primeds[i].block);
    nprimed = 0;
}

static uint64_t primed_handle(size_t index) {
    uint64_t n = new_obj(K_PRIMED);
    objs[n - 1].x = (double)index;
    return n;
}
static struct primed* primed_of(uint64_t h) {
    struct obj* o = get_obj(h, K_PRIMED);
    if (!o) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: grug type-checks a PrimedBlock, so its object is always there
    struct primed* p = &primeds[(size_t)o->x];
    return p->dead ? NULL : p;
}

static void hf_add_primed(struct primed p) {
    if (nprimed == capprimed) {
        capprimed = capprimed ? capprimed * 2 : 8;
        primeds = xrealloc(primeds, capprimed * sizeof *primeds);
    }
    primeds[nprimed++] = p;
}

static union grug_value hf_primed_block(ARGS) {
    UNUSED;
    if (!block_file_of(a[1]._string)) return fail("primed_block: '%s' is not a grug block", a[1]._string);
    hf_add_primed((struct primed){a[2]._number, a[3]._number, a[4]._number, 0.2, a[5]._number, xstrdup(a[1]._string), false, false});
    return id(primed_handle(nprimed - 1));
}
REGISTER(NULL, "primed_block", hf_primed_block);

static union grug_value Level_prime_tnt(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b || strcmp(b->name, "minecraft:tnt")) return fail("Level.prime_tnt: the block is not minecraft:tnt");
    on_block_break(p[0], p[1], p[2]);
    set_block(p[0], p[1], p[2], "minecraft:air");
    hf_add_primed((struct primed){p[0] + 0.5, p[1] + 0.5, p[2] + 0.5, 0.2, a[4]._number, xstrdup("minecraft:tnt"), true, false});
    world_written(2);
    on_block_placed(p[0], p[1], p[2], "minecraft:air");
    return none();
}
REGISTER("Level", "prime_tnt", Level_prime_tnt);

static union grug_value Primed_spawn(ARGS) {
    UNUSED;
    struct primed* p = primed_of(a[0]._id);
    if (!p || p->spawned) return fail("PrimedBlock.spawn: it is already spawned or discarded");
    p->spawned = true;
    world_written(2);
    return none();
}
REGISTER("PrimedBlock", "spawn", Primed_spawn);
static union grug_value Primed_position(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_PRIMED);
    struct primed p = primeds[(size_t)o->x];  // readable after it expired, as primed_expired reads it
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = p.x; objs[v - 1].y = p.y; objs[v - 1].z = p.z;
    return id(v);
}
REGISTER("PrimedBlock", "position", Primed_position);
static union grug_value Primed_discard(ARGS) {
    UNUSED;
    struct primed* p = primed_of(a[0]._id);
    if (!p) return fail("PrimedBlock.discard: it is already discarded");
    p->dead = true;
    return none();
}
REGISTER("PrimedBlock", "discard", Primed_discard);
static union grug_value TTC_primed_block_count(ARGS) {
    UNUSED;
    double n = 0;
    for (size_t i = 0; i < nprimed; i++) {
        struct primed* p = &primeds[i];
        double dx = p->x - a[3]._number, dy = p->y - a[4]._number, dz = p->z - a[5]._number;
        if (p->spawned && !p->dead && !strcmp(p->block, a[2]._string) && sqrt(dx * dx + dy * dy + dz * dz) <= a[6]._number) n++;
    }
    return num(n);
}
REGISTER("TestTickContext", "primed_block_count", TTC_primed_block_count);

static void run_primed_export(size_t index, uint64_t fn) {
    struct grug_file_info* fi = block_file_of(primeds[index].block);
    if (!fi) {
        // Vanilla TNT, which Level.prime_tnt lights, goes off with the game's power of 4. A block
        // the host has no resistance for leaves the run STUBBED.
        if (fn == block_primed_expired_fn) stubbed |= explode_at(primeds[index].x, primeds[index].y, primeds[index].z, 4) != NULL;
        return;
    }
    void* ent = grug_create_entity(g_state, fi->file_id);
    uint64_t level = id(new_obj(K_LEVEL))._id;
    union grug_value args[2] = {id(level), id(primed_handle(index))};
    call_contained(ent, fn, args, 2);
    grug_deinit_entity(g_state, ent);
}

void tick_primed(void) {
    size_t n = nprimed;  // one spawned by this tick starts on the next
    for (size_t i = 0; i < n; i++) {
        struct primed* p = &primeds[i];
        if (!p->spawned || p->dead) continue;
        const double half = 0.275;
        p->vy -= 0.04;
        double next = p->y + p->vy;
        bool ground = false;
        long bx = (long)floor(p->x), bz = (long)floor(p->z), by = (long)floor(next - half);
        struct block* below = find_block(bx, by, bz);
        if (p->vy < 0 && below && toy_solid(below->name)) {
            next = (double)by + 1.0 + half;
            ground = true;
        }
        p->y = next;
        p->vy = ground ? 0.0 : p->vy * 0.98;
        run_primed_export(i, block_primed_tick_fn);
        p = &primeds[i];  // the export may have grown the table
        if (p->dead) continue;
        if (p->fuse <= 0) {
            p->dead = true;
            run_primed_export(i, block_primed_expired_fn);
        } else p->fuse--;
    }
}
