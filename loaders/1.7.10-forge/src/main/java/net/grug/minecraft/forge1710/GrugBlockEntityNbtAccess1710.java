package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge1710.block.GrugBlocks1710;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** 1.7.10's NBT, for {@link GrugBlockEntityNbt}'s test-only edits. */
public final class GrugBlockEntityNbtAccess1710 implements GrugBlockEntityNbt.Access {
    @Override
    public Object write(Object blockEntity) {
        // TileEntity.writeToNBT looks the class up in the mapping Forge fills on registration.
        GrugBlocks1710.init();

        NBTTagCompound nbt = new NBTTagCompound();
        ((TileEntity) blockEntity).writeToNBT(nbt);
        return nbt;
    }

    /**
     * As a chunk unload and load: the old tile is removed, and the new one is created from the NBT
     * and then set in the world, which gives it its world, its coordinates and a validate. The
     * block is then drawn again, as a loaded chunk is.
     */
    @Override
    public void replace(Object blockEntity, Object compound) {
        TileEntity old = (TileEntity) blockEntity;
        World world = old.getWorld();
        int x = old.xCoord;
        int y = old.yCoord;
        int z = old.zCoord;
        world.removeTileEntity(x, y, z);
        TileEntity loaded = TileEntity.createAndLoadEntity((NBTTagCompound) compound);
        world.setTileEntity(x, y, z, loaded);
        GrugCore.getAdapter().redraw(loaded);
        ((Forge1710Adapter) GrugCore.getAdapter()).noteBlockEntityLoaded();
    }

    @Override
    public Object newCompound() {
        return new NBTTagCompound();
    }

    @Override
    public Object newList() {
        return new NBTTagList();
    }

    @Override
    public boolean contains(Object compound, String key) {
        return ((NBTTagCompound) compound).hasKey(key);
    }

    @Override
    public Object getCompound(Object compound, String key) {
        // A cast rather than getCompoundTag, which answers a crash report for another type where
        // the caller expects a ClassCastException.
        return (NBTTagCompound) ((NBTTagCompound) compound).getTag(key);
    }

    /**
     * A cast rather than {@code getTagList}, which answers an empty list for another type and so
     * would hide a path through something that is no list.
     */
    @Override
    public Object getList(Object compound, String key) {
        return (NBTTagList) ((NBTTagCompound) compound).getTag(key);
    }

    @Override
    public void put(Object compound, String key, Object element) {
        ((NBTTagCompound) compound).setTag(key, (NBTBase) element);
    }

    @Override
    public void putNumber(Object compound, String key, String type, double value) {
        NBTTagCompound nbt = (NBTTagCompound) compound;
        switch (type) {
            case "byte":
                nbt.setByte(key, (byte) value);
                break;
            case "short":
                nbt.setShort(key, (short) value);
                break;
            case "int":
                nbt.setInteger(key, (int) value);
                break;
            case "long":
                nbt.setLong(key, (long) value);
                break;
            case "float":
                nbt.setFloat(key, (float) value);
                break;
            default:
                nbt.setDouble(key, value);
                break;
        }
    }

    @Override
    public void putItem(Object compound, String key, Object item) {
        ItemStack stack = (ItemStack) GrugCore.getAdapter().createItemStack(item, 0, 1);
        ((NBTTagCompound) compound).setTag(key, stack.writeToNBT(new NBTTagCompound()));
    }

    @Override
    public int size(Object list) {
        return ((NBTTagList) list).tagCount();
    }

    @Override
    public Object getCompound(Object list, int index) {
        return ((NBTTagList) list).getCompoundTagAt(index);
    }

    @Override
    public void add(Object list, Object element) {
        ((NBTTagList) list).appendTag((NBTBase) element);
    }
}
