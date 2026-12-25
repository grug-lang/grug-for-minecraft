package net.grug.minecraft.ornithe;

import net.minecraft.crafting.SmeltingManager;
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
        return stack.getMetadata();
    }

    @Override
    protected void setDamage(ItemStack stack, int damage) {
        stack.setDamage(damage);
    }

    @Override
    protected void writeSlot(Inventory inventory, int slot, ItemStack stack) {
        inventory.setItem(slot, stack);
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
    public Object copyStack(Object stack) {
        return copyOf(stack);
    }

    /** This furnace looks an input up by its id alone and keeps no experience. */
    @Override
    public void addSmeltingRecipe(Object item, int damage, Object output, float experience) {
        SmeltingManager.getInstance().register(idOf(item), (ItemStack) copyOf(output));
    }

    @Override
    public Object smeltResult(Object item, int damage) {
        ItemStack result = SmeltingManager.getInstance().getResult(idOf(item));
        return result == null ? null : result.copy();
    }
}
