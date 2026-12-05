package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/** Covers the key of every dimension and every arm of a level's name. */
class GrugLevelKeyTest {

    @Test
    void aNumberedDimensionKeepsTheThreeNamesTheGameShips() {
        assertEquals("overworld", GrugLevelKey.ofNumber(0));
        assertEquals("the_nether", GrugLevelKey.ofNumber(-1));
        assertEquals("the_end", GrugLevelKey.ofNumber(1));
    }

    @Test
    void anyOtherNumberedDimensionIsItsOwnKey() {
        assertEquals("dimension_2", GrugLevelKey.ofNumber(2));
        assertEquals("dimension_-2", GrugLevelKey.ofNumber(-2));
        assertEquals("dimension_255", GrugLevelKey.ofNumber(255));
    }

    @Test
    void aNamedDimensionKeepsTheThreeNamesTheGameShips() {
        assertEquals("overworld", GrugLevelKey.ofKey("minecraft", "overworld"));
        assertEquals("the_nether", GrugLevelKey.ofKey("minecraft", "the_nether"));
        assertEquals("the_end", GrugLevelKey.ofKey("minecraft", "the_end"));
    }

    @Test
    void anyOtherNamedDimensionIsOnePathSegment() {
        assertEquals(
                "dimension_minecraft~caves+deep", GrugLevelKey.ofKey("minecraft", "caves/deep"));
        assertEquals("dimension_example~caves_deep", GrugLevelKey.ofKey("example", "caves_deep"));
        assertEquals("dimension_a_b~c", GrugLevelKey.ofKey("a_b", "c"));
        assertEquals("dimension_a~b_c", GrugLevelKey.ofKey("a", "b_c"));
    }

    @Test
    void twoDifferentNamedDimensionsNeverShareAKey() {
        // A slash turned into an underscore would make these one dimension, as would a namespace
        // boundary that a plain join loses.
        assertNotEquals(
                GrugLevelKey.ofKey("example", "caves/deep"),
                GrugLevelKey.ofKey("example", "caves_deep"));
        assertNotEquals(GrugLevelKey.ofKey("a_b", "c"), GrugLevelKey.ofKey("a", "b_c"));
    }

    @Test
    void aDialledAddressIsTheNameAClientKnows() {
        assertEquals("1.2.3.4:25565", GrugLevelKey.name("1.2.3.4:25565", "a save"));
    }

    @Test
    void withoutAnAddressTheLevelsOwnNameAnswers() {
        assertEquals("a save", GrugLevelKey.name("", "a save"));
        assertEquals("a save", GrugLevelKey.name(null, "a save"));
    }

    @Test
    void aWrittenKeyParsesBackToTheFormItsVersionTakes() {
        GrugLevelKey.Parsed overworld = GrugLevelKey.parse("overworld");
        assertEquals(true, overworld.numbered());
        assertEquals(0, overworld.number());
        assertEquals("minecraft", overworld.namespace());
        assertEquals("overworld", overworld.path());

        GrugLevelKey.Parsed nether = GrugLevelKey.parse("the_nether");
        assertEquals(-1, nether.number());
        assertEquals("minecraft", nether.namespace());
        assertEquals("the_nether", nether.path());

        GrugLevelKey.Parsed end = GrugLevelKey.parse("the_end");
        assertEquals(1, end.number());
        assertEquals("minecraft", end.namespace());
        assertEquals("the_end", end.path());
    }

    @Test
    void aNumbersOwnKeyParsesToItsNumber() {
        for (int id : new int[] {2, -2, 255}) {
            GrugLevelKey.Parsed parsed = GrugLevelKey.parse(GrugLevelKey.ofNumber(id));
            assertEquals(true, parsed.numbered());
            assertEquals(id, parsed.number());
            assertEquals(null, parsed.namespace());
            assertEquals(null, parsed.path());
        }
    }

    @Test
    void aNamedKeyParsesToItsLocation() {
        GrugLevelKey.Parsed parsed =
                GrugLevelKey.parse(GrugLevelKey.ofKey("minecraft", "caves/deep"));
        assertEquals(false, parsed.numbered());
        assertEquals("minecraft", parsed.namespace());
        assertEquals("caves/deep", parsed.path());
    }

    @Test
    void everyKeyWrittenParsesToItself() {
        for (String key :
                new String[] {
                    "overworld",
                    "the_nether",
                    "the_end",
                    "dimension_2",
                    "dimension_-2",
                    "dimension_255"
                }) {
            GrugLevelKey.Parsed parsed = GrugLevelKey.parse(key);
            assertEquals(key, GrugLevelKey.ofNumber(parsed.number()));
        }
        for (String key :
                new String[] {
                    "dimension_minecraft~caves+deep",
                    "dimension_example~caves_deep",
                    "dimension_a_b~c",
                    "dimension_a~b_c"
                }) {
            GrugLevelKey.Parsed parsed = GrugLevelKey.parse(key);
            assertEquals(key, GrugLevelKey.ofKey(parsed.namespace(), parsed.path()));
        }
    }

    @Test
    void aLenientIntegerSpellingIsTheNumberItSpells() {
        // The game's own parser reads a leading sign and leading zeros, so these are the overworld
        // rather than typos, and set_dimension-Test asserts the same leniency for a leading +.
        for (String key :
                new String[] {"dimension_0", "dimension_00", "dimension_-0", "dimension_+0"}) {
            GrugLevelKey.Parsed parsed = GrugLevelKey.parse(key);
            assertEquals(true, parsed.numbered());
            assertEquals(0, parsed.number());
            assertEquals("overworld", GrugLevelKey.ofNumber(parsed.number()));
        }
    }

    @Test
    void aNamespaceAResourceLocationRefusesIsNotAKey() {
        // 1.20.6's ResourceLocation.tryBuild holds only [a-z0-9_.-] in the namespace, so an
        // uppercase letter, a space or a + is a typo rather than a dimension this version lacks
        // (#2262). A + is never part of a namespace, so it is not the encoded form of anything.
        assertEquals(null, GrugLevelKey.parse("dimension_Minecraft~overworld"));
        assertEquals(null, GrugLevelKey.parse("dimension_a b~overworld"));
        assertEquals(null, GrugLevelKey.parse("dimension_a+b~overworld"));
    }

    @Test
    void aPathAResourceLocationRefusesIsNotAKey() {
        // A path holds only [a-z0-9/._-], so an uppercase letter or a space is refused, while a +
        // is the encoded / and is read as one.
        assertEquals(null, GrugLevelKey.parse("dimension_minecraft~Overworld"));
        assertEquals(null, GrugLevelKey.parse("dimension_minecraft~a b"));
        GrugLevelKey.Parsed slashed = GrugLevelKey.parse("dimension_minecraft~a+b");
        assertEquals("minecraft", slashed.namespace());
        assertEquals("a/b", slashed.path());
    }

    @Test
    void everyCharacterAResourceLocationAllowsParses() {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse("dimension_a.b-c_9~a.b-c_9+x");
        assertEquals(false, parsed.numbered());
        assertEquals("a.b-c_9", parsed.namespace());
        assertEquals("a.b-c_9/x", parsed.path());
    }

    @Test
    void aStringInNoFormThisClassWritesIsNotAKey() {
        for (String key :
                new String[] {
                    null,
                    "",
                    "Nether",
                    "overworld ",
                    "dimension_",
                    "dimension_a",
                    "dimension_a~",
                    "dimension_~b",
                    "dimension_a~b~c",
                    "dimension_a~~b"
                }) {
            assertEquals(null, GrugLevelKey.parse(key), String.valueOf(key));
        }
    }

    @Test
    void aLevelWithNoNameAtAllAnswersWorld() {
        assertEquals("world", GrugLevelKey.name("", ""));
        assertEquals("world", GrugLevelKey.name(null, null));
        assertEquals("world", GrugLevelKey.name("", null));
    }

    @Test
    void anAddressJoinsTheHostAndPortAPathDialledSeparately() {
        assertEquals("1.2.3.4:25565", GrugLevelKey.address("1.2.3.4", 25565));
        assertEquals("example.com:25566", GrugLevelKey.address("example.com", 25566));
        assertEquals("", GrugLevelKey.address("", 25565));
        assertEquals("", GrugLevelKey.address(null, 25565));
    }

    @Test
    void aMissingPortIsTheGamesOwnSoABareHostnameAgreesWithTheLaunch() {
        assertEquals("example.com:25565", GrugLevelKey.address("example.com", 0));
        assertEquals("example.com:25565", GrugLevelKey.address("example.com", -1));
        assertEquals(
                GrugLevelKey.address("example.com", 25565), GrugLevelKey.address("example.com", 0));
    }

    @Test
    void everyCombinationOfAnAddressAndANameFollowsTheChoice() {
        String[] values = {null, "", "1.2.3.4:25565", "a save"};
        for (String address : values) {
            for (String save : values) {
                String expected;
                if (address != null && !address.isEmpty()) {
                    expected = address;
                } else if (save != null && !save.isEmpty()) {
                    expected = save;
                } else {
                    expected = "world";
                }
                assertEquals(expected, GrugLevelKey.name(address, save), address + " / " + save);
            }
        }
    }
}
