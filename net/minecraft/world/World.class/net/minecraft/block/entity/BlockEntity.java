package net.minecraft.block.entity;

import net.minecraft.block.Block;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

public class BlockEntity {
    private static Map ID_TO_TYPE = new HashMap();
    private static Map TYPE_TO_ID = new HashMap();
    public World world;
    public int x;
    public int y;
    public int z;

    private static void register(Class type, String id) {
        if (TYPE_TO_ID.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate id: " + id);
        } else {
            ID_TO_TYPE.put(id, type);
            TYPE_TO_ID.put(type, id);
        }
    }

    public void readNbt(NbtCompound nbt) {
        this.x = nbt.getInt("x");
        this.y = nbt.getInt("y");
        this.z = nbt.getInt("z");
    }

    public void writeNbt(NbtCompound nbt) {
        String var2 = (String) TYPE_TO_ID.get(this.getClass());
        if (var2 == null) {
            throw new RuntimeException(this.getClass() + " is missing a mapping! This is a bug!");
        } else {
            nbt.putString("id", var2);
            nbt.putInt("x", this.x);
            nbt.putInt("y", this.y);
            nbt.putInt("z", this.z);
        }
    }

    public void tick() {}

    public static BlockEntity fromNbt(NbtCompound nbt) {
        BlockEntity var1 = null;

        try {
            Class var2 = (Class) ID_TO_TYPE.get(nbt.getString("id"));
            if (var2 != null) {
                var1 = (BlockEntity) var2.newInstance();
            }
        } catch (Exception var3) {
            var3.printStackTrace();
        }

        if (var1 != null) {
            var1.readNbt(nbt);
        } else {
            System.out.println("Skipping TileEntity with id " + nbt.getString("id"));
        }

        return var1;
    }

    public int getBlockMetadata() {
        return this.world.getBlockMetadata(this.x, this.y, this.z);
    }

    public void markDirty() {
        this.world.notifyBlockEntityChanged(this.x, this.y, this.z, this);
    }

    public double squaredDistanceTo(double x, double y, double z) {
        double var7 = this.x + 0.5 - x;
        double var9 = this.y + 0.5 - y;
        double var11 = this.z + 0.5 - z;
        return var7 * var7 + var9 * var9 + var11 * var11;
    }

    public Block getBlock() {
        return Block.BY_ID[this.world.getBlock(this.x, this.y, this.z)];
    }

    static {
        register(FurnaceBlockEntity.class, "Furnace");
        register(ChestBlockEntity.class, "Chest");
        register(SignBlockEntity.class, "Sign");
        register(MobSpawnerBlockEntity.class, "MobSpawner");
    }
}
