package net.grug.minecraft.forge1710;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.client.renderer.ItemRenderer;

import java.lang.reflect.Field;
import java.util.Objects;

/**
 * Reads the equip progress 1.7.10's first-person item renderer keeps private.
 *
 * <p>1.7.10 has no access widener or Mixin, and {@code ItemRenderer} keeps the two values it
 * interpolates the hand's height with private. Reflection is the one route to them that does not
 * patch the game classes. This is a loader class and stays in the loader's own package, because a
 * class in the game's package would be reobfuscated to the jar root.
 *
 * <p>A capture waits while the hand is still easing into place, so that two runs capture the same
 * pose rather than whatever point of the rise their ticks reached (#961). The values are the ones
 * {@code updateEquippedItem} writes and {@code renderItemInFirstPerson} draws with, not a second
 * copy of that state.
 */
public final class GrugHandAccess1710 {

    @GrugGenerated("utility class: never instantiated")
    private GrugHandAccess1710() {}

    /**
     * The field by its MCP name, or by the SRG name the launched game carries. A development run
     * keeps the MCP names; a launched game, whose classes the deobfuscating tweaker renames, has
     * the SRG ones. Resolved once, because neither name changes while the game runs.
     */
    private static Field field(String mcpName, String srgName) {
        Field found = lookup(mcpName);
        if (found == null) {
            found = lookup(srgName);
        }
        return Objects.requireNonNull(
                found, "ItemRenderer carries neither " + mcpName + " nor " + srgName);
    }

    /** The accessible field of that name, or null when the class carries none. */
    private static Field lookup(String name) {
        try {
            Field found = ItemRenderer.class.getDeclaredField(name);
            found.setAccessible(true);
            return found;
        } catch (NoSuchFieldException missing) {
            return null;
        }
    }

    private static final Field EQUIPPED_PROGRESS = field("equippedProgress", "field_78454_c");

    private static final Field PREV_EQUIPPED_PROGRESS =
            field("prevEquippedProgress", "field_78451_d");

    @GrugGenerated("reflection: field() makes every field accessible, so read's catch cannot fire")
    private static float read(Field field, ItemRenderer renderer) {
        try {
            return field.getFloat(renderer);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The height the renderer last drew the hand at, 0 for an item that just changed. */
    public static float equippedProgress(ItemRenderer renderer) {
        return read(EQUIPPED_PROGRESS, renderer);
    }

    /** The height the tick before it drew the hand at. */
    public static float prevEquippedProgress(ItemRenderer renderer) {
        return read(PREV_EQUIPPED_PROGRESS, renderer);
    }
}
