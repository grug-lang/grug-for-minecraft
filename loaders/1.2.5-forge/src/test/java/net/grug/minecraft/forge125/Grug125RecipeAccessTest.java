package net.grug.minecraft.forge125;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.NoSuchElementException;

/**
 * What {@link Grug125RecipeAccess} does with a field a class keeps private (#867).
 *
 * <p>A run of the game resolves the snapshot's own field name against the reobfuscated jar, so only
 * the name being present and being absent are left for a fixture to reach.
 */
class Grug125RecipeAccessTest {

    private static final class Fixture {
        private int obf = 9;
        private String text = "value";
    }

    @Test
    void aFieldIsFoundByName() {
        Field field = Grug125RecipeAccess.field(Fixture.class, "obf");

        assertEquals("obf", field.getName());
        assertEquals(9, Grug125RecipeAccess.readInt(field, new Fixture()));
    }

    @Test
    void aFieldMissingItsNameFailsToResolve() {
        assertThrows(
                NoSuchElementException.class,
                () -> Grug125RecipeAccess.field(Fixture.class, "absent"));
    }

    @Test
    void aReadTakesAnyFieldType() {
        Field field = Grug125RecipeAccess.field(Fixture.class, "text");

        assertEquals("value", Grug125RecipeAccess.read(field, new Fixture()));
    }
}
