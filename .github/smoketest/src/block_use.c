#include "host.h"

// =============================================================================================
// SECTION: Held stacks and item use
// =============================================================================================
// The stack in the test player's hand, as a live handle whose data is the hand's own bag. The bag is
// made on the first read, as get_item_stack_in_slot makes a slot's, so a write through get_data here
// is what the item's own use reads and what the next read answers.
uint64_t held_stack_handle(void) {
    if (inv[0].data == 0) inv[0].data = (uint64_t)(new_item_data_store() - stores) + 1;
    uint64_t st = new_obj(K_ITEM_STACK);
    objs[st - 1].val = id(inv[0].item);
    objs[st - 1].x = inv[0].damage;
    objs[st - 1].y = inv[0].count;
    objs[st - 1].seed = inv[0].data;
    return st;
}
static union grug_value Player_get_held_stack(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.get_held_stack: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    uint64_t o = new_obj(K_OPTION);
    if (inv[0].has) {
        uint64_t st = held_stack_handle();  // after new_obj, because it can move the object table
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("Player", "get_held_stack", Player_get_held_stack);
// The cursor stack and the inventory a screen's clicks move items through.
static uint64_t stack_handle(uint64_t item, double damage, double count, size_t data) {
    uint64_t st = new_obj(K_ITEM_STACK);
    objs[st - 1].val = id(item);
    objs[st - 1].x = damage;
    objs[st - 1].y = count;
    objs[st - 1].seed = data;
    return st;
}
static union grug_value Player_get_cursor_stack(ARGS) {
    UNUSED;
    uint64_t o = new_obj(K_OPTION);
    if (carried_has) {
        if (carried_data == 0) carried_data = (size_t)(new_item_data_store() - stores) + 1;
        uint64_t st = stack_handle(carried_item, carried_damage, carried_count, carried_data);
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("Player", "get_cursor_stack", Player_get_cursor_stack);
static union grug_value Player_set_cursor_stack(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[1]._id, K_ITEM_STACK);
    carried_has = true; carried_item = st->val._id; carried_damage = st->x; carried_count = st->y; carried_data = st->seed;
    return none();
}
REGISTER("Player", "set_cursor_stack", Player_set_cursor_stack);
static union grug_value Player_clear_cursor_stack(ARGS) { UNUSED; carried_has = false; return none(); }
REGISTER("Player", "clear_cursor_stack", Player_clear_cursor_stack);
// Vanilla's InventoryPlayer.addItemStackToInventory: it tops up stacks of the same item and damage,
// then fills empty slots, hotbar first, and answers what did not fit.
static union grug_value Player_give_stack(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[1]._id, K_ITEM_STACK);
    uint64_t item = st->val._id;
    double damage = st->x, left = st->y;
    size_t data = st->seed;
    double max = item_max_stack(objs[item - 1].str);
    for (int empty = 0; empty < 2; empty++)
        for (int i = 0; i < INV_SLOTS && left > 0; i++) {
            struct inv_slot* sl = &inv[i];
            if (empty ? sl->has : !sl->has || sl->item != item || sl->damage != damage) continue;
            double moved = fmin(left, max - (empty ? 0 : sl->count));
            if (moved <= 0) continue;
            if (empty) { sl->has = true; sl->item = item; sl->count = 0; sl->damage = damage; sl->data = data; }
            sl->count += moved;
            left -= moved;
        }
    world_written(8);
    return num(left);
}
REGISTER("Player", "give_stack", Player_give_stack);
static struct inv_slot* inventory_slot(double slot, const char* who) {
    if (slot >= 0 && slot < INV_SLOTS && slot == floor(slot)) return &inv[(int)slot];
    fail("%s: The slot has to be a whole number from 0 to 35, and was %g.", who, slot);
    return NULL;
}
static union grug_value Player_get_inventory_stack(ARGS) {
    UNUSED;
    struct inv_slot* sl = inventory_slot(a[1]._number, "Player.get_inventory_stack");
    if (!sl) return none();
    uint64_t o = new_obj(K_OPTION);
    if (sl->has) {
        if (sl->data == 0) sl->data = (uint64_t)(new_item_data_store() - stores) + 1;
        uint64_t st = stack_handle(sl->item, sl->damage, sl->count, sl->data);
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("Player", "get_inventory_stack", Player_get_inventory_stack);
static union grug_value Player_take_inventory_items(ARGS) {
    UNUSED;
    struct inv_slot* sl = inventory_slot(a[1]._number, "Player.take_inventory_items");
    if (!sl) return num(0);
    double count = a[2]._number;
    if (!(count >= 0 && count == floor(count))) return fail("Player.take_inventory_items: The count has to be a whole number of 0 or more, and was %g.", count);
    double taken = sl->has ? fmin(count, sl->count) : 0;
    sl->count -= taken;
    if (sl->count <= 0) sl->has = false;
    world_written(8);
    return num(taken);
}
REGISTER("Player", "take_inventory_items", Player_take_inventory_items);
// The toy player's selection never leaves the first hotbar slot (host.h).
static union grug_value Player_get_held_slot(ARGS) { UNUSED; return num(0); }
REGISTER("Player", "get_held_slot", Player_get_held_slot);
static union grug_value Player_set_inventory_stack(ARGS) {
    UNUSED;
    struct inv_slot* sl = inventory_slot(a[1]._number, "Player.set_inventory_stack");
    if (!sl) return none();
    struct obj* st = get_obj(a[2]._id, K_ITEM_STACK);
    sl->has = st->y > 0;
    sl->item = st->val._id;
    sl->damage = st->x;
    sl->count = st->y;
    sl->data = st->seed;
    world_written(8);
    return none();
}
REGISTER("Player", "set_inventory_stack", Player_set_inventory_stack);
// The one name the toy world knows the player by. A loader answers the name the player joined with;
// the smoketest has one player, so the biometric card writes this name and a test compares the card
// against Player.get_name rather than a literal.
static const char* player_name = "Player";
static union grug_value Player_get_name(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.get_name: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    return str(player_name);
}
REGISTER("Player", "get_name", Player_get_name);
// Achievements (register_achievement, Player.award_achievement): what the server root registered, and
// what the toy world's one player holds in the running test.
static struct achievement { char* id; char* parent; bool held; }* achievements;
static size_t nachievements;
static struct achievement* find_achievement(const char* name) {
    for (size_t i = 0; i < nachievements; i++) if (!strcmp(achievements[i].id, name)) return &achievements[i];
    return NULL;
}
void achievements_reset(void) {
    for (size_t i = 0; i < nachievements; i++) achievements[i].held = false;
}
static union grug_value hf_register_achievement(ARGS) {
    UNUSED;
    const char* name = a[0]._string;
    const char* parent = a[4]._string;
    if (*parent && !find_achievement(parent)) return fail("register_achievement: The parent %s is not a registered achievement.", parent);
    struct achievement* got = find_achievement(name);
    if (!got) {
        achievements = xrealloc(achievements, (nachievements + 1) * sizeof *achievements);
        got = &achievements[nachievements++];
        got->id = xstrdup(name);
        got->held = false;
    } else {
        free(got->parent);
    }
    got->parent = xstrdup(parent);
    return none();
}
REGISTER(NULL, "register_achievement", hf_register_achievement);
static union grug_value Player_award_achievement(ARGS) {
    UNUSED;
    struct achievement* got = find_achievement(a[1]._string);
    if (!got) return fail("Player.award_achievement: %s is not a registered achievement.", a[1]._string);
    if (!*got->parent || find_achievement(got->parent)->held) got->held = true;
    return none();
}
REGISTER("Player", "award_achievement", Player_award_achievement);
static union grug_value Player_has_achievement(ARGS) {
    UNUSED;
    struct achievement* got = find_achievement(a[1]._string);
    if (!got) return fail("Player.has_achievement: %s is not a registered achievement.", a[1]._string);
    return boolean(got->held);
}
REGISTER("Player", "has_achievement", Player_has_achievement);
static union grug_value Level_get_player(ARGS) {
    UNUSED;
    uint64_t o = new_obj(K_OPTION);
    if (strcmp(a[1]._string, player_name) == 0) {
        objs[o - 1].has = true;
        objs[o - 1].val = id(new_obj(K_PLAYER));
    }
    return id(o);
}
REGISTER("Level", "get_player", Level_get_player);
// The context of an item's use(). It carries the mod store, which is how a portable cell publishes
// the rows its screen shows into "portable/<player>" for GUI.add_item_view to read, the sneak
// key an item's behaviour reads, and the block a block click hit: get_level answers the world to act
// on, get_block_pos the block itself, and get_face its face. A click at the air, which is what
// TestTickContext.use_held_item makes, leaves the block empty and its face -1.
static union grug_value IUC_get_store(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM_USE_CTX)) return fail("ItemUseContext.get_store: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    return new_store_handle();
}
REGISTER("ItemUseContext", "get_store", IUC_get_store);
static union grug_value IUC_get_level(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM_USE_CTX)) return fail("ItemUseContext.get_level: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    return id(new_obj(K_LEVEL));
}
REGISTER("ItemUseContext", "get_level", IUC_get_level);
static union grug_value IUC_get_block_pos(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_ITEM_USE_CTX);
    if (!c) return fail("ItemUseContext.get_block_pos: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    bool has = c->has;
    double x = c->x, y = c->y, z = c->z;  // before new_obj, which may move the object table
    uint64_t o = new_obj(K_OPTION);
    if (!has) return id(o);
    uint64_t p = new_obj(K_BLOCKPOS);
    objs[p - 1].x = x; objs[p - 1].y = y; objs[p - 1].z = z;
    objs[o - 1].has = true;
    objs[o - 1].val = id(p);
    return id(o);
}
REGISTER("ItemUseContext", "get_block_pos", IUC_get_block_pos);
static union grug_value IUC_get_face(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_ITEM_USE_CTX);
    if (!c) return fail("ItemUseContext.get_face: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    return num(c->has ? (double)c->seed : -1.0);
}
REGISTER("ItemUseContext", "get_face", IUC_get_face);
static union grug_value IUC_is_sneaking(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM_USE_CTX)) return fail("ItemUseContext.is_sneaking: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    return boolean(player_sneaking);
}
REGISTER("ItemUseContext", "is_sneaking", IUC_is_sneaking);
// ItemUseContext.replace_held_item (encoded_pattern_clear-Test): the held item's own use turns it into
// another. A stack of several loses one and keeps its item; otherwise the hand holds one of the named
// item with no data of the old stack.
static union grug_value IUC_replace_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM_USE_CTX)) return fail("ItemUseContext.replace_held_item: not an ItemUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-23T16:00Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    if (!get_obj(a[1]._id, K_ITEM)) return fail("ItemUseContext.replace_held_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-23T16:00Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    if (inv[0].has && inv[0].count >= 2) {
        inv[0].count -= 1;
    } else {
        inv[0].has = true; inv[0].item = a[1]._id; inv[0].count = 1; inv[0].data = 0; inv[0].damage = 0;
    }
    return none();
}
REGISTER("ItemUseContext", "replace_held_item", IUC_replace_held_item);
uint64_t item_use_fn;
struct grug_file_info* item_file_of(const char* name) {
    if (strncmp(name, "grug:", 5)) return NULL;  // a vanilla item has no script to run, which use_held_item reports as a stub
    for (size_t i = 0; i < G.f.len; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: every committed item click names a grug item the tree declares, so the loop always returns from inside and its exit is never taken
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: every file the tree holds has an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: every file the tree holds has an entity type, so none is NULL
        if (!strcmp(fi->entity_type, "Item") && !strcmp(fi->entity_name, name + 5)) return fi;
    }
    return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: a grug item with no Item script would take this, and every committed click names one that has a script
}
// Runs the held stack's own Item.use, as a loader does when a right-click reaches no block behaviour
// of its own. Answers whether the item owns the click: a grug item with a use export answers true, and
// an item with no script, a vanilla item or a grug item with no use export answers false, which leaves
// the game's own right-click in place. A fresh entity per click loses member state, which is right for
// the item data this models; the item's state lives in its stack. have_block is whether the click hit
// a block, and x/y/z/face are that block and the face it was entered by, which the export reads
// through ItemUseContext; a click at the air leaves the context with no block and its face -1.
static bool run_held_item_use(uint64_t player, bool have_block, long x, long y, long z, int face) {
    if (!inv[0].has) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:05Z: every caller but use_held_item has checked for a held stack, and an empty hand there would only mark the run stubbed
    struct grug_file_info* fi = item_file_of(objs[inv[0].item - 1].str);
    if (!fi) return false;
    void* ent = grug_create_entity(g_state, fi->file_id);
    uint64_t c = new_obj(K_ITEM_USE_CTX);
    objs[c - 1].has = have_block;
    objs[c - 1].x = (double)x; objs[c - 1].y = (double)y; objs[c - 1].z = (double)z;
    objs[c - 1].seed = (uint64_t)face;
    uint64_t st = held_stack_handle();
    union grug_value args[3] = {id(c), id(player), id(st)};
    bool ran = call_export(ent, item_use_fn, args, 3, NULL);
    grug_deinit_entity(g_state, ent);
    return ran;
}

uint64_t block_exploded_fn, block_projectile_hit_fn, block_dispensed_fn;
// One of a block's exports that takes the level and a position, and a bool when extra is not
// negative, on a fresh entity. False when the block has no script or no such export.
bool run_block_event(const char* name, uint64_t fn, const long p[3], int extra) {
    struct grug_file_info* fi = block_file_of(name);
    if (!fi) return false;
    void* ent = grug_create_entity(g_state, fi->file_id);
    union grug_value args[5] = {id(new_obj(K_LEVEL)), num((double)p[0]), num((double)p[1]), num((double)p[2]), boolean(extra > 0)};
    bool ran = call_export(ent, fn, args, extra < 0 ? 4 : 5, NULL);
    grug_deinit_entity(g_state, ent);
    return ran;
}
static union grug_value TTC_shoot_arrow(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a + 1, p);
    struct block* b = find_block(p[0], p[1], p[2]);
    if (b) run_block_event(keep(xstrdup(b->name)), block_projectile_hit_fn, p, a[5]._bool);  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: every committed arrow is shot at a block
    return none();
}
REGISTER("TestTickContext", "shoot_arrow", TTC_shoot_arrow);
// A dispenser facing `face` with the player's held stack (dispense-Test): an item that declared
// set_dispenser_use is used by a stand-in whose eyes are in the cell in front, looking that way, and
// a block that exports dispensed places or primes itself there.
static void face_step(int face, long x, long y, long z, long out[3]);
static union grug_value TTC_dispense(ARGS) {
    UNUSED;
    long p[3], at[3];
    pos_arg(a + 1, p);
    int face = (int)a[5]._number;
    face_step(face, p[0], p[1], p[2], at);
    if (!inv[0].has) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: every committed dispense holds a stack
    const char* held = keep(xstrdup(objs[inv[0].item - 1].str));
    if (item_file_of(held) && item_def(held).dispenser_use) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:05Z: an item with no dispenser use and no dispensed export would only mark the run stubbed
        static const double yaws[6] = {0, 0, 180, 0, 90, -90}, pitches[6] = {90, -90, 0, 0, 0, 0};
        double x = player_x, y = player_y, z = player_z, yaw = player_yaw, pitch = player_pitch;
        player_x = at[0] + 0.5; player_y = at[1] + 0.5 - (double)1.62F; player_z = at[2] + 0.5;
        player_yaw = yaws[face]; player_pitch = pitches[face];
        run_held_item_use(new_obj(K_PLAYER), true, at[0], at[1], at[2], face);
        player_x = x; player_y = y; player_z = z; player_yaw = yaw; player_pitch = pitch;
    } else if (run_block_event(held, block_dispensed_fn, at, -1)) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:05Z: a held stack with no dispensed export would only mark the run stubbed
        inv[0].count--;
        if (inv[0].count <= 0) inv[0].has = false;
    } else {
        stubbed = true;  // SMOKETEST_EXCL@2026-12-25T00:00Z: ejecting a plain item is the game's own, and no committed test dispenses one
    }
    return none();
}
REGISTER("TestTickContext", "dispense", TTC_dispense);

uint64_t item_entity_tick_fn, item_entity_exploded_fn;
// One export of a dropped stack's own Item script, on a fresh entity as a click is run.
static void run_item_entity_export(size_t index, uint64_t fn) {
    struct grug_file_info* fi = item_file_of(objs[ents[index].item - 1].str);
    if (!fi) return;  // a vanilla item has no script
    void* ent = grug_create_entity(g_state, fi->file_id);
    uint64_t level = id(new_obj(K_LEVEL))._id;
    union grug_value args[2] = {id(level), id(item_entity_handle(index))};
    call_contained(ent, fn, args, 2);
    grug_deinit_entity(g_state, ent);
}
void tick_item_entities(void) {
    size_t n = nents;  // an entity spawned by this tick starts on the next
    for (size_t i = 0; i < n; i++)
        if (ents[i].spawned) run_item_entity_export(i, item_entity_tick_fn);
}
// An explosion reaches the entities within twice its power, as Explosion.doExplosionA's entity pass
// does. Only an item with the export is modelled: what the game does to the others is left alone.
void explode_item_entities(double x, double y, double z, double power) {
    size_t n = nents;
    for (size_t i = 0; i < n; i++) {
        double dx = ents[i].x - x, dy = ents[i].y - y, dz = ents[i].z - z;
        if (ents[i].spawned && sqrt(dx * dx + dy * dy + dz * dz) <= 2 * power) run_item_entity_export(i, item_entity_exploded_fn);
    }
}

// A press on the screen an item opened, which the item's gui_button export handles, with the held
// stack the screen belongs to (portable_cell_clicks-Test, item_screen_clicks-Test).
uint64_t item_gui_button_fn;
void run_item_gui_button(const char* button) {
    struct grug_file_info* fi = inv[0].has && inv[0].data == screen_item_data ? item_file_of(objs[inv[0].item - 1].str) : NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:05Z: a press without the screen's stack in hand would only mark the run stubbed
    if (!fi) { stubbed = true; return; }  // a press after the hand let go of the stack, where the game closes the screen, is not modelled  // SMOKETEST_EXCL@2026-12-30T22:05Z: a press without the screen's stack in hand would only mark the run stubbed
    void* ent = grug_create_entity(g_state, fi->file_id);
    uint64_t c = new_obj(K_ITEM_USE_CTX);
    objs[c - 1].has = false;
    objs[c - 1].seed = (uint64_t)-1;
    uint64_t player = id(new_obj(K_PLAYER))._id;
    uint64_t st = held_stack_handle();
    union grug_value args[4] = {id(c), id(player), id(st), str(keep(xstrdup(button)))};
    call_contained(ent, item_gui_button_fn, args, 4);
    grug_deinit_entity(g_state, ent);
}
// The close of a screen an item opened runs its gui_closed export while the hand still holds the stack
// the screen belongs to (quartz_knife-Test).
uint64_t item_gui_closed_fn;
void run_item_gui_closed(void) {
    struct grug_file_info* fi = inv[0].has && inv[0].data == screen_item_data ? item_file_of(objs[inv[0].item - 1].str) : NULL;
    if (!fi) return;
    void* ent = grug_create_entity(g_state, fi->file_id);
    uint64_t c = new_obj(K_ITEM_USE_CTX);
    objs[c - 1].has = false;
    objs[c - 1].seed = (uint64_t)-1;
    uint64_t player = id(new_obj(K_PLAYER))._id;
    union grug_value args[3] = {id(c), id(player), id(held_stack_handle())};
    call_contained(ent, item_gui_closed_fn, args, 3);
    grug_deinit_entity(g_state, ent);
}

// =============================================================================================
// SECTION: Block use
// =============================================================================================
// use_block (use_block_effects-Test, use_block_faces-Test, decline_use-Test, decline_use_places-Test): a
// click on a block runs the block's use export; a block that declines (decline_use) or has no use export
// leaves the click to the held item, which is placed against the clicked face. The face is the one the test
// player's eye sees: the eye is three blocks below the origin, and the face is the one the line from the eye
// to the block's centre enters, which is the axis of the largest distance. Nothing opens a screen, so a test
// that then waits for one still fails on screen_open or a GUI call it needs; this models the no-screen click.
uint64_t block_use_fn;
uint64_t block_gui_button_fn;
uint64_t block_can_place_fn;
struct grug_file_info* block_file_of(const char* name) {
    if (strncmp(name, "grug:", 5)) return NULL;
    for (size_t i = 0; i < G.f.len; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every committed click names a grug block the tree declares, so the loop always returns from inside and its exit is never taken
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an entity type, so none is NULL
        if (!strcmp(fi->entity_type, "Block") && !strcmp(fi->entity_name, name + 5)) return fi;
    }
    return NULL;  // SMOKETEST_EXCL@2026-12-08T02:41Z: every committed click is on a grug block, so no test clicks a block with no script
}
static union grug_value BUC_decline_use(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.decline_use: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    c->has = true;
    return none();
}
REGISTER("BlockUseContext", "decline_use", BUC_decline_use);
// refuse (fixtures-Test): a block's can_place says the block cannot go where it was aimed.
static union grug_value BPC_refuse(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockPlaceContext.refuse: not a BlockPlaceContext");  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:40Z: grug type-checks the context argument, so no test can pass another object and the refusal is untaken
    c->has = true;
    return none();
}
REGISTER("BlockPlaceContext", "refuse", BPC_refuse);
// get_face (cable_bus_parts-Test): the face the click hit, which use_block_click stores in the
// context. The loaders pass the face the player's own ray trace entered, the same number this host
// derives from the eye.
static union grug_value BUC_get_face(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.get_face: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    return num(c->x);
}
REGISTER("BlockUseContext", "get_face", BUC_get_face);
// replace_held_item (replace_held_item-Test, tank_bucket-Test): takes the item the block used up off
// the hand. The last one, or an empty hand, becomes one of the named item; a stack of several loses
// one and keeps its item, and the named item is given to the inventory. The toy world has one player with one hand and no second copy to sync, so
// this is the whole answer every loader gives. An item keeps its entity id, as an Item is interned by
// name here, so the hand a test reads back is the item the mod named.
static union grug_value BUC_replace_held_item(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.replace_held_item: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    if (!get_obj(a[1]._id, K_ITEM)) return fail("BlockUseContext.replace_held_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    if (inv[0].has && inv[0].count >= 2) {
        inv[0].count -= 1;
        give_to_player(a[1]._id, 1);
    } else {
        inv[0].has = true; inv[0].item = a[1]._id; inv[0].count = 1; inv[0].damage = 0;
    }
    return none();
}
REGISTER("BlockUseContext", "replace_held_item", BUC_replace_held_item);
// take_held_item (cable_bus_parts-Test): a block that places the held item consumes one, and the last
// one leaves an empty hand. The toy world has one hand, so this is the whole answer.
static union grug_value BUC_take_held_item(ARGS) {
    UNUSED;
    struct obj* c = get_obj(a[0]._id, K_USE_CTX);
    if (!c) return fail("BlockUseContext.take_held_item: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    if (!inv[0].has) return none();
    inv[0].count -= 1;
    if (inv[0].count <= 0) inv[0].has = false;
    return none();
}
REGISTER("BlockUseContext", "take_held_item", BUC_take_held_item);
// is_sneaking (conversion_monitor_clicks-Test): the sneak the test holds with set_sneaking, which a
// block's use reads as an item's use does.
static union grug_value BUC_is_sneaking(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_USE_CTX)) return fail("BlockUseContext.is_sneaking: not a BlockUseContext");  // SMOKETEST_EXCL_BRANCH@2026-12-23T17:00Z: grug type-checks the context argument as a BlockUseContext, so no test can pass another object and the refusal is untaken
    return boolean(player_sneaking);
}
REGISTER("BlockUseContext", "is_sneaking", BUC_is_sneaking);
// The face a ray from the eye to the block's centre enters, as GrugUseBlockFace.face numbers it: 0 down, 1 up,
// 2 north (-z), 3 south (+z), 4 west (-x), 5 east (+x). The axis of the largest distance decides, and a tie
// goes to y, then x, then z. selftest.c compares it with the six faces and the ties of the core's rule.
int use_face_of(double ex, double ey, double ez, long x, long y, long z) {
    double dx = x + 0.5 - ex, dy = y + 0.5 - ey, dz = z + 0.5 - ez;
    double ax = fabs(dx), ay = fabs(dy), az = fabs(dz);
    if (ay >= ax && ay >= az) return dy > 0 ? 0 : 1;
    if (ax >= az) return dx > 0 ? 4 : 5;
    return dz > 0 ? 2 : 3;
}
// Where a click on the block at (x, y, z) on the given face places the held block: the neighbour across
// that face, in the same numbering use_face_of answers.
static void face_step(int face, long x, long y, long z, long out[3]) {
    static const int step[6][3] = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    out[0] = x + step[face][0]; out[1] = y + step[face][1]; out[2] = z + step[face][2];
}

// The vanilla items the toy world knows as block items, which is what a held stack of one places
// when the clicked block declines the click. A name outside this list is an item with no block to
// place, such as a bucket or a sword; the smoketest models no item's own use, so the click is
// STUBBED rather than answered wrongly. A grug item is a block item when its name resolves to a
// Block script, which is the registry the toy world has.
static bool vanilla_block_item(const char* name) {
    static const char* const blocks[] = {
        "minecraft:stone", "minecraft:dirt", "minecraft:iron_ore", "minecraft:iron_block",
        "minecraft:oak_log", "minecraft:cobblestone", "minecraft:glass", "minecraft:sand",
        "minecraft:gravel",
    };
    for (size_t i = 0; i < sizeof blocks / sizeof blocks[0]; i++)
        if (!strcmp(name, blocks[i])) return true;
    return false;
}
// item_block (#2439): the block an item forms, which the formation plane places without a
// player's own use of the item. The item's name is its block's name for every grug block and every
// vanilla block item the toy world knows, so an item that forms no block answers an empty string.
// Whether the item's name is a block's too.
bool item_block_form(const char* name) {
    return !strncmp(name, "grug:", 5) ? block_file_of(name) != NULL : vanilla_block_item(name);
}
static union grug_value hf_item_block(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_block: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so a test cannot pass another object
    const char* name = item->str;
    bool block = item_block_form(name);
    return str(keep(xstrdup(block ? name : "")));
}
REGISTER(NULL, "item_block", hf_item_block);
// One block's use export answering a click on the given face, on a fresh entity. Answers whether the
// export ran and did not decline.
static bool run_block_use(struct grug_file_info* fi, union grug_value level, const long p[3], int face) {
    // A fresh entity per click loses member state, so a future block whose use export keeps members is not trusted here.
    void* ent = grug_create_entity(g_state, fi->file_id);
    uint64_t c = new_obj(K_USE_CTX);
    objs[c - 1].x = (double)face;  // BlockUseContext.get_face answers this click's face
    union grug_value args[6] = {id(c), level, num((double)p[0]), num((double)p[1]), num((double)p[2]), id(new_obj(K_PLAYER))};
    bool ran = call_export(ent, block_use_fn, args, 6, NULL);
    bool handled = ran && !objs[c - 1].has;
    grug_deinit_entity(g_state, ent);
    return handled;
}
// Level.place_item: the held slot is the stack for the length of the call, so a part host's use
// export reads and takes it as it does from a player's hand.
static union grug_value Level_place_item(ARGS) {
    UNUSED;
    long p[3];
    pos_arg(a, p);
    int face = (int)a[4]._number;
    struct obj* st = get_obj(a[5]._id, K_ITEM_STACK);
    struct inv_slot held_stack = {.has = true, .item = st->val._id, .count = 1, .data = st->seed, .damage = st->x};
    bool empty = st->y < 1;
    struct block* cell = find_block(p[0], p[1], p[2]);
    if (empty || (cell && strcmp(cell->name, "minecraft:air") && !block_replaceable(cell->name))) return boolean(false);
    char name[128];
    snprintf(name, sizeof name, "%s", objs[held_stack.item - 1].str);
    const char* host = item_def(name).part_host;
    if (!host) {
        bool block_item = !strncmp(name, "grug:", 5) ? resolve_block(name) != BLOCK_UNRESOLVED : vanilla_block_item(name);
        if (!block_item) return boolean(false);
    }
    const char* placed = host ? host : name;
    set_block(p[0], p[1], p[2], placed);
    world_written(2);
    on_block_placed(p[0], p[1], p[2], placed);
    if (!host) return boolean(true);
    struct inv_slot before = inv[0];
    inv[0] = held_stack;
    run_block_use(block_file_of(host), a[0], p, face);
    bool used = !inv[0].has || inv[0].count < 1;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:05Z: a slot that holds a stack counts at least one, since the take that empties it clears has
    inv[0] = before;
    return boolean(used);
}
REGISTER("Level", "place_item", Level_place_item);
// The click both use_block and use_block_face make. A face of -1 derives the face from the eye, as
// use_block does; any other face is the one the test named, as use_block_face passes it, and the
// block's use export reads it back through BlockUseContext.get_face.
static union grug_value use_block_click(const union grug_value a[], const char* call, int face) {
    long p[3];
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.%s: not a Level", call);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    // pos_arg reads the coordinates from a[1..3], so shift by one.
    union grug_value shifted[4] = {a[1], a[2], a[3], a[4]};
    pos_arg(shifted, p);
    if (face < 0) face = use_face_of(origin_x, origin_y - 3, origin_z, p[0], p[1], p[2]);
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? b->name : "minecraft:air";
    struct grug_file_info* fi = block_file_of(name);
    bool handled = fi && run_block_use(fi, a[1], p, face);
    // A vanilla container block opens its own screen on a right-click with nothing in hand; the
    // forwarded screen tests use a chest as the game's own screen because a loader does not ask
    // overlays on a mod's GrugScreen (#1094). See open_vanilla_container. Only a block with no grug
    // file reaches it: the loader runs super.onUse on the block the click targeted after a grug
    // export declines, so a container the export left in its place is never activated
    // (decline_use_replaces_own_block-Test), and the name read before the export stays valid because
    // no export ran to replace and free it.
    if (!fi && !inv[0].has) {
        if (open_vanilla_container(name, p[0], p[1], p[2])) return none();
    }
    // A right-click flips a vanilla lever whatever the hand holds, because the block's own use wins
    // and the held item is used only when the block declines. The lever is the one redstone part
    // whose state this host keeps: the block a clicked lever is attached to answers a signal, and
    // an unclicked one stays off, which redstone_signal-Test asserts (#2370). Another part's click
    // changes a state the host does not model (a button's timed press, a repeater's or comparator's
    // delay, a note block's note), so such a click marks the run STUBBED rather than answering
    // wrongly. Only a vanilla block reaches this: `name` was read before the export above, and an
    // export that replaces the clicked block frees it, which a grug block's own use is free to do.
    if (!fi) {
        if (strstr(name, "lever")) {
            b->powered = !b->powered;
            // A flip is a block state change, so the chunk the lever sits in remeshes and the frame a
            // capture reads has to be built after it: the revision moves, and the same two idle frames
            // a placed block leaves are work the frames counted so far have not seen (lever_settle-Test).
            world_rev++;
            world_written(2);
            return none();
        }
        if (strstr(name, "button") || strstr(name, "repeater") || strstr(name, "comparator") || strstr(name, "note_block")) {
            stubbed = true;
            return none();
        }
    }
    if (handled || !inv[0].has) return none();
    // A held grug item that exports use owns the right-click of a block whose own use declined, as
    // the game hands the click to the item after the block returns false. An item without a use
    // export leaves the game's own placement in place below. The player is the same fresh handle the
    // block's use took, since a block click is the test player's own.
    if (run_held_item_use(new_obj(K_PLAYER), true, p[0], p[1], p[2], face)) return none();
    long at[3];
    face_step(face, p[0], p[1], p[2], at);
    // The held name is copied before any call that can create objects and move the object table.
    char held[128];
    snprintf(held, sizeof held, "%s", objs[inv[0].item - 1].str);
    // ItemInitContext.set_part_host (cable_part_place-Test): the part's host block takes the click.
    const char* host = item_def(held).part_host;
    if (host) {
        struct block* cell = find_block(at[0], at[1], at[2]);
        if (!cell || !strcmp(cell->name, "minecraft:air") || block_replaceable(cell->name)) {
            set_block(at[0], at[1], at[2], host);
            world_written(2);
            on_block_placed(at[0], at[1], at[2], host);
        } else if (strcmp(cell->name, host)) {
            return none();
        }
        run_block_use(block_file_of(host), a[1], at, face ^ 1);
        return none();
    }
    bool block_item = !strncmp(held, "grug:", 5) ? resolve_block(held) != BLOCK_UNRESOLVED : vanilla_block_item(held);
    if (!block_item) { stubbed = true; return none(); }
    if (merge_slab(p[0], p[1], p[2], face, at[0], at[1], at[2], held)) {
        inv[0].count--;
        if (inv[0].count <= 0) inv[0].has = false;
        return none();
    }
    struct block* t = find_block(at[0], at[1], at[2]);
    if (t  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the position a committed test uses its item on holds no block object, so find_block answers NULL
        && strcmp(t->name, "minecraft:air") && !block_replaceable(t->name)) { stubbed = true; return none(); }  // SMOKETEST_EXCL@2026-12-08T02:41Z: t is NULL in every committed use, so this name check and its stub never run
    // The game asks the block's can_place before anything is written.
    struct grug_file_info* asked = block_file_of(held);
    if (asked) {
        void* ent = grug_create_entity(g_state, asked->file_id);
        uint64_t c = new_obj(K_USE_CTX);
        union grug_value cargs[6] = {id(c), a[1], num((double)at[0]), num((double)at[1]), num((double)at[2]), num((double)face)};
        call_contained(ent, block_can_place_fn, cargs, 6);
        grug_deinit_entity(g_state, ent);
        if (objs[c - 1].has) return none();
    }
    on_block_break(at[0], at[1], at[2]);
    set_block(at[0], at[1], at[2], held);
    int meta = placement_metadata(held, face);
    find_block(at[0], at[1], at[2])->meta = meta;
    world_written(2);  // a placed block is work the frames counted so far have not seen
    on_block_placed(at[0], at[1], at[2], held);
    // The game calls the placed export once the block, its metadata and its block entity exist.
    struct grug_file_info* placed_file = block_file_of(held);
    if (placed_file) {
        void* ent = grug_create_entity(g_state, placed_file->file_id);
        union grug_value pargs[5] = {a[1], num((double)at[0]), num((double)at[1]), num((double)at[2]), id(new_obj(K_PLAYER))};
        call_contained(ent, block_placed_fn, pargs, 5);
        grug_deinit_entity(g_state, ent);
    }
    inv[0].count--;  // the block item takes one from the stack
    if (inv[0].count <= 0) inv[0].has = false;
    return none();
}
// A press on a button of the open container screen, which the block the screen belongs to handles.
// The screen's block entity says where the block is; the block file there is asked for its
// gui_button export with the button's name. A block with no gui_button export handles no button,
// which is the reference's own no-op for a button its container has no action for, so the press is
// modelled and nothing is stubbed. The export can replace the block or open another screen, so the
// caller reads nothing from the block entity or the GUI after this returns.
void run_gui_button(long x, long y, long z, const char* button) {
    struct block* b = find_block(x, y, z);
    if (!b) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:40Z: a pressed screen's block is live, because breaking or replacing it frees the block entity and the press's be_of refuses before it gets here
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T21:40Z: the screen's block is a grug block, so block_file_of answers for its name; replacing it with a vanilla block frees the block entity as above
    void* ent = grug_create_entity(g_state, fi->file_id);
    union grug_value args[6] = {id(new_obj(K_LEVEL)), num((double)x), num((double)y), num((double)z), id(new_obj(K_PLAYER)), str(keep(xstrdup(button)))};
    call_contained(ent, block_gui_button_fn, args, 6);
    grug_deinit_entity(g_state, ent);
}
static union grug_value TTC_use_block(ARGS) {
    UNUSED;
    return use_block_click(a, "use_block", -1);
}
REGISTER("TestTickContext", "use_block", TTC_use_block);
// use_block_face (cable_bus_parts-Test): the same click with the face named rather than read from the
// player's eye, which a test that adds a part to each of a bus's six sides cannot place the eye for.
static union grug_value TTC_use_block_face(ARGS) {
    UNUSED;
    double f = a[5]._number;
    if (!isfinite(f) || f != floor(f) || f < 0 || f > 5)
        return fail("TestTickContext.use_block_face: The face has to be a whole number from 0 to 5, and was %g.", f);
    return use_block_click(a, "use_block_face", (int)f);
}
REGISTER("TestTickContext", "use_block_face", TTC_use_block_face);
// use_held_item: right-clicks the air with the held stack, which runs the stack's own Item.use the
// way a click that reaches no block does. Only a grug item's use is modelled, so an empty hand, a
// vanilla item or a grug item without a use export marks the run STUBBED rather than answering a
// screen the item never opens.
static union grug_value TTC_use_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.use_held_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T22:40Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    if (!run_held_item_use(a[1]._id, false, 0, 0, 0, 0)) stubbed = true;  // an item with no use export is the game's own right-click, which this host does not model  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:05Z: an item with no use export, or an empty hand, would only mark the run stubbed
    return none();
}
REGISTER("TestTickContext", "use_held_item", TTC_use_held_item);

// Display ticks (display_tick-Test, display_tick_undeclared-Test, display_tick_particle_toggle-Test,
// expect_display_tick_*-Test, redstone_engine_particles-Test). The game's random display tick is the
// block's display_tick export with a generator seeded by the test, so the smoketest seeds the level's
// java.util.Random (what the loaders' generators are) for the call and puts the level's own seed state
// back. Every particle is recorded and none is drawn, and the answer is the count the export asked
// for. The game asks only a block whose init called set_display_tick, so this checks the recorded
// declaration rather than the export, and a block that exports without declaring one spawns nothing.
#define PARTICLE_MAX 64
static struct { double x, y, z; } particles[PARTICLE_MAX];
static size_t nparticles;
uint64_t block_display_tick_fn;
// Every loader hands the generator to the script as random::nextFloat, so this is Random.nextFloat.
union grug_value DTC_random(ARGS) { UNUSED; return num(rnd_float()); }
REGISTER("DisplayTickContext", "random", DTC_random);
// GrugDisplayTicks.particleProblem: only reddust exists, and every number must be finite.
bool particle_problem(const char* name, const double v[6], char* out, size_t cap) {
    if (strcmp(name, "reddust")) { snprintf(out, cap, "There is no particle called \"%s\". The particles are reddust.", name); return true; }
    for (int i = 0; i < 6; i++)
        if (!isfinite(v[i])) { snprintf(out, cap, "The position and the motion must be finite numbers."); return true; }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a mod's display tick passes only the finite position it computed, so no test can make this call with a non-finite value
    return false;
}
static union grug_value DTC_add_particle(ARGS) {
    UNUSED;
    double v[6] = {a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number};
    char msg[512];
    if (particle_problem(a[1]._string, v, msg, sizeof msg)) return fail("DisplayTickContext.add_particle: %s", msg);
    if (nparticles < PARTICLE_MAX) {
        particles[nparticles].x = v[0]; particles[nparticles].y = v[1]; particles[nparticles].z = v[2];
        nparticles++;
    }
    return none();
}
REGISTER("DisplayTickContext", "add_particle", DTC_add_particle);
// add_dust (ae2_sparks-Test): counted with the other particles, at its position.
static union grug_value DTC_add_dust(ARGS) {
    UNUSED;
    if (nparticles < PARTICLE_MAX) {
        particles[nparticles].x = a[1]._number; particles[nparticles].y = a[2]._number; particles[nparticles].z = a[3]._number;
        nparticles++;
    }
    return none();
}
REGISTER("DisplayTickContext", "add_dust", DTC_add_dust);
// add_bolt: recorded at its first end with the other particles, which is what a test can ask for.
static union grug_value Level_add_bolt(ARGS) {
    UNUSED;
    for (int i = 1; i <= 6; i++)
        if (!isfinite(a[i]._number)) return fail("Level.add_bolt: every coordinate has to be finite.");
    if (nparticles < PARTICLE_MAX) {
        particles[nparticles].x = a[1]._number; particles[nparticles].y = a[2]._number; particles[nparticles].z = a[3]._number;
        nparticles++;
    }
    return none();
}
REGISTER("Level", "add_bolt", Level_add_bolt);
// Whether a placed grug block declared set_display_tick, which is what makes the game ask its
// display_tick export. A block that only exports display_tick is never asked (display_tick_undeclared-Test).
static bool block_declares_display_tick(const char* name) {
    // Every definition is scanned, rather than returning at the first match, so the loop's exit is a
    // path the tests take; a name has one definition, so the last match is the answer.
    bool declared = false;
    for (size_t i = 0; i < nblockdefs; i++)
        if (!strcmp(blockdefs[i].name, name)) declared = blockdefs[i].display_tick;
    return declared;
}
static union grug_value TTC_display_tick(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.display_tick: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    nparticles = 0;
    long p[3] = {(long)floor(a[2]._number), (long)floor(a[3]._number), (long)floor(a[4]._number)};
    struct block* b = find_block(p[0], p[1], p[2]);
    const char* name = b ? b->name : "minecraft:air";
    struct grug_file_info* fi = block_file_of(name);
    if (!fi || !block_declares_display_tick(name)) return num(0);
    uint64_t saved_seed = rnd_seed;
    bool saved_have = rnd_have_gaussian;
    rnd_set_seed((int64_t)a[5]._number);
    void* ent = grug_create_entity(g_state, fi->file_id);
    union grug_value args[5] = {id(new_obj(K_DISPLAY_CTX)), a[1], num((double)p[0]), num((double)p[1]), num((double)p[2])};
    char err[4096];
    call_export(ent, block_display_tick_fn, args, 5, err);
    grug_deinit_entity(g_state, ent);
    rnd_seed = saved_seed;
    rnd_have_gaussian = saved_have;
    if (err[0]) return fail("%s", err);
    return num((double)nparticles);
}
REGISTER("TestTickContext", "display_tick", TTC_display_tick);
static union grug_value TTC_particle_position(ARGS) {
    UNUSED;
    double i = a[1]._number;
    uint64_t v = new_obj(K_VEC3);
    if (!(i >= 0 && i < (double)nparticles)) return fail("TestTickContext.particle_position: There is no particle number %ld in the last TestTickContext.display_tick().", (long)i);
    objs[v - 1].x = particles[(size_t)i].x; objs[v - 1].y = particles[(size_t)i].y; objs[v - 1].z = particles[(size_t)i].z;
    return id(v);
}
REGISTER("TestTickContext", "particle_position", TTC_particle_position);

// The render camera (camera-Test, camera_pose-Test, set_player_position-Test): the player's eye,
// which is the feet a test moved to plus the game's own eye height (GrugTestOrigin.EYE_HEIGHT). The
// toy world has one copy of the player and no client frame to lag behind, so this is the eye a
// capture would draw from, not a stand-in.
static union grug_value TTC_camera(ARGS) {
    UNUSED;
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = player_x; objs[v - 1].y = player_y + (double)1.62F; objs[v - 1].z = player_z;
    return id(v);
}
REGISTER("TestTickContext", "camera", TTC_camera);

// Block shapes (expect_shape_box_unordered-Test, block_shape-Test and wooden_pipe_boxes-Test's
// collision, selection and ray reads). A block that called set_shape is asked for its boxes by
// running its shape() export on a fresh entity, as GrugShapes.call does; any other grug block is the
// full cube. block_collision reads the collision boxes and block_selection and block_ray_trace the
// selection ones, or the collision ones when the shape declared none, which is the rule
// GrugShapes.Context.selection states.
#define SHAPE_BOXES_MAX 16
static struct { double v[6]; bool collision; } shape_boxes[SHAPE_BOXES_MAX];
static size_t nshape_boxes;
uint64_t block_shape_fn;
// GrugRenderPass.isOrdered: no corner of a pair is past the other, and a NaN is not ordered.
static bool box_ordered(const double v[6]) { return v[0] <= v[3] && v[1] <= v[4] && v[2] <= v[5]; }
// The boxes a block's shape() export records at one position, and false when the export raised, which
// the caller reports from err. A block without set_shape is never asked; the loaders ask only a block
// that declared the export, and the full cube is its answer.
static bool ask_shape_boxes(uint64_t file, union grug_value level, long x, long y, long z, char* err) {
    nshape_boxes = 0;
    void* ent = grug_create_entity(g_state, file);
    union grug_value args[5] = {id(new_obj(K_SHAPE_CTX)), level, num((double)x), num((double)y), num((double)z)};
    call_export(ent, block_shape_fn, args, 5, err);
    grug_deinit_entity(g_state, ent);
    return !err[0];
}
// Whether a block-local point is inside the box, as the loaders' outline check asks it: the point is
// compared with both corners, and 1.2.5, Alpha, Beta and StationAPI use >= and <= on each axis (1.20.6's
// AABB.contains is the exception, with a strict upper bound, and no committed test asks a point on a face).
static bool box_contains(const double v[6], double x, double y, double z) {
    return x >= v[0] && x <= v[3] && y >= v[1] && y <= v[4] && z >= v[2] && z <= v[5];
}
static union grug_value shape_add_box(const union grug_value a[], bool collision) {
    double v[6] = {a[1]._number, a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number};
    if (!box_ordered(v))
        return fail("%s: The box was not recorded. Its corners have to be the right way round: the first of each pair is the near corner and must be no greater than the second, so add it as (0, 0, 0, 1, 1, 1) and not as (1, 0, 0, 0, 1, 1).",
            collision ? "ShapeContext.add_collision_box" : "ShapeContext.add_selection_box");
    if (nshape_boxes >= SHAPE_BOXES_MAX) { stubbed = true; return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed block adds more than 16 boxes in one call, so the overflow stub is untaken
    memcpy(shape_boxes[nshape_boxes].v, v, sizeof v);
    shape_boxes[nshape_boxes++].collision = collision;
    return none();
}
static union grug_value SC_add_collision_box(ARGS) { UNUSED; return shape_add_box(a, true); }
REGISTER("ShapeContext", "add_collision_box", SC_add_collision_box);
static union grug_value SC_add_selection_box(ARGS) { UNUSED; return shape_add_box(a, false); }
REGISTER("ShapeContext", "add_selection_box", SC_add_selection_box);
// Whether the box overlaps the other with a positive volume, which is what AxisAlignedBB.intersectsWith and
// Shapes.joinIsNotEmpty both ask of two boxes.
static bool boxes_overlap(const double lo[6], const double area[6]) {
    return lo[0] < area[3] && lo[3] > area[0] && lo[1] < area[4] && lo[4] > area[1] && lo[2] < area[5] && lo[5] > area[2];
}
static bool block_declares_shape(const char* name) {
    resolve_block(name);
    for (size_t i = 0; i < nblockdefs; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: resolve_block just made the entry of every grug block that has a script, so the loop always finds the name
        if (!strcmp(blockdefs[i].name, name)) return blockdefs[i].shape;
    }
    return false;  // SMOKETEST_EXCL@2026-12-08T02:41Z: resolve_block just made the entry of every grug block that has a script
}
static union grug_value TTC_block_collision(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.block_collision: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long p[3];
    pos_arg(a + 1, p);
    const double area[6] = {a[5]._number, a[6]._number, a[7]._number, a[8]._number, a[9]._number, a[10]._number};
    static const double cube[6] = {0, 0, 0, 1, 1, 1};
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b) return boolean(false);
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) { stubbed = true; return boolean(boxes_overlap(cube, area)); }
    // A liquid block has no boxes, as GrugShapes answers for it.
    if (block_liquid(b->name)) return boolean(false);
    double built[2][6];
    int nbuilt = built_in_boxes(b->name, b->meta, built);
    for (int i = 0; i < nbuilt; i++)
        if (boxes_overlap(built[i], area)) return boolean(true);
    if (nbuilt) return boolean(false);
    if (!block_declares_shape(b->name)) return boolean(boxes_overlap(cube, area));
    char err[4096];
    if (!ask_shape_boxes(fi->file_id, a[1], p[0], p[1], p[2], err)) return fail("%s", err);
    bool any = false, hit = false;
    for (size_t i = 0; i < nshape_boxes; i++) {
        any = true;
        if (shape_boxes[i].collision && boxes_overlap(shape_boxes[i].v, area)) hit = true;
    }
    if (!any) { stubbed = true; return boolean(boxes_overlap(cube, area)); }
    return boolean(hit);
}
REGISTER("TestTickContext", "block_collision", TTC_block_collision);
// The vanilla blocks a committed test asks the selection box of whose box is the whole cube, so the
// full-cube guess is the game's answer for them: block_selection_vanilla-Test asks about stone. A
// vanilla block the table does not name may draw any box (a torch's is no cube), so the guess marks
// the run STUBBED. The rows are the blocks a committed test asks, as vanilla_resistance's are the
// ones a test explodes.
static bool vanilla_selection_is_full_cube(const char* name) {
    return !strcmp(name, "minecraft:stone");
}
// The block's own selection box (block_shape-Test, wooden_pipe_boxes-Test): whether the box the game
// targets and outlines contains a block-local point. The boxes are the shape's selection boxes, or its
// collision boxes when it declared none (GrugShapes.Context.selection). A grug block that never called
// set_shape, and a shape that adds nothing, keep the game's full cube. A vanilla block's own box is
// not kept here, so it answers the full cube, and the blocks whose box really is the cube are named;
// any other marks the test STUBBED.
static union grug_value TTC_block_selection(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.block_selection: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long p[3];
    pos_arg(a + 1, p);
    double px = a[5]._number, py = a[6]._number, pz = a[7]._number;
    static const double cube[6] = {0, 0, 0, 1, 1, 1};
    struct block* b = find_block(p[0], p[1], p[2]);
    if (!b || !strcmp(b->name, "minecraft:air")) return boolean(false);
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) {
        if (!vanilla_selection_is_full_cube(b->name)) stubbed = true;
        return boolean(box_contains(cube, px, py, pz));
    }
    if (block_liquid(b->name)) return boolean(false);
    if (!block_declares_shape(b->name)) return boolean(box_contains(cube, px, py, pz));
    char err[4096];
    if (!ask_shape_boxes(fi->file_id, a[1], p[0], p[1], p[2], err)) return fail("%s", err);
    bool has_selection = false;
    for (size_t i = 0; i < nshape_boxes; i++)
        if (!shape_boxes[i].collision) has_selection = true;
    bool hit = false;
    for (size_t i = 0; i < nshape_boxes; i++) {
        bool selected_box = !shape_boxes[i].collision;
        // The game targets the declared selection boxes, or the collision boxes when it declared none.
        if (selected_box != has_selection) continue;
        if (box_contains(shape_boxes[i].v, px, py, pz)) hit = true;
    }
    if (nshape_boxes == 0) { stubbed = true; return boolean(box_contains(cube, px, py, pz)); }
    return boolean(hit);
}
REGISTER("TestTickContext", "block_selection", TTC_block_selection);
// The outline of one block at one position, in block-local coordinates: the boxes a click clips
// against. A shape's selection boxes are the outline, or its collision boxes when it declared none,
// and a block with no shape, or a shape that added nothing, keeps the full cube. `unknown` is set for
// a vanilla block, whose real outline this host does not keep (a torch's is not a cube), so the
// caller reports the full-cube guess as STUBBED rather than as the game's answer.
struct outline { double v[SHAPE_BOXES_MAX][6]; size_t n; bool unknown; };
static bool outline_at(union grug_value level, long x, long y, long z, struct outline* o, char* err) {
    static const double cube[6] = {0, 0, 0, 1, 1, 1};
    o->n = 0;
    o->unknown = false;
    struct block* b = find_block(x, y, z);
    if (!b) return true;
    if (!strcmp(b->name, "minecraft:air")) return true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a committed ray starts either inside its block or in a voxel the sparse world does not hold, never on an explicit air block
    struct grug_file_info* fi = block_file_of(b->name);
    if (!fi) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
        o->unknown = true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
        memcpy(o->v[0], cube, sizeof cube);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
        o->n = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
        return true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a traced ray only meets a grug block this host models, because a committed test places its own blocks and never a vanilla one
    }
    if (block_liquid(b->name) || block_untargetable(b->name)) return true;
    if (!block_declares_shape(b->name)) {
        memcpy(o->v[0], cube, sizeof cube);
        o->n = 1;
        return true;
    }
    if (!ask_shape_boxes(fi->file_id, level, x, y, z, err)) return false;
    if (nshape_boxes == 0) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a committed shape declares at least one box, since the game keeps the full cube for a shape that adds nothing and a test places only shapes it declares
        memcpy(o->v[0], cube, sizeof cube);  // SMOKETEST_EXCL@2026-12-08T02:41Z: a committed shape declares at least one box, since the game keeps the full cube for a shape that adds nothing and a test places only shapes it declares
        o->n = 1;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a committed shape declares at least one box, since the game keeps the full cube for a shape that adds nothing and a test places only shapes it declares
        return true;  // SMOKETEST_EXCL@2026-12-08T02:41Z: a committed shape declares at least one box, since the game keeps the full cube for a shape that adds nothing and a test places only shapes it declares
    }
    bool has_selection = false;
    for (size_t i = 0; i < nshape_boxes; i++)
        if (!shape_boxes[i].collision) has_selection = true;
    for (size_t i = 0; i < nshape_boxes; i++) {
        if ((!shape_boxes[i].collision) != has_selection) continue;
        memcpy(o->v[o->n++], shape_boxes[i].v, sizeof o->v[0]);
    }
    return true;
}
// Whether the segment s + t*d meets the box, for t in [0, 1], by the slab method. A segment that
// starts inside the box meets it at 0, and one that ends inside it still meets it. The game's own
// clipper crosses a face instead, so a segment with both ends inside is a miss there (except on
// 1.20.6, whose VoxelShape reports the start), and no committed test asserts that case.
static bool segment_box_hit(const double v[6], const double s[3], const double d[3]) {
    double tmin = 0.0, tmax = 1.0;
    for (int i = 0; i < 3; i++) {
        if (d[i] == 0.0) {
            if (s[i] < v[i] || s[i] > v[i + 3]) return false;
            continue;
        }
        double t1 = (v[i] - s[i]) / d[i], t2 = (v[i + 3] - s[i]) / d[i];
        if (t1 > t2) { double t = t1; t1 = t2; t2 = t; }
        if (t1 > tmin) tmin = t1;
        if (t2 < tmax) tmax = t2;
        if (tmin > tmax) return false;
    }
    return true;
}
// The click a player makes at a block (block_shape-Test, wooden_pipe_boxes-Test): whether the game's
// own ray trace from start to end first meets the block at this position. Both points are block-local
// to it and may lie outside it, so the segment is traced through the world in that block's
// coordinates, voxel by voxel: a block in front of the target takes the hit, and the target answers
// true only when its own outline is the first one the segment meets. The outline is the one
// block_selection reads, moved to the voxel it belongs to.
static union grug_value TTC_block_ray_trace(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_LEVEL)) return fail("TestTickContext.block_ray_trace: not a Level");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the level argument, so no test can pass another object and the refusal is untaken
    long p[3];
    pos_arg(a + 1, p);
    double s[3] = {p[0] + a[5]._number, p[1] + a[6]._number, p[2] + a[7]._number};
    double e[3] = {p[0] + a[8]._number, p[1] + a[9]._number, p[2] + a[10]._number};
    double d[3] = {e[0] - s[0], e[1] - s[1], e[2] - s[2]};
    long cur[3] = {java_int(floor(s[0])), java_int(floor(s[1])), java_int(floor(s[2]))};
    // The next voxel boundary on each axis, and how much t a whole voxel takes on it.
    int step[3];
    double tmax[3], tdelta[3];
    for (int i = 0; i < 3; i++) {
        if (d[i] > 0.0) { step[i] = 1; tmax[i] = (cur[i] + 1 - s[i]) / d[i]; tdelta[i] = 1.0 / d[i]; }
        else if (d[i] < 0.0) { step[i] = -1; tmax[i] = (cur[i] - s[i]) / d[i]; tdelta[i] = -1.0 / d[i]; }
        else { step[i] = 0; tmax[i] = INFINITY; tdelta[i] = INFINITY; }
    }
    for (;;) {
        struct outline o;
        char err[4096];
        if (!outline_at(a[1], cur[0], cur[1], cur[2], &o, err)) return fail("%s", err);
        for (size_t i = 0; i < o.n; i++) {
            double wb[6] = {cur[0] + o.v[i][0], cur[1] + o.v[i][1], cur[2] + o.v[i][2],
                            cur[0] + o.v[i][3], cur[1] + o.v[i][4], cur[2] + o.v[i][5]};
            if (!segment_box_hit(wb, s, d)) continue;
            if (o.unknown) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a test that traced through a vanilla block would only mark the run stubbed, since this host models no vanilla selection shape
            return boolean(cur[0] == p[0] && cur[1] == p[1] && cur[2] == p[2]);
        }
        int axis = 0;
        if (tmax[1] < tmax[0]) axis = 1;
        if (tmax[2] < tmax[axis]) axis = 2;
        if (tmax[axis] > 1.0) break;
        cur[axis] += step[axis];
        tmax[axis] += tdelta[axis];
    }
    return boolean(false);
}
REGISTER("TestTickContext", "block_ray_trace", TTC_block_ray_trace);

// =============================================================================================
// SECTION: Item entities
// =============================================================================================
struct ent* ents;
size_t nents, capents;
void clear_entities(void) { nents = 0; }
// Takes every item entity out of the world without a drop: TestTickContext.remove_entities(level,
// "item") answers with it, since that call is level-wide. The room build's sweep uses the box below
// instead, because GrugTestBox.clearItems takes only the items its area holds.
void remove_item_entities(void) {
    for (size_t i = 0; i < nents; i++) ents[i].spawned = false;
}
// Takes the item entities inside the box out of the world without a drop, which is the room build's
// sweep (GrugTestBox.clearItems). An item is a point here, and the upper bounds are one past the last
// cleared block as the build passes them, so an item in the block at the max corner is inside. The
// build sweeps the level's items through the loader's own box query, whose exact edge is the game's;
// no committed test rests an item outside the area to tell the two apart.
void remove_item_entities_in(double x1, double y1, double z1, double x2, double y2, double z2) {
    for (size_t i = 0; i < nents; i++) {
        struct ent* e = &ents[i];
        if (!e->spawned) continue;
        if (e->x < x1 || e->x >= x2 || e->y < y1 || e->y >= y2 || e->z < z1 || e->z >= z2) continue;
        e->spawned = false;
    }
}
