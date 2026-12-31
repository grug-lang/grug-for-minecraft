// The exports that make an item's icon, name and tooltip depend on its stack's data, and the test
// calls that run them. A frame is not observable, so the recorded layers and lines are.
#include <math.h>
#include <string.h>
#include "host.h"

uint64_t item_icon_fn, item_tooltip_fn, block_break_speed_fn;
static double mining_speed;
static union grug_value TTC_break_speed(ARGS) {
    UNUSED;
    long p[3];
    union grug_value shifted[4] = {a[1], a[2], a[3], a[4]};
    pos_arg(shifted, p);
    mining_speed = a[5]._number;
    struct block* b = find_block(p[0], p[1], p[2]);
    struct grug_file_info* fi = b ? block_file_of(b->name) : NULL;
    if (!fi) return num(mining_speed);
    void* ent = grug_create_entity(g_state, fi->file_id);
    union grug_value args[2] = {id(new_obj(K_BREAK_SPEED_CTX)), id(new_obj(K_PLAYER))};
    char err[4096];
    call_export(ent, block_break_speed_fn, args, 2, err);
    grug_deinit_entity(g_state, ent);
    if (err[0]) return fail("%s", err);
    return num(mining_speed);
}
REGISTER("TestTickContext", "break_speed", TTC_break_speed);
static union grug_value BSC_get_speed(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_BREAK_SPEED_CTX)) return fail("BreakSpeedContext.get_speed: not a BreakSpeedContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    return num(mining_speed);
}
REGISTER("BreakSpeedContext", "get_speed", BSC_get_speed);
static union grug_value BSC_set_speed(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_BREAK_SPEED_CTX)) return fail("BreakSpeedContext.set_speed: not a BreakSpeedContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    if (!(a[1]._number >= 0)) return fail("BreakSpeedContext.set_speed: the speed has to be at least 0, and was %g.", a[1]._number);
    mining_speed = a[1]._number;
    return none();
}
REGISTER("BreakSpeedContext", "set_speed", BSC_set_speed);
static union grug_value BSC_get_harvest_level(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_BREAK_SPEED_CTX)) return fail("BreakSpeedContext.get_harvest_level: not a BreakSpeedContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    if (!inv[0].has) return num(-1);
    struct itemdef def = item_def(objs[inv[0].item - 1].str);
    return num(strcmp(def.tool, "pickaxe") ? -1 : def.level);
}
REGISTER("BreakSpeedContext", "get_harvest_level", BSC_get_harvest_level);
static char tooltip_lines[8192], name_suffix[512], icon_layers[4096];
static double tooltip_bar = -1;

static void append_line(char* to, size_t size, const char* line) {
    size_t used = strlen(to);
    snprintf(to + used, size - used, "%s%s", used ? "\n" : "", line);
}
// Runs one export of the stack's own Item script on a fresh entity, as a click is run. A vanilla item
// or one with no script records nothing.
static bool run_stack_export(uint64_t stack, uint64_t fn, enum kind ctx_kind, const char* who) {
    struct obj* st = get_obj(stack, K_ITEM_STACK);
    if (!st) { fail("%s: not an ItemStack", who); return false; }  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the argument, so a test cannot pass anything but an ItemStack
    tooltip_lines[0] = name_suffix[0] = icon_layers[0] = 0;
    tooltip_bar = -1;
    struct grug_file_info* fi = item_file_of(objs[st->val._id - 1].str);
    if (!fi) return true;
    void* ent = grug_create_entity(g_state, fi->file_id);
    union grug_value args[2] = {id(new_obj(ctx_kind)), id(stack)};
    char err[4096];
    call_export(ent, fn, args, 2, err);
    grug_deinit_entity(g_state, ent);
    if (err[0]) { fail("%s", err); return false; }
    return true;
}
static union grug_value TTC_item_tooltip(ARGS) {
    UNUSED;
    if (!run_stack_export(a[1]._id, item_tooltip_fn, K_TOOLTIP_CTX, "TestTickContext.item_tooltip")) return str("");
    return str(keep(xstrdup(tooltip_lines)));
}
REGISTER("TestTickContext", "item_tooltip", TTC_item_tooltip);
static union grug_value TTC_item_name_suffix(ARGS) {
    UNUSED;
    if (!run_stack_export(a[1]._id, item_tooltip_fn, K_TOOLTIP_CTX, "TestTickContext.item_name_suffix")) return str("");
    return str(keep(xstrdup(name_suffix)));
}
REGISTER("TestTickContext", "item_name_suffix", TTC_item_name_suffix);
static union grug_value TTC_item_bar(ARGS) {
    UNUSED;
    if (!run_stack_export(a[1]._id, item_tooltip_fn, K_TOOLTIP_CTX, "TestTickContext.item_bar")) return num(-1);
    return num(tooltip_bar);
}
REGISTER("TestTickContext", "item_bar", TTC_item_bar);
static union grug_value TTC_item_icon(ARGS) {
    UNUSED;
    if (!run_stack_export(a[1]._id, item_icon_fn, K_ICON_CTX, "TestTickContext.item_icon")) return str("");
    return str(keep(xstrdup(icon_layers)));
}
REGISTER("TestTickContext", "item_icon", TTC_item_icon);

static union grug_value ITC_add_line(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_TOOLTIP_CTX)) return fail("ItemTooltipContext.add_line: not an ItemTooltipContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    append_line(tooltip_lines, sizeof tooltip_lines, a[1]._string);
    return none();
}
REGISTER("ItemTooltipContext", "add_line", ITC_add_line);
static union grug_value ITC_append_name(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_TOOLTIP_CTX)) return fail("ItemTooltipContext.append_name: not an ItemTooltipContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    size_t used = strlen(name_suffix);
    snprintf(name_suffix + used, sizeof name_suffix - used, "%s", a[1]._string);
    return none();
}
REGISTER("ItemTooltipContext", "append_name", ITC_append_name);
static union grug_value ITC_set_bar(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_TOOLTIP_CTX)) return fail("ItemTooltipContext.set_bar: not an ItemTooltipContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    double fraction = a[1]._number;
    if (!(fraction >= 0 && fraction <= 1)) return fail("ItemTooltipContext.set_bar: The fraction has to be from 0 to 1, and %g is not.", fraction);
    tooltip_bar = fraction;
    return none();
}
REGISTER("ItemTooltipContext", "set_bar", ITC_set_bar);
static union grug_value ITC_get_item_name(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_TOOLTIP_CTX)) return fail("ItemTooltipContext.get_item_name: not an ItemTooltipContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("ItemTooltipContext.get_item_name: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the argument, so the refusal is untaken
    return str(mod_item_name(cur_test_mod, item->str));
}
REGISTER("ItemTooltipContext", "get_item_name", ITC_get_item_name);
static union grug_value IIC_add_layer(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ICON_CTX)) return fail("ItemIconContext.add_layer: not an ItemIconContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    if (!mod_ships_texture(a[1]._string, "ItemIconContext.add_layer"))
        return fail("ItemIconContext.add_layer: the texture %s is not a PNG the mod ships under textures.", a[1]._string);
    struct obj* color = get_obj(a[2]._id, K_COLOR);
    if (!color) return fail("ItemIconContext.add_layer: not a Color");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the argument, so the refusal is untaken
    char line[1024];
    snprintf(line, sizeof line, "%s#%06lx", a[1]._string, (unsigned long)color->x & 0xffffff);
    append_line(icon_layers, sizeof icon_layers, line);
    return none();
}
REGISTER("ItemIconContext", "add_layer", IIC_add_layer);
static union grug_value IIC_add_item_layer(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ICON_CTX)) return fail("ItemIconContext.add_item_layer: not an ItemIconContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("ItemIconContext.add_item_layer: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the argument, so the refusal is untaken
    char line[1024];
    snprintf(line, sizeof line, "%s#%ld", item->str, (long)a[2]._number);
    append_line(icon_layers, sizeof icon_layers, line);
    return none();
}
REGISTER("ItemIconContext", "add_item_layer", IIC_add_item_layer);
static union grug_value IIC_add_block_box(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ICON_CTX)) return fail("ItemIconContext.add_block_box: not an ItemIconContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    struct obj* item = get_obj(a[1]._id, K_ITEM);
    if (!item) return fail("ItemIconContext.add_block_box: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the argument, so the refusal is untaken
    if (!item_block_form(item->str)) return fail("ItemIconContext.add_block_box: %s has no block form.", item->str);
    if (!(a[3]._number <= a[6]._number && a[4]._number <= a[7]._number && a[5]._number <= a[8]._number))
        return fail("ItemIconContext.add_block_box: the box's corners are the wrong way round.");
    char line[1024];
    snprintf(line, sizeof line, "%s#%ld box %g %g %g %g %g %g", item->str, (long)a[2]._number, a[3]._number, a[4]._number, a[5]._number, a[6]._number, a[7]._number, a[8]._number);
    append_line(icon_layers, sizeof icon_layers, line);
    return none();
}
REGISTER("ItemIconContext", "add_block_box", IIC_add_block_box);
// The fake client's shift key is the one TestTickContext.set_shift_down holds.
static union grug_value IIC_is_shift_down(ARGS) {
    UNUSED;
    if (!get_obj(a[0]._id, K_ICON_CTX)) return fail("ItemIconContext.is_shift_down: not an ItemIconContext");  // SMOKETEST_EXCL_BRANCH@2026-12-24T00:00Z: grug type-checks the context argument, so the refusal is untaken
    return boolean(player_shift);
}
REGISTER("ItemIconContext", "is_shift_down", IIC_is_shift_down);

// The loader's ore dictionary for the game's own items, each group under the name the game lists it by.
static const char* const ore_groups[][17] = {
    {"oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks"},
    {"oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log", "dark_oak_log"},
    {"oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling", "acacia_sapling", "dark_oak_sapling"},
    {"oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves", "acacia_leaves", "dark_oak_leaves"},
};
static int ore_group(const char* name) {
    if (strncmp(name, "minecraft:", 10)) return -1;
    for (size_t g = 0; g < sizeof ore_groups / sizeof ore_groups[0]; g++)
        for (size_t i = 0; i < 17 && ore_groups[g][i]; i++)  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: every ore group is shorter than the row, so the bound never ends the loop
            if (!strcmp(ore_groups[g][i], name + 10)) return (int)g;
    return -1;
}
static union grug_value Host_ore_matches(ARGS) {
    UNUSED;
    struct obj* item = get_obj(a[0]._id, K_ITEM);
    struct obj* other = get_obj(a[2]._id, K_ITEM);
    if (!item || !other) return fail("ore_matches: not an Item");  // SMOKETEST_EXCL_BRANCH@2026-12-25T00:00Z: grug type-checks the arguments, so the refusal is untaken
    if (!strcmp(item->str, other->str) && (long)a[1]._number == (long)a[3]._number) return boolean(true);
    int group = ore_group(item->str);
    return boolean(group >= 0 && group == ore_group(other->str));
}
REGISTER(NULL, "ore_matches", Host_ore_matches);
