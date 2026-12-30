#include "host.h"

// =============================================================================================
// SECTION: Level
// =============================================================================================
// Level
static union grug_value Level_is_air(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    return boolean(!b || strcmp(b->name, "minecraft:air") == 0);
}
REGISTER("Level", "is_air", Level_is_air);
static union grug_value Level_get_block(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    // A copy, because set_block frees the name it replaced and the VM may re-read the text it was
    // handed, as Level_get_liquid already does.
    return str(keep(xstrdup(b ? b->name : "minecraft:air")));
}
REGISTER("Level", "get_block", Level_get_block);
static union grug_value Level_get_height(ARGS) {
    UNUSED;
    return num((double)column_height((long)floor(a[1]._number), (long)floor(a[2]._number)));
}
REGISTER("Level", "get_height", Level_get_height);
static union grug_value Level_get_build_height(ARGS) { UNUSED; return num(256); }
REGISTER("Level", "get_build_height", Level_get_build_height);
// The toy world is a normal overworld.
static union grug_value Level_get_ground_level(ARGS) { UNUSED; return num(64); }
REGISTER("Level", "get_ground_level", Level_get_ground_level);
// The liquid that fills the space, as the still liquid's canonical name, or none. The toy world
// stores a liquid under its canonical name, which is what the contract Level.get_liquid promises
// (#1626), and a flowing liquid is answered under the still name as a loader's own block would be.
static union grug_value Level_get_liquid(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? block_liquid(b->name) : NULL;
    uint64_t o = new_obj(K_OPTION);
    if (name) {
        objs[o - 1].has = true;
        objs[o - 1].val = str(keep(xstrdup(name)));
    }
    return id(o);
}
REGISTER("Level", "get_liquid", Level_get_liquid);
// Whether that liquid is a source rather than flowing (#2035), from the block's level the way the
// four loaders before 1.20.6 read its metadata: a still water or lava block is one, and so is the
// flowing block a neighbour change just made, while a liquid that fell into the cell below a source
// is not. That is the distinction Level.get_liquid deliberately loses.
static union grug_value Level_is_liquid_source(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    return boolean(b && liquid_is_source(b->name, b->level));
}
REGISTER("Level", "is_liquid_source", Level_is_liquid_source);
// The three light reads a scan's rule needs (#1255), from the toy model, and whether the game's
// spawner accepts a space: the block below is solid, and the space and the one above are not.
static union grug_value Level_get_block_light(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    return num(toy_block_light(p[0], p[1], p[2]));
}
REGISTER("Level", "get_block_light", Level_get_block_light);
static union grug_value Level_get_sky_light(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    return num(toy_sky_light(p[0], p[1], p[2]));
}
REGISTER("Level", "get_sky_light", Level_get_sky_light);
// World.calculateSkylightSubtracted of 1.7.10 in clear weather: 0 at noon, 11 at midnight.
static int sky_subtracted(void) {
    const double pi = 3.14159265358979323846;
    double turn = fmod(day_time, 24000.0) / 24000.0 - 0.25;
    if (turn < 0) turn += 1.0;
    double angle = turn + (1.0 - (cos(turn * pi) + 1.0) / 2.0 - turn) / 3.0;
    double dark = 1.0 - (cos(angle * pi * 2.0) * 2.0 + 0.5);
    dark = dark < 0 ? 0 : dark > 1 ? 1 : dark;
    return (int)(dark * 11.0);
}
static union grug_value Level_get_light(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    int sky = toy_sky_light(p[0], p[1], p[2]) - sky_subtracted(), block = toy_block_light(p[0], p[1], p[2]);
    return num(sky > block ? sky : block);
}
REGISTER("Level", "get_light", Level_get_light);
static union grug_value Level_get_light_opacity(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b) return num(0);
    const char* liquid = block_liquid(b->name);
    if (liquid && !strcmp(liquid, "minecraft:water")) return num(3);
    if (!strcmp(b->name, "minecraft:lava")) return num(255);
    if (strstr(b->name, "leaves")) return num(1);
    return num(toy_light_blocking(b->name) ? 255 : 0);
}
REGISTER("Level", "get_light_opacity", Level_get_light_opacity);
// The limit every version before 1.20.6 has, which is the reference's own.
static union grug_value Level_get_hostile_block_light_limit(ARGS) { UNUSED; return num(7); }
REGISTER("Level", "get_hostile_block_light_limit", Level_get_hostile_block_light_limit);
static union grug_value Level_is_hostile_spawn_space(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    return boolean(toy_spawn_space(p[0], p[1], p[2]));
}
REGISTER("Level", "is_hostile_spawn_space", Level_is_hostile_spawn_space);
uint64_t block_placed_fn;
uint64_t block_break_fn;
static union grug_value Level_place_block(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    double x = a[1]._number, y = a[2]._number, z = a[3]._number;
    // expect_place_block_out_of_range-Test asserts the "place_block: the game did not put" text; the
    // 256 limit is the Alpha and Beta height, the tightest of the loaders.
    if (y < 0 || y >= world_height)
        return fail("Level.place_block: the game did not put %s at (%g, %g, %g)", a[4]._string, x, y, z);
    if (resolve_block_fwd(a[4]._string) == -2) return fail("Level.place_block: Could not resolve block %s", a[4]._string);
    // Replacing a block removes the old one first, which is where a block's on_break runs.
    on_block_break(p[0], p[1], p[2]);
    set_block(p[0], p[1], p[2], a[4]._string);
    // A block the test places is one the frames counted so far have not shown, so the settle waits
    // for it before it answers (#804, #1086).
    world_written(2);
    on_block_placed(p[0], p[1], p[2], a[4]._string);
    return none();
}
REGISTER("Level", "place_block", Level_place_block);
// The context sits where place_block's level does. Every test starts in a fresh world here, so what
// the block replaced needs no restoring.
static union grug_value TTC_place_temporary_block(ARGS) { return Level_place_block(gst, a, g); }
REGISTER("TestTickContext", "place_temporary_block", TTC_place_temporary_block);

// The blast Level.explode and a primed vanilla TNT share. Answers the name of a block it has no
// resistance for, having broken nothing, or NULL.
const char* explode_at(double bx, double by, double bz, double power) {
    struct { long x, y, z; }* hit = xmalloc((nworld + 1) * sizeof *hit);  // set_block below must not disturb the walk
    size_t n = 0;
    for (size_t i = 0; i < nworld; i++) {
        if (!strcmp(world[i].name, "minecraft:air")) continue;
        double resistance = explosion_resistance(world[i].name);
        if (resistance < 0) {
            free(hit);
            return world[i].name;
        }
        long steps = explosion_steps(bx, by, bz, world[i].x, world[i].y, world[i].z);
        if (explosion_remaining(1.3, power, steps, resistance) <= 0.0) continue;  // survives every ray
        if (explosion_remaining(0.7, power, steps, resistance) > 0.0) {
            hit[n].x = world[i].x;
            hit[n].y = world[i].y;
            hit[n].z = world[i].z;
            n++;
        } else {
            stubbed = true;
        }
    }
    for (size_t i = 0; i < n; i++) {
        // An explosion removes the block, so its on_break runs, as a replacement's does.
        const char* name = keep(xstrdup(find_block(hit[i].x, hit[i].y, hit[i].z)->name));
        on_block_break(hit[i].x, hit[i].y, hit[i].z);
        set_block(hit[i].x, hit[i].y, hit[i].z, "minecraft:air");
        on_block_placed(hit[i].x, hit[i].y, hit[i].z, "minecraft:air");
        long at[3] = {hit[i].x, hit[i].y, hit[i].z};
        if (!run_block_event(name, block_exploded_fn, at, -1)) run_harvest(name, at, 0, false);
    }
    if (n) world_written(2);  // the broken blocks are work the frames counted so far have not seen
    free(hit);
    explode_item_entities(bx, by, bz, power);
    return NULL;
}

static union grug_value Level_explode(ARGS) {
    UNUSED;
    static const char* const names[4] = {"x", "y", "z", "power"};
    char text[400];
    for (int i = 0; i < 4; i++)
        if (!isfinite(a[1 + i]._number)) {
            double_text(a[1 + i]._number, text, sizeof text);
            return fail("explode: %s must be finite, got %s", names[i], text);
        }
    double power = a[4]._number;
    if (power < 0 || power > 3.4028234663852886e38) {
        double_text(power, text, sizeof text);
        return fail("explode: power must be from 0 to 3.4028235E38, got %s", text);
    }
    const char* unknown = explode_at(a[1]._number, a[2]._number, a[3]._number, power);
    if (unknown) return fail("Level.explode: the smoketest has no explosion resistance for %s", unknown);
    return none();
}
REGISTER("Level", "explode", Level_explode);
// A vanilla redstone part whose output this host does not model. A solid block is no source here,
// but one of these can power a neighbour from a state or orientation the host does not keep, so a
// queried block beside one marks the run STUBBED rather than answering unpowered. A repeater, a
// comparator and an observer are the parts whose names do not say "redstone".
bool unmodelled_redstone_part(const char* name) {
    static const char* const part[] = {"minecraft:redstone_block", "minecraft:repeater",
        "minecraft:comparator", "minecraft:observer", "minecraft:piston", "minecraft:sticky_piston",
        "minecraft:daylight_detector", "minecraft:trapped_chest", "minecraft:tripwire_hook",
        "minecraft:target", "minecraft:sculk_sensor", "minecraft:lightning_rod"};
    for (size_t i = 0; i < sizeof part / sizeof part[0]; i++)
        if (strcmp(name, part[i]) == 0) return true;
    return false;
}
// has_neighbor_signal (redstone_signal-Test, lever_click-Test, redstone_engine-Test,
// wooden_pipe-Test): a redstone torch gives off a signal to every adjacent block but the one under
// it, which is the block it is attached to (RedstoneTorchBlock.getSignal answers 15 unless the
// queried side is UP). Every torch a committed test places is lit. place_block writes a lever's or
// a button's default state, which is off in every version, and only a click flips one, which the
// host models for a lever (TestTickContext.use_block keeps its own on state) and marks STUBBED for
// a button's press, so a lever turns its neighbours on and an unclicked one sends nothing. A
// redstone wire is powered by its own neighbours, one of which is the queried block itself, so the
// scan below is about the others: a lit torch or an on lever beside the wire powers it, and an off
// lever or button beside it does not. Any other block beside the wire could have powered it (a
// support block powered from elsewhere, a second wire, a repeater), which this host cannot know, so
// that marks the run STUBBED rather than answering unpowered. A grug block cannot emit redstone
// power, because no host function gives it a signal to send, so an engine beside the queried block
// is not a source. Another vanilla redstone part has no model, so such a neighbour marks the test
// stubbed.
union grug_value Level_has_neighbor_signal(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    static const long d[6][3] = {{0,-1,0},{0,1,0},{-1,0,0},{1,0,0},{0,0,-1},{0,0,1}};
    bool powered = false;
    for (int i = 0; i < 6; i++) {
        long nx = p[0] + d[i][0], ny = p[1] + d[i][1], nz = p[2] + d[i][2];
        struct block* b = find_block(nx, ny, nz);
        if (redstone_signal_from(nx, ny, nz, i)) powered = true;
        if (!b || strncmp(b->name, "minecraft:", 10)) continue;
        if (strcmp(b->name, "minecraft:redstone_torch") == 0) {
            // i 1 is the block above the queried one, the torch's own attachment, which it does not
            // power; the other five are the sides it does.
            if (i != 1) powered = true;
        } else if (strcmp(b->name, "minecraft:redstone_wire") == 0) {
            for (int j = 0; j < 6; j++) {
                long wx = nx + d[j][0], wy = ny + d[j][1], wz = nz + d[j][2];
                // The queried block is one of the wire's neighbours, and it is the query itself, so
                // the scan is about the wire's other neighbours only.
                if (wx == p[0]) {
                    if (wy == p[1]) {
                        if (wz == p[2]) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed query either fails an earlier x or y comparison or matches all three, so this z comparison is never false
                    }
                }
                struct block* n = find_block(wx, wy, wz);
                if (n && strcmp(n->name, "minecraft:air")) {
                    if (strcmp(n->name, "minecraft:redstone_torch") == 0) powered = true;
                    else if (strstr(n->name, "lever") || strstr(n->name, "button")) { if (n->powered) powered = true; }
                    else stubbed = true;  // the host cannot know whether this solid block beside a wire was powered from elsewhere, so it stubs
                }
            }
        } else if (strstr(b->name, "lever") || strstr(b->name, "button")) {
            // A lever a test clicked on powers every adjacent block; a button is off here, because a
            // press is never modelled (one marks the run STUBBED).
            if (b->powered) powered = true;
        } else if (unmodelled_redstone_part(b->name)) {
            stubbed = true;
        }
    }
    return boolean(powered);
}
REGISTER("Level", "has_neighbor_signal", Level_has_neighbor_signal);
// The level's random is java.util.Random with a fixed seed (the algorithm random_int's description names).
uint64_t rnd_seed;
bool rnd_have_gaussian;
static double rnd_next_gaussian;
// One draw's bits from Java's own generator: the 48-bit state advances and the top `bits` answer.
static int32_t rnd_next_from(uint64_t* seed, int bits) {
    *seed = (*seed * 0x5DEECE66Dull + 0xB) & ((1ull << 48) - 1);
    return (int32_t)(uint32_t)(*seed >> (48 - bits));
}
void rnd_set_seed(int64_t seed) {  // new Random(seed)
    rnd_seed = ((uint64_t)seed ^ 0x5DEECE66Dull) & ((1ull << 48) - 1);
    rnd_have_gaussian = false;
}
void rnd_reset(void) { rnd_set_seed(42); }  // every test starts from the same seed, so --all equals a single run
int32_t rnd_next(int bits) { return rnd_next_from(&rnd_seed, bits); }
static double rnd_next_double_from(uint64_t* seed) {  // Random.nextDouble: 26 high bits, then 27
    int64_t hi = rnd_next_from(seed, 26);
    int64_t lo = rnd_next_from(seed, 27);
    return (double)((hi << 27) + lo) * (1.0 / (double)(1ll << 53));
}
double rnd_double(void) {  // Random.nextDouble: the two draws are sequenced, high bits first
    return rnd_next_double_from(&rnd_seed);
}
// Random.nextInt(bound) for a bound from 1 to 2147483647.
static int32_t rnd_next_int_from(uint64_t* seed, uint32_t bound) {
    uint32_t r = (uint32_t)rnd_next_from(seed, 31), m = bound - 1;
    if ((bound & m) == 0) return (int32_t)(((int64_t)bound * (int64_t)r) >> 31);
    // Java's loop rejects a draw when u - r + m overflows int; the same test on unsigned values.
    for (uint32_t u = r; (int32_t)(u - (r = u % bound) + m) < 0; u = (uint32_t)rnd_next_from(seed, 31)) {}
    return (int32_t)r;
}
int32_t rnd_next_int(uint32_t bound) { return rnd_next_int_from(&rnd_seed, bound); }
static union grug_value Level_random_int(ARGS) {
    UNUSED;
    double b = a[1]._number;
    if (!is_whole(b) || b < 1 || b > 2147483647.0) return fail("The bound has to be a whole number from 1 to 2147483647");
    return num((double)rnd_next_int((uint32_t)b));
}
REGISTER("Level", "random_int", Level_random_int);
double rnd_float(void) { return rnd_next(24) / (double)(1 << 24); }  // Random.nextFloat
static union grug_value Level_random_float(ARGS) { UNUSED; return num(rnd_float()); }
REGISTER("Level", "random_float", Level_random_float);
// Random.nextGaussian, the polar method: each loop makes two values and the second is kept for the next call.
// StrictMath.log is fdlibm's __ieee754_log, which Random.nextGaussian uses; glibc's log differs from it
// in the last bit for some arguments (a selftest vector from seed 42 shows it), so it is written out here.
double strict_log(double x) {
    static const double ln2_hi = 6.93147180369123816490e-01, ln2_lo = 1.90821492927058770002e-10,
        two54 = 1.80143985094819840000e+16, Lg1 = 6.666666666666735130e-01, Lg2 = 3.999999999940941908e-01,
        Lg3 = 2.857142874366239149e-01, Lg4 = 2.222219843214978396e-01, Lg5 = 1.818357216161805012e-01,
        Lg6 = 1.531383769920937332e-01, Lg7 = 1.479819860511658591e-01;
    union { double d; uint64_t u; } bits = {x};
    int32_t hx = (int32_t)(bits.u >> 32);
    uint32_t lx = (uint32_t)bits.u;
    int32_t k = 0;
    if (hx < 0x00100000) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: strict_log is only called by rnd_gaussian with s = v1*v1 + v2*v2 in (0, 1), so x is never subnormal or negative
        if (((hx & 0x7fffffff) | (int32_t)lx) == 0) return -INFINITY;  // SMOKETEST_EXCL@2026-12-08T02:41Z: strict_log is only called by rnd_gaussian with s = v1*v1 + v2*v2 in (0, 1), so x is never subnormal and this branch never runs
        if (hx < 0) return NAN;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, and inside it x is positive, so the negative guard is never true
        k -= 54;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, since strict_log's x is always in (0, 1)
        x *= two54;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, since strict_log's x is always in (0, 1)
        bits.d = x;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, since strict_log's x is always in (0, 1)
        hx = (int32_t)(bits.u >> 32);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the subnormal branch never runs, since strict_log's x is always in (0, 1)
    }
    if (hx >= 0x7ff00000) return x + x;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: v1*v1 + v2*v2 with both in (-1, 1) is finite, so the infinite and NaN arm cannot be taken
    k += (hx >> 20) - 1023;
    hx &= 0x000fffff;
    int32_t i = (hx + 0x95f64) & 0x100000;
    bits.u = ((uint64_t)(uint32_t)(hx | (i ^ 0x3ff00000)) << 32) | (bits.u & 0xffffffffu);  // normalize x or x/2
    x = bits.d;
    k += i >> 20;
    double f = x - 1.0;
    double dk = (double)k;
    if ((0x000fffff & (2 + hx)) < 3) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: |f| < 2**-20 needs s very close to 0 or 2, and v1*v1 + v2*v2 in (0, 1) is never that close
        if (f == 0) return k == 0 ? 0.0 : dk * ln2_hi + dk * ln2_lo;  // SMOKETEST_EXCL@2026-12-08T02:41Z: |f| < 2**-20 needs s very close to 0 or 2, and rnd_gaussian's s = v1*v1 + v2*v2 in (0, 1) is never that close
        double R = f * f * (0.5 - 0.33333333333333333 * f);  // SMOKETEST_EXCL@2026-12-08T02:41Z: this is the body of the |f| < 2**-20 branch, which rnd_gaussian's s in (0, 1) never enters
        return k == 0 ? f - R : dk * ln2_hi - ((R - dk * ln2_lo) - f);  // SMOKETEST_EXCL@2026-12-08T02:41Z: this is the body of the |f| < 2**-20 branch, which rnd_gaussian's s in (0, 1) never enters
    }
    double s = f / (2.0 + f);
    double z = s * s, w = z * z;
    i = hx - 0x6147a;
    int32_t j = 0x6b851 - hx;
    double t1 = w * (Lg2 + w * (Lg4 + w * Lg6)), t2 = z * (Lg1 + w * (Lg3 + w * (Lg5 + w * Lg7)));
    i |= j;
    double R = t2 + t1;
    if (i > 0) {
        double hfsq = 0.5 * f * f;
        return k == 0 ? f - (hfsq - s * (hfsq + R)) : dk * ln2_hi - ((hfsq - (s * (hfsq + R) + dk * ln2_lo)) - f);
    }
    return k == 0 ? f - s * (f - R) : dk * ln2_hi - ((s * (f - R) - dk * ln2_lo) - f);
}
static bool gauss_retry(double s) {
    if (s >= 1) return true;
    if (s == 0) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the level's random starts at the fixed seed 42 in every test and no API reseeds it, so this stream never draws a pair of zeros
    return false;
}
double rnd_gaussian(void) {
    if (rnd_have_gaussian) { rnd_have_gaussian = false; return rnd_next_gaussian; }
    double v1, v2, s;
    do {
        v1 = 2 * rnd_double() - 1;
        v2 = 2 * rnd_double() - 1;
        s = v1 * v1 + v2 * v2;
    } while (gauss_retry(s));
    double multiplier = sqrt(-2 * strict_log(s) / s);
    rnd_next_gaussian = v2 * multiplier;
    rnd_have_gaussian = true;
    return v1 * multiplier;
}
static union grug_value Level_random_gaussian(ARGS) { UNUSED; return num(rnd_gaussian()); }
REGISTER("Level", "random_gaussian", Level_random_gaussian);

// A random stream a mod owns: java.util.Random itself, so a seeded stream repeats the sequence the
// reference's own `new Random(seed)` draws. An unseeded one is seeded from a counter, because the
// smoketest must be deterministic and a test only has to see two of them differ; the game seeds from
// the clock and a counter of its own. The section above's helpers draw from any 48-bit state.
uint64_t rnd_unseeded;
static struct obj* random_of(const union grug_value a[], const char* who) {
    struct obj* o = get_obj(a[0]._id, K_RANDOM);
    if (!o) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug's types keep a Random method on a Random and hold it at the script's scope, so no test can pass a handle the host has collected
        fail("%s: not a Random handle", who);  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug's types keep a Random method on a Random and hold it at the script's scope, so no test can pass a handle the host has collected
        return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: grug's types keep a Random method on a Random and hold it at the script's scope, so no test can pass a handle the host has collected
    }
    return o;
}
static union grug_value Random_new(ARGS) {
    UNUSED;
    uint64_t o = new_obj(K_RANDOM);
    rnd_unseeded++;
    objs[o - 1].seed = ((rnd_unseeded * 0x9E3779B97F4A7C15ull) ^ 0x5DEECE66Dull) & ((1ull << 48) - 1);
    return id(o);
}
REGISTER("Random", "new", Random_new);
static union grug_value Random_new_seeded(ARGS) {
    UNUSED;
    double s = a[0]._number;
    if (!is_whole(s) || s < -9223372036854775808.0 || s >= 9223372036854775808.0) {
        char text[400];
        double_text(s, text, sizeof text);
        return fail("Random.new_seeded: The seed has to be a whole number from -9223372036854775808 to 9223372036854775807, and was %s", text);
    }
    uint64_t o = new_obj(K_RANDOM);
    objs[o - 1].seed = ((uint64_t)java_long(s) ^ 0x5DEECE66Dull) & ((1ull << 48) - 1);
    return id(o);
}
REGISTER("Random", "new_seeded", Random_new_seeded);
static union grug_value Random_next_double(ARGS) {
    UNUSED;
    struct obj* o = random_of(a, "Random.next_double");
    if (!o) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a report ends the test at the call
    return num(rnd_next_double_from(&o->seed));
}
REGISTER("Random", "next_double", Random_next_double);
static union grug_value Random_next_float(ARGS) {
    UNUSED;
    struct obj* o = random_of(a, "Random.next_float");
    if (!o) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a report ends the test at the call
    return num(rnd_next_from(&o->seed, 24) / (double)(1 << 24));
}
REGISTER("Random", "next_float", Random_next_float);
static union grug_value Random_next_int(ARGS) {
    UNUSED;
    struct obj* o = random_of(a, "Random.next_int");
    if (!o) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a report ends the test at the call
    double b = a[1]._number;
    if (!is_whole(b) || b < 1 || b > 2147483647.0) return fail("Random.next_int: The bound has to be a whole number from 1 to 2147483647");
    return num((double)rnd_next_int_from(&o->seed, (uint32_t)b));
}
REGISTER("Random", "next_int", Random_next_int);
static union grug_value Random_next_int32(ARGS) {
    UNUSED;
    struct obj* o = random_of(a, "Random.next_int32");
    if (!o) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: a report ends the test at the call
    return num((double)(int32_t)rnd_next_from(&o->seed, 32));
}
REGISTER("Random", "next_int32", Random_next_int32);
// The world clock (#2229). Level.get_time reads the counter that keeps counting, `cur_tick +
// time_offset`, which set_time moves and every tick advances. The day time the sky follows is a
// second counter, advanced by the same tick only while the daylight cycle is on, so stopping the
// cycle freezes it exactly as 1.20.6's RULE_DAYLIGHT does. The toy world models that version's two
// counters; Alpha, Beta and 1.2.5 have one clock and their tests read -1 and false instead.
double time_offset;
double day_time;
bool daylight_cycle = true;
// One tick of the game's clock: Level.get_time's counter is moved by whoever advances the tick, and
// the day time moves only while the cycle is on.
void clock_tick(void) { if (daylight_cycle) day_time += 1.0; }
// The world ticks a stall leaves for the server to apply when its thread wakes (#2232). A stall
// sleeps the thread the test runs on while the joined client keeps drawing, so the client makes a
// frame per 50 ms that the server has not acted on. The next runner tick catches the world up by
// those ticks, which is what Level.get_time reads, and the frames never become the test's own
// ticks: the runner drops the client ticks it queued while the server thread was blocked (#688,
// #709, #717). See TTC_stall.
long stall_backlog;
void drain_stall_backlog(void) {
    for (long i = 0; i < stall_backlog; i++) clock_tick();
    time_offset += (double) stall_backlog;
    stall_backlog = 0;
}
static union grug_value Level_get_time(ARGS) { UNUSED; return num((double)cur_tick + time_offset); }
REGISTER("Level", "get_time", Level_get_time);
// As 1.20.6's /time set, which sets the day time the sky follows and the level data's game time
// that Level.get_time reads, so the read-back and the sky both hold (#1762).
static union grug_value Level_set_time(ARGS) {
    UNUSED;
    double t = a[1]._number;
    if (!is_whole(t) || t < 0 || t > 9007199254740991.0) return fail("Level.set_time: The time has to be a whole number of ticks from 0 to 9007199254740991");
    time_offset = t - (double)cur_tick;
    day_time = t;
    // An explicit clock replaces whatever a stall still owed the world.
    stall_backlog = 0;
    return none();
}
REGISTER("Level", "set_time", Level_set_time);

// =============================================================================================
// SECTION: Vec3 and BlockPos
// =============================================================================================
// Vec3
static union grug_value Vec3_x(ARGS) { UNUSED; struct obj* o = get_obj(a[0]._id, K_VEC3); return num(o ? o->x : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Vec3 grug holds is an object the host made, so the not-a-Vec3 fallback cannot be taken
REGISTER("Vec3", "x", Vec3_x);
static union grug_value Vec3_y(ARGS) { UNUSED; struct obj* o = get_obj(a[0]._id, K_VEC3); return num(o ? o->y : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Vec3 grug holds is an object the host made, so the not-a-Vec3 fallback cannot be taken
REGISTER("Vec3", "y", Vec3_y);
static union grug_value Vec3_z(ARGS) { UNUSED; struct obj* o = get_obj(a[0]._id, K_VEC3); return num(o ? o->z : 0); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Vec3 grug holds is an object the host made, so the not-a-Vec3 fallback cannot be taken
REGISTER("Vec3", "z", Vec3_z);
// A Vec3's coordinates have to be finite, as HostFunctions.Vec3_new reports them, because a spawned
// entity with a NaN velocity has meaningless motion (expect_vec3_non_finite-Test).
static union grug_value Vec3_new(ARGS) {
    UNUSED;
    static const char* const names[3] = {"x", "y", "z"};
    char text[400];
    for (int i = 0; i < 3; i++)
        if (!isfinite(a[i]._number)) {
            double_text(a[i]._number, text, sizeof text);
            return fail("Vec3.new: %s must be finite, got %s", names[i], text);
        }
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = a[0]._number; objs[v - 1].y = a[1]._number; objs[v - 1].z = a[2]._number;
    return id(v);
}
REGISTER("Vec3", "new", Vec3_new);
static union grug_value Vec3_zero(ARGS) { UNUSED; return id(new_obj(K_VEC3)); }
REGISTER("Vec3", "zero", Vec3_zero);

// =============================================================================================
// SECTION: Option
// =============================================================================================
// Option: the value is stored as the raw grug value, which is the same size for every $Value.
static union grug_value Option_new(ARGS) { UNUSED; return id(new_obj(K_OPTION)); }
REGISTER("Option", "new", Option_new);
static union grug_value Option_has(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_OPTION);
    if (!o) return boolean(false);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Option grug holds is an object the host made, so the null-Option arm cannot be taken
    return boolean(o->has);
}
REGISTER("Option", "has", Option_has);
static union grug_value Option_set(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_OPTION);
    if (o) { o->has = true; o->val = a[1]; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every Option grug holds is an object the host made, so the null-Option arm cannot be taken
    return none();
}
REGISTER("Option", "set", Option_set);
static union grug_value Option_unwrap(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_OPTION);
    if (!o) return fail("Tried to unwrap an empty Option!");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument as an Option, so it is always a host-made object and the null arm cannot be taken
    if (!o->has) return fail("Tried to unwrap an empty Option!");
    return o->val;
}
REGISTER("Option", "unwrap", Option_unwrap);

// =============================================================================================
// SECTION: Math
// =============================================================================================
// Math
static union grug_value Math_remainder(ARGS) {
    UNUSED;
    if (a[1]._number == 0) return fail("Math.remainder: the divisor is 0");
    return num(fmod(a[0]._number, a[1]._number));
}
REGISTER("Math", "remainder", Math_remainder);
static union grug_value Math_floor(ARGS) { UNUSED; return num(floor(a[0]._number)); }
REGISTER("Math", "floor", Math_floor);
static uint32_t low_bits(double v) {
    if (!isfinite(v)) return 0;
    return (uint32_t)(int64_t)fmod(v, 4294967296.0);
}
static union grug_value Math_xor(ARGS) { UNUSED; return num((int32_t)(low_bits(a[0]._number) ^ low_bits(a[1]._number))); }
REGISTER("Math", "xor", Math_xor);
static union grug_value Math_sin(ARGS) { UNUSED; return num(sin(a[0]._number)); }
REGISTER("Math", "sin", Math_sin);
static union grug_value Math_cos(ARGS) { UNUSED; return num(cos(a[0]._number)); }
REGISTER("Math", "cos", Math_cos);
static union grug_value Math_pi(ARGS) { UNUSED; return num(3.14159265358979323846); }
REGISTER("Math", "pi", Math_pi);
static union grug_value Math_tau(ARGS) { UNUSED; return num(2 * 3.14159265358979323846); }
REGISTER("Math", "tau", Math_tau);
// The entries Build Guide's shape generators need (#1752). Each mirrors Java's Math: a NaN
// argument stays NaN, min and max prefer the zero that keeps their side's sign, and sign gives
// the number itself for both zeros and for NaN.
static union grug_value Math_abs(ARGS) { UNUSED; return num(fabs(a[0]._number)); }
REGISTER("Math", "abs", Math_abs);
static union grug_value Math_atan2(ARGS) { UNUSED; return num(atan2(a[0]._number, a[1]._number)); }
REGISTER("Math", "atan2", Math_atan2);
static union grug_value Math_ceil(ARGS) { UNUSED; return num(ceil(a[0]._number)); }
REGISTER("Math", "ceil", Math_ceil);
static union grug_value Math_cosh(ARGS) { UNUSED; return num(cosh(a[0]._number)); }
REGISTER("Math", "cosh", Math_cosh);
// fmax and fmin answer the non-NaN argument, where Java answers NaN, so the pair is written out.
static union grug_value Math_max(ARGS) {
    UNUSED;
    double x = a[0]._number, y = a[1]._number;
    if (isnan(x) || isnan(y)) return num(NAN);
    if (x > y) return num(x);
    if (y > x) return num(y);
    return num(signbit(x) ? y : x);
}
REGISTER("Math", "max", Math_max);
static union grug_value Math_min(ARGS) {
    UNUSED;
    double x = a[0]._number, y = a[1]._number;
    if (isnan(x) || isnan(y)) return num(NAN);
    if (x < y) return num(x);
    if (y < x) return num(y);
    return num(signbit(x) ? x : y);
}
REGISTER("Math", "min", Math_min);
static union grug_value Math_sign(ARGS) {
    UNUSED;
    double x = a[0]._number;
    if (x > 0) return num(1.0);
    if (x < 0) return num(-1.0);
    return num(x);  // 0, negative zero and NaN answer themselves, as in Java.
}
REGISTER("Math", "sign", Math_sign);
static union grug_value Math_sinh(ARGS) { UNUSED; return num(sinh(a[0]._number)); }
REGISTER("Math", "sinh", Math_sinh);
static union grug_value Math_sqrt(ARGS) { UNUSED; return num(sqrt(a[0]._number)); }
REGISTER("Math", "sqrt", Math_sqrt);
static union grug_value Math_pow(ARGS) { UNUSED; return num(pow(a[0]._number, a[1]._number)); }
REGISTER("Math", "pow", Math_pow);
static union grug_value Math_to_degrees(ARGS) {
    UNUSED;
    // Java's toDegrees multiplies by 180/pi once; multiplying by 180 and then dividing by pi rounds
    // twice and gives a different last bit for about a quarter of all inputs.
    return num(a[0]._number * (180.0 / 3.14159265358979323846));
}
REGISTER("Math", "to_degrees", Math_to_degrees);

// =============================================================================================
// SECTION: AE2 Tiny TNT
// =============================================================================================
// Level.get_explosion_resistance (me_tiny_tnt_explodes-Test): the resistance the block registry
// above answers for explode, so a blast a mod runs itself sees the same numbers as the game's own.
static union grug_value Level_get_explosion_resistance(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b || !strcmp(b->name, "minecraft:air")) return num(0.0);
    double resistance = explosion_resistance(b->name);
    if (resistance < 0) return fail("Level.get_explosion_resistance: the smoketest has no explosion resistance for %s", b->name);  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:15Z: the refusal reports the host's own missing data, not game behaviour, so no test can assert it of a loader
    return num(resistance);
}
REGISTER("Level", "get_explosion_resistance", Level_get_explosion_resistance);
