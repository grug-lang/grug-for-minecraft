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

    public static void GUI_open_item(long a0, long a1, long a2) {
        unsupported("GUI.open_item");
    }

    public static void GUI_set_item_view_button(long a0, String a1) {
        unsupported("GUI.set_item_view_button");
    }

    public static void GUI_set_shift_click_button(long a0, String a1) {
        unsupported("GUI.set_shift_click_button");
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

    public static boolean Player_is_shift_down(long a0) {
        unsupported("Player.is_shift_down");
        return false;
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

    public static String item_block(long a0, double a1) {
        unsupported("item_block");
        return "";
    }

    public static double item_max_damage(long a0) {
        unsupported("item_max_damage");
        return 0;
    }

    public static boolean ore_matches(long a0, double a1, long a2, double a3) {
        unsupported("ore_matches");
        return false;
    }

    public static long primed_block(
            long a0, String a1, double a2, double a3, double a4, double a5) {
        unsupported("primed_block");
        return 0L;
    }

    public static long BlockInitContext_add_listed_stack(long a0) {
        unsupported("BlockInitContext.add_listed_stack");
        return 0L;
    }

    public static void BlockInitContext_set_replaceable(long a0) {
        unsupported("BlockInitContext.set_replaceable");
    }

    public static void BlockInitContext_set_untargetable(long a0) {
        unsupported("BlockInitContext.set_untargetable");
    }

    public static void BlockPlaceContext_refuse(long a0) {
        unsupported("BlockPlaceContext.refuse");
    }

    public static double BreakSpeedContext_get_harvest_level(long a0) {
        unsupported("BreakSpeedContext.get_harvest_level");
        return 0;
    }

    public static double BreakSpeedContext_get_speed(long a0) {
        unsupported("BreakSpeedContext.get_speed");
        return 0;
    }

    public static void BreakSpeedContext_set_speed(long a0, double a1) {
        unsupported("BreakSpeedContext.set_speed");
    }

    public static void DisplayTickContext_add_dust(
            long a0, double a1, double a2, double a3, long a4) {
        unsupported("DisplayTickContext.add_dust");
    }

    public static void GUI_add_cycle_button(
            long a0, String a1, String a2, double a3, double a4, double a5, double a6) {
        unsupported("GUI.add_cycle_button");
    }

    public static void GUI_add_overlay_rect(
            long a0, double a1, double a2, double a3, double a4, long a5) {
        unsupported("GUI.add_overlay_rect");
    }

    public static void GUI_add_press_grid(
            long a0, String a1, double a2, double a3, double a4, double a5) {
        unsupported("GUI.add_press_grid");
    }

    public static void GUI_add_stack_filter(long a0, long a1) {
        unsupported("GUI.add_stack_filter");
    }

    public static void GUI_add_stack_slot(
            long a0, long a1, String a2, double a3, double a4, double a5) {
        unsupported("GUI.add_stack_slot");
    }

    public static void GUI_add_texture(
            long a0, String a1, double a2, double a3, double a4, double a5, double a6, double a7) {
        unsupported("GUI.add_texture");
    }

    public static void ItemIconContext_add_block_box(
            long a0,
            long a1,
            double a2,
            double a3,
            double a4,
            double a5,
            double a6,
            double a7,
            double a8) {
        unsupported("ItemIconContext.add_block_box");
    }

    public static void ItemIconContext_add_item_layer(long a0, long a1, double a2) {
        unsupported("ItemIconContext.add_item_layer");
    }

    public static void ItemIconContext_add_layer(long a0, String a1, long a2) {
        unsupported("ItemIconContext.add_layer");
    }

    public static boolean ItemIconContext_is_shift_down(long a0) {
        unsupported("ItemIconContext.is_shift_down");
        return false;
    }

    public static long ItemInitContext_add_listed_stack(long a0) {
        unsupported("ItemInitContext.add_listed_stack");
        return 0L;
    }

    public static void ItemInitContext_set_dispenser_use(long a0) {
        unsupported("ItemInitContext.set_dispenser_use");
    }

    public static void ItemInitContext_set_part_host(long a0, String a1) {
        unsupported("ItemInitContext.set_part_host");
    }

    public static void ItemStack_clear_custom_name(long a0) {
        unsupported("ItemStack.clear_custom_name");
    }

    public static boolean ItemStack_matches(long a0, long a1) {
        unsupported("ItemStack.matches");
        return false;
    }

    public static long ItemStack_with_count(long a0, double a1) {
        unsupported("ItemStack.with_count");
        return 0L;
    }

    public static void ItemTooltipContext_add_line(long a0, String a1) {
        unsupported("ItemTooltipContext.add_line");
    }

    public static void ItemTooltipContext_append_name(long a0, String a1) {
        unsupported("ItemTooltipContext.append_name");
    }

    public static String ItemTooltipContext_get_item_name(long a0, long a1, double a2) {
        unsupported("ItemTooltipContext.get_item_name");
        return "";
    }

    public static void ItemTooltipContext_set_bar(long a0, double a1) {
        unsupported("ItemTooltipContext.set_bar");
    }

    public static void Level_add_bolt(
            long a0, double a1, double a2, double a3, double a4, double a5, double a6, long a7) {
        unsupported("Level.add_bolt");
    }

    public static void Level_add_glow_particle(
            long a0,
            String a1,
            double a2,
            double a3,
            double a4,
            double a5,
            double a6,
            double a7,
            long a8,
            double a9,
            double a10,
            double a11) {
        unsupported("Level.add_glow_particle");
    }

    public static double Level_count_entities_in_chunk(long a0, double a1, double a2) {
        unsupported("Level.count_entities_in_chunk");
        return 0;
    }

    public static void Level_damage_entities(
            long a0, double a1, double a2, double a3, double a4, double a5) {
        unsupported("Level.damage_entities");
    }

    public static double Level_get_light(long a0, double a1, double a2, double a3) {
        unsupported("Level.get_light");
        return 0;
    }

    public static double Level_get_light_opacity(long a0, double a1, double a2, double a3) {
        unsupported("Level.get_light_opacity");
        return 0;
    }

    public static boolean Level_is_raining_at(long a0, double a1, double a2, double a3) {
        unsupported("Level.is_raining_at");
        return false;
    }

    public static boolean Level_place_item(
            long a0, double a1, double a2, double a3, double a4, long a5) {
        unsupported("Level.place_item");
        return false;
    }

    public static void Level_play_sound(
            long a0, double a1, double a2, double a3, String a4, double a5, double a6) {
        unsupported("Level.play_sound");
    }

    public static void Level_prime_tnt(long a0, double a1, double a2, double a3, double a4) {
        unsupported("Level.prime_tnt");
    }

    public static double Player_get_held_slot(long a0) {
        unsupported("Player.get_held_slot");
        return 0;
    }

    public static void Player_send_message(long a0, String a1) {
        unsupported("Player.send_message");
    }

    public static void Player_set_inventory_stack(long a0, double a1, long a2) {
        unsupported("Player.set_inventory_stack");
    }

    public static void PrimedBlock_discard(long a0) {
        unsupported("PrimedBlock.discard");
    }

    public static long PrimedBlock_position(long a0) {
        unsupported("PrimedBlock.position");
        return 0L;
    }

    public static void PrimedBlock_spawn(long a0) {
        unsupported("PrimedBlock.spawn");
    }

    public static double Random_next_int32(long a0) {
        unsupported("Random.next_int32");
        return 0;
    }

    public static long RayHit_position(long a0) {
        unsupported("RayHit.position");
        return 0L;
    }

    public static void RenderContext_draw_block_box(
            long a0,
            long a1,
            double a2,
            double a3,
            double a4,
            double a5,
            double a6,
            double a7,
            double a8) {
        unsupported("RenderContext.draw_block_box");
    }

    public static void RenderContext_draw_decal(
            long a0,
            String a1,
            double a2,
            double a3,
            double a4,
            double a5,
            double a6,
            long a7,
            boolean a8) {
        unsupported("RenderContext.draw_decal");
    }

    public static void RenderContext_draw_oriented_model(long a0, String a1, double a2, double a3) {
        unsupported("RenderContext.draw_oriented_model");
    }

    public static long RenderContext_get_viewer(long a0) {
        unsupported("RenderContext.get_viewer");
        return 0L;
    }

    public static void RenderContext_set_full_bright(long a0, boolean a1) {
        unsupported("RenderContext.set_full_bright");
    }

    public static void RenderContext_set_model_texture(long a0, String a1, String a2) {
        unsupported("RenderContext.set_model_texture");
    }

    public static void RenderFrameContext_draw_flat_item(
            long a0, long a1, double a2, double a3, double a4, double a5, double a6) {
        unsupported("RenderFrameContext.draw_flat_item");
    }

    public static void RenderFrameContext_draw_oriented_model(
            long a0, String a1, double a2, double a3, double a4) {
        unsupported("RenderFrameContext.draw_oriented_model");
    }

    public static void RenderFrameContext_draw_text(
            long a0, String a1, double a2, double a3, double a4, double a5, long a6) {
        unsupported("RenderFrameContext.draw_text");
    }

    public static void RenderFrameContext_draw_turned_model(
            long a0, String a1, double a2, double a3, double a4, double a5, double a6, double a7) {
        unsupported("RenderFrameContext.draw_turned_model");
    }

    public static long Store_get_list_stack(long a0, String a1, double a2, String a3) {
        unsupported("Store.get_list_stack");
        return 0L;
    }

    public static void Store_set_list_stack(long a0, String a1, double a2, String a3, long a4) {
        unsupported("Store.set_list_stack");
    }

    public static double TestTickContext_break_speed(
            long a0, long a1, double a2, double a3, double a4, double a5) {
        unsupported("TestTickContext.break_speed");
        return 0;
    }

    public static void TestTickContext_dispense(
            long a0, long a1, double a2, double a3, double a4, double a5) {
        unsupported("TestTickContext.dispense");
    }

    public static long TestTickContext_get_listed_stack(long a0, long a1, double a2) {
        unsupported("TestTickContext.get_listed_stack");
        return 0L;
    }

    public static double TestTickContext_heard_chat(long a0, String a1) {
        unsupported("TestTickContext.heard_chat");
        return 0;
    }

    public static double TestTickContext_heard_sounds(long a0, String a1) {
        unsupported("TestTickContext.heard_sounds");
        return 0;
    }

    public static double TestTickContext_item_bar(long a0, long a1) {
        unsupported("TestTickContext.item_bar");
        return 0;
    }

    public static String TestTickContext_item_icon(long a0, long a1) {
        unsupported("TestTickContext.item_icon");
        return "";
    }

    public static String TestTickContext_item_name_suffix(long a0, long a1) {
        unsupported("TestTickContext.item_name_suffix");
        return "";
    }

    public static String TestTickContext_item_tooltip(long a0, long a1) {
        unsupported("TestTickContext.item_tooltip");
        return "";
    }

    public static double TestTickContext_primed_block_count(
            long a0, long a1, String a2, double a3, double a4, double a5, double a6) {
        unsupported("TestTickContext.primed_block_count");
        return 0;
    }

    public static void TestTickContext_set_raining(long a0, long a1, boolean a2) {
        unsupported("TestTickContext.set_raining");
    }

    public static void TestTickContext_shoot_arrow(
            long a0, long a1, double a2, double a3, double a4, boolean a5) {
        unsupported("TestTickContext.shoot_arrow");
    }

    public static double BlockEntity_get_forward(long a0) {
        unsupported("BlockEntity.get_forward");
        return 0;
    }

    public static long BlockEntity_get_saved_list_stack(long a0, String a1, double a2) {
        unsupported("BlockEntity.get_saved_list_stack");
        return 0L;
    }

    public static double BlockEntity_get_up(long a0) {
        unsupported("BlockEntity.get_up");
        return 0;
    }

    public static double BlockEntity_get_viewer_count(long a0) {
        unsupported("BlockEntity.get_viewer_count");
        return 0;
    }

    public static void BlockEntity_orient_to(long a0, long a1) {
        unsupported("BlockEntity.orient_to");
    }

    public static void BlockEntity_set_orientation(long a0, double a1, double a2) {
        unsupported("BlockEntity.set_orientation");
    }

    public static void BlockEntity_set_saved_list_stack(long a0, String a1, double a2, long a3) {
        unsupported("BlockEntity.set_saved_list_stack");
    }

    public static void BlockEntity_turn(long a0, double a1) {
        unsupported("BlockEntity.turn");
    }

    public static long Server_get_level(long a0, String a1) {
        unsupported("Server.get_level");
        return 0L;
    }

    private static void unsupported(String name) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, name + " is not implemented on any loader yet (#2439).");
    }
}
