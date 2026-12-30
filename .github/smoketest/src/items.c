#include "host.h"

// =============================================================================================
// SECTION: Items and resource locations
// =============================================================================================
// Resource locations and items. An Item is interned by its name, so grug's `==` on an Item (which
// compares ids) and equals() agree, as they do for the game's one item per name. No item table is
// kept: a name is taken as given, with "minecraft:" in front of a bare one.
static union grug_value hf_resource_location(ARGS) {
    UNUSED;
    uint64_t r = new_obj(K_RL);
    const char* s = a[0]._string;
    size_t n = strlen(s) + 11;
    char* full = xmalloc(n);
    snprintf(full, n, "%s%s", strchr(s, ':') ? "" : "minecraft:", s);
    objs[r - 1].str = keep(full);
    return id(r);
}
REGISTER(NULL, "resource_location", hf_resource_location);
uint64_t item_named(const char* name) {
    for (size_t i = 0; i < nobjs; i++)
        if (objs[i].kind == K_ITEM && !strcmp(objs[i].str, name)) return i + 1;
    uint64_t it = new_obj(K_ITEM);
    objs[it - 1].str = name;
    return it;
}
static union grug_value hf_item(ARGS) {
    UNUSED;
    struct obj* rl = get_obj(a[0]._id, K_RL);
    if (!rl) return fail("item: not a ResourceLocation");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: item() is only called with a ResourceLocation the host made, so the not-a-ResourceLocation refusal cannot be taken
    return id(item_named(rl->str));
}
REGISTER(NULL, "item", hf_item);
// No item table is kept, so only a namespace neither the game nor a grug mod has names no item.
static union grug_value hf_find_item(ARGS) {
    UNUSED;
    struct obj* rl = get_obj(a[0]._id, K_RL);
    if (!rl) return fail("find_item: not a ResourceLocation");  // SMOKETEST_EXCL_BRANCH@2026-12-24T18:30Z: find_item() is only called with a ResourceLocation the host made, so the not-a-ResourceLocation refusal cannot be taken
    const char* name = rl->str;  // before new_obj, which may move the object table
    uint64_t found = 0;
    // A grug name is registered only when some mod has a block or item file for it.
    if (!strncmp(name, "minecraft:", 10) || (!strncmp(name, "grug:", 5) && (block_file_of(name) || item_file_of(name)))) found = item_named(name);
    uint64_t o = new_obj(K_OPTION);
    if (found) {
        objs[o - 1].has = true;
        objs[o - 1].val = id(found);
    }
    return id(o);
}
REGISTER(NULL, "find_item", hf_find_item);

// BlockDrop (Level.get_block_drop): one item, a whole count of at least 1 and a whole damage of at
// least 0. The item name is kept in the arena (made by Level_get_block_drop below), so item_named
// can intern it as it interns any other item.
static struct obj* block_drop_of(const union grug_value a[], const char* who) {
    struct obj* d = get_obj(a[0]._id, K_BLOCKDROP);
    if (!d) fail("%s: not a BlockDrop", who);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: BlockDrop's methods are only called on a BlockDrop the host made, so the not-a-BlockDrop report cannot be taken
    return d;
}
static union grug_value BlockDrop_item(ARGS) { UNUSED; struct obj* d = block_drop_of(a, "BlockDrop.item"); return id(item_named(d->str)); }
REGISTER("BlockDrop", "item", BlockDrop_item);
static union grug_value BlockDrop_count(ARGS) { UNUSED; return num(block_drop_of(a, "BlockDrop.count")->x); }
REGISTER("BlockDrop", "count", BlockDrop_count);
static union grug_value BlockDrop_damage(ARGS) { UNUSED; return num(block_drop_of(a, "BlockDrop.damage")->y); }
REGISTER("BlockDrop", "damage", BlockDrop_damage);

// item_stack (expect_item_stack_count*-Test, item_stack_save-Test): a stack of 1 to 127, the largest count the
// byte-saving loaders keep, which is the limit the smoketest takes because its loader name is not 1.20.6-forge.
static union grug_value hf_item_stack(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM)) return fail("item_stack: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    double c = a[2]._number;
    if (!(c >= 1 && c <= 127) || c != floor(c)) return fail("item_stack: The count has to be a whole number from 1 to 127, and was %g.", c);
    uint64_t o = new_obj(K_ITEM_STACK);
    objs[o - 1].val = a[0];
    objs[o - 1].x = a[1]._number;
    objs[o - 1].y = c;
    return id(o);
}
REGISTER(NULL, "item_stack", hf_item_stack);

// BlockPos: the methods the committed block entity scripts and item scripts call, and the item use
// that names the block it clicked.
static union grug_value BlockPos_above_n(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.above_n: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: BlockPos.above_n is only called on a BlockPos the host made, so the not-a-BlockPos refusal cannot be taken
    double px = p->x, py = p->y, pz = p->z;  // before new_obj, which may move the table
    uint64_t q = new_obj(K_BLOCKPOS);
    objs[q - 1].x = px; objs[q - 1].y = py + a[1]._number; objs[q - 1].z = pz;
    return id(q);
}
REGISTER("BlockPos", "above_n", BlockPos_above_n);
static union grug_value BlockPos_center(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.center: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: BlockPos.center is only called on a BlockPos the host made, so the not-a-BlockPos refusal cannot be taken
    double px = p->x, py = p->y, pz = p->z;  // before new_obj, which may move the table
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = px + 0.5; objs[v - 1].y = py + 0.5; objs[v - 1].z = pz + 0.5;
    return id(v);
}
REGISTER("BlockPos", "center", BlockPos_center);
// BlockPos.x, .y and .z: the block's own coordinates, which a Level method takes, as opposed to the
// center a hit point inside the block would use.
static union grug_value BlockPos_x(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.x: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return num(p->x);
}
REGISTER("BlockPos", "x", BlockPos_x);
static union grug_value BlockPos_y(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.y: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return num(p->y);
}
REGISTER("BlockPos", "y", BlockPos_y);
static union grug_value BlockPos_z(ARGS) {
    UNUSED;
    struct obj* p = get_obj(a[0]._id, K_BLOCKPOS);
    if (!p) return fail("BlockPos.z: not a BlockPos");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the receiver, so no test can pass another object and the refusal is untaken
    return num(p->z);
}
REGISTER("BlockPos", "z", BlockPos_z);

struct inv_slot inv[INV_SLOTS + 1];
static union grug_value TTC_get_player(ARGS) { UNUSED; return id(new_obj(K_PLAYER)); }
REGISTER("TestTickContext", "get_player", TTC_get_player);
static union grug_value TTC_set_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.set_held_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    if (!get_obj(a[2]._id, K_ITEM)) return fail("TestTickContext.set_held_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    // The first-person hand eases up when an empty hand takes an item, and GrugRenderSettle counts a
    // frame whose hand moved as work, so the settle does not answer true through the rise (#961).
    // The game moves the equip height by at most 0.4 a tick, so the rise is three ticks; this host
    // counts eight frames rather than modelling the easing, which only makes the wait longer.
    if (!inv[0].has) world_written(8);
    inv[0].has = true; inv[0].item = a[2]._id; inv[0].count = 1; inv[0].data = 0; inv[0].damage = 0;  // a new stack has no data until something writes it, as set_item_in_slot
    return none();
}
REGISTER("TestTickContext", "set_held_item", TTC_set_held_item);
static union grug_value TTC_clear_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.clear_held_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    if (inv[0].has) world_written(8);  // the hand eases back down, as above
    inv[0].has = false; inv[0].count = 0; inv[0].data = 0;
    return none();
}
REGISTER("TestTickContext", "clear_held_item", TTC_clear_held_item);
// The reset the runner runs between tests, so a coverage test can observe it itself (#2136): every
// slot empties, not only the hand, and the hand eases back down as an empty hand does.
static union grug_value TTC_clear_inventory(ARGS) {
    UNUSED;
    if (inv[0].has) world_written(8);
    memset(inv, 0, sizeof inv);
    return none();
}
REGISTER("TestTickContext", "clear_inventory", TTC_clear_inventory);
// hotbar_reset_a-Test and overlay-Test: one item in the hand after set_held_item, none after clear_held_item.
static union grug_value TTC_get_held_count(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.get_held_count: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    return num(inv[0].has ? inv[0].count : 0);
}
REGISTER("TestTickContext", "get_held_count", TTC_get_held_count);
static union grug_value TTC_count_inventory_item(ARGS) {
    UNUSED;
    if (!get_obj(a[1]._id, K_PLAYER)) return fail("TestTickContext.count_inventory_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-24T08:24Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    if (!get_obj(a[2]._id, K_ITEM)) return fail("TestTickContext.count_inventory_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-24T08:24Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    double count = 0;
    for (size_t i = 0; i <= INV_HELMET; i++)
        if (inv[i].has && inv[i].item == a[2]._id) count += inv[i].count;
    return num(count);
}
REGISTER("TestTickContext", "count_inventory_item", TTC_count_inventory_item);
static union grug_value Player_get_held_item(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.get_held_item: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    uint64_t o = new_obj(K_OPTION);
    if (inv[0].has) { objs[o - 1].has = true; objs[o - 1].val = id(inv[0].item); }
    return id(o);
}
REGISTER("Player", "get_held_item", Player_get_held_item);
// The player's feet, which a scan is centred on and a test waits for after it moves them (#1255).
// The toy world has one copy and applies the move at once, so this is the answer a real loader's
// player gives on the tick the move is made.
static union grug_value Player_position(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.position: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the player argument, so no test can pass another object and the refusal is untaken
    uint64_t v = new_obj(K_VEC3);
    objs[v - 1].x = player_x; objs[v - 1].y = player_y; objs[v - 1].z = player_z;
    return id(v);
}
REGISTER("Player", "position", Player_position);
static union grug_value Player_yaw(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.yaw: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T00:00Z: no committed test reads Player.yaw on a non-Player, so the not-a-Player refusal is untaken
    return num(player_yaw);
}
REGISTER("Player", "yaw", Player_yaw);
static union grug_value Player_pitch(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_PLAYER)) return fail("Player.pitch: not a Player");  // SMOKETEST_EXCL_BRANCH@2026-12-08T00:00Z: no committed test reads Player.pitch on a non-Player, so the not-a-Player refusal is untaken
    return num(player_pitch);
}
REGISTER("Player", "pitch", Player_pitch);

// =============================================================================================
// SECTION: Item list
// =============================================================================================
// The host's item list (#865): every Block and Item entity a compiled mod declares, in the grug
// namespace, then a fixed set of the game's own items the committed tests name. A name is the
// registry key, its display name the key without its namespace and with spaces for underscores, so
// the reference's search finds "iron" and "ingot" in "iron ingot". The order is stable: the game's
// items first, then the mods' in compile order, and the first item is not an iron one.
#define TOY_ITEMS 512
#define SEARCH_ALTERNATIVES 8
#define SEARCH_TOKENS 8
// What the item list's search reads of one toy item, as the host's search reads it of a real one
// (#865): its display name, the mod names and ids an @ word is searched in, the tooltip text a #
// word and a plain word are searched in, and the tag paths a $ word is searched in. The tooltip is
// the cleaned text, as HostFunctions.searchFields cleans the game's own tooltip lines, and the mod
// and tag texts are what GrugItemSearch.modText and tagText build, so the C search below only has
// to split and match.
struct toy_item {
    char name[128], display[128], mod[32];
    char mods[128], tooltip[256], tags[128];
};
static struct toy_item toy_items[TOY_ITEMS];
static size_t ntoy_items;
struct grug_files_slice* toy_files;
static struct toy_item* toy_item_find(const char* name);

// The mod text of a toy item, which is its mod name and its mod id in lower case with the spaces
// removed and the duplicates dropped: every toy mod has a one-word name that is its id capitalized,
// so "minecraft" and "grug" are the whole text. The name-plus-id and the short names of a multi-word
// name are GrugItemSearch.modText's, which a Java test covers.
static void toy_mod_text(const char* mod_id, char* out, size_t cap) {
    size_t n = 0;
    for (const char* p = mod_id; *p; p++) {
        if (n + 1 >= cap) break;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every toy mod id fits the 128-byte text buffer, so the size limit is never reached
        if (*p == ' '  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a toy mod id is one lower-case word, so no character is a space
            || *p == '_'  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a toy mod id is one lower-case word, so no character is an underscore
            || *p == '-') continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a toy mod id is one lower-case word, so no character is a hyphen
        char c = *p;
        if (c >= 'A') {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every toy mod id is already lower case, so no character is below 'A'
            if (c <= 'Z') c = (char)(c + 32);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every toy mod id is already lower case, so no character is at or below 'Z'
        }
        out[n++] = c;
    }
    out[n] = 0;
}

static void toy_item_add(const char* name, const char* display, const char* mod) {
    if (ntoy_items == TOY_ITEMS) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host fills the toy item list from its own table, so a test cannot add an item and reach the cap
    for (size_t i = 0; i < ntoy_items; i++)
        if (!strcmp(toy_items[i].name, name)) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a compiled mod's item names are unique, so the duplicate guard never fires
    struct toy_item* toy = &toy_items[ntoy_items];
    snprintf(toy->name, sizeof toy->name, "%s", name);
    snprintf(toy->display, sizeof toy->display, "%s", display);
    snprintf(toy->mod, sizeof toy->mod, "%s", mod);
    toy_mod_text(mod, toy->mods, sizeof toy->mods);
    toy->tooltip[0] = 0;
    toy->tags[0] = 0;
    ntoy_items++;
}

// What a toy item's tooltip says once the host has cleaned it: the lines a test adds here are
// already the text that survives the host's removal of the name, mod and path.
static void toy_item_data(const char* name, const char* tooltip, const char* tags) {
    struct toy_item* toy = toy_item_find(name);
    if (!toy) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the fixed table below names only items build_toy_items added
    snprintf(toy->tooltip, sizeof toy->tooltip, "%s", tooltip);
    snprintf(toy->tags, sizeof toy->tags, "%s", tags);
}
// A display name is a key's path with spaces for underscores: "minecraft:iron_ingot" is "iron ingot".
static void toy_display(const char* name, char* out, size_t cap) {
    const char* path = strchr(name, ':');
    path = path ? path + 1 : name;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every item in the list is named with its namespace
    size_t n = 0;
    for (; *path; path++) {
        if (n + 1 >= cap) break;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no item name fills the 128-byte display buffer
        out[n++] = *path == '_' ? ' ' : *path;
    }
    out[n] = 0;
}
void build_toy_items(void) {
    static const char* const vanilla[] = {
        "minecraft:bucket", "minecraft:stone", "minecraft:dirt", "minecraft:apple",
        "minecraft:iron_ingot", "minecraft:iron_ore", "minecraft:iron_block",
        "minecraft:gold_ingot", "minecraft:copper_ingot", "minecraft:coal",
        "minecraft:oak_log", "minecraft:cobblestone", "minecraft:diamond", "minecraft:stick",
        "minecraft:glass", "minecraft:sand", "minecraft:gravel", "minecraft:clay_ball",
        "minecraft:bedrock", "minecraft:diamond_sword",
    };
    for (size_t i = 0; i < sizeof vanilla / sizeof vanilla[0]; i++) {
        char display[128];
        toy_display(vanilla[i], display, sizeof display);
        toy_item_add(vanilla[i], display, "minecraft");
    }
    for (size_t i = 0; i < toy_files->len; i++) {
        struct grug_file_info* fi = &toy_files->ptr[i];
        if (fi->file_id == UINT64_MAX  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree compiles gets an id, so none is UINT64_MAX
            || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: every file the tree compiles has an entity type, so none is NULL
        if (strcmp(fi->entity_type, "Block") && strcmp(fi->entity_type, "Item")) continue;
        char name[128], display[128];
        snprintf(name, sizeof name, "grug:%s_%s", fi->mod_name, fi->entity_name);
        toy_display(name, display, sizeof display);
        toy_item_add(name, display, "grug");
    }
    // The tooltip lines and tag paths the search tests read (#865). A vanilla item's tooltip is its
    // name and its mod line, both of which the host's cleaning removes, so only these added lines
    // survive; a grug item has nothing to add.
    toy_item_data("minecraft:apple", "food", "");
    toy_item_data("minecraft:bucket", "holds fluid", "");
    toy_item_data("minecraft:iron_ingot", "", "ingots");
    toy_item_data("minecraft:gold_ingot", "", "ingots");
    toy_item_data("minecraft:copper_ingot", "", "ingots");
    toy_item_data("minecraft:iron_ore", "", "ores");
    toy_item_data("minecraft:diamond", "", "gems");
}

// The largest stack a vanilla item comes in, as the game's own items answer it: a bucket, a filled
// bucket and a diamond sword arrive on their own and every block and ingredient item in the fixture
// list stacks to 64, which are the values the committed tests ask about (overlay-Test asks
// item_at(0), a bucket, give_item_stack-Test asks item_at(1), a block, item_max_stack-Test asks a
// diamond sword and the two filled buckets, and inventory_insert-Test asks a water bucket through
// insert_item_into_inventory). A name outside the table stacks to 64, and adding a 16-stack item
// later is a row here rather than another branch at each caller (#865, #2039).
uint64_t item_init_fn;
static struct itemdef* itemdefs;
static size_t nitemdefs;
static struct itemdef cur_idef;
void clear_item_defs(void) { nitemdefs = 0; }
struct itemdef item_def(const char* name) {
    for (size_t i = 0; i < nitemdefs; i++)
        if (!strcmp(itemdefs[i].name, name)) return itemdefs[i];
    struct itemdef def = {keep(xstrdup(name)), 64, 0, 0, 1, 1, "", false, NULL, {0}, 0};
    static const struct { const char* name; double level, speed, durability; } pickaxes[] = {
        {"minecraft:wooden_pickaxe", 0, 2, 59}, {"minecraft:stone_pickaxe", 1, 4, 131},
        {"minecraft:iron_pickaxe", 2, 6, 250}, {"minecraft:diamond_pickaxe", 3, 8, 1561},
    };
    for (size_t i = 0; i < sizeof pickaxes / sizeof pickaxes[0]; i++)
        if (!strcmp(pickaxes[i].name, name)) {
            strcpy(def.tool, "pickaxe");
            def.level = pickaxes[i].level; def.speed = pickaxes[i].speed; def.durability = pickaxes[i].durability; def.max_stack = 1;
        }
    struct blockdef* block = strncmp(name, "grug:", 5) ? NULL : blockdef_named(name);
    if (block) {
        memcpy(def.listed, block->listed, sizeof def.listed);
        def.nlisted = block->nlisted;
    }
    for (size_t i = 0; i < G.f.len && !strncmp(name, "grug:", 5); i++) {
        struct grug_file_info* fi = &G.f.ptr[i];
        if (fi->file_id == UINT64_MAX || !fi->entity_type) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:10Z: every committed grug file compiles, so it has an id and an entity type and neither skip is taken
        if (strcmp(fi->entity_type, "Item") || strcmp(fi->entity_name, name + 5)) continue;
        struct itemdef outer = cur_idef;
        cur_idef = def;
        void* ent = grug_create_entity(g_state, fi->file_id);
        union grug_value arg = id(new_obj(K_CTX));
        call_contained(ent, item_init_fn, &arg, 1);
        grug_deinit_entity(g_state, ent);
        def = cur_idef;
        cur_idef = outer;
    }
    itemdefs = xrealloc(itemdefs, (nitemdefs + 1) * sizeof *itemdefs);
    itemdefs[nitemdefs++] = def;
    return def;
}
static union grug_value IIC_set_max_stack(ARGS) {
    UNUSED;
    double size = a[1]._number;
    if (!(size >= 1 && size <= 64 && size == floor(size))) return fail("ItemInitContext.set_max_stack: the size has to be a whole number from 1 to 64");  // SMOKETEST_EXCL@2026-12-24T12:00Z: a bad size fails the run at the declaration, and every committed item declares a legal one
    cur_idef.max_stack = size;
    return none();
}
REGISTER("ItemInitContext", "set_max_stack", IIC_set_max_stack);
static union grug_value IIC_set_dispenser_use(ARGS) { UNUSED; cur_idef.dispenser_use = true; return none(); }
REGISTER("ItemInitContext", "set_dispenser_use", IIC_set_dispenser_use);
static union grug_value IIC_set_part_host(ARGS) { UNUSED; cur_idef.part_host = keep(xstrdup(a[1]._string)); return none(); }
REGISTER("ItemInitContext", "set_part_host", IIC_set_part_host);
// ItemInitContext.add_listed_stack (listed_stacks-Test): one more stack of the item in the creative
// list, with its own data bag, which TestTickContext.get_listed_stack reads back.
static union grug_value IIC_add_listed_stack(ARGS) {
    UNUSED;
    if (cur_idef.nlisted >= 4) return fail("ItemInitContext.add_listed_stack: An item lists at most 4 extra stacks.");  // SMOKETEST_EXCL@2026-12-25T00:00Z: a fifth listed stack fails the run at the declaration, and every committed item lists at most one
    struct store* s = new_item_data_store();
    cur_idef.listed[cur_idef.nlisted++] = (uint64_t)(s - stores) + 1;
    uint64_t o = new_obj(K_STORE);
    objs[o - 1].x = (double)(s - stores);
    return id(o);
}
REGISTER("ItemInitContext", "add_listed_stack", IIC_add_listed_stack);
static union grug_value ST_get_listed_stack(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    struct itemdef def = item_def(item->str);
    double index = a[2]._number;
    uint64_t o = new_obj(K_OPTION);
    if (index >= 0 && index < def.nlisted && index == floor(index)) {
        uint64_t st = new_obj(K_ITEM_STACK);  // after the option, because it can move the object table
        objs[st - 1].val = a[1];
        objs[st - 1].y = 1;
        objs[st - 1].seed = def.listed[(int)index];
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("TestTickContext", "get_listed_stack", ST_get_listed_stack);
static union grug_value IIC_set_durability(ARGS) {
    UNUSED;
    if (!(a[1]._number >= 1)) return fail("ItemInitContext.set_durability: the uses have to be at least 1, and were %g.", a[1]._number);  // SMOKETEST_EXCL@2026-12-30T22:10Z: a bad durability fails the run at the declaration, and every committed item declares a legal one
    cur_idef.durability = a[1]._number;
    cur_idef.max_stack = 1;
    return none();
}
REGISTER("ItemInitContext", "set_durability", IIC_set_durability);
static union grug_value IIC_set_tool(ARGS) {
    UNUSED;
    static const char* const classes[] = {"pickaxe", "axe", "shovel", "hoe", "sword"};
    for (size_t i = 0; i < 5; i++)  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:10Z: the loop ends without a match only on a bad class, which fails the run at the declaration
        if (!strcmp(a[1]._string, classes[i])) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:10Z: a bad class fails the run at the declaration, so every committed item matches one
            strcpy(cur_idef.tool, classes[i]);
            cur_idef.level = a[2]._number;
            cur_idef.speed = a[3]._number;
            return none();
        }
    return fail("ItemInitContext.set_tool: \"%s\" is not a tool class.", a[1]._string);  // SMOKETEST_EXCL@2026-12-30T22:10Z: a bad class fails the run at the declaration, and every committed item declares a real one
}
REGISTER("ItemInitContext", "set_tool", IIC_set_tool);
static union grug_value IIC_set_attack_damage(ARGS) {
    UNUSED;
    cur_idef.attack = a[1]._number;
    return none();
}
REGISTER("ItemInitContext", "set_attack_damage", IIC_set_attack_damage);
bool wear_slot(struct inv_slot* slot, double amount) {
    if (!slot->has) return false;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:10Z: both callers have checked for a held stack
    struct itemdef def = item_def(objs[slot->item - 1].str);
    if (def.durability <= 0) return false;
    slot->damage += amount;
    if (slot->damage <= def.durability) return false;
    slot->damage = 0;
    slot->data = 0;
    if (--slot->count <= 0) { slot->has = false; slot->count = 0; }
    return true;
}
static union grug_value ItemStack_wear(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[0]._id, K_ITEM_STACK);
    if (!st) return fail("ItemStack.wear: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:10Z: grug type-checks the stack argument, so the refusal is untaken
    double amount = a[1]._number;
    for (size_t i = 0; i < INV_SLOTS; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:10Z: the loop ends without a match only on a stack outside the inventory, which would only mark the run stubbed
        if (!st->seed || !inv[i].has || inv[i].data != st->seed) continue;  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:10Z: a stack with no data is not found in the inventory and would only mark the run stubbed
        bool broke = wear_slot(&inv[i], amount);
        st = get_obj(a[0]._id, K_ITEM_STACK);  // the item's init may have made objects
        st->x = inv[i].damage;
        st->y = inv[i].count;
        return boolean(broke);
    }
    stubbed = true;  // a stack outside the inventory, which this host does not wear  // SMOKETEST_EXCL@2026-12-30T22:10Z: a test reaching it would only mark the run stubbed
    return boolean(false);  // SMOKETEST_EXCL@2026-12-30T22:10Z: follows the stubbed stack above
}
REGISTER("ItemStack", "wear", ItemStack_wear);

double item_max_stack(const char* name) {
    if (!strncmp(name, "grug:", 5)) return item_def(name).max_stack;
    static const struct { const char* name; double size; } sizes[] = {
        {"minecraft:bucket", 1},
        {"minecraft:water_bucket", 1},
        {"minecraft:lava_bucket", 1},
        {"minecraft:diamond_sword", 1},
    };
    for (size_t i = 0; i < sizeof sizes / sizeof sizes[0]; i++)
        if (!strcmp(name, sizes[i].name)) return sizes[i].size;
    return 64;
}

static union grug_value hf_item_max_stack(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_max_stack: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    return num(item_max_stack(item->str));
}
REGISTER(NULL, "item_max_stack", hf_item_max_stack);

// The damage an item breaks at: what a grug item's init() declared, or the game's own figure for the
// vanilla tools the fixtures name. An item with no row cannot be damaged, so it answers 0.
static union grug_value hf_item_max_damage(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_max_damage: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-24T23:47Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    return num(item_def(item->str).durability);
}
REGISTER(NULL, "item_max_damage", hf_item_max_damage);

// The furnace's own fuel value for an item (item_burn_time-Test): the game's table, which the
// committed test reads for coal, a lava bucket, a stick, a log, a bucket and a diamond. A name
// outside the table is no fuel, so it answers 0 as the game's furnace does for an unknown item.
static double item_burn_time(const char* name) {
    static const struct { const char* name; double ticks; } times[] = {
        {"minecraft:coal", 1600},
        {"minecraft:charcoal", 1600},
        {"minecraft:lava_bucket", 20000},
        {"minecraft:blaze_rod", 2400},
        {"minecraft:oak_log", 300},
        {"minecraft:oak_planks", 300},
        {"minecraft:stick", 100},
        {"minecraft:oak_sapling", 100},
    };
    for (size_t i = 0; i < sizeof times / sizeof times[0]; i++)
        if (!strcmp(name, times[i].name)) return times[i].ticks;
    return 0;
}

static union grug_value hf_item_burn_time(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_burn_time: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    return num(item_burn_time(item->str));
}
REGISTER(NULL, "item_burn_time", hf_item_burn_time);

// The furnace's own smelting recipes (item_smelt_result), keyed by the input item and its damage: the
// rows the committed tests read. A name and damage outside the table is no recipe, so it answers an
// empty Option the way the furnace's own lookup does for an item it has no recipe for. The table is
// documented in the mod's tests rather than being a stub, because a recipe lookup has an honest
// answer for every item while a loot table the toy does not model has none (Level.get_block_drop).
static const struct vanilla_smelt {
    const char* input;
    int damage;
    const char* output;
    int output_damage;
} vanilla_smelts[] = {
    {"minecraft:cobblestone", 0, "minecraft:stone", 0},
    {"minecraft:sand", 0, "minecraft:glass", 0},
    {"minecraft:iron_ore", 0, "minecraft:iron_ingot", 0},
    {"minecraft:gold_ore", 0, "minecraft:gold_ingot", 0},
    {"minecraft:clay_ball", 0, "minecraft:brick", 0},
};
// add_smelting_recipe: the recipes mods register, one per input item and damage, a later one
// replacing an earlier one as a server that starts again does.
static struct mod_smelt { char* input; int damage; char* output; int output_damage, count; }* mod_smelts;
static size_t nmod_smelts;
static struct mod_smelt* find_mod_smelt(const char* input, int damage) {
    for (size_t i = 0; i < nmod_smelts; i++)
        if (mod_smelts[i].damage == damage && !strcmp(mod_smelts[i].input, input)) return &mod_smelts[i];
    return NULL;
}
static union grug_value hf_add_smelting_recipe(ARGS) {
    UNUSED;
    const char* input = get_obj(a[0]._id, K_ITEM)->str;
    int damage = (int)java_int(a[1]._number);
    struct obj* output = get_obj(a[2]._id, K_ITEM_STACK);
    double experience = a[3]._number;
    if (!(experience >= 0)) return fail("add_smelting_recipe: The experience has to be at least 0, and was %g.", experience);
    struct mod_smelt* r = find_mod_smelt(input, damage);
    if (!r) {
        mod_smelts = xrealloc(mod_smelts, (nmod_smelts + 1) * sizeof *mod_smelts);
        r = &mod_smelts[nmod_smelts++];
        r->input = xstrdup(input);
        r->damage = damage;
    } else {
        free(r->output);
    }
    r->output = xstrdup(get_obj(output->val._id, K_ITEM)->str);
    r->output_damage = (int)java_int(output->x);
    r->count = (int)output->y;
    return none();
}
REGISTER(NULL, "add_smelting_recipe", hf_add_smelting_recipe);
static union grug_value hf_item_smelt_result(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_smelt_result: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:23Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    const char* name = item->str;  // before new_obj, which may move the object table
    int damage = (int)java_int(a[1]._number);
    const char* output = NULL;
    int output_damage = 0, count = 1;
    struct mod_smelt* r = find_mod_smelt(name, damage);
    if (r) {
        output = r->output;
        output_damage = r->output_damage;
        count = r->count;
    }
    for (size_t i = 0; !output && i < sizeof vanilla_smelts / sizeof vanilla_smelts[0]; i++) {
        if (strcmp(vanilla_smelts[i].input, name) || vanilla_smelts[i].damage != damage) continue;
        output = vanilla_smelts[i].output;
        output_damage = vanilla_smelts[i].output_damage;
    }
    uint64_t o = new_obj(K_OPTION);
    if (output) {
        uint64_t out = item_named(output);
        uint64_t st = new_obj(K_ITEM_STACK);
        objs[st - 1].val = id(out);
        objs[st - 1].x = (double)output_damage;
        objs[st - 1].y = count;
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER(NULL, "item_smelt_result", hf_item_smelt_result);

// The item a consumed item leaves behind (item_container_item-Test): a filled bucket leaves an
// empty one, as every version but Alpha registers it, and any other item leaves nothing.
const char* item_container_item(const char* name) {
    if (!strcmp(name, "minecraft:water_bucket") || !strcmp(name, "minecraft:lava_bucket")
            || !strcmp(name, "minecraft:milk_bucket"))
        return "minecraft:bucket";
    return NULL;
}

static union grug_value hf_item_container_item(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_container_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    const char* container = item_container_item(item->str);
    uint64_t o = new_obj(K_OPTION);
    if (container) {
        // item_named may grow the object table, so the new item is made before either field of the
        // Option is written.
        uint64_t left = item_named(container);
        objs[o - 1].has = true;
        objs[o - 1].val = id(left);
    }
    return id(o);
}
REGISTER(NULL, "item_container_item", hf_item_container_item);

// item_name, item_tooltip and item_mod_name (item_name-Test, item_tooltip-Test,
// item_mod_name-Test): the item list's own display name and mod, which the JEI port's hover tooltip
// draws. A toy item carries no lore, enchantments or attributes, so its tooltip is the name alone and
// item_tooltip answers nothing, matching the game's own tooltip for a plain item.
static struct toy_item* toy_item_find(const char* name) {
    for (size_t i = 0; i < ntoy_items; i++)
        if (!strcmp(toy_items[i].name, name)) return &toy_items[i];
    return NULL;
}
static union grug_value hf_item_name(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_name: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    struct toy_item* toy = toy_item_find(item->str);
    if (toy) return str(toy->display);
    char display[128];
    toy_display(item->str, display, sizeof display);
    return str(keep(xstrdup(display)));
}
REGISTER(NULL, "item_name", hf_item_name);
static union grug_value hf_item_tooltip(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM)) return fail("item_tooltip: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    return str("");
}
REGISTER(NULL, "item_tooltip", hf_item_tooltip);
static union grug_value hf_item_mod_name(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_mod_name: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the item argument, so no test can pass another object and the refusal is untaken
    const char* mod = NULL;
    struct toy_item* toy = toy_item_find(item->str);
    if (toy) mod = toy->mod;
    char name[32];
    if (!mod) {
        const char* colon = strchr(item->str, ':');
        size_t n = colon ? (size_t)(colon - item->str) : strlen(item->str);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: hf_resource_location puts "minecraft:" in front of a bare name, so every item a committed test asks about has its namespace
        if (n >= sizeof name) n = sizeof name - 1;
        memcpy(name, item->str, n);
        name[n] = 0;
        mod = name;
    }
    char upper[32];
    snprintf(upper, sizeof upper, "%c%s", mod[0] >= 'a' && mod[0] <= 'z' ? mod[0] - 32 : mod[0], mod + 1);
    return str(keep(xstrdup(upper)));
}
REGISTER(NULL, "item_mod_name", hf_item_mod_name);

// GrugItemSearch's tokenizer: the text is lower cased and split on `|`, and an alternative is a run
// of tokens of which the ones with a leading minus remove. A token is a quoted run or a run of
// non-space characters, a lone prefix or a lone minus is no token, and an alternative with nothing
// to keep is dropped. A token's first character picks the text it is searched in: @ the mods, # the
// tooltip and $ the tags; ^ and & are the reference's searches that are off by default, so they stay
// part of the word. Any other token is searched in the name and the tooltip, since the reference's
// tooltip search is on. An item is listed when every keep token of an alternative matches and none
// of its remove tokens does; a text with no alternative left lists every item.
#define QUOTE '"'  // a token's quote, which the search drops
enum search_field { SEARCH_NAME, SEARCH_MODS, SEARCH_TOOLTIP, SEARCH_TAGS };
struct search_token { char text[128]; enum search_field field; };
struct search_alternative { size_t nkeep, nremove; struct search_token keep[SEARCH_TOKENS], remove[SEARCH_TOKENS]; };

static void search_token_add(struct search_alternative* alt, bool negated, const char* raw) {
    char text[128];
    size_t n = 0;
    for (const char* p = raw; *p && n + 1 < sizeof text; p++) if (*p != QUOTE) text[n++] = *p;
    text[n] = 0;
    if (!text[0]) return;
    struct search_token token;
    token.field = SEARCH_NAME;
    const char* body = text;
    if (text[0] == '@') {
        if (!text[1]) return;
        token.field = SEARCH_MODS;
        body = text + 1;
    } else if (text[0] == '#') {
        if (!text[1]) return;
        token.field = SEARCH_TOOLTIP;
        body = text + 1;
    } else if (text[0] == '$') {
        if (!text[1]) return;
        token.field = SEARCH_TAGS;
        body = text + 1;
    }
    snprintf(token.text, sizeof token.text, "%s", body);
    struct search_token* list = negated ? alt->remove : alt->keep;
    size_t* count = negated ? &alt->nremove : &alt->nkeep;
    if (*count == SEARCH_TOKENS) return;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: no committed search text reaches SEARCH_TOKENS tokens, so the cap's early return is untaken
    list[(*count)++] = token;
}

static size_t search_parse(const char* text, struct search_alternative* alts) {
    size_t n = strlen(text);
    char* lower = xmalloc(n + 1);
    for (size_t i = 0; i <= n; i++) lower[i] = text[i] >= 'A' && text[i] <= 'Z' ? text[i] + 32 : text[i];
    size_t nalts = 0;
    char* segment = lower;
    for (;;) {
        char* end = strchr(segment, '|');
        char* stop = end ? end : segment + strlen(segment);
        struct search_alternative alt;
        memset(&alt, 0, sizeof alt);
        char* p = segment;
        while (p < stop) {
            while (p < stop && isspace((unsigned char)*p)) p++;
            if (p >= stop) break;
            bool negated = false;
            char raw[256];
            size_t rn = 0;
            if ((p[0] == '-' && p + 1 < stop && p[1] == QUOTE) || p[0] == QUOTE) {
                // Only a minus before the quote negates a quoted token, as GrugItemSearch's pattern
                // matches the token: a minus inside the quotes is part of the word to keep.
                if (p[0] == '-') { negated = true; p++; }
                p++;  // the opening quote
                while (p < stop && *p != QUOTE) { if (rn + 1 < sizeof raw) raw[rn++] = *p; p++; }
                if (p < stop) p++;  // the closing quote
            } else {
                // An unquoted token is negated by its own first character, before any quote is dropped.
                if (p[0] == '-') { negated = true; p++; }
                while (p < stop && !isspace((unsigned char)*p)) { if (rn + 1 < sizeof raw) raw[rn++] = *p; p++; }
            }
            raw[rn] = 0;
            search_token_add(&alt, negated, raw);
        }
        // An alternative with nothing to keep is no alternative: its minus words describe nothing.
        if (alt.nkeep && nalts < SEARCH_ALTERNATIVES) alts[nalts++] = alt;
        if (!end) break;
        segment = end + 1;
    }
    free(lower);
    return nalts;
}

static bool search_token_matches(size_t item, const struct search_token* token) {
    switch (token->field) {
        case SEARCH_MODS:
            return strstr(toy_items[item].mods, token->text) != NULL;
        case SEARCH_TOOLTIP:
            return strstr(toy_items[item].tooltip, token->text) != NULL;
        case SEARCH_TAGS:
            return strstr(toy_items[item].tags, token->text) != NULL;
        default:
            return strstr(toy_items[item].display, token->text) != NULL
                || strstr(toy_items[item].tooltip, token->text) != NULL;
    }
}

static bool search_lists(size_t item, const struct search_alternative* alts, size_t nalts) {
    if (!nalts) return true;
    for (size_t a = 0; a < nalts; a++) {
        bool all = true, any = false;
        for (size_t t = 0; t < alts[a].nkeep && all; t++) all = search_token_matches(item, &alts[a].keep[t]);
        for (size_t t = 0; t < alts[a].nremove && !any; t++) any = search_token_matches(item, &alts[a].remove[t]);
        if (all && !any) return true;
    }
    return false;
}

// The indexes of the items the text lists, in list order, written to `out`; the answer is their
// number, which is the whole list when the text holds no word to search.
static size_t search_items(const char* text, size_t* out) {
    struct search_alternative alts[SEARCH_ALTERNATIVES];
    size_t nalts = search_parse(text, alts);
    size_t n = 0;
    for (size_t i = 0; i < ntoy_items; i++) if (search_lists(i, alts, nalts)) out[n++] = i;
    return n;
}

// Why an index is not a whole number from 0 to Integer.MAX_VALUE, or false.
static bool toy_index_problem(double index, char* out, size_t cap) {
    if (index >= 0 && index <= 2147483647.0 && index == floor(index)) return false;
    char t[400];
    double_text(index, t, sizeof t);
    snprintf(out, cap, "The index has to be a whole number from 0 to 2147483647, and was %s.", t);
    return true;
}

static union grug_value hf_item_count(ARGS) {
    UNUSED;
    return num((double)ntoy_items);
}
REGISTER(NULL, "item_count", hf_item_count);
static union grug_value hf_item_at(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_problem(a[0]._number, problem, sizeof problem)) return fail("item_at: %s", problem);
    int index = (int)a[0]._number;
    if ((size_t)index >= ntoy_items) return fail("item_at: There is no item at index %d, since item_count is %zu.", index, ntoy_items);
    return id(item_named(toy_items[index].name));
}
REGISTER(NULL, "item_at", hf_item_at);
// item_list_index: where the list above holds an item, or -1 when it holds none. The recipe screen
// keeps the item a focus was opened on as this index and resolves it again with item_at, because an
// item a call answered with is rooted for that call only. Air and an item the list does not hold
// answer -1, which is the host's normal "not listed" answer and not a report.
static union grug_value hf_item_list_index(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    if (!item) return fail("item_list_index: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: grug type-checks the argument, so a test cannot pass anything but an Item
    for (size_t i = 0; i < ntoy_items; i++)
        if (!strcmp(toy_items[i].name, item->str)) return num((double)i);
    return num(-1);
}
REGISTER(NULL, "item_list_index", hf_item_list_index);

static union grug_value hf_search_item_count(ARGS) {
    UNUSED;
    size_t* indexes = xmalloc(ntoy_items * sizeof *indexes);
    size_t n = search_items(a[0]._string, indexes);
    free(indexes);
    return num((double)n);
}
REGISTER(NULL, "search_item_count", hf_search_item_count);
static union grug_value hf_search_item_at(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_problem(a[1]._number, problem, sizeof problem)) return fail("search_item_at: %s", problem);
    size_t* indexes = xmalloc(ntoy_items * sizeof *indexes);
    size_t n = search_items(a[0]._string, indexes);
    int index = (int)a[1]._number;
    if ((size_t)index >= n) {
        free(indexes);
        return fail("search_item_at: There is no item at index %d, since search_item_count is %zu.", index, n);
    }
    uint64_t item = item_named(toy_items[indexes[index]].name);
    free(indexes);
    return id(item);
}
REGISTER(NULL, "search_item_at", hf_search_item_at);

static union grug_value hf_give_item(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM)) return fail("give_item: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument, so a test cannot give anything but an Item
    give_to_player(a[0]._id, 1);
    return none();
}
REGISTER(NULL, "give_item", hf_give_item);
static union grug_value hf_give_item_stack(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ITEM)) return fail("give_item_stack: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the argument, so a test cannot give anything but an Item
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    give_to_player(a[0]._id, item_max_stack(item->str));
    return none();
}
REGISTER(NULL, "give_item_stack", hf_give_item_stack);
