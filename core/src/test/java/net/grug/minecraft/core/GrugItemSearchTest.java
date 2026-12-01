package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.List;

/** The item list's search, which follows the reference JEI's filter (#865). */
class GrugItemSearchTest {
    private static final String[] NAMES = {
        "stone", "iron ingot", "gold ingot", "stone pickaxe", "redstone engine", "grug item"
    };
    private static final String[] TOOLTIPS = {"", "", "", "attack damage 2", "", ""};
    private static final String[] TAGS = {"", "ingots", "ingots", "pickaxes", "", ""};
    private static final String[] MODS = {
        GrugItemSearch.modText("Minecraft", "minecraft"),
        GrugItemSearch.modText("Minecraft", "minecraft"),
        GrugItemSearch.modText("Minecraft", "minecraft"),
        GrugItemSearch.modText("Minecraft", "minecraft"),
        GrugItemSearch.modText("Grug", "grug"),
        GrugItemSearch.modText("Grug", "grug")
    };

    private static List<Integer> search(String text) {
        return GrugItemSearch.search(
                text,
                new GrugItemSearch.Fields() {
                    @Override
                    public int count() {
                        return NAMES.length;
                    }

                    @Override
                    public String name(int index) {
                        return NAMES[index];
                    }

                    @Override
                    public String tooltip(int index) {
                        return TOOLTIPS[index];
                    }

                    @Override
                    public String tags(int index) {
                        return TAGS[index];
                    }

                    @Override
                    public String mods(int index) {
                        return MODS[index];
                    }
                });
    }

    /** The search over one item, for a case the shared fixture cannot state. */
    private static List<Integer> searchOne(String text, String name, String tooltip) {
        return GrugItemSearch.search(
                text,
                new GrugItemSearch.Fields() {
                    @Override
                    public int count() {
                        return 1;
                    }

                    @Override
                    public String name(int index) {
                        return name;
                    }

                    @Override
                    public String tooltip(int index) {
                        return tooltip;
                    }

                    @Override
                    public String tags(int index) {
                        return "";
                    }

                    @Override
                    public String mods(int index) {
                        return "minecraft";
                    }
                });
    }

    @Test
    void aWordIsASubstringOfTheNameInAnyCase() {
        assertEquals(List.of(0, 3, 4), search("StOnE"));
        assertEquals(List.of(1, 2), search("ingot"));
    }

    @Test
    void everyWordOfAnAlternativeMustMatch() {
        assertEquals(List.of(1), search("iron ingot"));
        assertEquals(List.of(1), search("ingot iron"));
        assertEquals(List.of(), search("iron pickaxe"));
    }

    @Test
    void anAlternativeAddsItsMatchesInListOrder() {
        assertEquals(List.of(1, 3), search("iron|pickaxe"));
        assertEquals(List.of(1, 3), search("pickaxe|iron"));
    }

    @Test
    void aMinusWordRemovesWhatItMatches() {
        assertEquals(List.of(0, 4), search("stone -pickaxe"));
        assertEquals(List.of(0, 3, 4), search("stone -xyz"));
        assertEquals(List.of(), search("xyz -stone"));
    }

    @Test
    void aTextWithNoWordToSearchListsEverything() {
        List<Integer> all = List.of(0, 1, 2, 3, 4, 5);
        assertEquals(all, search(""));
        assertEquals(all, search("   "));
        assertEquals(all, search("-stone"));
        assertEquals(all, search("@"));
        assertEquals(all, search("#"));
        assertEquals(all, search("$"));
        assertEquals(all, search("\"\""));
        assertEquals(all, search("|"));
    }

    @Test
    void aQuoteKeepsASpaceInsideOneWord() {
        assertEquals(List.of(1), search("\"iron ingot\""));
        assertEquals(List.of(), search("\"ingot iron\""));
        assertEquals(List.of(2), search("\"gold ingot"));
    }

    @Test
    void anAtWordSearchesTheModNamesAndIds() {
        assertEquals(List.of(4, 5), search("@grug"));
        assertEquals(List.of(4), search("@grug redstone"));
        assertEquals(List.of(0, 1, 2, 3), search("@mine"));
        assertEquals(List.of(0, 1, 2, 3), search("@minecraft|@mine"));
        assertEquals(List.of(), search("@grug -@grug"));
        assertEquals(List.of(0, 1, 2, 3), search("@mi"));
    }

    @Test
    void anAtWordAlsoSearchesTheModAliases() {
        // The reference's vanilla plugin registers minecraft -> mc, and its SearchModAliases
        // setting is on by default, so @mc lists every vanilla item and no other mod's.
        assertEquals(List.of(0, 1, 2, 3), search("@mc"));
        assertEquals(List.of(0, 1, 2, 3), search("@MC"));
        assertEquals(List.of(2), search("@mc $ingots -iron"));
        assertEquals(List.of(3, 4, 5), search("@grug|@mc $pickaxes"));
    }

    @Test
    void aTooltipWordIsSearchedWithAndWithoutThePrefix() {
        assertEquals(List.of(3), search("#attack damage"));
        assertEquals(List.of(3), search("#damage"));
        assertEquals(List.of(3), search("damage"));
        assertEquals(List.of(3), search("stone damage"));
        assertEquals(List.of(), search("#stone"));
        assertEquals(List.of(), search("@attack"));
    }

    @Test
    void aTagWordIsSearchedWithItsPrefixOnly() {
        assertEquals(List.of(1, 2), search("$ingots"));
        assertEquals(List.of(3), search("$pickaxe"));
        assertEquals(List.of(1, 2, 3), search("$ingots|$pickaxe"));
        assertEquals(List.of(), search("ingots"));
        assertEquals(List.of(), search("@ingots"));
        assertEquals(List.of(2), search("$ingots -iron"));
    }

    @Test
    void theDisabledPrefixesArePartOfTheWord() {
        assertEquals(List.of(), search("^red"));
        assertEquals(List.of(), search("&minecraft"));
        assertEquals(List.of(), search("^stone"));
    }

    @Test
    void aTooltipIsCleanedOfTheItemsOwnNameModAndPath() {
        String tooltip =
                GrugItemSearch.tooltipText(
                        List.of("§bDiamond Sword", "§7Attack Damage §9 7", "Minecraft"),
                        "diamond sword",
                        "minecraft",
                        "Minecraft",
                        "minecraft:diamond_sword");
        assertEquals("attack damage  7", tooltip);
        assertEquals(
                "",
                GrugItemSearch.tooltipText(
                        List.of("Minecraft"),
                        "stone",
                        "minecraft",
                        "Minecraft",
                        "minecraft:stone"));
        assertEquals(
                "",
                GrugItemSearch.tooltipText(
                        List.of(), "stone", "minecraft", "Minecraft", "minecraft:stone"));
        assertEquals("", GrugItemSearch.tooltipText(List.of("Stone"), "stone", null, null, null));
    }

    @Test
    void aFormattedNameIsCleanedOffItsOwnTooltipLine() {
        // An older version's item name carries the game's formatting codes while every tooltip
        // line is stripped, so the name has to be stripped as well or it never removes its own
        // line and a # word finds an item whose tooltip says only its name.
        String name = "§bDiamond Sword";
        String tooltip =
                GrugItemSearch.tooltipText(
                        List.of(name), name, "minecraft", "Minecraft", "minecraft:diamond_sword");
        assertEquals("", tooltip);
        assertEquals(List.of(), searchOne("#diamond", name, tooltip));
    }

    @Test
    void aTooltipLineKeepsWhatTheItemsOwnNameDoesNotHold() {
        // The name is removed as a substring of every line, so a longer line keeps the rest of it,
        // which is why a stone's tooltip search finds nothing while a "Stone Bricks" line keeps its
        // "bricks" half.
        String tooltip =
                GrugItemSearch.tooltipText(
                        List.of("Stone Bricks", "Stone bricks"),
                        "stone",
                        "minecraft",
                        "Minecraft",
                        "minecraft:stone");
        assertEquals(" bricks\n bricks", tooltip);
    }

    @Test
    void theModTextHoldsTheNamesIdsAliasesAndShortNames() {
        assertEquals(
                "justenoughitems\njei\njuenit", GrugItemSearch.modText("Just Enough Items", "jei"));
        assertEquals("minecraft\nmc", GrugItemSearch.modText("Minecraft", "minecraft"));
        assertEquals(
                "minecraftitems\nminecraft\nmc\nmi\nmiit",
                GrugItemSearch.modText("Minecraft Items", "minecraft"));
        assertEquals("grug", GrugItemSearch.modText(null, "grug"));
        assertEquals("", GrugItemSearch.modText(null, null));
        assertEquals("", GrugItemSearch.modText("", null));
        assertEquals(
                "thermalexpansion\nthermal_expansion\nte\nthex",
                GrugItemSearch.modText("Thermal Expansion", "thermal_expansion"));
    }

    @Test
    void theOnlyDefaultModAliasIsVanillasMc() {
        assertEquals(List.of("mc"), GrugItemSearch.modAliases("minecraft"));
        assertEquals(List.of(), GrugItemSearch.modAliases("jei"));
        assertEquals(List.of(), GrugItemSearch.modAliases("Minecraft"));
        assertEquals(List.of(), GrugItemSearch.modAliases(""));
        assertEquals(List.of(), GrugItemSearch.modAliases(null));
    }

    @Test
    void theShortNamesAreTheWordsFirstLetters() {
        assertEquals(List.of("jei", "juenit"), GrugItemSearch.shortModNames("Just Enough Items"));
        assertEquals(List.of(), GrugItemSearch.shortModNames("Minecraft"));
        assertEquals(List.of(), GrugItemSearch.shortModNames(""));
        assertEquals(List.of(), GrugItemSearch.shortModNames(null));
        assertEquals(List.of("te", "thex"), GrugItemSearch.shortModNames("Thermal Expansion"));
        assertEquals(List.of("gtn", "grtene"), GrugItemSearch.shortModNames("GregTech New"));
        assertEquals(List.of("ic", "irch"), GrugItemSearch.shortModNames("Iron Chests"));
    }

    @Test
    void theTagTextHoldsThePathsWithoutTheNamespace() {
        assertEquals(
                "ingots\nblocks", GrugItemSearch.tagText(List.of("minecraft:ingots", "blocks")));
        assertEquals("", GrugItemSearch.tagText(List.of()));
        assertEquals("", GrugItemSearch.tagText(List.of("")));
        assertEquals("ingotiron", GrugItemSearch.tagText(List.of("ingotIron")));
    }

    @Test
    void thePathIsWhatFollowsTheColon() {
        assertEquals("stone", GrugItemSearch.pathOf("minecraft:stone"));
        assertEquals("stone", GrugItemSearch.pathOf("stone"));
        assertEquals("a:b", GrugItemSearch.pathOf("x:a:b"));
        assertEquals("", GrugItemSearch.pathOf(null));
        assertEquals("odd", GrugItemSearch.pathOf(":odd"));
    }

    @Test
    void theFormattingCodesAreStripped() {
        assertEquals("Diamond Sword", GrugItemSearch.stripFormatting("§bDiamond §lSword"));
        assertEquals("a", GrugItemSearch.stripFormatting("a§"));
        assertEquals("", GrugItemSearch.stripFormatting(""));
    }

    @Test
    void aModIdIsTheNamespaceOfARegistryName() {
        assertEquals("minecraft", GrugItemSearch.modIdOf("minecraft:stone"));
        assertEquals("grug", GrugItemSearch.modIdOf("Grug:engine"));
        assertEquals("minecraft", GrugItemSearch.modIdOf("vanilla:12"));
        assertEquals("minecraft", GrugItemSearch.modIdOf("item.pickaxeIron"));
        assertEquals("minecraft", GrugItemSearch.modIdOf(":odd"));
        assertEquals("minecraft", GrugItemSearch.modIdOf(null));
    }
}
