#include "host.h"

// =============================================================================================
// SECTION: Mobs
// =============================================================================================
// The mobs a test puts in the level (test_box_clears_mob-Test, camera_pose-Test): one record per
// spawn_mob or spawn_world_mob call, with the category Level.count_mobs groups it under. The toy
// level holds no mobs of its own, so a count is exactly the spawns the test made. The room build's
// two sweeps are two flags: its clearMobs takes every spawned mob inside the box, and its clearItems
// takes the tracked mobs, the ones spawn_mob added, out of the whole level. A mob spawn_world_mob
// added is left to the area sweep alone, which is the distinction #2128's test needs.
struct mob { double x, y, z; const char* category; bool spawned; bool tracked; };
static struct mob* mobs;
static size_t nmobs, capmobs;
// The three categories Level.count_mobs and remove_entities take, in the contract's order.
static const char* const mob_categories[] = {"hostile", "passive", "water"};
static bool is_mob_category(const char* kind) {
    for (size_t i = 0; i < sizeof mob_categories / sizeof mob_categories[0]; i++)
        if (!strcmp(mob_categories[i], kind)) return true;
    return false;
}
// The ids the committed tests spawn, and the category each counts under. The game's own registry is
// the authority in the game; this store names only the mobs those tests ask for, and every other id
// is refused as the contract says.
struct toy_mob { const char* id; const char* category; };
static const struct toy_mob toy_mobs[] = {
    {"Pig", "passive"},
    {"PigZombie", "hostile"},
    {"Slime", "hostile"},
    {"Squid", "water"},
    {"minecraft:pig", "passive"},
    {"minecraft:zombified_piglin", "hostile"},
    {"minecraft:slime", "hostile"},
    {"minecraft:squid", "water"},
};
static const char* mob_category_of(const char* id) {
    for (size_t i = 0; i < sizeof toy_mobs / sizeof toy_mobs[0]; i++)
        if (!strcmp(toy_mobs[i].id, id)) return toy_mobs[i].category;
    return NULL;
}
// A new zeroed record at the end of the table, which may move the table.
static struct mob* mob_new(void) {
    if (nmobs == capmobs) {
        capmobs = capmobs ? capmobs * 2 : 16;
        mobs = xrealloc(mobs, capmobs * sizeof *mobs);
    }
    struct mob* m = &mobs[nmobs++];
    memset(m, 0, sizeof *m);
    return m;
}
// GrugTestBox.build's clearMobs: every spawned mob inside the box, tracked or not.
void remove_mob_entities_in(double x1, double y1, double z1, double x2, double y2, double z2) {
    for (size_t i = 0; i < nmobs; i++) {
        struct mob* m = &mobs[i];
        if (!m->spawned) continue;
        if (m->x < x1 || m->x >= x2 || m->y < y1 || m->y >= y2 || m->z < z1 || m->z >= z2) continue;
        m->spawned = false;
        m->tracked = false;
    }
}
// GrugTestBox.build's clearItems takes the mobs spawn_mob added out of the whole level, because the
// area sweep ran first and took the ones inside it. spawn_world_mob's mobs are not in this list.
void remove_tracked_mobs(void) {
    for (size_t i = 0; i < nmobs; i++) {
        struct mob* m = &mobs[i];
        if (!m->tracked) continue;
        m->spawned = false;
        m->tracked = false;
    }
}
// TestTickContext.remove_entities(level, category): every mob of the category, wherever it stands.
static void remove_mob_category(const char* category) {
    for (size_t i = 0; i < nmobs; i++) {
        struct mob* m = &mobs[i];
        if (!m->spawned || strcmp(m->category, category)) continue;
        m->spawned = false;
        m->tracked = false;
    }
}
// The runner's own sweep between tests, so a test never starts from the last one's world.
void clear_mobs(void) { nmobs = 0; }
// The spawn itself, shared by spawn_mob and spawn_world_mob; track is the whole difference (#2128).
static union grug_value spawn_mob_common(const union grug_value a[], bool track, const char* name) {
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("%s: not a Level", name);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    const char* id = a[2]._string;
    const char* category = mob_category_of(id);
    if (!category) return fail("%s: \"%s\" is not a mob id.", name, id);
    struct mob* m = mob_new();
    m->x = a[3]._number;
    m->y = a[4]._number;
    m->z = a[5]._number;
    m->category = category;
    m->spawned = true;
    m->tracked = track;
    // The mob is in the world, so a settle answer taken before the spawn is out of date (#2169).
    world_written(2);
    return none();
}
static union grug_value TTC_spawn_mob(ARGS) {
    UNUSED;
    return spawn_mob_common(a, true, "TestTickContext.spawn_mob");
}
REGISTER("TestTickContext", "spawn_mob", TTC_spawn_mob);
static union grug_value TTC_spawn_world_mob(ARGS) {
    UNUSED;
    return spawn_mob_common(a, false, "TestTickContext.spawn_world_mob");
}
REGISTER("TestTickContext", "spawn_world_mob", TTC_spawn_world_mob);
static struct ent* ent_of(uint64_t id, enum kind kind) {
    struct obj* o = get_obj(id, kind);
    return o ? &ents[(size_t)o->x] : NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: ent_of is only called with an entity handle the host made, so get_obj never answers NULL
}
// The entity behind an ItemEntity receiver, or NULL after failing the call for a discarded one.
static struct ent* item_ent(uint64_t h, const char* call) {
    struct ent* e = ent_of(h, K_ITEM_ENTITY);
    if (e && e->dead) { fail("ItemEntity.%s: the item entity has been discarded", call); return NULL; }
    return e;
}
uint64_t item_entity_handle(size_t index) {
    uint64_t o = new_obj(K_ITEM_ENTITY);
    objs[o - 1].x = (double)index;
    return o;
}
// A new zeroed record at the end of the table, which may move the table.
struct ent* ent_new(void) {
    if (nents == capents) {
        capents = capents ? capents * 2 : 64;
        ents = xrealloc(ents, capents * sizeof *ents);
    }
    struct ent* e = &ents[nents++];
    memset(e, 0, sizeof *e);
    return e;
}
// The give itself: the stack goes into the first free inventory slot, and a give that finds every
// slot full drops it at the player's feet, where the runner snapped them, which is the test origin.
void give_to_player(uint64_t item_id, double count) {
    for (size_t i = 0; i < INV_SLOTS; i++)
        if (!inv[i].has) {
            inv[i].has = true; inv[i].item = item_id; inv[i].count = count; inv[i].damage = 0;
            return;
        }
    // Every slot is full, so the stack is dropped at the player's feet. A loader's own give merges a
    // stack of the same item into a held one, so only this host fills all 36 slots with 37 gives
    // (give_item_fills_inventory-Test), and the dropped entity itself is not read.
    struct ent* e = ent_new();
    e->x = origin_x; e->y = origin_y; e->z = origin_z;
    e->item = item_id; e->count = count; e->spawned = true;
}
static union grug_value hf_item_entity(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[4]._id, K_ITEM_STACK);
    if (!st) return fail("item_entity: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the stack argument, so no test can pass another object and the refusal is untaken
    struct ent* e = ent_new();
    e->x = a[1]._number; e->y = a[2]._number; e->z = a[3]._number;
    e->item = st->val._id; e->damage = st->x; e->count = st->y; e->data = (size_t)st->seed;
    // The EntityItem constructor's hop: a random -0.1 to 0.1 on x and z and 0.2 up, which the older
    // loaders store as float32. The range is what a test reads, and the draw is the level's seeded
    // random so a run is repeatable (#1586).
    e->vx = rnd_double() * 0.2 - 0.1;
    e->vy = 0.2;
    e->vz = rnd_double() * 0.2 - 0.1;
    return id(item_entity_handle(nents - 1));
}
REGISTER(NULL, "item_entity", hf_item_entity);
static union grug_value IE_stack(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "stack");
    if (!e) return none();
    size_t index = (size_t)(e - ents);
    uint64_t o = new_obj(K_ITEM_STACK);
    e = &ents[index];
    objs[o - 1].val = id(e->item);
    objs[o - 1].x = e->damage;
    objs[o - 1].y = e->count;
    objs[o - 1].seed = (uint64_t)e->data;
    // The entity's own bag, made now so that what the script writes to it stays with the entity.
    e->data = stack_data_seed(o);
    return id(o);
}
REGISTER("ItemEntity", "stack", IE_stack);
static union grug_value IE_set_stack(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "set_stack");
    if (!e) return none();
    struct obj* st = get_obj(a[1]._id, K_ITEM_STACK);
    e->item = st->val._id; e->damage = st->x; e->count = st->y; e->data = (size_t)st->seed;
    world_written(2);
    return none();
}
REGISTER("ItemEntity", "set_stack", IE_set_stack);
static union grug_value IE_discard(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "discard");
    if (!e) return none();
    e->spawned = false;
    e->dead = true;
    world_written(2);
    return none();
}
REGISTER("ItemEntity", "discard", IE_discard);
static union grug_value IE_position(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "position");
    if (!e) return none();
    double x = e->x, y = e->y, z = e->z;  // before new_obj, which may move the table
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = x; objs[v - 1].y = y; objs[v - 1].z = z;
    return id(v);
}
REGISTER("ItemEntity", "position", IE_position);
static union grug_value IE_get_data(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "get_data");
    if (!e) return none();
    size_t index = (size_t)(e - ents);
    // An entity's own bag is one of the stack bags, held beside the stack's.
    uint64_t scratch = new_obj(K_ITEM_STACK);
    objs[scratch - 1].seed = (uint64_t)ents[index].own;
    ents[index].own = stack_data_seed(scratch);
    uint64_t o = new_obj(K_STORE);
    objs[o - 1].x = (double)(ents[index].own - 1);
    return id(o);
}
REGISTER("ItemEntity", "get_data", IE_get_data);
// The host never ages an item entity, so there is no despawn to hold off.
static union grug_value IE_set_unlimited_lifetime(ARGS) {
    UNUSED;
    (void)item_ent(a[0]._id, "set_unlimited_lifetime");
    return none();
}
REGISTER("ItemEntity", "set_unlimited_lifetime", IE_set_unlimited_lifetime);
static union grug_value IE_count(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "count");
    if (!e) return none();
    return num(e->count);
}
REGISTER("ItemEntity", "count", IE_count);
static union grug_value IE_damage(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "damage");
    if (!e) return none();
    return num(e->damage);
}
REGISTER("ItemEntity", "damage", IE_damage);
static union grug_value IE_pickup_delay(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "pickup_delay");
    if (!e) return none();
    return num(e->delay);
}
REGISTER("ItemEntity", "pickup_delay", IE_pickup_delay);
static union grug_value IE_set_pickup_delay(ARGS) {
    UNUSED;
    struct ent* e = item_ent(a[0]._id, "set_pickup_delay");
    if (!e) return none();
    e->delay = a[1]._number;
    return none();
}
REGISTER("ItemEntity", "set_pickup_delay", IE_set_pickup_delay);
static union grug_value IE_entity(ARGS) {
    UNUSED;
    struct obj* o = get_obj(a[0]._id, K_ITEM_ENTITY);
    if (!o) return fail("ItemEntity.entity: not an ItemEntity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    double idx = o->x;  // before new_obj, which may move the table
    uint64_t n = new_obj(K_ENTITY);
    objs[n - 1].x = idx;
    return id(n);
}
REGISTER("ItemEntity", "entity", IE_entity);
// The item entity's own position (mining_well_drop-Test and item_entity_position-Test): the drop's
// placement, which the level's item queries cannot answer because they take the entity's
// quarter-block box. The EntityItem constructor keeps the position it was given and only sets the
// item's motion, so the answer is that point until the game ticks the item.
static union grug_value TTC_item_entity_position(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[1]._id, K_ITEM_ENTITY);
    if (!e) return fail("TestTickContext.item_entity_position: not an ItemEntity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    double x = e->x, y = e->y, z = e->z;  // before new_obj, which may move the table
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = x; objs[v - 1].y = y; objs[v - 1].z = z;
    return id(v);
}
REGISTER("TestTickContext", "item_entity_position", TTC_item_entity_position);
static union grug_value Entity_set_delta_movement(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ENTITY);
    struct obj* v = get_obj(a[1]._id, K_VEC3);
    if (!e) return fail("Entity.set_delta_movement: not an Entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    if (!v) return fail("Entity.set_delta_movement: not a Vec3");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the vector argument, so no test can pass another object and the refusal is untaken
    e->vx = v->x; e->vy = v->y; e->vz = v->z;
    return none();
}
REGISTER("Entity", "set_delta_movement", Entity_set_delta_movement);
static union grug_value Entity_get_delta_movement(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ENTITY);
    if (!e) return fail("Entity.get_delta_movement: not an Entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    double vx = e->vx, vy = e->vy, vz = e->vz;  // before new_obj, which may move the table
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = vx; objs[v - 1].y = vy; objs[v - 1].z = vz;
    return id(v);
}
REGISTER("Entity", "get_delta_movement", Entity_get_delta_movement);
static union grug_value Entity_spawn(ARGS) {
    UNUSED;
    struct ent* e = ent_of(a[0]._id, K_ENTITY);
    if (!e) return fail("Entity.spawn: not an Entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the entity argument, so no test can pass another object and the refusal is untaken
    if (e->spawned) stubbed = true;
    e->spawned = true;
    return none();
}
REGISTER("Entity", "spawn", Entity_spawn);

// The spawned item entities within the radius of a point, the first one's index in *first. When
// item_id is non-zero only the entities carrying that item count, whatever the item's damage, which
// is Level.count_item_entities_of (count_item_entities_of-Test, autocrafting_table_pipe-Test).
static double items_near(const union grug_value a[], size_t* first, uint64_t item_id) {
    double n = 0;
    for (size_t i = 0; i < nents; i++) {
        double dx = ents[i].x - a[1]._number, dy = ents[i].y - a[2]._number, dz = ents[i].z - a[3]._number;
        if (!ents[i].spawned || !(sqrt(dx * dx + dy * dy + dz * dz) <= a[4]._number)) continue;
        if (item_id && ents[i].item != item_id) continue;
        if (n == 0) *first = i;
        n++;
    }
    return n;
}
static union grug_value Level_count_item_entities(ARGS) {
    UNUSED;
    size_t first = 0;
    return num(items_near(a, &first, 0));
}
REGISTER("Level", "count_item_entities", Level_count_item_entities);
// The version the host models, and the chunks its one player anchors: 17 by 17 chunks within 8
// chunks of the player, the 289 the game counts for one player alone. The contract's one-player
// examples come from that count, 79, 16 and 5 for Beta's 70, 15 and 5 over 256.
#define HOST_MOB_CAP_RULE MOB_CAP_BETA_1_7_3
#define HOST_MOB_CAP_CHUNKS 289
// Whether one version's game has the category, Level.has_mob_category's answer and what the calls
// that take a category refuse by. Every version has all three except Alpha, which has monsters and
// animals but no water mobs.
bool mob_has_category(enum mob_cap_rule rule, const char* category) {
    if (!is_mob_category(category)) return false;
    if (rule != MOB_CAP_ALPHA) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host models Beta 1.7.3, so the rule is never Alpha
    return strcmp(category, "water") != 0;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the rule above is always Beta, so this line never runs
}
// Level.get_mob_cap's arithmetic (#1252): the category's base cap times the number of chunks within
// 8 chunks of any player, divided down as the game's integer division does. Alpha's 200 for hostile
// and 15 for passive are flat, whatever the players; Beta 1.7.3 and 1.2.5 divide their 70, 15 and 5
// by 256; 1.20.6 divides its 70, 10 and 5 by 289, which is 17 squared. Water's base cap is 5 on every
// version that has water mobs, and 0 on Alpha, which refuses the category before this helper is
// reached.
double mob_cap_of(enum mob_cap_rule rule, const char* category, long chunks) {
    // Alpha 1.1.2_01's flat caps, which take no chunk count.
    if (rule == MOB_CAP_ALPHA)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host models Beta 1.7.3, so the Alpha rule is never asked
        return !strcmp(category, "hostile") ? 200 : (!strcmp(category, "passive") ? 15 : 0);  // SMOKETEST_EXCL@2026-12-08T02:41Z: the Alpha rule is never asked, so its caps never run
    // 1.20.6's 70, 10 and 5 over the 289 chunks one player alone anchors.
    if (rule == MOB_CAP_1_20_6)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host models Beta 1.7.3, so the 1.20.6 rule is never asked
        return (!strcmp(category, "hostile") ? 70 : (!strcmp(category, "passive") ? 10 : 5)) * chunks / 289;  // SMOKETEST_EXCL@2026-12-08T02:41Z: the 1.20.6 rule is never asked, so its caps never run
    // Beta 1.7.3 and 1.2.5's 70, 15 and 5 over 256, the rule the host answers by.
    return (!strcmp(category, "hostile") ? 70 : (!strcmp(category, "passive") ? 15 : 5)) * chunks / 256;
}
// Level.count_mobs (#1252): the spawned mobs of one category. The category names are checked as the
// contract checks them, so an unknown one is an error rather than an empty count.
static union grug_value Level_count_mobs(ARGS) {
    UNUSED;
    const char* category = a[1]._string;
    if (!is_mob_category(category)) {
        return fail("Level.count_mobs: The category has to be one of hostile, passive, water, and was \"%s\".", category);
    }
    size_t count = 0;
    for (size_t i = 0; i < nmobs; i++)
        if (mobs[i].spawned && !strcmp(mobs[i].category, category)) count++;
    return num((double)count);
}
REGISTER("Level", "count_mobs", Level_count_mobs);
// Level.get_mob_cap (#1252): the spawner's own bound for a category, which it compares
// Level.count_mobs with before it lets the category spawn. The comparison differs per version: Alpha
// and 1.20.6 let a category spawn only while its count is below this, and Beta 1.7.3 and 1.2.5 only
// while it is at most this, which is why a test that wants a count that holds fills to one more than
// the cap. An unknown name is reported rather than answered with 0, and so is water on Alpha, which
// has no water mobs.
static union grug_value Level_get_mob_cap(ARGS) {
    UNUSED;
    const char* category = a[1]._string;
    if (!is_mob_category(category)) {
        return fail("Level.get_mob_cap: The category has to be one of hostile, passive, water, and was \"%s\".", category);
    }
    if (!mob_has_category(HOST_MOB_CAP_RULE, category)) return fail("Level.get_mob_cap: This version of the game has no \"%s\" mobs, which Level.has_mob_category tells beforehand.", category);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: only a1.1.2_01-ornithe lacks water mobs, and the host models neither it nor 1.20.6
    return num(mob_cap_of(HOST_MOB_CAP_RULE, category, HOST_MOB_CAP_CHUNKS));
}
REGISTER("Level", "get_mob_cap", Level_get_mob_cap);
// Level.has_mob_category (#1252): whether this version of the game has the category, so a mod that
// lists the categories shows only the ones that exist. Every version has all three except Alpha.
static union grug_value Level_has_mob_category(ARGS) {
    UNUSED;
    return boolean(mob_has_category(HOST_MOB_CAP_RULE, a[1]._string));
}
REGISTER("Level", "has_mob_category", Level_has_mob_category);
// The item is at a[5], after the point and the radius the shared sweep reads.
static union grug_value Level_count_item_entities_of(ARGS) {
    UNUSED;
    if (!get_obj(a[5]._id, K_ITEM)) return fail("Level.count_item_entities_of: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    size_t first = 0;
    return num(items_near(a, &first, a[5]._id));
}
REGISTER("Level", "count_item_entities_of", Level_count_item_entities_of);
static union grug_value Level_find_item_entity(ARGS) {
    UNUSED;
    size_t first = 0;
    double n = items_near(a, &first, 0);
    uint64_t o = new_obj(K_OPTION);
    if (n > 0) {
        objs[o - 1].has = true;
        uint64_t ie = new_obj(K_ITEM_ENTITY);
        objs[ie - 1].x = (double)first;
        objs[o - 1].val = id(ie);
    }
    return id(o);
}
REGISTER("Level", "find_item_entity", Level_find_item_entity);
static union grug_value Level_get_item_entity(ARGS) {
    UNUSED;
    double want = a[5]._number;
    uint64_t o = new_obj(K_OPTION);
    double seen = 0;
    for (size_t i = 0; i < nents; i++) {
        double dx = ents[i].x - a[1]._number, dy = ents[i].y - a[2]._number, dz = ents[i].z - a[3]._number;
        if (!ents[i].spawned || !(sqrt(dx * dx + dy * dy + dz * dz) <= a[4]._number)) continue;
        if (seen++ != want) continue;
        uint64_t ie = item_entity_handle(i);
        objs[o - 1].has = true;
        objs[o - 1].val = id(ie);
        break;
    }
    return id(o);
}
REGISTER("Level", "get_item_entity", Level_get_item_entity);

// TestTickContext.remove_entities (#1252): takes every entity of one kind out of the whole level, so
// a test starts from a world with none of them, and Level.count_mobs (or Level.count_item_entities)
// answers 0 afterwards. "item" goes through the same removal the room build's sweep uses, so the
// items are gone without a drop; a mob category goes through the store spawn_mob fills, and takes
// the mobs the game's own spawner added and the ones spawn_mob added alike.
// The toy host has no client half, so the joined client the contract mentions is not modelled.
static union grug_value TTC_remove_entities(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.remove_entities: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    const char* kind = a[2]._string;
    if (!strcmp(kind, "item")) {
        remove_item_entities();
        // The removed entities are gone from the world, so a settle answer taken before the
        // removal is out of date (#2169).
        world_written(2);
        return none();
    }
    if (is_mob_category(kind)) {
        remove_mob_category(kind);
        world_written(2);
        return none();
    }
    return fail("TestTickContext.remove_entities: The category has to be one of hostile, passive, water, and was \"%s\".", kind);
}
REGISTER("TestTickContext", "remove_entities", TTC_remove_entities);
// drop_inventory empties the block entity's slots into item entities (inventory-Test, adapter_branches-Test,
// test_box_clears_dropped_item-Test). 1.2.5 and the Ornithe and StationAPI adapters spawn one entity per slot at the
// given position, which is what this does; 1.20.6's Containers.dropContents splits a stack into random pieces and
// scatters them over the block, so the count and place of the entities are the game's there. The toy declares
// itself loader_name "smoketest", which is not 1.20.6, so a test takes the older versions' branch and expects
// this one entity per slot, which is what it gets.
static union grug_value hf_drop_inventory(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_LEVEL)) return fail("drop_inventory: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long p[3];
    pos_arg(a, p);
    struct be* b = be_at(p[0], p[1], p[2]);
    if (!b) return fail("drop_inventory: there is no block entity with an inventory at that position");
    for (size_t i = 0; i < b->nslots; i++) {
        if (!b->slots[i].has) continue;
        struct ent* e = ent_new();
        e->x = a[1]._number; e->y = a[2]._number; e->z = a[3]._number;
        e->item = b->slots[i].item; e->damage = b->slots[i].damage; e->count = b->slots[i].count; e->data = b->slots[i].data;
        e->spawned = true;
        b->slots[i].has = false; b->slots[i].count = 0; b->slots[i].damage = 0;
    }
    return none();
}
REGISTER(NULL, "drop_inventory", hf_drop_inventory);

// break_block breaks the block's own block and leaves its item unless its init() called
// set_drops_nothing (drops_nothing-Test, frame_break-Test). The toy world has no player, no tool and no
// drop chance, so the drop is always the block's own item, which is what the game's own break yields
// for a grug block. The drop lands at the block's centre; the game scatters it a little within the
// block, which no committed test reads. Air does nothing, as it does in the game.
static bool block_drops_nothing(const char* name) {
    for (size_t i = 0; i < nblockdefs; i++)
        if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].drops_nothing;
    return false;
}
static union grug_value TTC_break_block(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a + 1, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    // A cell no test wrote reads as air, which is how Level.get_block and Level.is_air answer it.
    const char* name = b ? b->name : "minecraft:air";
    if (!strcmp(name, "minecraft:air")) return none();
    bool drop = !block_drops_nothing(name);
    // vanilla loot table, so what the game leaves there is not known here.
    if (strncmp(name, "grug:", 5)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: this host models no vanilla loot table, so a vanilla block a test breaks cannot be answered and no committed test breaks one
    if (drop) {
        // The item id must outlive the write below, which frees the name it is looked up by, so the
        // name goes into the test's arena first.
        uint64_t item = item_named(keep(xstrdup(name)));
        struct ent* e = ent_new();
        e->x = (double)p[0] + 0.5; e->y = (double)p[1] + 0.5; e->z = (double)p[2] + 0.5;
        e->item = item; e->count = 1; e->spawned = true;
    }
    on_block_break(p[0], p[1], p[2]);
    set_block(p[0], p[1], p[2], "minecraft:air");
    world_written(2);  // a removed block is work the frames counted so far have not seen
    on_block_placed(p[0], p[1], p[2], "minecraft:air");
    return none();
}
REGISTER("TestTickContext", "break_block", TTC_break_block);

// Level.get_block_drop (#2031): what breaking the block would leave, as BuildCraftBlockUtil's
// getItemStackFromBlock reads it. Air, a position outside the world, and a block that declares no
// drop answer an empty Option. A position that is not finite, and a position in a chunk the toy level
// does not hold, are reported instead: the real call refuses both, so no loader floors a NaN into an
// unrelated block or loads a chunk to answer a query. A grug block answers its own item, count 1 and
// damage 0, which is
// what its init() and the game's own break yield. The vanilla table below is the drop path of the
// blocks committed tests read, in the reference's order (item id first, then count): stone answers
// cobblestone, cobblestone and iron ore answer themselves, coal ore one coal, clay four clay balls,
// redstone ore four or five redstone drawn from the host's own random, and glass nothing. A
// bookshelf answers three books on 1.2.5 and 1.20.6 and nothing on Alpha and Beta, whose own drop
// path answers a count of 0; the toy is not either of the two later loaders, so it answers the
// count-0 arm a test's else branch expects. Any other vanilla block is STUBBED, since the toy host
// keeps no loot table, exactly as break_block does.
struct vanilla_drop { const char* block; const char* item; int count; bool random_count; };
static const struct vanilla_drop vanilla_drops[] = {
    {"minecraft:stone", "minecraft:cobblestone", 1, false},
    {"minecraft:cobblestone", "minecraft:cobblestone", 1, false},
    {"minecraft:iron_ore", "minecraft:iron_ore", 1, false},
    {"minecraft:coal_ore", "minecraft:coal", 1, false},
    {"minecraft:clay", "minecraft:clay_ball", 4, false},
    {"minecraft:redstone_ore", "minecraft:redstone", 4, true},  // 4 + nextInt(2) in 1.2.5
    {"minecraft:glass", NULL, 0, false},
    {"minecraft:bookshelf", NULL, 0, false},  // 3 books on 1.2.5 and 1.20.6, nothing on Alpha and Beta
    {"minecraft:water", NULL, 0, false},  // a liquid has no drop; the well digs it, so the entry answers nothing
    {"minecraft:flowing_water", NULL, 0, false},
};
static uint64_t make_block_drop(const char* item, int count, int damage) {
    uint64_t d = new_obj(K_BLOCKDROP);
    objs[d - 1].str = keep(xstrdup(item));
    objs[d - 1].x = (double)count;
    objs[d - 1].y = (double)damage;
    return d;
}
static union grug_value option_of_drop(uint64_t drop) {
    uint64_t o = new_obj(K_OPTION);
    objs[o - 1].has = true;
    objs[o - 1].val = id(drop);
    return id(o);
}
// The chunks the toy level holds: within 128 of the origin's chunk in x and z together, which is
// more than any fixture reaches and far less than the position a test asks about to see the
// refusal. A real level answers the same question from its chunk store, where the answer is
// whatever it has loaded (#2031).
#define TOY_LOADED_CHUNKS 128
bool toy_chunk_loaded(long x, long z) {
    long origin_chunk_x = (long)floor(origin_x) >> 4;
    long origin_chunk_z = (long)floor(origin_z) >> 4;
    long chunks_away = labs((x >> 4) - origin_chunk_x) + labs((z >> 4) - origin_chunk_z);
    if (chunks_away > TOY_LOADED_CHUNKS) return false;
    return true;
}
static union grug_value Level_get_block_drop(ARGS) {
    UNUSED;
    // The real call refuses a position that is not finite before any loader floors it, so the toy
    // refuses it too and with the same message (blockDropProblem in HostFunctions). The toy has no
    // height limit of its own: its blocks stand anywhere in the sparse list, so a position below a
    // loader's world is simply air here, which is the empty answer the loaders give it as well.
    for (int i = 0; i < 3; i++) {
        if (!isfinite(a[1 + i]._number)) {
            return fail("Level.get_block_drop: The position has to be finite, and was (%g, %g, %g).", a[1]._number, a[2]._number, a[3]._number);
        }
    }
    long p[3];
    pos_arg(a, p);
    if (!toy_chunk_loaded(p[0], p[2])) {
        return fail("Level.get_block_drop: the chunk at %ld, %ld is not loaded, so the block there is unknown.", p[0] >> 4, p[2] >> 4);
    }
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? b->name : "minecraft:air";
    if (!strcmp(name, "minecraft:air")) return id(new_obj(K_OPTION));
    if (block_drops_nothing(name)) return id(new_obj(K_OPTION));
    if (!strncmp(name, "grug:", 5)) {
        struct blockdef* def = blockdef_named(name);
        return option_of_drop(make_block_drop(name, def && def->slab && b->meta == 2 ? 2 : 1, 0));
    }
    for (size_t i = 0; i < sizeof vanilla_drops / sizeof vanilla_drops[0]; i++) {
        if (strcmp(vanilla_drops[i].block, name)) continue;
        if (!vanilla_drops[i].item) return id(new_obj(K_OPTION));
        int count = vanilla_drops[i].count;
        if (vanilla_drops[i].random_count) count += rnd_next_int(2);
        return option_of_drop(make_block_drop(vanilla_drops[i].item, count, 0));
    }
    // block_drop_vanilla_unknown-Test digs a vanilla block this table does not name. This host
    // models no loot table, so what the game leaves there is not known here and the run is STUBBED.
    stubbed = true;
    return id(new_obj(K_OPTION));
}
REGISTER("Level", "get_block_drop", Level_get_block_drop);

// TestTickContext.force_gc (#1586, #2223): the game asks the JVM for a full collection so a host
// entity a test dropped is gone before the next assertion instead of at some GC the test cannot
// control. This host frees a dropped block entity at the end of the call that dropped it, so by the
// time a test's tick reaches here there is nothing left for a collection to release and nothing is
// owed. The two committed callers observe none of it: hot_reload_entity_removed checks that the
// block is gone and that a hot reload of its removed entity does not crash, self_destruct_level
// checks that a block entity which removed its own block keeps using its Level, and neither reads
// whether an entity survived a collection. The deterministic proof that a removed block entity
// releases the host entities it rooted is core's GrugEntityRootTest, which drives a real collection.
// So the call answers, with no stub, because the game's collection has no work this host withholds.
static union grug_value TTC_force_gc(ARGS) {
    UNUSED;
    return none();
}
REGISTER("TestTickContext", "force_gc", TTC_force_gc);

// Test only: the size the smoketest's benchmark mode was started with (#3104), so one benchmark
// file builds its scenario at every size the harness asks for. A game host runs no benchmark mode
// yet, so its implementation answers 0 and a scenario builds nothing there.
// SMOKETEST_EXCL_START@2026-12-09T02:53Z: only a -Benchmark.grug file calls this entry, and the coverage run runs tests, so no mods/coverage test reaches it
static union grug_value TTC_benchmark_size(ARGS) { UNUSED; return num(bench_size); }
REGISTER("TestTickContext", "benchmark_size", TTC_benchmark_size);
// SMOKETEST_EXCL_STOP@2026-12-09T02:53Z

static struct modfile* modfiles;
static size_t nmodfiles, capmodfiles;
void clear_mod_files(void) { nmodfiles = 0; }
struct modfile* modfile_of(const char* path, bool create) {
    for (size_t i = 0; i < nmodfiles; i++) if (!strcmp(modfiles[i].path, path)) return &modfiles[i];
    if (!create) return NULL;
    if (nmodfiles == capmodfiles) { capmodfiles = capmodfiles ? capmodfiles * 2 : 8; modfiles = xrealloc(modfiles, capmodfiles * sizeof *modfiles); }
    modfiles[nmodfiles] = (struct modfile){keep(xstrdup(path)), "normal", 0, 0, 0, false, false};
    return &modfiles[nmodfiles++];
}
// Whether a change to path is one a loader reloads for: a client resource under <mod>/assets/. A
// path naming the assets directory itself is a directory, which set_mod_file_state cannot disturb
// (the real call writes the file and fails), so counting it would model a call no test can make.
static bool modfile_reloads(const char* path) {
    const char* slash = strchr(path, '/');
    if (!slash) return false;
    return !strncmp(slash + 1, "assets/", 7);
}
// The host counts the reload a step after the change, which is what a single-player client sees: a
// loader finishes its reload after the tick that changed the file, and every committed waiter reads
// the count on a later tick than the change, so the step costs no test anything. A reload that
// answers a batch credits each path in it once, which is why changes to one path on one tick count
// one reload.
static void modfile_flush_reloads(struct modfile* m) {
    if (m->pending && cur_tick > m->pending_tick) { m->reloads += 1; m->pending = false; }
}
static union grug_value TTC_set_mod_file_state(ARGS) {
    UNUSED;
    const char* path = a[1]._string; const char* state = a[2]._string;
    bool normal = !strcmp(state, "normal"), deleted = !strcmp(state, "deleted");
    if (!normal && !deleted && strcmp(state, "invalid") && strcmp(state, "no_trailing_newline") && strcmp(state, "swapped"))
        return fail("TestTickContext.set_mod_file_state: java.lang.IllegalArgumentException: Unknown mod file state '%s'. Expected \"normal\", \"invalid\", \"no_trailing_newline\", \"deleted\" or \"swapped\".", state);
    char full[4096];
    snprintf(full, sizeof full, "%s/%s", g_mods_dir, path);
    if (!normal && !deleted && access(full, R_OK) != 0) return fail("TestTickContext.set_mod_file_state: java.nio.file.NoSuchFileException: %s", full);
    struct modfile* m = modfile_of(path, true);
    modfile_flush_reloads(m);
    if (normal && !m->disturbed) return none();  // nothing disturbed the file, so nothing is put back
    m->state = keep(xstrdup(state));
    m->disturbed = !normal;
    m->changes++;
    if (modfile_reloads(path)) { m->pending = true; m->pending_tick = cur_tick; }
    // A swapped or deleted Overlay file drops its script, and GrugOwnedScreens.scriptDropped ends
    // every screen the script made and asks screen_closed once on the one that was on top. The
    // smoketest runs no reload, so this drop is the only part of one a screen test can see.
    if (!normal && (!strcmp(state, "swapped") || deleted)) mod_screen_close_open();
    return none();
}
REGISTER("TestTickContext", "set_mod_file_state", TTC_set_mod_file_state);
static union grug_value TTC_hot_reload_count(ARGS) {
    UNUSED;
    struct modfile* m = modfile_of(a[1]._string, false);
    return num(m ? m->changes : 0);
}
REGISTER("TestTickContext", "hot_reload_count", TTC_hot_reload_count);
// TestTickContext.reload_count (#1548): the loader finishes a reload a step after the engine reports
// the change, so this count rises on a later tick than hot_reload_count. The smoketest runs no
// loader pipeline, so it counts one finished reload for each change to a client resource, which is
// what every committed reader waits on, and answers the count rather than marking the run STUBBED.
static union grug_value TTC_reload_count(ARGS) {
    UNUSED;
    struct modfile* m = modfile_of(a[1]._string, false);
    if (m) modfile_flush_reloads(m);
    return num(m ? m->reloads : 0);
}
REGISTER("TestTickContext", "reload_count", TTC_reload_count);

struct gui* guis;
size_t nguis, capguis;
bool screen_is_open;
enum screen_kind screen_kind;
size_t screen_gui;
uint64_t screen_be;
// The name of the GUI text field that holds the keyboard, or "" for none.
char field_focus[64];
void clear_guis(void) { field_focus[0] = 0; nguis = 0; screen_is_open = false; screen_kind = SCREEN_NONE; carried_has = false; }

// Why Color.rgba refuses these values (the Java colorProblem message), or false when each is a whole number from 0 to 255.
bool color_problem(double r, double g, double b, double a, char* out, size_t cap) {
    double v[4] = {r, g, b, a};
    bool ok = true;
    for (int i = 0; i < 4; i++) if (!(v[i] >= 0 && v[i] <= 255) || v[i] != floor(v[i])) ok = false;
    if (ok) return false;
    char t[4][400];
    for (int i = 0; i < 4; i++) number_text(v[i], t[i], sizeof t[i]);
    snprintf(out, cap, "Each value has to be a whole number from 0 to 255, and the values were %s, %s, %s and %s.", t[0], t[1], t[2], t[3]);
    return true;
}
// Color.getRGB: each channel is Java's (int) cast of the grug number, so a fraction is dropped and a
// value out of range saturates, where a raw C cast of the same double is undefined behaviour. The
// three ints are then packed with Java's 32-bit wrap, so the low 24 bits are the color.
static int32_t color_bits(double r, double g, double b) {
    uint32_t ur = (uint32_t) java_int(r), ug = (uint32_t) java_int(g), ub = (uint32_t) java_int(b);
    return (int32_t) ((ur << 16) | (ug << 8) | ub);
}
// The color object carries its 24-bit rgb in x, which is what Widget.set_text_colour and
// ListRowResponse.set_text_colour read, as the host reads Color.getRGB.
static union grug_value Color_rgb(ARGS) { UNUSED; uint64_t o = new_obj(K_COLOR); objs[o - 1].x = (double) color_bits(a[0]._number, a[1]._number, a[2]._number); return id(o); }
REGISTER("Color", "rgb", Color_rgb);
static union grug_value Color_rgba(ARGS) {
    UNUSED;
    char msg[2048];
    if (color_problem(a[0]._number, a[1]._number, a[2]._number, a[3]._number, msg, sizeof msg)) return fail("Color.rgba: %s", msg);
    uint64_t o = new_obj(K_COLOR);
    objs[o - 1].x = (double) color_bits(a[0]._number, a[1]._number, a[2]._number);
    return id(o);
}
REGISTER("Color", "rgba", Color_rgba);
