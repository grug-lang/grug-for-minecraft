package net.grug.minecraft.grug;

/**
 * The AE2 port's host functions that have a smoketest implementation and no Java one yet (#2439).
 * The native adapter looks every {@code mod_api.json} function up on {@link HostFunctions} at boot,
 * so each one has to exist for a loader to start at all. A call reports that the function is not
 * implemented, which fails the running test and leaves the game up. A function moves to {@link
 * HostFunctions} when it is implemented, and this class goes with the last of them.
 */
@GrugGenerated("not implemented yet: each method moves to HostFunctions with its tests (#2439)")
class PendingHostFunctions {
    public static double add_category_recipe(double a0) {
        unsupported("add_category_recipe");
        return 0;
    }

    public static double add_recipe_category(String a0, String a1) {
        unsupported("add_recipe_category");
        return 0;
    }

    public static void add_smelting_recipe(long a0, double a1, long a2, double a3) {
        unsupported("add_smelting_recipe");
    }

    public static boolean is_plain_opaque_block(long a0) {
        unsupported("is_plain_opaque_block");
        return false;
    }

    public static long item_smelt_result(long a0, double a1) {
        unsupported("item_smelt_result");
        return 0L;
    }

    public static String recipe_text(double a0, double a1) {
        unsupported("recipe_text");
        return "";
    }

    public static void register_achievement(String a0, long a1, double a2, double a3, String a4) {
        unsupported("register_achievement");
    }

    public static void set_category_recipe_slot(double a0, double a1, double a2, long a3) {
        unsupported("set_category_recipe_slot");
    }

    public static void set_category_recipe_text(double a0, double a1, String a2) {
        unsupported("set_category_recipe_text");
    }

    public static void BlockInitContext_set_face_metadata(long a0) {
        unsupported("BlockInitContext.set_face_metadata");
    }

    public static void BlockInitContext_set_harvest_tool(long a0, String a1, double a2) {
        unsupported("BlockInitContext.set_harvest_tool");
    }

    public static void BlockInitContext_set_slab(long a0) {
        unsupported("BlockInitContext.set_slab");
    }

    public static void BlockInitContext_set_stairs(long a0) {
        unsupported("BlockInitContext.set_stairs");
    }

    public static double BlockUseContext_get_face(long a0) {
        unsupported("BlockUseContext.get_face");
        return 0;
    }

    public static boolean BlockUseContext_is_sneaking(long a0) {
        unsupported("BlockUseContext.is_sneaking");
        return false;
    }

    public static void BlockUseContext_take_held_item(long a0) {
        unsupported("BlockUseContext.take_held_item");
    }

    public static void ChestLootContext_add(long a0, long a1, double a2, double a3, double a4) {
        unsupported("ChestLootContext.add");
    }

    public static double CraftingContext_get_damage(long a0, double a1) {
        unsupported("CraftingContext.get_damage");
        return 0;
    }

    public static long CraftingContext_get_item(long a0, double a1) {
        unsupported("CraftingContext.get_item");
        return 0L;
    }

    public static void CraftingContext_set_result(long a0, long a1) {
        unsupported("CraftingContext.set_result");
    }

    public static void Entity_damage(long a0, double a1) {
        unsupported("Entity.damage");
    }

    public static double Entity_health(long a0) {
        unsupported("Entity.health");
        return 0;
    }

    public static void Entity_set_on_fire(long a0, double a1) {
        unsupported("Entity.set_on_fire");
    }

    public static void Entity_set_sheep_color(long a0, double a1) {
        unsupported("Entity.set_sheep_color");
    }

    public static void GUI_add_aligned_text(
            long a0, String a1, double a2, double a3, long a4, double a5, double a6) {
        unsupported("GUI.add_aligned_text");
    }

    public static void GUI_add_button(
            long a0, String a1, String a2, double a3, double a4, double a5, double a6) {
        unsupported("GUI.add_button");
    }

    public static void GUI_add_filtered_block_slot(
            long a0, long a1, double a2, double a3, double a4, long a5) {
        unsupported("GUI.add_filtered_block_slot");
    }

    public static void GUI_add_item(long a0, long a1, double a2, double a3, double a4, String a5) {
        unsupported("GUI.add_item");
    }

    public static void GUI_add_item_slot(long a0, String a1, double a2, double a3, double a4) {
        unsupported("GUI.add_item_slot");
    }

    public static void GUI_add_item_view(long a0, String a1, double a2, double a3, double a4) {
        unsupported("GUI.add_item_view");
    }

    public static void GUI_add_press_area(
            long a0, String a1, double a2, double a3, double a4, double a5) {
        unsupported("GUI.add_press_area");
    }

    public static void GUI_add_rect(long a0, double a1, double a2, double a3, double a4, long a5) {
        unsupported("GUI.add_rect");
    }

    public static void GUI_add_scrollbar(
            long a0, String a1, double a2, double a3, double a4, double a5, double a6, double a7) {
        unsupported("GUI.add_scrollbar");
    }

    public static void GUI_add_search_field(
            long a0, String a1, String a2, double a3, double a4, double a5, double a6) {
        unsupported("GUI.add_search_field");
    }

    public static void GUI_add_slot_filter(long a0, double a1, long a2, double a3) {
        unsupported("GUI.add_slot_filter");
    }

    public static void GUI_add_text_field(
            long a0, String a1, String a2, double a3, double a4, double a5, double a6) {
        unsupported("GUI.add_text_field");
    }

    public static void GUI_add_ticker(long a0, String a1, double a2) {
        unsupported("GUI.add_ticker");
    }

    public static void GUI_add_top_button(
            long a0, String a1, String a2, double a3, double a4, double a5, double a6) {
        unsupported("GUI.add_top_button");
    }

    public static void GUI_add_trimmed_text(
            long a0, String a1, double a2, double a3, long a4, double a5) {
        unsupported("GUI.add_trimmed_text");
    }

    public static void GUI_open_item(long a0, long a1, long a2) {
        unsupported("GUI.open_item");
    }

    public static void GUI_set_item_view_button(long a0, String a1) {
        unsupported("GUI.set_item_view_button");
    }

    public static void GUI_set_shift_click_button(long a0, String a1) {
        unsupported("GUI.set_shift_click_button");
    }

    public static void GUI_set_size(long a0, double a1, double a2) {
        unsupported("GUI.set_size");
    }

    public static void GUI_set_slot_limit(long a0, double a1, double a2) {
        unsupported("GUI.set_slot_limit");
    }

    public static void GUI_set_terminal_size(long a0, double a1, double a2, double a3, double a4) {
        unsupported("GUI.set_terminal_size");
    }

    public static void HarvestContext_drop(long a0, long a1) {
        unsupported("HarvestContext.drop");
    }

    public static void HarvestContext_drop_experience(long a0, double a1) {
        unsupported("HarvestContext.drop_experience");
    }

    public static double HarvestContext_fortune(long a0) {
        unsupported("HarvestContext.fortune");
        return 0;
    }

    public static boolean HarvestContext_silk_touch(long a0) {
        unsupported("HarvestContext.silk_touch");
        return false;
    }

    public static void ItemEntity_discard(long a0) {
        unsupported("ItemEntity.discard");
    }

    public static long ItemEntity_get_data(long a0) {
        unsupported("ItemEntity.get_data");
        return 0L;
    }

    public static long ItemEntity_position(long a0) {
        unsupported("ItemEntity.position");
        return 0L;
    }

    public static void ItemEntity_set_stack(long a0, long a1) {
        unsupported("ItemEntity.set_stack");
    }

    public static void ItemEntity_set_unlimited_lifetime(long a0) {
        unsupported("ItemEntity.set_unlimited_lifetime");
    }

    public static long ItemEntity_stack(long a0) {
        unsupported("ItemEntity.stack");
        return 0L;
    }

    public static void ItemInitContext_set_attack_damage(long a0, double a1) {
        unsupported("ItemInitContext.set_attack_damage");
    }

    public static void ItemInitContext_set_durability(long a0, double a1) {
        unsupported("ItemInitContext.set_durability");
    }

    public static void ItemInitContext_set_max_stack_size(long a0, double a1) {
        unsupported("ItemInitContext.set_max_stack_size");
    }

    public static void ItemInitContext_set_tool(long a0, String a1, double a2, double a3) {
        unsupported("ItemInitContext.set_tool");
    }

    public static double ItemStack_count(long a0) {
        unsupported("ItemStack.count");
        return 0;
    }

    public static double ItemStack_damage(long a0) {
        unsupported("ItemStack.damage");
        return 0;
    }

    public static double ItemStack_get_burn_time(long a0) {
        unsupported("ItemStack.get_burn_time");
        return 0;
    }

    public static long ItemStack_get_custom_name(long a0) {
        unsupported("ItemStack.get_custom_name");
        return 0L;
    }

    public static long ItemStack_get_data(long a0) {
        unsupported("ItemStack.get_data");
        return 0L;
    }

    public static long ItemStack_item(long a0) {
        unsupported("ItemStack.item");
        return 0L;
    }

    public static void ItemStack_set_custom_name(long a0, String a1) {
        unsupported("ItemStack.set_custom_name");
    }

    public static boolean ItemStack_wear(long a0, double a1) {
        unsupported("ItemStack.wear");
        return false;
    }

    public static long ItemUseContext_get_block_pos(long a0) {
        unsupported("ItemUseContext.get_block_pos");
        return 0L;
    }

    public static double ItemUseContext_get_face(long a0) {
        unsupported("ItemUseContext.get_face");
        return 0;
    }

    public static long ItemUseContext_get_level(long a0) {
        unsupported("ItemUseContext.get_level");
        return 0L;
    }

    public static long ItemUseContext_get_store(long a0) {
        unsupported("ItemUseContext.get_store");
        return 0L;
    }

    public static boolean ItemUseContext_is_sneaking(long a0) {
        unsupported("ItemUseContext.is_sneaking");
        return false;
    }

    public static void ItemUseContext_replace_held_item(long a0, long a1) {
        unsupported("ItemUseContext.replace_held_item");
    }

    public static void Level_break_block(long a0, double a1, double a2, double a3) {
        unsupported("Level.break_block");
    }

    public static double Level_get_block_hardness(long a0, double a1, double a2, double a3) {
        unsupported("Level.get_block_hardness");
        return 0;
    }

    public static double Level_get_block_metadata(long a0, double a1, double a2, double a3) {
        unsupported("Level.get_block_metadata");
        return 0;
    }

    public static double Level_get_explosion_resistance(long a0, double a1, double a2, double a3) {
        unsupported("Level.get_explosion_resistance");
        return 0;
    }

    public static double Level_get_ground_level(long a0) {
        unsupported("Level.get_ground_level");
        return 0;
    }

    public static double Level_get_height(long a0, double a1, double a2) {
        unsupported("Level.get_height");
        return 0;
    }

    public static long Level_get_item_entity(
            long a0, double a1, double a2, double a3, double a4, double a5) {
        unsupported("Level.get_item_entity");
        return 0L;
    }

    public static long Level_get_player(long a0, String a1) {
        unsupported("Level.get_player");
        return 0L;
    }

    public static double Level_get_redstone_output(
            long a0, double a1, double a2, double a3, double a4) {
        unsupported("Level.get_redstone_output");
        return 0;
    }

    public static double Level_get_redstone_signal(long a0, double a1, double a2, double a3) {
        unsupported("Level.get_redstone_signal");
        return 0;
    }

    public static long Level_get_store(long a0) {
        unsupported("Level.get_store");
        return 0L;
    }

    public static boolean Level_is_side_solid(long a0, double a1, double a2, double a3, double a4) {
        unsupported("Level.is_side_solid");
        return false;
    }

    public static String Level_item_block(long a0, long a1, double a2) {
        unsupported("Level.item_block");
        return "";
    }

    public static void Level_set_block_metadata(
            long a0, double a1, double a2, double a3, double a4) {
        unsupported("Level.set_block_metadata");
    }

    public static boolean Level_swap_region(
            long a0, long a1, double a2, double a3, double a4, double a5, double a6, double a7) {
        unsupported("Level.swap_region");
        return false;
    }

    public static void Player_award_achievement(long a0, String a1) {
        unsupported("Player.award_achievement");
    }

    public static void Player_clear_cursor_stack(long a0) {
        unsupported("Player.clear_cursor_stack");
    }

    public static void Player_close_screen(long a0) {
        unsupported("Player.close_screen");
    }

    public static long Player_get_cursor_stack(long a0) {
        unsupported("Player.get_cursor_stack");
        return 0L;
    }

    public static long Player_get_held_stack(long a0) {
        unsupported("Player.get_held_stack");
        return 0L;
    }

    public static long Player_get_inventory_stack(long a0, double a1) {
        unsupported("Player.get_inventory_stack");
        return 0L;
    }

    public static String Player_get_name(long a0) {
        unsupported("Player.get_name");
        return "";
    }

    public static double Player_give_stack(long a0, long a1) {
        unsupported("Player.give_stack");
        return 0;
    }

    public static boolean Player_has_achievement(long a0, String a1) {
        unsupported("Player.has_achievement");
        return false;
    }

    public static boolean Player_is_shift_down(long a0) {
        unsupported("Player.is_shift_down");
        return false;
    }

    public static long Player_ray_trace(long a0, double a1) {
        unsupported("Player.ray_trace");
        return 0L;
    }

    public static void Player_set_cursor_stack(long a0, long a1) {
        unsupported("Player.set_cursor_stack");
    }

    public static double Player_take_inventory_items(long a0, double a1, double a2) {
        unsupported("Player.take_inventory_items");
        return 0;
    }

    public static long RayHit_block_pos(long a0) {
        unsupported("RayHit.block_pos");
        return 0L;
    }

    public static long RayHit_entity(long a0) {
        unsupported("RayHit.entity");
        return 0L;
    }

    public static double RayHit_face(long a0) {
        unsupported("RayHit.face");
        return 0;
    }

    public static long Store_get_list_item(long a0, String a1, double a2, String a3) {
        unsupported("Store.get_list_item");
        return 0L;
    }

    public static double Store_get_list_number(long a0, String a1, double a2, String a3) {
        unsupported("Store.get_list_number");
        return 0;
    }

    public static String Store_get_list_text(long a0, String a1, double a2, String a3) {
        unsupported("Store.get_list_text");
        return "";
    }

    public static double Store_get_number(long a0, String a1) {
        unsupported("Store.get_number");
        return 0;
    }

    public static boolean Store_has(long a0, String a1) {
        unsupported("Store.has");
        return false;
    }

    public static double Store_list_append(long a0, String a1) {
        unsupported("Store.list_append");
        return 0;
    }

    public static void Store_list_remove(long a0, String a1, double a2) {
        unsupported("Store.list_remove");
    }

    public static double Store_list_size(long a0, String a1) {
        unsupported("Store.list_size");
        return 0;
    }

    public static void Store_remove(long a0, String a1) {
        unsupported("Store.remove");
    }

    public static void Store_set_list_item(long a0, String a1, double a2, String a3, long a4) {
        unsupported("Store.set_list_item");
    }

    public static void Store_set_list_number(long a0, String a1, double a2, String a3, double a4) {
        unsupported("Store.set_list_number");
    }

    public static void Store_set_list_text(long a0, String a1, double a2, String a3, String a4) {
        unsupported("Store.set_list_text");
    }

    public static void Store_set_number(long a0, String a1, double a2) {
        unsupported("Store.set_number");
    }

    public static void Store_sort_list(long a0, String a1, String a2, boolean a3) {
        unsupported("Store.sort_list");
    }

    public static void TestTickContext_attack_entity(long a0, long a1, long a2) {
        unsupported("TestTickContext.attack_entity");
    }

    public static double TestTickContext_chest_loot_max(long a0, String a1, long a2) {
        unsupported("TestTickContext.chest_loot_max");
        return 0;
    }

    public static double TestTickContext_chest_loot_min(long a0, String a1, long a2) {
        unsupported("TestTickContext.chest_loot_min");
        return 0;
    }

    public static double TestTickContext_chest_loot_weight(long a0, String a1, long a2) {
        unsupported("TestTickContext.chest_loot_weight");
        return 0;
    }

    public static void TestTickContext_craft_item(long a0, long a1, long a2) {
        unsupported("TestTickContext.craft_item");
    }

    public static double TestTickContext_dropped_experience(
            long a0, double a1, double a2, double a3, double a4) {
        unsupported("TestTickContext.dropped_experience");
        return 0;
    }

    public static void TestTickContext_enchant_held_item(long a0, long a1, String a2, double a3) {
        unsupported("TestTickContext.enchant_held_item");
    }

    public static long TestTickContext_find_mob(
            long a0, long a1, double a2, double a3, double a4, double a5) {
        unsupported("TestTickContext.find_mob");
        return 0L;
    }

    public static void TestTickContext_generate_chunk(long a0, double a1, double a2) {
        unsupported("TestTickContext.generate_chunk");
    }

    public static long TestTickContext_get_store(long a0) {
        unsupported("TestTickContext.get_store");
        return 0L;
    }

    public static double TestTickContext_gui_item_view_count(long a0, double a1, double a2) {
        unsupported("TestTickContext.gui_item_view_count");
        return 0;
    }

    public static long TestTickContext_gui_item_view_item(long a0, double a1, double a2) {
        unsupported("TestTickContext.gui_item_view_item");
        return 0L;
    }

    public static double TestTickContext_gui_terminal_rows(long a0) {
        unsupported("TestTickContext.gui_terminal_rows");
        return 0;
    }

    public static boolean TestTickContext_is_on_fire(long a0, long a1) {
        unsupported("TestTickContext.is_on_fire");
        return false;
    }

    public static void TestTickContext_mine_block(
            long a0, long a1, double a2, double a3, double a4) {
        unsupported("TestTickContext.mine_block");
    }

    public static void TestTickContext_pick_up_item(long a0, long a1, long a2) {
        unsupported("TestTickContext.pick_up_item");
    }

    public static double TestTickContext_screen_height(long a0) {
        unsupported("TestTickContext.screen_height");
        return 0;
    }

    public static void TestTickContext_set_custom_name(long a0, long a1, String a2) {
        unsupported("TestTickContext.set_custom_name");
    }

    public static void TestTickContext_set_shift_down(long a0, boolean a1) {
        unsupported("TestTickContext.set_shift_down");
    }

    public static void TestTickContext_set_sneaking(long a0, long a1, boolean a2) {
        unsupported("TestTickContext.set_sneaking");
    }

    public static double TestTickContext_sheep_color(long a0, long a1) {
        unsupported("TestTickContext.sheep_color");
        return 0;
    }

    public static void TestTickContext_use_block_face(
            long a0, long a1, double a2, double a3, double a4, double a5) {
        unsupported("TestTickContext.use_block_face");
    }

    public static void TestTickContext_use_held_item(long a0, long a1) {
        unsupported("TestTickContext.use_held_item");
    }

    public static long TestTickContext_villager_trade_buy(long a0, double a1, double a2) {
        unsupported("TestTickContext.villager_trade_buy");
        return 0L;
    }

    public static double TestTickContext_villager_trade_count(long a0, double a1) {
        unsupported("TestTickContext.villager_trade_count");
        return 0;
    }

    public static long TestTickContext_villager_trade_sell(long a0, double a1, double a2) {
        unsupported("TestTickContext.villager_trade_sell");
        return 0L;
    }

    public static void VillagerTradeContext_add_trade(long a0, long a1, long a2) {
        unsupported("VillagerTradeContext.add_trade");
    }

    public static double VillagerTradeContext_random_float(long a0) {
        unsupported("VillagerTradeContext.random_float");
        return 0;
    }

    public static double VillagerTradeContext_random_int(long a0, double a1) {
        unsupported("VillagerTradeContext.random_int");
        return 0;
    }

    public static double BlockEntity_get_crafting_result_count(long a0) {
        unsupported("BlockEntity.get_crafting_result_count");
        return 0;
    }

    public static long BlockEntity_get_crafting_result_stack(long a0) {
        unsupported("BlockEntity.get_crafting_result_stack");
        return 0L;
    }

    public static long BlockEntity_get_custom_name(long a0) {
        unsupported("BlockEntity.get_custom_name");
        return 0L;
    }

    public static long BlockEntity_get_item_stack_in_slot(long a0, double a1) {
        unsupported("BlockEntity.get_item_stack_in_slot");
        return 0L;
    }

    public static long BlockEntity_get_store(long a0) {
        unsupported("BlockEntity.get_store");
        return 0L;
    }

    public static void BlockEntity_set_item_stack_in_slot(long a0, double a1, long a2) {
        unsupported("BlockEntity.set_item_stack_in_slot");
    }

    public static void BlockEntity_set_light(long a0, double a1) {
        unsupported("BlockEntity.set_light");
    }

    public static void BlockEntity_set_redstone_output(long a0, double a1, double a2) {
        unsupported("BlockEntity.set_redstone_output");
    }

    public static long Server_get_store(long a0) {
        unsupported("Server.get_store");
        return 0L;
    }

    private static void unsupported(String name) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, name + " is not implemented on any loader yet (#2439).");
    }
}
