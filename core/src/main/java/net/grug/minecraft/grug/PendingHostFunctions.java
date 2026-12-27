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

    public static void TestTickContext_set_raining(long a0, long a1, boolean a2) {
        unsupported("TestTickContext.set_raining");
    }

    private static void unsupported(String name) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, name + " is not implemented on any loader yet (#2439).");
    }
}
