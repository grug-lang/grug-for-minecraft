package net.grug.minecraft.ornithe;

import net.minecraft.item.ItemStack;

/**
 * The data id and name a stack carries (#2439). Alpha's and Beta 1.7.3's stacks have no NBT of
 * their own, so a mixin adds the two fields and carries them through the game's copy, split and NBT
 * methods. Vanilla code that builds a new stack from an id, count and damage drops them.
 */
public interface GrugStackData {
    String grug$dataId();

    void grug$setDataId(String id);

    String grug$customName();

    void grug$setCustomName(String name);

    static GrugStackData of(ItemStack stack) {
        return (GrugStackData) (Object) stack;
    }

    static boolean has(ItemStack stack) {
        // A unit test runs without mixins, so a stack there carries nothing.
        return (Object) stack instanceof GrugStackData
                && (of(stack).grug$dataId() != null || of(stack).grug$customName() != null);
    }

    /** Gives {@code to} what {@code from} carries, and returns {@code to}. */
    static ItemStack copy(ItemStack from, ItemStack to) {
        if ((Object) from instanceof GrugStackData) {
            of(to).grug$setDataId(of(from).grug$dataId());
            of(to).grug$setCustomName(of(from).grug$customName());
        }
        return to;
    }
}
