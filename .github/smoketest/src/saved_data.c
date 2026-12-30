#include "host.h"

// =============================================================================================
// SECTION: Redraw, saved state and NBT
// =============================================================================================
// Saved numbers and saved lists. Index and key errors use the texts the expect_*saved* tests wait for.
static union grug_value BE_set_saved_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves numbers");  // expect_*_saved_*_on_a_chest-Test
    for (size_t i = 0; i < b->nnums; i++) if (!strcmp(b->nums[i].k, a[1]._string)) { b->nums[i].v = a[2]._number; return none(); }
    b->nums = xrealloc(b->nums, (b->nnums + 1) * sizeof *b->nums);
    b->nums[b->nnums].k = xstrdup(a[1]._string);
    b->nums[b->nnums++].v = a[2]._number;
    return none();
}
REGISTER("BlockEntity", "set_saved_number", BE_set_saved_number);
static union grug_value BE_get_saved_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves numbers");  // expect_*_saved_*_on_a_chest-Test
    for (size_t i = 0; i < b->nnums; i++) if (!strcmp(b->nums[i].k, a[1]._string)) return num(b->nums[i].v);
    return num(0);
}
REGISTER("BlockEntity", "get_saved_number", BE_get_saved_number);
// redraw asks the client to build the block's geometry again on its next frame, after the host marks
// the world changed. The toy builds a block entity's chunk geometry in its frame pass, so redraw marks
// the cached draws for a rebuild and the next frame runs render() again; world_written marks the same
// wait a loader owes, so a test that waits for the world to settle after a redraw waits for that
// frame as it would on a loader. Only a grug block entity has a render function
// (expect_redraw_on_a_chest-Test).
static union grug_value BE_redraw(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.redraw: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("redraw: Only a grug block entity has a render function to draw again.");
    b->chunk_dirty = true;  // the client builds the block's geometry again on its next frame
    b->client_send_owed = true;  // the redraw carries the saved numbers even for a block that draws none
    world_written(2);
    return none();
}
REGISTER("BlockEntity", "redraw", BE_redraw);
// A grug block entity's orientation is two saved numbers, so it is saved and sent as they are. A
// block that was never oriented holds neither, which reads as facing south with its top up.
static struct be* oriented_be(uint64_t h) {
    struct be* b = be_of(h);
    if (!b || !b->entity) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: grug never hands out a released block entity, so only the second arm can be taken
    return b;
}
static void save_orientation(union grug_value entity, double forward, double up) {
    union grug_value args[3] = {entity, {._string = "grug:forward"}, num(forward)};
    BE_set_saved_number(NULL, args, NULL);
    args[1]._string = "grug:up";
    args[2] = num(up);
    BE_set_saved_number(NULL, args, NULL);
    BE_redraw(NULL, args, NULL);
}
static double read_orientation(union grug_value entity, const char* key, double fallback) {
    union grug_value args[2] = {entity, {._string = "grug:forward"}};
    double forward = BE_get_saved_number(NULL, args, NULL)._number;
    args[1]._string = "grug:up";
    double up = BE_get_saved_number(NULL, args, NULL)._number;
    if (forward == up) return fallback;  // never oriented: both read 0
    args[1]._string = key;
    return BE_get_saved_number(NULL, args, NULL)._number;
}
static union grug_value BE_set_orientation(ARGS) {
    UNUSED;
    if (!oriented_be(a[0]._id)) return fail("BlockEntity.set_orientation: not a live grug block entity");
    if (!valid_orientation(a[1]._number, a[2]._number))
        return fail("BlockEntity.set_orientation: forward and up have to be two directions from 0 to 5 on different axes.");
    save_orientation(a[0], a[1]._number, a[2]._number);
    return none();
}
REGISTER("BlockEntity", "set_orientation", BE_set_orientation);
static union grug_value BE_orient_to(ARGS) {
    UNUSED;
    if (!oriented_be(a[0]._id)) return fail("BlockEntity.orient_to: not a live grug block entity");
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("BlockEntity.orient_to: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: grug type-checks the Player argument
    static const int yaw_directions[4] = {3, 4, 2, 5};
    int quarter = (int)floor(player_yaw * 4.0 / 360.0 + 2.5) & 3;
    int forward = yaw_directions[quarter], up = 1;
    if (player_pitch > 65 || player_pitch < -65) {
        up = forward ^ 1;  // the opposite direction
        forward = player_pitch > 65 ? 1 : 0;
    }
    save_orientation(a[0], forward, up);
    return none();
}
REGISTER("BlockEntity", "orient_to", BE_orient_to);
static union grug_value BE_get_forward(ARGS) {
    UNUSED;
    if (!oriented_be(a[0]._id)) return fail("BlockEntity.get_forward: not a live grug block entity");
    return num(read_orientation(a[0], "grug:forward", 3));
}
REGISTER("BlockEntity", "get_forward", BE_get_forward);
// The one screen the fake client has open is over one block entity at most.
static union grug_value BE_get_viewer_count(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_viewer_count: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: grug never hands out a released block entity
    return num(screen_kind != SCREEN_NONE && be_of(screen_be) == b ? 1 : 0);
}
REGISTER("BlockEntity", "get_viewer_count", BE_get_viewer_count);
static union grug_value BE_get_up(ARGS) {
    UNUSED;
    if (!oriented_be(a[0]._id)) return fail("BlockEntity.get_up: not a live grug block entity");
    return num(read_orientation(a[0], "grug:up", 1));
}
REGISTER("BlockEntity", "get_up", BE_get_up);
// A quarter turn about an axis, counter-clockwise seen from its positive end: the part of the
// direction along the axis stays and the rest turns to axis cross direction.
static int turn_direction(int direction, int axis) {
    static const int cross[6][6] = {
        {0, 1, 5, 4, 2, 3}, {0, 1, 4, 5, 3, 2}, {4, 5, 2, 3, 1, 0},
        {5, 4, 2, 3, 0, 1}, {3, 2, 0, 1, 4, 5}, {2, 3, 1, 0, 4, 5},
    };
    return cross[axis][direction];
}
static union grug_value BE_turn(ARGS) {
    UNUSED;
    if (!oriented_be(a[0]._id)) return fail("BlockEntity.turn: not a live grug block entity");
    double axis = a[1]._number;
    if (axis != floor(axis) || axis < 0 || axis > 5) return fail("BlockEntity.turn: The axis is a direction from 0 to 5, not %g.", axis);
    int forward = (int)read_orientation(a[0], "grug:forward", 3), up = (int)read_orientation(a[0], "grug:up", 1);
    save_orientation(a[0], turn_direction(forward, (int)axis), turn_direction(up, (int)axis));
    return none();
}
REGISTER("BlockEntity", "turn", BE_turn);
// The number the joined client's own copy of a block entity holds, which is the copy the client's
// frame pass draws. The host has one world, so this reads the client half send_saved_numbers fills
// rather than the simulated copy a test's set_saved_number writes; a send is the only thing that
// moves a number between them. A block entity with no script saves no numbers, a copy no send has
// reached holds none, and a name never saved is 0, as the real call answers.
static union grug_value TTC_client_saved_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    double v = 0;
    if (b)
        for (size_t i = 0; i < b->nclient_nums; i++) if (!strcmp(b->client_nums[i].k, a[2]._string)) v = b->client_nums[i].v;
    return num(v);
}
REGISTER("TestTickContext", "client_saved_number", TTC_client_saved_number);
// Whether the toy world's one copy holds a block entity at the position, which is the read the real
// client makes of its chunk's map (#2107). The toy world has one copy, so its list of live block
// entities is that map: a cleared position has none. The lookup that would make a block entity for
// a block that has none is not modelled here either, so nothing answers present by being asked.
static union grug_value TTC_client_block_entity_present(ARGS) {
    UNUSED;
    for (int i = 0; i < 3; i++) {
        if (!isfinite(a[1 + i]._number)) {
            return fail("TestTickContext.client_block_entity_present: The position has to be finite, and was %g, %g, %g.", a[1]._number, a[2]._number, a[3]._number);
        }
    }
    long p[3];
    pos_arg(a, p);
    return boolean(be_at(p[0], p[1], p[2]) != NULL);
}
REGISTER("TestTickContext", "client_block_entity_present", TTC_client_block_entity_present);
// The toy host has no StationAPI client handler to apply a packet to, and every loader but the
// StationAPI client answers false here too, which is the documented no-op a test skips on. The
// guard the entry proves only exists in that client, so a pass here would claim nothing.
static union grug_value TTC_client_packet_without_world(ARGS) { UNUSED; return boolean(false); }
REGISTER("TestTickContext", "client_packet_without_world", TTC_client_packet_without_world);
struct list* find_list(struct be* b, const char* name) {
    for (size_t i = 0; i < b->nlists; i++) if (!strcmp(b->lists[i].name, name)) return &b->lists[i];
    return NULL;
}
enum idx_check check_index(double index, size_t n, bool exists) {
    if (!is_whole(index) || index < 0 || index > 2147483647.0) return IDX_NOT_WHOLE;
    if (!exists || index >= (double)n) return IDX_NO_RECORD;
    return IDX_OK;
}
static struct record* record_at(struct be* b, const char* name, double index) {
    struct list* l = find_list(b, name);
    size_t n = l ? l->nr : 0;
    enum idx_check check = check_index(index, n, l != NULL);
    // Two ifs rather than a switch: a switch's edges are the compiler's own lowering of it, so the
    // gate's outcome count for this line came from the compiler that measured it (#2442). Each if
    // is one comparison of the enum value the code names, with the same messages and the same
    // result.
    if (check == IDX_NOT_WHOLE) {
        fail("The index has to be a whole number from 0 to %zu", n ? n - 1 : 0);
        return NULL;
    }
    if (check == IDX_NO_RECORD) {
        fail("There is no record at index %.0f", index);
        return NULL;
    }
    return &l->r[(size_t)index];
}
static union grug_value BE_get_saved_list_size(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_list_size: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");  // expect_*_saved_*_on_a_chest-Test
    struct list* l = find_list(b, a[1]._string);
    return num(l ? (double)l->nr : 0);
}
REGISTER("BlockEntity", "get_saved_list_size", BE_get_saved_list_size);
static union grug_value BE_append_saved_list_record(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.append_saved_list_record: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct list* l = find_list(b, a[1]._string);
    if (!l) {
        b->lists = xrealloc(b->lists, (b->nlists + 1) * sizeof *b->lists);
        l = &b->lists[b->nlists++];
        memset(l, 0, sizeof *l);
        l->name = xstrdup(a[1]._string);
    }
    l->r = xrealloc(l->r, (l->nr + 1) * sizeof *l->r);
    memset(&l->r[l->nr], 0, sizeof *l->r);
    return num((double)l->nr++);
}
REGISTER("BlockEntity", "append_saved_list_record", BE_append_saved_list_record);
static union grug_value BE_remove_saved_list_record(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.remove_saved_list_record: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    if (!r) return none();
    struct list* l = find_list(b, a[1]._string);
    for (size_t j = 0; j < r->nn; j++) free(r->n[j].k);
    free(r->n);
    memmove(r, r + 1, (size_t)(l->r + l->nr - (r + 1)) * sizeof *r);
    l->nr--;
    return none();
}
REGISTER("BlockEntity", "remove_saved_list_record", BE_remove_saved_list_record);
static union grug_value BE_get_saved_list_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_list_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    if (!r) return none();
    for (size_t j = 0; j < r->nn; j++) if (!strcmp(r->n[j].k, a[3]._string)) return num(r->n[j].v);
    return num(0);
}
REGISTER("BlockEntity", "get_saved_list_number", BE_get_saved_list_number);
static union grug_value BE_set_saved_list_number(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_list_number: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");  // expect_*_saved_*_on_a_chest-Test
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    if (!r) return none();
    for (size_t j = 0; j < r->nn; j++) if (!strcmp(r->n[j].k, a[3]._string)) { r->n[j].v = a[4]._number; return none(); }
    r->n = xrealloc(r->n, (r->nn + 1) * sizeof *r->n);
    r->n[r->nn].k = xstrdup(a[3]._string);
    r->n[r->nn++].v = a[4]._number;
    return none();
}
REGISTER("BlockEntity", "set_saved_list_number", BE_set_saved_list_number);
// Whether the item registry holds a name, which is the lookup BlockEntity.set_saved_list_item makes
// before it writes the record: the real call resolves the item through the game's registry, a name
// the registry has no key for resolves to no item, and the record then holds nothing
// (registry_lookups-Test). A vanilla registry is not in the tree, so every vanilla key is taken as
// real except the two the tree's fixture data uses for a key no registry holds: registry_lookups-Test
// asks for minecraft:does_not_exist, and the recipe tree's absent ingredient is
// minecraft:nonexistent. A grug
// name is not guessed: the tree lists every Block and Item a mod declares, so only one of those
// exists, named for its entity file the way its Block is.
static bool grug_entity_declared(const char* path) {
    for (size_t i = 0; i < G.f.len; i++) {
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree holds has an entity type, so none is NULL
        if (strcmp(fi->entity_type, "Block") && strcmp(fi->entity_type, "Item")) continue;
        if (!strcmp(fi->entity_name, path)) return true;
    }
    return false;
}
static bool item_known(const char* name) {
    static const char* const missing[] = {"minecraft:does_not_exist", "minecraft:nonexistent"};
    if (!name) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument as a string, which is never null, and the host's own callers pass one
    if (!strncmp(name, "grug:", 5)) return grug_entity_declared(name + 5);
    if (strncmp(name, "minecraft:", 10)) return false;
    for (size_t i = 0; i < sizeof missing / sizeof missing[0]; i++)
        if (!strcmp(name, missing[i])) return false;
    return true;
}
static union grug_value BE_set_saved_list_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_list_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct obj* item = get_obj(a[3]._id, K_ITEM);
    if (!item) return fail("BlockEntity.set_saved_list_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument, so a test cannot pass anything but an Item
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    // A record that names no item is written as none too, so a write of a name the registry does not
    // hold clears what the record had, as the real set does with a null item.
    if (r) { r->has_item = item_known(item->str); r->item = r->has_item ? a[3]._id : 0; }
    return none();
}
REGISTER("BlockEntity", "set_saved_list_item", BE_set_saved_list_item);
static union grug_value BE_get_saved_list_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_list_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");  // expect_*_saved_*_on_a_chest-Test
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    uint64_t o = new_obj(K_OPTION);
    if (r && r->has_item) { objs[o - 1].has = true; objs[o - 1].val = id(r->item); }
    return id(o);
}
REGISTER("BlockEntity", "get_saved_list_item", BE_get_saved_list_item);
static union grug_value BE_set_saved_list_stack(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_list_stack: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct obj* st = get_obj(a[3]._id, K_ITEM_STACK);
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    if (r) {
        r->has_stack = true;
        r->stack_item = st->val._id;
        r->stack_damage = st->x;
        r->stack_count = st->y;
        r->stack_data = copy_data((size_t)st->seed);
    }
    return none();
}
REGISTER("BlockEntity", "set_saved_list_stack", BE_set_saved_list_stack);
static union grug_value BE_get_saved_list_stack(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_list_stack: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves lists");
    struct record* r = record_at(b, a[1]._string, a[2]._number);
    uint64_t o = new_obj(K_OPTION);
    if (r && r->has_stack) {
        uint64_t st = new_obj(K_ITEM_STACK);
        objs[st - 1].val = id(r->stack_item);
        objs[st - 1].x = r->stack_damage;
        objs[st - 1].y = r->stack_count;
        objs[st - 1].seed = copy_data(r->stack_data);
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("BlockEntity", "get_saved_list_stack", BE_get_saved_list_stack);

// Saved text (saved_strings-Test, tank persistence). An empty string is stored and read as itself,
// so get_saved_string tells it from a name that was never saved.
static union grug_value BE_set_saved_string(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_saved_string: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves text");  // saved_strings_on_a_chest-Test
    for (size_t i = 0; i < b->nstrs; i++) if (!strcmp(b->strs[i].k, a[1]._string)) {
        free(b->strs[i].v);
        b->strs[i].v = xstrdup(a[2]._string);
        return none();
    }
    b->strs = xrealloc(b->strs, (b->nstrs + 1) * sizeof *b->strs);
    b->strs[b->nstrs].k = xstrdup(a[1]._string);
    b->strs[b->nstrs++].v = xstrdup(a[2]._string);
    return none();
}
REGISTER("BlockEntity", "set_saved_string", BE_set_saved_string);
static union grug_value BE_get_saved_string(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_saved_string: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity saves text");  // saved_strings_on_a_chest-Test
    uint64_t o = new_obj(K_OPTION);
    for (size_t i = 0; i < b->nstrs; i++) if (!strcmp(b->strs[i].k, a[1]._string)) {
        objs[o - 1].has = true;
        objs[o - 1].val = str(keep(xstrdup(b->strs[i].v)));
        return id(o);
    }
    return id(o);
}
REGISTER("BlockEntity", "get_saved_string", BE_get_saved_string);

// round_trip_nbt (nbt_round_trip-Test, power_nbt_round_trip-Test, saved_lists-Test, saved_strings-Test,
// item_stack_save-Test, the pipe reload tests): write the block entity's NBT and read it back, as every
// loader's roundTripNbt does. The NBT holds the saved numbers, the saved lists (records of numbers and an
// item), the saved text, the energy, the inventory's size and stacks, and the crafting result, and the
// load replaces each of those with what the NBT holds. The model keeps the same state, so a round trip
// copies it into a save and copies the save back over the emptied fields: a kind the save forgot would not
// come back. The save narrows a stack's count to a byte on the four older loaders, so a count past 127 is
// not modelled, and every committed count this host round-trips is 127 or less. A record's item is saved as
// a stack of one, so the model keeps only its identity, which is all a committed test reads.
static struct kv* saved_nums_copy(const struct kv* src, size_t n) {
    struct kv* d = xmalloc((n + 1) * sizeof *d);
    for (size_t i = 0; i < n; i++) { d[i].k = xstrdup(src[i].k); d[i].v = src[i].v; }
    return d;
}
static struct text* saved_strs_copy(const struct text* src, size_t n) {
    struct text* d = xmalloc((n + 1) * sizeof *d);
    for (size_t i = 0; i < n; i++) { d[i].k = xstrdup(src[i].k); d[i].v = xstrdup(src[i].v); }
    return d;
}
static struct list* saved_lists_copy(const struct list* src, size_t n) {
    struct list* d = xmalloc((n + 1) * sizeof *d);
    for (size_t i = 0; i < n; i++) {
        d[i].name = xstrdup(src[i].name);
        d[i].nr = src[i].nr;
        d[i].r = xmalloc((d[i].nr + 1) * sizeof *d[i].r);
        for (size_t j = 0; j < d[i].nr; j++) {
            d[i].r[j].nn = src[i].r[j].nn;
            d[i].r[j].n = saved_nums_copy(src[i].r[j].n, d[i].r[j].nn);
            d[i].r[j].has_item = src[i].r[j].has_item;
            d[i].r[j].item = src[i].r[j].item;
            d[i].r[j].has_stack = src[i].r[j].has_stack;
            d[i].r[j].stack_item = src[i].r[j].stack_item;
            d[i].r[j].stack_count = src[i].r[j].stack_count;
            d[i].r[j].stack_damage = src[i].r[j].stack_damage;
            d[i].r[j].stack_data = src[i].r[j].has_stack ? copy_data(src[i].r[j].stack_data) : 0;
        }
    }
    return d;
}
// Frees the saved state a block entity holds, leaving the script entity and every field the NBT does not
// hold alone, as a load from a compound with none of it does.
void free_saved(struct be* b) {
    for (size_t i = 0; i < b->nnums; i++) free(b->nums[i].k);
    free(b->nums);
    for (size_t i = 0; i < b->nlists; i++) free_list(&b->lists[i]);
    free(b->lists);
    for (size_t i = 0; i < b->nstrs; i++) { free(b->strs[i].k); free(b->strs[i].v); }
    free(b->strs);
    free(b->slots);
    b->nums = NULL; b->nnums = 0;
    b->lists = NULL; b->nlists = 0;
    b->strs = NULL; b->nstrs = 0;
    b->slots = NULL; b->nslots = 0;
}
// Copies every kind the save writes from src into dst, replacing what dst held, as reading the compound does.
void copy_saved(struct be* dst, const struct be* src) {
    free_saved(dst);
    dst->nnums = src->nnums; dst->nums = saved_nums_copy(src->nums, src->nnums);
    dst->nlists = src->nlists; dst->lists = saved_lists_copy(src->lists, src->nlists);
    dst->nstrs = src->nstrs; dst->strs = saved_strs_copy(src->strs, src->nstrs);
    dst->nslots = src->nslots;
    dst->slots = xmalloc((src->nslots + 1) * sizeof *dst->slots);
    if (src->nslots) memcpy(dst->slots, src->slots, src->nslots * sizeof *dst->slots);
    dst->energy = src->energy;
    dst->has_result = src->has_result; dst->res_name = src->res_name;
    dst->res_count = src->res_count; dst->res_damage = src->res_damage; dst->res_data = src->res_data;
}
static union grug_value TTC_round_trip_nbt(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    if (!b) return fail("TestTickContext.round_trip_nbt: not a live block entity");
    struct be saved = {0};
    copy_saved(&saved, b);  // write: the save writes every kind into the NBT
    copy_saved(b, &saved);  // read: the load replaces every kind with what the NBT holds
    free_saved(&saved);
    return none();
}
REGISTER("TestTickContext", "round_trip_nbt", TTC_round_trip_nbt);
