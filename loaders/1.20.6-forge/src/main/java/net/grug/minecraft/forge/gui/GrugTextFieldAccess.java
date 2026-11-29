package net.grug.minecraft.forge.gui;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.client.gui.components.EditBox;

import java.lang.reflect.Field;

/**
 * Reads the {@code EditBox} member the screen API needs that the game keeps private.
 *
 * <p>{@code EditBox} sets the other end of its selection with {@code setHighlightPos} and has no
 * getter for it: it answers only the selected text, and two ends on the same side of the caret
 * select the same text, so the caret alone cannot say which one the player selected (#1914).
 * Reflection is the one route that does not patch the game class. This is a loader class and stays
 * in the loader's own package, because a class in the game's package would be reobfuscated to the
 * jar root.
 */
final class GrugTextFieldAccess {

    @GrugGenerated("utility class: never instantiated")
    private GrugTextFieldAccess() {}

    /**
     * The other end of the field's selection, which is the caret itself while nothing is selected.
     * The two together name the exact range a rebuild puts back, and which side of the caret the
     * selection reaches.
     */
    static int highlightPosition(EditBox field) {
        return read(highlightPositionField(), field);
    }

    /**
     * The field's own name for the other end of its selection, made accessible. The loader is built
     * against the official 1.20.6 mappings and the launched game carries those names, so there is
     * one name and no obfuscated sibling to fall back to. A game without it breaks the invariant of
     * the pinned version, which crashes the game on purpose rather than restoring a guess.
     */
    @GrugGenerated("reflection: the pinned 1.20.6 EditBox always declares highlightPos")
    private static Field highlightPositionField() {
        try {
            Field found = EditBox.class.getDeclaredField("highlightPos");
            found.setAccessible(true);
            return found;
        } catch (NoSuchFieldException missing) {
            throw Grug.fatal(
                    "No 1.20.6 EditBox highlightPos field: a rebuild cannot restore a selection.",
                    missing);
        }
    }

    @GrugGenerated("reflection: the field above is made accessible, so the catch cannot fire")
    private static int read(Field field, EditBox target) {
        try {
            return field.getInt(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
