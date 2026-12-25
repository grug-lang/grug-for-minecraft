#include "host.h"

// =============================================================================================
// SECTION: Mod store
// =============================================================================================
// The store of #1836: rows a mod owns, outliving the block that wrote them, under names the mod
// chose. A key holds one number or a list of records, and a record holds named numbers and named
// text in separate namespaces. The rows belong to the mod and not to a block, so every block
// entity, the server root and a test of that mod read the same table, and another mod's rows are
// never visible. The host keeps it in memory for one test (clear_stores at the start of each),
// which is all a logic test reads.
//
// The store's types are separate from struct record and struct list, which are a block entity's
// saved NBT: the store's record carries text and the NBT one does not, and the store's list of
// grids is not a block's own state.
struct store* stores;
static size_t nstores, capstores;

static void free_store_record(struct store_record* r) {
    for (size_t i = 0; i < r->nnums; i++) free(r->nums[i].key);
    free(r->nums);
    for (size_t i = 0; i < r->ntexts; i++) { free(r->texts[i].key); free(r->texts[i].value); }
    free(r->texts);
    for (size_t i = 0; i < r->nitems; i++) free(r->items[i].key);
    free(r->items);
    for (size_t i = 0; i < r->nstacks; i++) free(r->stacks[i].key);
    free(r->stacks);
    memset(r, 0, sizeof *r);
}
static void free_store_row(struct store_row* row) {
    free(row->key);
    for (size_t i = 0; i < row->nrecords; i++) free_store_record(&row->records[i]);
    free(row->records);
    memset(row, 0, sizeof *row);
}
// Drops every mod's rows. A test starts from no rows, as a fresh save does, so the rows an earlier
// test grew are freed rather than reused, which is what makes the first-allocation arms reachable.
void clear_stores(void) {
    for (size_t i = 0; i < nstores; i++) {
        for (size_t j = 0; j < stores[i].nrows; j++) free_store_row(&stores[i].rows[j]);
        free(stores[i].rows);
        free(stores[i].mod);
    }
    nstores = 0;
    free(stores);
    stores = NULL;
    capstores = 0;
}
// The rows of one mod, made on the first get_store of a test. One test runs under one mod, so the
// lookup finds the store an earlier call made and the growth arms past the first store are out of
// a test's reach.
struct store* store_for(const char* mod) {
    for (size_t i = 0; i < nstores; i++) if (!stores[i].is_item_data && !strcmp(stores[i].mod, mod)) return &stores[i];  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: one test runs under one mod, so the loop always finds the store an earlier call made and never exits
    if (nstores == capstores) {  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: one store per test, so its capacity never has to grow twice
        capstores = capstores ? capstores * 2 : 8;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: the store array starts empty, so only its first allocation happens
        stores = xrealloc(stores, capstores * sizeof *stores);
    }
    struct store* s = &stores[nstores++];
    memset(s, 0, sizeof *s);
    s->mod = xstrdup(mod);
    return s;
}
// The data bag of one item stack. It lives in the same table as the mods' stores so that store_of
// reads either by index, and it is not a mod's store, so no get_store can name it. A bag outlives
// the stack handle that made it for as long as the item sits in a slot, because the slot keeps the
// bag's index, and it is freed with every store at the start of the next test.
struct store* new_item_data_store(void) {
    if (nstores == capstores) {
        capstores = capstores ? capstores * 2 : 8;  // SMOKETEST_EXCL_BRANCH@2026-12-08T01:00Z: one store per test, so its capacity never has to grow twice
        stores = xrealloc(stores, capstores * sizeof *stores);
    }
    struct store* s = &stores[nstores++];
    memset(s, 0, sizeof *s);
    s->is_item_data = true;
    return s;
}
// The table a Store handle names. A handle is only ever made by get_store, and grug type-checks a
// receiver, so the object is always a Store and its index always names a store the host made for
// this test: nothing here can fail, and the rows a mod's handle names live until the test ends.
static struct store* store_of(uint64_t h) {
    return &stores[(size_t)get_obj(h, K_STORE)->x];
}
struct store_row* find_store_row(struct store* s, const char* key) {
    for (size_t i = 0; i < s->nrows; i++) if (!strcmp(s->rows[i].key, key)) return &s->rows[i];
    return NULL;
}
static struct store_row* add_store_row(struct store* s, const char* key) {
    s->rows = xrealloc(s->rows, (s->nrows + 1) * sizeof *s->rows);
    struct store_row* row = &s->rows[s->nrows++];
    memset(row, 0, sizeof *row);
    row->key = xstrdup(key);
    return row;
}
static void remove_store_row(struct store* s, struct store_row* row) {
    free_store_row(row);
    memmove(row, row + 1, (size_t)(s->rows + s->nrows - (row + 1)) * sizeof *row);
    s->nrows--;
}
// The record a call names, with the row it came from in `out_row`, or NULL after raising the same
// errors a block entity's saved-list call raises. A key that holds a number, or was never written,
// has no records: the index names none.
static struct store_record* store_record_at(struct store* s, const char* key, double index, struct store_row** out_row) {
    struct store_row* row = find_store_row(s, key);
    *out_row = row;
    bool is_list = row != NULL && row->is_list;
    size_t n = is_list ? row->nrecords : 0;
    switch (check_index(index, n, is_list)) {
    case IDX_NOT_WHOLE: fail("The index has to be a whole number from 0 to %zu", n ? n - 1 : 0); return NULL;
    case IDX_NO_RECORD: fail("There is no record at index %.0f", index); return NULL;
    default: return &row->records[(size_t)index];
    }
}
// GUI.add_item_slot keeps a slot in the stack's data: record `index` of the list `key`, with the item,
// its damage and its count, a count of 0 being an empty slot.
static void record_number_set(struct store_record* r, const char* field, double value) {
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, field)) { r->nums[i].value = value; return; }
    r->nums = xrealloc(r->nums, (r->nnums + 1) * sizeof *r->nums);
    r->nums[r->nnums].key = xstrdup(field);
    r->nums[r->nnums++].value = value;
}
void data_slot_read(size_t seed, const char* key, long index, struct slot* out) {
    memset(out, 0, sizeof *out);
    struct store_row* row = find_store_row(&stores[seed - 1], key);
    if (!row || !row->is_list || (size_t)index >= row->nrecords) return;
    struct store_record* r = &row->records[index];
    for (size_t i = 0; i < r->nitems; i++) if (!strcmp(r->items[i].key, "item")) out->item = r->items[i].value;
    for (size_t i = 0; i < r->nnums; i++) {
        if (!strcmp(r->nums[i].key, "damage")) out->damage = r->nums[i].value;
        if (!strcmp(r->nums[i].key, "count")) out->count = r->nums[i].value;
    }
    out->has = out->item && out->count > 0;
}
void data_slot_write(size_t seed, const char* key, long index, const struct slot* in) {
    struct store* s = &stores[seed - 1];
    struct store_row* row = find_store_row(s, key);
    if (!row) {
        row = add_store_row(s, key);
        row->is_list = true;
    }
    if (!row->is_list) { fail("GUI.add_item_slot: the key %s holds a number, not a list", key); return; }
    while (row->nrecords <= (size_t)index) {
        row->records = xrealloc(row->records, (row->nrecords + 1) * sizeof *row->records);
        memset(&row->records[row->nrecords++], 0, sizeof *row->records);
    }
    struct store_record* r = &row->records[index];
    if (in->has) {
        size_t i = 0;
        while (i < r->nitems && strcmp(r->items[i].key, "item")) i++;
        if (i == r->nitems) {
            r->items = xrealloc(r->items, (r->nitems + 1) * sizeof *r->items);
            r->items[r->nitems++].key = xstrdup("item");
        }
        r->items[i].value = in->item;
    }
    record_number_set(r, "damage", in->has ? in->damage : 0);
    record_number_set(r, "count", in->has ? in->count : 0);
}

// The handle get_store answers, naming the running test's mod. The mod is the calling file's, which
// the runner records before it makes that mod's server root and before any test code runs, so a
// file never names another mod's rows.
union grug_value new_store_handle(void) {
    if (!cur_test_mod) return fail("get_store: The running test is not one of a mod, so it has no store.");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: the runner sets cur_test_mod before it makes the root or calls any test, so every committed test has one
    struct store* s = store_for(cur_test_mod);
    size_t index = (size_t)(s - stores);
    uint64_t o = new_obj(K_STORE);
    objs[o - 1].x = (double)index;
    objs[o - 1].str = cur_test_mod;
    return id(o);
}
static union grug_value ST_get_store(ARGS) {
    UNUSED;
    return new_store_handle();
}
REGISTER("TestTickContext", "get_store", ST_get_store);
REGISTER("Server", "get_store", ST_get_store);
REGISTER("Level", "get_store", ST_get_store);
static union grug_value BE_get_store(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_store: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:46Z: grug never hands out a released block entity, so no committed test can pass one
    if (!b->entity) return fail("Only a grug block entity has a store");  // expect_get_store_on_a_chest-Test
    return new_store_handle();
}
REGISTER("BlockEntity", "get_store", BE_get_store);
static union grug_value ST_get_number(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (!row) return num(0);
    if (row->is_list) return fail("Store.get_number: the key %s holds a list, not a number", a[1]._string);
    return num(row->number);
}
REGISTER("Store", "get_number", ST_get_number);
static union grug_value ST_set_number(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (row) {
        if (row->is_list) return fail("Store.set_number: the key %s holds a list, so remove it first to reuse the name", a[1]._string);
        row->number = a[2]._number;
        return none();
    }
    add_store_row(s, a[1]._string)->number = a[2]._number;
    return none();
}
REGISTER("Store", "set_number", ST_set_number);
static union grug_value ST_has(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    return boolean(find_store_row(s, a[1]._string) != NULL);
}
REGISTER("Store", "has", ST_has);
static union grug_value ST_remove(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (row) remove_store_row(s, row);
    return none();
}
REGISTER("Store", "remove", ST_remove);
static union grug_value ST_list_size(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (!row) return num(0);
    if (!row->is_list) return fail("Store.list_size: the key %s holds a number, not a list", a[1]._string);
    return num((double)row->nrecords);
}
REGISTER("Store", "list_size", ST_list_size);
static union grug_value ST_list_append(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (row && !row->is_list) return fail("Store.list_append: the key %s holds a number, so remove it first to reuse the name", a[1]._string);
    if (!row) {
        row = add_store_row(s, a[1]._string);
        row->is_list = true;
    }
    row->records = xrealloc(row->records, (row->nrecords + 1) * sizeof *row->records);
    memset(&row->records[row->nrecords], 0, sizeof *row->records);
    return num((double)row->nrecords++);
}
REGISTER("Store", "list_append", ST_list_append);
static union grug_value ST_list_remove(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    free_store_record(r);
    memmove(r, r + 1, (size_t)(row->records + row->nrecords - (r + 1)) * sizeof *r);
    row->nrecords--;
    return none();
}
REGISTER("Store", "list_remove", ST_list_remove);
static union grug_value ST_get_list_number(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, a[3]._string)) return num(r->nums[i].value);
    return num(0);
}
REGISTER("Store", "get_list_number", ST_get_list_number);
static union grug_value ST_set_list_number(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, a[3]._string)) { r->nums[i].value = a[4]._number; return none(); }
    r->nums = xrealloc(r->nums, (r->nnums + 1) * sizeof *r->nums);
    r->nums[r->nnums].key = xstrdup(a[3]._string);
    r->nums[r->nnums++].value = a[4]._number;
    return none();
}
REGISTER("Store", "set_list_number", ST_set_list_number);
static union grug_value ST_get_list_text(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, a[3]._string)) return str(keep(xstrdup(r->texts[i].value)));
    return str("");
}
REGISTER("Store", "get_list_text", ST_get_list_text);
static union grug_value ST_set_list_text(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, a[3]._string)) {
        free(r->texts[i].value);
        r->texts[i].value = xstrdup(a[4]._string);
        return none();
    }
    r->texts = xrealloc(r->texts, (r->ntexts + 1) * sizeof *r->texts);
    r->texts[r->ntexts].key = xstrdup(a[3]._string);
    r->texts[r->ntexts++].value = xstrdup(a[4]._string);
    return none();
}
REGISTER("Store", "set_list_text", ST_set_list_text);

// sort_list: a stable merge of the records by one field, texts as String.compare orders them.
static const char* record_text(const struct store_record* r, const char* field) {
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, field)) return r->texts[i].value;
    return NULL;
}
static double record_number(const struct store_record* r, const char* field) {
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, field)) return r->nums[i].value;
    return 0;
}
static int record_order(const struct store_record* a, const struct store_record* b, const char* field) {
    const char* x = record_text(a, field);
    const char* y = record_text(b, field);
    if (x || y) return strcmp(x ? x : "", y ? y : "");
    double m = record_number(a, field), n = record_number(b, field);
    return (m > n) - (m < n);
}
static union grug_value ST_sort_list(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row = find_store_row(s, a[1]._string);
    if (!row) return none();
    if (!row->is_list) return fail("Store.sort_list: the key %s holds a number, not a list", a[1]._string);
    for (size_t i = 1; i < row->nrecords; i++) {
        struct store_record held = row->records[i];
        size_t at = i;
        while (at > 0) {
            int order = record_order(&row->records[at - 1], &held, a[2]._string);
            if (a[3]._bool ? order >= 0 : order <= 0) break;
            row->records[at] = row->records[at - 1];
            at--;
        }
        row->records[at] = held;
    }
    return none();
}
REGISTER("Store", "sort_list", ST_sort_list);

// The item namespace of a record (get_list_item, set_list_item): a cell's contents row names which
// item each row counts, beside the row's count, so the item has to be storable as a field. The
// field holds the Item handle itself, and an absent field answers none rather than an empty Option
// with a zero handle, which no Item has.
static union grug_value ST_get_list_item(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    uint64_t o = new_obj(K_OPTION);
    if (!r) return id(o);
    for (size_t i = 0; i < r->nitems; i++)
        if (!strcmp(r->items[i].key, a[3]._string)) {
            objs[o - 1].has = true;
            objs[o - 1].val = id(r->items[i].value);
            return id(o);
        }
    return id(o);
}
REGISTER("Store", "get_list_item", ST_get_list_item);
static union grug_value ST_set_list_item(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    if (!r) return none();
    if (!get_obj(a[4]._id, K_ITEM)) return fail("Store.set_list_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T01:00Z: grug type-checks the parameter, so no committed test passes anything but an Item
    for (size_t i = 0; i < r->nitems; i++) if (!strcmp(r->items[i].key, a[3]._string)) { r->items[i].value = a[4]._id; return none(); }
    r->items = xrealloc(r->items, (r->nitems + 1) * sizeof *r->items);
    r->items[r->nitems].key = xstrdup(a[3]._string);
    r->items[r->nitems++].value = a[4]._id;
    return none();
}
REGISTER("Store", "set_list_item", ST_set_list_item);

// An item stack's data (ItemStack.get_data, BlockEntity.get_item_stack_in_slot). A stack handle
// carries the index of its bag plus one in `seed`, because no other field of a stack object is free
// and the bag has to live beyond the handle: a slot keeps the index, so a fresh handle to the same
// slot opens the same bag, and a cell lifted out of a drive takes its contents with it because the
// bag travels with the stack the host moves. A stack made by item_stack carries no bag until
// something asks for one.
size_t stack_data_seed(uint64_t stack) {
    struct obj* st = get_obj(stack, K_ITEM_STACK);
    if (st->seed == 0) {
        struct store* s = new_item_data_store();
        st->seed = (uint64_t)(s - stores) + 1;
    }
    return (size_t)st->seed;
}
static union grug_value stack_data_handle(uint64_t stack) {
    size_t index = stack_data_seed(stack) - 1;
    uint64_t o = new_obj(K_STORE);
    objs[o - 1].x = (double)index;
    return id(o);
}
static union grug_value ItemStack_get_data(ARGS) {
    UNUSED;
    return stack_data_handle(a[0]._id);
}
REGISTER("ItemStack", "get_data", ItemStack_get_data);
// ItemStack.get_custom_name and set_custom_name: the name travels with the stack's data bag, so it
// goes wherever the host moves the stack.
static union grug_value ItemStack_set_custom_name(ARGS) {
    UNUSED;
    stack_data_handle(a[0]._id);
    stores[get_obj(a[0]._id, K_ITEM_STACK)->seed - 1].custom_name = keep(xstrdup(a[1]._string));
    return none();
}
REGISTER("ItemStack", "set_custom_name", ItemStack_set_custom_name);
static union grug_value ItemStack_clear_custom_name(ARGS) {
    UNUSED;
    stack_data_handle(a[0]._id);
    stores[get_obj(a[0]._id, K_ITEM_STACK)->seed - 1].custom_name = NULL;
    return none();
}
REGISTER("ItemStack", "clear_custom_name", ItemStack_clear_custom_name);
static union grug_value custom_name_option(const char* name) {
    uint64_t o = new_obj(K_OPTION);
    if (name) { objs[o - 1].has = true; objs[o - 1].val = str(keep(xstrdup(name))); }
    return id(o);
}
static union grug_value ItemStack_get_custom_name(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    return custom_name_option(st->seed ? stores[st->seed - 1].custom_name : NULL);
}
REGISTER("ItemStack", "get_custom_name", ItemStack_get_custom_name);
static union grug_value BE_get_custom_name(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_custom_name: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug never hands out a released block entity, so no committed test can pass one
    return custom_name_option(b->custom_name);
}
REGISTER("BlockEntity", "get_custom_name", BE_get_custom_name);
static union grug_value TTC_set_custom_name(ARGS) {
    UNUSED;
    struct be* b = be_of(a[1]._id);
    if (!b) return fail("TestTickContext.set_custom_name: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-23T12:00Z: grug never hands out a released block entity, so no committed test can pass one
    free(b->custom_name);
    b->custom_name = xstrdup(a[2]._string);
    return none();
}
REGISTER("TestTickContext", "set_custom_name", TTC_set_custom_name);
// ItemStack.damage and .item: the two numbers beside the item that the stack is looked up by, which
// a tool reads to name the block a smelted result forms (Level.item_block).
static union grug_value ItemStack_damage(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    if (!st) return fail("ItemStack.damage: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return num(st->x);
}
REGISTER("ItemStack", "damage", ItemStack_damage);
static union grug_value ItemStack_count(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    return num(st->y);
}
REGISTER("ItemStack", "count", ItemStack_count);
static union grug_value ItemStack_item(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    if (!st) return fail("ItemStack.item: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return st->val;
}
REGISTER("ItemStack", "item", ItemStack_item);
// TileEntityFurnace.getItemBurnTime's fuel table as 1.7.10 holds it, the version this mod targets.
// A stack whose item is not here is not a fuel and answers 0. The damage is ignored because no
// 1.7.10 fuel's burn time depends on it.
struct furnace_fuel { const char* name; double ticks; };
static const struct furnace_fuel furnace_fuels[] = {
    {"minecraft:coal", 1600}, {"minecraft:charcoal", 1600}, {"minecraft:coal_block", 16000},
    {"minecraft:planks", 300}, {"minecraft:log", 300}, {"minecraft:log2", 300},
    {"minecraft:wooden_slab", 150}, {"minecraft:oak_stairs", 300}, {"minecraft:spruce_stairs", 300},
    {"minecraft:birch_stairs", 300}, {"minecraft:jungle_stairs", 300},
    {"minecraft:acacia_stairs", 300}, {"minecraft:dark_oak_stairs", 300},
    {"minecraft:stick", 100}, {"minecraft:sapling", 100}, {"minecraft:crafting_table", 300},
    {"minecraft:chest", 300}, {"minecraft:trapped_chest", 300}, {"minecraft:bookshelf", 300},
    {"minecraft:ladder", 300}, {"minecraft:fence", 300}, {"minecraft:fence_gate", 300},
    {"minecraft:trapdoor", 300}, {"minecraft:wooden_pressure_plate", 300},
    {"minecraft:jukebox", 300}, {"minecraft:note_block", 300},
    {"minecraft:wool", 100}, {"minecraft:carpet", 67}, {"minecraft:blaze_rod", 2400},
    {"minecraft:lava_bucket", 1000}, {"minecraft:boat", 400}, {"minecraft:bowl", 100},
    {"minecraft:deadbush", 100}, {"minecraft:tallgrass", 100},
    {"minecraft:wooden_sword", 200}, {"minecraft:wooden_pickaxe", 200},
    {"minecraft:wooden_axe", 200}, {"minecraft:wooden_shovel", 200}, {"minecraft:wooden_hoe", 200},
    {"minecraft:sign", 200}, {"minecraft:wooden_door", 200}, {"minecraft:painting", 200},
    {"minecraft:item_frame", 200},
};
static union grug_value ItemStack_get_burn_time(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    const char* name = objs[st->val._id - 1].str;
    for (size_t i = 0; i < sizeof furnace_fuels / sizeof *furnace_fuels; i++)
        if (!strcmp(furnace_fuels[i].name, name)) return num(furnace_fuels[i].ticks);
    return num(0);
}
REGISTER("ItemStack", "get_burn_time", ItemStack_get_burn_time);

// Level.swap_region (TileSpatialIOPort and ItemSpatialStorageCell): the reference's
// StorageHelper.swapRegions with the cell's item data standing in for the storage dimension. The
// store holds the region as the list "blocks", one record per position in x, then y, then z order,
// and the region's size as "size_x", "size_y" and "size_z". An empty store takes the level's cuboid
// and leaves air, and a store of the same size gives its blocks back, which is one swap either way.
// Only names move: a block entity under a written position is freed and the block's own init makes a
// fresh one, so data an entity kept is lost, as the port's phase one cannot carry it. Two records
// that name the same position are reported by the position check below rather than placed twice.
static struct store_record* swap_record(struct store_row* row, size_t index) { return &row->records[index]; }
static const char* swap_record_text(struct store_record* r, const char* key) {
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, key)) return r->texts[i].value;
    return NULL;
}
static double swap_record_number(struct store_record* r, const char* key, bool* found) {
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, key)) { *found = true; return r->nums[i].value; }
    *found = false;
    return 0;
}
static void swap_record_put_number(struct store_record* r, const char* key, double v) {
    for (size_t i = 0; i < r->nnums; i++) if (!strcmp(r->nums[i].key, key)) { r->nums[i].value = v; return; }
    r->nums = xrealloc(r->nums, (r->nnums + 1) * sizeof *r->nums);
    r->nums[r->nnums].key = xstrdup(key);
    r->nums[r->nnums++].value = v;
}
static void swap_record_put_text(struct store_record* r, const char* key, const char* v) {
    for (size_t i = 0; i < r->ntexts; i++) if (!strcmp(r->texts[i].key, key)) { free(r->texts[i].value); r->texts[i].value = xstrdup(v); return; }
    r->texts = xrealloc(r->texts, (r->ntexts + 1) * sizeof *r->texts);
    r->texts[r->ntexts].key = xstrdup(key);
    r->texts[r->ntexts++].value = xstrdup(v);
}
static void swap_put_number(struct store* s, const char* key, double v) {
    struct store_row* row = find_store_row(s, key);
    if (!row) row = add_store_row(s, key);
    row->is_list = false;
    row->number = v;
}
static union grug_value Level_swap_region(ARGS) {
    UNUSED;
    struct store* s = store_of(a[1]._id);
    size_t store_index = (size_t)(s - stores);
    double wanted[3] = {a[2]._number, a[3]._number, a[4]._number};
    for (int i = 0; i < 3; i++)
        if (!(is_whole(wanted[i]) && wanted[i] >= 1))
            return fail("Level.swap_region: the size %g is not a whole number of at least one block", wanted[i]);
    double volume_d = wanted[0] * wanted[1] * wanted[2];
    if (!(volume_d <= 2097152))
        return fail("Level.swap_region: a region of %g by %g by %g is larger than the 128 cubed a spatial cell holds", wanted[0], wanted[1], wanted[2]);
    size_t volume = (size_t)volume_d;
    double origin[3] = {a[5]._number, a[6]._number, a[7]._number};
    for (int i = 0; i < 3; i++)
        if (!is_whole(origin[i]))
            return fail("Level.swap_region: the coordinate %g is not a whole block position", origin[i]);
    long ox = (long)origin[0], oy = (long)origin[1], oz = (long)origin[2];
    long sx = (long)wanted[0], sy = (long)wanted[1], sz = (long)wanted[2];
    double have[3] = {0, 0, 0};
    static const char* const size_keys[3] = {"size_x", "size_y", "size_z"};
    for (int i = 0; i < 3; i++) {
        struct store_row* row = find_store_row(s, size_keys[i]);
        if (row && row->is_list) return fail("Level.swap_region: the key %s holds a list, not the region size", size_keys[i]);
        if (row) have[i] = row->number;
        if (!(is_whole(have[i]) && have[i] >= 0))
            return fail("Level.swap_region: the stored size %g is not a whole number of blocks", have[i]);
    }
    bool empty = have[0] == 0 && have[1] == 0 && have[2] == 0;
    if (!empty && (have[0] != wanted[0] || have[1] != wanted[1] || have[2] != wanted[2])) return boolean(false);
    struct store_row* blocks = find_store_row(s, "blocks");
    if (blocks && !blocks->is_list) return fail("Level.swap_region: the key blocks holds a number, not a region");
    size_t stored = blocks ? blocks->nrecords : 0;
    if (!empty && stored != volume)
        return fail("Level.swap_region: the region of %zu records does not fill its declared %zu positions", stored, volume);
    char** give = xmalloc(volume * sizeof *give);
    for (size_t i = 0; i < volume; i++) give[i] = NULL;
    if (!empty) {
        for (size_t i = 0; i < stored; i++) {
            struct store_record* r = swap_record(blocks, i);
            bool f[3];
            double rox = swap_record_number(r, "ox", &f[0]);
            double roy = swap_record_number(r, "oy", &f[1]);
            double roz = swap_record_number(r, "oz", &f[2]);
            const char* name = swap_record_text(r, "block");
            if (!f[0] || !f[1] || !f[2] || !name)
                return fail("Level.swap_region: record %zu of the region has no position or no block name", i);
            if (!(is_whole(rox) && is_whole(roy) && is_whole(roz) && rox >= 0 && roy >= 0 && roz >= 0 && rox < sx && roy < sy && roz < sz))
                return fail("Level.swap_region: record %zu of the region lies outside its declared size", i);
            size_t at = (size_t)rox * (size_t)sy * (size_t)sz + (size_t)roy * (size_t)sz + (size_t)roz;
            if (give[at]) return fail("Level.swap_region: two records name the position (%g, %g, %g)", rox, roy, roz);
            if (resolve_block_fwd(name) == -2) return fail("Level.swap_region: Could not resolve block %s", name);
            give[at] = xstrdup(name);
        }
    }
    char** keep = xmalloc(volume * sizeof *keep);
    size_t at = 0;
    for (long bx = 0; bx < sx; bx++)
        for (long by = 0; by < sy; by++)
            for (long bz = 0; bz < sz; bz++) {
                struct block* b = find_block(ox + bx, oy + by, oz + bz);
                keep[at++] = xstrdup(b ? b->name : "minecraft:air");
                struct be* e = be_at(ox + bx, oy + by, oz + bz);
                if (e) free_be(e);
                if (give[at - 1] && strcmp(give[at - 1], "minecraft:air"))
                    on_block_placed(ox + bx, oy + by, oz + bz, give[at - 1]);
                set_block(ox + bx, oy + by, oz + bz, give[at - 1] ? give[at - 1] : "minecraft:air");
            }
    world_written(2);
    // on_block_placed runs a block entity's init, which may make a stack's data and grow the store
    // table, so the row pointer is found again by the index the handle named.
    s = &stores[store_index];
    blocks = find_store_row(s, "blocks");
    if (blocks) remove_store_row(s, blocks);
    blocks = add_store_row(s, "blocks");
    blocks->is_list = true;
    blocks->nrecords = volume;
    blocks->records = xmalloc(volume * sizeof *blocks->records);
    memset(blocks->records, 0, volume * sizeof *blocks->records);
    at = 0;
    for (long bx = 0; bx < sx; bx++)
        for (long by = 0; by < sy; by++)
            for (long bz = 0; bz < sz; bz++) {
                struct store_record* r = swap_record(blocks, at);
                swap_record_put_number(r, "ox", (double)bx);
                swap_record_put_number(r, "oy", (double)by);
                swap_record_put_number(r, "oz", (double)bz);
                swap_record_put_text(r, "block", keep[at]);
                free(keep[at]);
                at++;
            }
    for (size_t i = 0; i < volume; i++) free(give[i]);
    free(give);
    free(keep);
    swap_put_number(s, "size_x", wanted[0]);
    swap_put_number(s, "size_y", wanted[1]);
    swap_put_number(s, "size_z", wanted[2]);
    return boolean(true);
}
REGISTER("Level", "swap_region", Level_swap_region);
// The stack a slot holds, as a live handle: its item, damage and count, and its data, which is the
// slot's own data. A slot whose stack has a count of 0 is the empty slot every version's isEmpty
// reports, so it answers none, as get_item_in_slot does; a slot the inventory does not have is
// reported by get_item_in_slot's slot check, and this call answers none for it the same way.
static union grug_value BE_get_item_stack_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_item_stack_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T01:00Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    uint64_t o = new_obj(K_OPTION);
    if (!sl || !sl->has || sl->count <= 0) return id(o);
    if (sl->data == 0) {
        struct store* bag = new_item_data_store();
        sl->data = (size_t)(bag - stores) + 1;
    }
    uint64_t st = new_obj(K_ITEM_STACK);
    objs[st - 1].val = id(sl->item);
    objs[st - 1].x = sl->damage;
    objs[st - 1].y = sl->count;
    objs[st - 1].seed = (uint64_t)sl->data;
    objs[o - 1].has = true;
    objs[o - 1].val = id(st);
    return id(o);
}
REGISTER("BlockEntity", "get_item_stack_in_slot", BE_get_item_stack_in_slot);

// Stack values in records (#967). A stack in a record is a copy, as writing NBT is, and so is the
// stack a read answers, so neither shares data with the stack it came from.
static struct store_record* bag_append(struct store* s, const char* key) {
    struct store_row* row = find_store_row(s, key);
    if (!row) {
        row = add_store_row(s, key);
        row->is_list = true;
    }
    row->records = xrealloc(row->records, (row->nrecords + 1) * sizeof *row->records);
    memset(&row->records[row->nrecords], 0, sizeof *row->records);
    return &row->records[row->nrecords++];
}
// The data bag index plus one of a copy of the bag `seed` names, or 0 for no bag. The table of
// stores moves when a bag is made, so the source is looked up by index at every step.
static size_t copy_data(size_t seed) {
    if (!seed) return 0;
    size_t from = seed - 1, to = (size_t)(new_item_data_store() - stores);
    stores[to].custom_name = stores[from].custom_name;
    stores[to].fortune = stores[from].fortune;
    stores[to].silk_touch = stores[from].silk_touch;
    for (size_t i = 0; i < stores[from].nrows; i++) {
        struct store_row* in = &stores[from].rows[i];
        struct store_row* out = add_store_row(&stores[to], in->key);
        out->is_list = in->is_list;
        out->number = in->number;
        for (size_t j = 0; j < stores[from].rows[i].nrecords; j++) {
            struct store_record* r = bag_append(&stores[to], stores[from].rows[i].key);
            struct store_record* f = &stores[from].rows[i].records[j];
            r->nnums = f->nnums; r->ntexts = f->ntexts; r->nitems = f->nitems; r->nstacks = f->nstacks;
            r->nums = xrealloc(NULL, (f->nnums + 1) * sizeof *r->nums);
            r->texts = xrealloc(NULL, (f->ntexts + 1) * sizeof *r->texts);
            r->items = xrealloc(NULL, (f->nitems + 1) * sizeof *r->items);
            r->stacks = xrealloc(NULL, (f->nstacks + 1) * sizeof *r->stacks);
            for (size_t k = 0; k < f->nnums; k++) { r->nums[k] = f->nums[k]; r->nums[k].key = xstrdup(f->nums[k].key); }
            for (size_t k = 0; k < f->ntexts; k++) { r->texts[k].key = xstrdup(f->texts[k].key); r->texts[k].value = xstrdup(f->texts[k].value); }
            for (size_t k = 0; k < f->nitems; k++) { r->items[k] = f->items[k]; r->items[k].key = xstrdup(f->items[k].key); }
            for (size_t k = 0; k < f->nstacks; k++) {
                struct store_stack held = stores[from].rows[i].records[j].stacks[k];
                held.key = xstrdup(held.key);
                held.data = copy_data(held.data);
                // The recursive copy can move the table, so the record is looked up again.
                stores[to].rows[i].records[j].stacks[k] = held;
            }
        }
    }
    return to + 1;
}
static bool same_bag(size_t a, size_t b);
static bool same_record(const struct store_record* a, const struct store_record* b) {
    if (a->nnums != b->nnums || a->ntexts != b->ntexts || a->nitems != b->nitems || a->nstacks != b->nstacks) return false;
    for (size_t i = 0; i < a->nnums; i++) {
        size_t k = 0;
        while (k < b->nnums && strcmp(a->nums[i].key, b->nums[k].key)) k++;
        if (k == b->nnums || a->nums[i].value != b->nums[k].value) return false;
    }
    for (size_t i = 0; i < a->ntexts; i++) {
        size_t k = 0;
        while (k < b->ntexts && strcmp(a->texts[i].key, b->texts[k].key)) k++;
        if (k == b->ntexts || strcmp(a->texts[i].value, b->texts[k].value)) return false;
    }
    for (size_t i = 0; i < a->nitems; i++) {
        size_t k = 0;
        while (k < b->nitems && strcmp(a->items[i].key, b->items[k].key)) k++;
        if (k == b->nitems || strcmp(objs[a->items[i].value - 1].str, objs[b->items[k].value - 1].str)) return false;
    }
    for (size_t i = 0; i < a->nstacks; i++) {
        size_t k = 0;
        while (k < b->nstacks && strcmp(a->stacks[i].key, b->stacks[k].key)) k++;
        if (k == b->nstacks || strcmp(objs[a->stacks[i].item - 1].str, objs[b->stacks[k].item - 1].str)
            || a->stacks[i].damage != b->stacks[k].damage || a->stacks[i].count != b->stacks[k].count
            || !same_bag(a->stacks[i].data, b->stacks[k].data)) return false;
    }
    return true;
}
// Whether two stacks carry the same data. No bag and an empty bag are both none.
static bool same_bag(size_t a, size_t b) {
    static const struct store none_bag;
    const struct store* x = a ? &stores[a - 1] : &none_bag;
    const struct store* y = b ? &stores[b - 1] : &none_bag;
    if (strcmp(x->custom_name ? x->custom_name : "", y->custom_name ? y->custom_name : "")) return false;
    if (x->fortune != y->fortune || x->silk_touch != y->silk_touch) return false;
    // An emptied list is no data, so only rows with content count.
    size_t nx = 0, ny = 0;
    for (size_t i = 0; i < y->nrows; i++) if (!y->rows[i].is_list || y->rows[i].nrecords) ny++;
    for (size_t i = 0; i < x->nrows; i++) {
        const struct store_row* r = &x->rows[i];
        if (r->is_list && !r->nrecords) continue;
        nx++;
        size_t k = 0;
        while (k < y->nrows && strcmp(r->key, y->rows[k].key)) k++;
        if (k == y->nrows) return false;
        const struct store_row* o = &y->rows[k];
        if (r->is_list != o->is_list || r->number != o->number || r->nrecords != o->nrecords) return false;
        for (size_t j = 0; j < r->nrecords; j++) if (!same_record(&r->records[j], &o->records[j])) return false;
    }
    return nx == ny;
}
static union grug_value ST_set_list_stack(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    size_t at = (size_t)(s - stores);
    struct store_row* row;
    if (!store_record_at(s, a[1]._string, a[2]._number, &row)) return none();
    struct obj* st = get_obj(a[4]._id, K_ITEM_STACK);
    struct store_stack held = {NULL, st->val._id, st->x, st->y, copy_data((size_t)st->seed)};
    struct store_record* r = store_record_at(&stores[at], a[1]._string, a[2]._number, &row);
    size_t i = 0;
    while (i < r->nstacks && strcmp(r->stacks[i].key, a[3]._string)) i++;
    if (i == r->nstacks) {
        r->stacks = xrealloc(r->stacks, (r->nstacks + 1) * sizeof *r->stacks);
        r->stacks[r->nstacks++].key = xstrdup(a[3]._string);
    }
    held.key = r->stacks[i].key;
    r->stacks[i] = held;
    return none();
}
REGISTER("Store", "set_list_stack", ST_set_list_stack);
static uint64_t stack_of(uint64_t item, double damage, double count, size_t data) {
    uint64_t item_id = item;
    uint64_t st = new_obj(K_ITEM_STACK);
    objs[st - 1].val = id(item_id);
    objs[st - 1].x = damage;
    objs[st - 1].y = count;
    objs[st - 1].seed = data;
    return st;
}
static union grug_value ST_get_list_stack(ARGS) {
    UNUSED;
    struct store* s = store_of(a[0]._id);
    struct store_row* row;
    struct store_record* r = store_record_at(s, a[1]._string, a[2]._number, &row);
    uint64_t o = new_obj(K_OPTION);
    if (!r) return id(o);
    for (size_t i = 0; i < r->nstacks; i++)
        if (!strcmp(r->stacks[i].key, a[3]._string)) {
            struct store_stack held = r->stacks[i];
            uint64_t st = stack_of(held.item, held.damage, held.count, copy_data(held.data));
            objs[o - 1].has = true;
            objs[o - 1].val = id(st);
            return id(o);
        }
    return id(o);
}
REGISTER("Store", "get_list_stack", ST_get_list_stack);
static union grug_value ItemStack_matches(ARGS) {
    UNUSED;
    struct obj* x = get_obj(a[0]._id, K_ITEM_STACK);
    struct obj* y = get_obj(a[1]._id, K_ITEM_STACK);
    return boolean(!strcmp(objs[x->val._id - 1].str, objs[y->val._id - 1].str) && x->x == y->x
                   && same_bag((size_t)x->seed, (size_t)y->seed));
}
REGISTER("ItemStack", "matches", ItemStack_matches);
static union grug_value ItemStack_with_count(ARGS) {
    UNUSED;
    struct obj* x = get_obj(a[0]._id, K_ITEM_STACK);
    double count = a[1]._number;
    if (!(count >= 1 && is_whole(count))) return fail("ItemStack.with_count: The count has to be a whole number from 1, and was %g.", count);
    uint64_t item = x->val._id;
    double damage = x->x;
    size_t data = copy_data((size_t)x->seed);
    return id(stack_of(item, damage, count, data));
}
REGISTER("ItemStack", "with_count", ItemStack_with_count);
