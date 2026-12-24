package net.grug.minecraft.stationapi;

import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.stationapi.block.entity.GrugBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.recipe.SmeltingRecipeManager;
import net.modificationstation.stationapi.api.item.StationItemStack;
import net.modificationstation.stationapi.api.recipe.SmeltingRegistry;

/**
 * The whole-stack operations (#2439). The data id and name live in the stack's StationAPI NBT,
 * which the game's copy, split, comparisons and save already carry.
 */
public final class StationApiStacks implements GrugStacks {
    private static final String DATA = "grug:data";
    private static final String NAME = "grug:name";

    private final StationApiAdapter adapter;

    StationApiStacks(StationApiAdapter adapter) {
        this.adapter = adapter;
    }

    private static NbtCompound nbt(Object stack) {
        return ((StationItemStack) stack).getStationNbt();
    }

    /** NbtCompound cannot remove a key here, so an empty string stands for none. */
    private static String read(Object stack, String key) {
        String value = nbt(stack).getString(key);
        return value.isEmpty() ? null : value;
    }

    private static void write(Object stack, String key, String value) {
        nbt(stack).putString(key, value == null ? "" : value);
    }

    /** Whether the stack carries data, which a merge into another stack would lose. */
    public static boolean hasData(ItemStack stack) {
        return read(stack, DATA) != null || read(stack, NAME) != null;
    }

    /** The name the stack was given, or null. */
    public static String nameOf(ItemStack stack) {
        return read(stack, NAME);
    }

    private static ItemStack copyOf(Object stack) {
        return ((ItemStack) stack).copy();
    }

    @Override
    public Object stackInSlot(Object blockEntity, int slot) {
        return ((Inventory) blockEntity).getStack(slot);
    }

    @Override
    public void setStackInSlot(Object blockEntity, int slot, Object stack) {
        ((Inventory) blockEntity).setStack(slot, copyOf(stack));
    }

    @Override
    public String dataId(Object stack) {
        return read(stack, DATA);
    }

    @Override
    public void setDataId(Object stack, String id) {
        write(stack, DATA, id);
    }

    @Override
    public String customName(Object stack) {
        return read(stack, NAME);
    }

    @Override
    public void setCustomName(Object stack, String name) {
        write(stack, NAME, name);
    }

    @Override
    public boolean wear(Object stackObj, int amount) {
        ItemStack stack = (ItemStack) stackObj;
        int max = stack.getMaxDamage();
        if (max <= 0) {
            return false;
        }
        int damage = stack.getDamage() + amount;
        if (damage <= max) {
            stack.setDamage(damage);
            return false;
        }
        stack.count--;
        stack.setDamage(0);
        return true;
    }

    @Override
    public String blockCustomName(Object blockEntity) {
        return blockEntity instanceof GrugBlockEntity grug ? grug.outputs().customName() : null;
    }

    @Override
    public Object heldStack(Object player) {
        return ((PlayerEntity) player).inventory.getSelectedItem();
    }

    @Override
    public Object cursorStack(Object player) {
        return ((PlayerEntity) player).inventory.getCursorStack();
    }

    @Override
    public void setCursorStack(Object player, Object stack) {
        adapter.putCursorStack((PlayerEntity) player, stack == null ? null : copyOf(stack));
    }

    @Override
    public Object inventoryStack(Object player, int slot) {
        return ((PlayerEntity) player).inventory.main[slot];
    }

    @Override
    public int giveStack(Object player, Object source) {
        ItemStack stack = copyOf(source);
        ItemStack[] main = ((PlayerEntity) player).inventory.main;
        int max = stack.getMaxCount();
        for (int i = 0; i < main.length && stack.count > 0 && !hasData(stack); i++) {
            ItemStack held = main[i];
            if (held != null && held.isItemEqual(stack) && !hasData(held)) {
                int moved = Math.max(0, Math.min(stack.count, max - held.count));
                held.count += moved;
                stack.count -= moved;
            }
        }
        for (int i = 0; i < main.length && stack.count > 0; i++) {
            if (main[i] == null) {
                main[i] = copyOf(stack);
                main[i].count = Math.min(stack.count, max);
                stack.count -= main[i].count;
            }
        }
        return stack.count;
    }

    @Override
    public int takeInventoryItems(Object player, int slot, int count) {
        ItemStack[] main = ((PlayerEntity) player).inventory.main;
        ItemStack held = main[slot];
        if (held == null) {
            return 0;
        }
        int taken = Math.min(count, held.count);
        held.count -= taken;
        if (held.count <= 0) {
            main[slot] = null;
        }
        return taken;
    }

    @Override
    public Object copyStack(Object stack) {
        return copyOf(stack);
    }

    /** This furnace looks an input up by its id alone and keeps no experience. */
    @Override
    public void addSmeltingRecipe(Object item, int damage, Object output, float experience) {
        SmeltingRecipeManager.getInstance().addRecipe(((Item) item).id, copyOf(output));
    }

    @Override
    public Object smeltResult(Object item, int damage) {
        ItemStack result = SmeltingRegistry.getResultFor(new ItemStack((Item) item, 1, damage));
        return result == null ? null : result.copy();
    }
}
