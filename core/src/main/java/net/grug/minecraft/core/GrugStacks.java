package net.grug.minecraft.core;

import net.grug.minecraft.grug.Grug;

/**
 * What a loader does with a whole item stack, beyond the item, damage and count that {@link
 * ModLoaderAdapter} already reads (#2439). A loader answers {@link ModLoaderAdapter#stacks()} with
 * one of these, and the host functions report a call on a loader that has none. A stack, a player
 * and a block entity are the game's own objects.
 */
public interface GrugStacks {
    /** The stack the slot holds, itself rather than a copy, or null. The slot is in range. */
    Object stackInSlot(Object blockEntity, int slot);

    /** Puts a copy of the stack in the slot, which is in range. */
    void setStackInSlot(Object blockEntity, int slot, Object stack);

    /** The id of the data this stack carries, or null when nothing has asked for its data. */
    String dataId(Object stack);

    /** Keeps {@code id} with the stack, so its copies and its save carry it. */
    void setDataId(Object stack, String id);

    /** The name the stack was given, or null when it shows its item's own name. */
    String customName(Object stack);

    void setCustomName(Object stack, String name);

    /**
     * Wears the stack by {@code amount} points and answers whether that broke it, which removes one
     * item of it. A stack without a durability is left alone and answers false.
     */
    boolean wear(Object stack, int amount);

    /** The name the block was given, or null. */
    String blockCustomName(Object blockEntity);

    /** Names the block, as placing it from a named stack does. */
    default void setBlockCustomName(Object blockEntity, String name) {}

    /** The stack in the selected hotbar slot, or null for an empty hand. */
    Object heldStack(Object player);

    /** The stack on the cursor of the player's open screen, or null. */
    Object cursorStack(Object player);

    /** Puts a copy of the stack on the cursor, or empties it for null. */
    void setCursorStack(Object player, Object stack);

    /** The stack in inventory slot 0 to 35, or null. */
    Object inventoryStack(Object player, int slot);

    /** Adds a copy of the stack to the inventory and returns how many items did not fit. */
    int giveStack(Object player, Object stack);

    /** Removes up to {@code count} items from inventory slot 0 to 35 and returns how many. */
    int takeInventoryItems(Object player, int slot, int count);

    /** A new stack of one smelting operation's output, or null for an item no recipe takes. */
    Object smeltResult(Object item, int damage);

    /** A copy of the stack that shares nothing with it. */
    Object copyStack(Object stack);

    /** A copy of the stack with its data, holding {@code count} items. */
    default Object withCount(Object stack, int count) {
        return null;
    }

    /**
     * Gives the game's furnace a recipe from {@code item} at {@code damage} to {@code output},
     * which is this recipe's own copy. A later recipe for the same input and damage replaces it.
     */
    void addSmeltingRecipe(Object item, int damage, Object output, float experience);

    /** The damage the item breaks at, 0 for one that takes none. */
    default int maxDamage(Object item) {
        return 0;
    }

    /** The hotbar slot the player's hand is on, 0 to 8. */
    default int heldSlot(Object player) {
        return 0;
    }

    /** Puts a copy of the stack in inventory slot 0 to 35, replacing what was there. */
    default void setInventoryStack(Object player, int slot, Object stack) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "Player.set_inventory_stack is not implemented on this loader yet (#2439).");
    }
}
