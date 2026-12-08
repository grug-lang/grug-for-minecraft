package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugItemSearch;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;

/**
 * Covers the decisions behind the item list, the tooltip text below an item's name, the overlay's
 * two draws and the synthetic press, which a Java test can drive without the game's adapter: which
 * arguments are refused, what a loader with no item list answers, and what the search reads of an
 * item an adapter answers for.
 */
class HostFunctionsItemListTest {

    @Test
    void aWholeIndexFromZeroUpIsAccepted() {
        assertNull(HostFunctions.itemIndexProblem(0));
        assertNull(HostFunctions.itemIndexProblem(7));
        assertNull(HostFunctions.itemIndexProblem(Integer.MAX_VALUE));
    }

    @Test
    void anIndexThatIsNegativeOrHasAFractionIsRefused() {
        assertTrue(HostFunctions.itemIndexProblem(-1).contains("whole number"));
        assertTrue(HostFunctions.itemIndexProblem(1.5).contains("whole number"));
        assertTrue(HostFunctions.itemIndexProblem(Double.NaN).contains("whole number"));
        assertTrue(HostFunctions.itemIndexProblem(1e12).contains("whole number"));
    }

    @Test
    void anIndexInsideTheListIsAcceptedAndOnePastItIsNot() {
        assertNull(HostFunctions.itemAtIndexProblem(0, 1));
        assertNull(HostFunctions.itemAtIndexProblem(9, 10));
        assertTrue(HostFunctions.itemAtIndexProblem(10, 10).contains("no item at index 10"));
        assertTrue(HostFunctions.itemAtIndexProblem(10, 10).contains("item_count is 10"));
    }

    @Test
    void aLoaderWithNoItemListIsReportedAsSuchRatherThanAsEmpty() {
        assertTrue(HostFunctions.itemAtIndexProblem(0, -1).contains("no item list"));
        assertTrue(HostFunctions.itemListMissing(-1));
        assertFalse(HostFunctions.itemListMissing(0));
        assertFalse(HostFunctions.itemListMissing(4000));
    }

    @Test
    void anOverlayIconPositionThatIsNotFiniteIsRefused() {
        assertNull(HostFunctions.overlayItemProblem(1, 319, 1));
        assertTrue(HostFunctions.overlayItemProblem(1, Double.NaN, 1).contains("finite"));
        assertTrue(
                HostFunctions.overlayItemProblem(1, 1, Double.NEGATIVE_INFINITY)
                        .contains("finite"));
    }

    @Test
    void anOverlayIconCountThatIsNotAWholeNumberInRangeIsRefused() {
        assertNull(HostFunctions.overlayItemProblem(0, 0, 0));
        assertNull(HostFunctions.overlayItemProblem(4, 0, 0));
        assertNull(HostFunctions.overlayItemProblem(Integer.MAX_VALUE, 0, 0));
        assertTrue(HostFunctions.overlayItemProblem(1.5, 0, 0).contains("whole number"));
        assertTrue(HostFunctions.overlayItemProblem(-1, 0, 0).contains("whole number"));
        assertTrue(HostFunctions.overlayItemProblem(Double.NaN, 0, 0).contains("whole number"));
        assertTrue(HostFunctions.overlayItemProblem(1e12, 0, 0).contains("whole number"));
    }

    @Test
    void anOverlayBoxTheWrongWayRoundIsRefusedAndOneThatWayRoundIsNot() {
        assertNull(HostFunctions.overlayBoxProblem(318, 0, 336, 18));
        assertNull(HostFunctions.overlayBoxProblem(318, 0, 318, 0));
        assertTrue(HostFunctions.overlayBoxProblem(10, 0, 5, 18).contains("right way round"));
        assertTrue(HostFunctions.overlayBoxProblem(0, 10, 18, 5).contains("right way round"));
    }

    @Test
    void anOverlayBoxCornerThatIsNotFiniteIsRefused() {
        // NaN compares false against both edges, so the wrong-way-round check alone would record
        // it, and the loader would cast it to an int; infinity would become the largest int.
        assertTrue(HostFunctions.overlayBoxProblem(Double.NaN, 0, 336, 18).contains("finite"));
        assertTrue(HostFunctions.overlayBoxProblem(318, Double.NaN, 336, 18).contains("finite"));
        assertTrue(
                HostFunctions.overlayBoxProblem(318, 0, Double.POSITIVE_INFINITY, 18)
                        .contains("finite"));
        assertTrue(
                HostFunctions.overlayBoxProblem(318, 0, 336, Double.NEGATIVE_INFINITY)
                        .contains("finite"));
    }

    @Test
    void aBoxRadiusInsideTheClientsChunksIsAcceptedAndOtherRadiiAreRefused() {
        assertNull(HostFunctions.boxRadiusProblem(0));
        assertNull(HostFunctions.boxRadiusProblem(10));
        assertNull(HostFunctions.boxRadiusProblem(HostFunctions.MAX_BOX_RADIUS));
        assertTrue(
                HostFunctions.boxRadiusProblem(HostFunctions.MAX_BOX_RADIUS + 1)
                        .contains("at most"));
        assertTrue(HostFunctions.boxRadiusProblem(-1).contains("whole number"));
        assertTrue(HostFunctions.boxRadiusProblem(2.5).contains("whole number"));
        assertTrue(HostFunctions.boxRadiusProblem(Double.NaN).contains("whole number"));
        assertTrue(
                HostFunctions.boxRadiusProblem(Double.POSITIVE_INFINITY).contains("whole number"));
    }

    @Test
    void aPressWithFiniteArgumentsAndAWholeButtonIsAccepted() {
        assertNull(HostFunctions.screenClickProblem(327, 9, 0));
        assertNull(HostFunctions.screenClickProblem(0, 0, 1));
        assertNull(HostFunctions.screenClickProblem(0, 0, 2));
    }

    @Test
    void aPressWithANonFinitePositionOrABadButtonIsRefused() {
        assertTrue(HostFunctions.screenClickProblem(Double.NaN, 9, 0).contains("finite"));
        assertTrue(
                HostFunctions.screenClickProblem(1, Double.POSITIVE_INFINITY, 0)
                        .contains("finite"));
        // A button that is not finite is not a button: infinity passes the whole-number check,
        // and the cast to int would turn it into the largest int.
        assertTrue(
                HostFunctions.screenClickProblem(1, 2, Double.POSITIVE_INFINITY)
                        .contains("finite"));
        assertTrue(
                HostFunctions.screenClickProblem(1, 2, Double.NEGATIVE_INFINITY)
                        .contains("finite"));
        assertTrue(HostFunctions.screenClickProblem(1, 2, 0.5).contains("whole number"));
        assertTrue(HostFunctions.screenClickProblem(1, 2, -1).contains("whole number"));
        // The first button past the range, and the two the audit found the 1.2.5 client turning
        // into the left button and -1 (#1217).
        assertTrue(HostFunctions.screenClickProblem(1, 2, 3).contains("0 to 2"));
        assertTrue(HostFunctions.screenClickProblem(1, 2, 256).contains("0 to 2"));
        assertTrue(HostFunctions.screenClickProblem(1, 2, 255).contains("0 to 2"));
    }

    @Test
    void theSearchsViewOfTheItemTextsIsTheArraysItWasGiven() {
        GrugItemSearch.Fields fields =
                HostFunctions.searchFieldsOf(
                        new String[] {"stone", "iron ingot"},
                        new String[] {"", "attack damage 2"},
                        new String[] {"blocks", "ingots"},
                        new String[] {"minecraft", "minecraft"});
        assertEquals(2, fields.count());
        assertEquals("iron ingot", fields.name(1));
        assertEquals("attack damage 2", fields.tooltip(1));
        assertEquals("blocks", fields.tags(0));
        assertEquals("minecraft", fields.mods(0));
    }

    @Test
    void aSearchIndexMustBeAWholeNumberAmongTheMatches() {
        assertNull(HostFunctions.searchIndexProblem(0, 1));
        assertTrue(HostFunctions.searchIndexProblem(1, 1).contains("search_item_count is 1"));
        assertTrue(HostFunctions.searchIndexProblem(-1, 1).contains("whole number"));
        assertTrue(HostFunctions.searchIndexProblem(0.5, 1).contains("whole number"));
        assertTrue(HostFunctions.searchIndexProblem(3e9, 1).contains("whole number"));
    }

    @Test
    void aSearchNameIsTheDisplayNameWithoutTheGamesFormatting() {
        // The reference's search name removes the chat formatting before it lower cases the name
        // (DisplayNameUtil.getLowercaseDisplayNameForSearch), so a formatted name on an older
        // version still matches a quoted plain search.
        GrugItemSearch.Fields fields =
                HostFunctions.searchFields(
                        adapter(
                                "minecraft:golden_apple",
                                "§6Golden §eApple",
                                "minecraft",
                                "Minecraft",
                                List.of("§6Golden §eApple")),
                        1);
        assertEquals("golden apple", fields.name(0));
        assertEquals(List.of(0), GrugItemSearch.search("\"golden apple\"", fields));
        assertEquals("minecraft\nmc", fields.mods(0));
    }

    @Test
    void aSearchNameFallsBackFromTheDisplayNameToTheRegistryNameToEmpty() {
        GrugItemSearch.Fields noName =
                HostFunctions.searchFields(adapter(null, null, null, null, List.of()), 1);
        assertEquals("", noName.name(0));
        GrugItemSearch.Fields registryName =
                HostFunctions.searchFields(adapter("grug:engine", null, null, null, List.of()), 1);
        assertEquals("grug:engine", registryName.name(0));
    }

    @Test
    void aMissingModIdFallsBackToTheRegistryNamesNamespace() {
        GrugItemSearch.Fields fields =
                HostFunctions.searchFields(
                        adapter(
                                "grug:engine",
                                null,
                                null,
                                null,
                                List.of("Grug Engine", "Power 10")),
                        1);
        assertEquals("grug", fields.mods(0));
        // The tooltip is cleaned with the mod id and the name the fallbacks gave, so its first
        // line keeps nothing of the mod and the second still holds what the search reads.
        assertFalse(fields.tooltip(0).contains("grug"));
        assertTrue(fields.tooltip(0).contains("power 10"));
    }

    /**
     * The text below the item's name, which answers nothing for a name alone and joins every line
     * below it with a line feed (#870). A 1.20.6 client's sword and horn are the only game run that
     * reaches the join, because every other version's tooltip is the name alone, so this proves the
     * join on any machine (#3090).
     */
    @Test
    void theTooltipBelowTheNameJoinsEveryLineWithALineFeed() throws Exception {
        assertEquals("", tooltipText(List.of()), "A loader with no name answers no line.");
        assertEquals("", tooltipText(List.of("Iron Ingot")), "A name alone has nothing below it.");
        assertEquals(
                "Attack Damage 7",
                tooltipText(List.of("Diamond Sword", "Attack Damage 7")),
                "The name itself is dropped.");
        assertEquals(
                "Attack Damage 7\nDurability 1561",
                tooltipText(List.of("Diamond Sword", "Attack Damage 7", "Durability 1561")),
                "Every line below the name is joined with a line feed.");
    }

    /** The tooltip the host function answers for an item, with an adapter answering those lines. */
    private static String tooltipText(List<String> lines) throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        Object saved = field.get(null);
        try {
            field.set(
                    null,
                    Proxy.newProxyInstance(
                            ModLoaderAdapter.class.getClassLoader(),
                            new Class<?>[] {ModLoaderAdapter.class},
                            (proxy, method, args) -> {
                                if (method.getName().equals("itemTooltipLines")) return lines;
                                return InvocationHandler.invokeDefault(proxy, method, args);
                            }));
            long item = GrugEntities.addEntity(GrugEntityType.Item, new Object());
            try {
                return HostFunctions.item_tooltip(item);
            } finally {
                GrugEntities.entityData.clear();
            }
        } finally {
            field.set(null, saved);
        }
    }

    /**
     * A loader that answers these five calls and the defaults for the rest, which is all the search
     * reads of an item.
     */
    private static ModLoaderAdapter adapter(
            String registryName,
            String displayName,
            String modId,
            String modName,
            List<String> tooltipLines) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "listedItemByIndex":
                                    return new Object();
                                case "itemName":
                                    return registryName;
                                case "itemDisplayName":
                                    return displayName;
                                case "itemModId":
                                    return modId;
                                case "itemModName":
                                    return modName;
                                case "itemTooltipLines":
                                    return tooltipLines;
                                default:
                                    return InvocationHandler.invokeDefault(proxy, method, args);
                            }
                        });
    }
}
