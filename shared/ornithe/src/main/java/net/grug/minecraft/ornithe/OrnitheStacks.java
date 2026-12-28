package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The whole-stack operations both Ornithe versions share (#2439). The player's slots are read and
 * written as the array itself, because the a0.2.1 server's inventory lacks most of the methods the
 * client's has.
 */
public abstract class OrnitheStacks implements GrugStacks {
    /** The main inventory, without the extra slot Alpha's array holds. */
    private static final int MAIN_SLOTS = 36;

    protected abstract int damage(ItemStack stack);

    protected abstract void setDamage(ItemStack stack, int damage);

    protected abstract void writeSlot(Inventory inventory, int slot, ItemStack stack);

    /** The id of the item a script holds, which is a block itself when no item matches it. */
    protected static int idOf(Object item) {
        return item instanceof Block ? ((Block) item).id : ((Item) item).id;
    }

    /** A copy with the source's data, which the game's own copy gives only where it has one. */
    protected ItemStack copyOf(Object source) {
        ItemStack stack = (ItemStack) source;
        return GrugStackData.copy(stack, new ItemStack(stack.id, stack.size, damage(stack)));
    }

    @Override
    public Object withCount(Object stack, int count) {
        ItemStack copy = copyOf(stack);
        copy.size = count;
        return copy;
    }

    @Override
    public Object stackInSlot(Object blockEntity, int slot) {
        return ((Inventory) blockEntity).getItem(slot);
    }

    @Override
    public void setStackInSlot(Object blockEntity, int slot, Object stack) {
        writeSlot((Inventory) blockEntity, slot, copyOf(stack));
    }

    @Override
    public String dataId(Object stack) {
        return GrugStackData.of((ItemStack) stack).grug$dataId();
    }

    @Override
    public void setDataId(Object stack, String id) {
        GrugStackData.of((ItemStack) stack).grug$setDataId(id);
    }

    @Override
    public String customName(Object stack) {
        return GrugStackData.of((ItemStack) stack).grug$customName();
    }

    @Override
    public void setCustomName(Object stack, String name) {
        GrugStackData.of((ItemStack) stack).grug$setCustomName(name);
    }

    /** The uses the stack's item has, or 0 for one that does not wear. */
    protected int durability(ItemStack stack) {
        return stack.getMaxDamage();
    }

    @Override
    public boolean wear(Object stackObj, int amount) {
        ItemStack stack = (ItemStack) stackObj;
        int max = durability(stack);
        if (max <= 0) {
            return false;
        }
        int damage = damage(stack) + amount;
        if (damage <= max) {
            setDamage(stack, damage);
            return false;
        }
        stack.size--;
        setDamage(stack, 0);
        return true;
    }

    @Override
    public void setBlockCustomName(Object blockEntity, String name) {
        if (blockEntity instanceof GrugBlockEntity) {
            ((GrugBlockEntity) blockEntity).outputs().setCustomName(name);
        }
    }

    @Override
    public String blockCustomName(Object blockEntity) {
        return blockEntity instanceof GrugBlockEntity
                ? ((GrugBlockEntity) blockEntity).outputs().customName()
                : null;
    }

    @Override
    public Object heldStack(Object player) {
        return ((PlayerEntity) player).inventory.getSelectedItem();
    }

    @Override
    public Object inventoryStack(Object player, int slot) {
        return ((PlayerEntity) player).inventory.items[slot];
    }

    @Override
    public int giveStack(Object player, Object source) {
        ItemStack stack = copyOf(source);
        ItemStack[] items = ((PlayerEntity) player).inventory.items;
        int max = stack.getMaxSize();
        for (int i = 0; i < MAIN_SLOTS && stack.size > 0 && !GrugStackData.has(stack); i++) {
            ItemStack held = items[i];
            if (held != null
                    && held.id == stack.id
                    && damage(held) == damage(stack)
                    && !GrugStackData.has(held)) {
                int moved = Math.max(0, Math.min(stack.size, max - held.size));
                held.size += moved;
                stack.size -= moved;
            }
        }
        for (int i = 0; i < MAIN_SLOTS && stack.size > 0; i++) {
            if (items[i] == null) {
                items[i] = copyOf(stack);
                items[i].size = Math.min(stack.size, max);
                stack.size -= items[i].size;
            }
        }
        return stack.size;
    }

    @Override
    public int takeInventoryItems(Object player, int slot, int count) {
        ItemStack[] items = ((PlayerEntity) player).inventory.items;
        ItemStack held = items[slot];
        if (held == null) {
            return 0;
        }
        int taken = Math.min(count, held.size);
        held.size -= taken;
        if (held.size <= 0) {
            items[slot] = null;
        }
        return taken;
    }
}
