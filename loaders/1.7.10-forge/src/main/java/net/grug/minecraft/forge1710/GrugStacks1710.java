package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;

import java.util.Iterator;
import java.util.Random;

/** 1.7.10's whole-stack operations (#2439): an ItemStack keeps its data id in its NBT tag. */
final class GrugStacks1710 implements GrugStacks {
    private static final String DATA_TAG = "GrugData";

    private final Random random = new Random();

    @Override
    public Object stackInSlot(Object blockEntity, int slot) {
        return ((IInventory) blockEntity).getStackInSlot(slot);
    }

    @Override
    public void setStackInSlot(Object blockEntity, int slot, Object stack) {
        IInventory inventory = (IInventory) blockEntity;
        inventory.setInventorySlotContents(slot, ((ItemStack) stack).copy());
        inventory.markDirty();
    }

    @Override
    public String dataId(Object stack) {
        NBTTagCompound tag = ((ItemStack) stack).getTagCompound();
        return tag != null && tag.hasKey(DATA_TAG) ? tag.getString(DATA_TAG) : null;
    }

    @Override
    public void setDataId(Object stack, String id) {
        ItemStack itemStack = (ItemStack) stack;
        if (!itemStack.hasTagCompound()) {
            itemStack.setTagCompound(new NBTTagCompound());
        }
        itemStack.getTagCompound().setString(DATA_TAG, id);
    }

    @Override
    public String customName(Object stack) {
        ItemStack itemStack = (ItemStack) stack;
        return itemStack.hasDisplayName() ? itemStack.getDisplayName() : null;
    }

    @Override
    public void setCustomName(Object stack, String name) {
        // 1.7.10 refuses to store a null or empty string, so clearing removes the tag instead.
        if (name == null || name.isEmpty()) {
            ((ItemStack) stack).func_135074_t();
        } else {
            ((ItemStack) stack).setStackDisplayName(name);
        }
    }

    @Override
    public boolean wear(Object stack, int amount) {
        ItemStack itemStack = (ItemStack) stack;
        if (!itemStack.isItemStackDamageable() || !itemStack.attemptDamageItem(amount, random)) {
            return false;
        }
        itemStack.stackSize--;
        itemStack.setMetadata(0);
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
        if (player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) player).updateHeldItem();
        }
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

    /** The game keys its recipes by stack identity, so an earlier one is removed first. */
    @Override
    public void addSmeltingRecipe(Object item, int damage, Object output, float experience) {
        Iterator<?> inputs = FurnaceRecipes.instance().getSmeltingList().keySet().iterator();
        while (inputs.hasNext()) {
            ItemStack input = (ItemStack) inputs.next();
            if (input.getItem() == item && input.getMetadata() == damage) inputs.remove();
        }
        FurnaceRecipes.instance()
                .addSmeltingRecipe(
                        new ItemStack((Item) item, 1, damage),
                        ((ItemStack) output).copy(),
                        experience);
    }

    @Override
    public Object smeltResult(Object item, int damage) {
        ItemStack result =
                FurnaceRecipes.instance().getSmeltingResult(new ItemStack((Item) item, 1, damage));
        return result == null ? null : result.copy();
    }

    @Override
    public int heldSlot(Object player) {
        return ((EntityPlayer) player).inventory.currentItem;
    }

    @Override
    public int maxDamage(Object item) {
        return ((Item) item).getMaxDurability();
    }

    @Override
    public void setBlockCustomName(Object blockEntity, String name) {
        if (blockEntity instanceof GrugBlockEntity) {
            ((GrugBlockEntity) blockEntity).setCustomName(name);
        }
    }

    @Override
    public void setInventoryStack(Object player, int slot, Object stack) {
        ((EntityPlayer) player).inventory.mainInventory[slot] = ((ItemStack) stack).copy();
    }

    @Override
    public Object withCount(Object stack, int count) {
        ItemStack copy = ((ItemStack) stack).copy();
        copy.stackSize = count;
        return copy;
    }
}
