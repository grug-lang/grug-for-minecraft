package net.grug.minecraft.forge125;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.forge125.block.entity.GrugBlockEntity;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.FurnaceRecipes;
import net.minecraft.src.IInventory;
import net.minecraft.src.Item;
import net.minecraft.src.ItemStack;
import net.minecraft.src.NBTTagCompound;

/**
 * 1.2.5's whole-stack operations (#2439): a stack keeps its data id and its name in its NBT tag.
 * The version has no anvil and no display name of its own, so a name is read back by a script and
 * not drawn by the game.
 */
public class Grug125Stacks implements GrugStacks {
    private static final String DATA_TAG = "GrugData";
    private static final String NAME_TAG = "GrugName";

    @Override
    public Object stackInSlot(Object blockEntity, int slot) {
        return ((IInventory) blockEntity).getStackInSlot(slot);
    }

    @Override
    public void setStackInSlot(Object blockEntity, int slot, Object stack) {
        IInventory inventory = (IInventory) blockEntity;
        inventory.setInventorySlotContents(slot, ((ItemStack) stack).copy());
        inventory.onInventoryChanged();
    }

    private static String tagString(Object stack, String key) {
        NBTTagCompound tag = ((ItemStack) stack).getTagCompound();
        return tag != null && tag.hasKey(key) ? tag.getString(key) : null;
    }

    private static void setTagString(Object stack, String key, String value) {
        ItemStack itemStack = (ItemStack) stack;
        if (!itemStack.hasTagCompound()) {
            itemStack.setTagCompound(new NBTTagCompound());
        }
        itemStack.getTagCompound().setString(key, value);
    }

    @Override
    public String dataId(Object stack) {
        return tagString(stack, DATA_TAG);
    }

    @Override
    public void setDataId(Object stack, String id) {
        setTagString(stack, DATA_TAG, id);
    }

    @Override
    public String customName(Object stack) {
        return tagString(stack, NAME_TAG);
    }

    @Override
    public void setCustomName(Object stack, String name) {
        setTagString(stack, NAME_TAG, name);
    }

    /** As ItemStack.damageItem, which needs a wearer this call has none of. */
    @Override
    public boolean wear(Object stack, int amount) {
        ItemStack itemStack = (ItemStack) stack;
        if (!itemStack.isItemStackDamageable()) {
            return false;
        }
        int damage = itemStack.getItemDamage() + amount;
        if (damage <= itemStack.getMaxDamage()) {
            itemStack.setItemDamage(damage);
            return false;
        }
        itemStack.stackSize--;
        itemStack.setItemDamage(0);
        return true;
    }

    @Override
    public String blockCustomName(Object blockEntity) {
        return blockEntity instanceof GrugBlockEntity
                ? ((GrugBlockEntity) blockEntity).getCustomName()
                : null;
    }

    @Override
    public Object heldStack(Object player) {
        return ((EntityPlayer) player).inventory.getCurrentItem();
    }

    @Override
    public Object cursorStack(Object player) {
        return ((EntityPlayer) player).inventory.getItemStack();
    }

    @Override
    public void setCursorStack(Object player, Object stack) {
        ((EntityPlayer) player)
                .inventory.setItemStack(stack == null ? null : ((ItemStack) stack).copy());
    }

    @Override
    public Object inventoryStack(Object player, int slot) {
        return ((EntityPlayer) player).inventory.mainInventory[slot];
    }

    @Override
    public int giveStack(Object player, Object stack) {
        ItemStack copy = ((ItemStack) stack).copy();
        ((EntityPlayer) player).inventory.addItemStackToInventory(copy);
        return copy.stackSize;
    }

    @Override
    public int takeInventoryItems(Object player, int slot, int count) {
        ItemStack taken = ((EntityPlayer) player).inventory.decrStackSize(slot, count);
        return taken == null ? 0 : taken.stackSize;
    }

    @Override
    public Object copyStack(Object stack) {
        return ((ItemStack) stack).copy();
    }

    /**
     * This version's furnace keeps no experience. Forge's per-damage recipes exist on its client
     * alone, so the dedicated server's furnace looks an input up by id, as Beta's does.
     */
    @Override
    public void addSmeltingRecipe(Object item, int damage, Object output, float experience) {
        int id = ((Item) item).shiftedIndex;
        ItemStack result = ((ItemStack) output).copy();
        if (damage == 0 || GrugCore.getAdapter().getSide().isDedicatedServer()) {
            FurnaceRecipes.smelting().addSmelting(id, result);
        } else {
            FurnaceRecipes.smelting().addSmelting(id, damage, result);
        }
    }

    @Override
    public Object smeltResult(Object item, int damage) {
        ItemStack result =
                FurnaceRecipes.smelting().getSmeltingResult(new ItemStack((Item) item, 1, damage));
        return result == null ? null : result.copy();
    }
}
