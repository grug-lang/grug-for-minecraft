package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.GrugStore;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;

import java.util.Arrays;

/**
 * The one-slot inventory a slot outside the block entity's own is drawn from. The game changes the
 * stack it was handed and then marks the inventory dirty, so the stack is kept until the record it
 * came from changes and is written back then.
 */
final class GrugBoundInventory1710 extends InventoryBasic {
    final GrugGuiBuilder.BoundSlotDef def;

    private ItemStack cached;
    private Object[] seen;

    GrugBoundInventory1710(GrugGuiBuilder.BoundSlotDef def) {
        super("Grug Slot", false, 1);
        this.def = def;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (def.kind == GrugGuiBuilder.BoundSlotDef.BLOCK) {
            return ((IInventory) def.blockEntity).getStackInSlot(def.index);
        }
        Object[] held = ((GrugStore) def.store).slotAt(def.key, def.index);
        if (held == null) {
            cached = null;
        } else if (cached == null || !Arrays.equals(held, seen)) {
            cached =
                    (ItemStack)
                            GrugCore.getAdapter()
                                    .createItemStack(held[0], (Double) held[1], (Double) held[2]);
        }
        seen = held;
        return cached;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (def.kind == GrugGuiBuilder.BoundSlotDef.BLOCK) {
            ((IInventory) def.blockEntity).setInventorySlotContents(def.index, stack);
            return;
        }
        cached = stack;
        write(stack);
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        ItemStack held = getStackInSlot(0);
        if (held == null) return null;
        ItemStack removed = held.splitStack(Math.min(amount, held.stackSize));
        setInventorySlotContents(0, held.stackSize == 0 ? null : held);
        return removed;
    }

    @Override
    public void markDirty() {
        if (def.kind == GrugGuiBuilder.BoundSlotDef.BLOCK) {
            ((IInventory) def.blockEntity).markDirty();
        } else if (cached != null) {
            write(cached);
        }
    }

    private void write(ItemStack stack) {
        GrugStore store = (GrugStore) def.store;
        if (stack == null || stack.stackSize <= 0) {
            store.setSlot(def.key, def.index, null, 0, 0);
        } else {
            store.setSlot(
                    def.key, def.index, stack.getItem(), stack.getMetadata(), stack.stackSize);
        }
        seen = store.slotAt(def.key, def.index);
    }
}
