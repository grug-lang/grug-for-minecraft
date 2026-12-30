package net.grug.minecraft.ornithe;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * The inventory writes that the Alpha a0.2.1 server's {@code Inventory} interface does not have.
 *
 * <p>The client's interface declares {@code setItem} and {@code removeItem}; the server's has only
 * {@code getSize} and {@code getItem}, and the writes live on each concrete inventory. A call
 * compiled against the client's interface throws {@code NoSuchMethodError} on the server, so there
 * the write goes to the object's own {@code setItem} by reflection. {@code removeItem} is reflected
 * the same way, because grug's own block entity implements it (with its {@code markDirty} and the
 * {@code item_extracted} export); only a vanilla server inventory, which has no such method at all
 * (the a0.2.1 chest and player inventory declare {@code getItem}, {@code setItem} and nothing that
 * removes), gets the removal built from {@code getItem} and {@code setItem}. The a0.2.1 server's
 * furnace is the one inventory with no write of any kind: it implements the server's two-method
 * inventory and keeps its slots in a private array its own tick writes, so that array is written in
 * place and then the stack is clamped to the inventory's {@code getMaxStackSize()}, exactly as the
 * client's {@code setItem} does after its own array write (#2105, #2280). See #1021.
 */
@GrugGenerated("the server's inventory, which only the dedicated-server job reaches")
final class GrugInventoryAccess {
    /** The intermediary name of {@code setItem} on the concrete server inventories. */
    private static final String SERVER_SET_ITEM = "m_33431716";

    /**
     * The intermediary name of the {@code ItemStack[3]} the a0.2.1 server's furnace keeps its slots
     * in. That class has no slot setter to reflect, so its array is written in place.
     */
    private static final String SERVER_FURNACE_ITEMS = "f_89437479";

    /** The intermediary name of {@code removeItem}, which grug's block entity implements. */
    private static final String SERVER_REMOVE_ITEM = "m_07546956";

    private static final boolean CLIENT =
            FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;

    private GrugInventoryAccess() {}

    static void setItem(Inventory inventory, int slot, ItemStack stack) {
        if (CLIENT) {
            inventory.setItem(slot, stack);
            return;
        }
        // grug's own inventory carries no server name to reflect.
        if (inventory instanceof GrugBoundInventory) {
            ((GrugBoundInventory) inventory).setItem(slot, stack);
            return;
        }
        Method method;
        try {
            method = inventory.getClass().getMethod(SERVER_SET_ITEM, int.class, ItemStack.class);
        } catch (NoSuchMethodException e) {
            setFurnaceItem(inventory, slot, stack);
            return;
        }
        try {
            method.setAccessible(true);
            method.invoke(inventory, slot, stack);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    inventory.getClass().getName() + " has no " + SERVER_SET_ITEM + "(int, stack).",
                    e);
        }
    }

    /**
     * Writes the a0.2.1 server's furnace, which has no setter to call: its slots are the private
     * array its own tick reads, so the array is written in place and then the stack is clamped to
     * the furnace's {@code getMaxStackSize()}, which is what the client's {@code setItem} does
     * after its own array write.
     */
    private static void setFurnaceItem(Inventory inventory, int slot, ItemStack stack) {
        try {
            Field items = inventory.getClass().getDeclaredField(SERVER_FURNACE_ITEMS);
            if (items.getType() != ItemStack[].class) {
                throw new IllegalStateException(
                        inventory.getClass().getName()
                                + "."
                                + SERVER_FURNACE_ITEMS
                                + " is not an ItemStack[].");
            }
            items.setAccessible(true);
            Object array = items.get(inventory);
            if (array == null) {
                throw new IllegalStateException(
                        inventory.getClass().getName() + " holds no inventory array.");
            }
            FurnaceBlockEntity furnace = (FurnaceBlockEntity) inventory;
            ((ItemStack[]) array)[slot] = stack;
            if (stack != null && stack.size > furnace.getMaxStackSize()) {
                stack.size = furnace.getMaxStackSize();
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    inventory.getClass().getName()
                            + " has no "
                            + SERVER_SET_ITEM
                            + "(int, stack) and no "
                            + SERVER_FURNACE_ITEMS
                            + " array.",
                    e);
        }
    }

    static ItemStack removeItem(Inventory inventory, int slot, int count) {
        if (CLIENT) {
            return inventory.removeItem(slot, count);
        }
        Method real = null;
        try {
            real = inventory.getClass().getMethod(SERVER_REMOVE_ITEM, int.class, int.class);
        } catch (NoSuchMethodException e) {
            // A vanilla server inventory: built below from getItem and setItem.
        }
        if (real != null) {
            try {
                real.setAccessible(true);
                return (ItemStack) real.invoke(inventory, slot, count);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(
                        inventory.getClass().getName() + "." + SERVER_REMOVE_ITEM + " failed.",
                        e.getCause() != null ? e.getCause() : e);
            }
        }
        ItemStack stack = inventory.getItem(slot);
        if (stack == null) {
            return null;
        }
        if (stack.size <= count) {
            setItem(inventory, slot, null);
            return stack;
        }
        ItemStack removed =
                GrugStackData.copy(stack, new ItemStack(stack.id, count, stack.metadata));
        stack.size -= count;
        return removed;
    }
}
