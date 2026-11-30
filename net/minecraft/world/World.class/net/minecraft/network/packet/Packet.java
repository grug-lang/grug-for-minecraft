package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public abstract class Packet {
    private static Map ID_TO_TYPE = new HashMap();
    private static Map TYPE_TO_ID = new HashMap();
    public boolean shouldDelay = false;

    static void register(int id, Class type) {
        if (ID_TO_TYPE.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate packet id:" + id);
        } else if (TYPE_TO_ID.containsKey(type)) {
            throw new IllegalArgumentException("Duplicate packet class:" + type);
        } else {
            ID_TO_TYPE.put(id, type);
            TYPE_TO_ID.put(type, id);
        }
    }

    public static Packet create(int id) {
        try {
            Class var1 = (Class) ID_TO_TYPE.get(id);
            return var1 == null ? null : (Packet) var1.newInstance();
        } catch (Exception var2) {
            var2.printStackTrace();
            System.out.println("Skipping packet with id " + id);
            return null;
        }
    }

    public final int getId() {
        return (Integer) TYPE_TO_ID.get(this.getClass());
    }

    public static Packet deserialize(DataInputStream input) {
        int var1 = input.read();
        if (var1 == -1) {
            return null;
        } else {
            Packet var2 = create(var1);
            if (var2 == null) {
                throw new IOException("Bad packet id " + var1);
            } else {
                var2.read(input);
                return var2;
            }
        }
    }

    public static void serialize(Packet packet, DataOutputStream output) {
        output.write(packet.getId());
        packet.write(output);
    }

    public abstract void read(DataInputStream input);

    public abstract void write(DataOutputStream output);

    public abstract void handle(PacketHandler handler);

    public abstract int getSize();

    static {
        register(0, PingHostPacket.class);
        register(1, LoginPacket.class);
        register(2, HandshakePacket.class);
        register(3, ChatMessagePacket.class);
        register(4, WorldTimePacket.class);
        register(5, PlayerInventoryPacket.class);
        register(6, SpawnPointPacket.class);
        register(10, PlayerMovePacket.class);
        register(11, PlayerMovePacket$Position.class);
        register(12, PlayerMovePacket$Angles.class);
        register(13, PlayerMovePacket$PositionAndAngles.class);
        register(14, PlayerHandActionPacket.class);
        register(15, PlayerUsePacket.class);
        register(16, PlayerHeldItemPacket.class);
        register(17, ItemPickupPacket.class);
        register(18, EntityAnimationPacket.class);
        register(20, AddPlayerPacket.class);
        register(21, AddItemPacket.class);
        register(22, EntityPickupPacket.class);
        register(23, AddEntityPacket.class);
        register(24, AddMobPacket.class);
        register(29, RemoveEntityPacket.class);
        register(30, EntityMovePacket.class);
        register(31, EntityMovePacket$Position.class);
        register(32, EntityMovePacket$Angles.class);
        register(33, EntityMovePacket$PositionAndAngles.class);
        register(34, EntityTeleportPacket.class);
        register(50, LoadWorldChunkPacket.class);
        register(51, WorldChunkPacket.class);
        register(52, BlocksUpdatePacket.class);
        register(53, BlockUpdatePacket.class);
        register(59, BlockEntityUpdatePacket.class);
        register(255, DisconnectPacket.class);
    }
}
