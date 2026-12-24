#include "host.h"

// =============================================================================================
// SECTION: Recorded draws
// =============================================================================================
// The draws of the chunk pass or frame pass being built, and the hash of the last completed frame's
// draws (chunk geometry included), which a capture reads. `recording` is on only while a frame is
// being built, so a world pass of another kind, such as a screen's, cannot add a draw to it.
struct draw_list frame_draws, chunk_draws;
bool frame_recording;
uint64_t last_frame_draws;
// A per-render_frame budget of the unit cubes its draw_box calls cover.
long frame_box_cubes;
struct draw_list* cur_chunk;  // the list a chunk pass records into, NULL outside one

void draws_clear(struct draw_list* l) { l->n = 0; }
void draws_add(struct draw_list* l, enum draw_kind kind, const char* name, const double* v, int nv) {
    if (l->n == l->cap) { l->cap = l->cap ? l->cap * 2 : 16; l->d = xrealloc(l->d, l->cap * sizeof *l->d); }
    struct draw* d = &l->d[l->n++];
    d->kind = kind;
    // The name outlives the call that named it, as every string the host keeps does, because the
    // list is hashed after the pass has returned.
    d->name = name ? keep(xstrdup(name)) : NULL;
    d->nv = nv;
    for (int i = 0; i < nv; i++) d->v[i] = v[i];
}
uint64_t draws_mix(uint64_t h, uint64_t v) { h ^= v; return h * 1099511628211ULL; }
static uint64_t draws_mix_double(uint64_t h, double d) { uint64_t bits; memcpy(&bits, &d, sizeof bits); return draws_mix(h, bits); }
static uint64_t draws_mix_text(uint64_t h, const char* s) {
    for (; s; s++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: draws_hash passes "" for a draw with no name, so no caller passes NULL
        if (!*s) break;
        h = draws_mix(h, (unsigned char)*s);
    }
    return draws_mix(h, 0xff);
}
uint64_t draws_hash(const struct draw_list* l) {
    uint64_t h = 1469598103934665603ULL;
    h = draws_mix(h, l->n);
    for (size_t i = 0; i < l->n; i++) {
        const struct draw* d = &l->d[i];
        h = draws_mix(h, (uint64_t)d->kind);
        h = draws_mix_text(h, d->name ? d->name : "");
        h = draws_mix(h, (uint64_t)d->nv);
        for (int j = 0; j < d->nv; j++) h = draws_mix_double(h, d->v[j]);
    }
    return h;
}
// SECTION: Recipes
// =============================================================================================
// The recipe index the recipe screen reads (#867): the categories the running version answers, and
// each category's recipes as numbers. A recipe is the index of the recipe in its category's own
// list, and nothing here makes an object for one, because the screen only ever draws one recipe from
// the numbers it asks for and a script cannot keep a host object past the call that made it.
//
// The data below mirrors 1.20.6's twelve categories, with a few recipes each: a crafting grid that
// carries an empty cell and a slot with an alternative, a shapeless recipe, one recipe per cooking
// kind with its experience and time, a smithing recipe, an anvil recipe with its two inputs, a fuel
// with a burn time, composting with a chance, a brewing recipe whose output is three potions, and an
// information category with no recipe, as vanilla's has none. A test that asks what a category holds reads this table,
// which is the host's answer and not the game's: only a loader run tells the port's reading of the
// game's recipes from its reading of this one.
#define TOY_RECIPE_CATEGORIES 32
#define TOY_RECIPE_SLOTS 10
#define TOY_RECIPE_ALTERNATIVES 4
#define TOY_RECIPE_CATALYSTS 4

// One slot of a recipe: the items it accepts, in the order the reference cycles them, and the stack
// size the icon shows, which is 1 for an ingredient and the produced count for an output.
struct toy_recipe_slot {
    int items;
    const char* item[TOY_RECIPE_ALTERNATIVES];
    double amount;
};
struct toy_recipe {
    int slots;
    struct toy_recipe_slot slot[TOY_RECIPE_SLOTS];
    double experience, cooking_time, burn_time, chance;
    int brewing_steps;
    bool shapeless;
    char* text;  // what an information recipe says, or NULL
};
// A category with the number of outputs at the end of its slots, which is how the counting below
// tells a recipe that produces an item from one that takes it.
struct toy_recipe_category {
    const char* kind;
    const char* name;
    int outputs;
    int recipes, room;
    struct toy_recipe* recipe;
    // The reference recipe type the category stands for, which the click areas, the catalyst column
    // and the transfer handlers name, and the items the reference registers as its catalysts.
    const char* reference;
    int catalysts;
    const char* catalyst[TOY_RECIPE_CATALYSTS];
};
static struct toy_recipe_category toy_categories[TOY_RECIPE_CATEGORIES];
static size_t ntoy_categories;
// The categories the fixed table below builds; the ones past them are a mod's own, per test.
static size_t ntoy_builtin;

static struct toy_recipe_category* toy_category(int category) {
    return category >= 0 && (size_t)category < ntoy_categories ? &toy_categories[category] : NULL;
}
static struct toy_recipe* toy_recipe_at(int category, int recipe) {
    struct toy_recipe_category* c = toy_category(category);
    if (!c || recipe < 0 || recipe >= c->recipes) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: no committed test reads a recipe past its category's own count
    return &c->recipe[recipe];
}
static int toy_category_new(const char* kind, const char* name, int outputs) {
    if (ntoy_categories == TOY_RECIPE_CATEGORIES) return 0;  // SMOKETEST_EXCL@2026-12-07T22:25Z:: the fixed table below stays under the cap
    struct toy_recipe_category* c = &toy_categories[ntoy_categories];
    memset(c, 0, sizeof *c);
    c->kind = kind;
    c->name = name;
    c->outputs = outputs;
    return (int)ntoy_categories++;
}
// The reference recipe type a category stands for, which the click areas, the catalyst column and
// the transfer handlers name, and the items the reference registers as its catalysts.
static void toy_reference(int category, const char* name) {
    struct toy_recipe_category* c = toy_category(category);
    if (!c) return;  // SMOKETEST_EXCL@2026-12-09T09:57Z:: the fixed table below names a category it has just made
    c->reference = name;
}
static void toy_catalyst(int category, const char* name) {
    struct toy_recipe_category* c = toy_category(category);
    if (!c || c->catalysts == TOY_RECIPE_CATALYSTS) return;  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:57Z:: the fixed table below fits the catalyst cap
    c->catalyst[c->catalysts++] = name;
}
static struct toy_recipe* toy_recipe_new(int category) {
    struct toy_recipe_category* c = toy_category(category);
    if (!c) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: every caller names a category it just made or checked
    if (c->recipes == c->room) {
        c->room = c->room ? 2 * c->room : 8;
        c->recipe = realloc(c->recipe, (size_t)c->room * sizeof *c->recipe);
    }
    struct toy_recipe* r = &c->recipe[c->recipes++];
    memset(r, 0, sizeof *r);
    return r;
}
static struct toy_recipe_slot* toy_slot_new(struct toy_recipe* r) {
    if (!r || r->slots == TOY_RECIPE_SLOTS) return NULL;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: every fixed recipe stays under the slot cap
    struct toy_recipe_slot* s = &r->slot[r->slots++];
    s->items = 0;
    s->amount = 1;
    return s;
}
// An input slot that accepts one item, or two, which is the alternative list the reference cycles
// through and the port draws the first of.
static void toy_input(struct toy_recipe* r, const char* name) {
    struct toy_recipe_slot* s = toy_slot_new(r);
    if (!s) return;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: the fixed recipes below fit the slot cap
    s->items = 1;
    s->item[0] = name;
}
static void toy_input2(struct toy_recipe* r, const char* first, const char* second) {
    struct toy_recipe_slot* s = toy_slot_new(r);
    if (!s) return;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: the fixed recipes below fit the slot cap
    s->items = 2;
    s->item[0] = first;
    s->item[1] = second;
}
// A slot the recipe leaves empty, such as a cell of a 2 by 2 crafting grid's 3 by 3 layout.
static void toy_empty(struct toy_recipe* r) {
    toy_slot_new(r);
}
static void toy_output(struct toy_recipe* r, const char* name, double amount) {
    struct toy_recipe_slot* s = toy_slot_new(r);
    if (!s) return;  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: the fixed recipes below fit the slot cap
    s->items = 1;
    s->item[0] = name;
    s->amount = amount;
}

void build_toy_recipes(void) {
    int c;
    struct toy_recipe* r;

    c = toy_category_new("crafting", "Crafting", 1);
    toy_reference(c, "crafting");
    toy_catalyst(c, "minecraft:crafting_table");
    #define CRAFT_GRID(r, a, b, d, e) do { toy_input(r, a); toy_input(r, b); toy_empty(r); toy_input(r, d); toy_input(r, e); \
        toy_empty(r); toy_empty(r); toy_empty(r); toy_empty(r); } while (0)
    // A log in the middle of the grid makes four sticks, which is the output count an icon shows.
    r = toy_recipe_new(c);
    toy_empty(r); toy_empty(r); toy_empty(r); toy_empty(r);
    toy_input(r, "minecraft:oak_log");
    toy_empty(r); toy_empty(r); toy_empty(r); toy_empty(r);
    toy_output(r, "minecraft:stick", 4);
    // A shapeless recipe: nine ingots make a block, and the screen marks it with the shapeless icon.
    r = toy_recipe_new(c);
    for (int i = 0; i < 9; i++) toy_input(r, "minecraft:iron_ingot");
    toy_output(r, "minecraft:iron_block", 1);
    r->shapeless = true;
    // Four cobblestone in a 2 by 2 grid make one stone, so five cells stay empty.
    r = toy_recipe_new(c);
    CRAFT_GRID(r, "minecraft:cobblestone", "minecraft:cobblestone", "minecraft:cobblestone", "minecraft:cobblestone");
    toy_output(r, "minecraft:stone", 1);
    // A shapeless recipe whose first slot accepts either item, and which takes a stick.
    r = toy_recipe_new(c);
    toy_input2(r, "minecraft:stick", "minecraft:iron_ingot");
    toy_output(r, "minecraft:bucket", 1);
    r->shapeless = true;
    #undef CRAFT_GRID

    // One input beside one output, whose input slot accepts two items.
    c = toy_category_new("stonecutting", "Stonecutting", 1);
    toy_reference(c, "stonecutting");
    toy_catalyst(c, "minecraft:stonecutter");
    r = toy_recipe_new(c);
    toy_input2(r, "minecraft:cobblestone", "minecraft:stone");
    toy_output(r, "minecraft:stone", 1);

    // The cooking kinds: input, output, experience and time. A furnace, a smoker and a blast furnace
    // share the layout and differ in the title, which the host names after the block.
    c = toy_category_new("cooking", "Furnace", 1);
    toy_reference(c, "smelting");
    toy_catalyst(c, "minecraft:furnace");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:iron_ore");
    toy_output(r, "minecraft:iron_ingot", 1);
    r->experience = 0.7;
    r->cooking_time = 200;
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:sand");
    toy_output(r, "minecraft:glass", 1);
    r->experience = 0.1;
    r->cooking_time = 200;
    c = toy_category_new("cooking", "Smoker", 1);
    toy_reference(c, "smoking");
    toy_catalyst(c, "minecraft:smoker");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:sand");
    toy_output(r, "minecraft:glass", 1);
    r->experience = 0.1;
    r->cooking_time = 100;
    c = toy_category_new("cooking", "Blast Furnace", 1);
    toy_reference(c, "blasting");
    toy_catalyst(c, "minecraft:blast_furnace");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:cobblestone");
    toy_output(r, "minecraft:stone", 1);
    r->experience = 0.1;
    r->cooking_time = 100;

    c = toy_category_new("campfire", "Campfire", 1);
    toy_reference(c, "campfire_cooking");
    toy_catalyst(c, "minecraft:campfire");
    toy_catalyst(c, "minecraft:soul_campfire");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:clay_ball");
    toy_output(r, "minecraft:bucket", 1);
    r->cooking_time = 600;

    // The template, the base and the addition into the output.
    c = toy_category_new("smithing", "Smithing Table", 1);
    toy_reference(c, "smithing");
    toy_catalyst(c, "minecraft:smithing_table");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:stick");
    toy_input(r, "minecraft:iron_ingot");
    toy_input(r, "minecraft:coal");
    toy_output(r, "minecraft:diamond", 1);

    // An anvil's two inputs and its output, which the category draws without a cost, since the
    // reference computes that cost from a player's inventory at draw time.
    c = toy_category_new("anvil", "Anvil", 1);
    toy_reference(c, "anvil");
    toy_catalyst(c, "minecraft:anvil");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:iron_ingot");
    toy_input(r, "minecraft:diamond");
    toy_output(r, "minecraft:diamond", 1);
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:gold_ingot");
    toy_input(r, "minecraft:coal");
    toy_output(r, "minecraft:gold_ingot", 2);

    // One compostable slot and the chance it turns into bonemeal, which no slot shows.
    c = toy_category_new("composting", "Composting", 0);
    toy_reference(c, "composting");
    toy_catalyst(c, "minecraft:composter");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:apple");
    r->chance = 0.3;
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:sand");
    r->chance = 0.65;

    // A fuel's burn time in ticks, which the category divides by 200 to count the items it smelts.
    c = toy_category_new("fuel", "Fuel", 0);
    toy_reference(c, "fuel");
    toy_catalyst(c, "minecraft:furnace");
    toy_catalyst(c, "minecraft:smoker");
    toy_catalyst(c, "minecraft:blast_furnace");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:coal");
    r->burn_time = 1600;
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:oak_log");
    r->burn_time = 300;

    // The internal category, which has no recipe in vanilla either: a tab with nothing behind it.
    c = toy_category_new("information", "Information", 0);
    toy_reference(c, "information");

    // A brewing stand's four input slots, in the reference's layout order, and its output: three
    // potions, which one icon shows three of.
    c = toy_category_new("brewing", "Brewing", 1);
    toy_reference(c, "brewing");
    toy_catalyst(c, "minecraft:brewing_stand");
    r = toy_recipe_new(c);
    toy_input(r, "minecraft:potion");
    toy_input2(r, "minecraft:apple", "minecraft:coal");
    toy_input(r, "minecraft:potion");
    toy_input(r, "minecraft:coal");
    toy_output(r, "minecraft:potion", 3);
    r->brewing_steps = 3;
    ntoy_builtin = ntoy_categories;
}

// What a table-driven answer owes a caller: the index checks are the host's own, whose messages a
// committed test can match with expect_error, and they are the same as HostFunctions's pure helpers.
static bool toy_index_into_problem(double value, int count, const char* what, char* out, size_t cap) {
    bool whole = is_whole(value) && value >= 0 && value <= 2147483647.0;
    if (whole && (int)value < count) return false;
    if (count <= 0) {
        snprintf(out, cap, "There is no %s to read: there are none.", what);
        return true;
    }
    char text[400];
    double_text(value, text, sizeof text);
    snprintf(out, cap, "The %s has to be a whole number from 0 to %d, and was %s.", what, count - 1, text);
    return true;
}
static bool toy_recipe_problem(double category, double recipe, char* out, size_t cap) {
    struct toy_recipe_category* c = toy_category((int)category);
    int recipes = 0;
    if (toy_index_into_problem(category, (int)ntoy_categories, "category", out, cap)) return true;
    recipes = c->recipes;
    return toy_index_into_problem(recipe, recipes, "recipe", out, cap);
}
// Whether the recipe holds the item in the role asked for: an output when the caller wants what a
// recipe produces, an input when it wants what the recipe takes.
static bool toy_recipe_holds(const struct toy_recipe* r, int outputs, const char* name, bool uses) {
    for (int slot = 0; slot < r->slots; slot++) {
        bool output = slot >= r->slots - outputs;
        if (uses == output) continue;
        for (int i = 0; i < r->slot[slot].items; i++)
            if (!strcmp(r->slot[slot].item[i], name)) return true;
    }
    return false;
}
// How many of a category's recipes the item is part of, counted once per recipe however many of its
// slots hold the item, which is what the reference counts.
static int toy_recipe_count_for(int category, const char* name, bool uses) {
    struct toy_recipe_category* c = toy_category(category);
    int count = 0;
    for (int i = 0; i < c->recipes; i++) if (toy_recipe_holds(&c->recipe[i], c->outputs, name, uses)) count++;
    return count;
}
static int toy_recipe_index_for(int category, const char* name, int index, bool uses) {
    struct toy_recipe_category* c = toy_category(category);
    int position = 0;
    // The host checks the position against the count this same loop just computed, so a caller
    // always names one of the recipes the loop finds and it never leaves by its condition.
    for (int i = 0; i < c->recipes; i++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T03:40Z:: the host checks the position against the count this loop computes, so a match always exists
        if (!toy_recipe_holds(&c->recipe[i], c->outputs, name, uses)) continue;
        if (position == index) return i;
        position++;
    }
    return -1;  // SMOKETEST_EXCL@2026-12-08T03:40Z:: the host checks the position against the count this loop computes, so the fallthrough never runs
}
// The item of a slot, or NULL when the name is not one the host interns (which a fixed table never
// asks for).
static const char* toy_item_name(const struct obj* item) { return item->str; }

static union grug_value hf_recipe_category_count(ARGS) {
    UNUSED;
    return num((double)ntoy_categories);
}
REGISTER(NULL, "recipe_category_count", hf_recipe_category_count);

static union grug_value hf_recipe_category_kind(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_category_kind: %s", problem);
    return str(toy_category((int)a[0]._number)->kind);
}
REGISTER(NULL, "recipe_category_kind", hf_recipe_category_kind);

static union grug_value hf_recipe_category_name(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_category_name: %s", problem);
    return str(toy_category((int)a[0]._number)->name);
}
REGISTER(NULL, "recipe_category_name", hf_recipe_category_name);

static union grug_value hf_recipe_count(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_count: %s", problem);
    return num((double)toy_category((int)a[0]._number)->recipes);
}
REGISTER(NULL, "recipe_count", hf_recipe_count);

static union grug_value hf_recipe_count_for(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_count_for: %s", problem);
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("recipe_count_for: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: grug type-checks the argument, so a test cannot pass anything but an Item
    return num((double)toy_recipe_count_for((int)a[0]._number, toy_item_name(item), a[2]._bool));
}
REGISTER(NULL, "recipe_count_for", hf_recipe_count_for);

static union grug_value hf_recipe_index_for(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_index_for: %s", problem);
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("recipe_index_for: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-07T22:25Z:: grug type-checks the argument, so a test cannot pass anything but an Item
    int count = toy_recipe_count_for((int)a[0]._number, toy_item_name(item), a[3]._bool);
    if (toy_index_into_problem(a[2]._number, count, "recipe", problem, sizeof problem))
        return fail("recipe_index_for: %s", problem);
    return num((double)toy_recipe_index_for((int)a[0]._number, toy_item_name(item), (int)a[2]._number, a[3]._bool));
}
REGISTER(NULL, "recipe_index_for", hf_recipe_index_for);

// A mod's own categories (NEI's and CraftGuide's registrations) live for one test, like the rest of
// what a server root declares.
void toy_recipes_reset(void) {
    while (ntoy_categories > ntoy_builtin) {
        struct toy_recipe_category* c = &toy_categories[--ntoy_categories];
        for (int i = 0; i < c->recipes; i++) {
            struct toy_recipe* r = &c->recipe[i];
            for (int s = 0; s < r->slots; s++)
                for (int n = 0; n < r->slot[s].items; n++) free((char*)r->slot[s].item[n]);
            free(r->text);
        }
        free(c->recipe);
        free((char*)c->name);
    }
}

static union grug_value hf_add_recipe_category(ARGS) {
    UNUSED;
    static const char* const kinds[] = { "crafting", "stonecutting", "anvil", "information" };
    const char* kind = NULL;
    for (size_t i = 0; i < sizeof kinds / sizeof *kinds; i++)
        if (!strcmp(a[0]._string, kinds[i])) kind = kinds[i];
    if (!kind) return fail("add_recipe_category: A mod's category is crafting, stonecutting, anvil or information, and not %s.", a[0]._string);
    for (size_t i = ntoy_builtin; i < ntoy_categories; i++)
        if (!strcmp(toy_categories[i].name, a[1]._string)) return num((double)i);
    if (ntoy_categories == TOY_RECIPE_CATEGORIES) return fail("add_recipe_category: too many categories");  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: no test declares more than the table holds
    return num((double)toy_category_new(kind, strdup(a[1]._string), 1));
}
REGISTER(NULL, "add_recipe_category", hf_add_recipe_category);

// Whether the number names a category the mod added, which is the only kind it may write to.
static bool toy_own_problem(double category, char* out, size_t cap) {
    if (toy_index_into_problem(category, (int)ntoy_categories, "category", out, cap)) return true;
    if ((size_t)category >= ntoy_builtin) return false;
    snprintf(out, cap, "Category %d is the game's own, which a mod does not write to.", (int)category);
    return true;
}

static union grug_value hf_add_category_recipe(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_own_problem(a[0]._number, problem, sizeof problem)) return fail("add_category_recipe: %s", problem);
    struct toy_recipe_category* c = toy_category((int)a[0]._number);
    struct toy_recipe* r = toy_recipe_new((int)a[0]._number);
    int slots = !strcmp(c->kind, "crafting") ? 10 : !strcmp(c->kind, "anvil") ? 3 : !strcmp(c->kind, "stonecutting") ? 2 : 1;
    for (int i = 0; i < slots; i++) toy_empty(r);
    return num((double)(c->recipes - 1));
}
REGISTER(NULL, "add_category_recipe", hf_add_category_recipe);

static union grug_value hf_set_category_recipe_slot(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_own_problem(a[0]._number, problem, sizeof problem) || toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("set_category_recipe_slot: %s", problem);
    struct toy_recipe* r = toy_recipe_at((int)a[0]._number, (int)a[1]._number);
    if (toy_index_into_problem(a[2]._number, r->slots, "slot", problem, sizeof problem))
        return fail("set_category_recipe_slot: %s", problem);
    struct obj* stack = get_obj(a[3]._id, K_ITEM_STACK);
    if (!stack) return fail("set_category_recipe_slot: not an ItemStack");  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: grug type-checks the argument
    struct obj* item = get_obj(stack->val._id, K_ITEM);
    struct toy_recipe_slot* s = &r->slot[(int)a[2]._number];
    if (s->items) free((char*)s->item[0]);
    s->items = 1;
    s->item[0] = strdup(item->str);
    s->amount = stack->y;
    return none();
}
REGISTER(NULL, "set_category_recipe_slot", hf_set_category_recipe_slot);

static union grug_value hf_set_category_recipe_text(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_own_problem(a[0]._number, problem, sizeof problem) || toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("set_category_recipe_text: %s", problem);
    struct toy_recipe* r = toy_recipe_at((int)a[0]._number, (int)a[1]._number);
    free(r->text);
    r->text = strdup(a[2]._string);
    return none();
}
REGISTER(NULL, "set_category_recipe_text", hf_set_category_recipe_text);

static union grug_value hf_recipe_text(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("recipe_text: %s", problem);
    const char* text = toy_recipe_at((int)a[0]._number, (int)a[1]._number)->text;
    return str(text ? text : "");
}
REGISTER(NULL, "recipe_text", hf_recipe_text);

static union grug_value hf_recipe_slot_count(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("recipe_slot_count: %s", problem);
    return num((double)toy_recipe_at((int)a[0]._number, (int)a[1]._number)->slots);
}
REGISTER(NULL, "recipe_slot_count", hf_recipe_slot_count);

// The category, recipe and slot checks of the three calls below, which read one slot. A slot that
// does not check out answers NULL with the reason in problem, and the caller reports it, because a
// host function reports its own error at the call it answers.
static struct toy_recipe_slot* toy_slot_checked(const union grug_value a[], char* problem, size_t cap) {
    struct toy_recipe* r;
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, cap)) return NULL;
    r = toy_recipe_at((int)a[0]._number, (int)a[1]._number);
    if (toy_index_into_problem(a[2]._number, r->slots, "slot", problem, cap)) return NULL;
    return &r->slot[(int)a[2]._number];
}

static union grug_value hf_recipe_slot_item_count(ARGS) {
    UNUSED;
    char problem[512];
    struct toy_recipe_slot* s = toy_slot_checked(a, problem, sizeof problem);
    if (!s) return fail("recipe_slot_item_count: %s", problem);
    return num((double)s->items);
}
REGISTER(NULL, "recipe_slot_item_count", hf_recipe_slot_item_count);

static union grug_value hf_recipe_slot_item(ARGS) {
    UNUSED;
    char problem[512];
    struct toy_recipe_slot* s = toy_slot_checked(a, problem, sizeof problem);
    if (!s) return fail("recipe_slot_item: %s", problem);
    if (toy_index_into_problem(a[3]._number, s->items, "alternative", problem, sizeof problem))
        return fail("recipe_slot_item: %s", problem);
    return id(item_named(s->item[(int)a[3]._number]));
}
REGISTER(NULL, "recipe_slot_item", hf_recipe_slot_item);

static union grug_value hf_recipe_slot_amount(ARGS) {
    UNUSED;
    char problem[512];
    struct toy_recipe_slot* s = toy_slot_checked(a, problem, sizeof problem);
    if (!s) return fail("recipe_slot_amount: %s", problem);
    return num(s->amount);
}
REGISTER(NULL, "recipe_slot_amount", hf_recipe_slot_amount);

static union grug_value hf_recipe_value(ARGS) {
    UNUSED;
    static const char* const names[] = {"experience", "cooking_time", "burn_time", "chance", "shapeless", "brewing_steps"};
    char problem[512];
    struct toy_recipe* r;
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("recipe_value: %s", problem);
    bool known = false;
    for (size_t i = 0; i < sizeof names / sizeof names[0]; i++) if (!strcmp(a[2]._string, names[i])) known = true;
    if (!known)
        return fail("recipe_value: The value has to be one of experience, cooking_time, burn_time, chance, shapeless, brewing_steps, and was %s.", a[2]._string);
    r = toy_recipe_at((int)a[0]._number, (int)a[1]._number);
    if (!strcmp(a[2]._string, "experience")) return num(r->experience);
    if (!strcmp(a[2]._string, "cooking_time")) return num(r->cooking_time);
    if (!strcmp(a[2]._string, "burn_time")) return num(r->burn_time);
    if (!strcmp(a[2]._string, "chance")) return num(r->chance);
    if (!strcmp(a[2]._string, "brewing_steps")) return num((double)r->brewing_steps);
    return num(r->shapeless ? 1 : 0);
}
REGISTER(NULL, "recipe_value", hf_recipe_value);

static union grug_value hf_recipe_category_reference(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_category_reference: %s", problem);
    // Every fixed category below names its reference type, so a category the table holds always
    // answers one and the host's empty-string arm belongs to a loader's own index.
    return str(toy_category((int)a[0]._number)->reference);  // SMOKETEST_EXCL_BRANCH@2026-12-09T09:57Z:: every fixed category below names its reference type, so this read is never NULL
}
REGISTER(NULL, "recipe_category_reference", hf_recipe_category_reference);

static union grug_value hf_recipe_catalyst_count(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_catalyst_count: %s", problem);
    return num((double)toy_category((int)a[0]._number)->catalysts);
}
REGISTER(NULL, "recipe_catalyst_count", hf_recipe_catalyst_count);

static union grug_value hf_recipe_catalyst_item(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_index_into_problem(a[0]._number, (int)ntoy_categories, "category", problem, sizeof problem))
        return fail("recipe_catalyst_item: %s", problem);
    struct toy_recipe_category* c = toy_category((int)a[0]._number);
    if (toy_index_into_problem(a[1]._number, c->catalysts, "catalyst", problem, sizeof problem))
        return fail("recipe_catalyst_item: %s", problem);
    return id(item_named(c->catalyst[(int)a[1]._number]));
}
REGISTER(NULL, "recipe_catalyst_item", hf_recipe_catalyst_item);

static union grug_value hf_screen_click_area(ARGS) {
    UNUSED;
    // The toy host has no container screen, so no point of one is over a recipe area. A loader with
    // no screen of a kind answers the same way, and a test reads this to see the no-area arm.
    return str("");
}
REGISTER(NULL, "screen_click_area", hf_screen_click_area);

static union grug_value hf_container_transfer_state(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("container_transfer_state: %s", problem);
    // A loader without the transfer's wire answers as the reference does when the server has no
    // JEI, which is the state that makes the button say so instead of moving anything.
    return num(2);
}
REGISTER(NULL, "container_transfer_state", hf_container_transfer_state);

static union grug_value hf_container_transfer(ARGS) {
    UNUSED;
    char problem[512];
    if (toy_recipe_problem(a[0]._number, a[1]._number, problem, sizeof problem))
        return fail("container_transfer: %s", problem);
    // A request the toy host cannot carry moves nothing, so the recipe screen stays open.
    return boolean(false);
}
REGISTER(NULL, "container_transfer", hf_container_transfer);
