package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugStore;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/** The one-slot inventory a slot outside the block entity's own is drawn from (#2439). */
public final class GrugBoundInventory implements Inventory {
    final GrugGuiBuilder.BoundSlotDef def;

    GrugBoundInventory(GrugGuiBuilder.BoundSlotDef def) {
        this.def = def;
    }

    @Override
    public int getSize() {
        return 1;
    }

    @Override
    public ItemStack getItem(int slot) {
        if (def.kind == GrugGuiBuilder.BoundSlotDef.BLOCK) {
            return ((Inventory) def.blockEntity).getItem(def.index);
        }
        Object[] held = ((GrugStore) def.store).slotAt(def.key, def.index);
        if (held == null) return null;
        return (ItemStack)
                GrugCore.getAdapter().createItemStack(held[0], (Double) held[1], (Double) held[2]);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (def.kind == GrugGuiBuilder.BoundSlotDef.BLOCK) {
            GrugInventoryAccess.setItem((Inventory) def.blockEntity, def.index, stack);
            return;
        }
        GrugStore store = (GrugStore) def.store;
        if (stack == null || stack.size <= 0) {
            store.setSlot(def.key, def.index, null, 0, 0);
        } else {
            store.setSlot(
                    def.key,
                    def.index,
                    GrugCore.getAdapter().getStackItem(stack),
                    stack.metadata,
                    stack.size);
        }
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack held = getItem(0);
        if (held == null) return null;
        int taken = Math.min(amount, held.size);
        ItemStack removed = GrugStackData.copy(held, new ItemStack(held.id, taken, held.metadata));
        GrugStackData.copy(held, removed);
        held.size -= taken;
        setItem(0, held.size == 0 ? null : held);
        return removed;
    }

    @Override
    public String getInventoryName() {
        return "Grug Slot";
    }

    @Override
    public int getMaxStackSize() {
        return GrugAlphaMenu.MAX_STACK_SIZE;
    }

    @Override
    @GrugGenerated("nothing to mark: a record lives in memory and a block slot writes its own")
    public void markDirty() {}
}
