package net.grug.minecraft.ornithe;

import net.grug.minecraft.ornithe.mixin.FurnaceBlockEntityInvoker;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/** What this version alone decides about the stack operations (#2439). */
final class OrnitheStacksImpl extends OrnitheStacks {
    private final OrnitheAdapter adapter;

    OrnitheStacksImpl(OrnitheAdapter adapter) {
        this.adapter = adapter;
    }

    @Override
    protected int damage(ItemStack stack) {
        return stack.metadata;
    }

    @Override
    protected void setDamage(ItemStack stack, int damage) {
        stack.metadata = damage;
    }

    @Override
    protected void writeSlot(Inventory inventory, int slot, ItemStack stack) {
        GrugInventoryAccess.setItem(inventory, slot, stack);
    }

    @Override
    public Object cursorStack(Object player) {
        return adapter.cursorStackOf((PlayerEntity) player);
    }

    @Override
    public void setCursorStack(Object player, Object stack) {
        adapter.putCursorStack((PlayerEntity) player, stack == null ? null : copyOf(stack));
    }

    @Override
    public Object smeltResult(Object item, int damage) {
        int result =
                ((FurnaceBlockEntityInvoker) new FurnaceBlockEntity()).grug$getResult(idOf(item));
        return result < 0 ? null : new ItemStack(result, 1);
    }
}
