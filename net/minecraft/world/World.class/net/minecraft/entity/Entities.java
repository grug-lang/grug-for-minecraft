package net.minecraft.entity;

import net.minecraft.entity.decoration.PaintingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.animal.ChickenEntity;
import net.minecraft.entity.mob.animal.CowEntity;
import net.minecraft.entity.mob.animal.PigEntity;
import net.minecraft.entity.mob.animal.SheepEntity;
import net.minecraft.entity.mob.monster.CreeperEntity;
import net.minecraft.entity.mob.monster.GiantEntity;
import net.minecraft.entity.mob.monster.MonsterEntity;
import net.minecraft.entity.mob.monster.SkeletonEntity;
import net.minecraft.entity.mob.monster.SlimeEntity;
import net.minecraft.entity.mob.monster.SpiderEntity;
import net.minecraft.entity.mob.monster.ZombieEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

public class Entities {
    private static Map KEY_TO_TYPE = new HashMap();
    private static Map TYPE_TO_KEY = new HashMap();
    private static Map ID_TO_TYPE = new HashMap();
    private static Map TYPE_TO_ID = new HashMap();

    private static void register(Class type, String key, int id) {
        KEY_TO_TYPE.put(key, type);
        TYPE_TO_KEY.put(type, key);
        ID_TO_TYPE.put(id, type);
        TYPE_TO_ID.put(type, id);
    }

    public static Entity createSilently(String key, World world) {
        Entity var2 = null;

        try {
            Class var3 = (Class) KEY_TO_TYPE.get(key);
            if (var3 != null) {
                var2 = (Entity) var3.getConstructor(World.class).newInstance(world);
            }
        } catch (Exception var4) {
            var4.printStackTrace();
        }

        return var2;
    }

    public static Entity create(NbtCompound nbt, World world) {
        Entity var2 = null;

        try {
            Class var3 = (Class) KEY_TO_TYPE.get(nbt.getString("id"));
            if (var3 != null) {
                var2 = (Entity) var3.getConstructor(World.class).newInstance(world);
            }
        } catch (Exception var4) {
            var4.printStackTrace();
        }

        if (var2 != null) {
            var2.readNbt(nbt);
        } else {
            System.out.println("Skipping Entity with id " + nbt.getString("id"));
        }

        return var2;
    }

    public static Entity create(int id, World world) {
        Entity var2 = null;

        try {
            Class var3 = (Class) ID_TO_TYPE.get(id);
            if (var3 != null) {
                var2 = (Entity) var3.getConstructor(World.class).newInstance(world);
            }
        } catch (Exception var4) {
            var4.printStackTrace();
        }

        if (var2 == null) {
            System.out.println("Skipping Entity with id " + id);
        }

        return var2;
    }

    public static int getId(Entity entity) {
        return (Integer) TYPE_TO_ID.get(entity.getClass());
    }

    public static String getKey(Entity entity) {
        return (String) TYPE_TO_KEY.get(entity.getClass());
    }

    static {
        register(ArrowEntity.class, "Arrow", 10);
        register(SnowballEntity.class, "Snowball", 11);
        register(ItemEntity.class, "Item", 1);
        register(PaintingEntity.class, "Painting", 9);
        register(MobEntity.class, "Mob", 48);
        register(MonsterEntity.class, "Monster", 49);
        register(CreeperEntity.class, "Creeper", 50);
        register(SkeletonEntity.class, "Skeleton", 51);
        register(SpiderEntity.class, "Spider", 52);
        register(GiantEntity.class, "Giant", 53);
        register(ZombieEntity.class, "Zombie", 54);
        register(SlimeEntity.class, "Slime", 55);
        register(PigEntity.class, "Pig", 90);
        register(SheepEntity.class, "Sheep", 91);
        register(CowEntity.class, "Cow", 91);
        register(ChickenEntity.class, "Chicken", 91);
        register(PrimedTntEntity.class, "PrimedTnt", 20);
        register(FallingBlockEntity.class, "FallingSand", 21);
        register(MinecartEntity.class, "Minecart", 40);
        register(BoatEntity.class, "Boat", 41);
    }
}
