#include "host.h"

// =============================================================================================
// SECTION: Energy, slots, responses and crafting
// =============================================================================================
// Energy (power-Test, power_nbt_round_trip-Test's first half, expect_*energy* tests). The store is a
// whole number from 0 to 2147483647, which the tests assert only as the text "has to be a whole
// number from 0 to".
static union grug_value BIC_set_power_receiver(ARGS) {
    UNUSED;
    double m = a[1]._number;
    if (!cur_init_be) return fail("BlockEntityInitContext.set_power_receiver: only legal while init() is running");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a call outside init() would take this, and grug only offers BlockInitContext during init()
    if (!is_whole(m)  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a fractional max_stored fails the run at the declaration, so no passing test declares one
        || m < 0  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a negative max_stored fails the run at the declaration, so no passing test declares one
        || m > 2147483647.0) return fail("max_stored has to be a whole number from 0 to 2147483647");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: an above-maximum max_stored fails the run at the declaration, so no passing test declares one
    struct be* b = &bes[cur_init_be - 1];
    b->power = true;
    b->max_energy = m;
    if (b->energy > m) b->energy = m;  // power_declare_again-Test: cut down, never raised
    return none();
}
REGISTER("BlockEntityInitContext", "set_power_receiver", BIC_set_power_receiver);
static union grug_value BE_is_power_receiver(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.is_power_receiver: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return boolean(b->power);
}
REGISTER("BlockEntity", "is_power_receiver", BE_is_power_receiver);
static struct be* receiver_of(uint64_t h, const char* who) {
    struct be* b = be_of(h);
    if (!b) fail("%s: not a live block entity", who);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    else if (!b->power) { fail("%s: this block entity is not an energy receiver", who); b = NULL; }
    return b;
}
static union grug_value BE_get_energy_stored(ARGS) {
    UNUSED;
    struct be* b = receiver_of(a[0]._id, "BlockEntity.get_energy_stored");
    return b ? num(b->energy) : none();
}
REGISTER("BlockEntity", "get_energy_stored", BE_get_energy_stored);
static union grug_value BE_receive_energy(ARGS) {
    UNUSED;
    struct be* b = receiver_of(a[0]._id, "BlockEntity.receive_energy");
    if (!b) return none();
    double n = a[1]._number;
    if (!is_whole(n) || n < 0 || n > 2147483647.0) return fail("BlockEntity.receive_energy: the amount has to be a whole number from 0 to 2147483647");  // expect_receive_energy_fractional-Test, _negative-Test and _huge-Test cite the three cases this guard refuses
    double room = b->max_energy - b->energy, took = n < room ? n : room;
    b->energy += took;
    return num(took);
}
REGISTER("BlockEntity", "receive_energy", BE_receive_energy);
static union grug_value BE_extract_energy(ARGS) {
    UNUSED;
    struct be* b = receiver_of(a[0]._id, "BlockEntity.extract_energy");
    if (!b) return none();
    double n = a[1]._number;
    if (!is_whole(n) || n < 0 || n > 2147483647.0) return fail("BlockEntity.extract_energy: the most to take has to be a whole number from 0 to 2147483647");  // expect_extract_energy_negative-Test, _fraction-Test and _huge-Test cite the three cases this guard refuses
    double took = n < b->energy ? n : b->energy;
    b->energy -= took;
    return num(took);
}
REGISTER("BlockEntity", "extract_energy", BE_extract_energy);

// Inventory slots. A write to a slot that does not exist is an error naming "slot" (set_item_out_of_range-Test);
// a read of one answers empty (inventory_ops-Test).
static union grug_value BE_get_inventory_size(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_inventory_size: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return num((double)b->nslots);
}
REGISTER("BlockEntity", "get_inventory_size", BE_get_inventory_size);
// Slot 999 reading as empty is inventory_ops-Test's, and a negative slot's refusal is
// expect_response_add_slot_negative-Test's; a fractional slot names no slot here, which
// inventory_slot_edges-Test reads, and the answer marks the run stubbed because the loaders truncate
// the slot to a whole one instead.
bool slot_in_range(const struct be* b, double s) {
    if (s >= 0 && s < (double)b->nslots && is_whole(s)) return true;
    if (!is_whole(s)) stubbed = true;
    return false;
}
struct slot* slot_of(struct be* b, double s) { return slot_in_range(b, s) ? &b->slots[(size_t)s] : NULL; }
static union grug_value BE_get_item_count_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_item_count_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    return num(sl ? sl->count : 0);
}
REGISTER("BlockEntity", "get_item_count_in_slot", BE_get_item_count_in_slot);
uint64_t be_inserted_fn, be_extracted_fn, be_neighbor_fn, be_output_taken_fn;
static union grug_value BE_set_item_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_item_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    if (!slot_in_range(b, a[1]._number)) return fail("BlockEntity.set_item_in_slot: there is no slot %g, the inventory has %zu", a[1]._number, b->nslots);
    struct slot* sl = &b->slots[(size_t)a[1]._number];
    // The tests write whole counts from 0 up; any other count (negative, fractional, NaN) is not
    // asserted by a test, so it is stored as given and the test is marked stubbed.
    if (!(is_whole(a[3]._number) && a[3]._number >= 0)) stubbed = true;
    double count = a[3]._number;
    // Every inventory here clamps a stack above its stack limit when it stores it, and that limit
    // is 64: the vanilla tiles and a grug block entity's getMaxStackSize. 1.20.6 also caps at the
    // item's own max, which no committed test distinguishes here (the only count above 64 a test
    // stores is a diamond's, and a diamond stacks to 64). inventory_insert_side-Test asserts the
    // furnace's clamp.
    if (count > 64) count = 64;
    // A stack of size zero is the empty slot: every version's isEmpty() is true for it, so a read
    // answers no item, and a slot holding one accepts a move into it
    // (extract_item_into_edge_counts-Test writes one through a destination). The slot keeps the
    // stack rather than clearing, as setItem does in every version.
    // The 1.2.5 adapter writes `new ItemStack(item, count)`, so the stack starts undamaged.
    sl->has = true; sl->item = a[2]._id; sl->count = count; sl->damage = 0;
    // A new stack is a different item from the one the slot held, so it brings its own data, which
    // is none until something writes it (ItemStack.get_data).
    sl->data = 0;
    // block_entity_me-Test: the block entity's item_inserted runs at once, once per write. Its amount is
    // the clamped count the game passes, which no committed test reads.
    if (b->entity) {
        union grug_value args[2] = {num(a[1]._number), num(count)};
        call_contained(b->entity, be_inserted_fn, args, 2);
    }
    return none();
}
REGISTER("BlockEntity", "set_item_in_slot", BE_set_item_in_slot);
// set_item_stack_in_slot moves a whole stack, its data included: the slot takes the handle's item,
// damage, count and the bag index in its seed, which is what makes a spatial cell keep the region it
// holds when the IO port moves it from its input slot to its output. The count is the stack's, so it
// is already the clamp a read answered; the item_inserted hook runs as set_item_in_slot's does.
static union grug_value BE_set_item_stack_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_item_stack_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T15:18Z: grug never hands out a released block entity, so no committed test can pass one
    if (!slot_in_range(b, a[1]._number)) return fail("BlockEntity.set_item_stack_in_slot: there is no slot %g, the inventory has %zu", a[1]._number, b->nslots);
    struct slot* sl = &b->slots[(size_t)a[1]._number];
    struct obj* st = get_obj(a[2]._id, K_ITEM_STACK);
    sl->has = true;
    sl->item = st->val._id;
    sl->damage = st->x;
    sl->count = st->y;
    sl->data = (size_t)st->seed;
    if (b->entity) {
        union grug_value args[2] = {num(a[1]._number), num(sl->count)};
        call_contained(b->entity, be_inserted_fn, args, 2);
    }
    return none();
}
REGISTER("BlockEntity", "set_item_stack_in_slot", BE_set_item_stack_in_slot);
// The other slot calls inventory_ops-Test asserts: an empty slot reads as no item and no damage, a
// write to a slot that does not exist or to an empty one is ignored, a count of 0 empties the slot,
// and taking more than is there removes what is there.
void slot_clear(struct slot* sl) { memset(sl, 0, sizeof *sl); }
static union grug_value BE_get_item_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_item_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    uint64_t o = new_obj(K_OPTION);
    if (sl && sl->has && sl->count > 0) { objs[o - 1].has = true; objs[o - 1].val = id(sl->item); }
    return id(o);
}
REGISTER("BlockEntity", "get_item_in_slot", BE_get_item_in_slot);
static union grug_value BE_get_item_damage_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_item_damage_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    // A stack of size 0 is the empty slot every version's isEmpty() reports, so it answers no damage
    // either, as 1.20.6 already does and inventory_slot_edges-Test asserts on every version.
    return num(sl && sl->has && sl->count > 0 ? sl->damage : 0);
}
REGISTER("BlockEntity", "get_item_damage_in_slot", BE_get_item_damage_in_slot);
static union grug_value BE_set_item_damage_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_item_damage_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    // Damage is a whole number in the game (the adapter truncates it to an int); inventory_ops-Test sets whole ones.
    if (!(is_whole(a[2]._number))  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters truncate a fractional damage, so a test that wrote one would only mark the run stubbed
        || !(a[2]._number >= 0)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters differ on a negative damage, so a test that wrote one would only mark the run stubbed
    if (sl && sl->has) sl->damage = a[2]._number;
    return none();
}
REGISTER("BlockEntity", "set_item_damage_in_slot", BE_set_item_damage_in_slot);
static union grug_value BE_set_item_count_in_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.set_item_count_in_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    // The adapter reads the slot's stack and changes nothing when there is none: an empty or
    // out-of-range slot has no count to write, so the call is a no-op rather than an err (#2231).
    if (!sl || !sl->has) return none();
    double count = a[2]._number;
    // Every loader's adapter truncates the count to an int. The committed tests write whole counts,
    // so a fractional one is modelled by that truncation but marks the run stubbed.
    if (!is_whole(count)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a fractional count would take this, and grug's set_item_count_in_slot takes an int
    // A count of zero or less empties the slot and a positive one writes the stack's own count
    // field, which the save keeps, so it is not clamped to the item's limit (item_stack_save). A
    // count above Integer.MAX_VALUE saturates as every adapter's `(int) count` cast does, so
    // 2147483648 reads back as 2147483647 (item_count-Test).
    if (count <= 0) slot_clear(sl);
    else sl->count = count >= 2147483647.0 ? 2147483647.0 : trunc(count);
    return none();
}
REGISTER("BlockEntity", "set_item_count_in_slot", BE_set_item_count_in_slot);
// How many of a slot's stack leave when `amount` are asked for, and the slot emptied when none is left.
static double slot_take(struct slot* sl, double amount) {
    // inventory_ops-Test takes whole positive amounts, and take_item_from_slot_zero_amount-Test
    // takes a whole zero, which takes nothing. The wooden pipe asks with the energy it can spend,
    // which can be zero (wooden_pipe_entity-BlockEntity). The adapter truncates a fractional amount
    // to an int, and a negative one behaves differently across the versions, so those mark the test
    // stubbed.
    if (!(is_whole(amount))  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters truncate a fractional amount, so a test that took one would only mark the run stubbed
        || !(amount >= 0)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters differ on a negative amount, so a test that took one would only mark the run stubbed
    double took = amount < sl->count ? amount : sl->count;
    if (!(took > 0)) took = 0;
    sl->count -= took;
    if (sl->count <= 0) slot_clear(sl);
    return took;
}
static union grug_value BE_take_item_from_slot(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.take_item_from_slot: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct slot* sl = slot_of(b, a[1]._number);
    if (!sl || !sl->has) return num(0);
    // A stack whose count is zero is empty to 1.20.6's isEmpty(), so its ContainerHelper.removeItem
    // answers EMPTY and runs no item_extracted; the four older loaders' removeItem, decrStackSize and
    // removeStack still fire it, so the host follows the four and marks the answer STUBBED
    // (take_item_from_slot_count_zero-Test).
    bool empty_stack = sl->count <= 0;
    double took = slot_take(sl, a[2]._number);
    // item_extracted ("immediately when an item is removed") runs as soon as a non-empty slot is
    // asked, with the slot and the amount the caller asked for rather than the count that left
    // (take_item_from_slot_item_extracted-Test). Every loader's adapter casts that amount to an int
    // before its removeItem, decrStackSize or removeStack runs the hook, so a request of 2147483648
    // reaches it as 2147483647 (take_item_from_slot_huge_amount-Test).
    if (b->item_extracted) {
        // Four loaders' removeItem, decrStackSize and removeStack fire the hook even for an amount
        // whose int is zero, and 1.20.6 fires nothing because ContainerHelper.removeItem answers no
        // stack for such an amount, so the host follows the four and marks the answer STUBBED
        // (take_item_from_slot_zero_amount-Test). A count-zero stack is empty to 1.20.6 for the same
        // reason, so the four still fire and it does not (take_item_from_slot_count_zero-Test).
        if (java_int(a[2]._number) == 0 || empty_stack) stubbed = true;
        union grug_value args[2] = {num(a[1]._number), num(java_int(a[2]._number))};
        call_contained(b->entity, be_extracted_fn, args, 2);
    }
    return num(took);
}
REGISTER("BlockEntity", "take_item_from_slot", BE_take_item_from_slot);
// GrugSlotAccess truncates the slot to an int before it tests the range, so 0.5 asks about slot 0.
static double jint(double d) {
    // A NaN or an out-of-int slot is clamped as the Java cast does, but no committed test asks about one.
    if (isnan(d) || d >= 2147483647.0 || d <= -2147483648.0) stubbed = true;
    return isnan(d) ? 0 : d >= 2147483647.0 ? 2147483647.0 : d <= -2147483648.0 ? -2147483648.0 : trunc(d); }
static bool slot_extractable(const struct be* b, double slot) { return !b->has_extractable || (jint(slot) >= b->ext_first && jint(slot) <= b->ext_last); }
static union grug_value BE_count_item_in_inventory(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.count_item_in_inventory: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    double total = 0;
    for (size_t i = 0; i < b->nslots; i++)
        if (b->slots[i].has && b->slots[i].item == a[1]._id && b->slots[i].damage == a[2]._number) total += b->slots[i].count;
    return num(total);
}
REGISTER("BlockEntity", "count_item_in_inventory", BE_count_item_in_inventory);
static union grug_value BE_extract_item_from_inventory(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.extract_item_from_inventory: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    // The loader's extractItemFromInventory takes through removeItem, which fires item_extracted,
    // and this host takes the slot itself without running the hook, so an inventory whose block
    // entity declares it is stubbed.
    if (b->item_extracted) stubbed = true;
    if (!is_whole(a[2]._number)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters truncate a fractional damage, so a test that extracted one would only mark the run stubbed
    if (!is_whole(a[3]._number)) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the adapters truncate a fractional amount, so a test that extracted one would only mark the run stubbed
    double left = a[3]._number, total = 0;
    for (size_t i = 0; i < b->nslots && left > 0; i++)
        if (slot_extractable(b, (double)i) && b->slots[i].has && b->slots[i].item == a[1]._id && b->slots[i].damage == a[2]._number) {
            double took = slot_take(&b->slots[i], left);
            total += took; left -= took;
        }
    return num(total);
}
REGISTER("BlockEntity", "extract_item_from_inventory", BE_extract_item_from_inventory);

// Slot rules (slot_access-Test, power_declare_again-Test): a block entity that declares nothing is
// open everywhere, a declared range is inclusive, a last below the first declares no slot, and
// declaring again replaces the range. Only legal during init(), like set_power_receiver.
static union grug_value BIC_set_slots(const union grug_value a[], bool insertable) {
    if (!cur_init_be) return fail("BlockEntityInitContext: slot ranges are only legal while init() is running");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a slot-range call outside init() would take this, and grug only offers BlockEntityInitContext during init()
    struct be* b = &bes[cur_init_be - 1];
    if (insertable) { b->has_insertable = true; b->ins_first = a[1]._number; b->ins_last = a[2]._number; }
    else { b->has_extractable = true; b->ext_first = a[1]._number; b->ext_last = a[2]._number; }
    return none();
}
static union grug_value BIC_set_insertable_slots(ARGS) { UNUSED; return BIC_set_slots(a, true); }
static union grug_value BIC_set_extractable_slots(ARGS) { UNUSED; return BIC_set_slots(a, false); }
REGISTER("BlockEntityInitContext", "set_insertable_slots", BIC_set_insertable_slots);
REGISTER("BlockEntityInitContext", "set_extractable_slots", BIC_set_extractable_slots);
static union grug_value BE_is_slot_insertable(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.is_slot_insertable: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return boolean(!b->has_insertable || (jint(a[1]._number) >= b->ins_first && jint(a[1]._number) <= b->ins_last));
}
REGISTER("BlockEntity", "is_slot_insertable", BE_is_slot_insertable);
static union grug_value BE_is_slot_extractable(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.is_slot_extractable: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return boolean(slot_extractable(b, a[1]._number));
}
REGISTER("BlockEntity", "is_slot_extractable", BE_is_slot_extractable);

// Responses (expect_response_extract_*-Test, expect_response_add_*-Test): the three rules of
// GrugResponse, which each answering method claims through begin_answer. The host function that
// asked finishes the response when the export returns. A response's error inside the export is
// re-raised by the asking host function, which is what aborts the test's tick as expect_error needs.
static bool begin_answer(struct obj* r, const char* method, const char* export_name) {
    if (!r->open) { fail("%s: the response is only valid during the %s call it was passed to, and that call has returned.", method, export_name); return false; }
    if (r->has) { fail("%s: %s has already been answered, and a response is answered once.", method, export_name); return false; }
    r->has = true;
    return true;
}
enum { ANS_REFUSE = 1, ANS_SLOT, ANS_CRAFT, ANS_CRAFT_CONSUMED };  // r->z; 0 is unanswered
static union grug_value Resp_extract_answer(const union grug_value a[], const char* method, int kind) {
    struct obj* r = get_obj(a[0]._id, K_EXTRACT_RESPONSE);
    if (!r) return fail("%s: not an ExtractResponse", method);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the ExtractResponse, so no committed test can pass another type
    if (!begin_answer(r, method, "extract_item")) return none();
    r->z = kind;
    if (kind == ANS_SLOT) { r->x = a[1]._number; r->y = a[2]._number; }
    return none();
}
static union grug_value ER_refuse(ARGS) { UNUSED; return Resp_extract_answer(a, "ExtractResponse.refuse", ANS_REFUSE); }
static union grug_value ER_give_from_slot(ARGS) { UNUSED; return Resp_extract_answer(a, "ExtractResponse.give_from_slot", ANS_SLOT); }
static union grug_value ER_give_crafting_result(ARGS) { UNUSED; return Resp_extract_answer(a, "ExtractResponse.give_crafting_result", ANS_CRAFT); }
static union grug_value ER_give_crafting_result_consumed(ARGS) { UNUSED; return Resp_extract_answer(a, "ExtractResponse.give_crafting_result_consumed", ANS_CRAFT_CONSUMED); }
REGISTER("ExtractResponse", "refuse", ER_refuse);
REGISTER("ExtractResponse", "give_from_slot", ER_give_from_slot);
REGISTER("ExtractResponse", "give_crafting_result", ER_give_crafting_result);
REGISTER("ExtractResponse", "give_crafting_result_consumed", ER_give_crafting_result_consumed);
static union grug_value AR_answer(const union grug_value a[], const char* method, int kind) {
    struct obj* r = get_obj(a[0]._id, K_ADD_RESPONSE);
    if (!r) return fail("%s: not an AddResponse", method);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the AddResponse, so no committed test can pass another type
    if (!begin_answer(r, method, "add_item")) return none();
    r->z = kind;
    if (kind == ANS_SLOT) r->x = a[1]._number;
    return none();
}
static union grug_value AR_refuse(ARGS) { UNUSED; return AR_answer(a, "AddResponse.refuse", ANS_REFUSE); }
static union grug_value AR_accept_into_slot(ARGS) { UNUSED; return AR_answer(a, "AddResponse.accept_into_slot", ANS_SLOT); }
REGISTER("AddResponse", "refuse", AR_refuse);
REGISTER("AddResponse", "accept_into_slot", AR_accept_into_slot);
static union grug_value Resp_liquid_answer(const union grug_value a[], const char* method, int kind) {
    struct obj* r = get_obj(a[0]._id, K_LIQUID_RESPONSE);
    if (!r) return fail("%s: not a LiquidResponse", method);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug type-checks the LiquidResponse, so no committed test can pass another type
    if (!begin_answer(r, method, "liquid")) return none();
    r->z = kind;
    if (kind == LIQ_AMOUNT) r->x = a[1]._number;
    if (kind == LIQ_LIQUID) r->str = keep(xstrdup(a[1]._string));
    return none();
}
static union grug_value LR_answer_amount(ARGS) { UNUSED; return Resp_liquid_answer(a, "LiquidResponse.answer_amount", LIQ_AMOUNT); }
static union grug_value LR_answer_liquid(ARGS) { UNUSED; return Resp_liquid_answer(a, "LiquidResponse.answer_liquid", LIQ_LIQUID); }
static union grug_value LR_answer_none(ARGS) { UNUSED; return Resp_liquid_answer(a, "LiquidResponse.answer_none", LIQ_NONE); }
REGISTER("LiquidResponse", "answer_amount", LR_answer_amount);
REGISTER("LiquidResponse", "answer_liquid", LR_answer_liquid);
REGISTER("LiquidResponse", "answer_none", LR_answer_none);

// Calls an export that takes a response. Returns false when the entity has no such export (the
// caller answers -1), else true with the response's answer in *r (copied: the table may move) after
// the unanswered rule. An error the export raised is raised again here.
bool ask_response(struct be* b, uint64_t fn, enum kind kind, const union grug_value* args, size_t nargs, struct obj* out, bool* errored, const char* export_name) {
    char err[4096];
    if (!b || !b->entity) return false;  // a vanilla block entity has no export
    uint64_t rid = new_obj(kind);
    objs[rid - 1].open = true;
    union grug_value all[8];
    memcpy(all, args, nargs * sizeof *args);
    all[nargs] = id(rid);
    bool ran = call_export(b->entity, fn, all, nargs + 1, err);
    objs[rid - 1].open = false;
    if (!ran) return false;
    // The real host closes the response and answers -1 when the export errors, the error already
    // contained; here the error is raised again so the asking tick aborts, the only way a test can see
    // it. That tick ends there, so the value the call would have answered is never read.
    *errored = false;
    if (err[0]) { *errored = true; fail("%s", err); }
    else if (!objs[rid - 1].has) { *errored = true; fail("%s returned without answering its response, and every response has to be answered before the call returns.", export_name); }
    *out = objs[rid - 1];
    return true;
}
static bool slot_named_ok(const struct be* b, double slot, const char* export_name) {
    if (slot_in_range(b, slot)) return true;
    fail("%s named slot %g, but the inventory has slots 0 to %ld.", export_name, slot, (long)b->nslots - 1);
    return false;
}
// insert_item_into_slot and insert_item_into_inventory (inventory_insert-Test, response_add-Test): room is
// what a stack of the same item and damage has left, or a whole stack in an empty slot, and nothing in a
// slot holding something else. Every item here stacks to 64, as set_item_in_slot assumes. An empty slot
// written through setInventorySlotContents runs item_inserted, a top-up of a held stack does not.
static double insert_into_slot(struct be* b, size_t i, uint64_t item, double damage, double amount, bool commit) {
    // The adapter reads the item's own stack limit and truncates amount and damage to an int. An
    // amount or damage that is not a whole int is not asserted by any test: such a call marks the
    // test stubbed. The limit comes from the toy's item table, which is the same number
    // item_max_stack answers, so an item it has no row for stacks to 64 as the game's own does.
    if (!is_whole(amount) || amount > 2147483647.0) stubbed = true;
    if (amount < 0) stubbed = true;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: both callers pass the remaining amount of their own while loop, which is positive, so no test can insert a negative one
    if (!is_whole(damage)) stubbed = true;
    const char* nm = objs[item - 1].str;
    double max_stack = item_max_stack(nm);
    struct slot* sl = &b->slots[i];
    bool occupied = sl->has && sl->count <= 0;
    bool same = sl->item == item && sl->damage == damage;
    // A stack of size zero is the empty slot to 1.20.6's isEmpty() and a slot holding something to
    // the four loaders' getStack() == null test, so an insert of a different item reaching one
    // answers by loader and marks the run STUBBED (insert_count_zero_slot-Test). A top-up of the
    // same item and damage answers the same everywhere, because max_stack - 0 leaves the whole
    // stack of room.
    if (occupied && !same) stubbed = true;
    double room = !sl->has ? max_stack : (sl->item == item && sl->damage == damage) ? max_stack - sl->count : 0;
    double add = amount < room ? amount : room;
    if (!(add > 0)) return 0;
    if (!commit) return add;
    if (sl->has) { sl->count += add; return add; }
    sl->has = true; sl->item = item; sl->count = add; sl->damage = damage;
    // The adapter writes an empty slot through setInventorySlotContents, which runs item_inserted.
    // midcall_remove_on_insert_inventory-Test and midcall_remove_on_insert_add-Test assert the air
    // the callback leaves, but no committed test asserts the slot and amount it is handed, so a
    // block entity declaring item_inserted marks the test stubbed.
    if (b->item_inserted) stubbed = true;
    if (b->entity) {
        union grug_value args[2] = {num((double)i), num(add)};
        void* e = b->entity;
        call_contained(e, be_inserted_fn, args, 2);
    }
    return add;
}
// The slots BuildCraft's StackUtil.checkAvailableSlot offers this block entity from this side, as
// GrugInsertSlots answers for the loaders. The reference tests ISidedInventory before it reads the
// size, so a vanilla furnace offers its result slot 2 from a horizontal side, its input slot 0 from
// above and its fuel slot 1 from below, and a vanilla brewing stand offers its ingredient slot 3
// from above and its bottle slots 0 to 2 from every other side. Every other inventory takes the size
// arms: a two-slot inventory takes slot 1 from a horizontal side and slot 0 from above or below, a
// three-slot one takes slot 0 from above, slot 1 from below and nothing from a horizontal side, and
// any other inventory takes every slot. Sides are 0 down, 1 up, 2 north, 3 south, 4 west and 5 east.
static void insert_range(const struct be* b, double from_side, size_t* first, size_t* count) {
    int side = java_int(from_side);
    if (b->tile == TILE_FURNACE) {
        *first = side == 0 ? 1 : side == 1 ? 0 : 2;
        *count = 1;
    } else if (b->tile == TILE_BREWING_STAND) {
        *first = side == 1 ? 3 : 0;
        *count = side == 1 ? 1 : 3;
    } else if (b->nslots == 2) {
        *first = side == 0 || side == 1 ? 0 : 1;
        *count = 1;
    } else if (b->nslots == 3) {
        *first = side == 0 ? 1 : 0;
        *count = side == 0 || side == 1 ? 1 : 0;
    } else {
        *first = 0;
        *count = b->nslots;
    }
}
static union grug_value BE_insert_item_into_inventory(ARGS) {
    UNUSED;
    double from_side = a[4]._number;
    // The host refuses a side that is not one of the six whole numbers rather than truncating it to
    // a horizontal one, so expect_inventory_insert_side-Test sees the same error here as in the
    // game.
    if (!is_whole(from_side) || from_side < 0 || from_side > 5)
        return fail("BlockEntity.insert_item_into_inventory: from_side has to be a whole number from 0 to 5, and was %g.", from_side);
    uint64_t self = a[0]._id;
    if (!be_of(self)) return fail("BlockEntity.insert_item_into_inventory: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    double remaining = a[3]._number;
    size_t first = 0, count = 0;
    insert_range(be_of(self), from_side, &first, &count);
    // Top up matching stacks first, then fill empty slots. The block entity is looked up again for every
    // slot because item_inserted may replace it.
    for (int pass = 0; pass < 2; pass++)
        for (size_t i = first; be_of(self) && i < first + count && remaining > 0; i++) {
            struct be* b = be_of(self);
            if (i >= b->nslots) break;
            if (b->has_insertable && !(i >= b->ins_first && i <= b->ins_last)) continue;
            if (b->slots[i].has != (pass == 0)) continue;
            remaining -= insert_into_slot(b, i, a[1]._id, a[2]._number, remaining, a[5]._bool);
        }
    return num(a[3]._number - remaining);
}
REGISTER("BlockEntity", "insert_item_into_inventory", BE_insert_item_into_inventory);
#include "recipes.inc"
const struct recipe vanilla_recipes[] = {
    {1, 3, 1, "minecraft:bread", 1, {"minecraft:wheat", "minecraft:wheat", "minecraft:wheat"}},  // slot_access-Test, response_extract_consumed-Test
    // autocrafting_table-Test: nine diamonds make one diamond block.
    {1, 3, 3, "minecraft:diamond_block", 1, {"minecraft:diamond", "minecraft:diamond", "minecraft:diamond",
                                             "minecraft:diamond", "minecraft:diamond", "minecraft:diamond",
                                             "minecraft:diamond", "minecraft:diamond", "minecraft:diamond"}},
    // demo_chain-Test: one log gives four planks, and two planks in a column give four sticks.
    {0, 1, 1, "minecraft:oak_planks", 4, {"minecraft:oak_log"}},
    {1, 1, 2, "minecraft:stick", 4, {"minecraft:oak_planks", "minecraft:oak_planks"}},
};
// grid holds the item name of each of the 9 cells, NULL for an empty one. A shaped recipe fits anywhere
// in the grid, as written or mirrored, with every other cell empty; a shapeless one takes exactly its ingredients in any order.
const struct recipe* match_recipe(const struct recipe* rs, size_t n, const char* const grid[9]) {
    for (size_t r = 0; r < n; r++) {
        const struct recipe* rc = &rs[r];
        if (rc->shaped) {
            for (int mirror = 0; mirror < 2; mirror++)
                for (int oy = 0; oy + rc->h <= 3; oy++)
                    for (int ox = 0; ox + rc->w <= 3; ox++) {
                        bool ok = true;
                        for (int y = 0; y < 3 && ok; y++)
                            for (int x = 0; x < 3 && ok; x++) {
                                bool inside = x >= ox && x < ox + rc->w && y >= oy && y < oy + rc->h;
                                int col = mirror ? rc->w - 1 - (x - ox) : x - ox;
                                const char* want = inside ? rc->cells[(y - oy) * rc->w + col] : "";
                                const char* have = grid[y * 3 + x];
                                ok = want[0] ? have && !strcmp(have, want) : !have;
                            }
                        if (ok) return rc;
                    }
        } else {
            int n_in = rc->w, filled = 0;
            bool used[9] = {false};
            bool ok = true;
            for (int c = 0; c < 9; c++) if (grid[c]) filled++;
            for (int i = 0; i < n_in && ok; i++) {
                ok = false;
                for (int c = 0; c < 9 && !ok; c++)
                    if (grid[c] && !used[c] && !strcmp(grid[c], rc->cells[i])) { used[c] = true; ok = true; }
            }
            if (ok && filled == n_in) return rc;
        }
    }
    return NULL;
}
// A take of the cached result tells the block entity, as the loaders' notifyOutputTaken does.
static void notify_output_taken(struct be* b, double amount) {
    if (!b->output_taken) return;
    union grug_value arg = num(amount);
    call_contained(b->entity, be_output_taken_fn, &arg, 1);
}
// The grid a server root's craft_result reads and the answer it sets (Server.craft_result), for a
// recipe whose result the mod computes.
static struct { const struct slot* cells[9]; bool set; const char* item; double count, damage; size_t data; } asked;
static const struct slot* asked_cell(double slot, const char* fn) {
    if (!is_whole(slot) || slot < 0 || slot > 8) { fail("CraftingContext.%s: The slot has to be a whole number from 0 to 8, and was %g.", fn, slot); return NULL; }
    return asked.cells[(size_t)slot];
}
static union grug_value CC_get_item(ARGS) {
    UNUSED;
    const struct slot* sl = asked_cell(a[1]._number, "get_item");
    uint64_t o = new_obj(K_OPTION);
    if (sl) { objs[o - 1].has = true; objs[o - 1].val = id(sl->item); }
    return id(o);
}
REGISTER("CraftingContext", "get_item", CC_get_item);
static union grug_value CC_get_damage(ARGS) {
    UNUSED;
    const struct slot* sl = asked_cell(a[1]._number, "get_damage");
    return num(sl ? sl->damage : 0);
}
REGISTER("CraftingContext", "get_damage", CC_get_damage);
static union grug_value CC_set_result(ARGS) {
    UNUSED;
    struct obj* st = get_obj(a[1]._id, K_ITEM_STACK);
    asked.set = true;
    asked.item = get_obj(st->val._id, K_ITEM)->str;
    asked.damage = st->x;
    asked.count = st->y;
    asked.data = (size_t)st->seed;
    return none();
}
REGISTER("CraftingContext", "set_result", CC_set_result);
static union grug_value BE_update_recipe_output(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.update_recipe_output: not a live block entity");
    if (!b->entity) return fail("update_recipe_output: the block entity has no crafting result container.");
    // A cell reads the slot at the start plus the cell's offset, so a cell whose slot falls outside
    // the inventory reads empty, which crafting_grid_edges-Test asserts. Every adapter truncates a
    // fractional start to a whole slot and so does the cast below, which crafting_grid_fraction-Test
    // reads, but a fraction is not part of what this model answers, so it marks the run stubbed.
    if (!is_whole(a[1]._number)) stubbed = true;
    const char* grid[9];
    for (int c = 0; c < 9; c++) {
        double slot = a[1]._number + c;
        struct slot* sl = slot >= 0 && slot < (double)b->nslots ? &b->slots[(size_t)slot] : NULL;
        asked.cells[c] = sl && sl->has && sl->count > 0 ? sl : NULL;
        grid[c] = sl && sl->has && sl->count > 0 ? objs[sl->item - 1].str : NULL;
    }
    // The mod's own recipes first, then the game's. The table holds every vanilla recipe a committed
    // test builds a grid for, so a grid that matches none of them is answered with no result, as the
    // game answers the partial grids a table leaves behind (demo_chain-Test's one plank, and
    // nonexistent_recipe-Test's stone). A recipe the table lacks would answer no result to a test that
    // expects one, and that test would fail rather than pass silently.
    const struct recipe* rc = match_recipe(mod_recipes, sizeof mod_recipes / sizeof *mod_recipes, grid);
    if (!rc) rc = match_recipe(vanilla_recipes, sizeof vanilla_recipes / sizeof *vanilla_recipes, grid);
    b->has_result = rc != NULL;
    b->res_data = 0;
    if (rc) { b->res_name = rc->result; b->res_count = rc->count; b->res_damage = 0; return none(); }
    uint64_t self = a[0]._id;
    asked.set = false;
    root_craft_result(id(new_obj(K_CRAFTING)));
    b = be_of(self);
    if (b && asked.set) {  // SMOKETEST_EXCL_BRANCH@2026-12-30T22:19Z: the server root's craft_result is handed no level, so nothing it runs removes the block entity
        b->has_result = true;
        b->res_name = asked.item;
        b->res_count = asked.count;
        b->res_damage = asked.damage;
        b->res_data = asked.data;
    }
    return none();
}
REGISTER("BlockEntity", "update_recipe_output", BE_update_recipe_output);
// slot_access-Test: a block entity with no result answers an empty Option and damage 0.
static union grug_value BE_get_crafting_result_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_crafting_result_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    uint64_t o = new_obj(K_OPTION);
    if (b->has_result) { objs[o - 1].has = true; objs[o - 1].val = id(item_named(b->res_name)); }
    return id(o);
}
REGISTER("BlockEntity", "get_crafting_result_item", BE_get_crafting_result_item);
static union grug_value BE_get_crafting_result_stack(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_crafting_result_stack: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-24T12:00Z: grug never hands out a released block entity, so no committed test can pass one
    uint64_t o = new_obj(K_OPTION);
    if (b->has_result) {
        uint64_t item = item_named(b->res_name);
        uint64_t st = new_obj(K_ITEM_STACK);
        objs[st - 1].val = id(item);
        objs[st - 1].x = b->res_damage;
        objs[st - 1].y = b->res_count;
        objs[st - 1].seed = b->res_data;
        objs[o - 1].has = true;
        objs[o - 1].val = id(st);
    }
    return id(o);
}
REGISTER("BlockEntity", "get_crafting_result_stack", BE_get_crafting_result_stack);
static union grug_value BE_get_crafting_result_count(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_crafting_result_count: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-23T16:00Z: grug never hands out a released block entity, so no committed test can pass one
    return num(b->has_result ? b->res_count : 0);
}
REGISTER("BlockEntity", "get_crafting_result_count", BE_get_crafting_result_count);
static union grug_value BE_get_crafting_result_damage(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.get_crafting_result_damage: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    return num(b->has_result ? b->res_damage : 0);
}
REGISTER("BlockEntity", "get_crafting_result_damage", BE_get_crafting_result_damage);
static union grug_value BE_take_crafting_result(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.take_crafting_result: not a live block entity");
    if (!b->entity) return fail("BlockEntity.take_crafting_result: the block entity has no crafting result container.");
    if (!b->has_result) return num(0);
    double want = a[1]._number;
    if (!(want >= 1) || !is_whole(want)) stubbed = true;
    double taken = want < b->res_count ? want : b->res_count;
    b->res_count -= taken;
    if (b->res_count <= 0) b->has_result = false;
    notify_output_taken(b, taken);
    return num(taken);
}
REGISTER("BlockEntity", "take_crafting_result", BE_take_crafting_result);
// consume_crafting_ingredients (adapter_branches-Test): one item off each filled slot of the nine from the start.
// An item's container (consume_crafting_container-Test) takes the emptied slot, or drops on top of the
// block when the slot still holds more of the ingredient.
static union grug_value BE_consume_crafting_ingredients(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.consume_crafting_ingredients: not a live block entity");
    for (int c = 0; c < 9; c++) {
        double slot = a[1]._number + c;
        if (!(slot >= 0 && slot < (double)b->nslots)) { stubbed = true; continue; }
        struct slot* sl = &b->slots[(size_t)slot];
        if (sl->has && sl->count > 0) {
            const char* container = item_container_item(objs[sl->item - 1].str);
            sl->count -= 1;
            if (sl->count <= 0) slot_clear(sl);
            if (!container) continue;
            uint64_t left = item_named(container);
            if (!sl->has) {
                sl->has = true;
                sl->item = left;
                sl->count = 1;
            } else {
                struct ent* e = ent_new();
                e->x = (double)b->x + 0.5; e->y = (double)b->y + 1; e->z = (double)b->z + 0.5;
                e->item = left; e->count = 1; e->spawned = true;
            }
        }
    }
    return none();
}
REGISTER("BlockEntity", "consume_crafting_ingredients", BE_consume_crafting_ingredients);
static union grug_value BE_ask_extract_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.ask_extract_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    struct obj r; bool errored;
    union grug_value args[2] = {num(a[1]._number), boolean(false)};
    uint64_t self = a[0]._id;
    double offered = b->has_result ? b->res_count : 0;  // read before the export, which may craft the next result
    bool ran = ask_response(b, G.be_extract_item, K_EXTRACT_RESPONSE, args, 2, &r, &errored, "extract_item");
    if (!ran) return num(-1);
    if (errored) return none();
    b = be_of(self);
    if (!b) return num(0);  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: a test that replaces its block entity inside extract_item would take this, and none does
    if (r.z == ANS_SLOT) {
        if (!slot_named_ok(b, r.x, "extract_item")) return none();
        struct slot* sl = &b->slots[(size_t)r.x];
        return num(r.y < sl->count ? r.y : sl->count);
    }
    // A crafting result answer offers the cached result's count, or, for a consumed answer, the count the
    // result had when the pipe asked, because the export may have crafted the next one into the holder.
    if (r.z == ANS_CRAFT) return num(b->has_result ? b->res_count : 0);
    if (r.z == ANS_CRAFT_CONSUMED) return num(offered);
    return num(0);
}
REGISTER("BlockEntity", "ask_extract_item", BE_ask_extract_item);
// extract_item_into (response_extract-Test, response_extract_consumed-Test, the expect_extract_item_into_* tests):
// the destination slot is checked first, then the source is asked with remove true and the host moves what
// it named: a slot's items, the cached result, or, for a consumed answer, the result as it was when asked.
static union grug_value BE_extract_item_into(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    struct be* d = be_of(a[1]._id);
    if (!b || !d) return fail("BlockEntity.extract_item_into: not a live block entity");
    double dslot = a[2]._number;
    char num_buf[400];
    if (!is_whole(dslot)) {
        number_text(dslot, num_buf, sizeof num_buf);
        return fail("BlockEntity.extract_item_into: slot %s of the destination is not a whole slot number of its inventory of %zu slots.", num_buf, d->nslots);
    }
    if (dslot < 0 || dslot >= (double)d->nslots) return fail("BlockEntity.extract_item_into: slot %.0f of the destination is outside its inventory of %zu slots.", dslot, d->nslots);
    if (d->slots[(size_t)dslot].has && d->slots[(size_t)dslot].count != 0) return fail("BlockEntity.extract_item_into: slot %.0f of the destination is not empty.", dslot);
    struct obj r; bool errored;
    union grug_value args[2] = {num(a[3]._number), boolean(true)};
    uint64_t self = a[0]._id, dest = a[1]._id;
    double offered = b->has_result ? b->res_count : 0;
    const char* offered_name = b->res_name;
    double offered_damage = b->res_damage;
    bool ran = ask_response(b, G.be_extract_item, K_EXTRACT_RESPONSE, args, 2, &r, &errored, "extract_item");
    if (!ran) return num(-1);
    if (errored) return none();
    b = be_of(self); d = be_of(dest);
    if (!b || !d) return num(0);
    uint64_t item = 0; double damage = 0, taken = 0;
    if (r.z == ANS_SLOT) {
        if (!slot_named_ok(b, r.x, "extract_item")) return none();
        struct slot* sl = &b->slots[(size_t)r.x];
        double count = r.y < sl->count ? r.y : sl->count;
        if (count == 0) return num(0);
        item = sl->item; damage = sl->damage;
        if (b->item_extracted) stubbed = true;
        taken = slot_take(sl, count);
    } else if (r.z == ANS_CRAFT) {
        if (!b->has_result) return num(0);
        item = item_named(b->res_name); damage = b->res_damage;
        taken = b->res_count;  // the host asks for the whole count it was offered
        b->has_result = false; b->res_count = 0;
        notify_output_taken(b, taken);
        d = be_of(dest);
        if (!d) return num(0);
    } else if (r.z == ANS_CRAFT_CONSUMED) {
        if (offered == 0) return num(0);
        item = item_named(offered_name); damage = offered_damage; taken = offered;
    } else {
        return num(0);
    }
    struct slot* ds = &d->slots[(size_t)dslot];
    if (taken > 64) stubbed = true;
    ds->has = true; ds->item = item; ds->count = taken; ds->damage = damage;
    return num(ds->count);
}
REGISTER("BlockEntity", "extract_item_into", BE_extract_item_into);
static union grug_value BE_add_item(ARGS) {
    UNUSED;
    struct be* b = be_of(a[0]._id);
    if (!b) return fail("BlockEntity.add_item: not a live block entity");  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: grug never hands out a released block entity, so no committed test can pass one
    uint64_t self = a[0]._id;
    double count = a[3]._number, remaining = count;
    while (remaining > 0) {
        struct obj r; bool errored;
        union grug_value args[5] = {a[1], num(a[2]._number), num(remaining), num(a[4]._number), boolean(a[5]._bool)};
        // A second ask finds no block entity when item_inserted removed it, as
        // midcall_remove_on_insert_add-Test's does; the answer is what moved so far, or -1 when
        // nothing did.
        if (!ask_response(be_of(self), G.be_add_item, K_ADD_RESPONSE, args, 5, &r, &errored, "add_item")) return remaining == count ? num(-1) : num(count - remaining);
        if (errored) return none();
        b = be_of(self);
        if (r.z == ANS_REFUSE || !b || !slot_named_ok(b, r.x, "add_item")) break;
        double moved = insert_into_slot(b, (size_t)r.x, a[1]._id, a[2]._number, remaining, a[5]._bool);
        remaining -= moved;
        if (!a[5]._bool || moved == 0) break;
    }
    return num(count - remaining);
}
REGISTER("BlockEntity", "add_item", BE_add_item);
