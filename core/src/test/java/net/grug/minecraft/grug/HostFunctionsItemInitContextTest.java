package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** The methods an item's {@code init()} reaches through its context, and what follows. */
class HostFunctionsItemInitContextTest {

    private static final String ITEM = "grug:declared";

    @BeforeEach
    @AfterEach
    void clearState() {
        GrugDeclarations.closeItemInitContext();
        GrugEntities.entityData.clear();
        drain();
    }

    private static List<String> drain() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            List<String> reports = new ArrayList<>(GrugErrors.runtimeErrorQueue);
            GrugErrors.runtimeErrorQueue.clear();
            return reports;
        }
    }

    private static long contextId(GrugItemData item) {
        return GrugEntities.addEntity(
                GrugEntityType.ItemInitContext, GrugDeclarations.openItemInitContext(item));
    }

    @Test
    void anItemThatDeclaredNothingIsAPlainItem() {
        GrugItemData item = new GrugItemData(ITEM);

        assertEquals(64, item.maxStackSize());
        assertNull(item.attackDamage);
        assertEquals(8.0f, item.miningSpeed(8.0f), "No tool class: the game's answer stands.");
    }

    @Test
    void theOpenContextDeclaresIntoItsItem() {
        GrugItemData item = new GrugItemData(ITEM);
        long context = contextId(item);

        HostFunctions.ItemInitContext_set_max_stack(context, 16);
        assertEquals(16, item.maxStackSize());
        HostFunctions.ItemInitContext_set_durability(context, 250);
        HostFunctions.ItemInitContext_set_tool(context, "pickaxe", 2, 6);
        HostFunctions.ItemInitContext_set_attack_damage(context, 6);

        assertEquals(1, item.maxStackSize(), "A durability makes the item stack to 1.");
        assertEquals(250, item.durability);
        assertEquals("pickaxe", item.toolClass);
        assertEquals(2, item.harvestLevel);
        assertEquals(6, item.attackDamage.intValue());
        assertEquals(6.0f, item.miningSpeed(8.0f), "Its class: the declared speed.");
        assertEquals(1.0f, item.miningSpeed(1.0f), "Not its class: the game's speed.");
        assertEquals(2, item.tier());
        assertEquals("pickaxe", item.wearClass());
        assertTrue(drain().isEmpty(), "A legal call reports nothing.");

        HostFunctions.ItemInitContext_set_tool(context, "sword", 2, 6);
        assertEquals("sword", item.wearClass());
        assertEquals(1.5f, item.miningSpeed(1.5f), "A sword keeps the game's speed.");

        HostFunctions.ItemInitContext_set_tool(context, "axe", 9, 6);
        assertEquals(3, item.tier(), "Above diamond is the diamond row.");
        HostFunctions.ItemInitContext_set_tool(context, "axe", -1, 6);
        assertEquals(0, item.tier());
    }

    @Test
    void anImpossibleDeclarationIsReportedAndLeavesTheItem() {
        GrugItemData item = new GrugItemData(ITEM);
        long context = contextId(item);

        HostFunctions.ItemInitContext_set_max_stack(context, 0);
        HostFunctions.ItemInitContext_set_max_stack(context, 65);
        HostFunctions.ItemInitContext_set_max_stack(context, 1.5);
        HostFunctions.ItemInitContext_set_max_stack(context, Double.NaN);
        HostFunctions.ItemInitContext_set_durability(context, 0);
        HostFunctions.ItemInitContext_set_tool(context, "spoon", 0, 2);

        assertEquals(6, drain().size());
        assertEquals(64, item.maxStackSize());
        assertNull(item.toolClass);
    }

    @Test
    void aContextKeptPastItsCallIsRefused() {
        GrugItemData item = new GrugItemData(ITEM);
        long context = contextId(item);
        GrugDeclarations.closeItemInitContext();

        HostFunctions.ItemInitContext_set_max_stack(context, 1);
        HostFunctions.ItemInitContext_set_durability(context, 1);
        HostFunctions.ItemInitContext_set_tool(context, "axe", 0, 2);
        HostFunctions.ItemInitContext_set_attack_damage(context, 1);

        assertEquals(4, drain().size());
        assertEquals(64, item.maxStackSize());
    }
}
