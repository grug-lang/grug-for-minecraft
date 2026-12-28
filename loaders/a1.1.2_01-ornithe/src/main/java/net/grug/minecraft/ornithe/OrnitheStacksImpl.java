package net.grug.minecraft.ornithe;

import net.grug.minecraft.ornithe.item.GrugDeclaredItem;
import net.grug.minecraft.ornithe.mixin.FurnaceBlockEntityInvoker;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.FlintAndSteelItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolItem;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** What this version alone decides about the stack operations (#2439). */
public final class OrnitheStacksImpl extends OrnitheStacks {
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
    public int maxDamage(Object item) {
        // Alpha gives every item 32 uses, and only these classes ever spend one.
        boolean wears =
                item instanceof ToolItem
                        || item instanceof SwordItem
                        || item instanceof HoeItem
                        || item instanceof ArmorItem
                        || item instanceof FlintAndSteelItem
                        || item instanceof GrugDeclaredItem && ((GrugDeclaredItem) item).wears();
        return wears ? ((Item) item).getMaxDamage() : 0;
    }

    @Override
    protected int durability(ItemStack stack) {
        return maxDamage(stack.getItem());
    }

    @Override
    public int heldSlot(Object player) {
        return ((PlayerEntity) player).inventory.selectedSlot;
    }

    @Override
    public void setInventoryStack(Object player, int slot, Object stack) {
        ((PlayerEntity) player).inventory.items[slot] = copyOf(stack);
    }

    @Override
    public Object cursorStack(Object player) {
        return adapter.cursorStackOf((PlayerEntity) player);
    }

    @Override
    public void setCursorStack(Object player, Object stack) {
        adapter.putCursorStack((PlayerEntity) player, stack == null ? null : copyOf(stack));
    }

    /**
     * The added recipes' output ids by input id, which the furnace mixin answers from, since this
     * version's table is a switch with nothing to register into.
     */
    public static final Map<Integer, Integer> ADDED_SMELTING = new ConcurrentHashMap<>();

    @Override
    public Object copyStack(Object stack) {
        return copyOf(stack);
    }

    /**
     * This furnace looks an input up by its id alone, makes one of the output at damage 0 and keeps
     * no experience.
     */
    @Override
    public void addSmeltingRecipe(Object item, int damage, Object output, float experience) {
        ADDED_SMELTING.put(idOf(item), ((ItemStack) output).id);
    }

    @Override
    public Object smeltResult(Object item, int damage) {
        // Alpha has no item subtypes, so no recipe takes a damage other than 0.
        if (damage != 0) return null;
        int result =
                ((FurnaceBlockEntityInvoker) new FurnaceBlockEntity()).grug$getResult(idOf(item));
        return result < 0 ? null : new ItemStack(result, 1);
    }
}
